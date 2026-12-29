import crypto from 'node:crypto';
import request from 'supertest';
import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { pool } from '../src/db/pool.js';
import { type World, app, as, buildWorld, checkoutBody, login, placeOrder, readyOrder } from './helpers.js';

let w: World;
beforeEach(async () => {
  w = await buildWorld();
});
afterAll(() => pool.end());

describe('web pages & admin access control', () => {
  it('serves the admin panel and partner application HTML pages', async () => {
    const adminPage = await request(app).get('/admin').expect(200);
    expect(adminPage.text).toContain('Kuhadala Admin');
    const partnerPage = await request(app).get('/partner').expect(200);
    expect(partnerPage.text).toContain('Become a Partner — Kuhadala');
    const termsPage = await request(app).get('/terms').expect(200);
    expect(termsPage.text).toContain('Terms of Service');
    const privacyPage = await request(app).get('/privacy').expect(200);
    expect(privacyPage.text).toContain('Privacy Policy');
  });

  it('restricts /admin endpoints to ADMIN role only', async () => {
    for (const token of [w.customer.token, w.store.token, w.rider1.token, w.dispatcher.token]) {
      await as(token).get('/api/v1/admin/dashboard').expect(403);
      await as(token).get('/api/v1/admin/settings').expect(403);
    }
    const dash = await as(w.admin.token).get('/api/v1/admin/dashboard').expect(200);
    expect(dash.body.stores.total).toBe(3);
  });
});

describe('commission, minimum order, and new-customer COD limit', () => {
  it('enforces minimum order and new customer COD limit', async () => {
    // 1x adobo = ₱85 < ₱100 minimum
    const below = await as(w.customer.token)
      .post('/api/v1/customer/orders/preview', checkoutBody(w, [{ productId: w.products.adobo, quantity: 1 }]))
      .expect(400);
    expect(below.body.error.code).toBe('BELOW_MINIMUM_ORDER');

    // 6x adobo = ₱510 + ₱30 fee = ₱540 > ₱500 new customer limit
    const over = await as(w.customer.token)
      .post('/api/v1/customer/orders/preview', checkoutBody(w, [{ productId: w.products.adobo, quantity: 6 }]))
      .expect(400);
    expect(over.body.error.code).toBe('NEW_CUSTOMER_LIMIT');
  });

  it('splits commission and delivery fee and scopes settlement per role', async () => {
    // 2x adobo = ₱170 subtotal, ₱30 delivery fee -> total ₱200
    // 10% commission = ₱17, store payout = ₱153, platform fee = ₱5, rider earning = ₱25
    const placed = await placeOrder(w, [{ productId: w.products.adobo, quantity: 2 }]);
    expect(placed.settlement).toBeNull(); // customer never sees internal split

    const storeView = await as(w.store.token).get(`/api/v1/store/orders/${placed.id}`).expect(200);
    expect(storeView.body.settlement).toEqual({
      commissionBps: 1000,
      commissionCentavos: 1700,
      storePayoutCentavos: 15300,
    });

    const adminView = await as(w.admin.token).get(`/api/v1/admin/orders/${placed.id}`).expect(200);
    expect(adminView.body.settlement).toMatchObject({
      commissionBps: 1000,
      commissionCentavos: 1700,
      storePayoutCentavos: 15300,
      platformFeeCentavos: 500,
      riderEarningCentavos: 2500,
    });
  });

  it('honors store commission-free promo date', async () => {
    await as(w.admin.token)
      .patch(`/api/v1/admin/stores/${w.store.storeId}`, { commissionFreeUntil: '2099-12-31' })
      .expect(200);
    const placed = await placeOrder(w, [{ productId: w.products.adobo, quantity: 2 }]);
    const adminView = await as(w.admin.token).get(`/api/v1/admin/orders/${placed.id}`).expect(200);
    expect(adminView.body.settlement.commissionBps).toBe(0);
    expect(adminView.body.settlement.commissionCentavos).toBe(0);
    expect(adminView.body.settlement.storePayoutCentavos).toBe(17000);
  });
});

describe('cancellation, failed delivery, COD strikes, and rider cash ledger', () => {
  it('allows customer to cancel before accept and restores stock, but blocks after accept', async () => {
    const order = await placeOrder(w, [{ productId: w.products.cake, quantity: 1 }]);
    const cancelled = await as(w.customer.token)
      .post(`/api/v1/customer/orders/${order.id}/cancel`, { reason: 'Changed my mind' })
      .expect(200);
    expect(cancelled.body.status).toBe('CANCELLED');
    expect(cancelled.body.payment.status).toBe('VOIDED');

    const stock = await pool.query('SELECT stock_quantity FROM products WHERE id = $1', [w.products.cake]);
    expect(stock.rows[0].stock_quantity).toBe(2);

    // After store accepts, customer cannot cancel, but dispatcher can
    const order2 = await placeOrder(w, [{ productId: w.products.adobo, quantity: 2 }]);
    await as(w.store.token).post(`/api/v1/store/orders/${order2.id}/accept`).expect(200);
    await as(w.customer.token).post(`/api/v1/customer/orders/${order2.id}/cancel`).expect(409);

    const dispCancel = await as(w.dispatcher.token)
      .post(`/api/v1/dispatch/orders/${order2.id}/cancel`, { reason: 'Customer called to cancel' })
      .expect(200);
    expect(dispCancel.body.status).toBe('CANCELLED');
  });

  it('tracks failed COD deliveries, blocks customer after max strikes, and lets admin clear strikes', async () => {
    for (let i = 0; i < 2; i++) {
      const o = await readyOrder(w);
      await as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${o.id}/assign`, { riderId: w.rider1.id }).expect(200);
      await as(w.rider1.token).post(`/api/v1/rider/deliveries/${o.id}/pickup`).expect(200);
      const failed = await as(w.rider1.token)
        .post(`/api/v1/rider/deliveries/${o.id}/fail`, { reason: 'Customer unreachable after 10 minutes', callAttempts: 3 })
        .expect(200);
      expect(failed.body.status).toBe('FAILED_DELIVERY');
      expect(failed.body.payment.status).toBe('VOIDED');
      expect(failed.body.callAttempts).toBe(3);
      expect(failed.body.settlement.failureCompensated).toBe(true);
    }

    // 3rd order should be blocked by COD strike policy
    const blocked = await as(w.customer.token)
      .post('/api/v1/customer/orders', checkoutBody(w, [{ productId: w.products.adobo, quantity: 2 }]))
      .set('Idempotency-Key', crypto.randomUUID())
      .expect(403);
    expect(blocked.body.error.code).toBe('COD_BLOCKED');

    // Admin clears strikes -> customer can order again
    await as(w.admin.token).patch(`/api/v1/admin/users/${w.customer.id}`, { clearStrikes: true }).expect(200);
    const ok = await placeOrder(w);
    expect(ok.status).toBe('PENDING_STORE_CONFIRMATION');
  });

  it('tracks rider earnings, cash balance owed to Kuhadala, and remittance recording', async () => {
    // Deliver & collect ₱200 order (subtotal ₱170 -> ₱17 commission + ₱5 platform fee = ₱22 owed to Kuhadala, ₱25 rider earning)
    const o = await readyOrder(w);
    await as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${o.id}/assign`, { riderId: w.rider1.id }).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${o.id}/pickup`).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${o.id}/deliver`).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${o.id}/collect-payment`, { amountCentavos: o.totalCentavos }).expect(200);

    const earn = await as(w.rider1.token).get('/api/v1/rider/earnings').expect(200);
    expect(earn.body.summary.deliveredCount).toBe(1);
    expect(earn.body.summary.earningsCentavos).toBe(2500);
    expect(earn.body.balance.balanceCentavos).toBe(2200);

    // Admin records ₱22 remittance -> balance becomes 0
    const remit = await as(w.admin.token)
      .post(`/api/v1/admin/riders/${w.rider1.id}/cash`, {
        kind: 'REMITTANCE',
        amountCentavos: 2200,
        note: 'GCash ref 12345',
      })
      .expect(201);
    expect(remit.body.balance.balanceCentavos).toBe(0);

    // Financial report matches
    const report = await as(w.admin.token).get('/api/v1/admin/reports/summary').expect(200);
    expect(report.body.totals.platformRevenueCentavos).toBe(2200);
    expect(report.body.totals.riderEarningsCentavos).toBe(2500);
  });
});

describe('partner applications & admin management', () => {
  it('accepts a public partner application and lets admin approve it into a live store account', async () => {
    const applied = await request(app)
      .post('/api/v1/partners/apply')
      .send({
        storeName: 'Mang Tomas Lechon',
        ownerName: 'Tomas Reyes',
        email: 'tomas@partner.ph',
        phone: '09175551234',
        serviceAreaId: w.areaId,
        addressLine: 'Purok 3, Poblacion',
        description: 'Fresh roasted lechon manok',
      })
      .expect(201);
    expect(applied.body.status).toBe('PENDING');

    // Duplicate pending email is rejected
    await request(app)
      .post('/api/v1/partners/apply')
      .send({
        storeName: 'Duplicate',
        ownerName: 'Tomas Reyes',
        email: 'TOMAS@partner.ph',
        phone: '09175551234',
        addressLine: 'Purok 3',
      })
      .expect(409);

    const approved = await as(w.admin.token)
      .post(`/api/v1/admin/partner-applications/${applied.body.id}/approve`, { commissionBps: 800 })
      .expect(200);
    expect(approved.body.store.name).toBe('Mang Tomas Lechon');
    expect(approved.body.store.effectiveCommissionBps).toBe(800);
    expect(approved.body.temporaryPassword).toBeTruthy();

    // New store owner can immediately log in with the temporary password
    const ownerToken = await login('tomas@partner.ph', approved.body.temporaryPassword);
    const me = await as(ownerToken).get('/api/v1/store/me').expect(200);
    expect(me.body.name).toBe('Mang Tomas Lechon');
    expect(me.body.commissionBps).toBe(800);
  });

  it('lets admin add service areas and staff accounts', async () => {
    const area = await as(w.admin.token)
      .post('/api/v1/admin/service-areas', { barangay: 'Banlag', deliveryFeeCentavos: 4000 })
      .expect(201);
    expect(area.body.barangay).toBe('Banlag');
    expect(area.body.deliveryFeeCentavos).toBe(4000);

    const staff = await as(w.admin.token)
      .post('/api/v1/admin/users', {
        role: 'RIDER',
        fullName: 'Marco Rider',
        email: 'marco@kuhadala.test',
        phone: '09189990001',
        vehicleType: 'Motorcycle',
        plateNumber: '789-XYZ',
      })
      .expect(201);
    expect(staff.body.temporaryPassword).toBeTruthy();
    const riderToken = await login('marco@kuhadala.test', staff.body.temporaryPassword);
    const me = await as(riderToken).get('/api/v1/rider/me').expect(200);
    expect(me.body.fullName).toBe('Marco Rider');
  });

  it('supports self-service password reset and public app config', async () => {
    await as(w.admin.token)
      .patch('/api/v1/admin/settings', {
        supportPhone: '09171112222',
        supportFacebookUrl: 'https://m.me/kuhadala',
        latestAndroidVersionCode: 2,
        androidDownloadUrl: 'https://example.com/kuhadala.apk',
      })
      .expect(200);

    const cfg = await request(app).get('/api/v1/app-config').expect(200);
    expect(cfg.body).toMatchObject({
      supportPhone: '09171112222',
      supportFacebookUrl: 'https://m.me/kuhadala',
      latestAndroidVersionCode: 2,
      androidDownloadUrl: 'https://example.com/kuhadala.apk',
    });

    // Issue a code via auth service and reset password through the public endpoint
    const { requestPasswordReset } = await import('../src/modules/auth/auth.service.js');
    const code = await requestPasswordReset(pool, w.customer.email);
    expect(code).toMatch(/^\d{6}$/);

    await request(app)
      .post('/api/v1/auth/reset-password')
      .send({ email: w.customer.email, code, newPassword: 'NewPassword99' })
      .expect(204);

    // Can log in with the new password
    await login(w.customer.email, 'NewPassword99');
  });

  it('supports Direct GCash checkout, bypasses COD limits, verifies in admin, and credits rider earnings', async () => {
    // 6x adobo = ₱510 + ₱30 = ₱540 (above ₱500 new-customer COD limit, but allowed with GCash)
    const missingRef = await as(w.customer.token)
      .post('/api/v1/customer/orders', {
        ...checkoutBody(w, [{ productId: w.products.adobo, quantity: 6 }]),
        paymentMethod: 'GCASH',
      })
      .set('Idempotency-Key', crypto.randomUUID())
      .expect(400);
    expect(missingRef.body.error.code).toBe('GCASH_REFERENCE_REQUIRED');

    const placed = await as(w.customer.token)
      .post('/api/v1/customer/orders', {
        ...checkoutBody(w, [{ productId: w.products.adobo, quantity: 6 }]),
        paymentMethod: 'GCASH',
        gcashReferenceNumber: 'GCASH-99887766',
      })
      .set('Idempotency-Key', crypto.randomUUID());
    expect(placed.status, JSON.stringify(placed.body)).toBe(201);
    expect(placed.body.payment).toMatchObject({
      method: 'GCASH',
      status: 'PENDING',
      provider: 'DIRECT',
      referenceNumber: 'GCASH-99887766',
    });

    // Admin verifies GCash payment
    const verified = await as(w.admin.token)
      .post(`/api/v1/admin/orders/${placed.body.id}/verify-gcash`, {})
      .expect(200);
    expect(verified.body.payment.status).toBe('COLLECTED');

    // Deliver the GCash order: rider cannot collect cash, and Kuhadala owes rider their ₱25 earning
    await as(w.store.token).post(`/api/v1/store/orders/${placed.body.id}/accept`).expect(200);
    await as(w.store.token).post(`/api/v1/store/orders/${placed.body.id}/ready`).expect(200);
    await as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${placed.body.id}/assign`, { riderId: w.rider1.id }).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${placed.body.id}/pickup`).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${placed.body.id}/deliver`).expect(200);
    await as(w.rider1.token)
      .post(`/api/v1/rider/deliveries/${placed.body.id}/collect-payment`, { amountCentavos: placed.body.totalCentavos })
      .expect(409);

    const earn = await as(w.rider1.token).get('/api/v1/rider/earnings').expect(200);
    expect(earn.body.summary.earningsCentavos).toBe(2500);
    expect(earn.body.balance.balanceCentavos).toBe(-2500); // Kuhadala owes rider ₱25
  });

  it('supports end-to-end Pabili (Buy-for-Me) workflow from unpartnered stores', async () => {
    const req = await as(w.customer.token)
      .post('/api/v1/pabili', {
        storeName: 'Public Market Bakery',
        storeLocation: 'Near Monkayo Plaza',
        itemsText: '2x Pan de Coco, 1x Bottled Water',
        estimatedBudgetCentavos: 15000,
        delivery: {
          serviceAreaId: w.areaId,
          addressLine: 'Purok 5, Mabini St.',
          contactName: 'Juan Dela Cruz',
          contactPhone: '09171234567',
        },
      })
      .expect(201);
    expect(req.body.requestNumber).toMatch(/^PBL-\d{6}$/);
    expect(req.body.status).toBe('PENDING_DISPATCH');
    expect(req.body.serviceFeeCentavos).toBe(4500);

    // Dispatcher assigns rider
    const assigned = await as(w.dispatcher.token)
      .post(`/api/v1/pabili/${req.body.id}/assign`, { riderId: w.rider1.id })
      .expect(200);
    expect(assigned.body.status).toBe('RIDER_ASSIGNED');

    // Rider buys items & enters receipt total -> on the way -> delivered
    await as(w.rider1.token).post(`/api/v1/pabili/${req.body.id}/start-buying`, {}).expect(200);
    const bought = await as(w.rider1.token)
      .post(`/api/v1/pabili/${req.body.id}/bought`, { actualItemsCentavos: 13500, note: 'Receipt attached' })
      .expect(200);
    expect(bought.body.status).toBe('ON_THE_WAY');
    expect(bought.body.totalCentavos).toBe(13500 + 4500);

    const delivered = await as(w.rider1.token).post(`/api/v1/pabili/${req.body.id}/deliver`, {}).expect(200);
    expect(delivered.body.status).toBe('DELIVERED');
  });

  it('removes a store cleanly: deletes when 0 orders, archives & disables owner when orders exist', async () => {
    // 1. Store with 0 orders -> permanently deleted
    const delEmpty = await as(w.admin.token)
      .delete(`/api/v1/admin/stores/${w.closedStore.storeId}`)
      .expect(200);
    expect(delEmpty.body).toMatchObject({
      deleted: true,
      archived: false,
    });
    const storesAfterDelete = await as(w.admin.token).get('/api/v1/admin/stores').expect(200);
    expect(storesAfterDelete.body.items.some((s: { id: string }) => s.id === w.closedStore.storeId)).toBe(false);

    // 2. Store with an order -> archived and owner disabled
    await placeOrder(w, [{ productId: w.products.adobo, quantity: 2 }]);
    const delWithOrder = await as(w.admin.token)
      .delete(`/api/v1/admin/stores/${w.store.storeId}`)
      .expect(200);
    expect(delWithOrder.body).toMatchObject({
      deleted: false,
      archived: true,
    });

    const storesAfterArchive = await as(w.admin.token).get('/api/v1/admin/stores').expect(200);
    const archived = storesAfterArchive.body.items.find((s: { id: string }) => s.id === w.store.storeId);
    expect(archived.isParticipating).toBe(false);
    expect(archived.isOpen).toBe(false);
    const ownerRow = await pool.query('SELECT is_active FROM users WHERE id = $1', [w.store.id]);
    expect(ownerRow.rows[0].is_active).toBe(false);
  });

  it('supports phone OTP sign-up (WhatsApp) and existing-user login (SMS)', async () => {
    // 1. Brand-new phone -> request OTP via WHATSAPP
    const reqNew = await request(app)
      .post('/api/v1/auth/phone/request-otp')
      .send({ phone: '09178889999', channel: 'WHATSAPP' })
      .expect(200);
    expect(reqNew.body.isExistingUser).toBe(false);
    expect(reqNew.body.devCode).toMatch(/^\d{6}$/);

    // Verify without fullName -> 400 NAME_REQUIRED
    await request(app)
      .post('/api/v1/auth/phone/verify-otp')
      .send({ phone: '09178889999', code: reqNew.body.devCode })
      .expect(400);

    // Verify with fullName -> creates CUSTOMER account and returns tokens
    const verifiedNew = await request(app)
      .post('/api/v1/auth/phone/verify-otp')
      .send({ phone: '09178889999', code: reqNew.body.devCode, fullName: 'Maria Santos' })
      .expect(200);
    expect(verifiedNew.body.user.role).toBe('CUSTOMER');
    expect(verifiedNew.body.user.fullName).toBe('Maria Santos');
    expect(verifiedNew.body.tokens.accessToken).toBeTruthy();

    // 2. Existing phone -> request OTP via SMS and log straight in without needing fullName
    const reqExisting = await request(app)
      .post('/api/v1/auth/phone/request-otp')
      .send({ phone: '09178889999', channel: 'SMS' })
      .expect(200);
    expect(reqExisting.body.isExistingUser).toBe(true);

    const verifiedExisting = await request(app)
      .post('/api/v1/auth/phone/verify-otp')
      .send({ phone: '09178889999', code: reqExisting.body.devCode })
      .expect(200);
    expect(verifiedExisting.body.user.id).toBe(verifiedNew.body.user.id);
  });

  it('supports Google/Facebook login followed by SMS/WhatsApp phone verification', async () => {
    const social = await request(app)
      .post('/api/v1/auth/social')
      .send({ provider: 'GOOGLE', email: 'juan.google@gmail.com', fullName: 'Juan Google' })
      .expect(200);
    expect(social.body.user.phoneVerified).toBe(false);
    const token = social.body.tokens.accessToken;

    const otpReq = await request(app)
      .post('/api/v1/auth/phone/request-otp')
      .send({ phone: '09175554444', channel: 'WHATSAPP' })
      .expect(200);
    expect(otpReq.body.devCode).toMatch(/^\d{6}$/);

    const linked = await as(token)
      .post('/api/v1/auth/phone/link-verify', { phone: '09175554444', code: otpReq.body.devCode })
      .expect(200);
    expect(linked.body.user.phone).toBe('09175554444');
    expect(linked.body.user.phoneVerified).toBe(true);
  });

  it('supports favorite stores, 1-5 star store reviews, and store sales summary', async () => {
    // 1. Favorite & unfavorite
    await as(w.customer.token).post(`/api/v1/customer/favorites/${w.store.storeId}`, {}).expect(204);
    const favs = await as(w.customer.token).get('/api/v1/customer/favorites').expect(200);
    expect(favs.body.storeIds).toContain(w.store.storeId);
    await as(w.customer.token).delete(`/api/v1/customer/favorites/${w.store.storeId}`).expect(204);

    // 2. Deliver an order -> rate 5 stars -> check catalog rating & store sales summary
    const order = await readyOrder(w);
    await as(w.dispatcher.token).post(`/api/v1/dispatch/orders/${order.id}/assign`, { riderId: w.rider1.id }).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/pickup`).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/deliver`, {}).expect(200);

    const reviewed = await as(w.customer.token)
      .post(`/api/v1/customer/orders/${order.id}/review`, { rating: 5, comment: 'Lami kaayo!' })
      .expect(200);
    expect(reviewed.body.review).toEqual({ rating: 5, comment: 'Lami kaayo!' });

    const stores = await as(w.customer.token).get('/api/v1/catalog/stores').expect(200);
    const rated = stores.body.items.find((s: { id: string }) => s.id === w.store.storeId);
    expect(rated.ratingAverage).toBe(5);
    expect(rated.ratingCount).toBe(1);

    const sales = await as(w.store.token).get('/api/v1/store/sales').expect(200);
    expect(sales.body.today.orderCount).toBe(1);
    expect(sales.body.week.grossCentavos).toBeGreaterThan(0);
    expect(sales.body.allTime.netPayoutCentavos).toBeGreaterThan(0);
  });

  it('lets available riders self-claim open food deliveries and Pabili requests atomically', async () => {
    // 1. Food order ready for pickup -> appears in open-jobs -> rider1 claims -> second claim gets 409
    const order = await readyOrder(w);
    const open = await as(w.rider1.token).get('/api/v1/rider/open-jobs').expect(200);
    expect(open.body.items.some((o: { id: string }) => o.id === order.id)).toBe(true);

    const claimed = await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/claim`, {}).expect(200);
    expect(claimed.body.status).toBe('RIDER_ASSIGNED');

    // Already claimed -> 409
    await as(w.rider2.token).post(`/api/v1/rider/deliveries/${order.id}/claim`, {}).expect(409);

    // 2. Pabili request -> appears in /pabili/open -> rider1 claims directly
    const pabili = await as(w.customer.token)
      .post('/api/v1/pabili', {
        storeName: 'Corner Pharmacy',
        itemsText: '1x Vitamin C',
        estimatedBudgetCentavos: 10000,
        delivery: {
          serviceAreaId: w.areaId,
          addressLine: 'Purok 2',
          contactName: 'Juan',
          contactPhone: '09171234567',
        },
      })
      .expect(201);

    const openPabili = await as(w.rider1.token).get('/api/v1/pabili/open').expect(200);
    expect(openPabili.body.items.some((p: { id: string }) => p.id === pabili.body.id)).toBe(true);

    const claimedPabili = await as(w.rider1.token).post(`/api/v1/pabili/${pabili.body.id}/claim`, {}).expect(200);
    expect(claimedPabili.body.status).toBe('RIDER_ASSIGNED');
  });

  it('supports Hapit (+₱15 Quick Stop), Padala sa Balay (GCash Gift), and Suki Card (5 stamps = FREE delivery)', async () => {
    // 1. Gift order with COD -> rejected (GIFT_REQUIRES_GCASH)
    const giftCod = await as(w.customer.token)
      .post('/api/v1/customer/orders/preview', {
        ...checkoutBody(w, [{ productId: w.products.adobo, quantity: 2 }]),
        paymentMethod: 'COD',
        isGift: true,
        giftSenderName: 'Mark',
        giftMessage: 'Kaon mo Ma!',
      })
      .expect(400);
    expect(giftCod.body.error.code).toBe('GIFT_REQUIRES_GCASH');

    // 2. Hapit Quick Stop (+₱15) + Padala sa Balay (GCash) -> adds ₱15 to total (+₱10 to rider)
    const placed = await as(w.customer.token)
      .post('/api/v1/customer/orders', {
        ...checkoutBody(w, [{ productId: w.products.adobo, quantity: 2 }]),
        paymentMethod: 'GCASH',
        gcashReferenceNumber: 'GCASH-GIFT-001',
        quickStopNote: '1.5L Coke & ice sa kanto',
        isGift: true,
        giftSenderName: 'Mark',
        giftMessage: 'Kaon mo Ma!',
      })
      .set('Idempotency-Key', crypto.randomUUID());
    expect(placed.status, JSON.stringify(placed.body)).toBe(201);
    expect(placed.body.quickStopNote).toBe('1.5L Coke & ice sa kanto');
    expect(placed.body.quickStopFeeCentavos).toBe(1500);
    expect(placed.body.isGift).toBe(true);
    expect(placed.body.giftMessage).toBe('Kaon mo Ma!');
    // 2x ₱85 (17000) + ₱30 delivery (3000) + ₱15 Hapit (1500) = 21500
    expect(placed.body.totalCentavos).toBe(21500);

    // 3. Suki Card: set customer to 5 stamps -> next order gets FREE delivery and resets stamps to 0!
    await pool.query('UPDATE customer_profiles SET suki_stamps = 5 WHERE user_id = $1', [w.customer.id]);
    const prof = await as(w.customer.token).get('/api/v1/customer/me/profile').expect(200);
    expect(prof.body.sukiStamps).toBe(5);
    expect(prof.body.sukiFreeDeliveryReady).toBe(true);

    const sukiOrder = await placeOrder(w, [{ productId: w.products.adobo, quantity: 2 }]);
    expect(sukiOrder.sukiFreeDelivery).toBe(true);
    expect(sukiOrder.deliveryFeeCentavos).toBe(0);
    expect(sukiOrder.totalCentavos).toBe(17000);

    const profAfter = await as(w.customer.token).get('/api/v1/customer/me/profile').expect(200);
    expect(profAfter.body.sukiStamps).toBe(0);

    // Deliver & collect COD on the Suki FREE delivery order:
    // Subtotal ₱170, commission ₱17, delivery ₱0, rider earning ₱25 -> rider keeps ₱17 cash & Kuhadala owes rider ₱8 (-800 centavos)
    await as(w.store.token).post(`/api/v1/store/orders/${sukiOrder.id}/accept`).expect(200);
    await as(w.store.token).post(`/api/v1/store/orders/${sukiOrder.id}/ready`).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${sukiOrder.id}/claim`, {}).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${sukiOrder.id}/pickup`).expect(200);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${sukiOrder.id}/deliver`, {}).expect(200);
    await as(w.rider1.token)
      .post(`/api/v1/rider/deliveries/${sukiOrder.id}/collect-payment`, { amountCentavos: 17000 })
      .expect(200);

    const riderEarn = await as(w.rider1.token).get('/api/v1/rider/earnings').expect(200);
    expect(riderEarn.body.balance.balanceCentavos).toBe(-800);
  });

  it('calculates distance-based delivery & Pabili fees (₱35 base 3km + ₱10/km, max 10km cap)', async () => {
    // Admin adds a 10 km barangay without specifying fee -> auto-calculated as ₱35 + 7*₱10 = ₱105 (10500)
    const farArea = await as(w.admin.token)
      .post('/api/v1/admin/service-areas', { barangay: 'Banlag', distanceKm: 10 })
      .expect(201);
    expect(farArea.body.distanceKm).toBe(10);
    expect(farArea.body.deliveryFeeCentavos).toBe(10500);

    // Public service-areas endpoint exposes distanceKm and distance-adjusted Pabili fee (₱45 + ₱70 = ₱115)
    const publicAreas = await as(w.customer.token).get('/api/v1/service-areas').expect(200);
    const banlag = publicAreas.body.items.find((a: { id: string }) => a.id === farArea.body.id);
    expect(banlag.deliveryFeeCentavos).toBe(10500);
    expect(banlag.pabiliFeeCentavos).toBe(11500);

    // Pabili to 10 km barangay: ₱115 total -> ₱10 Kuhadala cut, ₱105 rider earning
    const pabili = await as(w.customer.token)
      .post('/api/v1/pabili', {
        storeName: 'Monkayo Public Market',
        itemsText: '1kg bangus',
        estimatedBudgetCentavos: 20000,
        delivery: {
          serviceAreaId: farArea.body.id,
          addressLine: 'Purok 1, Banlag',
          contactName: 'Juan Dela Cruz',
          contactPhone: '09201230001',
        },
      })
      .expect(201);
    expect(pabili.body.serviceFeeCentavos).toBe(11500);
    expect(pabili.body.platformFeeCentavos).toBe(1000);
    expect(pabili.body.riderEarningCentavos).toBe(10500);

    // Beyond 10 km cap -> rejected with OUTSIDE_DELIVERY_RANGE
    const tooFar = await as(w.admin.token)
      .post('/api/v1/admin/service-areas', { barangay: 'Mt. Diwata', distanceKm: 15 })
      .expect(201);
    const rejected = await as(w.customer.token)
      .post('/api/v1/pabili', {
        storeName: 'Monkayo Public Market',
        itemsText: '1kg bangus',
        estimatedBudgetCentavos: 20000,
        delivery: {
          serviceAreaId: tooFar.body.id,
          addressLine: 'Sitio Upper',
          contactName: 'Juan Dela Cruz',
          contactPhone: '09201230001',
        },
      })
      .expect(400);
    expect(rejected.body.error.code).toBe('OUTSIDE_DELIVERY_RANGE');
  });

  it('supports Pharmacy / Medicine Pasabuy with category, out-of-stock policy, and reseta photo upload', async () => {
    const created = await as(w.customer.token)
      .post('/api/v1/pabili', {
        storeName: 'Mercury Drug Monkayo',
        storeLocation: 'National Highway, Poblacion',
        itemsText: 'Biogesic 500mg (10 tabs), Vitamin C',
        category: 'PHARMACY',
        substitutionPolicy: 'ALLOW_SUBSTITUTE',
        estimatedBudgetCentavos: 25000,
        delivery: {
          serviceAreaId: w.areaId,
          addressLine: 'Purok 5, Poblacion',
          contactName: 'Juan Dela Cruz',
          contactPhone: '09201230001',
        },
      })
      .expect(201);

    expect(created.body.category).toBe('PHARMACY');
    expect(created.body.categoryLabel).toBe('Pharmacy / Medicine');
    expect(created.body.substitutionPolicy).toBe('ALLOW_SUBSTITUTE');
    expect(created.body.substitutionPolicyLabel).toBe('Allow generic / substitute');
    expect(created.body.attachmentImageUrl).toBeNull();

    // Minimal valid JPEG header bytes
    const fakeJpeg = Buffer.from([0xff, 0xd8, 0xff, 0xe0, 0x00, 0x10, 0x4a, 0x46, 0x49, 0x46, 0x00, 0x01]);
    const uploaded = await request(app)
      .post(`/api/v1/pabili/${created.body.id}/attachment`)
      .set('Authorization', `Bearer ${w.customer.token}`)
      .attach('image', fakeJpeg, 'reseta.jpg')
      .expect(200);

    expect(uploaded.body.attachmentImageUrl).toMatch(/^\/uploads\/pabili\/.*\.jpg$/);

    // Rider sees the category, substitution policy, and attached prescription photo
    const open = await as(w.rider1.token).get('/api/v1/pabili/open').expect(200);
    const job = open.body.items.find((p: { id: string }) => p.id === created.body.id);
    expect(job.category).toBe('PHARMACY');
    expect(job.substitutionPolicy).toBe('ALLOW_SUBSTITUTE');
    expect(job.attachmentImageUrl).toBe(uploaded.body.attachmentImageUrl);
  });

  it('lets a rider pass/release an order or Pabili back to another rider before pickup, but blocks after pickup', async () => {
    // 1. Regular order: ready -> rider1 claims -> rider1 passes -> returns to READY_FOR_PICKUP -> rider2 claims
    const order = await readyOrder(w);
    await as(w.rider1.token).post(`/api/v1/rider/deliveries/${order.id}/claim`, {}).expect(200);
    const rel = await as(w.rider1.token)
      .post(`/api/v1/rider/deliveries/${order.id}/release`, { reason: 'Long wait at store' })
      .expect(200);
    expect(rel.body.status).toBe('READY_FOR_PICKUP');

    // Rider 2 can now claim it and pick it up; once ON_THE_WAY, release is rejected
    await as(w.rider2.token).post(`/api/v1/rider/deliveries/${order.id}/claim`, {}).expect(200);
    await as(w.rider2.token).post(`/api/v1/rider/deliveries/${order.id}/pickup`, {}).expect(200);
    const blocked = await as(w.rider2.token)
      .post(`/api/v1/rider/deliveries/${order.id}/release`, { reason: 'Too late' })
      .expect(409);
    expect(blocked.body.error.code).toBe('CANNOT_RELEASE');

    // 2. Pabili: customer creates -> rider1 claims -> rider1 passes -> rider2 claims
    const pabili = await as(w.customer.token)
      .post('/api/v1/pabili', {
        storeName: 'Rose Pharmacy',
        itemsText: 'Biogesic 10 tabs',
        category: 'PHARMACY',
        estimatedBudgetCentavos: 15000,
        delivery: {
          serviceAreaId: w.areaId,
          addressLine: 'Purok 2, Poblacion',
          contactName: 'Juan Dela Cruz',
          contactPhone: '09201230001',
        },
      })
      .expect(201);
    await as(w.rider1.token).post(`/api/v1/pabili/${pabili.body.id}/claim`, {}).expect(200);
    const relPabili = await as(w.rider1.token)
      .post(`/api/v1/pabili/${pabili.body.id}/release`, { reason: 'Long pharmacy line' })
      .expect(200);
    expect(relPabili.body.status).toBe('PENDING_DISPATCH');

    const claimed2 = await as(w.rider2.token).post(`/api/v1/pabili/${pabili.body.id}/claim`, {}).expect(200);
    expect(claimed2.body.status).toBe('RIDER_ASSIGNED');
  });

  it('stores and returns pinned map coordinates (latitude/longitude) on orders and Pabili', async () => {
    const orderRes = await as(w.customer.token)
      .post('/api/v1/customer/orders', {
        ...checkoutBody(w, [{ productId: w.products.adobo, quantity: 2 }]),
        delivery: {
          serviceAreaId: w.areaId,
          addressLine: 'Purok 5, Mabini St',
          landmark: 'Blue gate',
          contactName: 'Juan Dela Cruz',
          contactPhone: '09201230001',
          latitude: 7.82661,
          longitude: 126.05312,
        },
      })
      .set('Idempotency-Key', crypto.randomUUID())
      .expect(201);
    expect(orderRes.body.delivery.latitude).toBeCloseTo(7.82661, 5);
    expect(orderRes.body.delivery.longitude).toBeCloseTo(126.05312, 5);

    const pabiliRes = await as(w.customer.token)
      .post('/api/v1/pabili', {
        storeName: 'Mercury Drug',
        itemsText: 'Biogesic 10 tabs',
        category: 'PHARMACY',
        estimatedBudgetCentavos: 15000,
        delivery: {
          serviceAreaId: w.areaId,
          addressLine: 'Purok 5, Mabini St',
          contactName: 'Juan Dela Cruz',
          contactPhone: '09201230001',
          latitude: 7.8271,
          longitude: 126.0542,
        },
      })
      .expect(201);
    expect(pabiliRes.body.delivery.latitude).toBeCloseTo(7.8271, 4);
    expect(pabiliRes.body.delivery.longitude).toBeCloseTo(126.0542, 4);
  });
});
