import crypto from 'node:crypto';
import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { pool } from '../src/db/pool.js';
import { type World, as, buildWorld, checkoutBody } from './helpers.js';

let w: World;
beforeEach(async () => {
  w = await buildWorld();
});
afterAll(() => pool.end());

const ORDERS = '/api/v1/customer/orders';

function place(body: object, key: string = crypto.randomUUID(), token = w.customer.token) {
  return as(token).post(ORDERS, body).set('Idempotency-Key', key);
}

async function orderCount() {
  return (await pool.query('SELECT count(*)::int AS n FROM orders')).rows[0].n as number;
}

describe('checkout pricing', () => {
  it('ignores any prices or totals sent by the client', async () => {
    const body = {
      ...checkoutBody(w, [{ productId: w.products.adobo, quantity: 2, priceCentavos: 1 } as never]),
      totalCentavos: 1,
      subtotalCentavos: 1,
      deliveryFeeCentavos: 0,
    };
    const res = await place(body).expect(201);
    expect(res.body.items[0].unitPriceCentavos).toBe(8500);
    expect(res.body.totalCentavos).toBe(2 * 8500 + 3000);
  });

  it('merges duplicate lines of the same product', async () => {
    const res = await place(
      checkoutBody(w, [
        { productId: w.products.rice, quantity: 4 },
        { productId: w.products.rice, quantity: 3 },
      ]),
    ).expect(201);
    expect(res.body.items).toEqual([expect.objectContaining({ quantity: 7, lineTotalCentavos: 10500 })]);
  });

  it('keeps the price paid even if the store changes it later', async () => {
    const res = await place(checkoutBody(w, [{ productId: w.products.adobo, quantity: 2 }])).expect(201);
    await as(w.store.token).patch(`/api/v1/store/products/${w.products.adobo}`, { priceCentavos: 9999 }).expect(200);
    const again = await as(w.customer.token).get(`${ORDERS}/${res.body.id}`).expect(200);
    expect(again.body.items[0].unitPriceCentavos).toBe(8500);
  });

  it('rejects fractional or invalid quantities', async () => {
    await place(checkoutBody(w, [{ productId: w.products.adobo, quantity: 1.5 }])).expect(400);
    await place(checkoutBody(w, [{ productId: w.products.adobo, quantity: 0 }])).expect(400);
    await place(checkoutBody(w, [])).expect(400);
  });
});

describe('duplicate submission protection', () => {
  it('requires an Idempotency-Key header', async () => {
    const res = await as(w.customer.token).post(ORDERS, checkoutBody(w, [{ productId: w.products.adobo, quantity: 1 }]));
    expect(res.status).toBe(400);
    expect(res.body.error.code).toBe('IDEMPOTENCY_KEY_REQUIRED');
  });

  it('returns the same order when a request is retried with the same key', async () => {
    const key = crypto.randomUUID();
    const body = checkoutBody(w, [{ productId: w.products.adobo, quantity: 2 }]);
    const first = await place(body, key).expect(201);
    const second = await place(body, key).expect(200);
    expect(second.body.id).toBe(first.body.id);
    expect(await orderCount()).toBe(1);
  });

  it('creates exactly one order when identical requests race', async () => {
    const key = crypto.randomUUID();
    const body = checkoutBody(w, [{ productId: w.products.cake, quantity: 1 }]);
    const results = await Promise.all(Array.from({ length: 5 }, () => place(body, key)));
    const ids = new Set(results.map((r) => r.body.id));
    expect(results.every((r) => r.status === 201 || r.status === 200)).toBe(true);
    expect(results.filter((r) => r.status === 201)).toHaveLength(1);
    expect(ids.size).toBe(1);
    expect(await orderCount()).toBe(1);
    const stock = await pool.query('SELECT stock_quantity FROM products WHERE id = $1', [w.products.cake]);
    expect(stock.rows[0].stock_quantity).toBe(1);
  });

  it('keeps keys per customer', async () => {
    const key = crypto.randomUUID();
    const body = checkoutBody(w, [{ productId: w.products.adobo, quantity: 2 }]);
    const a = await place(body, key, w.customer.token).expect(201);
    const b = await place(body, key, w.customer2.token).expect(201);
    expect(a.body.id).not.toBe(b.body.id);
  });
});

describe('stock and availability', () => {
  it('rejects quantities above tracked stock', async () => {
    const res = await place(checkoutBody(w, [{ productId: w.products.cake, quantity: 3 }])).expect(409);
    expect(res.body.error.code).toBe('CART_INVALID');
    expect(res.body.error.details.items[0]).toMatchObject({ reason: 'INSUFFICIENT_STOCK', available: 2 });
    expect(await orderCount()).toBe(0);
  });

  it('never oversells when customers compete for the last items', async () => {
    const body = checkoutBody(w, [{ productId: w.products.cake, quantity: 2 }]);
    const [a, b] = await Promise.all([place(body, crypto.randomUUID(), w.customer.token), place(body, crypto.randomUUID(), w.customer2.token)]);
    expect([a.status, b.status].sort()).toEqual([201, 409]);
    const stock = await pool.query('SELECT stock_quantity FROM products WHERE id = $1', [w.products.cake]);
    expect(stock.rows[0].stock_quantity).toBe(0);
  });

  it('rejects unavailable, archived and other-store products', async () => {
    const unavailable = await place(checkoutBody(w, [{ productId: w.products.unavailable, quantity: 1 }])).expect(409);
    expect(unavailable.body.error.details.items[0].reason).toBe('UNAVAILABLE');

    const other = await place(checkoutBody(w, [{ productId: w.products.otherStoreItem, quantity: 1 }])).expect(409);
    expect(other.body.error.details.items[0].reason).toBe('NOT_FOUND');

    await as(w.store.token).delete(`/api/v1/store/products/${w.products.rice}`).expect(204);
    const archived = await place(checkoutBody(w, [{ productId: w.products.rice, quantity: 1 }])).expect(409);
    expect(archived.body.error.details.items[0].reason).toBe('NOT_FOUND');
  });
});

describe('store eligibility and service area', () => {
  it('rejects orders to a closed store', async () => {
    const res = await place(checkoutBody(w, [{ productId: w.products.closedStoreItem, quantity: 1 }], w.closedStore.storeId)).expect(409);
    expect(res.body.error.code).toBe('STORE_CLOSED');
  });

  it('rejects orders to a store that is not participating', async () => {
    await pool.query('UPDATE stores SET is_participating = false WHERE id = $1', [w.store.storeId]);
    const res = await place(checkoutBody(w, [{ productId: w.products.adobo, quantity: 1 }])).expect(404);
    expect(res.body.error.code).toBe('STORE_UNAVAILABLE');
    const list = await as(w.customer.token).get('/api/v1/catalog/stores').expect(200);
    expect(list.body.items.map((s: { id: string }) => s.id)).not.toContain(w.store.storeId);
  });

  it('rejects delivery outside the configured municipality or to inactive barangays', async () => {
    for (const serviceAreaId of [w.inactiveAreaId, w.otherTownAreaId]) {
      const body = checkoutBody(w, [{ productId: w.products.adobo, quantity: 1 }]);
      body.delivery.serviceAreaId = serviceAreaId;
      const res = await place(body).expect(400);
      expect(res.body.error.code).toBe('OUTSIDE_SERVICE_AREA');
    }
    const areas = await as(w.customer.token).get('/api/v1/service-areas').expect(200);
    expect(areas.body.items.map((a: { id: string }) => a.id)).toEqual([w.areaId]);
  });

  it('validates delivery contact details', async () => {
    const body = checkoutBody(w, [{ productId: w.products.adobo, quantity: 1 }]);
    body.delivery.contactPhone = '12345';
    const res = await place(body).expect(400);
    expect(res.body.error.details.fields['delivery.contactPhone']).toBeTruthy();
  });

  it('only customers can place orders', async () => {
    const body = checkoutBody(w, [{ productId: w.products.adobo, quantity: 1 }]);
    for (const token of [w.store.token, w.dispatcher.token, w.rider1.token]) {
      await place(body, crypto.randomUUID(), token).expect(403);
    }
    expect(await orderCount()).toBe(0);
  });
});
