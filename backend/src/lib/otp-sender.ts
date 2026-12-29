import { env } from '../config/env.js';

export type OtpChannel = 'SMS' | 'WHATSAPP';

export interface OtpSendResult {
  delivered: boolean;
  provider: 'semaphore' | 'whatsapp' | 'console';
}

/** Normalize Philippine mobile numbers into local 09XXXXXXXXX format. */
export function normalizePhPhone(raw: string): string {
  const digits = raw.replace(/\D/g, '');
  if (digits.startsWith('63') && digits.length === 12) return '0' + digits.slice(2);
  if (digits.startsWith('9') && digits.length === 10) return '0' + digits;
  return digits;
}

/** Convert 09XXXXXXXXX -> 639XXXXXXXXX for SMS / WhatsApp APIs. */
function toInternationalPh(local: string): string {
  return local.startsWith('0') ? '63' + local.slice(1) : local;
}

/**
 * Sends a 6-digit OTP via Semaphore SMS (Philippines) or Meta WhatsApp Cloud API.
 * When credentials are not configured, logs the code to console so local/pilot
 * testing works at ₱0 cost.
 */
export async function sendOtpMessage(phone: string, code: string, channel: OtpChannel): Promise<OtpSendResult> {
  const intl = toInternationalPh(phone);
  const message = `Your Kuhadala verification code is ${code}. Valid for 5 minutes. Do not share this code.`;

  if (channel === 'SMS' && process.env.SEMAPHORE_API_KEY) {
    try {
      const res = await fetch('https://api.semaphore.co/api/v4/otp', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          apikey: process.env.SEMAPHORE_API_KEY,
          number: intl,
          message,
          code,
          sendername: process.env.SEMAPHORE_SENDER_NAME || 'Kuhadala',
        }),
      });
      if (res.ok) return { delivered: true, provider: 'semaphore' };
      console.error(`[OTP][SMS] Semaphore failed (${res.status}):`, await res.text());
    } catch (err) {
      console.error('[OTP][SMS] Semaphore request error:', err);
    }
  }

  if (channel === 'WHATSAPP' && process.env.WHATSAPP_TOKEN && process.env.WHATSAPP_PHONE_NUMBER_ID) {
    try {
      const url = `https://graph.facebook.com/v21.0/${process.env.WHATSAPP_PHONE_NUMBER_ID}/messages`;
      const res = await fetch(url, {
        method: 'POST',
        headers: {
          Authorization: `Bearer ${process.env.WHATSAPP_TOKEN}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({
          messaging_product: 'whatsapp',
          to: intl,
          type: 'text',
          text: { body: message },
        }),
      });
      if (res.ok) return { delivered: true, provider: 'whatsapp' };
      console.error(`[OTP][WHATSAPP] Meta API failed (${res.status}):`, await res.text());
    } catch (err) {
      console.error('[OTP][WHATSAPP] Meta API request error:', err);
    }
  }

  if (!env.isTest) {
    console.log(`[OTP][${channel}] ${phone} (${intl}) -> code: ${code}`);
  }
  return { delivered: false, provider: 'console' };
}
