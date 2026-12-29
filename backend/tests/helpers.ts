import crypto from 'node:crypto';
import request from 'supertest';
import { createApp } from '../src/app.js';
import { pool, withTransaction } from '../src/db/pool.js';
import { hashPassword } from '../src/modules/auth/auth.service.js';
import { createStaffAccount } from '../src/modules/accounts/provisioning.js';

export const app = createApp();
export const PASSWORD = 'TestPass123';

/** Authenticated request helpers. */
export function as(token: string) {
  const auth = (r: request.Test) => r.set('Authorization', `Bearer ${token}`);
  return {
    get: (url: string) => auth(request(app).get(url)),
    post: (url: string, body?: object) => auth(request(app).post(url)).send(body ?? {}),
    patch: (url: string, body: object) => auth(request(app).patch(url)).send(body),
    delete: (url: string) => auth(request(app).delete(url)),
    /** Multipart request: chain .attach() on the result. */
    upload: (url: string) => auth(request(app).post(url)),
  };
}

export async function login(email: string, password = PASSWORD): Promise<string> {
  const res = await request(app).post('/api/v1/auth/login').send({ email, password });
  if (res.status !== 200) throw new Error(`Login failed for ${email}: ${res.status} ${JSON.stringify(res.body)}`);
  return res.body.tokens.accessToken as string;
}

export async function resetDb(): Promise<void> {
  await pool.query(`TRUNCATE pabili_orders, password_reset_codes, rider_cash_movements, partner_applications, notifications,
                    payments, delivery_records, rider_assignments, order_status_history, order_items, orders, products,
                    product_categories, store_profiles, stores, rider_profiles, customer_profiles, refresh_tokens,
                    users, service_areas RESTART IDENTITY CASCADE`);
  await pool.query(`INSERT INTO platform_settings DEFAULT VALUES
                    ON CONFLICT (id) DO UPDATE SET
                    default_commission_bps = 1000,
                    default_min_order_centavos = 10000,
                    platform_delivery_cut_centavos = 500,
                    new_customer_order_limit_centavos = 50000,
                    new_customer_delivered_threshold = 2,
                    max_failed_deliveries = 2,
                    platform_covers_failed_delivery = true,
                    support_phone = NULL,
                    support_facebook_url = NULL,
                    latest_android_version_code = 1,
                    android_download_url = NULL,
                    gcash_enabled = true,
                    gcash_account_name = 'Kuhadala Delivery',
                    gcash_mobile_number = '09170001234',
                    updated_by = NULL`);
}

export interface Actor {
  id: string;
  email: string;
  token: string;
}

export interface World {
  areaId: string;
  inactiveAreaId: string;
  otherTownAreaId: string;
  store: Actor & { storeId: string };
  otherStore: Actor & { storeId: string };
  closedStore: Actor & { storeId: string };
  products: {
    adobo: string; // 85.00, stock not tracked
    rice: string; // 15.00, stock not tracked
    cake: string; // 120.00, stock 2
    unavailable: string;
    otherStoreItem: string;
    closedStoreItem: string;
  };
  customer: Actor;
  customer2: Actor;
  dispatcher: Actor;
  admin: Actor;
  rider1: Actor;
  rider2: Actor;
  riderOff: Actor;
}

async function insertProduct(storeId: string, name: string, price: number, opts: { stock?: number; available?: boolean } = {}) {
  const { rows } = await pool.query<{ id: string }>(
    `INSERT INTO products (store_id, name, price_centavos, stock_quantity, is_available) VALUES ($1, $2, $3, $4, $5) RETURNING id`,
    [storeId, name, price, opts.stock ?? null, opts.available ?? true],
  );
  return rows[0]!.id;
}

/** A fresh, fully known dataset for each test. */
export async function buildWorld(): Promise<World> {
  await resetDb();

  const areas = await pool.query<{ id: string; barangay: string; municipality: string }>(
    `INSERT INTO service_areas (barangay, municipality, province, delivery_fee_centavos, is_active) VALUES
       ('Poblacion', 'Monkayo', 'Davao de Oro', 3000, true),
       ('Inactive', 'Monkayo', 'Davao de Oro', 3000, false),
       ('Poblacion', 'Elsewhere', 'Davao de Oro', 3000, true)
     RETURNING id, barangay, municipality`,
  );
  const areaId = areas.rows[0]!.id;

  const ids = await withTransaction(async (tx) => {
    const mkStore = (email: string, name: string, isOpen: boolean) =>
      createStaffAccount(tx, {
        role: 'STORE',
        email,
        fullName: `${name} Owner`,
        phone: '09170000001',
        password: PASSWORD,
        store: { name, serviceAreaId: areaId, addressLine: 'Poblacion', isOpen },
      });
    const mkRider = (email: string, availability: 'AVAILABLE' | 'OFF_DUTY') =>
      createStaffAccount(tx, {
        role: 'RIDER',
        email,
        fullName: email.split('@')[0]!,
        phone: '09180000001',
        password: PASSWORD,
        rider: { vehicleType: 'Motorcycle', availability },
      });
    const mkCustomer = async (email: string) => {
      const { rows } = await tx.query<{ id: string }>(
        `INSERT INTO users (email, password_hash, full_name, phone, role) VALUES ($1, $2, $3, '09200000001', 'CUSTOMER') RETURNING id`,
        [email, await hashPassword(PASSWORD), email.split('@')[0]],
      );
      await tx.query('INSERT INTO customer_profiles (user_id) VALUES ($1)', [rows[0]!.id]);
      return { userId: rows[0]!.id };
    };
    return {
      store: await mkStore('store@test.ph', 'Test Carinderia', true),
      otherStore: await mkStore('other@test.ph', 'Other Store', true),
      closedStore: await mkStore('closed@test.ph', 'Closed Store', false),
      dispatcher: await createStaffAccount(tx, { role: 'DISPATCHER', email: 'dispatch@test.ph', fullName: 'Dispatcher', password: PASSWORD }),
      admin: await createStaffAccount(tx, { role: 'ADMIN', email: 'admin@test.ph', fullName: 'Admin', password: PASSWORD }),
      rider1: await mkRider('rider1@test.ph', 'AVAILABLE'),
      rider2: await mkRider('rider2@test.ph', 'AVAILABLE'),
      riderOff: await mkRider('riderOff@test.ph', 'OFF_DUTY'),
      customer: await mkCustomer('customer@test.ph'),
      customer2: await mkCustomer('customer2@test.ph'),
    };
  });

  const products = {
    adobo: await insertProduct(ids.store.storeId!, 'Chicken Adobo', 8500),
    rice: await insertProduct(ids.store.storeId!, 'Rice', 1500),
    cake: await insertProduct(ids.store.storeId!, 'Cake', 12000, { stock: 2 }),
    unavailable: await insertProduct(ids.store.storeId!, 'Sold Out Dish', 5000, { available: false }),
    otherStoreItem: await insertProduct(ids.otherStore.storeId!, 'Other Item', 1000),
    closedStoreItem: await insertProduct(ids.closedStore.storeId!, 'Closed Item', 1000),
  };

  const actor = async (email: string, userId: string): Promise<Actor> => ({ id: userId, email, token: await login(email) });
  const withStore = async (email: string, r: { userId: string; storeId?: string }) => ({
    ...(await actor(email, r.userId)),
    storeId: r.storeId!,
  });

  return {
    areaId,
    inactiveAreaId: areas.rows[1]!.id,
    otherTownAreaId: areas.rows[2]!.id,
    store: await withStore('store@test.ph', ids.store),
    otherStore: await withStore('other@test.ph', ids.otherStore),
    closedStore: await withStore('closed@test.ph', ids.closedStore),
    products,
    customer: await actor('customer@test.ph', ids.customer.userId),
    customer2: await actor('customer2@test.ph', ids.customer2.userId),
    dispatcher: await actor('dispatch@test.ph', ids.dispatcher.userId),
    admin: await actor('admin@test.ph', ids.admin.userId),
    rider1: await actor('rider1@test.ph', ids.rider1.userId),
    rider2: await actor('rider2@test.ph', ids.rider2.userId),
    riderOff: await actor('riderOff@test.ph', ids.riderOff.userId),
  };
}

export function checkoutBody(w: World, items: { productId: string; quantity: number }[], storeId = w.store.storeId) {
  return {
    storeId,
    items,
    delivery: {
      serviceAreaId: w.areaId,
      addressLine: 'Purok 5, Mabini St.',
      landmark: 'Blue gate',
      instructions: 'Please call when near',
      contactName: 'Juan Dela Cruz',
      contactPhone: '0917 123 4567',
    },
  };
}

/** Places an order as the world's customer and returns the order body. */
export async function placeOrder(
  w: World,
  items: { productId: string; quantity: number }[] = [{ productId: w.products.adobo, quantity: 2 }],
  token = w.customer.token,
) {
  const res = await as(token)
    .post('/api/v1/customer/orders', checkoutBody(w, items))
    .set('Idempotency-Key', crypto.randomUUID());
  if (res.status !== 201) throw new Error(`Checkout failed: ${res.status} ${JSON.stringify(res.body)}`);
  return res.body;
}

/** Drives an order to READY_FOR_PICKUP through the real endpoints. */
export async function readyOrder(w: World) {
  const order = await placeOrder(w);
  await as(w.store.token).post(`/api/v1/store/orders/${order.id}/accept`).expect(200);
  await as(w.store.token).post(`/api/v1/store/orders/${order.id}/ready`).expect(200);
  return order as { id: string; totalCentavos: number; orderNumber: string };
}

export async function notificationsFor(userId: string) {
  const { rows } = await pool.query<{ type: string; order_id: string | null }>(
    'SELECT type, order_id FROM notifications WHERE user_id = $1 ORDER BY created_at',
    [userId],
  );
  return rows;
}
