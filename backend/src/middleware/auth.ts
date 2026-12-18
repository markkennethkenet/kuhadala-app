import type { NextFunction, Request, Response } from 'express';
import { pool } from '../db/pool.js';
import { forbidden, unauthorized } from '../lib/errors.js';
import { type Role, verifyAccessToken } from '../modules/auth/auth.service.js';

export interface AuthContext {
  userId: string;
  role: Role;
  fullName: string;
}

declare global {
  // eslint-disable-next-line @typescript-eslint/no-namespace
  namespace Express {
    interface Request {
      auth?: AuthContext;
      storeId?: string;
    }
  }
}

/**
 * Verifies the bearer token and re-reads the user's role and active flag from
 * the database, so deactivations and role changes apply immediately rather
 * than when the token expires.
 */
export async function authenticate(req: Request, _res: Response, next: NextFunction): Promise<void> {
  const header = req.headers.authorization;
  if (!header?.startsWith('Bearer ')) throw unauthorized();
  const { userId } = verifyAccessToken(header.slice('Bearer '.length).trim());

  const { rows } = await pool.query<{ role: Role; is_active: boolean; full_name: string }>(
    'SELECT role, is_active, full_name FROM users WHERE id = $1',
    [userId],
  );
  const user = rows[0];
  if (!user || !user.is_active) throw unauthorized('This account is no longer active', 'ACCOUNT_DISABLED');

  req.auth = { userId, role: user.role, fullName: user.full_name };
  next();
}

export function requireRole(...roles: Role[]) {
  return (req: Request, _res: Response, next: NextFunction): void => {
    if (!req.auth) throw unauthorized();
    if (!roles.includes(req.auth.role)) throw forbidden();
    next();
  };
}

/** For STORE users: resolves the store they own and attaches it as req.storeId. */
export async function loadOwnStore(req: Request, _res: Response, next: NextFunction): Promise<void> {
  const { rows } = await pool.query<{ id: string }>('SELECT id FROM stores WHERE owner_user_id = $1', [req.auth!.userId]);
  const store = rows[0];
  if (!store) throw forbidden('No store is linked to this account', 'STORE_NOT_CONFIGURED');
  req.storeId = store.id;
  next();
}

export function getAuth(req: Request): AuthContext {
  if (!req.auth) throw unauthorized();
  return req.auth;
}
