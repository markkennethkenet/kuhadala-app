import { Router } from 'express';
import { type Tx, pool, withTransaction } from '../../db/pool.js';
import { conflict, notFound, unauthorized } from '../../lib/errors.js';
import { env } from '../../config/env.js';
import { notifyUsers } from '../notifications/notification.service.js';
import { verifyPaymongoSignature } from './paymongo.js';

/**
 * Marks a PENDING GCash payment as COLLECTED (used by both the PayMongo webhook
 * and manual Admin/Dispatcher verification for Direct GCash).
 */
export async function markGcashPaid(
  tx: Tx,
  orderId: string,
  opts: { verifiedBy?: string | null; referenceNumber?: string | null } = {},
): Promise<boolean> {
  const { rows } = await tx.query<{
    id: string;
    method: string;
    status: string;
    amount_centavos: number;
    order_number: string;
    customer_id: string;
    store_owner_id: string;
  }>(
    `SELECT p.id, p.method, p.status, p.amount_centavos, o.order_number, o.customer_id, s.owner_user_id AS store_owner_id
       FROM payments p
       JOIN orders o ON o.id = p.order_id
       JOIN stores s ON s.id = o.store_id
      WHERE p.order_id = $1
      FOR UPDATE OF p`,
    [orderId],
  );
  const p = rows[0];
  if (!p) throw notFound('Order not found');
  if (p.method !== 'GCASH') throw conflict('NOT_GCASH_ORDER', 'This order is not a GCash payment');
  if (p.status === 'COLLECTED') return false; // idempotent
  if (p.status !== 'PENDING') throw conflict('PAYMENT_NOT_PENDING', 'This GCash payment can no longer be verified');

  await tx.query(
    `UPDATE payments
        SET status = 'COLLECTED',
            collected_by = COALESCE($2, collected_by),
            collected_at = now(),
            collected_amount_centavos = amount_centavos,
            reference_number = COALESCE($3, reference_number)
      WHERE id = $1`,
    [p.id, opts.verifiedBy ?? null, opts.referenceNumber ?? null],
  );

  await notifyUsers(tx, [p.customer_id, p.store_owner_id], {
    type: 'PAYMENT_COLLECTED',
    title: 'GCash payment confirmed',
    body: `GCash payment for order ${p.order_number} has been verified. No cash needed on delivery.`,
    orderId,
  });
  return true;
}

export const webhookRouter = Router();

/**
 * PayMongo webhook endpoint (expects raw Buffer body for HMAC signature verification).
 * Configure in PayMongo Dashboard -> Webhooks -> checkout_session.payment.paid.
 */
webhookRouter.post('/paymongo', async (req, res) => {
  const rawBody = Buffer.isBuffer(req.body) ? req.body : Buffer.from(JSON.stringify(req.body ?? {}));
  if (env.paymongoWebhookSecret) {
    const sig = req.header('Paymongo-Signature');
    if (!verifyPaymongoSignature(rawBody, sig, env.paymongoWebhookSecret)) {
      throw unauthorized('Invalid webhook signature', 'INVALID_SIGNATURE');
    }
  }

  const event = JSON.parse(rawBody.toString('utf8')) as {
    data?: {
      attributes?: {
        type?: string;
        data?: {
          id?: string;
          attributes?: {
            metadata?: { orderId?: string };
            payments?: { id?: string }[];
          };
        };
      };
    };
  };

  const eventType = event.data?.attributes?.type;
  if (eventType === 'checkout_session.payment.paid') {
    const session = event.data?.attributes?.data;
    const sessionId = session?.id;
    const paymentId = session?.attributes?.payments?.[0]?.id ?? sessionId ?? null;
    if (sessionId) {
      await withTransaction(async (tx) => {
        const found = await tx.query<{ order_id: string }>(
          'SELECT order_id FROM payments WHERE provider_session_id = $1',
          [sessionId],
        );
        const orderId = found.rows[0]?.order_id ?? session?.attributes?.metadata?.orderId;
        if (orderId) {
          await markGcashPaid(tx, orderId, { verifiedBy: null, referenceNumber: paymentId });
        }
      });
    }
  }

  res.json({ received: true });
});
