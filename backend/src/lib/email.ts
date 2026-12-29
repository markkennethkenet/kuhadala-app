import { env } from '../config/env.js';

export interface EmailMessage {
  to: string;
  subject: string;
  text: string;
}

/**
 * Sends a transactional email via Resend when RESEND_API_KEY is configured.
 * When unconfigured (local development / tests), logs the message instead so
 * partner applications and approvals never fail because email is not set up yet.
 */
export async function sendEmail(msg: EmailMessage): Promise<{ sent: boolean; skipped?: boolean; error?: string }> {
  if (!env.resendApiKey) {
    if (!env.isTest) {
      console.log(`[email:dev] To: ${msg.to} | Subject: ${msg.subject}\n${msg.text}`);
    }
    return { sent: false, skipped: true };
  }
  try {
    const res = await fetch('https://api.resend.com/emails', {
      method: 'POST',
      headers: {
        Authorization: `Bearer ${env.resendApiKey}`,
        'Content-Type': 'application/json',
      },
      body: JSON.stringify({
        from: env.emailFrom,
        to: [msg.to],
        subject: msg.subject,
        text: msg.text,
      }),
    });
    if (!res.ok) {
      const body = await res.text().catch(() => '');
      console.error(`[email] Resend returned ${res.status}: ${body}`);
      return { sent: false, error: `HTTP ${res.status}` };
    }
    return { sent: true };
  } catch (err) {
    console.error('[email] Failed to send:', err);
    return { sent: false, error: (err as Error).message };
  }
}
