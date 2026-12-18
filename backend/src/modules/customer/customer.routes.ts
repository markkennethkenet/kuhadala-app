import { Router } from 'express';
import { z } from 'zod';
import { pool } from '../../db/pool.js';
import { authenticate, getAuth, requireRole } from '../../middleware/auth.js';
import { badRequest, notFound } from '../../lib/errors.js';
import { optionalText, pagination, parse, parseId, phone, text, uuid } from '../../lib/validation.js';
import { placeOrder, priceOrder, toQuote } from '../orders/checkout.service.js';
import { getOrderDetail, listOrders } from '../orders/order.queries.js';
import { ACTIVE_STATUSES, FINAL_STATUSES } from '../orders/workflow.js';

export const customerRouter = Router();
customerRouter.use(authenticate, requireRole('CUSTOMER'));

const checkoutSchema = z.object({
  storeId: uuid,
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
  }),
});

const profileUpdateSchema = z.object({
  fullName: text(120).optional(),
  phone: phone.optional(),
  defaultServiceAreaId: uuid.nullable().optional(),
  defaultAddressLine: optionalText(255).optional(),
  defaultLandmark: optionalText(255).optional(),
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
    barangay: string | null;
  }>(
    `SELECT u.id, u.email, u.full_name, u.phone, cp.default_service_area_id, cp.default_address_line,
            cp.default_landmark, sa.barangay
       FROM users u
       LEFT JOIN customer_profiles cp ON cp.user_id = u.id
       LEFT JOIN service_areas sa ON sa.id = cp.default_service_area_id
      WHERE u.id = $1`,
    [userId],
  );
  const r = rows[0];
  if (!r) throw notFound('Profile not found');
  return {
    id: r.id,
    email: r.email,
    fullName: r.full_name,
    phone: r.phone,
    defaultServiceAreaId: r.default_service_area_id,
    defaultServiceAreaName: r.barangay,
    defaultAddressLine: r.default_address_line,
    defaultLandmark: r.default_landmark,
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
  res.json(toQuote(await priceOrder(pool, input, false)));
});

customerRouter.post('/orders', async (req, res) => {
  const key = req.header('Idempotency-Key');
  if (!key || !uuid.safeParse(key).success) {
    throw badRequest('An Idempotency-Key header (UUID) is required to place an order', undefined, 'IDEMPOTENCY_KEY_REQUIRED');
  }
  const input = parse(checkoutSchema, req.body);
  const result = await placeOrder(getAuth(req).userId, key, input);
  res.status(result.created ? 201 : 200).json(result.order);
});

customerRouter.get('/orders', async (req, res) => {
  const q = parse(orderListQuery, req.query);
  const statuses = q.scope === 'active' ? ACTIVE_STATUSES : q.scope === 'history' ? FINAL_STATUSES : undefined;
  const items = await listOrders(pool, { customerId: getAuth(req).userId, statuses, limit: q.limit, offset: q.offset });
  res.json({ items });
});

customerRouter.get('/orders/:id', async (req, res) => {
  const order = await getOrderDetail(pool, parseId(req.params.id, 'Order'));
  if (order.customer.id !== getAuth(req).userId) throw notFound('Order not found');
  res.json(order);
});
