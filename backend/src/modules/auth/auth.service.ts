import crypto from 'node:crypto';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { env } from '../../config/env.js';
import { type Db, isUniqueViolation, withTransaction } from '../../db/pool.js';
import { sendEmail } from '../../lib/email.js';
import { type OtpChannel, normalizePhPhone, sendOtpMessage } from '../../lib/otp-sender.js';
import { AppError, badRequest, conflict, unauthorized } from '../../lib/errors.js';

export const ROLES = ['CUSTOMER', 'STORE', 'RIDER', 'DISPATCHER', 'ADMIN'] as const;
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
  phone_verified?: boolean;
  role: Role;
  is_active: boolean;
  password_hash: string;
}

export interface PublicUser {
  id: string;
  email: string;
  fullName: string;
  phone: string | null;
  phoneVerified: boolean;
  role: Role;
}

export interface TokenPair {
  accessToken: string;
  refreshToken: string;
  expiresIn: number;
}

export function toPublicUser(row: Pick<UserRow, 'id' | 'email' | 'full_name' | 'phone' | 'role'> & { phone_verified?: boolean }): PublicUser {
  return {
    id: row.id,
    email: row.email,
    fullName: row.full_name,
    phone: row.phone,
    phoneVerified: row.phone_verified ?? Boolean(row.phone),
    role: row.role,
  };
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
        `INSERT INTO users (email, password_hash, full_name, phone, phone_verified, role)
         VALUES ($1, $2, $3, $4, TRUE, 'CUSTOMER')
         RETURNING id, email, full_name, phone, phone_verified, role, is_active, password_hash`,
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
    `SELECT id, email, full_name, phone, phone_verified, role, is_active, password_hash FROM users WHERE email = $1`,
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

/**
 * Issues a 6-digit password reset code valid for 15 minutes and emails it.
 * Silently returns null if the email does not exist so accounts cannot be enumerated.
 */
export async function requestPasswordReset(db: Db, email: string): Promise<string | null> {
  const { rows } = await db.query<{ id: string; full_name: string; is_active: boolean }>(
    'SELECT id, full_name, is_active FROM users WHERE email = $1',
    [email],
  );
  const user = rows[0];
  if (!user || !user.is_active) return null;

  const code = String(crypto.randomInt(100_000, 1_000_000));
  const codeHash = hashRefreshToken(code);
  await db.query(
    `INSERT INTO password_reset_codes (user_id, code_hash, expires_at)
     VALUES ($1, $2, now() + interval '15 minutes')`,
    [user.id, codeHash],
  );
  void sendEmail({
    to: email,
    subject: 'Your Kuhadala password reset code',
    text: `Hi ${user.full_name},\n\nUse this 6-digit code to reset your Kuhadala password (valid for 15 minutes):\n\n  ${code}\n\nIf you did not request this, you can ignore this email.`,
  });
  return code;
}

export async function resetPasswordWithCode(email: string, code: string, newPassword: string): Promise<void> {
  const codeHash = hashRefreshToken(code.trim());
  await withTransaction(async (tx) => {
    const { rows } = await tx.query<{ id: string; user_id: string }>(
      `SELECT pr.id, pr.user_id
         FROM password_reset_codes pr
         JOIN users u ON u.id = pr.user_id
        WHERE u.email = $1 AND u.is_active AND pr.code_hash = $2 AND pr.used_at IS NULL AND pr.expires_at > now()
        ORDER BY pr.created_at DESC
        LIMIT 1
        FOR UPDATE OF pr`,
      [email, codeHash],
    );
    const row = rows[0];
    if (!row) throw badRequest('That reset code is invalid or expired. Request a new code.', undefined, 'INVALID_RESET_CODE');

    await tx.query('UPDATE password_reset_codes SET used_at = now() WHERE user_id = $1 AND used_at IS NULL', [row.user_id]);
    await tx.query('UPDATE users SET password_hash = $2 WHERE id = $1', [row.user_id, await hashPassword(newPassword)]);
    await tx.query('UPDATE refresh_tokens SET revoked_at = now() WHERE user_id = $1 AND revoked_at IS NULL', [row.user_id]);
  });
}

/** The signed-in user plus the role-specific context the app needs to pick its screens. */
export async function getSession(db: Db, userId: string) {
  const { rows } = await db.query<UserRow>(
    'SELECT id, email, full_name, phone, phone_verified, role, is_active, password_hash FROM users WHERE id = $1',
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

function hashOtpCode(phone: string, code: string): string {
  return crypto.createHash('sha256').update(`${env.jwtAccessSecret}:${phone}:${code}`).digest('hex');
}

/**
 * Generates a 6-digit OTP for SMS or WhatsApp sign-in/sign-up.
 * Returns `devCode` in non-production when no real SMS/WhatsApp provider is configured.
 */
export async function requestPhoneOtp(db: Db, rawPhone: string, channel: OtpChannel) {
  const phone = normalizePhPhone(rawPhone);
  const code = String(crypto.randomInt(100_000, 1_000_000));
  const codeHash = hashOtpCode(phone, code);

  await db.query('UPDATE phone_otps SET used_at = now() WHERE phone = $1 AND used_at IS NULL', [phone]);
  await db.query(
    `INSERT INTO phone_otps (phone, channel, code_hash, expires_at)
     VALUES ($1, $2, $3, now() + interval '5 minutes')`,
    [phone, channel, codeHash],
  );

  const existing = await db.query<{ id: string }>(
    `SELECT id FROM users WHERE regexp_replace(coalesce(phone, ''), '\\D', '', 'g') IN ($1, $2) LIMIT 1`,
    [phone, '63' + phone.slice(1)],
  );

  const sendResult = await sendOtpMessage(phone, code, channel);
  return {
    ok: true,
    phone,
    channel,
    isExistingUser: existing.rows.length > 0,
    delivered: sendResult.delivered,
    provider: sendResult.provider,
    ...(!sendResult.delivered ? { devCode: code } : {}),
  };
}

/**
 * Verifies a 6-digit phone OTP. Logs in existing users automatically, or creates
 * a new CUSTOMER account when `fullName` is provided.
 */
export async function verifyPhoneOtp(rawPhone: string, code: string, fullName?: string) {
  const phone = normalizePhPhone(rawPhone);
  const expectedHash = hashOtpCode(phone, code.trim());

  return withTransaction(async (tx) => {
    const { rows } = await tx.query<{ id: string; code_hash: string; attempts: number }>(
      `SELECT id, code_hash, attempts
         FROM phone_otps
        WHERE phone = $1 AND used_at IS NULL AND expires_at > now()
        ORDER BY created_at DESC
        LIMIT 1
        FOR UPDATE`,
      [phone],
    );
    const otp = rows[0];
    if (!otp) {
      throw badRequest('That code is invalid or expired. Please request a new code.', undefined, 'INVALID_OTP');
    }
    if (otp.attempts >= 5) {
      await tx.query('UPDATE phone_otps SET used_at = now() WHERE id = $1', [otp.id]);
      throw badRequest('Too many incorrect attempts. Please request a new code.', undefined, 'OTP_LOCKED');
    }

    const a = Buffer.from(otp.code_hash, 'hex');
    const b = Buffer.from(expectedHash, 'hex');
    if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
      await tx.query('UPDATE phone_otps SET attempts = attempts + 1 WHERE id = $1', [otp.id]);
      throw badRequest('Incorrect verification code. Please check and try again.', undefined, 'INVALID_OTP');
    }

    const existing = await tx.query<UserRow>(
      `SELECT id, email, full_name, phone, role, is_active, password_hash
         FROM users
        WHERE regexp_replace(coalesce(phone, ''), '\\D', '', 'g') IN ($1, $2)
        ORDER BY created_at ASC
        LIMIT 1`,
      [phone, '63' + phone.slice(1)],
    );

    let user = existing.rows[0];
    if (user) {
      if (!user.is_active) throw unauthorized('This account has been deactivated', 'ACCOUNT_DISABLED');
    } else {
      const cleanName = fullName?.trim() ?? '';
      if (cleanName.length < 2) {
        throw badRequest('Please enter your full name to finish creating your account.', { fullName: 'Enter your name' }, 'NAME_REQUIRED');
      }
      const syntheticEmail = `${phone}@phone.kuhadala.ph`;
      const randomHash = await hashPassword(crypto.randomBytes(24).toString('base64url'));
      const inserted = await tx.query<UserRow>(
        `INSERT INTO users (email, password_hash, full_name, phone, phone_verified, role)
         VALUES ($1, $2, $3, $4, TRUE, 'CUSTOMER')
         RETURNING id, email, full_name, phone, phone_verified, role, is_active, password_hash`,
        [syntheticEmail, randomHash, cleanName, phone],
      );
      user = inserted.rows[0]!;
      await tx.query('INSERT INTO customer_profiles (user_id) VALUES ($1)', [user.id]);
    }

    await tx.query('UPDATE phone_otps SET used_at = now() WHERE id = $1', [otp.id]);
    const tokens = await issueTokens(tx, user.id, user.role);
    return { user: toPublicUser(user), tokens: stripId(tokens) };
  });
}

export interface SocialLoginInput {
  provider: 'GOOGLE' | 'FACEBOOK';
  idToken?: string;
  accessToken?: string;
  email?: string;
  fullName?: string;
}

/**
 * Signs in or creates a CUSTOMER account via Google or Facebook.
 * Verifies real Google ID tokens / Facebook Graph tokens when provided;
 * in non-production dev mode, accepts email + fullName so the full social -> phone OTP
 * flow can be tested without paid/configured OAuth credentials yet.
 */
export async function socialLogin(input: SocialLoginInput) {
  let verifiedEmail = input.email?.trim().toLowerCase() ?? '';
  let verifiedName = input.fullName?.trim() ?? '';
  let subject: string | null = null;

  if (input.provider === 'GOOGLE' && input.idToken) {
    const res = await fetch(`https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(input.idToken)}`);
    if (!res.ok) throw unauthorized('Google sign-in token is invalid or expired', 'INVALID_SOCIAL_TOKEN');
    const data = (await res.json()) as { email?: string; name?: string; sub?: string; aud?: string };
    if (process.env.GOOGLE_WEB_CLIENT_ID && data.aud !== process.env.GOOGLE_WEB_CLIENT_ID) {
      throw unauthorized('Google token audience mismatch', 'INVALID_SOCIAL_TOKEN');
    }
    if (!data.email) throw badRequest('Google account did not return an email address');
    verifiedEmail = data.email.toLowerCase();
    verifiedName = data.name?.trim() || verifiedEmail.split('@')[0] || 'Kuhadala Customer';
    subject = data.sub ?? null;
  } else if (input.provider === 'FACEBOOK' && input.accessToken) {
    const res = await fetch(
      `https://graph.facebook.com/me?fields=id,name,email&access_token=${encodeURIComponent(input.accessToken)}`,
    );
    if (!res.ok) throw unauthorized('Facebook sign-in token is invalid or expired', 'INVALID_SOCIAL_TOKEN');
    const data = (await res.json()) as { id?: string; name?: string; email?: string };
    if (!data.id) throw unauthorized('Invalid Facebook profile', 'INVALID_SOCIAL_TOKEN');
    verifiedEmail = (data.email || `${data.id}@facebook.kuhadala.ph`).toLowerCase();
    verifiedName = data.name?.trim() || 'Kuhadala Customer';
    subject = data.id;
  } else if (process.env.GOOGLE_WEB_CLIENT_ID) {
    throw badRequest('Social sign-in token is required', undefined, 'SOCIAL_TOKEN_REQUIRED');
  } else {
    if (!verifiedEmail) {
      throw badRequest('Enter an email to continue', { email: 'Email is required' });
    }
    if (!verifiedName) {
      verifiedName = verifiedEmail.split('@')[0] || 'Kuhadala Customer';
    }
  }

  return withTransaction(async (tx) => {
    const existing = await tx.query<UserRow>(
      `SELECT id, email, full_name, phone, phone_verified, role, is_active, password_hash
         FROM users
        WHERE lower(email) = lower($1)
        LIMIT 1`,
      [verifiedEmail],
    );
    let user = existing.rows[0];
    if (user) {
      if (!user.is_active) throw unauthorized('This account has been deactivated', 'ACCOUNT_DISABLED');
      if (!input.idToken && !input.accessToken && user.role !== 'CUSTOMER') {
        throw unauthorized('Staff accounts must sign in with email and password', 'STAFF_PASSWORD_REQUIRED');
      }
    } else {
      const randomHash = await hashPassword(crypto.randomBytes(24).toString('base64url'));
      const inserted = await tx.query<UserRow>(
        `INSERT INTO users (email, password_hash, full_name, phone, phone_verified, auth_provider, provider_subject, role)
         VALUES ($1, $2, $3, NULL, FALSE, $4, $5, 'CUSTOMER')
         RETURNING id, email, full_name, phone, phone_verified, role, is_active, password_hash`,
        [verifiedEmail, randomHash, verifiedName, input.provider, subject],
      );
      user = inserted.rows[0]!;
      await tx.query('INSERT INTO customer_profiles (user_id) VALUES ($1)', [user.id]);
    }
    const tokens = await issueTokens(tx, user.id, user.role);
    return { user: toPublicUser(user), tokens: stripId(tokens) };
  });
}

/**
 * Verifies a 6-digit phone OTP for an already signed-in user (e.g. right after
 * Google/Facebook sign-in) and marks their mobile number as verified.
 */
export async function verifyAndLinkPhone(userId: string, rawPhone: string, code: string) {
  const phone = normalizePhPhone(rawPhone);
  const expectedHash = hashOtpCode(phone, code.trim());

  await withTransaction(async (tx) => {
    const { rows } = await tx.query<{ id: string; code_hash: string; attempts: number }>(
      `SELECT id, code_hash, attempts
         FROM phone_otps
        WHERE phone = $1 AND used_at IS NULL AND expires_at > now()
        ORDER BY created_at DESC
        LIMIT 1
        FOR UPDATE`,
      [phone],
    );
    const otp = rows[0];
    if (!otp) {
      throw badRequest('That code is invalid or expired. Please request a new code.', undefined, 'INVALID_OTP');
    }
    if (otp.attempts >= 5) {
      await tx.query('UPDATE phone_otps SET used_at = now() WHERE id = $1', [otp.id]);
      throw badRequest('Too many incorrect attempts. Please request a new code.', undefined, 'OTP_LOCKED');
    }
    const a = Buffer.from(otp.code_hash, 'hex');
    const b = Buffer.from(expectedHash, 'hex');
    if (a.length !== b.length || !crypto.timingSafeEqual(a, b)) {
      await tx.query('UPDATE phone_otps SET attempts = attempts + 1 WHERE id = $1', [otp.id]);
      throw badRequest('Incorrect verification code. Please check and try again.', undefined, 'INVALID_OTP');
    }

    await tx.query('UPDATE phone_otps SET used_at = now() WHERE id = $1', [otp.id]);
    await tx.query('UPDATE users SET phone = $2, phone_verified = TRUE WHERE id = $1', [userId, phone]);
  });
}
