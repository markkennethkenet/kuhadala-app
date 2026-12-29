import type { Tx } from '../../db/pool.js';
import { conflict, notFound } from '../../lib/errors.js';
import type { Role } from '../auth/auth.service.js';

export const ORDER_STATUSES = [
  'PENDING_STORE_CONFIRMATION',
  'PREPARING',
  'READY_FOR_PICKUP',
  'RIDER_ASSIGNED',
  'ON_THE_WAY',
  'DELIVERED',
  'DECLINED_BY_STORE',
  'CANCELLED',
  'FAILED_DELIVERY',
] as const;
export type OrderStatus = (typeof ORDER_STATUSES)[number];

export const ACTIVE_STATUSES: OrderStatus[] = [
  'PENDING_STORE_CONFIRMATION',
  'PREPARING',
  'READY_FOR_PICKUP',
  'RIDER_ASSIGNED',
  'ON_THE_WAY',
];
export const FINAL_STATUSES: OrderStatus[] = ['DELIVERED', 'DECLINED_BY_STORE', 'CANCELLED', 'FAILED_DELIVERY'];

/** Statuses from which an order can still be cancelled (before the rider picks it up). */
export const CANCELLABLE_STATUSES: OrderStatus[] = ['PENDING_STORE_CONFIRMATION', 'PREPARING', 'READY_FOR_PICKUP', 'RIDER_ASSIGNED'];

/**
 * The single source of truth for the order lifecycle: which status may follow
 * which, and which roles are allowed to make that change.
 *
 *   PENDING_STORE_CONFIRMATION --store--> PREPARING --store--> READY_FOR_PICKUP
 *        |                                                         |
 *        +--store--> DECLINED_BY_STORE                       dispatcher
 *                                                                  v
 *                    DELIVERED <--rider-- ON_THE_WAY <--rider-- RIDER_ASSIGNED
 *                                             |
 *                                             +--rider--> FAILED_DELIVERY
 *
 *   CANCELLED: by the customer while the store has not accepted yet, and by a
 *   dispatcher or admin at any point before pickup.
 */
const STAFF_CANCEL: Role[] = ['DISPATCHER', 'ADMIN'];
const TRANSITIONS: Record<OrderStatus, Partial<Record<OrderStatus, Role[]>>> = {
  PENDING_STORE_CONFIRMATION: { PREPARING: ['STORE'], DECLINED_BY_STORE: ['STORE'], CANCELLED: ['CUSTOMER', ...STAFF_CANCEL] },
  PREPARING: { READY_FOR_PICKUP: ['STORE'], CANCELLED: STAFF_CANCEL },
  READY_FOR_PICKUP: { RIDER_ASSIGNED: ['DISPATCHER', 'RIDER'], CANCELLED: STAFF_CANCEL },
  RIDER_ASSIGNED: { ON_THE_WAY: ['RIDER'], READY_FOR_PICKUP: ['RIDER'], CANCELLED: STAFF_CANCEL },
  ON_THE_WAY: { DELIVERED: ['RIDER'], FAILED_DELIVERY: ['RIDER'] },
  DELIVERED: {},
  DECLINED_BY_STORE: {},
  CANCELLED: {},
  FAILED_DELIVERY: {},
};

const STATUS_LABELS: Record<OrderStatus, string> = {
  PENDING_STORE_CONFIRMATION: 'Pending store confirmation',
  PREPARING: 'Preparing',
  READY_FOR_PICKUP: 'Ready for pickup',
  RIDER_ASSIGNED: 'Rider assigned',
  ON_THE_WAY: 'On the way',
  DELIVERED: 'Delivered',
  DECLINED_BY_STORE: 'Declined by store',
  CANCELLED: 'Cancelled',
  FAILED_DELIVERY: 'Delivery failed',
};

export const statusLabel = (s: OrderStatus) => STATUS_LABELS[s];

export function canTransition(from: OrderStatus, to: OrderStatus, role: Role): boolean {
  return TRANSITIONS[from][to]?.includes(role) ?? false;
}

export function assertTransition(from: OrderStatus, to: OrderStatus, role: Role): void {
  if (!canTransition(from, to, role)) {
    throw conflict(
      'INVALID_STATUS_TRANSITION',
      `This order is "${statusLabel(from)}" and cannot be changed to "${statusLabel(to)}"`,
      { currentStatus: from, requestedStatus: to },
    );
  }
}

/** Timestamp column stamped when an order enters a status. */
const STATUS_TIMESTAMP: Partial<Record<OrderStatus, string>> = {
  PREPARING: 'accepted_at',
  READY_FOR_PICKUP: 'ready_at',
  DELIVERED: 'delivered_at',
  DECLINED_BY_STORE: 'declined_at',
  CANCELLED: 'cancelled_at',
  FAILED_DELIVERY: 'failed_at',
};

export interface LockedOrder {
  id: string;
  order_number: string;
  status: OrderStatus;
  customer_id: string;
  store_id: string;
  store_owner_id: string;
  total_centavos: number;
  rider_earning_centavos: number;
}

/**
 * Locks the order row for the rest of the transaction. Callers scope the
 * lookup (e.g. to a store) so other parties' orders look like they do not exist.
 */
export async function lockOrder(tx: Tx, orderId: string, scope: { storeId?: string } = {}): Promise<LockedOrder> {
  const params: unknown[] = [orderId];
  let where = 'o.id = $1';
  if (scope.storeId) {
    params.push(scope.storeId);
    where += ' AND o.store_id = $2';
  }
  const { rows } = await tx.query<LockedOrder>(
    `SELECT o.id, o.order_number, o.status, o.customer_id, o.store_id, s.owner_user_id AS store_owner_id, o.total_centavos,
            o.rider_earning_centavos
       FROM orders o JOIN stores s ON s.id = o.store_id
      WHERE ${where}
      FOR UPDATE OF o`,
    params,
  );
  const order = rows[0];
  if (!order) throw notFound('Order not found');
  return order;
}

export interface Actor {
  userId: string;
  role: Role;
}

/**
 * Validates and applies a status change on a locked order, and records who
 * made it in the status history.
 */
export async function applyTransition(
  tx: Tx,
  order: LockedOrder,
  to: OrderStatus,
  actor: Actor,
  opts: { note?: string | null; declineReason?: string; cancelReason?: string; failureReason?: string } = {},
): Promise<void> {
  assertTransition(order.status, to, actor.role);

  const sets = ['status = $2'];
  const params: unknown[] = [order.id, to, order.status];
  const tsColumn = STATUS_TIMESTAMP[to];
  if (tsColumn) sets.push(`${tsColumn} = now()`);
  if (to === 'DECLINED_BY_STORE') {
    params.push(opts.declineReason);
    sets.push(`decline_reason = $${params.length}`);
  }
  if (to === 'CANCELLED') {
    params.push(opts.cancelReason);
    sets.push(`cancel_reason = $${params.length}`);
  }
  if (to === 'FAILED_DELIVERY') {
    params.push(opts.failureReason);
    sets.push(`failure_reason = $${params.length}`);
  }

  const { rowCount } = await tx.query(`UPDATE orders SET ${sets.join(', ')} WHERE id = $1 AND status = $3`, params);
  if (rowCount !== 1) {
    // Only reachable if the row was not locked by the caller.
    throw conflict('ORDER_CHANGED', 'This order was updated by someone else. Refresh and try again.');
  }

  await recordHistory(
    tx,
    order.id,
    order.status,
    to,
    actor,
    opts.note ?? opts.declineReason ?? opts.cancelReason ?? opts.failureReason ?? null,
  );
  order.status = to;
}

export async function recordHistory(
  tx: Tx,
  orderId: string,
  from: OrderStatus | null,
  to: OrderStatus,
  actor: Actor,
  note: string | null,
): Promise<void> {
  await tx.query(
    `INSERT INTO order_status_history (order_id, from_status, to_status, changed_by, changed_by_role, note)
     VALUES ($1, $2, $3, $4, $5, $6)`,
    [orderId, from, to, actor.userId, actor.role, note],
  );
}
