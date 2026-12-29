import crypto from 'node:crypto';
import type { Tx } from '../../db/pool.js';
import { hashPassword } from '../auth/auth.service.js';

/**
 * Creates store, rider, dispatcher and admin accounts. These roles cannot self-register;
 * operators create them with `npm run provision` or the admin panel (and the dev seed uses this too).
 */
export type StaffAccountInput =
  | (BaseAccount & { role: 'DISPATCHER' | 'ADMIN' })
  | (BaseAccount & {
      role: 'STORE';
      store: {
        name: string;
        serviceAreaId: string;
        addressLine: string;
        description?: string | null;
        contactPhone?: string | null;
        operatingHours?: string | null;
        isOpen?: boolean;
        commissionBps?: number | null;
        minOrderCentavos?: number | null;
        commissionFreeUntil?: string | null;
      };
    })
  | (BaseAccount & {
      role: 'RIDER';
      rider: { vehicleType: string; plateNumber?: string | null; availability?: 'AVAILABLE' | 'OFF_DUTY' };
    });

interface BaseAccount {
  email: string;
  fullName: string;
  phone?: string | null;
  password: string;
}

export async function createStaffAccount(tx: Tx, input: StaffAccountInput): Promise<{ userId: string; storeId?: string }> {
  const { rows } = await tx.query<{ id: string }>(
    `INSERT INTO users (email, password_hash, full_name, phone, role) VALUES ($1, $2, $3, $4, $5) RETURNING id`,
    [input.email.toLowerCase(), await hashPassword(input.password), input.fullName, input.phone ?? null, input.role],
  );
  const userId = rows[0]!.id;

  if (input.role === 'STORE') {
    const s = input.store;
    const store = await tx.query<{ id: string }>(
      `INSERT INTO stores (owner_user_id, service_area_id, name, is_open, commission_bps, min_order_centavos, commission_free_until)
       VALUES ($1, $2, $3, $4, $5, $6, $7) RETURNING id`,
      [
        userId,
        s.serviceAreaId,
        s.name,
        s.isOpen ?? false,
        s.commissionBps ?? null,
        s.minOrderCentavos ?? null,
        s.commissionFreeUntil ?? null,
      ],
    );
    const storeId = store.rows[0]!.id;
    await tx.query(
      `INSERT INTO store_profiles (store_id, description, address_line, contact_phone, operating_hours)
       VALUES ($1, $2, $3, $4, $5)`,
      [storeId, s.description ?? null, s.addressLine, s.contactPhone ?? null, s.operatingHours ?? null],
    );
    return { userId, storeId };
  }

  if (input.role === 'RIDER') {
    await tx.query(`INSERT INTO rider_profiles (user_id, vehicle_type, plate_number, availability) VALUES ($1, $2, $3, $4)`, [
      userId,
      input.rider.vehicleType,
      input.rider.plateNumber ?? null,
      input.rider.availability ?? 'OFF_DUTY',
    ]);
  }
  return { userId };
}

/** 12 url-safe characters plus a digit, so it always satisfies the password policy. */
export function temporaryPassword(): string {
  return crypto.randomBytes(9).toString('base64url') + crypto.randomInt(10);
}
