import type { Tx } from '../../db/pool.js';
import { conflict } from '../../lib/errors.js';
import { notifyUsers } from '../notifications/notification.service.js';
import { type Actor, CANCELLABLE_STATUSES, type LockedOrder, applyTransition, statusLabel } from './workflow.js';

/**
 * Cancels an order that has not been picked up yet: returns reserved stock,
 * voids the COD payment, releases the rider and tells everyone involved.
 * Customers may only cancel before the store accepts (enforced by the workflow).
 */
export async function cancelOrder(tx: Tx, order: LockedOrder, actor: Actor, reason: string): Promise<void> {
  if (!CANCELLABLE_STATUSES.includes(order.status)) {
    throw conflict(
      'ORDER_NOT_CANCELLABLE',
      order.status === 'ON_THE_WAY'
        ? 'This order is already on the way and can no longer be cancelled'
        : `This order is "${statusLabel(order.status)}" and can no longer be cancelled`,
      { currentStatus: order.status },
    );
  }
  if (actor.role === 'CUSTOMER' && order.status !== 'PENDING_STORE_CONFIRMATION') {
    throw conflict(
      'ORDER_NOT_CANCELLABLE',
      'The store already accepted this order. Please contact Kuhadala support to cancel it.',
      { currentStatus: order.status },
    );
  }

  const assignment = await tx.query<{ id: string; rider_id: string }>(
    `UPDATE rider_assignments SET status = 'CANCELLED', cancelled_at = now()
      WHERE order_id = $1 AND status IN ('ASSIGNED','ACKNOWLEDGED')
      RETURNING id, rider_id`,
    [order.id],
  );

  await applyTransition(tx, order, 'CANCELLED', actor, { cancelReason: reason });
  await tx.query(
    `UPDATE products p SET stock_quantity = p.stock_quantity + oi.quantity
       FROM order_items oi
      WHERE oi.order_id = $1 AND oi.product_id = p.id AND p.stock_quantity IS NOT NULL`,
    [order.id],
  );
  await tx.query(`UPDATE payments SET status = 'VOIDED' WHERE order_id = $1 AND status = 'PENDING'`, [order.id]);

  const byCustomer = actor.role === 'CUSTOMER';
  const body = byCustomer
    ? `Order ${order.order_number} was cancelled by the customer.`
    : `Order ${order.order_number} was cancelled: ${reason}`;
  await notifyUsers(tx, byCustomer ? [order.store_owner_id] : [order.customer_id, order.store_owner_id], {
    type: 'ORDER_CANCELLED',
    title: 'Order cancelled',
    body,
    orderId: order.id,
  });
  const rider = assignment.rows[0];
  if (rider) {
    await notifyUsers(tx, [rider.rider_id], {
      type: 'DELIVERY_UNASSIGNED',
      title: 'Delivery cancelled',
      body: `Order ${order.order_number} was cancelled. You no longer need to pick it up.`,
      orderId: order.id,
    });
  }
}
