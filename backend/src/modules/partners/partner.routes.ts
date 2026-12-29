import { Router } from 'express';
import { rateLimit } from 'express-rate-limit';
import { z } from 'zod';
import { env } from '../../config/env.js';
import { isUniqueViolation, pool, withTransaction } from '../../db/pool.js';
import { sendEmail } from '../../lib/email.js';
import { badRequest, conflict } from '../../lib/errors.js';
import { email, optionalText, parse, phone, text, uuid } from '../../lib/validation.js';
import { notifyActiveAdmins } from '../notifications/notification.service.js';

/** Public endpoint for local stores to apply as a Kuhadala partner. */
export const partnerRouter = Router();

const applyLimiter = rateLimit({
  windowMs: 15 * 60 * 1000,
  limit: env.authRateLimitMax,
  standardHeaders: 'draft-8',
  legacyHeaders: false,
  handler: (_req, res) => {
    res.status(429).json({
      error: { code: 'RATE_LIMITED', message: 'Too many requests, please wait a few minutes and try again' },
    });
  },
});

const applySchema = z.object({
  storeName: text(120, 2),
  ownerName: text(120, 2),
  email,
  phone,
  serviceAreaId: uuid.nullish(),
  addressLine: text(255, 3),
  description: optionalText(1000),
  message: optionalText(1000),
});

partnerRouter.post('/apply', applyLimiter, async (req, res) => {
  const input = parse(applySchema, req.body);

  let barangayName: string | null = null;
  if (input.serviceAreaId) {
    const area = await pool.query<{ barangay: string }>(
      `SELECT barangay FROM service_areas WHERE id = $1 AND is_active AND municipality = $2 AND province = $3`,
      [input.serviceAreaId, env.serviceMunicipality, env.serviceProvince],
    );
    if (!area.rows[0]) {
      throw badRequest('Choose an active barangay in our service area', { fields: { serviceAreaId: 'Invalid barangay' } });
    }
    barangayName = area.rows[0].barangay;
  }

  let appRow: { id: string; created_at: Date };
  try {
    appRow = await withTransaction(async (tx) => {
      const { rows } = await tx.query<{ id: string; created_at: Date }>(
        `INSERT INTO partner_applications (store_name, owner_name, email, phone, service_area_id, address_line, description, message)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
         RETURNING id, created_at`,
        [
          input.storeName,
          input.ownerName,
          input.email,
          input.phone,
          input.serviceAreaId ?? null,
          input.addressLine,
          input.description ?? null,
          input.message ?? null,
        ],
      );
      await notifyActiveAdmins(tx, {
        type: 'PARTNER_APPLICATION',
        title: 'New partner application',
        body: `${input.storeName} (${input.ownerName}, ${input.phone}) applied to join Kuhadala.`,
      });
      return rows[0]!;
    });
  } catch (err) {
    if (isUniqueViolation(err, 'partner_applications_pending_email_uq')) {
      throw conflict('APPLICATION_EXISTS', 'An application with this email is already pending review');
    }
    throw err;
  }

  // Email the admin (best-effort; never fails the HTTP response).
  const notifyTo = env.adminNotificationEmail;
  if (notifyTo) {
    void sendEmail({
      to: notifyTo,
      subject: `New Kuhadala partner request: ${input.storeName}`,
      text: [
        `Store: ${input.storeName}`,
        `Owner: ${input.ownerName}`,
        `Email: ${input.email}`,
        `Phone: ${input.phone}`,
        `Address: ${input.addressLine}${barangayName ? `, Brgy. ${barangayName}` : ''}`,
        input.description ? `About: ${input.description}` : null,
        input.message ? `Message: ${input.message}` : null,
        '',
        'Open the Kuhadala Admin Panel to approve or reject this application.',
      ]
        .filter(Boolean)
        .join('\n'),
    });
  }

  res.status(201).json({
    id: appRow.id,
    status: 'PENDING',
    storeName: input.storeName,
    createdAt: appRow.created_at,
  });
});
