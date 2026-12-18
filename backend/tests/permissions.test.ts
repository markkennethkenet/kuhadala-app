import request from 'supertest';
import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { pool } from '../src/db/pool.js';
import { type World, app, as, buildWorld, placeOrder, readyOrder } from './helpers.js';

let w: World;
beforeEach(async () => {
  w = await buildWorld();
});
afterAll(() => pool.end());

describe('role-based access', () => {
  it('rejects requests without a valid token', async () => {
    await request(app).get('/api/v1/customer/orders').expect(401);
    await request(app).get('/api/v1/customer/orders').set('Authorization', 'Bearer not-a-jwt').expect(401);
    await request(app).get('/api/v1/catalog/stores').expect(401);
  });

  it('keeps each role inside its own endpoints', async () => {
    await as(w.customer.token).get('/api/v1/store/orders').expect(403);
    await as(w.customer.token).get('/api/v1/dispatch/orders').expect(403);
    await as(w.customer.token).get('/api/v1/rider/deliveries').expect(403);
    await as(w.store.token).get('/api/v1/dispatch/riders').expect(403);
    await as(w.store.token).get('/api/v1/customer/orders').expect(403);
    await as(w.rider1.token).get('/api/v1/store/products').expect(403);
    await as(w.rider1.token).get('/api/v1/dispatch/orders').expect(403);
    await as(w.dispatcher.token).get('/api/v1/rider/deliveries').expect(403);
    await as(w.dispatcher.token).post('/api/v1/store/orders/00000000-0000-4000-8000-000000000000/accept').expect(403);
  });

  it('only dispatchers can assign riders', async () => {
    const order = await readyOrder(w);
    for (const token of [w.store.token, w.customer.token, w.rider1.token]) {
      await as(token).post(`/api/v1/dispatch/orders/${order.id}/assign`, { riderId: w.rider1.id }).expect(403);
    }
  });

  it('applies deactivation immediately, even with an unexpired token', async () => {
    await pool.query('UPDATE users SET is_active = false WHERE id = $1', [w.customer.id]);
    const res = await as(w.customer.token).get('/api/v1/customer/orders').expect(401);
    expect(res.body.error.code).toBe('ACCOUNT_DISABLED');
  });
});

describe('ownership', () => {
  it('customers only see their own orders', async () => {
    const order = await placeOrder(w);
    await as(w.customer2.token).get(`/api/v1/customer/orders/${order.id}`).expect(404);
    const list = await as(w.customer2.token).get('/api/v1/customer/orders').expect(200);
    expect(list.body.items).toHaveLength(0);
  });

  it('stores only see and process their own orders', async () => {
    const order = await placeOrder(w);
    await as(w.otherStore.token).get(`/api/v1/store/orders/${order.id}`).expect(404);
    await as(w.otherStore.token).post(`/api/v1/store/orders/${order.id}/accept`).expect(404);
    await as(w.otherStore.token).post(`/api/v1/store/orders/${order.id}/decline`, { reason: 'Not mine' }).expect(404);
    const list = await as(w.otherStore.token).get('/api/v1/store/orders?scope=all').expect(200);
    expect(list.body.items).toHaveLength(0);
  });

  it('stores only manage their own products and categories', async () => {
    await as(w.otherStore.token).patch(`/api/v1/store/products/${w.products.adobo}`, { priceCentavos: 1 }).expect(404);
    await as(w.otherStore.token).delete(`/api/v1/store/products/${w.products.adobo}`).expect(404);
    const cat = await as(w.store.token).post('/api/v1/store/categories', { name: 'Ulam' }).expect(201);
    await as(w.otherStore.token).delete(`/api/v1/store/categories/${cat.body.id}`).expect(404);
    // Cannot file a product under another store's category.
    await as(w.otherStore.token)
      .post('/api/v1/store/products', { name: 'Sneaky', priceCentavos: 100, categoryId: cat.body.id })
      .expect(400);
    const price = await pool.query('SELECT price_centavos FROM products WHERE id = $1', [w.products.adobo]);
    expect(price.rows[0].price_centavos).toBe(8500);
  });

  it('riders only see deliveries assigned to them', async () => {
    const order = await readyOrder(w);
    await as(w.rider1.token).get(`/api/v1/rider/deliveries/${order.id}`).expect(404);
    await as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${order.id}/assign`, { riderId: w.rider1.id }).expect(200);
    await as(w.rider1.token).get(`/api/v1/rider/deliveries/${order.id}`).expect(200);
    await as(w.rider2.token).get(`/api/v1/rider/deliveries/${order.id}`).expect(404);
    await as(w.rider2.token).post(`/api/v1/rider/deliveries/${order.id}/pickup`).expect(404);
    const list = await as(w.rider2.token).get('/api/v1/rider/deliveries').expect(200);
    expect(list.body.items).toHaveLength(0);
  });

  it('users can only mark their own notifications as read', async () => {
    await placeOrder(w);
    const mine = await as(w.store.token).get('/api/v1/notifications').expect(200);
    expect(mine.body.items).toHaveLength(1);
    const id = mine.body.items[0].id;
    await as(w.customer.token).post(`/api/v1/notifications/${id}/read`).expect(404);
    const count = await as(w.store.token).get('/api/v1/notifications/unread-count').expect(200);
    expect(count.body.count).toBe(1);
    await as(w.store.token).post(`/api/v1/notifications/${id}/read`).expect(204);
    const after = await as(w.store.token).get('/api/v1/notifications/unread-count').expect(200);
    expect(after.body.count).toBe(0);
  });
});

describe('status transitions are enforced on the server', () => {
  it('store cannot skip steps', async () => {
    const order = await placeOrder(w);
    const res = await as(w.store.token).post(`/api/v1/store/orders/${order.id}/ready`).expect(409);
    expect(res.body.error.code).toBe('INVALID_STATUS_TRANSITION');
    await as(w.store.token).post(`/api/v1/store/orders/${order.id}/accept`).expect(200);
    await as(w.store.token).post(`/api/v1/store/orders/${order.id}/accept`).expect(409);
    await as(w.store.token).post(`/api/v1/store/orders/${order.id}/decline`, { reason: 'Too late now' }).expect(409);
  });

  it('dispatcher cannot assign before the order is ready', async () => {
    const order = await placeOrder(w);
    const res = await as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${order.id}/assign`, { riderId: w.rider1.id }).expect(409);
    expect(res.body.error.code).toBe('ORDER_NOT_ASSIGNABLE');
  });

  it('rider must pick up before delivering, and deliver before collecting cash', async () => {
    const order = await readyOrder(w);
    await as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${order.id}/assign`, { riderId: w.rider1.id }).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/deliver`).expect(409);
    await as(w.rider1.token)
      .post(`/api/v1/rider/deliveries/${order.id}/collect-payment`, { amountCentavos: order.totalCentavos })
      .expect(409);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/pickup`).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/pickup`).expect(409);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/deliver`).expect(200);

    const wrong = await as(w.rider1.token)
      .post(`/api/v1/rider/deliveries/${order.id}/collect-payment`, { amountCentavos: order.totalCentavos - 100 })
      .expect(400);
    expect(wrong.body.error.code).toBe('AMOUNT_MISMATCH');
    await as(w.rider1.token)
      .post(`/api/v1/rider/deliveries/${order.id}/collect-payment`, { amountCentavos: order.totalCentavos })
      .expect(200);
    const again = await as(w.rider1.token)
      .post(`/api/v1/rider/deliveries/${order.id}/collect-payment`, { amountCentavos: order.totalCentavos })
      .expect(409);
    expect(again.body.error.code).toBe('PAYMENT_ALREADY_COLLECTED');
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/deliver`).expect(409);
  });

  it('treats malformed ids as not found', async () => {
    await as(w.customer.token).get('/api/v1/customer/orders/not-a-uuid').expect(404);
    await as(w.store.token).post('/api/v1/store/orders/1%20OR%201=1/accept').expect(404);
  });
});
