import { Router } from 'express';
import { z } from 'zod';
import { type Tx, pool, withTransaction } from '../../db/pool.js';
import { authenticate, getAuth, requireRole } from '../../middleware/auth.js';
import { AppError, conflict, notFound } from '../../lib/errors.js';
import { centavos, optionalText, pagination, parse, parseId } from '../../lib/validation.js';
import { notifyUsers } from '../notifications/notification.service.js';
import { getOrderDetail, listOrders } from '../orders/order.queries.js';
import { applyTransition, lockOrder } from '../orders/workflow.js';

/** A rider only ever sees orders they are, or were until completion, assigned to. */
export const riderRouter = Router();
riderRouter.use(authenticate, requireRole('RIDER'));

async function loadRiderProfile(userId: string) {
  const { rows } = await pool.query<{
    full_name: string;
    phone: string | null;
    email: string;
    vehicle_type: string;
    plate_number: string | null;
    availability: string;
    active_count: number;
    completed_total: number;
  }>(
    `SELECT u.full_name, u.phone, u.email, rp.vehicle_type, rp.plate_number, rp.availability,
            (SELECT count(*) FROM rider_assignments a WHERE a.rider_id = u.id AND a.status IN ('ASSIGNED','ACKNOWLEDGED')) AS active_count,
            (SELECT count(*) FROM rider_assignments a WHERE a.rider_id = u.id AND a.status = 'COMPLETED') AS completed_total
       FROM users u JOIN rider_profiles rp ON rp.user_id = u.id
      WHERE u.id = $1`,
    [userId],
  );
  const r = rows[0];
  if (!r) throw notFound('Rider profile not found', 'RIDER_NOT_CONFIGURED');
  return {
    id: userId,
    fullName: r.full_name,
    phone: r.phone,
    email: r.email,
    vehicleType: r.vehicle_type,
    plateNumber: r.plate_number,
    availability: r.availability,
    activeDeliveryCount: r.active_count,
    completedDeliveryCount: r.completed_total,
  };
}

riderRouter.get('/me', async (req, res) => {
  res.json(await loadRiderProfile(getAuth(req).userId));
});

const availabilitySchema = z.object({ availability: z.enum(['AVAILABLE', 'OFF_DUTY']) });

riderRouter.patch('/me/availability', async (req, res) => {
  const { availability } = parse(availabilitySchema, req.body);
  const userId = getAuth(req).userId;
  await pool.query('UPDATE rider_profiles SET availability = $2, availability_updated_at = now() WHERE user_id = $1', [
    userId,
    availability,
  ]);
  res.json(await loadRiderProfile(userId));
});

const listQuery = pagination.extend({ scope: z.enum(['active', 'history']).default('active') });

riderRouter.get('/deliveries', async (req, res) => {
  const q = parse(listQuery, req.query);
  const items = await listOrders(pool, {
    riderId: getAuth(req).userId,
    riderActiveOnly: q.scope === 'active',
    riderCompletedOnly: q.scope === 'history',
    oldestFirst: q.scope === 'active',
    limit: q.limit,
    offset: q.offset,
  });
  res.json({ items });
});

interface AssignmentRow {
  id: string;
  status: 'ASSIGNED' | 'ACKNOWLEDGED' | 'COMPLETED' | 'CANCELLED';
  acknowledged_at: Date | null;
}

/** The rider's non-cancelled assignment for an order, locked. 404 if they have none. */
async function lockOwnAssignment(tx: Tx, orderId: string, riderId: string): Promise<AssignmentRow> {
  const { rows } = await tx.query<AssignmentRow>(
    `SELECT id, status, acknowledged_at FROM rider_assignments
      WHERE order_id = $1 AND rider_id = $2 AND status <> 'CANCELLED'
      ORDER BY assigned_at DESC LIMIT 1
      FOR UPDATE`,
    [orderId, riderId],
  );
  const a = rows[0];
  if (!a) throw notFound('Delivery not found');
  return a;
}

async function assertCanView(orderId: string, riderId: string) {
  const { rowCount } = await pool.query(
    `SELECT 1 FROM rider_assignments WHERE order_id = $1 AND rider_id = $2 AND status <> 'CANCELLED'`,
    [orderId, riderId],
  );
  if (rowCount === 0) throw notFound('Delivery not found');
}

riderRouter.get('/deliveries/:orderId', async (req, res) => {
  const orderId = parseId(req.params.orderId, 'Delivery');
  await assertCanView(orderId, getAuth(req).userId);
  res.json(await getOrderDetail(pool, orderId));
});

riderRouter.post('/deliveries/:orderId/acknowledge', async (req, res) => {
  const orderId = parseId(req.params.orderId, 'Delivery');
  const riderId = getAuth(req).userId;
  await withTransaction(async (tx) => {
    await lockOrder(tx, orderId);
    const a = await lockOwnAssignment(tx, orderId, riderId);
    if (a.status === 'ACKNOWLEDGED') return; // idempotent
    if (a.status !== 'ASSIGNED') throw conflict('ASSIGNMENT_NOT_ACTIVE', 'This delivery is no longer active');
    await tx.query(`UPDATE rider_assignments SET status = 'ACKNOWLEDGED', acknowledged_at = now() WHERE id = $1`, [a.id]);
  });
  res.json(await getOrderDetail(pool, orderId));
});

/** Rider has collected the order from the store and is heading to the customer. */
riderRouter.post('/deliveries/:orderId/pickup', async (req, res) => {
  const orderId = parseId(req.params.orderId, 'Delivery');
  const riderId = getAuth(req).userId;
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId);
    const a = await lockOwnAssignment(tx, orderId, riderId);
    if (a.status !== 'ASSIGNED' && a.status !== 'ACKNOWLEDGED') {
      throw conflict('ASSIGNMENT_NOT_ACTIVE', 'This delivery is no longer active');
    }
    await applyTransition(tx, order, 'ON_THE_WAY', { userId: riderId, role: 'RIDER' }, { note: 'Picked up from store' });
    await tx.query(
      `UPDATE rider_assignments SET status = 'ACKNOWLEDGED', acknowledged_at = COALESCE(acknowledged_at, now()) WHERE id = $1`,
      [a.id],
    );
    await tx.query('UPDATE delivery_records SET picked_up_at = now() WHERE order_id = $1', [orderId]);
    await notifyUsers(tx, [order.customer_id], {
      type: 'ORDER_ON_THE_WAY',
      title: 'Your order is on the way',
      body: `Order ${order.order_number} has been picked up and is on its way to you.`,
      orderId,
    });
  });
  res.json(await getOrderDetail(pool, orderId));
});

const deliverSchema = z.object({ note: optionalText(500).optional() });

riderRouter.post('/deliveries/:orderId/deliver', async (req, res) => {
  const orderId = parseId(req.params.orderId, 'Delivery');
  const riderId = getAuth(req).userId;
  const { note } = parse(deliverSchema, req.body ?? {});
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId);
    const a = await lockOwnAssignment(tx, orderId, riderId);
    if (a.status !== 'ACKNOWLEDGED' && a.status !== 'ASSIGNED') {
      throw conflict('ASSIGNMENT_NOT_ACTIVE', 'This delivery is no longer active');
    }
    await applyTransition(tx, order, 'DELIVERED', { userId: riderId, role: 'RIDER' }, { note: note ?? null });
    await tx.query(`UPDATE rider_assignments SET status = 'COMPLETED', completed_at = now() WHERE id = $1`, [a.id]);
    await tx.query('UPDATE delivery_records SET delivered_at = now(), delivery_note = $2 WHERE order_id = $1', [
      orderId,
      note ?? null,
    ]);
    await notifyUsers(tx, [order.customer_id, order.store_owner_id], {
      type: 'ORDER_DELIVERED',
      title: 'Order delivered',
      body: `Order ${order.order_number} has been delivered.`,
      orderId,
    });
  });
  res.json(await getOrderDetail(pool, orderId));
});

const collectSchema = z.object({ amountCentavos: centavos });

/**
 * Records that the rider received the cash for a delivered COD order. The
 * rider must confirm the exact amount due, which guards against tapping
 * through the confirmation without checking.
 */
riderRouter.post('/deliveries/:orderId/collect-payment', async (req, res) => {
  const orderId = parseId(req.params.orderId, 'Delivery');
  const riderId = getAuth(req).userId;
  const { amountCentavos } = parse(collectSchema, req.body);
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId);
    const a = await lockOwnAssignment(tx, orderId, riderId);
    if (order.status !== 'DELIVERED' || a.status !== 'COMPLETED') {
      throw conflict('NOT_DELIVERED', 'Cash can only be confirmed after the order is marked as delivered');
    }
    const payment = await tx.query<{ id: string; status: string; amount_centavos: number }>(
      'SELECT id, status, amount_centavos FROM payments WHERE order_id = $1 FOR UPDATE',
      [orderId],
    );
    const p = payment.rows[0]!;
    if (p.status === 'COLLECTED') throw conflict('PAYMENT_ALREADY_COLLECTED', 'Cash for this order was already confirmed');
    if (p.status !== 'PENDING') throw conflict('PAYMENT_NOT_PENDING', 'This payment cannot be collected');
    if (amountCentavos !== p.amount_centavos) {
      throw new AppError(400, 'AMOUNT_MISMATCH', 'The amount does not match the order total', {
        expectedCentavos: p.amount_centavos,
      });
    }
    await tx.query(
      `UPDATE payments SET status = 'COLLECTED', collected_by = $2, collected_at = now(), collected_amount_centavos = $3
        WHERE id = $1`,
      [p.id, riderId, amountCentavos],
    );
    await notifyUsers(tx, [order.customer_id], {
      type: 'PAYMENT_COLLECTED',
      title: 'Payment received',
      body: `Cash payment for order ${order.order_number} was received. Thank you!`,
      orderId,
    });
  });
  res.json(await getOrderDetail(pool, orderId));
});
