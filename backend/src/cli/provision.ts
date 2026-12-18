/**
 * Creates a store, rider or dispatcher account and prints a one-time temporary password.
 *
 *   npm run provision -- --role dispatcher --email ops@example.com --name "Full Name" --phone 09171234567
 *   npm run provision -- --role rider --email r@example.com --name "Full Name" --phone 0917... --vehicle Motorcycle --plate 123-ABC
 *   npm run provision -- --role store --email s@example.com --name "Owner Name" --phone 0917... \
 *        --store-name "Store Name" --address "Street, Poblacion" [--barangay Poblacion]
 *
 * Ask the person to change the password after their first login (Profile > Change password).
 */
import crypto from 'node:crypto';
import { parseArgs } from 'node:util';
import { z } from 'zod';
import { env } from '../config/env.js';
import { isUniqueViolation, pool, withTransaction } from '../db/pool.js';
import { createStaffAccount } from '../modules/accounts/provisioning.js';
import { email, optionalPhone, text } from '../lib/validation.js';

const { values } = parseArgs({
  options: {
    role: { type: 'string' },
    email: { type: 'string' },
    name: { type: 'string' },
    phone: { type: 'string' },
    'store-name': { type: 'string' },
    address: { type: 'string' },
    barangay: { type: 'string', default: 'Poblacion' },
    vehicle: { type: 'string' },
    plate: { type: 'string' },
  },
});

const base = z.object({ email, name: text(120), phone: optionalPhone });

function temporaryPassword(): string {
  // 12 url-safe characters plus a digit, so it always satisfies the password policy.
  return crypto.randomBytes(9).toString('base64url') + Math.floor(Math.random() * 10);
}

async function main() {
  const role = values.role?.toUpperCase();
  if (role !== 'STORE' && role !== 'RIDER' && role !== 'DISPATCHER') {
    throw new Error('--role must be one of: store, rider, dispatcher');
  }
  const b = base.parse({ email: values.email, name: values.name, phone: values.phone });
  const password = temporaryPassword();

  const result = await withTransaction(async (tx) => {
    if (role === 'DISPATCHER') {
      return createStaffAccount(tx, { role, email: b.email, fullName: b.name, phone: b.phone, password });
    }
    if (role === 'RIDER') {
      const vehicle = text(40).parse(values.vehicle ?? '');
      return createStaffAccount(tx, {
        role,
        email: b.email,
        fullName: b.name,
        phone: b.phone,
        password,
        rider: { vehicleType: vehicle, plateNumber: values.plate?.trim() || null },
      });
    }
    const storeName = text(120).parse(values['store-name'] ?? '');
    const address = text(255).parse(values.address ?? '');
    const area = await tx.query<{ id: string }>(
      `SELECT id FROM service_areas WHERE lower(barangay) = lower($1) AND municipality = $2 AND province = $3 AND is_active`,
      [values.barangay, env.serviceMunicipality, env.serviceProvince],
    );
    if (!area.rows[0]) throw new Error(`No active service area "${values.barangay}" in ${env.serviceMunicipality}`);
    return createStaffAccount(tx, {
      role,
      email: b.email,
      fullName: b.name,
      phone: b.phone,
      password,
      store: { name: storeName, serviceAreaId: area.rows[0].id, addressLine: address, contactPhone: b.phone },
    });
  });

  console.log(`Created ${role} account for ${b.email} (user id ${result.userId}).`);
  if (result.storeId) console.log(`Store id: ${result.storeId}. The store starts closed; the owner opens it in the app.`);
  console.log(`Temporary password (shown once): ${password}`);
}

try {
  await main();
} catch (err) {
  if (isUniqueViolation(err, 'users_email_key')) console.error('An account with this email already exists.');
  else if (err instanceof z.ZodError) console.error(err.issues.map((i) => `${i.path.join('.') || 'value'}: ${i.message}`).join('\n'));
  else console.error((err as Error).message);
  process.exitCode = 1;
} finally {
  await pool.end();
}
