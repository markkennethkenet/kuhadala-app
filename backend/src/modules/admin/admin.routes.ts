import { Router } from 'express';
import { z } from 'zod';
import { env } from '../../config/env.js';
import { isUniqueViolation, pool, withTransaction } from '../../db/pool.js';
import { authenticate, getAuth, requireRole } from '../../middleware/auth.js';
import { sendEmail } from '../../lib/email.js';
import { badRequest, conflict, notFound } from '../../lib/errors.js';
import { periodQuery, resolvePeriod } from '../../lib/period.js';
import { centavos, email, optionalPhone, optionalText, pagination, parse, parseId, phone, text, uuid } from '../../lib/validation.js';
import { createStaffAccount, temporaryPassword } from '../accounts/provisioning.js';
import { ROLES, hashPassword } from '../auth/auth.service.js';
import { getRiderBalance, listCashMovements, listRiderBalances, recordCashMovement } from '../business/rider-cash.js';
import { SETTINGS_COLUMNS, computeDeliveryFeeCentavos, getSettings } from '../business/settings.js';
import { cancelOrder } from '../orders/order.actions.js';
import { getOrderDetailFor, listOrders } from '../orders/order.queries.js';
import { ACTIVE_STATUSES, FINAL_STATUSES, ORDER_STATUSES, lockOrder } from '../orders/workflow.js';
import { markGcashPaid } from '../payments/webhook.routes.js';

export const adminRouter = Router();
adminRouter.use(authenticate, requireRole('ADMIN'));

const isoDate = z.string().regex(/^\d{4}-\d{2}-\d{2}$/, 'Use a date like 2026-12-31');

// ---------------------------------------------------------------------------
// Dashboard
// ---------------------------------------------------------------------------

adminRouter.get('/dashboard', async (_req, res) => {
  const [counts, today, stores, riders, pendingApps, balances] = await Promise.all([
    pool.query<{ status: string; count: number }>(
      `SELECT status, count(*) AS count FROM orders WHERE status = ANY($1::order_status[]) GROUP BY status`,
      [ACTIVE_STATUSES],
    ),
    pool.query<{
      delivered: number;
      failed: number;
      cancelled: number;
      declined: number;
      gmv: number;
      commission: number;
      platform_fee: number;
      rider_earnings: number;
    }>(
      `SELECT count(*) FILTER (WHERE status = 'DELIVERED') AS delivered,
              count(*) FILTER (WHERE status = 'FAILED_DELIVERY') AS failed,
              count(*) FILTER (WHERE status = 'CANCELLED') AS cancelled,
              count(*) FILTER (WHERE status = 'DECLINED_BY_STORE') AS declined,
              COALESCE(sum(total_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS gmv,
              COALESCE(sum(commission_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS commission,
              COALESCE(sum(platform_fee_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS platform_fee,
              COALESCE(sum(rider_earning_centavos) FILTER (WHERE status = 'DELIVERED' OR (status = 'FAILED_DELIVERY' AND failure_compensated)), 0) AS rider_earnings
         FROM orders
        WHERE COALESCE(delivered_at, failed_at, cancelled_at, declined_at) >= (date_trunc('day', now() AT TIME ZONE $1) AT TIME ZONE $1)`,
      [env.appTimezone],
    ),
    pool.query<{ total: number; participating: number; open: number }>(
      `SELECT count(*) AS total,
              count(*) FILTER (WHERE is_participating) AS participating,
              count(*) FILTER (WHERE is_participating AND is_open) AS open
         FROM stores`,
    ),
    pool.query<{ total: number; available: number; busy: number }>(
      `SELECT count(*) AS total,
              count(*) FILTER (WHERE rp.availability = 'AVAILABLE' AND busy.order_id IS NULL) AS available,
              count(*) FILTER (WHERE busy.order_id IS NOT NULL) AS busy
         FROM rider_profiles rp
         JOIN users u ON u.id = rp.user_id AND u.is_active
         LEFT JOIN rider_assignments busy ON busy.rider_id = rp.user_id AND busy.status IN ('ASSIGNED','ACKNOWLEDGED')`,
    ),
    pool.query<{ count: number }>(`SELECT count(*) AS count FROM partner_applications WHERE status = 'PENDING'`),
    listRiderBalances(pool),
  ]);

  const byStatus = Object.fromEntries(ACTIVE_STATUSES.map((s) => [s, 0])) as Record<string, number>;
  for (const row of counts.rows) byStatus[row.status] = row.count;
  const t = today.rows[0]!;
  const s = stores.rows[0]!;
  const r = riders.rows[0]!;
  const totalOwedByRidersCentavos = balances.reduce((sum, b) => sum + Math.max(0, b.balanceCentavos), 0);

  res.json({
    activeByStatus: byStatus,
    today: {
      deliveredCount: t.delivered,
      failedCount: t.failed,
      cancelledCount: t.cancelled,
      declinedCount: t.declined,
      gmvCentavos: t.gmv,
      commissionCentavos: t.commission,
      platformFeeCentavos: t.platform_fee,
      platformRevenueCentavos: t.commission + t.platform_fee,
      riderEarningsCentavos: t.rider_earnings,
    },
    stores: s,
    riders: r,
    pendingPartnerApplications: pendingApps.rows[0]!.count,
    totalOwedByRidersCentavos,
  });
});

// ---------------------------------------------------------------------------
// Platform settings
// ---------------------------------------------------------------------------

adminRouter.get('/settings', async (_req, res) => {
  res.json(await getSettings(pool));
});

const settingsPatchSchema = z.object({
  defaultCommissionBps: z.number().int().min(0).max(5000).optional(),
  defaultMinOrderCentavos: z.number().int().min(0).max(1_000_000).optional(),
  platformDeliveryCutCentavos: z.number().int().min(0).max(100_000).optional(),
  newCustomerOrderLimitCentavos: z.number().int().min(0).max(10_000_000).optional(),
  newCustomerDeliveredThreshold: z.number().int().min(0).max(100).optional(),
  maxFailedDeliveries: z.number().int().min(0).max(100).optional(),
  platformCoversFailedDelivery: z.boolean().optional(),
  supportPhone: optionalPhone.optional(),
  supportFacebookUrl: optionalText(300).optional(),
  latestAndroidVersionCode: z.number().int().min(1).max(100_000).optional(),
  androidDownloadUrl: optionalText(500).optional(),
  gcashEnabled: z.boolean().optional(),
  gcashAccountName: optionalText(120).optional(),
  gcashMobileNumber: optionalPhone.optional(),
  pabiliServiceFeeCentavos: z.number().int().min(0).max(100_000).optional(),
  pabiliPlatformCutCentavos: z.number().int().min(0).max(100_000).optional(),
  baseDeliveryFeeCentavos: z.number().int().min(0).max(100_000).optional(),
  baseDeliveryDistanceKm: z.number().min(0).max(50).optional(),
  extraKmFeeCentavos: z.number().int().min(0).max(50_000).optional(),
  maxDeliveryDistanceKm: z.number().min(1).max(100).optional(),
});

adminRouter.patch('/settings', async (req, res) => {
  const input = parse(settingsPatchSchema, req.body);
  const sets: string[] = [];
  const params: unknown[] = [getAuth(req).userId];
  for (const [key, column] of Object.entries(SETTINGS_COLUMNS)) {
    const value = (input as Record<string, unknown>)[key];
    if (value !== undefined) {
      params.push(value);
      sets.push(`${column} = $${params.length}`);
    }
  }
  if (sets.length > 0) {
    sets.push('updated_by = $1');
    await pool.query(`UPDATE platform_settings SET ${sets.join(', ')} WHERE id`, params);
  }
  res.json(await getSettings(pool));
});

// ---------------------------------------------------------------------------
// Service areas (barangays & delivery fees)
// ---------------------------------------------------------------------------

interface ServiceAreaRow {
  id: string;
  barangay: string;
  municipality: string;
  province: string;
  delivery_fee_centavos: number;
  distance_km: string | number;
  is_active: boolean;
  created_at: Date;
}

const toServiceArea = (r: ServiceAreaRow) => ({
  id: r.id,
  barangay: r.barangay,
  municipality: r.municipality,
  province: r.province,
  deliveryFeeCentavos: r.delivery_fee_centavos,
  distanceKm: Number(r.distance_km),
  isActive: r.is_active,
  createdAt: r.created_at,
});

adminRouter.get('/service-areas', async (_req, res) => {
  const { rows } = await pool.query<ServiceAreaRow>(
    'SELECT id, barangay, municipality, province, delivery_fee_centavos, distance_km, is_active, created_at FROM service_areas ORDER BY is_active DESC, province, municipality, barangay',
  );
  res.json({ items: rows.map(toServiceArea) });
});

const createServiceAreaSchema = z.object({
  barangay: text(100),
  municipality: text(100).default(env.serviceMunicipality),
  province: text(100).default(env.serviceProvince),
  distanceKm: z.number().min(0).max(100).default(2),
  deliveryFeeCentavos: z.number().int().min(0).max(100_000).optional(),
  isActive: z.boolean().default(true),
});

adminRouter.post('/service-areas', async (req, res) => {
  const input = parse(createServiceAreaSchema, req.body);
  const feeCentavos =
    input.deliveryFeeCentavos ?? computeDeliveryFeeCentavos(input.distanceKm, await getSettings(pool));
  try {
    const { rows } = await pool.query<ServiceAreaRow>(
      `INSERT INTO service_areas (barangay, municipality, province, delivery_fee_centavos, distance_km, is_active)
       VALUES ($1, $2, $3, $4, $5, $6)
       RETURNING id, barangay, municipality, province, delivery_fee_centavos, distance_km, is_active, created_at`,
      [input.barangay, input.municipality, input.province, feeCentavos, input.distanceKm, input.isActive],
    );
    res.status(201).json(toServiceArea(rows[0]!));
  } catch (err) {
    if (isUniqueViolation(err)) {
      throw conflict('SERVICE_AREA_EXISTS', 'That barangay already exists in this municipality');
    }
    throw err;
  }
});

const patchServiceAreaSchema = z.object({
  barangay: text(100).optional(),
  distanceKm: z.number().min(0).max(100).optional(),
  deliveryFeeCentavos: z.number().int().min(0).max(100_000).optional(),
  isActive: z.boolean().optional(),
});

adminRouter.patch('/service-areas/:id', async (req, res) => {
  const id = parseId(req.params.id, 'Service area');
  const input = parse(patchServiceAreaSchema, req.body);
  const sets: string[] = [];
  const params: unknown[] = [id];
  const maybeSet = (col: string, val: unknown) => {
    if (val === undefined) return;
    params.push(val);
    sets.push(`${col} = $${params.length}`);
  };
  maybeSet('barangay', input.barangay);
  maybeSet('distance_km', input.distanceKm);
  maybeSet('delivery_fee_centavos', input.deliveryFeeCentavos);
  maybeSet('is_active', input.isActive);
  if (sets.length > 0) {
    try {
      const { rowCount } = await pool.query(`UPDATE service_areas SET ${sets.join(', ')} WHERE id = $1`, params);
      if (rowCount === 0) throw notFound('Service area not found');
    } catch (err) {
      if (isUniqueViolation(err)) throw conflict('SERVICE_AREA_EXISTS', 'That barangay already exists in this municipality');
      throw err;
    }
  }
  const { rows } = await pool.query<ServiceAreaRow>(
    'SELECT id, barangay, municipality, province, delivery_fee_centavos, distance_km, is_active, created_at FROM service_areas WHERE id = $1',
    [id],
  );
  if (!rows[0]) throw notFound('Service area not found');
  res.json(toServiceArea(rows[0]));
});

// ---------------------------------------------------------------------------
// Stores (add, edit, suspend/remove, partnership terms)
// ---------------------------------------------------------------------------

interface AdminStoreRow {
  id: string;
  name: string;
  is_participating: boolean;
  is_open: boolean;
  commission_bps: number | null;
  effective_commission_bps: number;
  min_order_centavos: number | null;
  effective_min_order_centavos: number;
  commission_free_until: Date | null;
  partner_since: Date;
  suspended_reason: string | null;
  service_area_id: string;
  barangay: string;
  address_line: string | null;
  contact_phone: string | null;
  operating_hours: string | null;
  owner_id: string;
  owner_name: string;
  owner_email: string;
  owner_phone: string | null;
  owner_active: boolean;
  product_count: number;
  created_at: Date;
}

const ADMIN_STORE_SELECT = `
  SELECT s.id, s.name, s.is_participating, s.is_open,
         s.commission_bps, COALESCE(s.commission_bps, ps.default_commission_bps) AS effective_commission_bps,
         s.min_order_centavos, COALESCE(s.min_order_centavos, ps.default_min_order_centavos) AS effective_min_order_centavos,
         s.commission_free_until, s.partner_since, s.suspended_reason,
         s.service_area_id, sa.barangay,
         sp.address_line, sp.contact_phone, sp.operating_hours,
         u.id AS owner_id, u.full_name AS owner_name, u.email AS owner_email, u.phone AS owner_phone, u.is_active AS owner_active,
         (SELECT count(*) FROM products p WHERE p.store_id = s.id AND NOT p.is_archived) AS product_count,
         s.created_at
    FROM stores s
    CROSS JOIN platform_settings ps
    JOIN service_areas sa ON sa.id = s.service_area_id
    JOIN users u ON u.id = s.owner_user_id
    LEFT JOIN store_profiles sp ON sp.store_id = s.id`;

const toAdminStore = (s: AdminStoreRow) => ({
  id: s.id,
  name: s.name,
  isParticipating: s.is_participating,
  isOpen: s.is_open,
  commissionBps: s.commission_bps,
  effectiveCommissionBps: s.effective_commission_bps,
  minOrderCentavos: s.min_order_centavos,
  effectiveMinOrderCentavos: s.effective_min_order_centavos,
  commissionFreeUntil: s.commission_free_until ? s.commission_free_until.toISOString().slice(0, 10) : null,
  partnerSince: s.partner_since.toISOString().slice(0, 10),
  suspendedReason: s.suspended_reason,
  serviceAreaId: s.service_area_id,
  barangay: s.barangay,
  addressLine: s.address_line,
  contactPhone: s.contact_phone,
  operatingHours: s.operating_hours,
  owner: {
    id: s.owner_id,
    fullName: s.owner_name,
    email: s.owner_email,
    phone: s.owner_phone,
    isActive: s.owner_active,
  },
  productCount: s.product_count,
  createdAt: s.created_at,
});

async function loadAdminStore(id: string) {
  const { rows } = await pool.query<AdminStoreRow>(`${ADMIN_STORE_SELECT} WHERE s.id = $1`, [id]);
  if (!rows[0]) throw notFound('Store not found');
  return toAdminStore(rows[0]);
}

adminRouter.get('/stores', async (_req, res) => {
  const { rows } = await pool.query<AdminStoreRow>(`${ADMIN_STORE_SELECT} ORDER BY s.is_participating DESC, s.name`);
  res.json({ items: rows.map(toAdminStore) });
});

const createStoreSchema = z.object({
  storeName: text(120),
  ownerName: text(120),
  email,
  phone: optionalPhone,
  serviceAreaId: uuid,
  addressLine: text(255),
  description: optionalText(1000),
  operatingHours: optionalText(200),
  commissionBps: z.number().int().min(0).max(5000).nullable().optional(),
  minOrderCentavos: z.number().int().min(0).max(1_000_000).nullable().optional(),
  commissionFreeUntil: isoDate.nullable().optional(),
});

adminRouter.post('/stores', async (req, res) => {
  const input = parse(createStoreSchema, req.body);
  const area = await pool.query('SELECT 1 FROM service_areas WHERE id = $1', [input.serviceAreaId]);
  if (area.rowCount === 0) throw badRequest('Service area not found', { fields: { serviceAreaId: 'Invalid service area' } });

  const password = temporaryPassword();
  let created: { userId: string; storeId?: string };
  try {
    created = await withTransaction((tx) =>
      createStaffAccount(tx, {
        role: 'STORE',
        email: input.email,
        fullName: input.ownerName,
        phone: input.phone,
        password,
        store: {
          name: input.storeName,
          serviceAreaId: input.serviceAreaId,
          addressLine: input.addressLine,
          description: input.description,
          contactPhone: input.phone,
          operatingHours: input.operatingHours,
          commissionBps: input.commissionBps ?? null,
          minOrderCentavos: input.minOrderCentavos ?? null,
          commissionFreeUntil: input.commissionFreeUntil ?? null,
        },
      }),
    );
  } catch (err) {
    if (isUniqueViolation(err, 'users_email_key')) {
      throw conflict('EMAIL_TAKEN', 'An account with this email already exists');
    }
    throw err;
  }

  const emailStatus = await sendEmail({
    to: input.email,
    subject: `Welcome to Kuhadala, ${input.storeName}!`,
    text: [
      `Hi ${input.ownerName},`,
      '',
      `Your store "${input.storeName}" is now set up on Kuhadala!`,
      '',
      'Log in to the Kuhadala Android app with:',
      `  Email: ${input.email}`,
      `  Temporary password: ${password}`,
      '',
      'Please change your password after logging in (Profile → Change password), add your menu items, and turn Open for orders ON.',
    ].join('\n'),
  });

  res.status(201).json({
    store: await loadAdminStore(created.storeId!),
    temporaryPassword: password,
    emailStatus,
  });
});

const patchStoreSchema = z.object({
  name: text(120).optional(),
  serviceAreaId: uuid.optional(),
  addressLine: text(255).optional(),
  contactPhone: optionalPhone.optional(),
  operatingHours: optionalText(200).optional(),
  isParticipating: z.boolean().optional(),
  isOpen: z.boolean().optional(),
  suspendedReason: optionalText(300).optional(),
  commissionBps: z.number().int().min(0).max(5000).nullable().optional(),
  minOrderCentavos: z.number().int().min(0).max(1_000_000).nullable().optional(),
  commissionFreeUntil: isoDate.nullable().optional(),
  ownerIsActive: z.boolean().optional(),
});

adminRouter.patch('/stores/:id', async (req, res) => {
  const id = parseId(req.params.id, 'Store');
  const input = parse(patchStoreSchema, req.body);

  if (input.serviceAreaId) {
    const area = await pool.query('SELECT 1 FROM service_areas WHERE id = $1', [input.serviceAreaId]);
    if (area.rowCount === 0) throw badRequest('Service area not found', { fields: { serviceAreaId: 'Invalid service area' } });
  }

  await withTransaction(async (tx) => {
    const existing = await tx.query<{ owner_user_id: string }>('SELECT owner_user_id FROM stores WHERE id = $1 FOR UPDATE', [id]);
    if (!existing.rows[0]) throw notFound('Store not found');

    const storeSets: string[] = [];
    const storeParams: unknown[] = [id];
    const addStore = (col: string, val: unknown) => {
      if (val === undefined) return;
      storeParams.push(val);
      storeSets.push(`${col} = $${storeParams.length}`);
    };
    addStore('name', input.name);
    addStore('service_area_id', input.serviceAreaId);
    addStore('is_participating', input.isParticipating);
    addStore('is_open', input.isOpen);
    addStore('suspended_reason', input.suspendedReason);
    addStore('commission_bps', input.commissionBps);
    addStore('min_order_centavos', input.minOrderCentavos);
    addStore('commission_free_until', input.commissionFreeUntil);
    if (input.isParticipating === false && input.isOpen === undefined) {
      storeSets.push('is_open = false');
    }
    if (storeSets.length > 0) {
      await tx.query(`UPDATE stores SET ${storeSets.join(', ')} WHERE id = $1`, storeParams);
    }

    const profSets: string[] = [];
    const profParams: unknown[] = [id];
    const addProf = (col: string, val: unknown) => {
      if (val === undefined) return;
      profParams.push(val);
      profSets.push(`${col} = $${profParams.length}`);
    };
    addProf('address_line', input.addressLine);
    addProf('contact_phone', input.contactPhone);
    addProf('operating_hours', input.operatingHours);
    if (profSets.length > 0) {
      await tx.query(`UPDATE store_profiles SET ${profSets.join(', ')} WHERE store_id = $1`, profParams);
    }

    if (input.ownerIsActive !== undefined) {
      await tx.query('UPDATE users SET is_active = $2 WHERE id = $1', [existing.rows[0].owner_user_id, input.ownerIsActive]);
      if (!input.ownerIsActive) {
        await tx.query('UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = $1 AND revoked_at IS NULL', [
          existing.rows[0].owner_user_id,
        ]);
      }
    }
  });

  res.json(await loadAdminStore(id));
});

/**
 * Removes a store from the platform. Stores with no order history are deleted
 * permanently (along with their products and owner account). Stores with past
 * orders are archived and their owner account is disabled so order history
 * stays intact.
 */
adminRouter.delete('/stores/:id', async (req, res) => {
  const id = parseId(req.params.id, 'Store');
  const outcome = await withTransaction(async (tx) => {
    const existing = await tx.query<{ owner_user_id: string; name: string }>(
      'SELECT owner_user_id, name FROM stores WHERE id = $1 FOR UPDATE',
      [id],
    );
    const store = existing.rows[0];
    if (!store) throw notFound('Store not found');

    const orders = await tx.query<{ count: number }>('SELECT count(*) AS count FROM orders WHERE store_id = $1', [id]);
    if (orders.rows[0]!.count === 0) {
      await tx.query('DELETE FROM products WHERE store_id = $1', [id]);
      await tx.query('DELETE FROM product_categories WHERE store_id = $1', [id]);
      await tx.query('DELETE FROM stores WHERE id = $1', [id]);
      await tx.query('DELETE FROM users WHERE id = $1', [store.owner_user_id]);
      return { deleted: true, archived: false, name: store.name };
    }

    await tx.query(
      `UPDATE stores SET is_participating = false, is_open = false, suspended_reason = 'Removed by admin' WHERE id = $1`,
      [id],
    );
    await tx.query('UPDATE users SET is_active = false WHERE id = $1', [store.owner_user_id]);
    await tx.query('UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = $1 AND revoked_at IS NULL', [store.owner_user_id]);
    return { deleted: false, archived: true, name: store.name };
  });

  res.json(outcome);
});

// ---------------------------------------------------------------------------
// Users (riders, dispatchers, admins, customers)
// ---------------------------------------------------------------------------

const userListQuery = pagination.extend({
  role: z.enum(ROLES).optional(),
});

adminRouter.get('/users', async (req, res) => {
  const q = parse(userListQuery, req.query);
  const params: unknown[] = [];
  let where = '';
  if (q.role) {
    params.push(q.role);
    where = `WHERE u.role = $${params.length}`;
  }
  params.push(q.limit, q.offset);

  const { rows } = await pool.query<{
    id: string;
    email: string;
    full_name: string;
    phone: string | null;
    role: string;
    is_active: boolean;
    created_at: Date;
    vehicle_type: string | null;
    plate_number: string | null;
    availability: string | null;
    store_name: string | null;
    failed_strikes: number;
    delivered_orders: number;
  }>(
    `SELECT u.id, u.email, u.full_name, u.phone, u.role, u.is_active, u.created_at,
            rp.vehicle_type, rp.plate_number, rp.availability,
            s.name AS store_name,
            (SELECT count(*) FROM orders o
               LEFT JOIN customer_profiles cp ON cp.user_id = u.id
              WHERE o.customer_id = u.id AND o.status = 'FAILED_DELIVERY'
                AND o.failed_at > COALESCE(cp.strikes_cleared_at, '-infinity')) AS failed_strikes,
            (SELECT count(*) FROM orders o WHERE o.customer_id = u.id AND o.status = 'DELIVERED') AS delivered_orders
       FROM users u
       LEFT JOIN rider_profiles rp ON rp.user_id = u.id
       LEFT JOIN stores s ON s.owner_user_id = u.id
      ${where}
      ORDER BY u.created_at DESC
      LIMIT $${params.length - 1} OFFSET $${params.length}`,
    params,
  );

  res.json({
    items: rows.map((u) => ({
      id: u.id,
      email: u.email,
      fullName: u.full_name,
      phone: u.phone,
      role: u.role,
      isActive: u.is_active,
      createdAt: u.created_at,
      rider: u.vehicle_type
        ? { vehicleType: u.vehicle_type, plateNumber: u.plate_number, availability: u.availability }
        : null,
      storeName: u.store_name,
      customerStats: u.role === 'CUSTOMER' ? { failedStrikes: u.failed_strikes, deliveredOrders: u.delivered_orders } : null,
    })),
  });
});

const createUserSchema = z.discriminatedUnion('role', [
  z.object({ role: z.enum(['DISPATCHER', 'ADMIN']), email, fullName: text(120), phone: optionalPhone }),
  z.object({
    role: z.literal('RIDER'),
    email,
    fullName: text(120),
    phone: optionalPhone,
    vehicleType: text(40),
    plateNumber: optionalText(20),
  }),
]);

adminRouter.post('/users', async (req, res) => {
  const input = parse(createUserSchema, req.body);
  const password = temporaryPassword();
  let userId: string;
  try {
    const created = await withTransaction((tx) => {
      if (input.role === 'RIDER') {
        return createStaffAccount(tx, {
          role: 'RIDER',
          email: input.email,
          fullName: input.fullName,
          phone: input.phone,
          password,
          rider: { vehicleType: input.vehicleType, plateNumber: input.plateNumber ?? null },
        });
      }
      return createStaffAccount(tx, {
        role: input.role,
        email: input.email,
        fullName: input.fullName,
        phone: input.phone,
        password,
      });
    });
    userId = created.userId;
  } catch (err) {
    if (isUniqueViolation(err, 'users_email_key')) {
      throw conflict('EMAIL_TAKEN', 'An account with this email already exists');
    }
    throw err;
  }

  res.status(201).json({
    user: { id: userId, email: input.email, fullName: input.fullName, phone: input.phone, role: input.role, isActive: true },
    temporaryPassword: password,
  });
});

const patchUserSchema = z.object({
  fullName: text(120).optional(),
  phone: optionalPhone.optional(),
  isActive: z.boolean().optional(),
  resetPassword: z.boolean().optional(),
  clearStrikes: z.boolean().optional(),
  vehicleType: text(40).optional(),
  plateNumber: optionalText(20).optional(),
});

adminRouter.patch('/users/:id', async (req, res) => {
  const id = parseId(req.params.id, 'User');
  const input = parse(patchUserSchema, req.body);
  if (id === getAuth(req).userId && input.isActive === false) {
    throw badRequest('You cannot deactivate your own admin account');
  }

  let newPassword: string | undefined;
  const user = await withTransaction(async (tx) => {
    const existing = await tx.query<{ id: string; email: string; full_name: string; phone: string | null; role: string; is_active: boolean }>(
      'SELECT id, email, full_name, phone, role, is_active FROM users WHERE id = $1 FOR UPDATE',
      [id],
    );
    const u = existing.rows[0];
    if (!u) throw notFound('User not found');

    const sets: string[] = [];
    const params: unknown[] = [id];
    const add = (col: string, val: unknown) => {
      if (val === undefined) return;
      params.push(val);
      sets.push(`${col} = $${params.length}`);
    };
    add('full_name', input.fullName);
    add('phone', input.phone);
    add('is_active', input.isActive);
    if (input.resetPassword) {
      newPassword = temporaryPassword();
      add('password_hash', await hashPassword(newPassword));
    }
    if (sets.length > 0) {
      await tx.query(`UPDATE users SET ${sets.join(', ')} WHERE id = $1`, params);
    }
    if (input.isActive === false || input.resetPassword) {
      await tx.query('UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = $1 AND revoked_at IS NULL', [id]);
    }
    if (input.clearStrikes && u.role === 'CUSTOMER') {
      await tx.query(
        `INSERT INTO customer_profiles (user_id, strikes_cleared_at) VALUES ($1, now())
         ON CONFLICT (user_id) DO UPDATE SET strikes_cleared_at = now()`,
        [id],
      );
    }
    if (u.role === 'RIDER' && (input.vehicleType !== undefined || input.plateNumber !== undefined)) {
      const rSets: string[] = [];
      const rParams: unknown[] = [id];
      if (input.vehicleType !== undefined) {
        rParams.push(input.vehicleType);
        rSets.push(`vehicle_type = $${rParams.length}`);
      }
      if (input.plateNumber !== undefined) {
        rParams.push(input.plateNumber);
        rSets.push(`plate_number = $${rParams.length}`);
      }
      if (rSets.length > 0) {
        await tx.query(`UPDATE rider_profiles SET ${rSets.join(', ')} WHERE user_id = $1`, rParams);
      }
    }
    const updated = await tx.query<{ id: string; email: string; full_name: string; phone: string | null; role: string; is_active: boolean }>(
      'SELECT id, email, full_name, phone, role, is_active FROM users WHERE id = $1',
      [id],
    );
    return updated.rows[0]!;
  });

  let emailStatus: { sent: boolean; skipped?: boolean; error?: string } | undefined;
  if (newPassword) {
    emailStatus = await sendEmail({
      to: user.email,
      subject: 'Your Kuhadala password was reset',
      text: `Hi ${user.full_name},\n\nAn admin reset your Kuhadala password.\n\n  Email: ${user.email}\n  Temporary password: ${newPassword}\n\nPlease change your password after logging in.`,
    });
  }

  res.json({
    user: {
      id: user.id,
      email: user.email,
      fullName: user.full_name,
      phone: user.phone,
      role: user.role,
      isActive: user.is_active,
    },
    ...(newPassword ? { temporaryPassword: newPassword, emailStatus } : {}),
  });
});

// ---------------------------------------------------------------------------
// Partner applications
// ---------------------------------------------------------------------------

const partnerListQuery = pagination.extend({
  status: z.enum(['PENDING', 'APPROVED', 'REJECTED']).optional(),
});

adminRouter.get('/partner-applications', async (req, res) => {
  const q = parse(partnerListQuery, req.query);
  const params: unknown[] = [];
  let where = '';
  if (q.status) {
    params.push(q.status);
    where = `WHERE pa.status = $${params.length}`;
  }
  params.push(q.limit, q.offset);

  const { rows } = await pool.query<{
    id: string;
    store_name: string;
    owner_name: string;
    email: string;
    phone: string;
    service_area_id: string | null;
    barangay: string | null;
    address_line: string;
    description: string | null;
    message: string | null;
    status: string;
    review_note: string | null;
    reviewed_at: Date | null;
    store_id: string | null;
    created_at: Date;
  }>(
    `SELECT pa.id, pa.store_name, pa.owner_name, pa.email, pa.phone, pa.service_area_id, sa.barangay,
            pa.address_line, pa.description, pa.message, pa.status, pa.review_note, pa.reviewed_at,
            pa.store_id, pa.created_at
       FROM partner_applications pa
       LEFT JOIN service_areas sa ON sa.id = pa.service_area_id
      ${where}
      ORDER BY (pa.status = 'PENDING') DESC, pa.created_at DESC
      LIMIT $${params.length - 1} OFFSET $${params.length}`,
    params,
  );

  res.json({
    items: rows.map((a) => ({
      id: a.id,
      storeName: a.store_name,
      ownerName: a.owner_name,
      email: a.email,
      phone: a.phone,
      serviceAreaId: a.service_area_id,
      barangay: a.barangay,
      addressLine: a.address_line,
      description: a.description,
      message: a.message,
      status: a.status,
      reviewNote: a.review_note,
      reviewedAt: a.reviewed_at,
      storeId: a.store_id,
      createdAt: a.created_at,
    })),
  });
});

const approvePartnerSchema = z.object({
  serviceAreaId: uuid.optional(),
  commissionBps: z.number().int().min(0).max(5000).nullable().optional(),
  minOrderCentavos: z.number().int().min(0).max(1_000_000).nullable().optional(),
  commissionFreeUntil: isoDate.nullable().optional(),
  reviewNote: optionalText(500).optional(),
});

adminRouter.post('/partner-applications/:id/approve', async (req, res) => {
  const id = parseId(req.params.id, 'Application');
  const input = parse(approvePartnerSchema, req.body ?? {});
  const adminId = getAuth(req).userId;
  const password = temporaryPassword();

  let outcome: { storeId: string; ownerEmail: string; storeName: string; ownerName: string };
  try {
    outcome = await withTransaction(async (tx) => {
      const { rows } = await tx.query<{
        id: string;
        store_name: string;
        owner_name: string;
        email: string;
        phone: string;
        service_area_id: string | null;
        address_line: string;
        description: string | null;
        status: string;
      }>('SELECT * FROM partner_applications WHERE id = $1 FOR UPDATE', [id]);
      const app = rows[0];
      if (!app) throw notFound('Application not found');
      if (app.status !== 'PENDING') throw conflict('ALREADY_REVIEWED', 'This application has already been reviewed');

      let areaId = input.serviceAreaId ?? app.service_area_id;
      if (!areaId) {
        const defArea = await tx.query<{ id: string }>(
          `SELECT id FROM service_areas WHERE is_active AND municipality = $1 AND province = $2 ORDER BY barangay LIMIT 1`,
          [env.serviceMunicipality, env.serviceProvince],
        );
        areaId = defArea.rows[0]?.id ?? null;
      }
      if (!areaId) throw badRequest('Choose a service area for this store', { fields: { serviceAreaId: 'Required' } });

      const created = await createStaffAccount(tx, {
        role: 'STORE',
        email: app.email,
        fullName: app.owner_name,
        phone: app.phone,
        password,
        store: {
          name: app.store_name,
          serviceAreaId: areaId,
          addressLine: app.address_line,
          description: app.description,
          contactPhone: app.phone,
          commissionBps: input.commissionBps ?? null,
          minOrderCentavos: input.minOrderCentavos ?? null,
          commissionFreeUntil: input.commissionFreeUntil ?? null,
        },
      });

      await tx.query(
        `UPDATE partner_applications
            SET status = 'APPROVED', review_note = $2, reviewed_by = $3, reviewed_at = now(), store_id = $4
          WHERE id = $1`,
        [id, input.reviewNote ?? null, adminId, created.storeId],
      );
      return { storeId: created.storeId!, ownerEmail: app.email, storeName: app.store_name, ownerName: app.owner_name };
    });
  } catch (err) {
    if (isUniqueViolation(err, 'users_email_key')) {
      throw conflict('EMAIL_TAKEN', 'An account with this applicant email already exists');
    }
    throw err;
  }

  const emailStatus = await sendEmail({
    to: outcome.ownerEmail,
    subject: `Welcome to Kuhadala, ${outcome.storeName}!`,
    text: [
      `Hi ${outcome.ownerName},`,
      '',
      `Your partner application for ${outcome.storeName} has been approved!`,
      '',
      'You can now log in to the Kuhadala Android app with:',
      `  Email: ${outcome.ownerEmail}`,
      `  Temporary password: ${password}`,
      '',
      'Please change your password after logging in (Profile → Change password), add your menu items, and switch your store to Open when ready to accept orders.',
    ].join('\n'),
  });

  res.json({
    store: await loadAdminStore(outcome.storeId),
    temporaryPassword: password,
    emailStatus,
  });
});

const rejectPartnerSchema = z.object({ reviewNote: text(500, 3) });

adminRouter.post('/partner-applications/:id/reject', async (req, res) => {
  const id = parseId(req.params.id, 'Application');
  const { reviewNote } = parse(rejectPartnerSchema, req.body);
  const adminId = getAuth(req).userId;

  const app = await withTransaction(async (tx) => {
    const { rows } = await tx.query<{ status: string; email: string; owner_name: string; store_name: string }>(
      'SELECT status, email, owner_name, store_name FROM partner_applications WHERE id = $1 FOR UPDATE',
      [id],
    );
    const row = rows[0];
    if (!row) throw notFound('Application not found');
    if (row.status !== 'PENDING') throw conflict('ALREADY_REVIEWED', 'This application has already been reviewed');
    await tx.query(
      `UPDATE partner_applications SET status = 'REJECTED', review_note = $2, reviewed_by = $3, reviewed_at = now() WHERE id = $1`,
      [id, reviewNote, adminId],
    );
    return row;
  });

  void sendEmail({
    to: app.email,
    subject: `Update on your Kuhadala partner application (${app.store_name})`,
    text: `Hi ${app.owner_name},\n\nThank you for applying to join Kuhadala. At this time we could not approve your application:\n\n${reviewNote}\n\nFeel free to reach out if you have questions.`,
  });

  res.json({ id, status: 'REJECTED', reviewNote });
});

// ---------------------------------------------------------------------------
// Orders (full visibility + admin cancel)
// ---------------------------------------------------------------------------

const orderListQuery = pagination.extend({
  scope: z.enum(['active', 'history', 'all']).default('all'),
  status: z.enum(ORDER_STATUSES).optional(),
});

adminRouter.get('/orders', async (req, res) => {
  const q = parse(orderListQuery, req.query);
  const statuses = q.status ? [q.status] : q.scope === 'active' ? ACTIVE_STATUSES : q.scope === 'history' ? FINAL_STATUSES : undefined;
  res.json({ items: await listOrders(pool, { statuses, oldestFirst: q.scope === 'active', limit: q.limit, offset: q.offset }) });
});

adminRouter.get('/orders/:id', async (req, res) => {
  res.json(await getOrderDetailFor(pool, parseId(req.params.id, 'Order'), 'ADMIN'));
});

const cancelSchema = z.object({ reason: text(300, 3) });

adminRouter.post('/orders/:id/cancel', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const { reason } = parse(cancelSchema, req.body);
  const actor = { userId: getAuth(req).userId, role: 'ADMIN' as const };
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId);
    await cancelOrder(tx, order, actor, reason);
  });
  res.json(await getOrderDetailFor(pool, orderId, 'ADMIN'));
});

const verifyGcashSchema = z.object({ referenceNumber: optionalText(80).optional() });

adminRouter.post('/orders/:id/verify-gcash', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const { referenceNumber } = parse(verifyGcashSchema, req.body ?? {});
  await withTransaction((tx) => markGcashPaid(tx, orderId, { verifiedBy: getAuth(req).userId, referenceNumber: referenceNumber ?? null }));
  res.json(await getOrderDetailFor(pool, orderId, 'ADMIN'));
});

// ---------------------------------------------------------------------------
// Rider cash ledger (remittances & payouts)
// ---------------------------------------------------------------------------

adminRouter.get('/riders/cash', async (_req, res) => {
  res.json({ items: await listRiderBalances(pool) });
});

adminRouter.get('/riders/:id/cash', async (req, res) => {
  const riderId = parseId(req.params.id, 'Rider');
  const [balance, movements] = await Promise.all([getRiderBalance(pool, riderId), listCashMovements(pool, riderId, 50, 0)]);
  res.json({ balance, movements });
});

const cashMovementSchema = z.object({
  kind: z.enum(['REMITTANCE', 'PAYOUT']),
  amountCentavos: centavos,
  note: optionalText(300),
});

adminRouter.post('/riders/:id/cash', async (req, res) => {
  const riderId = parseId(req.params.id, 'Rider');
  const input = parse(cashMovementSchema, req.body);
  await withTransaction((tx) =>
    recordCashMovement(tx, {
      riderId,
      kind: input.kind,
      amountCentavos: input.amountCentavos,
      note: input.note,
      recordedBy: getAuth(req).userId,
    }),
  );
  const [balance, movements] = await Promise.all([getRiderBalance(pool, riderId), listCashMovements(pool, riderId, 20, 0)]);
  res.status(201).json({ balance, movements });
});

// ---------------------------------------------------------------------------
// Financial reports
// ---------------------------------------------------------------------------

adminRouter.get('/reports/summary', async (req, res) => {
  const period = await resolvePeriod(pool, parse(periodQuery, req.query));
  const [totals, byStore, byRider] = await Promise.all([
    pool.query<{
      delivered: number;
      failed: number;
      cancelled: number;
      declined: number;
      subtotal: number;
      delivery_fees: number;
      gmv: number;
      commission: number;
      platform_fees: number;
      rider_earnings: number;
    }>(
      `SELECT count(*) FILTER (WHERE status = 'DELIVERED') AS delivered,
              count(*) FILTER (WHERE status = 'FAILED_DELIVERY') AS failed,
              count(*) FILTER (WHERE status = 'CANCELLED') AS cancelled,
              count(*) FILTER (WHERE status = 'DECLINED_BY_STORE') AS declined,
              COALESCE(sum(subtotal_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS subtotal,
              COALESCE(sum(delivery_fee_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS delivery_fees,
              COALESCE(sum(total_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS gmv,
              COALESCE(sum(commission_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS commission,
              COALESCE(sum(platform_fee_centavos) FILTER (WHERE status = 'DELIVERED'), 0) AS platform_fees,
              COALESCE(sum(rider_earning_centavos) FILTER (WHERE status = 'DELIVERED' OR (status = 'FAILED_DELIVERY' AND failure_compensated)), 0) AS rider_earnings
         FROM orders
        WHERE COALESCE(delivered_at, failed_at, cancelled_at, declined_at) >= $1
          AND COALESCE(delivered_at, failed_at, cancelled_at, declined_at) < $2`,
      [period.from, period.to],
    ),
    pool.query<{
      store_id: string;
      store_name: string;
      delivered: number;
      subtotal: number;
      commission: number;
    }>(
      `SELECT s.id AS store_id, s.name AS store_name,
              count(*) AS delivered,
              COALESCE(sum(o.subtotal_centavos), 0) AS subtotal,
              COALESCE(sum(o.commission_centavos), 0) AS commission
         FROM orders o JOIN stores s ON s.id = o.store_id
        WHERE o.status = 'DELIVERED' AND o.delivered_at >= $1 AND o.delivered_at < $2
        GROUP BY s.id, s.name
        ORDER BY subtotal DESC`,
      [period.from, period.to],
    ),
    pool.query<{
      rider_id: string;
      full_name: string;
      delivered: number;
      failed: number;
      earnings: number;
    }>(
      `SELECT u.id AS rider_id, u.full_name,
              count(*) FILTER (WHERE o.status = 'DELIVERED') AS delivered,
              count(*) FILTER (WHERE o.status = 'FAILED_DELIVERY') AS failed,
              COALESCE(sum(o.rider_earning_centavos) FILTER (WHERE o.status = 'DELIVERED' OR (o.status = 'FAILED_DELIVERY' AND o.failure_compensated)), 0) AS earnings
         FROM orders o
         JOIN delivery_records dr ON dr.order_id = o.id
         JOIN users u ON u.id = dr.rider_id
        WHERE COALESCE(o.delivered_at, o.failed_at) >= $1 AND COALESCE(o.delivered_at, o.failed_at) < $2
        GROUP BY u.id, u.full_name
        ORDER BY earnings DESC`,
      [period.from, period.to],
    ),
  ]);

  const t = totals.rows[0]!;
  res.json({
    period: { from: period.fromDate, to: period.toDate },
    totals: {
      deliveredCount: t.delivered,
      failedCount: t.failed,
      cancelledCount: t.cancelled,
      declinedCount: t.declined,
      subtotalCentavos: t.subtotal,
      deliveryFeesCentavos: t.delivery_fees,
      gmvCentavos: t.gmv,
      commissionCentavos: t.commission,
      platformFeesCentavos: t.platform_fees,
      platformRevenueCentavos: t.commission + t.platform_fees,
      riderEarningsCentavos: t.rider_earnings,
    },
    byStore: byStore.rows.map((s) => ({
      storeId: s.store_id,
      storeName: s.store_name,
      deliveredCount: s.delivered,
      subtotalCentavos: s.subtotal,
      commissionCentavos: s.commission,
      storePayoutCentavos: s.subtotal - s.commission,
    })),
    byRider: byRider.rows.map((r) => ({
      riderId: r.rider_id,
      fullName: r.full_name,
      deliveredCount: r.delivered,
      failedCount: r.failed,
      earningsCentavos: r.earnings,
    })),
  });
});
