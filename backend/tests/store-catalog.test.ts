import fs from 'node:fs';
import path from 'node:path';
import { afterAll, beforeEach, describe, expect, it } from 'vitest';
import { env } from '../src/config/env.js';
import { pool } from '../src/db/pool.js';
import { type World, as, buildWorld } from './helpers.js';

let w: World;
beforeEach(async () => {
  w = await buildWorld();
});
afterAll(async () => {
  fs.rmSync(env.uploadDir, { recursive: true, force: true });
  await pool.end();
});

// Smallest valid PNG (1x1 transparent pixel).
const PNG = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=',
  'base64',
);

describe('store product management', () => {
  it('creates, updates and archives products', async () => {
    const cat = await as(w.store.token).post('/api/v1/store/categories', { name: 'Desserts' }).expect(201);
    const created = await as(w.store.token)
      .post('/api/v1/store/products', {
        name: 'Leche Flan',
        description: 'Caramel custard',
        priceCentavos: 6000,
        categoryId: cat.body.id,
        stockQuantity: 10,
      })
      .expect(201);
    expect(created.body).toMatchObject({ name: 'Leche Flan', priceCentavos: 6000, categoryName: 'Desserts', stockQuantity: 10, isAvailable: true });

    const updated = await as(w.store.token)
      .patch(`/api/v1/store/products/${created.body.id}`, { priceCentavos: 6500, isAvailable: false, stockQuantity: null })
      .expect(200);
    expect(updated.body).toMatchObject({ priceCentavos: 6500, isAvailable: false, stockQuantity: null, description: 'Caramel custard' });

    await as(w.store.token).delete(`/api/v1/store/products/${created.body.id}`).expect(204);
    const list = await as(w.store.token).get('/api/v1/store/products').expect(200);
    expect(list.body.items.map((p: { id: string }) => p.id)).not.toContain(created.body.id);
    // Archived, not deleted.
    const row = await pool.query('SELECT is_archived FROM products WHERE id = $1', [created.body.id]);
    expect(row.rows[0].is_archived).toBe(true);
  });

  it('rejects invalid prices', async () => {
    await as(w.store.token).post('/api/v1/store/products', { name: 'Free', priceCentavos: 0 }).expect(400);
    await as(w.store.token).post('/api/v1/store/products', { name: 'Fraction', priceCentavos: 12.5 }).expect(400);
    await as(w.store.token).post('/api/v1/store/products', { name: 'Text', priceCentavos: '100' }).expect(400);
  });

  it('prevents duplicate category names in one store', async () => {
    await as(w.store.token).post('/api/v1/store/categories', { name: 'Drinks' }).expect(201);
    const dup = await as(w.store.token).post('/api/v1/store/categories', { name: 'drinks' }).expect(409);
    expect(dup.body.error.code).toBe('CATEGORY_EXISTS');
    await as(w.otherStore.token).post('/api/v1/store/categories', { name: 'Drinks' }).expect(201);
  });

  it('uploads a product image and rejects non-images', async () => {
    const res = await as(w.store.token)
      .upload(`/api/v1/store/products/${w.products.adobo}/image`)
      .attach('image', PNG, { filename: 'adobo.png', contentType: 'image/png' })
      .expect(200);
    expect(res.body.imageUrl).toMatch(/^\/uploads\/products\/[0-9a-f-]+\.png$/);
    expect(fs.existsSync(path.join(env.uploadDir, res.body.imageUrl.replace('/uploads/', '')))).toBe(true);

    const fake = await as(w.store.token)
      .upload(`/api/v1/store/products/${w.products.adobo}/image`)
      .attach('image', Buffer.from('<script>alert(1)</script>'), { filename: 'evil.png', contentType: 'image/png' })
      .expect(400);
    expect(fake.body.error.code).toBe('UNSUPPORTED_IMAGE');

    const tooBig = await as(w.store.token)
      .upload(`/api/v1/store/products/${w.products.adobo}/image`)
      .attach('image', Buffer.concat([PNG, Buffer.alloc(env.maxUploadBytes)]), { filename: 'big.png', contentType: 'image/png' })
      .expect(413);
    expect(tooBig.body.error.code).toBe('FILE_TOO_LARGE');
  });

  it('updates the store profile and operating status', async () => {
    const res = await as(w.store.token)
      .patch('/api/v1/store/me', { isOpen: false, operatingHours: '8 AM – 5 PM', contactPhone: '09171112222' })
      .expect(200);
    expect(res.body).toMatchObject({ isOpen: false, operatingHours: '8 AM – 5 PM', contactPhone: '09171112222' });
    // Stores cannot make themselves participating; that field is ignored.
    await pool.query('UPDATE stores SET is_participating = false WHERE id = $1', [w.store.storeId]);
    const sneaky = await as(w.store.token).patch('/api/v1/store/me', { isParticipating: true } as object).expect(200);
    expect(sneaky.body.isParticipating).toBe(false);
  });
});

describe('customer catalog', () => {
  it('lists participating stores with operating status', async () => {
    const res = await as(w.customer.token).get('/api/v1/catalog/stores').expect(200);
    const names = res.body.items.map((s: { name: string; isOpen: boolean }) => [s.name, s.isOpen]);
    expect(names).toEqual([
      ['Other Store', true],
      ['Test Carinderia', true],
      ['Closed Store', false],
    ]);
  });

  it('shows products with availability but hides archived ones', async () => {
    await as(w.store.token).delete(`/api/v1/store/products/${w.products.rice}`).expect(204);
    const res = await as(w.customer.token).get(`/api/v1/catalog/stores/${w.store.storeId}/products`).expect(200);
    const byName = Object.fromEntries(res.body.items.map((p: { name: string }) => [p.name, p]));
    expect(Object.keys(byName).sort()).toEqual(['Cake', 'Chicken Adobo', 'Sold Out Dish']);
    expect(byName['Sold Out Dish'].isAvailable).toBe(false);
    expect(byName['Cake']).toMatchObject({ isAvailable: true, maxQuantity: 2 });
    expect(byName['Chicken Adobo'].priceCentavos).toBe(8500);
  });

  it('returns 404 for stores outside the program', async () => {
    await pool.query('UPDATE stores SET is_participating = false WHERE id = $1', [w.otherStore.storeId]);
    await as(w.customer.token).get(`/api/v1/catalog/stores/${w.otherStore.storeId}`).expect(404);
  });
});
