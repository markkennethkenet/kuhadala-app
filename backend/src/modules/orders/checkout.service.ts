import { env } from '../../config/env.js';
import { type Db, type Tx, isUniqueViolation, pool, withTransaction } from '../../db/pool.js';
import { AppError, conflict, forbidden, notFound } from '../../lib/errors.js';
import { peso } from '../../lib/money.js';
import { type MoneySplit, type PlatformSettings, getSettings, splitOrderMoney } from '../business/settings.js';
import { notifyUsers } from '../notifications/notification.service.js';
import { createPaymongoGcashCheckout } from '../payments/paymongo.js';
import { getOrderDetail } from './order.queries.js';
import { recordHistory } from './workflow.js';

export type PaymentMethod = 'COD' | 'GCASH';

export interface CheckoutInput {
  storeId: string;
  items: { productId: string; quantity: number }[];
  paymentMethod?: PaymentMethod;
  gcashReferenceNumber?: string | null;
  quickStopNote?: string | null;
  isGift?: boolean;
  giftSenderName?: string | null;
  giftMessage?: string | null;
  delivery: {
    serviceAreaId: string;
    addressLine: string;
    landmark?: string | null;
    instructions?: string | null;
    contactName: string;
    contactPhone: string;
    latitude?: number | null;
    longitude?: number | null;
  };
}

const MAX_SUBTOTAL_CENTAVOS = 10_000_000; // PHP 100,000 per order
const MAX_QUANTITY_PER_ITEM = 99;
const QUICK_STOP_FEE_CENTAVOS = 1500; // ₱15 Hapit / Quick Stop add-on
const QUICK_STOP_RIDER_CUT = 1000;    // ₱10 to rider
const QUICK_STOP_PLATFORM_CUT = 500;  // ₱5 to Kuhadala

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
  quickStopFeeCentavos: number;
  quickStopNote: string | null;
  sukiFreeDelivery: boolean;
  isGift: boolean;
  giftSenderName: string | null;
  giftMessage: string | null;
  totalCentavos: number;
  minOrderCentavos: number;
  paymentMethod: PaymentMethod;
  split: MoneySplit;
}

type ItemProblem = { productId: string; reason: 'NOT_FOUND' | 'UNAVAILABLE' | 'INSUFFICIENT_STOCK'; available?: number };

/**
 * Validates a cart against the current database state and prices it. Prices
 * always come from the database; the client only sends product ids and
 * quantities. With lock=true the product rows stay locked until the
 * surrounding transaction ends, so stock cannot change between check and
 * decrement.
 */
export async function priceOrder(db: Db, input: CheckoutInput, lock: boolean, customerId?: string): Promise<PricedOrder> {
  const settings = await getSettings(db);
  // Delivery must be to an active barangay in the configured municipality.
  const area = await db.query<{
    id: string;
    barangay: string;
    municipality: string;
    province: string;
    delivery_fee_centavos: number;
    distance_km: string | number;
    is_active: boolean;
  }>('SELECT id, barangay, municipality, province, delivery_fee_centavos, distance_km, is_active FROM service_areas WHERE id = $1', [
    input.delivery.serviceAreaId,
  ]);
  const sa = area.rows[0];
  if (!sa || !sa.is_active || sa.municipality !== env.serviceMunicipality || sa.province !== env.serviceProvince) {
    throw new AppError(400, 'OUTSIDE_SERVICE_AREA', `Delivery is only available within ${env.serviceMunicipality}, ${env.serviceProvince}`);
  }
  if (Number(sa.distance_km) > settings.maxDeliveryDistanceKm) {
    throw new AppError(
      400,
      'OUTSIDE_DELIVERY_RANGE',
      `Delivery is currently limited to within ${settings.maxDeliveryDistanceKm} km of Poblacion.`,
    );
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
    commission_bps: number | null;
    min_order_centavos: number | null;
    commission_free: boolean;
  }>(
    `SELECT s.id, s.name, s.owner_user_id, s.is_participating, s.is_open,
            sa.is_active AS area_active, sa.municipality, sa.province, u.is_active AS owner_active,
            s.commission_bps, s.min_order_centavos,
            COALESCE(s.commission_free_until >= (now() AT TIME ZONE $2)::date, false) AS commission_free
       FROM stores s
       JOIN service_areas sa ON sa.id = s.service_area_id
       JOIN users u ON u.id = s.owner_user_id
      WHERE s.id = $1
      ${lock ? 'FOR SHARE OF s' : ''}`,
    [input.storeId, env.appTimezone],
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

  const minOrderCentavos = store.min_order_centavos ?? settings.defaultMinOrderCentavos;
  if (subtotal < minOrderCentavos) {
    throw new AppError(
      400,
      'BELOW_MINIMUM_ORDER',
      `The minimum order at ${store.name} is ${peso(minOrderCentavos)}. Add ${peso(minOrderCentavos - subtotal)} more.`,
      { minOrderCentavos, shortByCentavos: minOrderCentavos - subtotal },
    );
  }

  const commissionBps = store.commission_free ? 0 : (store.commission_bps ?? settings.defaultCommissionBps);
  const split = splitOrderMoney(subtotal, sa.delivery_fee_centavos, commissionBps, settings.platformDeliveryCutCentavos);
  const paymentMethod: PaymentMethod = input.paymentMethod ?? 'COD';
  if (paymentMethod === 'GCASH' && !settings.gcashEnabled) {
    throw new AppError(400, 'GCASH_DISABLED', 'GCash payments are not available right now. Please use Cash on Delivery.');
  }

  const isGift = Boolean(input.isGift);
  if (isGift && paymentMethod !== 'GCASH') {
    throw new AppError(400, 'GIFT_REQUIRES_GCASH', 'Padala sa Balay (Gift) orders must be paid via GCash.');
  }

  const quickStopNote = input.quickStopNote?.trim() || null;
  const quickStopFeeCentavos = quickStopNote ? QUICK_STOP_FEE_CENTAVOS : 0;
  if (quickStopFeeCentavos > 0) {
    split.riderEarningCentavos += QUICK_STOP_RIDER_CUT;
    split.platformFeeCentavos += QUICK_STOP_PLATFORM_CUT;
  }

  let sukiFreeDelivery = false;
  if (customerId) {
    const sukiRes = await db.query<{ suki_stamps: number }>(
      'SELECT suki_stamps FROM customer_profiles WHERE user_id = $1',
      [customerId],
    );
    if ((sukiRes.rows[0]?.suki_stamps ?? 0) >= 5) {
      sukiFreeDelivery = true;
    }
  }
  const effectiveDeliveryFee = sukiFreeDelivery ? 0 : sa.delivery_fee_centavos;

  return {
    store: { id: store.id, name: store.name, ownerUserId: store.owner_user_id },
    serviceArea: { id: sa.id, barangay: sa.barangay, municipality: sa.municipality, province: sa.province },
    lines,
    subtotalCentavos: subtotal,
    deliveryFeeCentavos: effectiveDeliveryFee,
    quickStopFeeCentavos,
    quickStopNote,
    sukiFreeDelivery,
    isGift,
    giftSenderName: isGift ? input.giftSenderName?.trim() || null : null,
    giftMessage: isGift ? input.giftMessage?.trim() || null : null,
    totalCentavos: subtotal + effectiveDeliveryFee + quickStopFeeCentavos,
    minOrderCentavos,
    paymentMethod,
    split,
  };
}

/**
 * COD risk rules for the customer placing the order: customers with too many
 * failed deliveries are blocked, and new customers have an order total limit.
 */
export async function assertCustomerCanOrder(db: Db, customerId: string, totalCentavos: number, settings?: PlatformSettings) {
  const s = settings ?? (await getSettings(db));
  const { rows } = await db.query<{ failed: number; delivered: number }>(
    `SELECT count(*) FILTER (WHERE o.status = 'FAILED_DELIVERY'
                               AND o.failed_at > COALESCE(cp.strikes_cleared_at, '-infinity')) AS failed,
            count(*) FILTER (WHERE o.status = 'DELIVERED') AS delivered
       FROM users u
       LEFT JOIN customer_profiles cp ON cp.user_id = u.id
       LEFT JOIN orders o ON o.customer_id = u.id
      WHERE u.id = $1`,
    [customerId],
  );
  const r = rows[0] ?? { failed: 0, delivered: 0 };
  if (s.maxFailedDeliveries > 0 && r.failed >= s.maxFailedDeliveries) {
    throw forbidden(
      'Cash on delivery is paused for your account because of failed deliveries. Please contact Kuhadala support.',
      'COD_BLOCKED',
    );
  }
  if (s.newCustomerOrderLimitCentavos > 0 && r.delivered < s.newCustomerDeliveredThreshold && totalCentavos > s.newCustomerOrderLimitCentavos) {
    throw new AppError(
      400,
      'NEW_CUSTOMER_LIMIT',
      `For your first orders the limit is ${peso(s.newCustomerOrderLimitCentavos)}. It goes away after ${s.newCustomerDeliveredThreshold} completed orders.`,
      { limitCentavos: s.newCustomerOrderLimitCentavos },
    );
  }
}

export function toQuote(p: PricedOrder) {
  return {
    store: { id: p.store.id, name: p.store.name },
    serviceArea: p.serviceArea,
    items: p.lines.map(({ trackedStock: _t, ...line }) => line),
    subtotalCentavos: p.subtotalCentavos,
    deliveryFeeCentavos: p.deliveryFeeCentavos,
    quickStopFeeCentavos: p.quickStopFeeCentavos,
    sukiFreeDelivery: p.sukiFreeDelivery,
    totalCentavos: p.totalCentavos,
    minOrderCentavos: p.minOrderCentavos,
    paymentMethod: p.paymentMethod,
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
  const isGcash = priced.paymentMethod === 'GCASH';
  const isPaymongo = isGcash && Boolean(env.paymongoSecretKey);
  const ref = input.gcashReferenceNumber?.trim() || null;
  if (isGcash && !isPaymongo && (!ref || ref.length < 6)) {
    throw new AppError(
      400,
      'GCASH_REFERENCE_REQUIRED',
      'Enter your GCash reference number (at least 6 characters) after sending payment.',
      { fields: { gcashReferenceNumber: 'Enter your GCash reference number' } },
    );
  }

  const { rows } = await tx.query<{ id: string; order_number: string }>(
    `INSERT INTO orders (customer_id, store_id, service_area_id, delivery_address_line, delivery_landmark,
                         delivery_instructions, contact_name, contact_phone, subtotal_centavos,
                         delivery_fee_centavos, total_centavos, payment_method, idempotency_key,
                         commission_bps, commission_centavos, platform_fee_centavos, rider_earning_centavos,
                         quick_stop_note, quick_stop_fee_centavos, is_gift, gift_sender_name, gift_message, suki_free_delivery,
                         delivery_lat, delivery_lng)
     VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16, $17, $18, $19, $20, $21, $22, $23, $24, $25)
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
      priced.paymentMethod,
      idempotencyKey,
      priced.split.commissionBps,
      priced.split.commissionCentavos,
      priced.split.platformFeeCentavos,
      priced.split.riderEarningCentavos,
      priced.quickStopNote,
      priced.quickStopFeeCentavos,
      priced.isGift,
      priced.giftSenderName,
      priced.giftMessage,
      priced.sukiFreeDelivery,
      d.latitude ?? null,
      d.longitude ?? null,
    ],
  );
  const order = rows[0]!;
  if (priced.sukiFreeDelivery) {
    await tx.query('UPDATE customer_profiles SET suki_stamps = 0 WHERE user_id = $1', [customerId]);
  }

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

  const provider = isGcash ? (isPaymongo ? 'PAYMONGO' : 'DIRECT') : null;
  await tx.query(
    `INSERT INTO payments (order_id, method, amount_centavos, status, provider, reference_number)
     VALUES ($1, $2, $3, 'PENDING', $4, $5)`,
    [order.id, priced.paymentMethod, priced.totalCentavos, provider, isGcash && !isPaymongo ? ref : null],
  );
  await recordHistory(tx, order.id, null, 'PENDING_STORE_CONFIRMATION', { userId: customerId, role: 'CUSTOMER' }, null);
  await notifyUsers(tx, [priced.store.ownerUserId], {
    type: 'ORDER_RECEIVED',
    title: 'New order received',
    body: `Order ${order.order_number} (${priced.paymentMethod}) is waiting for your confirmation.`,
    orderId: order.id,
  });
  return { orderId: order.id, orderNumber: order.order_number, needsPaymongo: isPaymongo, totalCentavos: priced.totalCentavos, storeName: priced.store.name };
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
      const priced = await priceOrder(tx, input, true, customerId);
      if (priced.paymentMethod === 'COD') {
        await assertCustomerCanOrder(tx, customerId, priced.totalCentavos);
      }
      const inserted = await insertOrder(tx, customerId, idempotencyKey, input, priced);
      return { created: true, ...inserted };
    });
    if (result.created && 'needsPaymongo' in result && result.needsPaymongo) {
      const session = await createPaymongoGcashCheckout({
        orderId: result.orderId,
        orderNumber: result.orderNumber,
        amountCentavos: result.totalCentavos,
        description: `Order from ${result.storeName}`,
        customerName: input.delivery.contactName,
        customerPhone: input.delivery.contactPhone,
      });
      await pool.query(
        'UPDATE payments SET provider_session_id = $2, checkout_url = $3 WHERE order_id = $1',
        [result.orderId, session.sessionId, session.checkoutUrl],
      );
    }
    return { created: result.created, order: await getOrderDetail(pool, result.orderId) };
  } catch (err) {
    if (isUniqueViolation(err, 'orders_idempotency_uq')) {
      const winner = await findByIdempotencyKey(pool, customerId, idempotencyKey);
      if (winner) return { created: false, order: await getOrderDetail(pool, winner) };
    }
    throw err;
  }
}
