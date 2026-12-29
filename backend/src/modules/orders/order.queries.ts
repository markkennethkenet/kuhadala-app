import type { Db } from '../../db/pool.js';
import { notFound } from '../../lib/errors.js';
import type { Role } from '../auth/auth.service.js';
import { type OrderStatus, statusLabel } from './workflow.js';

/** The assignment shown for an order: the current one, or the one that completed it. */
const CURRENT_ASSIGNMENT = `
  LEFT JOIN LATERAL (
    SELECT ra.* FROM rider_assignments ra
     WHERE ra.order_id = o.id AND ra.status <> 'CANCELLED'
     ORDER BY ra.assigned_at DESC
     LIMIT 1
  ) ra ON true`;

interface OrderDetailRow {
  id: string;
  order_number: string;
  status: OrderStatus;
  store_id: string;
  store_name: string;
  store_address: string | null;
  store_phone: string | null;
  customer_id: string;
  customer_name: string;
  customer_phone: string | null;
  service_area_id: string;
  barangay: string;
  municipality: string;
  province: string;
  delivery_address_line: string;
  delivery_landmark: string | null;
  delivery_instructions: string | null;
  delivery_lat: number | null;
  delivery_lng: number | null;
  contact_name: string;
  contact_phone: string;
  subtotal_centavos: number;
  delivery_fee_centavos: number;
  total_centavos: number;
  payment_method: string;
  payment_status: string;
  payment_amount: number;
  payment_collected_at: Date | null;
  payment_collected_amount: number | null;
  payment_provider: string | null;
  payment_reference_number: string | null;
  payment_checkout_url: string | null;
  decline_reason: string | null;
  created_at: Date;
  updated_at: Date;
  accepted_at: Date | null;
  ready_at: Date | null;
  delivered_at: Date | null;
  declined_at: Date | null;
  rider_id: string | null;
  rider_name: string | null;
  rider_phone: string | null;
  vehicle_type: string | null;
  plate_number: string | null;
  assignment_status: string | null;
  assigned_at: Date | null;
  acknowledged_at: Date | null;
  picked_up_at: Date | null;
  commission_bps: number;
  commission_centavos: number;
  platform_fee_centavos: number;
  rider_earning_centavos: number;
  cancelled_at: Date | null;
  cancel_reason: string | null;
  failed_at: Date | null;
  failure_reason: string | null;
  failure_compensated: boolean;
  call_attempts: number | null;
  delivery_proof_image_url: string | null;
  review_rating: number | null;
  review_comment: string | null;
  quick_stop_note: string | null;
  quick_stop_fee_centavos: number;
  is_gift: boolean;
  gift_sender_name: string | null;
  gift_message: string | null;
  suki_free_delivery: boolean;
}

export async function getOrderDetail(db: Db, orderId: string) {
  const { rows } = await db.query<OrderDetailRow>(
    `SELECT o.id, o.order_number, o.status, o.store_id, s.name AS store_name,
            sp.address_line AS store_address, sp.contact_phone AS store_phone,
            o.customer_id, cu.full_name AS customer_name, cu.phone AS customer_phone,
            o.service_area_id, sa.barangay, sa.municipality, sa.province,
            o.delivery_address_line, o.delivery_landmark, o.delivery_instructions,
            o.delivery_lat, o.delivery_lng,
            o.contact_name, o.contact_phone,
            o.subtotal_centavos, o.delivery_fee_centavos, o.total_centavos,
            p.method AS payment_method, p.status AS payment_status, p.amount_centavos AS payment_amount,
            p.collected_at AS payment_collected_at, p.collected_amount_centavos AS payment_collected_amount,
            p.provider AS payment_provider, p.reference_number AS payment_reference_number, p.checkout_url AS payment_checkout_url,
            o.decline_reason, o.created_at, o.updated_at, o.accepted_at, o.ready_at, o.delivered_at, o.declined_at,
            ra.rider_id, ru.full_name AS rider_name, ru.phone AS rider_phone,
            rp.vehicle_type, rp.plate_number, ra.status AS assignment_status, ra.assigned_at, ra.acknowledged_at,
            dr.picked_up_at, o.commission_bps, o.commission_centavos, o.platform_fee_centavos, o.rider_earning_centavos,
            o.cancelled_at, o.cancel_reason, o.failed_at, o.failure_reason, o.failure_compensated, dr.call_attempts,
            o.delivery_proof_image_url, sr.rating AS review_rating, sr.comment AS review_comment,
            o.quick_stop_note, o.quick_stop_fee_centavos, o.is_gift, o.gift_sender_name, o.gift_message, o.suki_free_delivery
       FROM orders o
       JOIN stores s ON s.id = o.store_id
       LEFT JOIN store_profiles sp ON sp.store_id = s.id
       JOIN users cu ON cu.id = o.customer_id
       JOIN service_areas sa ON sa.id = o.service_area_id
       JOIN payments p ON p.order_id = o.id
       ${CURRENT_ASSIGNMENT}
       LEFT JOIN users ru ON ru.id = ra.rider_id
       LEFT JOIN rider_profiles rp ON rp.user_id = ra.rider_id
       LEFT JOIN delivery_records dr ON dr.order_id = o.id
       LEFT JOIN store_reviews sr ON sr.order_id = o.id
      WHERE o.id = $1`,
    [orderId],
  );
  const o = rows[0];
  if (!o) throw notFound('Order not found');

  const [items, history] = await Promise.all([
    db.query<{
      product_id: string;
      product_name: string;
      unit_price_centavos: number;
      quantity: number;
      line_total_centavos: number;
    }>(
      `SELECT product_id, product_name, unit_price_centavos, quantity, line_total_centavos
         FROM order_items WHERE order_id = $1 ORDER BY product_name`,
      [orderId],
    ),
    db.query<{
      from_status: OrderStatus | null;
      to_status: OrderStatus;
      changed_by_name: string;
      changed_by_role: Role;
      note: string | null;
      created_at: Date;
    }>(
      `SELECT h.from_status, h.to_status, u.full_name AS changed_by_name, h.changed_by_role, h.note, h.created_at
         FROM order_status_history h JOIN users u ON u.id = h.changed_by
        WHERE h.order_id = $1 ORDER BY h.created_at, h.id`,
      [orderId],
    ),
  ]);

  return {
    id: o.id,
    orderNumber: o.order_number,
    status: o.status,
    statusLabel: statusLabel(o.status),
    createdAt: o.created_at,
    updatedAt: o.updated_at,
    acceptedAt: o.accepted_at,
    readyAt: o.ready_at,
    pickedUpAt: o.picked_up_at,
    deliveredAt: o.delivered_at,
    declinedAt: o.declined_at,
    declineReason: o.decline_reason,
    cancelledAt: o.cancelled_at,
    cancelReason: o.cancel_reason,
    failedAt: o.failed_at,
    failureReason: o.failure_reason,
    callAttempts: o.call_attempts,
    deliveryProofImageUrl: o.delivery_proof_image_url,
    review: o.review_rating != null ? { rating: o.review_rating, comment: o.review_comment } : null,
    quickStopNote: o.quick_stop_note,
    quickStopFeeCentavos: o.quick_stop_fee_centavos,
    isGift: o.is_gift,
    giftSenderName: o.gift_sender_name,
    giftMessage: o.gift_message,
    sukiFreeDelivery: o.suki_free_delivery,
    store: { id: o.store_id, name: o.store_name, addressLine: o.store_address, contactPhone: o.store_phone },
    customer: { id: o.customer_id, fullName: o.customer_name, phone: o.customer_phone },
    delivery: {
      serviceArea: { id: o.service_area_id, barangay: o.barangay, municipality: o.municipality, province: o.province },
      addressLine: o.delivery_address_line,
      landmark: o.delivery_landmark,
      instructions: o.delivery_instructions,
      contactName: o.contact_name,
      contactPhone: o.contact_phone,
      latitude: o.delivery_lat,
      longitude: o.delivery_lng,
    },
    items: items.rows.map((i) => ({
      productId: i.product_id,
      productName: i.product_name,
      unitPriceCentavos: i.unit_price_centavos,
      quantity: i.quantity,
      lineTotalCentavos: i.line_total_centavos,
    })),
    subtotalCentavos: o.subtotal_centavos,
    deliveryFeeCentavos: o.delivery_fee_centavos,
    totalCentavos: o.total_centavos,
    payment: {
      method: o.payment_method,
      status: o.payment_status,
      amountCentavos: o.payment_amount,
      collectedAt: o.payment_collected_at,
      collectedAmountCentavos: o.payment_collected_amount,
      provider: o.payment_provider,
      referenceNumber: o.payment_reference_number,
      checkoutUrl: o.payment_checkout_url,
    },
    /** How the money is divided. Trimmed per role by forRole(). */
    settlement: {
      commissionBps: o.commission_bps as number | undefined,
      commissionCentavos: o.commission_centavos as number | undefined,
      storePayoutCentavos: (o.subtotal_centavos - o.commission_centavos) as number | undefined,
      platformFeeCentavos: o.platform_fee_centavos as number | undefined,
      riderEarningCentavos: o.rider_earning_centavos as number | undefined,
      failureCompensated: o.failure_compensated as boolean | undefined,
    } as Settlement | null,
    rider: o.rider_id
      ? {
          id: o.rider_id,
          fullName: o.rider_name,
          phone: o.rider_phone,
          vehicleType: o.vehicle_type,
          plateNumber: o.plate_number,
          assignmentStatus: o.assignment_status,
          assignedAt: o.assigned_at,
          acknowledgedAt: o.acknowledged_at,
        }
      : null,
    statusHistory: history.rows.map((h) => ({
      fromStatus: h.from_status,
      toStatus: h.to_status,
      toStatusLabel: statusLabel(h.to_status),
      changedByName: h.changed_by_name,
      changedByRole: h.changed_by_role,
      note: h.note,
      createdAt: h.created_at,
    })),
  };
}

export type OrderDetail = Awaited<ReturnType<typeof getOrderDetail>>;

export interface Settlement {
  commissionBps?: number;
  commissionCentavos?: number;
  storePayoutCentavos?: number;
  platformFeeCentavos?: number;
  riderEarningCentavos?: number;
  failureCompensated?: boolean;
}

/**
 * Each role sees only its part of the money split: customers see none of it,
 * stores see their commission and payout, riders see their earning and how
 * much to pay the store at pickup. Dispatchers and admins see everything.
 */
export function forRole(detail: OrderDetail, role: Role): OrderDetail {
  const s = detail.settlement;
  if (!s) return detail;
  switch (role) {
    case 'CUSTOMER':
      return { ...detail, settlement: null };
    case 'STORE':
      return {
        ...detail,
        settlement: { commissionBps: s.commissionBps, commissionCentavos: s.commissionCentavos, storePayoutCentavos: s.storePayoutCentavos },
      };
    case 'RIDER':
      return {
        ...detail,
        settlement: {
          storePayoutCentavos: s.storePayoutCentavos,
          riderEarningCentavos: s.riderEarningCentavos,
          failureCompensated: s.failureCompensated,
        },
      };
    default:
      return detail;
  }
}

/** Loads an order detail already trimmed for the caller's role. */
export async function getOrderDetailFor(db: Db, orderId: string, role: Role) {
  return forRole(await getOrderDetail(db, orderId), role);
}

export interface OrderListFilter {
  customerId?: string;
  storeId?: string;
  /** Orders this rider is (or was, until completion) assigned to. Reassigned-away orders are excluded. */
  riderId?: string;
  /** Rider "active" view: current assignment, or delivered but cash not yet confirmed. */
  riderActiveOnly?: boolean;
  /** Rider "history" view: completed deliveries. */
  riderCompletedOnly?: boolean;
  statuses?: OrderStatus[];
  oldestFirst?: boolean;
  limit: number;
  offset: number;
}

interface OrderSummaryRow {
  id: string;
  order_number: string;
  status: OrderStatus;
  created_at: Date;
  updated_at: Date;
  total_centavos: number;
  store_id: string;
  store_name: string;
  customer_name: string;
  barangay: string;
  delivery_address_line: string;
  payment_method: string;
  payment_status: string;
  payment_reference_number: string | null;
  item_count: number;
  rider_id: string | null;
  rider_name: string | null;
  assignment_status: string | null;
}

export async function listOrders(db: Db, f: OrderListFilter) {
  const where: string[] = [];
  const params: unknown[] = [];
  const add = (sql: string, value: unknown) => {
    params.push(value);
    where.push(sql.replace('?', `$${params.length}`));
  };

  if (f.customerId) add('o.customer_id = ?', f.customerId);
  if (f.storeId) add('o.store_id = ?', f.storeId);
  if (f.statuses?.length) add('o.status = ANY(?::order_status[])', f.statuses);
  if (f.riderId) {
    params.push(f.riderId);
    const r = `$${params.length}`;
    if (f.riderActiveOnly) {
      where.push(`EXISTS (SELECT 1 FROM rider_assignments x WHERE x.order_id = o.id AND x.rider_id = ${r}
                   AND (x.status IN ('ASSIGNED','ACKNOWLEDGED') OR (x.status = 'COMPLETED' AND p.method = 'COD' AND p.status = 'PENDING')))`);
    } else if (f.riderCompletedOnly) {
      where.push(`EXISTS (SELECT 1 FROM rider_assignments x WHERE x.order_id = o.id AND x.rider_id = ${r} AND x.status = 'COMPLETED')`);
    } else {
      where.push(`EXISTS (SELECT 1 FROM rider_assignments x WHERE x.order_id = o.id AND x.rider_id = ${r} AND x.status <> 'CANCELLED')`);
    }
  }

  params.push(f.limit, f.offset);
  const { rows } = await db.query<OrderSummaryRow>(
    `SELECT o.id, o.order_number, o.status, o.created_at, o.updated_at, o.total_centavos,
            o.store_id, s.name AS store_name, cu.full_name AS customer_name, sa.barangay, o.delivery_address_line,
            p.method AS payment_method, p.status AS payment_status, p.reference_number AS payment_reference_number,
            (SELECT COALESCE(sum(oi.quantity), 0) FROM order_items oi WHERE oi.order_id = o.id) AS item_count,
            ra.rider_id, ru.full_name AS rider_name, ra.status AS assignment_status
       FROM orders o
       JOIN stores s ON s.id = o.store_id
       JOIN users cu ON cu.id = o.customer_id
       JOIN service_areas sa ON sa.id = o.service_area_id
       JOIN payments p ON p.order_id = o.id
       ${CURRENT_ASSIGNMENT}
       LEFT JOIN users ru ON ru.id = ra.rider_id
      ${where.length ? 'WHERE ' + where.join(' AND ') : ''}
      ORDER BY o.created_at ${f.oldestFirst ? 'ASC' : 'DESC'}
      LIMIT $${params.length - 1} OFFSET $${params.length}`,
    params,
  );

  return rows.map((r) => ({
    id: r.id,
    orderNumber: r.order_number,
    status: r.status,
    statusLabel: statusLabel(r.status),
    createdAt: r.created_at,
    updatedAt: r.updated_at,
    totalCentavos: r.total_centavos,
    storeId: r.store_id,
    storeName: r.store_name,
    customerName: r.customer_name,
    barangay: r.barangay,
    deliveryAddressLine: r.delivery_address_line,
    paymentMethod: r.payment_method,
    paymentStatus: r.payment_status,
    paymentReferenceNumber: r.payment_reference_number,
    itemCount: r.item_count,
    riderId: r.rider_id,
    riderName: r.rider_name,
    assignmentStatus: r.assignment_status,
  }));
}
