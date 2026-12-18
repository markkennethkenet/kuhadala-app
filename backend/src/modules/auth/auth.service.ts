import crypto from 'node:crypto';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { env } from '../../config/env.js';
import { type Db, isUniqueViolation, withTransaction } from '../../db/pool.js';
import { AppError, conflict, unauthorized } from '../../lib/errors.js';

export const ROLES = ['CUSTOMER', 'STORE', 'RIDER', 'DISPATCHER'] as const;
export type Role = (typeof ROLES)[number];

const JWT_ISSUER = 'kuhadala-api';
const JWT_AUDIENCE = 'kuhadala-app';

// Used when an email does not exist so that login takes the same time either way.
const TIMING_EQUALIZER_HASH = bcrypt.hashSync('kuhadala-timing-equalizer', env.bcryptRounds);

export interface UserRow {
  id: string;
  email: string;
  full_name: string;
  phone: string | null;
  role: Role;
  is_active: boolean;
  password_hash: string;
}

export interface PublicUser {
  id: string;
  email: string;
  fullName: string;
  phone: string | null;
  role: Role;
}

export interface TokenPair {
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
}

export function toPublicUser(row: Pick<UserRow, 'id' | 'email' | 'full_name' | 'phone' | 'role'>): PublicUser {
  return { id: row.id, email: row.email, fullName: row.full_name, phone: row.phone, role: row.role };
}

export function hashPassword(plain: string): Promise<string> {
  return bcrypt.hash(plain, env.bcryptRounds);
}

function hashRefreshToken(token: string): string {
  return crypto.createHash('sha256').update(token).digest('hex');
}

export function signAccessToken(userId: string, role: Role): string {
  return jwt.sign({ role }, env.jwtAccessSecret, {
    subject: userId,
    expiresIn: env.accessTokenTtlSeconds,
    issuer: JWT_ISSUER,
    audience: JWT_AUDIENCE,
    algorithm: 'HS256',
  });
}

export function verifyAccessToken(token: string): { userId: string } {
  try {
    const payload = jwt.verify(token, env.jwtAccessSecret, {
      algorithms: ['HS256'],
      issuer: JWT_ISSUER,
      audience: JWT_AUDIENCE,
    });
    if (typeof payload === 'string' || typeof payload.sub !== 'string') {
      throw unauthorized('Invalid token', 'INVALID_TOKEN');
    }
    return { userId: payload.sub };
  } catch (err) {
    if (err instanceof jwt.TokenExpiredError) throw unauthorized('Session expired', 'TOKEN_EXPIRED');
    if (err instanceof AppError) throw err;
    throw unauthorized('Invalid token', 'INVALID_TOKEN');
  }
}

async function issueTokens(db: Db, userId: string, role: Role): Promise<TokenPair & { refreshTokenId: string }> {
  const refreshToken = crypto.randomBytes(32).toString('base64url');
  const { rows } = await db.query<{ id: string }>(
    `INSERT INTO refresh_tokens (user_id, token_hash, expires_at)
     VALUES ($1, $2, now() + make_interval(days => $3))
     RETURNING id`,
    [userId, hashRefreshToken(refreshToken), env.refreshTokenTtlDays],
  );
  return {
    accessToken: signAccessToken(userId, role),
    refreshToken,
    expiresIn: env.accessTokenTtlSeconds,
    refreshTokenId: rows[0]!.id,
  };
}

const stripId = ({ refreshTokenId: _ignored, ...tokens }: TokenPair & { refreshTokenId: string }): TokenPair => tokens;

export interface RegisterInput {
  fullName: string;
  email: string;
  phone: string;
  password: string;
}

/** Self-registration is for customers only. Store, rider and dispatcher accounts are provisioned. */
export async function registerCustomer(input: RegisterInput) {
  const passwordHash = await hashPassword(input.password);
  try {
    return await withTransaction(async (tx) => {
      const { rows } = await tx.query<UserRow>(
        `INSERT INTO users (email, password_hash, full_name, phone, role)
         VALUES ($1, $2, $3, $4, 'CUSTOMER')
         RETURNING id, email, full_name, phone, role, is_active, password_hash`,
        [input.email, passwordHash, input.fullName, input.phone],
      );
      const user = rows[0]!;
      await tx.query('INSERT INTO customer_profiles (user_id) VALUES ($1)', [user.id]);
      const tokens = await issueTokens(tx, user.id, user.role);
      return { user: toPublicUser(user), tokens: stripId(tokens) };
    });
  } catch (err) {
    if (isUniqueViolation(err, 'users_email_key')) {
      throw conflict('EMAIL_TAKEN', 'An account with this email already exists');
    }
    throw err;
  }
}

export async function login(db: Db, email: string, password: string) {
  const { rows } = await db.query<UserRow>(
    `SELECT id, email, full_name, phone, role, is_active, password_hash FROM users WHERE email = $1`,
    [email],
  );
  const user = rows[0];
  const ok = await bcrypt.compare(password, user?.password_hash ?? TIMING_EQUALIZER_HASH);
  if (!user || !ok) throw unauthorized('Incorrect email or password', 'INVALID_CREDENTIALS');
  if (!user.is_active) throw unauthorized('This account has been deactivated', 'ACCOUNT_DISABLED');
  const tokens = await issueTokens(db, user.id, user.role);
  return { user: toPublicUser(user), tokens: stripId(tokens) };
}

/**
 * Rotates a refresh token. Presenting a token that was already rotated is
 * treated as theft: every session of that user is revoked.
 */
export async function refresh(refreshToken: string) {
  const hash = hashRefreshToken(refreshToken);
  const outcome = await withTransaction(async (tx) => {
    const { rows } = await tx.query<{
      id: string;
      user_id: string;
      expires_at: Date;
      revoked_at: Date | null;
      role: Role;
      is_active: boolean;
    }>(
      `SELECT rt.id, rt.user_id, rt.expires_at, rt.revoked_at, u.role, u.is_active
         FROM refresh_tokens rt JOIN users u ON u.id = rt.user_id
        WHERE rt.token_hash = $1
        FOR UPDATE OF rt`,
      [hash],
    );
    const row = rows[0];
    if (!row) return { error: 'INVALID' as const };
    if (row.revoked_at) {
      await tx.query('UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = $1 AND revoked_at IS NULL', [row.user_id]);
      return { error: 'REUSED' as const };
    }
    if (row.expires_at.getTime() <= Date.now() || !row.is_active) return { error: 'INVALID' as const };

    const tokens = await issueTokens(tx, row.user_id, row.role);
    await tx.query('UPDATE refresh_tokens SET revoked_at = now(), replaced_by = $2 WHERE id = $1', [row.id, tokens.refreshTokenId]);
    return { tokens: stripId(tokens) };
  });
  // The revocation above must commit, so the error is raised after the transaction.
  if ('error' in outcome) throw unauthorized('Session expired, please log in again', 'INVALID_REFRESH_TOKEN');
  return outcome.tokens;
}

export async function logout(db: Db, refreshToken: string): Promise<void> {
  await db.query('UPDATE refresh_tokens SET revoked_at = now() WHERE token_hash = $1 AND revoked_at IS NULL', [
    hashRefreshToken(refreshToken),
  ]);
}

export async function changePassword(userId: string, currentPassword: string, newPassword: string): Promise<void> {
  await withTransaction(async (tx) => {
    const { rows } = await tx.query<{ password_hash: string }>('SELECT password_hash FROM users WHERE id = $1 FOR UPDATE', [userId]);
    const row = rows[0];
    if (!row || !(await bcrypt.compare(currentPassword, row.password_hash))) {
      throw new AppError(400, 'INVALID_CURRENT_PASSWORD', 'Current password is incorrect');
    }
    await tx.query('UPDATE users SET password_hash = $2 WHERE id = $1', [userId, await hashPassword(newPassword)]);
    // Sign out every other session.
    await tx.query('UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = $1 AND revoked_at IS NULL', [userId]);
  });
}

/** The signed-in user plus the role-specific context the app needs to pick its screens. */
export async function getSession(db: Db, userId: string) {
  const { rows } = await db.query<UserRow>(
    'SELECT id, email, full_name, phone, role, is_active, password_hash FROM users WHERE id = $1',
    [userId],
  );
  const user = rows[0];
  if (!user) throw unauthorized();
  const session: {
    user: PublicUser;
    store: { id: string; name: string; isOpen: boolean } | null;
    rider: { availability: string; vehicleType: string; plateNumber: string | null } | null;
  } = { user: toPublicUser(user), store: null, rider: null };

  if (user.role === 'STORE') {
    const store = await db.query<{ id: string; name: string; is_open: boolean }>(
      'SELECT id, name, is_open FROM stores WHERE owner_user_id = $1',
      [userId],
    );
    const s = store.rows[0];
    session.store = s ? { id: s.id, name: s.name, isOpen: s.is_open } : null;
  } else if (user.role === 'RIDER') {
    const rider = await db.query<{ availability: string; vehicle_type: string; plate_number: string | null }>(
      'SELECT availability, vehicle_type, plate_number FROM rider_profiles WHERE user_id = $1',
      [userId],
    );
    const r = rider.rows[0];
    session.rider = r ? { availability: r.availability, vehicleType: r.vehicle_type, plateNumber: r.plate_number } : null;
  }
  return session;
}
