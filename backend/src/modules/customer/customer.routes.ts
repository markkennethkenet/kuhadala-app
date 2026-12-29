import { Router } from 'express';
import { z } from 'zod';
import { pool, withTransaction } from '../../db/pool.js';
import { authenticate, getAuth, requireRole } from '../../middleware/auth.js';
import { badRequest, notFound } from '../../lib/errors.js';
import { optionalText, pagination, parse, parseId, phone, text, uuid } from '../../lib/validation.js';
import { assertCustomerCanOrder, placeOrder, priceOrder, toQuote } from '../orders/checkout.service.js';
import { cancelOrder } from '../orders/order.actions.js';
import { forRole, getOrderDetailFor, listOrders } from '../orders/order.queries.js';
import { ACTIVE_STATUSES, FINAL_STATUSES, lockOrder } from '../orders/workflow.js';

export const customerRouter = Router();
customerRouter.use(authenticate, requireRole('CUSTOMER'));

const checkoutSchema = z.object({
  storeId: uuid,
  paymentMethod: z.enum(['COD', 'GCASH']).default('COD'),
  gcashReferenceNumber: optionalText(80),
  quickStopNote: optionalText(200),
  isGift: z.boolean().optional(),
  giftSenderName: optionalText(120),
  giftMessage: optionalText(300),
  items: z
    .array(z.object({ productId: uuid, quantity: z.number().int().min(1).max(99) }))
    .min(1, 'Your cart is empty')
    .max(50, 'Too many different items in one order'),
  delivery: z.object({
    serviceAreaId: uuid,
    addressLine: text(255),
    landmark: optionalText(255),
    instructions: optionalText(500),
    contactName: text(120),
    contactPhone: phone,
    latitude: z.number().min(-90).max(90).nullable().optional(),
    longitude: z.number().min(-180).max(180).nullable().optional(),
  }),
});

const profileUpdateSchema = z.object({
  fullName: text(120).optional(),
  phone: phone.optional(),
  defaultServiceAreaId: uuid.nullable().optional(),
  defaultAddressLine: optionalText(255).optional(),
  defaultLandmark: optionalText(255).optional(),
  defaultLatitude: z.number().min(-90).max(90).nullable().optional(),
  defaultLongitude: z.number().min(-180).max(180).nullable().optional(),
});

const orderListQuery = pagination.extend({
  scope: z.enum(['active', 'history', 'all']).default('all'),
});

async function loadProfile(userId: string) {
  const { rows } = await pool.query<{
    id: string;
    email: string;
    full_name: string;
    phone: string | null;
    default_service_area_id: string | null;
    default_address_line: string | null;
    default_landmark: string | null;
    default_lat: number | null;
    default_lng: number | null;
    barangay: string | null;
    suki_stamps: number | null;
  }>(
    `SELECT u.id, u.email, u.full_name, u.phone, cp.default_service_area_id, cp.default_address_line,
            cp.default_landmark, cp.default_lat, cp.default_lng, sa.barangay, COALESCE(cp.suki_stamps, 0) AS suki_stamps
       FROM users u
       LEFT JOIN customer_profiles cp ON cp.user_id = u.id
       LEFT JOIN service_areas sa ON sa.id = cp.default_service_area_id
      WHERE u.id = $1`,
    [userId],
  );
  const r = rows[0];
  if (!r) throw notFound('Profile not found');
  const sukiStamps = Number(r.suki_stamps ?? 0);
  return {
    id: r.id,
    email: r.email,
    fullName: r.full_name,
    phone: r.phone,
    defaultServiceAreaId: r.default_service_area_id,
    defaultServiceAreaName: r.barangay,
    defaultAddressLine: r.default_address_line,
    defaultLandmark: r.default_landmark,
    defaultLatitude: r.default_lat,
    defaultLongitude: r.default_lng,
    sukiStamps,
    sukiFreeDeliveryReady: sukiStamps >= 5,
  };
}

customerRouter.get('/me/profile', async (req, res) => {
  res.json(await loadProfile(getAuth(req).userId));
});

customerRouter.patch('/me/profile', async (req, res) => {
  const userId = getAuth(req).userId;
  const input = parse(profileUpdateSchema, req.body);

  if (input.defaultServiceAreaId) {
    const area = await pool.query('SELECT 1 FROM service_areas WHERE id = $1 AND is_active', [input.defaultServiceAreaId]);
    if (area.rowCount === 0) throw badRequest('Choose a barangay we deliver to', { fields: { defaultServiceAreaId: 'Not deliverable' } });
  }

  await pool.query(
    `UPDATE users SET full_name = COALESCE($2, full_name), phone = COALESCE($3, phone) WHERE id = $1`,
    [userId, input.fullName ?? null, input.phone ?? null],
  );
  // Columns are only touched when the field was sent; null clears a value.
  const sets: string[] = [];
  const params: unknown[] = [userId];
  const maybeSet = (column: string, value: unknown) => {
    if (value === undefined) return;
    params.push(value);
    sets.push(`${column} = $${params.length}`);
  };
  maybeSet('default_service_area_id', input.defaultServiceAreaId);
  maybeSet('default_address_line', input.defaultAddressLine);
  maybeSet('default_landmark', input.defaultLandmark);
  maybeSet('default_lat', input.defaultLatitude);
  maybeSet('default_lng', input.defaultLongitude);
  if (sets.length > 0) {
    await pool.query(
      `INSERT INTO customer_profiles (user_id) VALUES ($1) ON CONFLICT (user_id) DO NOTHING`,
      [userId],
    );
    await pool.query(`UPDATE customer_profiles SET ${sets.join(', ')} WHERE user_id = $1`, params);
  }
  res.json(await loadProfile(userId));
});

/** Server-side price check for the order review screen. Nothing is reserved or saved. */
customerRouter.post('/orders/preview', async (req, res) => {
  const input = parse(checkoutSchema, req.body);
  const priced = await priceOrder(pool, input, false, getAuth(req).userId);
  if (priced.paymentMethod === 'COD') {
    await assertCustomerCanOrder(pool, getAuth(req).userId, priced.totalCentavos);
  }
  res.json(toQuote(priced));
});

customerRouter.post('/orders', async (req, res) => {
  const key = req.header('Idempotency-Key');
  if (!key || !uuid.safeParse(key).success) {
    throw badRequest('An Idempotency-Key header (UUID) is required to place an order', undefined, 'IDEMPOTENCY_KEY_REQUIRED');
  }
  const input = parse(checkoutSchema, req.body);
  const result = await placeOrder(getAuth(req).userId, key, input);
  res.status(result.created ? 201 : 200).json(forRole(result.order, 'CUSTOMER'));
});

customerRouter.get('/orders', async (req, res) => {
  const q = parse(orderListQuery, req.query);
  const statuses = q.scope === 'active' ? ACTIVE_STATUSES : q.scope === 'history' ? FINAL_STATUSES : undefined;
  const items = await listOrders(pool, { customerId: getAuth(req).userId, statuses, limit: q.limit, offset: q.offset });
  res.json({ items });
});

customerRouter.get('/orders/:id', async (req, res) => {
  const order = await getOrderDetailFor(pool, parseId(req.params.id, 'Order'), 'CUSTOMER');
  if (order.customer.id !== getAuth(req).userId) throw notFound('Order not found');
  res.json(order);
});

const cancelSchema = z.object({ reason: optionalText(300).optional() });

/** Customers can cancel only while the store has not accepted the order yet. */
customerRouter.post('/orders/:id/cancel', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const { reason } = parse(cancelSchema, req.body ?? {});
  const userId = getAuth(req).userId;
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId);
    if (order.customer_id !== userId) throw notFound('Order not found');
    await cancelOrder(tx, order, { userId, role: 'CUSTOMER' }, reason ?? 'Cancelled by customer');
  });
  res.json(await getOrderDetailFor(pool, orderId, 'CUSTOMER'));
});

// ---------------------------------------------------------------------------
// Store ratings (1-5 stars on delivered orders) & favorite stores
// ---------------------------------------------------------------------------

const reviewSchema = z.object({
  rating: z.number().int().min(1).max(5),
  comment: optionalText(300).optional(),
});

customerRouter.post('/orders/:id/review', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const userId = getAuth(req).userId;
  const input = parse(reviewSchema, req.body);

  const { rows } = await pool.query<{ store_id: string; status: string; customer_id: string }>(
    'SELECT store_id, status, customer_id FROM orders WHERE id = $1',
    [orderId],
  );
  const o = rows[0];
  if (!o || o.customer_id !== userId) throw notFound('Order not found');
  if (o.status !== 'DELIVERED') {
    throw badRequest('You can rate a store once the order has been delivered', undefined, 'ORDER_NOT_DELIVERED');
  }

  await pool.query(
    `INSERT INTO store_reviews (order_id, store_id, customer_id, rating, comment)
     VALUES ($1, $2, $3, $4, $5)
     ON CONFLICT (order_id) DO UPDATE SET rating = EXCLUDED.rating, comment = EXCLUDED.comment`,
    [orderId, o.store_id, userId, input.rating, input.comment ?? null],
  );
  res.json(await getOrderDetailFor(pool, orderId, 'CUSTOMER'));
});

customerRouter.get('/favorites', async (req, res) => {
  const { rows } = await pool.query<{ store_id: string }>(
    'SELECT store_id FROM favorite_stores WHERE customer_id = $1 ORDER BY created_at DESC',
    [getAuth(req).userId],
  );
  res.json({ storeIds: rows.map((r) => r.store_id) });
});

customerRouter.post('/favorites/:storeId', async (req, res) => {
  const storeId = parseId(req.params.storeId, 'Store');
  await pool.query(
    'INSERT INTO favorite_stores (customer_id, store_id) VALUES ($1, $2) ON CONFLICT DO NOTHING',
    [getAuth(req).userId, storeId],
  );
  res.status(204).end();
});

customerRouter.delete('/favorites/:storeId', async (req, res) => {
  const storeId = parseId(req.params.storeId, 'Store');
  await pool.query('DELETE FROM favorite_stores WHERE customer_id = $1 AND store_id = $2', [
    getAuth(req).userId,
    storeId,
  ]);
  res.status(204).end();
});
