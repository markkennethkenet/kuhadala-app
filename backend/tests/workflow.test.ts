import crypto from 'node:crypto';
import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { pool } from '../src/db/pool.js';
import { type World, as, buildWorld, checkoutBody, notificationsFor } from './helpers.js';

let w: World;
beforeEach(async () => {
  w = await buildWorld();
});
afterAll(() => pool.end());

describe('complete order lifecycle', () => {
  it('customer → store → dispatcher → rider → delivered → COD collected', async () => {
    const items = [
      { productId: w.products.adobo, quantity: 2 },
      { productId: w.products.cake, quantity: 1 },
    ];

    // 1. Customer reviews a server-calculated summary.
    const preview = await as(w.customer.token).post('/api/v1/customer/orders/preview', checkoutBody(w, items)).expect(200);
    expect(preview.body.subtotalCentavos).toBe(2 * 8500 + 12000);
    expect(preview.body.deliveryFeeCentavos).toBe(3000);
    expect(preview.body.totalCentavos).toBe(29000 + 3000);
    expect(preview.body.paymentMethod).toBe('COD');

    // 2. Customer places the order (COD).
    const placed = await as(w.customer.token)
      .post('/api/v1/customer/orders', checkoutBody(w, items))
      .set('Idempotency-Key', crypto.randomUUID())
      .expect(201);
    const id = placed.body.id as string;
    expect(placed.body.status).toBe('PENDING_STORE_CONFIRMATION');
    expect(placed.body.orderNumber).toMatch(/^KHD-\d{6}$/);
    expect(placed.body.totalCentavos).toBe(32000);
    expect(placed.body.payment).toMatchObject({ method: 'COD', status: 'PENDING', amountCentavos: 32000 });
    expect(placed.body.delivery.contactPhone).toBe('09171234567'); // normalized
    expect(await notificationsFor(w.store.id)).toEqual([{ type: 'ORDER_RECEIVED', order_id: id }]);

    // Tracked stock is reserved at checkout.
    const stock = await pool.query('SELECT stock_quantity FROM products WHERE id = $1', [w.products.cake]);
    expect(stock.rows[0].stock_quantity).toBe(1);

    // 3. Store sees it and accepts.
    const incoming = await as(w.store.token).get('/api/v1/store/orders?scope=active').expect(200);
    expect(incoming.body.items.map((o: { id: string }) => o.id)).toEqual([id]);
    const accepted = await as(w.store.token).post(`/api/v1/store/orders/${id}/accept`).expect(200);
    expect(accepted.body.status).toBe('PREPARING');
    expect(accepted.body.acceptedAt).not.toBeNull();

    // 4. Store marks it ready; dispatchers are notified.
    const ready = await as(w.store.token).post(`/api/v1/store/orders/${id}/ready`).expect(200);
    expect(ready.body.status).toBe('READY_FOR_PICKUP');
    expect((await notificationsFor(w.dispatcher.id)).map((n) => n.type)).toEqual(['ORDER_READY']);

    // 5. Dispatcher sees it in the ready queue and assigns an available rider.
    const queue = await as(w.dispatcher.token).get('/api/v1/dispatch/orders?status=READY_FOR_PICKUP').expect(200);
    expect(queue.body.items.map((o: { id: string }) => o.id)).toEqual([id]);
    const riders = await as(w.dispatcher.token).get('/api/v1/dispatch/riders').expect(200);
    const r1 = riders.body.items.find((r: { id: string }) => r.id === w.rider1.id);
    expect(r1).toMatchObject({ isAssignable: true, isBusy: false });

    const assigned = await as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${id}/assign`, { riderId: w.rider1.id }).expect(200);
    expect(assigned.body.status).toBe('RIDER_ASSIGNED');
    expect(assigned.body.rider).toMatchObject({ id: w.rider1.id, assignmentStatus: 'ASSIGNED' });

    const ridersAfter = await as(w.dispatcher.token).get('/api/v1/dispatch/riders').expect(200);
    expect(ridersAfter.body.items.find((r: { id: string }) => r.id === w.rider1.id)).toMatchObject({
      isBusy: true,
      isAssignable: false,
      activeOrder: { id },
    });

    // 6. Rider sees the assignment with pickup and drop-off details, and acknowledges it.
    const deliveries = await as(w.rider1.token).get('/api/v1/rider/deliveries').expect(200);
    expect(deliveries.body.items.map((o: { id: string }) => o.id)).toEqual([id]);
    const detail = await as(w.rider1.token).get(`/api/v1/rider/deliveries/${id}`).expect(200);
    expect(detail.body.store.name).toBe('Test Carinderia');
    expect(detail.body.delivery.addressLine).toBe('Purok 5, Mabini St.');
    const ack = await as(w.rider1.token).post(`/api/v1/rider/deliveries/${id}/acknowledge`).expect(200);
    expect(ack.body.rider.assignmentStatus).toBe('ACKNOWLEDGED');

    // 7. Rider picks up → On the way.
    const onTheWay = await as(w.rider1.token).post(`/api/v1/rider/deliveries/${id}/pickup`).expect(200);
    expect(onTheWay.body.status).toBe('ON_THE_WAY');
    expect(onTheWay.body.pickedUpAt).not.toBeNull();

    // 8. Rider delivers → Delivered. Payment is still pending: it is tracked separately.
    const delivered = await as(w.rider1.token).post(`/api/v1/rider/deliveries/${id}/deliver`).expect(200);
    expect(delivered.body.status).toBe('DELIVERED');
    expect(delivered.body.payment.status).toBe('PENDING');

    // Delivered-but-unpaid stays on the rider's active list until cash is confirmed.
    const stillActive = await as(w.rider1.token).get('/api/v1/rider/deliveries?scope=active').expect(200);
    expect(stillActive.body.items).toHaveLength(1);

    // 9. Rider confirms COD collection of the exact total.
    const paid = await as(w.rider1.token)
      .post(`/api/v1/rider/deliveries/${id}/collect-payment`, { amountCentavos: 32000 })
      .expect(200);
    expect(paid.body.payment).toMatchObject({ status: 'COLLECTED', collectedAmountCentavos: 32000 });
    expect(paid.body.payment.collectedAt).not.toBeNull();

    const active = await as(w.rider1.token).get('/api/v1/rider/deliveries?scope=active').expect(200);
    expect(active.body.items).toHaveLength(0);
    const history = await as(w.rider1.token).get('/api/v1/rider/deliveries?scope=history').expect(200);
    expect(history.body.items.map((o: { id: string }) => o.id)).toEqual([id]);

    // Rider is free for the next assignment.
    const ridersFinal = await as(w.dispatcher.token).get('/api/v1/dispatch/riders').expect(200);
    expect(ridersFinal.body.items.find((r: { id: string }) => r.id === w.rider1.id)).toMatchObject({ isAssignable: true });

    // 10. Customer sees the full history with who made each change.
    const final = await as(w.customer.token).get(`/api/v1/customer/orders/${id}`).expect(200);
    expect(final.body.status).toBe('DELIVERED');
    expect(
      final.body.statusHistory.map((h: { fromStatus: string | null; toStatus: string; changedByRole: string }) => [
        h.fromStatus,
        h.toStatus,
        h.changedByRole,
      ]),
    ).toEqual([
      [null, 'PENDING_STORE_CONFIRMATION', 'CUSTOMER'],
      ['PENDING_STORE_CONFIRMATION', 'PREPARING', 'STORE'],
      ['PREPARING', 'READY_FOR_PICKUP', 'STORE'],
      ['READY_FOR_PICKUP', 'RIDER_ASSIGNED', 'DISPATCHER'],
      ['RIDER_ASSIGNED', 'ON_THE_WAY', 'RIDER'],
      ['ON_THE_WAY', 'DELIVERED', 'RIDER'],
    ]);
    for (const h of final.body.statusHistory) expect(h.createdAt).toBeTruthy();

    // Customer was notified at every customer-facing step.
    expect((await notificationsFor(w.customer.id)).map((n) => n.type)).toEqual([
      'ORDER_ACCEPTED',
      'ORDER_READY',
      'RIDER_ASSIGNED',
      'ORDER_ON_THE_WAY',
      'ORDER_DELIVERED',
      'PAYMENT_COLLECTED',
    ]);
    expect((await notificationsFor(w.rider1.id)).map((n) => n.type)).toEqual(['DELIVERY_ASSIGNED']);
    expect((await notificationsFor(w.store.id)).map((n) => n.type)).toEqual(['ORDER_RECEIVED', 'RIDER_ASSIGNED', 'ORDER_DELIVERED']);

    // Delivery record keeps pickup and drop-off times.
    const record = await pool.query('SELECT rider_id, picked_up_at, delivered_at FROM delivery_records WHERE order_id = $1', [id]);
    expect(record.rows[0].rider_id).toBe(w.rider1.id);
    expect(record.rows[0].picked_up_at).not.toBeNull();
    expect(record.rows[0].delivered_at).not.toBeNull();

    // Store dashboard counts the delivered sale (subtotal, without delivery fee).
    const dash = await as(w.store.token).get('/api/v1/store/dashboard').expect(200);
    expect(dash.body.today).toMatchObject({ deliveredCount: 1, deliveredSalesCentavos: 29000 });
  });

  it('store decline restores reserved stock, voids the payment and notifies the customer', async () => {
    const placed = await as(w.customer.token)
      .post('/api/v1/customer/orders', checkoutBody(w, [{ productId: w.products.cake, quantity: 2 }]))
      .set('Idempotency-Key', crypto.randomUUID())
      .expect(201);
    let stock = await pool.query('SELECT stock_quantity FROM products WHERE id = $1', [w.products.cake]);
    expect(stock.rows[0].stock_quantity).toBe(0);

    await as(w.store.token).post(`/api/v1/store/orders/${placed.body.id}/decline`, { reason: '' }).expect(400);
    const declined = await as(w.store.token)
      .post(`/api/v1/store/orders/${placed.body.id}/decline`, { reason: 'Out of ingredients' })
      .expect(200);
    expect(declined.body.status).toBe('DECLINED_BY_STORE');
    expect(declined.body.declineReason).toBe('Out of ingredients');
    expect(declined.body.payment.status).toBe('VOIDED');

    stock = await pool.query('SELECT stock_quantity FROM products WHERE id = $1', [w.products.cake]);
    expect(stock.rows[0].stock_quantity).toBe(2);
    expect((await notificationsFor(w.customer.id)).map((n) => n.type)).toEqual(['ORDER_DECLINED']);

    // A declined order is final.
    await as(w.store.token).post(`/api/v1/store/orders/${placed.body.id}/accept`).expect(409);
    const history = await as(w.customer.token).get('/api/v1/customer/orders?scope=history').expect(200);
    expect(history.body.items[0].status).toBe('DECLINED_BY_STORE');
  });
});
