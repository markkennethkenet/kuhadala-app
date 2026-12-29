import fs from 'node:fs';
import path from 'node:path';

const nodeEnv = process.env.NODE_ENV ?? 'development';

// Load .env (or .env.test under NODE_ENV=test). Variables already set in the
// real environment win over the file, so containers and CI can override.
const envFile = path.resolve(process.cwd(), nodeEnv === 'test' ? '.env.test' : '.env');
if (fs.existsSync(envFile)) {
  process.loadEnvFile(envFile);
}

function required(name: string): string {
  const value = process.env[name];
  if (value === undefined || value.trim() === '') {
    throw new Error(`Missing required environment variable ${name}`);
  }
  return value.trim();
}

function integer(name: string, fallback: number): number {
  const raw = process.env[name];
  if (raw === undefined || raw.trim() === '') return fallback;
  const value = Number(raw);
  if (!Number.isInteger(value)) {
    throw new Error(`Environment variable ${name} must be an integer`);
  }
  return value;
}

function list(name: string): string[] {
  return (process.env[name] ?? '')
    .split(',')
    .map((s) => s.trim())
    .filter(Boolean);
}

const jwtAccessSecret = required('JWT_ACCESS_SECRET');
if (jwtAccessSecret.length < 32) {
  throw new Error('JWT_ACCESS_SECRET must be at least 32 characters long');
}
if (nodeEnv === 'production' && /replace-with|change-?me|example/i.test(jwtAccessSecret)) {
  throw new Error('JWT_ACCESS_SECRET still has a placeholder value; set a real secret for production');
}

export const env = Object.freeze({
  nodeEnv,
  isProduction: nodeEnv === 'production',
  isTest: nodeEnv === 'test',
  port: integer('PORT', 4000),
  databaseUrl: required('DATABASE_URL'),
  databaseSsl: process.env.DATABASE_SSL === 'true',
  jwtAccessSecret,
  accessTokenTtlSeconds: integer('ACCESS_TOKEN_TTL_SECONDS', 900),
  refreshTokenTtlDays: integer('REFRESH_TOKEN_TTL_DAYS', 30),
  bcryptRounds: integer('BCRYPT_ROUNDS', 12),
  corsOrigins: list('CORS_ORIGINS'),
  trustProxy: integer('TRUST_PROXY', 0),
  uploadDir: path.resolve(process.cwd(), process.env.UPLOAD_DIR ?? 'uploads'),
  maxUploadBytes: integer('MAX_UPLOAD_BYTES', 2 * 1024 * 1024),
  authRateLimitMax: integer('AUTH_RATE_LIMIT_MAX', 20),
  serviceMunicipality: process.env.SERVICE_MUNICIPALITY?.trim() || 'Monkayo',
  serviceProvince: process.env.SERVICE_PROVINCE?.trim() || 'Davao de Oro',
  appTimezone: process.env.APP_TIMEZONE?.trim() || 'Asia/Manila',
  migrationsDir: path.resolve(process.cwd(), process.env.MIGRATIONS_DIR ?? 'migrations'),
  resendApiKey: process.env.RESEND_API_KEY?.trim() || null,
  emailFrom: process.env.EMAIL_FROM?.trim() || 'Kuhadala <onboarding@resend.dev>',
  adminNotificationEmail: process.env.ADMIN_NOTIFICATION_EMAIL?.trim() || null,
  paymongoSecretKey: process.env.PAYMONGO_SECRET_KEY?.trim() || null,
  paymongoWebhookSecret: process.env.PAYMONGO_WEBHOOK_SECRET?.trim() || null,
  publicBaseUrl: process.env.PUBLIC_BASE_URL?.trim().replace(/\/+$/, '') || null,
  r2:
    process.env.R2_ENDPOINT?.trim() &&
    process.env.R2_BUCKET?.trim() &&
    process.env.R2_ACCESS_KEY_ID?.trim() &&
    process.env.R2_SECRET_ACCESS_KEY?.trim() &&
    process.env.R2_PUBLIC_URL?.trim()
      ? {
          endpoint: process.env.R2_ENDPOINT.trim().replace(/\/+$/, ''),
          bucket: process.env.R2_BUCKET.trim(),
          accessKeyId: process.env.R2_ACCESS_KEY_ID.trim(),
          secretAccessKey: process.env.R2_SECRET_ACCESS_KEY.trim(),
          publicUrl: process.env.R2_PUBLIC_URL.trim().replace(/\/+$/, ''),
        }
      : null,
});
