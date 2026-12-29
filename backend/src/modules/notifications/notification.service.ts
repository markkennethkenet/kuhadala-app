import type { Db } from '../../db/pool.js';

export type NotificationType =
  | 'ORDER_RECEIVED'
  | 'ORDER_ACCEPTED'
  | 'ORDER_DECLINED'
  | 'ORDER_READY'
  | 'RIDER_ASSIGNED'
  | 'DELIVERY_ASSIGNED'
  | 'DELIVERY_UNASSIGNED'
  | 'ORDER_ON_THE_WAY'
  | 'ORDER_DELIVERED'
  | 'PAYMENT_COLLECTED'
  | 'ORDER_CANCELLED'
  | 'DELIVERY_FAILED'
  | 'CASH_REMITTANCE'
  | 'PARTNER_APPLICATION'
  | 'PABILI_REQUEST'
  | 'PABILI_ASSIGNED'
  | 'PABILI_UPDATE';

export interface NotificationInput {
  type: NotificationType;
  title: string;
  body: string;
  orderId?: string | null;
}

/** Writes notifications inside the caller's transaction, so they exist only if the change commits. */
export async function notifyUsers(db: Db, userIds: string[], n: NotificationInput): Promise<void> {
  const unique = [...new Set(userIds)];
  if (unique.length === 0) return;
  await db.query(
    `INSERT INTO notifications (user_id, order_id, type, title, body)
     SELECT u, $2, $3, $4, $5 FROM unnest($1::uuid[]) AS u`,
    [unique, n.orderId ?? null, n.type, n.title, n.body],
  );
}

export async function notifyActiveDispatchers(db: Db, n: NotificationInput): Promise<void> {
  const { rows } = await db.query<{ id: string }>(`SELECT id FROM users WHERE role = 'DISPATCHER' AND is_active`);
  await notifyUsers(
    db,
    rows.map((r) => r.id),
    n,
  );
}

export async function notifyActiveAdmins(db: Db, n: NotificationInput): Promise<void> {
  const { rows } = await db.query<{ id: string }>(`SELECT id FROM users WHERE role = 'ADMIN' AND is_active`);
  await notifyUsers(
    db,
    rows.map((r) => r.id),
    n,
  );
}

/** Notifies every active rider who is currently AVAILABLE so they can self-claim open deliveries. */
export async function notifyAvailableRiders(db: Db, n: NotificationInput, excludeUserId?: string): Promise<void> {
  const { rows } = await db.query<{ id: string }>(
    `SELECT u.id
       FROM users u
       JOIN rider_profiles rp ON rp.user_id = u.id
      WHERE u.role = 'RIDER' AND u.is_active AND rp.availability = 'AVAILABLE'`,
  );
  const targets = excludeUserId ? rows.map((r) => r.id).filter((id) => id !== excludeUserId) : rows.map((r) => r.id);
  await notifyUsers(db, targets, n);
}

interface NotificationRow {
  id: string;
  order_id: string | null;
  type: string;
  title: string;
  body: string;
  read_at: Date | null;
  created_at: Date;
}

const toDto = (r: NotificationRow) => ({
  id: r.id,
  orderId: r.order_id,
  type: r.type,
  title: r.title,
  body: r.body,
  isRead: r.read_at !== null,
  createdAt: r.created_at,
});

export async function listNotifications(
  db: Db,
  userId: string,
  opts: { limit: number; offset: number; unreadOnly: boolean; since?: Date },
) {
  const params: unknown[] = [userId];
  let where = 'user_id = $1';
  if (opts.unreadOnly) where += ' AND read_at IS NULL';
  if (opts.since) {
    params.push(opts.since);
    // Clients echo back createdAt, which JSON carries at millisecond precision.
    where += ` AND date_trunc('milliseconds', created_at) > $${params.length}`;
  }
  params.push(opts.limit, opts.offset);
  const { rows } = await db.query<NotificationRow>(
    `SELECT id, order_id, type, title, body, read_at, created_at
       FROM notifications WHERE ${where}
      ORDER BY created_at DESC
      LIMIT $${params.length - 1} OFFSET $${params.length}`,
    params,
  );
  return rows.map(toDto);
}

export async function unreadCount(db: Db, userId: string): Promise<number> {
  const { rows } = await db.query<{ count: number }>(
    'SELECT count(*) AS count FROM notifications WHERE user_id = $1 AND read_at IS NULL',
    [userId],
  );
  return rows[0]?.count ?? 0;
}

export async function markRead(db: Db, userId: string, id: string): Promise<boolean> {
  const { rowCount } = await db.query(
    'UPDATE notifications SET read_at = COALESCE(read_at, now()) WHERE id = $1 AND user_id = $2',
    [id, userId],
  );
  return (rowCount ?? 0) > 0;
}

export async function markAllRead(db: Db, userId: string): Promise<void> {
  await db.query('UPDATE notifications SET read_at = now() WHERE user_id = $1 AND read_at IS NULL', [userId]);
}
