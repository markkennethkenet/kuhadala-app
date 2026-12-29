import type { Db, Tx } from '../../db/pool.js';
import { AppError, notFound } from '../../lib/errors.js';
import { peso } from '../../lib/money.js';
import { notifyUsers } from '../notifications/notification.service.js';

/**
 * Rider cash ledger.
 *
 * Cash model (pilot): the rider pays the store its payout (subtotal minus
 * commission) at pickup, collects the full total from the customer, keeps
 * their delivery earning, and owes Kuhadala the rest:
 *
 *     (total - store_payout) - rider_earning
 *   = commission + delivery_fee + quick_stop_fee - rider_earning
 *
 * On normal COD orders this equals commission + platform_fee. On Suki Card
 * FREE delivery COD orders (delivery_fee = 0), this automatically credits the
 * rider their full rider_earning so riders never lose money on a free reward.
 * A positive balance means the rider owes Kuhadala; negative means Kuhadala
 * owes the rider.
 */
const BALANCE_SQL = `
  SELECT rp.user_id AS rider_id, u.full_name, u.phone, u.is_active,
         COALESCE(c.collected_count, 0) AS collected_count,
         COALESCE(c.owed_from_orders, 0) AS owed_from_orders,
         COALESCE(f.compensated_count, 0) AS compensated_count,
         COALESCE(f.compensation, 0) AS compensation,
         COALESCE(m.remitted, 0) AS remitted,
         COALESCE(m.paid_out, 0) AS paid_out,
         m.last_movement_at
    FROM rider_profiles rp
    JOIN users u ON u.id = rp.user_id
    LEFT JOIN LATERAL (
      SELECT count(*) AS collected_count,
             sum(o.commission_centavos + o.delivery_fee_centavos + o.quick_stop_fee_centavos - o.rider_earning_centavos) AS owed_from_orders
        FROM payments p JOIN orders o ON o.id = p.order_id
       WHERE p.method = 'COD' AND p.status = 'COLLECTED' AND p.collected_by = rp.user_id
    ) c ON true
    LEFT JOIN LATERAL (
      SELECT count(*) AS compensated_count, sum(o.rider_earning_centavos) AS compensation
        FROM orders o JOIN delivery_records dr ON dr.order_id = o.id
       WHERE dr.rider_id = rp.user_id
         AND ((o.status = 'FAILED_DELIVERY' AND o.failure_compensated)
              OR (o.status = 'DELIVERED' AND o.payment_method = 'GCASH'))
    ) f ON true
    LEFT JOIN LATERAL (
      SELECT sum(amount_centavos) FILTER (WHERE kind = 'REMITTANCE') AS remitted,
             sum(amount_centavos) FILTER (WHERE kind = 'PAYOUT') AS paid_out,
             max(created_at) AS last_movement_at
        FROM rider_cash_movements WHERE rider_id = rp.user_id
    ) m ON true`;

interface BalanceRow {
  rider_id: string;
  full_name: string;
  phone: string | null;
  is_active: boolean;
  collected_count: number;
  owed_from_orders: number;
  compensated_count: number;
  compensation: number;
  remitted: number;
  paid_out: number;
  last_movement_at: Date | null;
}

const toBalance = (r: BalanceRow) => ({
  riderId: r.rider_id,
  fullName: r.full_name,
  phone: r.phone,
  isActive: r.is_active,
  collectedOrderCount: r.collected_count,
  owedFromOrdersCentavos: r.owed_from_orders,
  compensatedFailedCount: r.compensated_count,
  compensationCentavos: r.compensation,
  remittedCentavos: r.remitted,
  paidOutCentavos: r.paid_out,
  /** Positive: the rider owes Kuhadala. Negative: Kuhadala owes the rider. */
  balanceCentavos: r.owed_from_orders - r.compensation - r.remitted + r.paid_out,
  lastMovementAt: r.last_movement_at,
});

export type RiderBalance = ReturnType<typeof toBalance>;

export async function listRiderBalances(db: Db): Promise<RiderBalance[]> {
  const { rows } = await db.query<BalanceRow>(`${BALANCE_SQL} ORDER BY u.is_active DESC, u.full_name`);
  return rows.map(toBalance);
}

export async function getRiderBalance(db: Db, riderId: string): Promise<RiderBalance> {
  const { rows } = await db.query<BalanceRow>(`${BALANCE_SQL} WHERE rp.user_id = $1`, [riderId]);
  if (!rows[0]) throw notFound('Rider not found', 'RIDER_NOT_FOUND');
  return toBalance(rows[0]);
}

export async function listCashMovements(db: Db, riderId: string, limit = 50, offset = 0) {
  const { rows } = await db.query<{
    id: string;
    kind: 'REMITTANCE' | 'PAYOUT';
    amount_centavos: number;
    note: string | null;
    recorded_by_name: string;
    created_at: Date;
  }>(
    `SELECT m.id, m.kind, m.amount_centavos, m.note, u.full_name AS recorded_by_name, m.created_at
       FROM rider_cash_movements m JOIN users u ON u.id = m.recorded_by
      WHERE m.rider_id = $1
      ORDER BY m.created_at DESC
      LIMIT $2 OFFSET $3`,
    [riderId, limit, offset],
  );
  return rows.map((m) => ({
    id: m.id,
    kind: m.kind,
    amountCentavos: m.amount_centavos,
    note: m.note,
    recordedByName: m.recorded_by_name,
    createdAt: m.created_at,
  }));
}

/** Records cash handed over between a rider and Kuhadala, and tells the rider. */
export async function recordCashMovement(
  tx: Tx,
  input: { riderId: string; kind: 'REMITTANCE' | 'PAYOUT'; amountCentavos: number; note: string | null; recordedBy: string },
) {
  const rider = await tx.query('SELECT 1 FROM rider_profiles WHERE user_id = $1 FOR UPDATE', [input.riderId]);
  if (rider.rowCount === 0) throw notFound('Rider not found', 'RIDER_NOT_FOUND');
  if (input.amountCentavos <= 0) throw new AppError(400, 'VALIDATION_ERROR', 'Amount must be greater than zero');
  await tx.query(
    `INSERT INTO rider_cash_movements (rider_id, kind, amount_centavos, note, recorded_by) VALUES ($1, $2, $3, $4, $5)`,
    [input.riderId, input.kind, input.amountCentavos, input.note, input.recordedBy],
  );
  await notifyUsers(tx, [input.riderId], {
    type: 'CASH_REMITTANCE',
    title: input.kind === 'REMITTANCE' ? 'Remittance received' : 'Payout sent',
    body:
      input.kind === 'REMITTANCE'
        ? `Kuhadala recorded your remittance of ${peso(input.amountCentavos)}.`
        : `Kuhadala recorded a payout of ${peso(input.amountCentavos)} to you.`,
  });
}

/** A rider's deliveries and earnings between two instants. */
export async function riderEarnings(db: Db, riderId: string, from: Date, to: Date) {
  const { rows } = await db.query<{ delivered: number; failed: number; earnings: number; cash_collected: number }>(
    `SELECT count(*) FILTER (WHERE o.status = 'DELIVERED') AS delivered,
            count(*) FILTER (WHERE o.status = 'FAILED_DELIVERY') AS failed,
            COALESCE(sum(o.rider_earning_centavos) FILTER (WHERE o.status = 'DELIVERED'
                       OR (o.status = 'FAILED_DELIVERY' AND o.failure_compensated)), 0) AS earnings,
            COALESCE(sum(p.collected_amount_centavos) FILTER (WHERE p.status = 'COLLECTED'), 0) AS cash_collected
       FROM orders o
       JOIN delivery_records dr ON dr.order_id = o.id
       JOIN payments p ON p.order_id = o.id
      WHERE dr.rider_id = $1
        AND COALESCE(o.delivered_at, o.failed_at) >= $2 AND COALESCE(o.delivered_at, o.failed_at) < $3`,
    [riderId, from, to],
  );
  const r = rows[0]!;
  return {
    deliveredCount: r.delivered,
    failedCount: r.failed,
    earningsCentavos: r.earnings,
    cashCollectedCentavos: r.cash_collected,
  };
}
