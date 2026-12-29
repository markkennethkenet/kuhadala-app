import crypto from 'node:crypto';
import { env } from '../../config/env.js';

export interface PaymongoCheckoutInput {
  orderId: string;
  orderNumber: string;
  amountCentavos: number;
  description: string;
  customerName: string;
  customerPhone: string;
}

export interface PaymongoCheckoutSession {
  sessionId: string;
  checkoutUrl: string;
}

/**
 * Creates a PayMongo Checkout Session restricted to GCash.
 * Requires PAYMONGO_SECRET_KEY (sk_test_... or sk_live_...).
 */
export async function createPaymongoGcashCheckout(input: PaymongoCheckoutInput): Promise<PaymongoCheckoutSession> {
  if (!env.paymongoSecretKey) throw new Error('PAYMONGO_SECRET_KEY is not configured');

  const auth = Buffer.from(`${env.paymongoSecretKey}:`).toString('base64');
  const baseUrl = env.publicBaseUrl ?? 'https://kuhadala.ph';
  const res = await fetch('https://api.paymongo.com/v1/checkout_sessions', {
    method: 'POST',
    headers: {
      Authorization: `Basic ${auth}`,
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({
      data: {
        attributes: {
          billing: { name: input.customerName, phone: input.customerPhone },
          description: input.description,
          line_items: [
            {
              currency: 'PHP',
              amount: input.amountCentavos,
              name: `Kuhadala Order ${input.orderNumber}`,
              quantity: 1,
            },
          ],
          payment_method_types: ['gcash'],
          reference_number: input.orderNumber,
          metadata: { orderId: input.orderId, orderNumber: input.orderNumber },
          success_url: `${baseUrl}/payment-result?status=success&order=${encodeURIComponent(input.orderNumber)}`,
          cancel_url: `${baseUrl}/payment-result?status=cancelled&order=${encodeURIComponent(input.orderNumber)}`,
          show_description: true,
          show_line_items: true,
        },
      },
    }),
  });

  const json = (await res.json().catch(() => ({}))) as {
    data?: { id?: string; attributes?: { checkout_url?: string } };
    errors?: { detail?: string }[];
  };
  if (!res.ok || !json.data?.id || !json.data.attributes?.checkout_url) {
    const detail = json.errors?.[0]?.detail ?? `HTTP ${res.status}`;
    throw new Error(`PayMongo checkout creation failed: ${detail}`);
  }
  return { sessionId: json.data.id, checkoutUrl: json.data.attributes.checkout_url };
}

/**
 * Verifies PayMongo's `Paymongo-Signature` header (`t=<ts>,te=<testSig>,li=<liveSig>`).
 * Uses constant-time comparison to prevent timing attacks.
 */
export function verifyPaymongoSignature(rawBody: Buffer, header: string | undefined, secret: string): boolean {
  if (!header) return false;
  const parts: Record<string, string> = {};
  for (const segment of header.split(',')) {
    const idx = segment.indexOf('=');
    if (idx > 0) parts[segment.slice(0, idx).trim()] = segment.slice(idx + 1).trim();
  }
  const timestamp = parts.t;
  const expected = crypto.createHmac('sha256', secret).update(`${timestamp}.${rawBody.toString('utf8')}`).digest('hex');
  const candidates = [parts.te, parts.li].filter((v): v is string => Boolean(v));
  if (!timestamp || candidates.length === 0) return false;
  return candidates.some((sig) => {
    const a = Buffer.from(sig, 'utf8');
    const b = Buffer.from(expected, 'utf8');
    return a.length === b.length && crypto.timingSafeEqual(a, b);
  });
}
