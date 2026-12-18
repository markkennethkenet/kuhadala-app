import { Router } from 'express';
import { z } from 'zod';
import { pool } from '../../db/pool.js';
import { authenticate, getAuth } from '../../middleware/auth.js';
import { notFound } from '../../lib/errors.js';
import { pagination, parse, parseId } from '../../lib/validation.js';
import * as notifications from './notification.service.js';

export const notificationRouter = Router();
notificationRouter.use(authenticate);

const listQuery = pagination.extend({
  unreadOnly: z
    .enum(['true', 'false'])
    .optional()
    .transform((v) => v === 'true'),
  since: z.iso.datetime({ offset: true }).optional().transform((v) => (v ? new Date(v) : undefined)),
});

notificationRouter.get('/', async (req, res) => {
  const q = parse(listQuery, req.query);
  const items = await notifications.listNotifications(pool, getAuth(req).userId, q);
  res.json({ items });
});

notificationRouter.get('/unread-count', async (req, res) => {
  res.json({ count: await notifications.unreadCount(pool, getAuth(req).userId) });
});

notificationRouter.post('/read-all', async (req, res) => {
  await notifications.markAllRead(pool, getAuth(req).userId);
  res.status(204).end();
});

notificationRouter.post('/:id/read', async (req, res) => {
  const id = parseId(req.params.id, 'Notification');
  if (!(await notifications.markRead(pool, getAuth(req).userId, id))) throw notFound('Notification not found');
  res.status(204).end();
});
