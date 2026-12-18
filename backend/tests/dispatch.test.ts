import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { pool } from '../src/db/pool.js';
import { type World, as, buildWorld, notificationsFor, readyOrder } from './helpers.js';

let w: World;
beforeEach(async () => {
  w = await buildWorld();
});
afterAll(() => pool.end());

const assign = (orderId: string, riderId: string, reassign = false) =>
  as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${orderId}/assign`, { riderId, reassign });

describe('rider eligibility', () => {
  it('cannot assign an off-duty rider', async () => {
    const order = await readyOrder(w);
    const res = await assign(order.id, w.riderOff.id).expect(409);
    expect(res.body.error.code).toBe('RIDER_UNAVAILABLE');
  });

  it('cannot assign a rider who is already on a delivery', async () => {
    const a = await readyOrder(w);
    const b = await readyOrder(w);
    await assign(a.id, w.rider1.id).expect(200);
    const res = await assign(b.id, w.rider1.id).expect(409);
    expect(res.body.error.code).toBe('RIDER_BUSY');
  });

  it('cannot assign a deactivated or unknown rider', async () => {
    const order = await readyOrder(w);
    await pool.query('UPDATE users SET is_active = false WHERE id = $1', [w.rider2.id]);
    await assign(order.id, w.rider2.id).expect(404);
    await assign(order.id, w.customer.id).expect(404);
  });
});

describe('concurrent assignment protection', () => {
  it('a rider raced onto two orders ends up with exactly one', async () => {
    const a = await readyOrder(w);
    const b = await readyOrder(w);
    const results = await Promise.all([assign(a.id, w.rider1.id), assign(b.id, w.rider1.id)]);
    expect(results.map((r) => r.status).sort()).toEqual([200, 409]);
    const active = await pool.query(
      `SELECT count(*)::int AS n FROM rider_assignments WHERE rider_id = $1 AND status IN ('ASSIGNED','ACKNOWLEDGED')`,
      [w.rider1.id],
    );
    expect(active.rows[0].n).toBe(1);
  });

  it('two dispatchers assigning one order at once: one wins, the other gets a conflict', async () => {
    const order = await readyOrder(w);
    const results = await Promise.all([assign(order.id, w.rider1.id), assign(order.id, w.rider2.id)]);
    expect(results.map((r) => r.status).sort()).toEqual([200, 409]);
    const loser = results.find((r) => r.status === 409)!;
    expect(loser.body.error.code).toBe('ORDER_ALREADY_ASSIGNED');
    const assignments = await pool.query(`SELECT count(*)::int AS n FROM rider_assignments WHERE order_id = $1`, [order.id]);
    expect(assignments.rows[0].n).toBe(1);
  });
});

describe('reassignment', () => {
  it('moves an unpicked order to another rider and revokes the first rider’s access', async () => {
    const order = await readyOrder(w);
    await assign(order.id, w.rider1.id).expect(200);
    const res = await assign(order.id, w.rider2.id, true).expect(200);
    expect(res.body.status).toBe('RIDER_ASSIGNED');
    expect(res.body.rider.id).toBe(w.rider2.id);
    expect(res.body.statusHistory.at(-1)).toMatchObject({ fromStatus: 'RIDER_ASSIGNED', toStatus: 'RIDER_ASSIGNED' });

    await as(w.rider1.token).get(`/api/v1/rider/deliveries/${order.id}`).expect(404);
    await as(w.rider2.token).get(`/api/v1/rider/deliveries/${order.id}`).expect(200);
    expect((await notificationsFor(w.rider1.id)).map((n) => n.type)).toEqual(['DELIVERY_ASSIGNED', 'DELIVERY_UNASSIGNED']);

    // rider1 is free again
    const riders = await as(w.dispatcher.token).get('/api/v1/dispatch/riders').expect(200);
    expect(riders.body.items.find((r: { id: string }) => r.id === w.rider1.id).isAssignable).toBe(true);
  });

  it('is not possible once the order has been picked up', async () => {
    const order = await readyOrder(w);
    await assign(order.id, w.rider1.id).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/pickup`).expect(200);
    const res = await assign(order.id, w.rider2.id, true).expect(409);
    expect(res.body.error.code).toBe('ORDER_NOT_ASSIGNABLE');
  });
});

describe('rider availability', () => {
  it('dispatcher can put riders on and off duty', async () => {
    const res = await as(w.dispatcher.token).patch(`/api/v1/dispatch/riders/${w.riderOff.id}/availability`, { availability: 'AVAILABLE' }).expect(200);
    expect(res.body).toMatchObject({ availability: 'AVAILABLE', isAssignable: true });
    await as(w.dispatcher.token).patch(`/api/v1/dispatch/riders/${w.riderOff.id}/availability`, { availability: 'BUSY' }).expect(400);
  });

  it('riders can toggle their own duty status', async () => {
    const res = await as(w.rider1.token).patch('/api/v1/rider/me/availability', { availability: 'OFF_DUTY' }).expect(200);
    expect(res.body.availability).toBe('OFF_DUTY');
    const order = await readyOrder(w);
    await assign(order.id, w.rider1.id).expect(409);
  });

  it('dashboard summarizes orders and riders', async () => {
    const order = await readyOrder(w);
    await assign(order.id, w.rider1.id).expect(200);
    const dash = await as(w.dispatcher.token).get('/api/v1/dispatch/dashboard').expect(200);
    expect(dash.body.activeByStatus.RIDER_ASSIGNED).toBe(1);
    expect(dash.body.riders).toEqual({ available: 1, busy: 1, offDuty: 1 });
  });
});
