import type { Tx } from '../../db/pool.js';
import { hashPassword } from '../auth/auth.service.js';

/**
 * Creates store, rider and dispatcher accounts. These roles cannot self-register;
 * operators create them with `npm run provision` (and the dev seed uses this too).
 */
export type StaffAccountInput =
  | (BaseAccount & { role: 'DISPATCHER' })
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
      `INSERT INTO stores (owner_user_id, service_area_id, name, is_open) VALUES ($1, $2, $3, $4) RETURNING id`,
      [userId, s.serviceAreaId, s.name, s.isOpen ?? false],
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
