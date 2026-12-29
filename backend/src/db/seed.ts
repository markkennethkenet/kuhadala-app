import { env } from '../config/env.js';
import { hashPassword } from '../modules/auth/auth.service.js';
import { createStaffAccount } from '../modules/accounts/provisioning.js';
import { type Tx, withTransaction } from './pool.js';

/**
 * Development/demo data for the Poblacion, Monkayo pilot.
 *
 * Every seeded account uses DEV_SEED_PASSWORD (override with the SEED_PASSWORD
 * environment variable). These are test credentials for local development
 * only; the seed refuses to run in production.
 *
 *   admin@kuhadala.test        ADMIN
 *   dispatcher@kuhadala.test   DISPATCHER
 *   nena@kuhadala.test         STORE  (Lola Nena's Carinderia, open)
 *   bakeshop@kuhadala.test     STORE  (Poblacion Bakeshop, open)
 *   grill@kuhadala.test        STORE  (Kuya Jun's Grill, closed)
 *   rider1@kuhadala.test       RIDER  (available)
 *   rider2@kuhadala.test       RIDER  (available)
 *   rider3@kuhadala.test       RIDER  (off duty)
 *   customer@kuhadala.test     CUSTOMER
 */
export const DEV_SEED_PASSWORD = process.env.SEED_PASSWORD ?? 'Kuhadala2026!';

interface SeedProduct {
  name: string;
  description?: string;
  price: number; // centavos
  stock?: number;
}

const STORES: {
  email: string;
  owner: string;
  phone: string;
  name: string;
  address: string;
  description: string;
  hours: string;
  isOpen: boolean;
  menu: Record<string, SeedProduct[]>;
}[] = [
  {
    email: 'nena@kuhadala.test',
    owner: 'Nena Villanueva',
    phone: '09171230001',
    name: "Lola Nena's Carinderia",
    address: 'Purok 2, near the public market, Poblacion',
    description: 'Home-style Filipino viands cooked fresh every morning.',
    hours: 'Mon–Sat, 7:00 AM – 7:00 PM',
    isOpen: true,
    menu: {
      Ulam: [
        { name: 'Chicken Adobo', description: 'Chicken braised in soy sauce, vinegar and garlic.', price: 8500 },
        { name: 'Pork Sinigang', description: 'Sour tamarind soup with pork and vegetables.', price: 9500 },
        { name: 'Beef Kaldereta', description: 'Beef stew in tomato sauce with potatoes and carrots.', price: 12000, stock: 15 },
        { name: 'Pinakbet', description: 'Mixed vegetables sautéed with shrimp paste.', price: 6500 },
      ],
      'Rice & Sides': [
        { name: 'Plain Rice', price: 1500 },
        { name: 'Garlic Rice', price: 2500 },
      ],
      Drinks: [
        { name: 'Iced Tea (16 oz)', price: 2500 },
        { name: 'Buko Juice', description: 'Fresh young coconut juice.', price: 3000 },
      ],
    },
  },
  {
    email: 'bakeshop@kuhadala.test',
    owner: 'Ramon Bautista',
    phone: '09171230002',
    name: 'Poblacion Bakeshop',
    address: 'Rizal Street, Poblacion',
    description: 'Freshly baked breads and pastries from 5 AM.',
    hours: 'Daily, 5:00 AM – 8:00 PM',
    isOpen: true,
    menu: {
      Breads: [
        { name: 'Pandesal (10 pcs)', price: 3000 },
        { name: 'Spanish Bread (5 pcs)', price: 3500 },
        { name: 'Ube Cheese Pandesal (6 pcs)', price: 6000, stock: 20 },
      ],
      Pastries: [{ name: 'Ensaymada', description: 'Soft brioche topped with butter, sugar and cheese.', price: 2500 }],
      Drinks: [
        { name: 'Brewed Coffee', price: 4000 },
        { name: 'Tablea Hot Chocolate', price: 4500 },
      ],
    },
  },
  {
    email: 'grill@kuhadala.test',
    owner: 'Junrey Ortega',
    phone: '09171230003',
    name: "Kuya Jun's Grill",
    address: 'National Highway, Poblacion',
    description: 'Charcoal-grilled favorites every evening.',
    hours: 'Daily, 4:00 PM – 10:00 PM',
    isOpen: false,
    menu: {
      Grilled: [
        { name: 'Pork BBQ (per stick)', price: 2500 },
        { name: 'Chicken Inasal', price: 11000 },
        { name: 'Grilled Liempo', price: 13000 },
      ],
    },
  },
];

const RIDERS = [
  { email: 'rider1@kuhadala.test', name: 'Rey Santos', phone: '09181230001', vehicle: 'Motorcycle', plate: '123-ABC', on: true },
  { email: 'rider2@kuhadala.test', name: 'Ana Cruz', phone: '09181230002', vehicle: 'Motorcycle', plate: '456-DEF', on: true },
  { email: 'rider3@kuhadala.test', name: 'Ben Lim', phone: '09181230003', vehicle: 'Bicycle', plate: null, on: false },
];

async function seed(tx: Tx): Promise<void> {
  const area = await tx.query<{ id: string }>(
    `INSERT INTO service_areas (barangay, municipality, province, delivery_fee_centavos, distance_km)
     VALUES ('Poblacion', $1, $2, 3500, 2.00)
     ON CONFLICT (barangay, municipality, province) DO UPDATE SET is_active = true
     RETURNING id`,
    [env.serviceMunicipality, env.serviceProvince],
  );
  const serviceAreaId = area.rows[0]!.id;

  await createStaffAccount(tx, {
    role: 'ADMIN',
    email: 'admin@kuhadala.test',
    fullName: 'Kuhadala Admin',
    phone: '09170000000',
    password: DEV_SEED_PASSWORD,
  });

  await createStaffAccount(tx, {
    role: 'DISPATCHER',
    email: 'dispatcher@kuhadala.test',
    fullName: 'Carla Mendoza',
    phone: '09191230001',
    password: DEV_SEED_PASSWORD,
  });

  for (const s of STORES) {
    const { storeId } = await createStaffAccount(tx, {
      role: 'STORE',
      email: s.email,
      fullName: s.owner,
      phone: s.phone,
      password: DEV_SEED_PASSWORD,
      store: {
        name: s.name,
        serviceAreaId,
        addressLine: s.address,
        description: s.description,
        contactPhone: s.phone,
        operatingHours: s.hours,
        isOpen: s.isOpen,
      },
    });
    let sort = 0;
    for (const [categoryName, products] of Object.entries(s.menu)) {
      const cat = await tx.query<{ id: string }>(
        'INSERT INTO product_categories (store_id, name, sort_order) VALUES ($1, $2, $3) RETURNING id',
        [storeId, categoryName, sort++],
      );
      for (const p of products) {
        await tx.query(
          `INSERT INTO products (store_id, category_id, name, description, price_centavos, stock_quantity)
           VALUES ($1, $2, $3, $4, $5, $6)`,
          [storeId, cat.rows[0]!.id, p.name, p.description ?? null, p.price, p.stock ?? null],
        );
      }
    }
  }

  for (const r of RIDERS) {
    await createStaffAccount(tx, {
      role: 'RIDER',
      email: r.email,
      fullName: r.name,
      phone: r.phone,
      password: DEV_SEED_PASSWORD,
      rider: { vehicleType: r.vehicle, plateNumber: r.plate, availability: r.on ? 'AVAILABLE' : 'OFF_DUTY' },
    });
  }

  const customer = await tx.query<{ id: string }>(
    `INSERT INTO users (email, password_hash, full_name, phone, role)
     VALUES ('customer@kuhadala.test', $1, 'Juan Dela Cruz', '09201230001', 'CUSTOMER') RETURNING id`,
    [await hashPassword(DEV_SEED_PASSWORD)],
  );
  await tx.query(
    `INSERT INTO customer_profiles (user_id, default_service_area_id, default_address_line, default_landmark)
     VALUES ($1, $2, 'Purok 5, Mabini Street', 'Blue gate beside the sari-sari store')`,
    [customer.rows[0]!.id, serviceAreaId],
  );
}

/** Seeds demo data into an empty database. Returns false if users already exist. */
export async function seedDevData(): Promise<boolean> {
  if (env.isProduction) throw new Error('Refusing to seed demo data in production');
  return withTransaction(async (tx) => {
    const existing = await tx.query('SELECT 1 FROM users LIMIT 1');
    if (existing.rowCount && existing.rowCount > 0) return false;
    await seed(tx);
    return true;
  });
}
