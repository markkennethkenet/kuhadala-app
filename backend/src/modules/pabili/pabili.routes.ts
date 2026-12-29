import { Router } from 'express';
import { z } from 'zod';
import { env } from '../../config/env.js';
import { pool, withTransaction } from '../../db/pool.js';
import { authenticate, getAuth, requireRole } from '../../middleware/auth.js';
import { AppError, badRequest, conflict, notFound } from '../../lib/errors.js';
import { peso } from '../../lib/money.js';
import { optionalText, pagination, parse, parseId, phone, text, uuid } from '../../lib/validation.js';
import { computePabiliFeeCentavos, getSettings } from '../business/settings.js';
import { notifyActiveAdmins, notifyActiveDispatchers, notifyAvailableRiders, notifyUsers } from '../notifications/notification.service.js';
import { assertCustomerCanOrder } from '../orders/checkout.service.js';
import { imageUpload, saveImage } from '../uploads/images.js';

export const pabiliRouter = Router();
pabiliRouter.use(authenticate);

const ACTIVE_PABILI = ['PENDING_DISPATCH', 'RIDER_ASSIGNED', 'BUYING', 'ON_THE_WAY'] as const;
const FINAL_PABILI = ['DELIVERED', 'CANCELLED', 'FAILED_DELIVERY'] as const;
const PABILI_CATEGORIES = ['PHARMACY', 'PALENGKE', 'GROCERY', 'FOOD', 'OTHER'] as const;
const SUBSTITUTION_POLICIES = ['CALL_ME', 'ALLOW_SUBSTITUTE', 'SKIP_ITEM'] as const;

const CATEGORY_LABELS: Record<string, string> = {
  PHARMACY: 'Pharmacy / Medicine',
  PALENGKE: 'Palengke / Market',
  GROCERY: 'Grocery',
  FOOD: 'Food / Drinks',
  OTHER: 'Other',
};

const SUBSTITUTION_LABELS: Record<string, string> = {
  CALL_ME: 'Call me first',
  ALLOW_SUBSTITUTE: 'Allow generic / substitute',
  SKIP_ITEM: 'Skip unavailable item',
};

interface PabiliRow {
  id: string;
  request_number: string;
  customer_id: string;
  customer_name: string;
  customer_phone: string | null;
  service_area_id: string;
  barangay: string;
  store_name: string;
  store_location: string | null;
  items_text: string;
  category: string;
  substitution_policy: string;
  attachment_image_url: string | null;
  estimated_budget_centavos: number;
  actual_items_centavos: number | null;
  service_fee_centavos: number;
  platform_fee_centavos: number;
  rider_earning_centavos: number;
  delivery_address_line: string;
  delivery_landmark: string | null;
  delivery_lat: number | null;
  delivery_lng: number | null;
  contact_name: string;
  contact_phone: string;
  status: string;
  rider_id: string | null;
  rider_name: string | null;
  rider_phone: string | null;
  rider_note: string | null;
  cancel_reason: string | null;
  failure_reason: string | null;
  created_at: Date;
  updated_at: Date;
}

const PABILI_SELECT = `
  SELECT p.id, p.request_number, p.customer_id, cu.full_name AS customer_name, cu.phone AS customer_phone,
         p.service_area_id, sa.barangay, p.store_name, p.store_location, p.items_text,
         p.category, p.substitution_policy, p.attachment_image_url,
         p.estimated_budget_centavos, p.actual_items_centavos,
         p.service_fee_centavos, p.platform_fee_centavos, p.rider_earning_centavos,
         p.delivery_address_line, p.delivery_landmark, p.delivery_lat, p.delivery_lng, p.contact_name, p.contact_phone,
         p.status, p.rider_id, ru.full_name AS rider_name, ru.phone AS rider_phone,
         p.rider_note, p.cancel_reason, p.failure_reason, p.created_at, p.updated_at
    FROM pabili_orders p
    JOIN users cu ON cu.id = p.customer_id
    JOIN service_areas sa ON sa.id = p.service_area_id
    LEFT JOIN users ru ON ru.id = p.rider_id`;

const STATUS_LABELS: Record<string, string> = {
  PENDING_DISPATCH: 'Finding a rider',
  RIDER_ASSIGNED: 'Rider assigned',
  BUYING: 'Rider is buying your items',
  ON_THE_WAY: 'On the way to you',
  DELIVERED: 'Delivered',
  CANCELLED: 'Cancelled',
  FAILED_DELIVERY: 'Delivery failed',
};

const toDto = (r: PabiliRow) => ({
  id: r.id,
  requestNumber: r.request_number,
  status: r.status,
  statusLabel: STATUS_LABELS[r.status] ?? r.status,
  storeName: r.store_name,
  storeLocation: r.store_location,
  itemsText: r.items_text,
  category: r.category,
  categoryLabel: CATEGORY_LABELS[r.category] ?? r.category,
  substitutionPolicy: r.substitution_policy,
  substitutionPolicyLabel: SUBSTITUTION_LABELS[r.substitution_policy] ?? r.substitution_policy,
  attachmentImageUrl: r.attachment_image_url,
  estimatedBudgetCentavos: r.estimated_budget_centavos,
  actualItemsCentavos: r.actual_items_centavos,
  serviceFeeCentavos: r.service_fee_centavos,
  platformFeeCentavos: r.platform_fee_centavos,
  riderEarningCentavos: r.rider_earning_centavos,
  totalCentavos: (r.actual_items_centavos ?? r.estimated_budget_centavos) + r.service_fee_centavos,
  customer: { id: r.customer_id, fullName: r.customer_name, phone: r.customer_phone },
  delivery: {
    serviceAreaId: r.service_area_id,
    barangay: r.barangay,
    addressLine: r.delivery_address_line,
    landmark: r.delivery_landmark,
    latitude: r.delivery_lat,
    longitude: r.delivery_lng,
    contactName: r.contact_name,
    contactPhone: r.contact_phone,
  },
  rider: r.rider_id ? { id: r.rider_id, fullName: r.rider_name, phone: r.rider_phone } : null,
  riderNote: r.rider_note,
  cancelReason: r.cancel_reason,
  failureReason: r.failure_reason,
  createdAt: r.created_at,
  updatedAt: r.updated_at,
});

async function loadPabili(id: string) {
  const { rows } = await pool.query<PabiliRow>(`${PABILI_SELECT} WHERE p.id = $1`, [id]);
  if (!rows[0]) throw notFound('Pabili request not found');
  return toDto(rows[0]);
}

// ---------------------------------------------------------------------------
// Customer endpoints
// ---------------------------------------------------------------------------

const createPabiliSchema = z.object({
  storeName: text(120, 2),
  storeLocation: optionalText(200),
  itemsText: text(1000, 3),
  category: z.enum(PABILI_CATEGORIES).default('OTHER'),
  substitutionPolicy: z.enum(SUBSTITUTION_POLICIES).default('CALL_ME'),
  estimatedBudgetCentavos: z.number().int().min(1000, 'Minimum budget is ₱10').max(200_000, 'Maximum Pabili budget is ₱2,000'),
  delivery: z.object({
    serviceAreaId: uuid,
    addressLine: text(255),
    landmark: optionalText(255),
    contactName: text(120),
    contactPhone: phone,
    latitude: z.number().min(-90).max(90).nullable().optional(),
    longitude: z.number().min(-180).max(180).nullable().optional(),
  }),
});

pabiliRouter.post('/', requireRole('CUSTOMER'), async (req, res) => {
  const input = parse(createPabiliSchema, req.body);
  const customerId = getAuth(req).userId;

  const id = await withTransaction(async (tx) => {
    const area = await tx.query<{ is_active: boolean; municipality: string; province: string; distance_km: string | number }>(
      'SELECT is_active, municipality, province, distance_km FROM service_areas WHERE id = $1',
      [input.delivery.serviceAreaId],
    );
    const sa = area.rows[0];
    if (!sa || !sa.is_active || sa.municipality !== env.serviceMunicipality || sa.province !== env.serviceProvince) {
      throw new AppError(400, 'OUTSIDE_SERVICE_AREA', `Delivery is only available within ${env.serviceMunicipality}, ${env.serviceProvince}`);
    }

    const settings = await getSettings(tx);
    const distanceKm = Number(sa.distance_km);
    if (distanceKm > settings.maxDeliveryDistanceKm) {
      throw new AppError(
        400,
        'OUTSIDE_DELIVERY_RANGE',
        `Pabili delivery is currently limited to within ${settings.maxDeliveryDistanceKm} km of Poblacion.`,
      );
    }
    const serviceFee = computePabiliFeeCentavos(distanceKm, settings);
    const platformFee = Math.min(settings.pabiliPlatformCutCentavos, serviceFee);
    const riderEarning = serviceFee - platformFee;
    await assertCustomerCanOrder(tx, customerId, input.estimatedBudgetCentavos + serviceFee, settings);

    const { rows } = await tx.query<{ id: string; request_number: string }>(
      `INSERT INTO pabili_orders (
         customer_id, service_area_id, store_name, store_location, items_text,
         category, substitution_policy,
         estimated_budget_centavos, service_fee_centavos, platform_fee_centavos, rider_earning_centavos,
         delivery_address_line, delivery_landmark, delivery_lat, delivery_lng, contact_name, contact_phone
       ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16, $17)
       RETURNING id, request_number`,
      [
        customerId,
        input.delivery.serviceAreaId,
        input.storeName,
        input.storeLocation ?? null,
        input.itemsText,
        input.category,
        input.substitutionPolicy,
        input.estimatedBudgetCentavos,
        serviceFee,
        platformFee,
        riderEarning,
        input.delivery.addressLine,
        input.delivery.landmark ?? null,
        input.delivery.latitude ?? null,
        input.delivery.longitude ?? null,
        input.delivery.contactName,
        input.delivery.contactPhone,
      ],
    );
    const created = rows[0]!;
    const catPrefix = input.category === 'PHARMACY' ? 'Pharmacy / Medicine — ' : '';
    const note = {
      type: 'PABILI_REQUEST' as const,
      title: input.category === 'PHARMACY' ? 'New Pharmacy Pabili request!' : 'New Pabili request!',
      body: `${created.request_number}: ${catPrefix}buy from ${input.storeName} (budget ${peso(input.estimatedBudgetCentavos)}). Open Deliveries to accept.`,
    };
    await notifyActiveDispatchers(tx, note);
    await notifyActiveAdmins(tx, note);
    await notifyAvailableRiders(tx, note);
    return created.id;
  });

  res.status(201).json(await loadPabili(id));
});

/** Customer uploads an optional prescription (reseta) or item photo for a Pabili request. */
pabiliRouter.post('/:id/attachment', requireRole('CUSTOMER'), imageUpload, async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const customerId = getAuth(req).userId;
  const { rows } = await pool.query<{ customer_id: string; status: string }>(
    'SELECT customer_id, status FROM pabili_orders WHERE id = $1',
    [id],
  );
  const existing = rows[0];
  if (!existing || existing.customer_id !== customerId) throw notFound('Pabili request not found');
  if (existing.status === 'DELIVERED' || existing.status === 'CANCELLED' || existing.status === 'FAILED_DELIVERY') {
    throw conflict('PABILI_CLOSED', 'Cannot attach a photo to a finished Pabili request');
  }
  const url = await saveImage(req.file, 'pabili');
  await pool.query('UPDATE pabili_orders SET attachment_image_url = $2 WHERE id = $1', [id, url]);
  res.json(await loadPabili(id));
});

pabiliRouter.get('/mine', requireRole('CUSTOMER'), async (req, res) => {
  const q = parse(pagination, req.query);
  const { rows } = await pool.query<PabiliRow>(
    `${PABILI_SELECT} WHERE p.customer_id = $1 ORDER BY p.created_at DESC LIMIT $2 OFFSET $3`,
    [getAuth(req).userId, q.limit, q.offset],
  );
  res.json({ items: rows.map(toDto) });
});

// ---------------------------------------------------------------------------
// Dispatcher & Admin endpoints
// ---------------------------------------------------------------------------

const listQuery = pagination.extend({
  scope: z.enum(['active', 'history', 'all']).default('active'),
});

pabiliRouter.get('/', requireRole('DISPATCHER', 'ADMIN'), async (req, res) => {
  const q = parse(listQuery, req.query);
  const statuses = q.scope === 'active' ? [...ACTIVE_PABILI] : q.scope === 'history' ? [...FINAL_PABILI] : null;
  const params: unknown[] = [];
  let where = '';
  if (statuses) {
    params.push(statuses);
    where = `WHERE p.status = ANY($1::text[])`;
  }
  params.push(q.limit, q.offset);
  const { rows } = await pool.query<PabiliRow>(
    `${PABILI_SELECT} ${where} ORDER BY p.created_at ${q.scope === 'active' ? 'ASC' : 'DESC'} LIMIT $${params.length - 1} OFFSET $${params.length}`,
    params,
  );
  res.json({ items: rows.map(toDto) });
});

const assignSchema = z.object({ riderId: uuid });

pabiliRouter.post('/:id/assign', requireRole('DISPATCHER', 'ADMIN'), async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const { riderId } = parse(assignSchema, req.body);
  const actorId = getAuth(req).userId;

  await withTransaction(async (tx) => {
    const pRes = await tx.query<{ status: string; request_number: string; customer_id: string; store_name: string }>(
      'SELECT status, request_number, customer_id, store_name FROM pabili_orders WHERE id = $1 FOR UPDATE',
      [id],
    );
    const p = pRes.rows[0];
    if (!p) throw notFound('Pabili request not found');
    if (p.status !== 'PENDING_DISPATCH' && p.status !== 'RIDER_ASSIGNED') {
      throw conflict('PABILI_NOT_ASSIGNABLE', 'A rider can no longer be assigned to this Pabili request');
    }

    const rRes = await tx.query<{ full_name: string; availability: string; is_active: boolean }>(
      `SELECT u.full_name, rp.availability, u.is_active
         FROM rider_profiles rp JOIN users u ON u.id = rp.user_id
        WHERE rp.user_id = $1 FOR UPDATE OF rp`,
      [riderId],
    );
    const rider = rRes.rows[0];
    if (!rider || !rider.is_active) throw notFound('Rider not found', 'RIDER_NOT_FOUND');
    if (rider.availability !== 'AVAILABLE') throw conflict('RIDER_UNAVAILABLE', `${rider.full_name} is off duty`);

    await tx.query(
      `UPDATE pabili_orders SET status = 'RIDER_ASSIGNED', rider_id = $2, assigned_by = $3, assigned_at = now() WHERE id = $1`,
      [id, riderId, actorId],
    );
    await notifyUsers(tx, [riderId], {
      type: 'PABILI_ASSIGNED',
      title: 'New Pabili assignment',
      body: `${p.request_number}: buy from ${p.store_name}. Open the app for the item list.`,
    });
    await notifyUsers(tx, [p.customer_id], {
      type: 'PABILI_UPDATE',
      title: 'Rider assigned to your Pabili',
      body: `${rider.full_name} will buy your items from ${p.store_name}.`,
    });
  });

  res.json(await loadPabili(id));
});

const cancelSchema = z.object({ reason: optionalText(300).optional() });

pabiliRouter.post('/:id/cancel', requireRole('CUSTOMER', 'DISPATCHER', 'ADMIN'), async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const { reason } = parse(cancelSchema, req.body ?? {});
  const auth = getAuth(req);

  await withTransaction(async (tx) => {
    const pRes = await tx.query<{ status: string; customer_id: string; rider_id: string | null; request_number: string }>(
      'SELECT status, customer_id, rider_id, request_number FROM pabili_orders WHERE id = $1 FOR UPDATE',
      [id],
    );
    const p = pRes.rows[0];
    if (!p) throw notFound('Pabili request not found');
    if (auth.role === 'CUSTOMER' && p.customer_id !== auth.userId) throw notFound('Pabili request not found');
    if (auth.role === 'CUSTOMER' && p.status !== 'PENDING_DISPATCH') {
      throw conflict('PABILI_NOT_CANCELLABLE', 'A rider is already handling this request. Contact Kuhadala support to cancel.');
    }
    if (p.status === 'DELIVERED' || p.status === 'CANCELLED' || p.status === 'FAILED_DELIVERY') {
      throw conflict('PABILI_NOT_CANCELLABLE', 'This Pabili request is already finished');
    }
    const finalReason = reason ?? (auth.role === 'CUSTOMER' ? 'Cancelled by customer' : 'Cancelled by staff');
    await tx.query(`UPDATE pabili_orders SET status = 'CANCELLED', cancel_reason = $2, cancelled_at = now() WHERE id = $1`, [
      id,
      finalReason,
    ]);
    const targets = [p.customer_id, ...(p.rider_id ? [p.rider_id] : [])].filter((u) => u !== auth.userId);
    await notifyUsers(tx, targets, {
      type: 'PABILI_UPDATE',
      title: 'Pabili cancelled',
      body: `${p.request_number} was cancelled: ${finalReason}`,
    });
  });

  res.json(await loadPabili(id));
});

// ---------------------------------------------------------------------------
// Rider endpoints
// ---------------------------------------------------------------------------

/** Open Pabili requests waiting for any AVAILABLE rider to accept directly. */
pabiliRouter.get('/open', requireRole('RIDER'), async (_req, res) => {
  const { rows } = await pool.query<PabiliRow>(
    `${PABILI_SELECT} WHERE p.status = 'PENDING_DISPATCH' ORDER BY p.created_at ASC LIMIT 50`,
  );
  res.json({ items: rows.map(toDto) });
});

/** Atomically claims an open Pabili request for the signed-in rider. */
pabiliRouter.post('/:id/claim', requireRole('RIDER'), async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const riderId = getAuth(req).userId;
  await withTransaction(async (tx) => {
    const profile = await tx.query<{ availability: string }>(
      'SELECT availability FROM rider_profiles WHERE user_id = $1',
      [riderId],
    );
    if (!profile.rows[0] || profile.rows[0].availability !== 'AVAILABLE') {
      throw conflict('RIDER_OFF_DUTY', 'Switch yourself to Available before accepting Pabili requests.');
    }
    const pRes = await tx.query<{ status: string; customer_id: string; request_number: string; store_name: string }>(
      'SELECT status, customer_id, request_number, store_name FROM pabili_orders WHERE id = $1 FOR UPDATE',
      [id],
    );
    const p = pRes.rows[0];
    if (!p) throw notFound('Pabili request not found');
    if (p.status !== 'PENDING_DISPATCH') {
      throw conflict('ALREADY_CLAIMED', 'This Pabili request was already accepted by another rider.');
    }
    await tx.query(
      `UPDATE pabili_orders SET rider_id = $2, status = 'RIDER_ASSIGNED', assigned_at = now() WHERE id = $1`,
      [id, riderId],
    );
    await notifyUsers(tx, [p.customer_id], {
      type: 'PABILI_ASSIGNED',
      title: 'Rider accepted your Pabili!',
      body: `A rider accepted ${p.request_number} and will head to ${p.store_name}.`,
    });
  });
  res.json(await loadPabili(id));
});

pabiliRouter.get('/assigned', requireRole('RIDER'), async (req, res) => {
  const q = parse(listQuery, req.query);
  const statuses = q.scope === 'active' ? [...ACTIVE_PABILI] : q.scope === 'history' ? [...FINAL_PABILI] : null;
  const params: unknown[] = [getAuth(req).userId];
  let where = 'WHERE p.rider_id = $1';
  if (statuses) {
    params.push(statuses);
    where += ` AND p.status = ANY($${params.length}::text[])`;
  }
  params.push(q.limit, q.offset);
  const { rows } = await pool.query<PabiliRow>(
    `${PABILI_SELECT} ${where} ORDER BY p.created_at ${q.scope === 'active' ? 'ASC' : 'DESC'} LIMIT $${params.length - 1} OFFSET $${params.length}`,
    params,
  );
  res.json({ items: rows.map(toDto) });
});

const releasePabiliSchema = z.object({ reason: optionalText(300).optional() });

/**
 * Rider passes / releases an accepted Pabili back to open requests before items are bought
 * (e.g. long pharmacy line or vehicle issue), so another rider can accept it.
 */
pabiliRouter.post('/:id/release', requireRole('RIDER'), async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const riderId = getAuth(req).userId;
  const { reason } = parse(releasePabiliSchema, req.body ?? {});

  await withTransaction(async (tx) => {
    const pRes = await tx.query<{ status: string; customer_id: string; request_number: string; store_name: string }>(
      'SELECT status, customer_id, request_number, store_name FROM pabili_orders WHERE id = $1 AND rider_id = $2 FOR UPDATE',
      [id, riderId],
    );
    const p = pRes.rows[0];
    if (!p) throw notFound('Pabili request not found');
    if (p.status !== 'RIDER_ASSIGNED' && p.status !== 'BUYING') {
      throw conflict('CANNOT_RELEASE', 'You can only pass a Pabili request before marking items bought.');
    }
    await tx.query(
      `UPDATE pabili_orders
          SET status = 'PENDING_DISPATCH', rider_id = NULL, assigned_by = NULL, assigned_at = NULL
        WHERE id = $1`,
      [id],
    );
    await notifyUsers(tx, [p.customer_id], {
      type: 'PABILI_UPDATE',
      title: 'Finding another rider',
      body: `We are matching another rider for your Pabili (${p.request_number}) at ${p.store_name}.`,
    });
    const staffNote = {
      type: 'PABILI_REQUEST' as const,
      title: 'Pabili passed back to queue',
      body: `${p.request_number} (${p.store_name}) was passed by a rider${reason ? `: ${reason}` : ''}. Open Deliveries to accept.`,
    };
    await notifyActiveDispatchers(tx, staffNote);
    await notifyAvailableRiders(tx, staffNote, riderId);
  });

  res.json({ ok: true, id, status: 'PENDING_DISPATCH' });
});

pabiliRouter.post('/:id/start-buying', requireRole('RIDER'), async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const riderId = getAuth(req).userId;
  await withTransaction(async (tx) => {
    const pRes = await tx.query<{ status: string; customer_id: string; request_number: string; store_name: string }>(
      'SELECT status, customer_id, request_number, store_name FROM pabili_orders WHERE id = $1 AND rider_id = $2 FOR UPDATE',
      [id, riderId],
    );
    const p = pRes.rows[0];
    if (!p) throw notFound('Pabili request not found');
    if (p.status !== 'RIDER_ASSIGNED') throw conflict('INVALID_STATUS_TRANSITION', 'This Pabili request is not awaiting pickup');
    await tx.query(`UPDATE pabili_orders SET status = 'BUYING' WHERE id = $1`, [id]);
    await notifyUsers(tx, [p.customer_id], {
      type: 'PABILI_UPDATE',
      title: 'Rider is at the store',
      body: `Your rider is now buying your items at ${p.store_name} (${p.request_number}).`,
    });
  });
  res.json(await loadPabili(id));
});

const boughtSchema = z.object({
  actualItemsCentavos: z.number().int().min(100, 'Enter the receipt amount').max(300_000),
  note: optionalText(500).optional(),
});

pabiliRouter.post('/:id/bought', requireRole('RIDER'), async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const riderId = getAuth(req).userId;
  const { actualItemsCentavos, note } = parse(boughtSchema, req.body);

  await withTransaction(async (tx) => {
    const pRes = await tx.query<{ status: string; customer_id: string; request_number: string; service_fee_centavos: number }>(
      'SELECT status, customer_id, request_number, service_fee_centavos FROM pabili_orders WHERE id = $1 AND rider_id = $2 FOR UPDATE',
      [id, riderId],
    );
    const p = pRes.rows[0];
    if (!p) throw notFound('Pabili request not found');
    if (p.status !== 'BUYING' && p.status !== 'RIDER_ASSIGNED') {
      throw conflict('INVALID_STATUS_TRANSITION', 'This Pabili request cannot be marked bought right now');
    }
    await tx.query(
      `UPDATE pabili_orders SET status = 'ON_THE_WAY', actual_items_centavos = $2, rider_note = COALESCE($3, rider_note), bought_at = now() WHERE id = $1`,
      [id, actualItemsCentavos, note ?? null],
    );
    const total = actualItemsCentavos + p.service_fee_centavos;
    await notifyUsers(tx, [p.customer_id], {
      type: 'PABILI_UPDATE',
      title: 'Your Pabili is on the way!',
      body: `Receipt: ${peso(actualItemsCentavos)} + ${peso(p.service_fee_centavos)} fee. Please prepare ${peso(total)} in cash.`,
    });
  });
  res.json(await loadPabili(id));
});

pabiliRouter.post('/:id/deliver', requireRole('RIDER'), async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const riderId = getAuth(req).userId;
  await withTransaction(async (tx) => {
    const pRes = await tx.query<{ status: string; customer_id: string; request_number: string }>(
      'SELECT status, customer_id, request_number FROM pabili_orders WHERE id = $1 AND rider_id = $2 FOR UPDATE',
      [id, riderId],
    );
    const p = pRes.rows[0];
    if (!p) throw notFound('Pabili request not found');
    if (p.status !== 'ON_THE_WAY') throw conflict('INVALID_STATUS_TRANSITION', 'Mark items bought before delivering');
    await tx.query(`UPDATE pabili_orders SET status = 'DELIVERED', delivered_at = now() WHERE id = $1`, [id]);
    await notifyUsers(tx, [p.customer_id], {
      type: 'PABILI_UPDATE',
      title: 'Pabili delivered',
      body: `${p.request_number} has been delivered. Thank you for using Kuhadala!`,
    });
  });
  res.json(await loadPabili(id));
});

const failSchema = z.object({ reason: text(300, 3) });

pabiliRouter.post('/:id/fail', requireRole('RIDER'), async (req, res) => {
  const id = parseId(req.params.id, 'Pabili request');
  const riderId = getAuth(req).userId;
  const { reason } = parse(failSchema, req.body);
  if (!reason) throw badRequest('Enter a reason');
  await withTransaction(async (tx) => {
    const pRes = await tx.query<{ status: string; customer_id: string; request_number: string }>(
      'SELECT status, customer_id, request_number FROM pabili_orders WHERE id = $1 AND rider_id = $2 FOR UPDATE',
      [id, riderId],
    );
    const p = pRes.rows[0];
    if (!p) throw notFound('Pabili request not found');
    if (p.status !== 'ON_THE_WAY') throw conflict('INVALID_STATUS_TRANSITION', 'Only on-the-way deliveries can be marked failed');
    await tx.query(`UPDATE pabili_orders SET status = 'FAILED_DELIVERY', failure_reason = $2, failed_at = now() WHERE id = $1`, [
      id,
      reason,
    ]);
    await notifyUsers(tx, [p.customer_id], {
      type: 'PABILI_UPDATE',
      title: 'Pabili delivery failed',
      body: `${p.request_number} could not be delivered: ${reason}`,
    });
    await notifyActiveDispatchers(tx, { type: 'PABILI_UPDATE', title: 'Pabili failed', body: `${p.request_number}: ${reason}` });
  });
  res.json(await loadPabili(id));
});
