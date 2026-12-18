import { z } from 'zod';
import { badRequest, notFound } from './errors.js';

// Control characters (except tab/newline/carriage return) are stripped from all free text.
// eslint-disable-next-line no-control-regex
const CONTROL_CHARS = /[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g;

export function sanitize(value: string): string {
  return value.replace(CONTROL_CHARS, '').trim();
}

/** Required, sanitized text. */
export const text = (max: number, min = 1) =>
  z
    .string()
    .transform(sanitize)
    .pipe(z.string().min(min, `Must be at least ${min} character${min === 1 ? '' : 's'}`).max(max, `Must be at most ${max} characters`));

/** Optional text: empty strings become null. */
export const optionalText = (max: number) =>
  z
    .string()
    .transform(sanitize)
    .pipe(z.string().max(max, `Must be at most ${max} characters`))
    .transform((v) => (v === '' ? null : v))
    .nullish()
    .transform((v) => v ?? null);

/** Normalizes +63 / 63 / spaces / dashes to the local 09XXXXXXXXX format. */
export function normalizePhone(value: string): string {
  let digits = value.replace(/[\s\-()]/g, '');
  if (digits.startsWith('+63')) digits = '0' + digits.slice(3);
  else if (digits.startsWith('63') && digits.length === 12) digits = '0' + digits.slice(2);
  return digits;
}

export const phone = z
  .string()
  .transform(normalizePhone)
  .pipe(z.string().regex(/^09\d{9}$/, 'Enter a valid mobile number, e.g. 09171234567'));

export const optionalPhone = z
  .string()
  .transform((v) => (v.trim() === '' ? null : normalizePhone(v)))
  .pipe(z.string().regex(/^09\d{9}$/, 'Enter a valid mobile number, e.g. 09171234567').nullable())
  .nullish()
  .transform((v) => v ?? null);

export const email = z.string().trim().toLowerCase().pipe(z.email('Enter a valid email address').max(254));

export const password = z
  .string()
  .min(8, 'Password must be at least 8 characters')
  .max(72, 'Password must be at most 72 characters')
  .refine((v) => /[A-Za-z]/.test(v) && /\d/.test(v), 'Password must contain letters and numbers');

export const uuid = z.uuid('Invalid id');

export const centavos = z
  .number()
  .int('Amount must be in whole centavos')
  .min(1, 'Amount must be greater than zero')
  .max(10_000_000, 'Amount is too large');

export const pagination = z.object({
  limit: z.coerce.number().int().min(1).max(100).default(50),
  offset: z.coerce.number().int().min(0).max(100_000).default(0),
});

/** Parses input with a schema and throws a 400 with field errors when invalid. */
export function parse<S extends z.ZodType>(schema: S, data: unknown): z.output<S> {
  const result = schema.safeParse(data);
  if (!result.success) {
    const fields: Record<string, string> = {};
    for (const issue of result.error.issues) {
      const key = issue.path.length ? issue.path.join('.') : '_';
      if (!(key in fields)) fields[key] = issue.message;
    }
    const first = Object.entries(fields)[0];
    const message = first ? (first[0] === '_' ? first[1] : `${first[0]}: ${first[1]}`) : 'Invalid request';
    throw badRequest(message, { fields });
  }
  return result.data;
}

/** Route ids that are not UUIDs can never match a record, so they are a 404 rather than a DB error. */
export function parseId(value: unknown, what = 'Resource'): string {
  if (typeof value !== 'string' || !uuid.safeParse(value).success) {
    throw notFound(`${what} not found`);
  }
  return value;
}
