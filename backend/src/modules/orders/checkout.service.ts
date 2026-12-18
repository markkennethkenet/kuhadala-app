import { env } from '../../config/env.js';
import { type Db, type Tx, isUniqueViolation, pool, withTransaction } from '../../db/pool.js';
import { AppError, conflict, notFound } from '../../lib/errors.js';
import { notifyUsers } from '../notifications/notification.service.js';
import { getOrderDetail } from './order.queries.js';
import { recordHistory } from './workflow.js';

export interface CheckoutInput {
  storeId: string;
  items: { productId: string; quantity: number }[];
  delivery: {
    serviceAreaId: string;
    addressLine: string;
    landmark?: string | null;
    instructions?: string | null;
    contactName: string;
    contactPhone: string;
  };
}

const MAX_SUBTOTAL_CENTAVOS = 10_000_000; // PHP 100,000 per order
const MAX_QUANTITY_PER_ITEM = 99;

interface PricedLine {
  productId: string;
  productName: string;
  unitPriceCentavos: number;
  quantity: number;
  lineTotalCentavos: number;
  trackedStock: boolean;
}

export interface PricedOrder {
  store: { id: string; name: string; ownerUserId: string };
  serviceArea: { id: string; barangay: string; municipality: string; province: string };
  lines: PricedLine[];
  subtotalCentavos: number;
  deliveryFeeCentavos: number;
  totalCentavos: number;
}

type ItemProblem = { productId: string; reason: 'NOT_FOUND' | 'UNAVAILABLE' | 'INSUFFICIENT_STOCK'; available?: number };

/**
 * Validates a cart against the current database state and prices it. Prices
 * always come from the database; the client only sends product ids and
 * quantities. With lock=true the product rows stay locked until the
 * surrounding transaction ends, so stock cannot change between check and
 * decrement.
 */
export async function priceOrder(db: Db, input: CheckoutInput, lock: boolean): Promise<PricedOrder> {
  // Delivery must be to an active barangay in the configured municipality.
  const area = await db.query<{
    id: string;
    barangay: string;
    municipality: string;
    province: string;
    delivery_fee_centavos: number;
    is_active: boolean;
  }>('SELECT id, barangay, municipality, province, delivery_fee_centavos, is_active FROM service_areas WHERE id = $1', [
    input.delivery.serviceAreaId,
  ]);
  const sa = area.rows[0];
  if (!sa || !sa.is_active || sa.municipality !== env.serviceMunicipality || sa.province !== env.serviceProvince) {
    throw new AppError(400, 'OUTSIDE_SERVICE_AREA', `Delivery is only available within ${env.serviceMunicipality}, ${env.serviceProvince}`);
  }

  const storeResult = await db.query<{
    id: string;
    name: string;
    owner_user_id: string;
    is_participating: boolean;
    is_open: boolean;
    area_active: boolean;
    municipality: string;
    province: string;
    owner_active: boolean;
  }>(
    `SELECT s.id, s.name, s.owner_user_id, s.is_participating, s.is_open,
            sa.is_active AS area_active, sa.municipality, sa.province, u.is_active AS owner_active
       FROM stores s
       JOIN service_areas sa ON sa.id = s.service_area_id
       JOIN users u ON u.id = s.owner_user_id
      WHERE s.id = $1
      ${lock ? 'FOR SHARE OF s' : ''}`,
    [input.storeId],
  );
  const store = storeResult.rows[0];
  if (
    !store ||
    !store.is_participating ||
    !store.owner_active ||
    !store.area_active ||
    store.municipality !== env.serviceMunicipality ||
    store.province !== env.serviceProvince
  ) {
    throw notFound('This store is not available for ordering', 'STORE_UNAVAILABLE');
  }
  if (!store.is_open) throw conflict('STORE_CLOSED', `${store.name} is closed right now`);

  // Merge duplicate product lines.
  const quantities = new Map<string, number>();
  for (const item of input.items) {
    quantities.set(item.productId, (quantities.get(item.productId) ?? 0) + item.quantity);
  }
  for (const [productId, qty] of quantities) {
    if (qty > MAX_QUANTITY_PER_ITEM) {
      throw new AppError(400, 'QUANTITY_TOO_LARGE', `You can order at most ${MAX_QUANTITY_PER_ITEM} of one item`, { productId });
    }
  }

  const ids = [...quantities.keys()].sort();
  const products = await db.query<{
    id: string;
    store_id: string;
    name: string;
    price_centavos: number;
    is_available: boolean;
    stock_quantity: number | null;
    is_archived: boolean;
  }>(
    `SELECT id, store_id, name, price_centavos, is_available, stock_quantity, is_archived
       FROM products WHERE id = ANY($1::uuid[])
      ORDER BY id
      ${lock ? 'FOR UPDATE' : ''}`,
    [ids],
  );
  const byId = new Map(products.rows.map((p) => [p.id, p]));

  const problems: ItemProblem[] = [];
  const lines: PricedLine[] = [];
  for (const productId of ids) {
    const qty = quantities.get(productId)!;
    const p = byId.get(productId);
    if (!p || p.store_id !== store.id || p.is_archived) {
      problems.push({ productId, reason: 'NOT_FOUND' });
      continue;
    }
    if (!p.is_available) {
      problems.push({ productId, reason: 'UNAVAILABLE' });
      continue;
    }
    if (p.stock_quantity !== null && p.stock_quantity < qty) {
      problems.push({ productId, reason: 'INSUFFICIENT_STOCK', available: p.stock_quantity });
      continue;
    }
    lines.push({
      productId,
      productName: p.name,
      unitPriceCentavos: p.price_centavos,
      quantity: qty,
      lineTotalCentavos: p.price_centavos * qty,
      trackedStock: p.stock_quantity !== null,
    });
  }

  if (problems.length > 0) {
    const first = problems[0]!;
    const name = byId.get(first.productId)?.name ?? 'An item';
    const message =
      first.reason === 'INSUFFICIENT_STOCK'
        ? `Only ${first.available} left of ${name}`
        : first.reason === 'UNAVAILABLE'
          ? `${name} is not available right now`
          : 'An item in your cart is no longer sold by this store';
    throw conflict('CART_INVALID', message, { items: problems });
  }

  const subtotal = lines.reduce((sum, l) => sum + l.lineTotalCentavos, 0);
  if (subtotal > MAX_SUBTOTAL_CENTAVOS) {
    throw new AppError(400, 'ORDER_TOO_LARGE', 'This order is above the maximum allowed amount');
  }

  return {
    store: { id: store.id, name: store.name, ownerUserId: store.owner_user_id },
    serviceArea: { id: sa.id, barangay: sa.barangay, municipality: sa.municipality, province: sa.province },
    lines,
    subtotalCentavos: subtotal,
    deliveryFeeCentavos: sa.delivery_fee_centavos,
    totalCentavos: subtotal + sa.delivery_fee_centavos,
  };
}

export function toQuote(p: PricedOrder) {
  return {
    store: { id: p.store.id, name: p.store.name },
    serviceArea: p.serviceArea,
    items: p.lines.map(({ trackedStock: _t, ...line }) => line),
    subtotalCentavos: p.subtotalCentavos,
    deliveryFeeCentavos: p.deliveryFeeCentavos,
    totalCentavos: p.totalCentavos,
    paymentMethod: 'COD' as const,
  };
}

async function findByIdempotencyKey(db: Db, customerId: string, key: string): Promise<string | null> {
  const { rows } = await db.query<{ id: string }>(
    'SELECT id FROM orders WHERE customer_id = $1 AND idempotency_key = $2',
    [customerId, key],
  );
  return rows[0]?.id ?? null;
}

async function insertOrder(tx: Tx, customerId: string, idempotencyKey: string, input: CheckoutInput, priced: PricedOrder) {
  const d = input.delivery;
  const { rows } = await tx.query<{ id: string; order_number: string }>(
    `INSERT INTO orders (customer_id, store_id, service_area_id, delivery_address_line, delivery_landmark,
                         delivery_instructions, contact_name, contact_phone, subtotal_centavos,
                         delivery_fee_centavos, total_centavos, payment_method, idempotency_key)
     VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, 'COD', $12)
     RETURNING id, order_number`,
    [
      customerId,
      priced.store.id,
      priced.serviceArea.id,
      d.addressLine,
      d.landmark ?? null,
      d.instructions ?? null,
      d.contactName,
      d.contactPhone,
      priced.subtotalCentavos,
      priced.deliveryFeeCentavos,
      priced.totalCentavos,
      idempotencyKey,
    ],
  );
  const order = rows[0]!;

  for (const line of priced.lines) {
    await tx.query(
      `INSERT INTO order_items (order_id, product_id, product_name, unit_price_centavos, quantity, line_total_centavos)
       VALUES ($1, $2, $3, $4, $5, $6)`,
      [order.id, line.productId, line.productName, line.unitPriceCentavos, line.quantity, line.lineTotalCentavos],
    );
    if (line.trackedStock) {
      await tx.query('UPDATE products SET stock_quantity = stock_quantity - $2 WHERE id = $1', [line.productId, line.quantity]);
    }
  }

  await tx.query(`INSERT INTO payments (order_id, method, amount_centavos, status) VALUES ($1, 'COD', $2, 'PENDING')`, [
    order.id,
    priced.totalCentavos,
  ]);
  await recordHistory(tx, order.id, null, 'PENDING_STORE_CONFIRMATION', { userId: customerId, role: 'CUSTOMER' }, null);
  await notifyUsers(tx, [priced.store.ownerUserId], {
    type: 'ORDER_RECEIVED',
    title: 'New order received',
    body: `Order ${order.order_number} is waiting for your confirmation.`,
    orderId: order.id,
  });
  return order.id;
}

/**
 * Places a COD order. The idempotency key makes retries safe: the same key
 * from the same customer always yields the same single order, including when
 * two identical requests race each other.
 */
export async function placeOrder(customerId: string, idempotencyKey: string, input: CheckoutInput) {
  const existing = await findByIdempotencyKey(pool, customerId, idempotencyKey);
  if (existing) return { created: false, order: await getOrderDetail(pool, existing) };

  try {
    const result = await withTransaction(async (tx) => {
      // Requests with the same key run one at a time; a retry waits for the
      // first attempt and then returns its order instead of re-validating the
      // cart (which could fail once that first order consumed the stock).
      await tx.query('SELECT pg_advisory_xact_lock(hashtextextended($1, 0))', [`checkout:${customerId}:${idempotencyKey}`]);
      const duplicate = await findByIdempotencyKey(tx, customerId, idempotencyKey);
      if (duplicate) return { created: false, orderId: duplicate };
      const priced = await priceOrder(tx, input, true);
      return { created: true, orderId: await insertOrder(tx, customerId, idempotencyKey, input, priced) };
    });
    return { created: result.created, order: await getOrderDetail(pool, result.orderId) };
  } catch (err) {
    if (isUniqueViolation(err, 'orders_idempotency_uq')) {
      const winner = await findByIdempotencyKey(pool, customerId, idempotencyKey);
      if (winner) return { created: false, order: await getOrderDetail(pool, winner) };
    }
    throw err;
  }
}
