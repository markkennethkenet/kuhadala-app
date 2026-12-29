import { Router } from 'express';
import { z } from 'zod';
import { env } from '../../config/env.js';
import { type Tx, isUniqueViolation, pool, withTransaction } from '../../db/pool.js';
import { authenticate, getAuth, requireRole } from '../../middleware/auth.js';
import { conflict, notFound } from '../../lib/errors.js';
import { pagination, parse, parseId, text, uuid } from '../../lib/validation.js';
import { notifyUsers } from '../notifications/notification.service.js';
import { cancelOrder } from '../orders/order.actions.js';
import { getOrderDetailFor, listOrders } from '../orders/order.queries.js';
import { ACTIVE_STATUSES, FINAL_STATUSES, ORDER_STATUSES, applyTransition, lockOrder, recordHistory } from '../orders/workflow.js';
import { markGcashPaid } from '../payments/webhook.routes.js';

export const dispatchRouter = Router();
dispatchRouter.use(authenticate, requireRole('DISPATCHER'));

// ---------------------------------------------------------------------------
// Overview
// ---------------------------------------------------------------------------

dispatchRouter.get('/dashboard', async (_req, res) => {
  const [counts, riders, today] = await Promise.all([
    pool.query<{ status: string; count: number }>(
      `SELECT status, count(*) AS count FROM orders WHERE status = ANY($1::order_status[]) GROUP BY status`,
      [ACTIVE_STATUSES],
    ),
    pool.query<{ available: number; busy: number; off_duty: number }>(
      `SELECT count(*) FILTER (WHERE rp.availability = 'AVAILABLE' AND busy.order_id IS NULL) AS available,
              count(*) FILTER (WHERE busy.order_id IS NOT NULL) AS busy,
              count(*) FILTER (WHERE rp.availability = 'OFF_DUTY' AND busy.order_id IS NULL) AS off_duty
         FROM rider_profiles rp
         JOIN users u ON u.id = rp.user_id AND u.is_active
         LEFT JOIN rider_assignments busy ON busy.rider_id = rp.user_id AND busy.status IN ('ASSIGNED','ACKNOWLEDGED')`,
    ),
    pool.query<{ delivered: number; declined: number; cod_pending: number }>(
      `SELECT count(*) FILTER (WHERE o.status = 'DELIVERED') AS delivered,
              count(*) FILTER (WHERE o.status = 'DECLINED_BY_STORE') AS declined,
              count(*) FILTER (WHERE o.status = 'DELIVERED' AND p.status = 'PENDING') AS cod_pending
         FROM orders o JOIN payments p ON p.order_id = o.id
        WHERE COALESCE(o.delivered_at, o.declined_at) >= (date_trunc('day', now() AT TIME ZONE $1) AT TIME ZONE $1)`,
      [env.appTimezone],
    ),
  ]);
  const byStatus = Object.fromEntries(ACTIVE_STATUSES.map((s) => [s, 0])) as Record<string, number>;
  for (const row of counts.rows) byStatus[row.status] = row.count;
  const r = riders.rows[0]!;
  const t = today.rows[0]!;
  res.json({
    activeByStatus: byStatus,
    riders: { available: r.available, busy: r.busy, offDuty: r.off_duty },
    today: { deliveredCount: t.delivered, declinedCount: t.declined, codPendingCount: t.cod_pending },
  });
});

// ---------------------------------------------------------------------------
// Orders
// ---------------------------------------------------------------------------

const orderListQuery = pagination.extend({
  scope: z.enum(['active', 'history', 'all']).default('active'),
  status: z.enum(ORDER_STATUSES).optional(),
});

dispatchRouter.get('/orders', async (req, res) => {
  const q = parse(orderListQuery, req.query);
  const statuses = q.status ? [q.status] : q.scope === 'active' ? ACTIVE_STATUSES : q.scope === 'history' ? FINAL_STATUSES : undefined;
  const oldestFirst = q.status ? ACTIVE_STATUSES.includes(q.status) : q.scope === 'active';
  res.json({ items: await listOrders(pool, { statuses, oldestFirst, limit: q.limit, offset: q.offset }) });
});

dispatchRouter.get('/orders/:id', async (req, res) => {
  res.json(await getOrderDetailFor(pool, parseId(req.params.id, 'Order'), 'DISPATCHER'));
});

// ---------------------------------------------------------------------------
// Riders
// ---------------------------------------------------------------------------

interface RiderRow {
  id: string;
  full_name: string;
  phone: string | null;
  vehicle_type: string;
  plate_number: string | null;
  availability: 'AVAILABLE' | 'OFF_DUTY';
  availability_updated_at: Date;
  active_order_id: string | null;
  active_order_number: string | null;
  active_assignment_status: string | null;
  completed_today: number;
}

const RIDER_SELECT = `
  SELECT u.id, u.full_name, u.phone, rp.vehicle_type, rp.plate_number, rp.availability, rp.availability_updated_at,
         ra.order_id AS active_order_id, o.order_number AS active_order_number, ra.status AS active_assignment_status,
         (SELECT count(*) FROM rider_assignments c
           WHERE c.rider_id = u.id AND c.status = 'COMPLETED'
             AND c.completed_at >= (date_trunc('day', now() AT TIME ZONE $1) AT TIME ZONE $1)) AS completed_today
    FROM rider_profiles rp
    JOIN users u ON u.id = rp.user_id
    LEFT JOIN rider_assignments ra ON ra.rider_id = rp.user_id AND ra.status IN ('ASSIGNED','ACKNOWLEDGED')
    LEFT JOIN orders o ON o.id = ra.order_id
   WHERE u.is_active`;

const toRider = (r: RiderRow) => ({
  id: r.id,
  fullName: r.full_name,
  phone: r.phone,
  vehicleType: r.vehicle_type,
  plateNumber: r.plate_number,
  availability: r.availability,
  availabilityUpdatedAt: r.availability_updated_at,
  isBusy: r.active_order_id !== null,
  // Only riders who are on duty and not on a delivery can be assigned.
  isAssignable: r.availability === 'AVAILABLE' && r.active_order_id === null,
  activeOrder: r.active_order_id
    ? { id: r.active_order_id, orderNumber: r.active_order_number, assignmentStatus: r.active_assignment_status }
    : null,
  completedToday: r.completed_today,
});

dispatchRouter.get('/riders', async (_req, res) => {
  const { rows } = await pool.query<RiderRow>(
    `${RIDER_SELECT} ORDER BY (rp.availability = 'AVAILABLE' AND ra.order_id IS NULL) DESC, u.full_name`,
    [env.appTimezone],
  );
  res.json({ items: rows.map(toRider) });
});

const availabilitySchema = z.object({ availability: z.enum(['AVAILABLE', 'OFF_DUTY']) });

dispatchRouter.patch('/riders/:id/availability', async (req, res) => {
  const riderId = parseId(req.params.id, 'Rider');
  const { availability } = parse(availabilitySchema, req.body);
  const { rowCount } = await pool.query(
    `UPDATE rider_profiles rp SET availability = $2, availability_updated_at = now()
       FROM users u WHERE u.id = rp.user_id AND u.is_active AND rp.user_id = $1`,
    [riderId, availability],
  );
  if (rowCount === 0) throw notFound('Rider not found');
  const { rows } = await pool.query<RiderRow>(`${RIDER_SELECT} AND u.id = $2`, [env.appTimezone, riderId]);
  res.json(toRider(rows[0]!));
});

// ---------------------------------------------------------------------------
// Assignment
// ---------------------------------------------------------------------------

/**
 * Locks the rider and verifies they can take a delivery. Lock order is always
 * order row first, then rider row, so concurrent assignments cannot deadlock.
 * The partial unique indexes on rider_assignments back this up at the
 * database level.
 */
async function lockAssignableRider(tx: Tx, riderId: string) {
  const { rows } = await tx.query<{ user_id: string; full_name: string; availability: string; is_active: boolean }>(
    `SELECT rp.user_id, u.full_name, rp.availability, u.is_active
       FROM rider_profiles rp JOIN users u ON u.id = rp.user_id
      WHERE rp.user_id = $1
      FOR UPDATE OF rp`,
    [riderId],
  );
  const rider = rows[0];
  if (!rider || !rider.is_active) throw notFound('Rider not found', 'RIDER_NOT_FOUND');
  if (rider.availability !== 'AVAILABLE') throw conflict('RIDER_UNAVAILABLE', `${rider.full_name} is off duty`);
  const busy = await tx.query<{ order_number: string }>(
    `SELECT o.order_number FROM rider_assignments ra JOIN orders o ON o.id = ra.order_id
      WHERE ra.rider_id = $1 AND ra.status IN ('ASSIGNED','ACKNOWLEDGED')`,
    [riderId],
  );
  if (busy.rows[0]) {
    throw conflict('RIDER_BUSY', `${rider.full_name} is already delivering order ${busy.rows[0].order_number}`);
  }
  return rider;
}

const assignSchema = z.object({ riderId: uuid, reassign: z.boolean().default(false) });

/**
 * Assigns a rider to an order that is ready for pickup. Replacing the rider
 * of an order that has not been picked up yet requires reassign=true, so two
 * dispatchers assigning at the same moment get a conflict instead of
 * silently overwriting each other.
 */
dispatchRouter.post('/orders/:id/assign', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const { riderId, reassign } = parse(assignSchema, req.body);
  const actor = { userId: getAuth(req).userId, role: 'DISPATCHER' as const };

  try {
    await withTransaction(async (tx) => {
      const order = await lockOrder(tx, orderId);
      if (order.status !== 'READY_FOR_PICKUP' && order.status !== 'RIDER_ASSIGNED') {
        throw conflict(
          'ORDER_NOT_ASSIGNABLE',
          order.status === 'PENDING_STORE_CONFIRMATION' || order.status === 'PREPARING'
            ? 'This order is not ready for pickup yet'
            : 'A rider can no longer be assigned to this order',
          { currentStatus: order.status },
        );
      }

      let previousRider: { rider_id: string; id: string } | undefined;
      if (order.status === 'READY_FOR_PICKUP' && reassign) {
        throw conflict('NOTHING_TO_REASSIGN', 'This order has no rider yet; assign one instead');
      }
      if (order.status === 'RIDER_ASSIGNED') {
        if (!reassign) {
          throw conflict('ORDER_ALREADY_ASSIGNED', 'A rider is already assigned to this order. Use reassign to replace them.');
        }
        const current = await tx.query<{ id: string; rider_id: string }>(
          `SELECT id, rider_id FROM rider_assignments WHERE order_id = $1 AND status IN ('ASSIGNED','ACKNOWLEDGED')`,
          [orderId],
        );
        previousRider = current.rows[0];
        if (previousRider?.rider_id === riderId) {
          throw conflict('ALREADY_ASSIGNED', 'This rider is already assigned to the order');
        }
      }

      const rider = await lockAssignableRider(tx, riderId);

      if (previousRider) {
        await tx.query(`UPDATE rider_assignments SET status = 'CANCELLED', cancelled_at = now() WHERE id = $1`, [previousRider.id]);
      }
      await tx.query(`INSERT INTO rider_assignments (order_id, rider_id, assigned_by) VALUES ($1, $2, $3)`, [
        orderId,
        riderId,
        actor.userId,
      ]);
      await tx.query(
        `INSERT INTO delivery_records (order_id, rider_id) VALUES ($1, $2)
         ON CONFLICT (order_id) DO UPDATE SET rider_id = EXCLUDED.rider_id`,
        [orderId, riderId],
      );

      if (previousRider) {
        await recordHistory(tx, orderId, 'RIDER_ASSIGNED', 'RIDER_ASSIGNED', actor, `Reassigned to ${rider.full_name}`);
        await notifyUsers(tx, [previousRider.rider_id], {
          type: 'DELIVERY_UNASSIGNED',
          title: 'Delivery reassigned',
          body: `Order ${order.order_number} was reassigned to another rider. You no longer need to pick it up.`,
          orderId,
        });
      } else {
        await applyTransition(tx, order, 'RIDER_ASSIGNED', actor, { note: `Assigned to ${rider.full_name}` });
      }

      await notifyUsers(tx, [riderId], {
        type: 'DELIVERY_ASSIGNED',
        title: 'New delivery assigned',
        body: `Pick up order ${order.order_number}. Open the app for pickup and drop-off details.`,
        orderId,
      });
      await notifyUsers(tx, [order.customer_id, order.store_owner_id], {
        type: 'RIDER_ASSIGNED',
        title: 'Rider assigned',
        body: `${rider.full_name} will deliver order ${order.order_number}.`,
        orderId,
      });
    });
  } catch (err) {
    // Backstop for a race the row locks did not catch.
    if (isUniqueViolation(err, 'rider_assignments_active_rider_uq')) {
      throw conflict('RIDER_BUSY', 'This rider was just assigned to another order');
    }
    if (isUniqueViolation(err, 'rider_assignments_active_order_uq')) {
      throw conflict('ORDER_ALREADY_ASSIGNED', 'Another dispatcher just assigned this order');
    }
    throw err;
  }

  res.json(await getOrderDetailFor(pool, orderId, 'DISPATCHER'));
});

const cancelSchema = z.object({ reason: text(300, 3) });

/** Dispatchers can cancel an order at any point before the rider picks it up. */
dispatchRouter.post('/orders/:id/cancel', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  const { reason } = parse(cancelSchema, req.body);
  const actor = { userId: getAuth(req).userId, role: 'DISPATCHER' as const };
  await withTransaction(async (tx) => {
    const order = await lockOrder(tx, orderId);
    await cancelOrder(tx, order, actor, reason);
  });
  res.json(await getOrderDetailFor(pool, orderId, 'DISPATCHER'));
});

dispatchRouter.post('/orders/:id/verify-gcash', async (req, res) => {
  const orderId = parseId(req.params.id, 'Order');
  await withTransaction((tx) => markGcashPaid(tx, orderId, { verifiedBy: getAuth(req).userId }));
  res.json(await getOrderDetailFor(pool, orderId, 'DISPATCHER'));
});
