import { Router } from 'express';
import { z } from 'zod';
import { env } from '../../config/env.js';
import { pool, withTransaction } from '../../db/pool.js';
import { authenticate, getAuth, loadOwnStore, requireRole } from '../../middleware/auth.js';
import { badRequest, conflict, notFound } from '../../lib/errors.js';
import { optionalPhone, optionalText, pagination, parse, parseId, text, uuid } from '../../lib/validation.js';
import { notifyActiveDispatchers, notifyAvailableRiders, notifyUsers } from '../notifications/notification.service.js';
import { getOrderDetailFor, listOrders } from '../orders/order.queries.js';
import { ACTIVE_STATUSES, FINAL_STATUSES, ORDER_STATUSES, applyTransition, lockOrder } from '../orders/workflow.js';
import { deleteImage, imageUpload, saveImage } from '../uploads/images.js';

/** Everything here is scoped to the store owned by the signed-in STORE user (req.storeId). */
export const storeRouter = Router();
storeRouter.use(authenticate, requireRole('STORE'), loadOwnStore);

const storeId = (req: { storeId?: string }) => req.storeId!;

// ---------------------------------------------------------------------------
// Store profile & dashboard
// ---------------------------------------------------------------------------

async function loadStoreProfile(id: string) {
  const { rows } = await pool.query<{
    id: string;
    name: string;
    is_open: boolean;
    is_participating: boolean;
    description: string | null;
    address_line: string | null;
    contact_phone: string | null;
    operating_hours: string | null;
    logo_url: string | null;
    barangay: string;
    municipality: string;
    commission_bps: number;
    min_order_centavos: number;
    commission_free_until: Date | null;
  }>(
    `SELECT s.id, s.name, s.is_open, s.is_participating, sp.description, sp.address_line, sp.contact_phone,
            sp.operating_hours, sp.logo_url, sa.barangay, sa.municipality,
            COALESCE(s.commission_bps, ps.default_commission_bps) AS commission_bps,
            COALESCE(s.min_order_centavos, ps.default_min_order_centavos) AS min_order_centavos,
            s.commission_free_until
       FROM stores s
       CROSS JOIN platform_settings ps
       JOIN service_areas sa ON sa.id = s.service_area_id
       LEFT JOIN store_profiles sp ON sp.store_id = s.id
      WHERE s.id = $1`,
    [id],
  );
  const s = rows[0]!;
  return {
    id: s.id,
    name: s.name,
    isOpen: s.is_open,
    isParticipating: s.is_participating,
    description: s.description,
    addressLine: s.address_line,
    contactPhone: s.contact_phone,
    operatingHours: s.operating_hours,
    logoUrl: s.logo_url,
    barangay: s.barangay,
    municipality: s.municipality,
    commissionBps: s.commission_bps,
    minOrderCentavos: s.min_order_centavos,
    commissionFreeUntil: s.commission_free_until ? s.commission_free_until.toISOString().slice(0, 10) : null,
  };
}

storeRouter.get('/me', async (req, res) => {
  res.json(await loadStoreProfile(storeId(req)));
});

/** Store owner sales & payout summary (Today, Last 7 days, All time) from delivered orders. */
storeRouter.get('/sales', async (req, res) => {
  const id = storeId(req);
  const { rows } = await pool.query<{
    today_orders: number;
    today_gross: number;
    today_commission: number;
    week_orders: number;
    week_gross: number;
    week_commission: number;
    all_orders: number;
    all_gross: number;
    all_commission: number;
  }>(
    `SELECT
        COUNT(*) FILTER (WHERE delivered_at >= date_trunc('day', now() AT TIME ZONE 'Asia/Manila') AT TIME ZONE 'Asia/Manila')::int AS today_orders,
        COALESCE(SUM(subtotal_centavos) FILTER (WHERE delivered_at >= date_trunc('day', now() AT TIME ZONE 'Asia/Manila') AT TIME ZONE 'Asia/Manila'), 0)::int AS today_gross,
        COALESCE(SUM(commission_centavos) FILTER (WHERE delivered_at >= date_trunc('day', now() AT TIME ZONE 'Asia/Manila') AT TIME ZONE 'Asia/Manila'), 0)::int AS today_commission,
        COUNT(*) FILTER (WHERE delivered_at >= now() - interval '7 days')::int AS week_orders,
        COALESCE(SUM(subtotal_centavos) FILTER (WHERE delivered_at >= now() - interval '7 days'), 0)::int AS week_gross,
        COALESCE(SUM(commission_centavos) FILTER (WHERE delivered_at >= now() - interval '7 days'), 0)::int AS week_commission,
        COUNT(*)::int AS all_orders,
        COALESCE(SUM(subtotal_centavos), 0)::int AS all_gross,
        COALESCE(SUM(commission_centavos), 0)::int AS all_commission
       FROM orders
      WHERE store_id = $1 AND status = 'DELIVERED'`,
    [id],
  );
  const r = rows[0]!;
  const bucket = (orders: number, gross: number, comm: number) => ({
    orderCount: orders,
    grossCentavos: gross,
    commissionCentavos: comm,
    netPayoutCentavos: gross - comm,
  });
  res.json({
    today: bucket(r.today_orders, r.today_gross, r.today_commission),
    week: bucket(r.week_orders, r.week_gross, r.week_commission),
    allTime: bucket(r.all_orders, r.all_gross, r.all_commission),
  });
});

const storeUpdateSchema = z.object({
  name: text(120).optional(),
  isOpen: z.boolean().optional(),
  description: optionalText(1000).optional(),
  addressLine: text(255).optional(),
  contactPhone: optionalPhone.optional(),
  operatingHours: optionalText(200).optional(),
});

storeRouter.patch('/me', async (req, res) => {
  const input = parse(storeUpdateSchema, req.body);
  const id = storeId(req);
  await withTransaction(async (tx) => {
    if (input.name !== undefined || input.isOpen !== undefined) {
      await tx.query('UPDATE stores SET name = COALESCE($2, name), is_open = COALESCE($3, is_open) WHERE id = $1', [
        id,
        input.name ?? null,
        input.isOpen ?? null,
      ]);
    }
    const sets: string[] = [];
    const params: unknown[] = [id];
    const maybeSet = (column: string, value: unknown) => {
      if (value === undefined) return;
      params.push(value);
      sets.push(`${column} = $${params.length}`);
    };
    maybeSet('description', input.description);
    maybeSet('address_line', input.addressLine);
    maybeSet('contact_phone', input.contactPhone);
    maybeSet('operating_hours', input.operatingHours);
    if (sets.length > 0) {
      const { rowCount } = await tx.query(`UPDATE store_profiles SET ${sets.join(', ')} WHERE store_id = $1`, params);
      if (rowCount === 0) {
        if (!input.addressLine) throw badRequest('Store address is required', { fields: { addressLine: 'Required' } });
        await tx.query(
          `INSERT INTO store_profiles (store_id, description, address_line, contact_phone, operating_hours)
           VALUES ($1, $2, $3, $4, $5)`,
          [id, input.description ?? null, input.addressLine, input.contactPhone ?? null, input.operatingHours ?? null],
        );
      }
    }
  });
  res.json(await loadStoreProfile(id));
});

storeRouter.post('/me/logo', imageUpload, async (req, res) => {
  const id = storeId(req);
  const url = await saveImage(req.file, 'stores');
  const previous = await pool.query<{ logo_url: string | null }>('SELECT logo_url FROM store_profiles WHERE store_id = $1', [id]);
  const { rowCount } = await pool.query('UPDATE store_profiles SET logo_url = $2 WHERE store_id = $1', [id, url]);
  if (rowCount === 0) {
    await deleteImage(url);
    throw badRequest('Complete the store profile (address) before adding a logo');
  }
  await deleteImage(previous.rows[0]?.logo_url);
  res.json(await loadStoreProfile(id));
});

storeRouter.get('/dashboard', async (req, res) => {
  const id = storeId(req);
  const [counts, today] = await Promise.all([
    pool.query<{ status: string; count: number }>(
      `SELECT status, count(*) AS count FROM orders
        WHERE store_id = $1 AND status = ANY($2::order_status[])
        GROUP BY status`,
      [id, ACTIVE_STATUSES],
    ),
    pool.query<{ delivered: number; declined: number; sales: number; commission: number }>(
      `SELECT count(*) FILTER (WHERE status = 'DELIVERED') AS delivered,
              count(*) FILTER (WHERE status = 'DECLINED_BY_STORE') AS declined,
              COALESCE(sum(subtotal_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS sales,
              COALESCE(sum(commission_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS commission
         FROM orders
        WHERE store_id = $1
          AND COALESCE(delivered_at, declined_at) >= (date_trunc('day', now() AT TIME ZONE $2) AT TIME ZONE $2)`,
      [id, env.appTimezone],
    ),
  ]);
  const byStatus = Object.fromEntries(ACTIVE_STATUSES.map((s) => [s, 0])) as Record<string, number>;
  for (const row of counts.rows) byStatus[row.status] = row.count;
  const t = today.rows[0]!;
  res.json({
    activeByStatus: byStatus,
    today: {
      deliveredCount: t.delivered,
      declinedCount: t.declined,
      deliveredSalesCentavos: t.sales,
      commissionCentavos: t.commission,
      netSalesCentavos: t.sales - t.commission,
    },
    store: await loadStoreProfile(id),
  });
});

// ---------------------------------------------------------------------------
// Categories
// ---------------------------------------------------------------------------

const categorySchema = z.object({ name: text(60), sortOrder: z.number().int().min(0).max(9999).optional() });

storeRouter.get('/categories', async (req, res) => {
  const { rows } = await pool.query<{ id: string; name: string; sort_order: number; product_count: number }>(
    `SELECT c.id, c.name, c.sort_order,
            (SELECT count(*) FROM products p WHERE p.category_id = c.id AND NOT p.is_archived) AS product_count
       FROM product_categories c WHERE c.store_id = $1 ORDER BY c.sort_order, c.name`,
    [storeId(req)],
  );
  res.json({ items: rows.map((c) => ({ id: c.id, name: c.name, sortOrder: c.sort_order, productCount: c.product_count })) });
});

storeRouter.post('/categories', async (req, res) => {
  const input = parse(categorySchema, req.body);
  try {
    const { rows } = await pool.query<{ id: string; name: string; sort_order: number }>(
      'INSERT INTO product_categories (store_id, name, sort_order) VALUES ($1, $2, $3) RETURNING id, name, sort_order',
      [storeId(req), input.name, input.sortOrder ?? 0],
    );
    const c = rows[0]!;
    res.status(201).json({ id: c.id, name: c.name, sortOrder: c.sort_order, productCount: 0 });
  } catch (err) {
    if ((err as { code?: string }).code === '23505') throw conflict('CATEGORY_EXISTS', 'You already have a category with this name');
    throw err;
  }
});

storeRouter.patch('/categories/:id', async (req, res) => {
  const id = parseId(req.params.id, 'Category');
  const input = parse(categorySchema.partial(), req.body);
  try {
    const { rows } = await pool.query<{ id: string; name: string; sort_order: number }>(
      `UPDATE product_categories SET name = COALESCE($3, name), sort_order = COALESCE($4, sort_order)
        WHERE id = $1 AND store_id = $2 RETURNING id, name, sort_order`,
      [id, storeId(req), input.name ?? null, input.sortOrder ?? null],
    );
    const c = rows[0];
    if (!c) throw notFound('Category not found');
    res.json({ id: c.id, name: c.name, sortOrder: c.sort_order });
  } catch (err) {
    if ((err as { code?: string }).code === '23505') throw conflict('CATEGORY_EXISTS', 'You already have a category with this name');
    throw err;
  }
});

storeRouter.delete('/categories/:id', async (req, res) => {
  const id = parseId(req.params.id, 'Category');
  // Products in the category are kept and become uncategorized (ON DELETE SET NULL).
  const { rowCount } = await pool.query('DELETE FROM product_categories WHERE id = $1 AND store_id = $2', [id, storeId(req)]);
  if (rowCount === 0) throw notFound('Category not found');
  res.status(204).end();
});

// ---------------------------------------------------------------------------
// Products
// ---------------------------------------------------------------------------

interface ProductRow {
  id: string;
  name: string;
  description: string | null;
  price_centavos: number;
  image_url: string | null;
  is_available: boolean;
  stock_quantity: number | null;
  category_id: string | null;
  category_name: string | null;
  updated_at: Date;
}

const toProduct = (p: ProductRow) => ({
  id: p.id,
  name: p.name,
  description: p.description,
  priceCentavos: p.price_centavos,
  imageUrl: p.image_url,
  isAvailable: p.is_available,
  stockQuantity: p.stock_quantity,
  categoryId: p.category_id,
  categoryName: p.category_name,
  updatedAt: p.updated_at,
});

const PRODUCT_SELECT = `
  SELECT p.id, p.name, p.description, p.price_centavos, p.image_url, p.is_available, p.stock_quantity,
         p.category_id, c.name AS category_name, p.updated_at
    FROM products p LEFT JOIN product_categories c ON c.id = p.category_id`;

async function loadProduct(id: string, store: string) {
  const { rows } = await pool.query<ProductRow>(`${PRODUCT_SELECT} WHERE p.id = $1 AND p.store_id = $2 AND NOT p.is_archived`, [
    id,
    store,
  ]);
  const p = rows[0];
  if (!p) throw notFound('Product not found');
  return p;
}

async function assertOwnCategory(categoryId: string | null | undefined, store: string) {
  if (!categoryId) return;
  const { rowCount } = await pool.query('SELECT 1 FROM product_categories WHERE id = $1 AND store_id = $2', [categoryId, store]);
  if (rowCount === 0) throw badRequest('Category not found', { fields: { categoryId: 'Not one of your categories' } });
}

const productSchema = z.object({
  name: text(120),
  description: optionalText(1000),
  priceCentavos: z.number().int('Price must be in whole centavos').min(1, 'Price must be greater than zero').max(10_000_000),
  categoryId: uuid.nullish(),
  isAvailable: z.boolean().default(true),
  stockQuantity: z.number().int().min(0).max(100_000).nullish(),
});

const productUpdateSchema = z.object({
  name: text(120).optional(),
  description: optionalText(1000).optional(),
  priceCentavos: z.number().int().min(1).max(10_000_000).optional(),
  categoryId: uuid.nullable().optional(),
  isAvailable: z.boolean().optional(),
  stockQuantity: z.number().int().min(0).max(100_000).nullable().optional(),
});

storeRouter.get('/products', async (req, res) => {
  const { rows } = await pool.query<ProductRow>(
    `${PRODUCT_SELECT} WHERE p.store_id = $1 AND NOT p.is_archived ORDER BY c.sort_order NULLS LAST, c.name NULLS LAST, p.name`,
    [storeId(req)],
  );
  res.json({ items: rows.map(toProduct) });
});

storeRouter.get('/products/:id', async (req, res) => {
  res.json(toProduct(await loadProduct(parseId(req.params.id, 'Product'), storeId(req))));
});

storeRouter.post('/products', async (req, res) => {
  const input = parse(productSchema, req.body);
  const store = storeId(req);
  await assertOwnCategory(input.categoryId, store);
  const { rows } = await pool.query<{ id: string }>(
    `INSERT INTO products (store_id, category_id, name, description, price_centavos, is_available, stock_quantity)
     VALUES ($1, $2, $3, $4, $5, $6, $7) RETURNING id`,
    [store, input.categoryId ?? null, input.name, input.description ?? null, input.priceCentavos, input.isAvailable, input.stockQuantity ?? null],
  );
  res.status(201).json(toProduct(await loadProduct(rows[0]!.id, store)));
});

storeRouter.patch('/products/:id', async (req, res) => {
  const id = parseId(req.params.id, 'Product');
  const store = storeId(req);
  const input = parse(productUpdateSchema, req.body);
  await assertOwnCategory(input.categoryId, store);

  const sets: string[] = [];
  const params: unknown[] = [id, store];
  const maybeSet = (column: string, value: unknown) => {
    if (value === undefined) return;
    params.push(value);
    sets.push(`${column} = $${params.length}`);
  };
  maybeSet('name', input.name);
  maybeSet('description', input.description);
  maybeSet('price_centavos', input.priceCentavos);
  maybeSet('category_id', input.categoryId);
  maybeSet('is_available', input.isAvailable);
  maybeSet('stock_quantity', input.stockQuantity);
  if (sets.length > 0) {
    const { rowCount } = await pool.query(
      `UPDATE products SET ${sets.join(', ')} WHERE id = $1 AND store_id = $2 AND NOT is_archived`,
      params,
    );
    if (rowCount === 0) throw notFound('Product not found');
  }
  res.json(toProduct(await loadProduct(id, store)));
});

/** Removing a product archives it; past orders keep pointing at it. */
storeRouter.delete('/products/:id', async (req, res) => {
  const id = parseId(req.params.id, 'Product');
  const { rowCount } = await pool.query(
    'UPDATE products SET is_archived = true, is_available = false WHERE id = $1 AND store_id = $2 AND NOT is_archived',
    [id, storeId(req)],
  );
  if (rowCount === 0) throw notFound('Product not found');
  res.status(204).end();
});

storeRouter.post('/products/:id/image', imageUpload, async (req, res) => {
  const id = parseId(req.params.id, 'Product');
  const store = storeId(req);
  const existing = await loadProduct(id, store);
  const url = await saveImage(req.file, 'products');
  await pool.query('UPDATE products SET image_url = $3 WHERE id = $1 AND store_id = $2', [id, store, url]);
  await deleteImage(existing.image_url);
  res.json(toProduct(await loadProduct(id, store)));
});

// ---------------------------------------------------------------------------
// Orders
// ---------------------------------------------------------------------------

const orderListQuery = pagination.extend({
  scope: z.enum(['active', 'history', 'all']).default('active'),
  status: z.enum(ORDER_STATUSES).optional(),
});

storeRouter.get('/orders', async (req, res) => {
  const q = parse(orderListQuery, req.query);
  const statuses = q.status ? [q.status] : q.scope === 'active' ? ACTIVE_STATUSES : q.scope === 'history' ? FINAL_STATUSES : undefined;
  const items = await listOrders(pool, {
    storeId: storeId(req),
    statuses,
    oldestFirst: q.scope === 'active' && !q.status ? true : q.status ? ACTIVE_STATUSES.includes(q.status) : false,
    limit: q.limit,
    offset: q.offset,
  });
  res.json({ items });
});

storeRouter.get('/orders/:id', async (req, res) => {
  const order = await getOrderDetailFor(pool, parseId(req.params.id, 'Order'), 'STORE');
  if (order.store.id !== storeId(req)) throw notFound('Order not found');
  res.json(order);
});

storeRouter.post('/orders/:id/accept', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const actor = { userId: getAuth(req).userId, role: 'STORE' as const };
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId, { storeId: storeId(req) });
    await applyTransition(tx, order, 'PREPARING', actor);
    await notifyUsers(tx, [order.customer_id], {
      type: 'ORDER_ACCEPTED',
      title: 'Order accepted',
      body: `The store accepted order ${order.order_number} and is preparing it.`,
      orderId,
    });
  });
  res.json(await getOrderDetailFor(pool, orderId, 'STORE'));
});

const declineSchema = z.object({ reason: text(300, 3) });

storeRouter.post('/orders/:id/decline', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const { reason } = parse(declineSchema, req.body);
  const actor = { userId: getAuth(req).userId, role: 'STORE' as const };
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId, { storeId: storeId(req) });
    await applyTransition(tx, order, 'DECLINED_BY_STORE', actor, { declineReason: reason });
    // Return reserved stock and void the COD payment record.
    await tx.query(
      `UPDATE products p SET stock_quantity = p.stock_quantity + oi.quantity
         FROM order_items oi
        WHERE oi.order_id = $1 AND oi.product_id = p.id AND p.stock_quantity IS NOT NULL`,
      [orderId],
    );
    await tx.query(`UPDATE payments SET status = 'VOIDED' WHERE order_id = $1 AND status = 'PENDING'`, [orderId]);
    await notifyUsers(tx, [order.customer_id], {
      type: 'ORDER_DECLINED',
      title: 'Order declined',
      body: `Sorry, the store declined order ${order.order_number}: ${reason}`,
      orderId,
    });
  });
  res.json(await getOrderDetailFor(pool, orderId, 'STORE'));
});

storeRouter.post('/orders/:id/ready', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const actor = { userId: getAuth(req).userId, role: 'STORE' as const };
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId, { storeId: storeId(req) });
    await applyTransition(tx, order, 'READY_FOR_PICKUP', actor);
    await notifyActiveDispatchers(tx, {
      type: 'ORDER_READY',
      title: 'Order ready for rider assignment',
      body: `Order ${order.order_number} is ready for pickup. Riders have been notified.`,
      orderId,
    });
    await notifyAvailableRiders(tx, {
      type: 'ORDER_READY',
      title: 'New delivery ready to claim!',
      body: `Order ${order.order_number} is ready for pickup. Open Deliveries to accept.`,
      orderId,
    });
    await notifyUsers(tx, [order.customer_id], {
      type: 'ORDER_READY',
      title: 'Order is ready',
      body: `Order ${order.order_number} is ready. We are assigning a rider.`,
      orderId,
    });
  });
  res.json(await getOrderDetailFor(pool, orderId, 'STORE'));
});
