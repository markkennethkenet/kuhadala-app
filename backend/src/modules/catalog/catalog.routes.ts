import { Router } from 'express';
import { z } from 'zod';
import { env } from '../../config/env.js';
import { pool } from '../../db/pool.js';
import { authenticate } from '../../middleware/auth.js';
import { notFound } from '../../lib/errors.js';
import { parse, parseId, uuid } from '../../lib/validation.js';
import { computePabiliFeeCentavos, getSettings } from '../business/settings.js';

/** Public: deliverable barangays (needed on the checkout and profile screens). */
export const serviceAreaRouter = Router();

serviceAreaRouter.get('/', async (_req, res) => {
  const [settings, { rows }] = await Promise.all([
    getSettings(pool),
    pool.query<{
      id: string;
      barangay: string;
      municipality: string;
      province: string;
      delivery_fee_centavos: number;
      distance_km: string | number;
    }>(
      `SELECT id, barangay, municipality, province, delivery_fee_centavos, distance_km
         FROM service_areas
        WHERE is_active AND municipality = $1 AND province = $2
        ORDER BY barangay`,
      [env.serviceMunicipality, env.serviceProvince],
    ),
  ]);
  res.json({
    items: rows.map((r) => {
      const distanceKm = Number(r.distance_km);
      return {
        id: r.id,
        barangay: r.barangay,
        municipality: r.municipality,
        province: r.province,
        deliveryFeeCentavos: r.delivery_fee_centavos,
        distanceKm,
        pabiliFeeCentavos: computePabiliFeeCentavos(distanceKm, settings),
      };
    }),
  });
});

/** Store browsing for signed-in users. Only participating stores in the service area are visible. */
export const catalogRouter = Router();
catalogRouter.use(authenticate);

const VISIBLE_STORE = `s.is_participating AND u.is_active AND sa.is_active AND sa.municipality = $1 AND sa.province = $2`;

interface StoreRow {
  id: string;
  name: string;
  is_open: boolean;
  description: string | null;
  address_line: string | null;
  contact_phone: string | null;
  operating_hours: string | null;
  logo_url: string | null;
  barangay: string;
  product_count: number;
  min_order_centavos: number;
  rating_avg: string | null;
  rating_count: number;
}

const toStore = (r: StoreRow) => ({
  id: r.id,
  name: r.name,
  isOpen: r.is_open,
  description: r.description,
  addressLine: r.address_line,
  contactPhone: r.contact_phone,
  operatingHours: r.operating_hours,
  logoUrl: r.logo_url,
  barangay: r.barangay,
  productCount: r.product_count,
  minOrderCentavos: r.min_order_centavos,
  ratingAverage: r.rating_avg != null ? Number(r.rating_avg) : null,
  ratingCount: Number(r.rating_count ?? 0),
});

const STORE_SELECT = `
  SELECT s.id, s.name, s.is_open, sp.description, sp.address_line, sp.contact_phone, sp.operating_hours, sp.logo_url,
         sa.barangay,
         COALESCE(s.min_order_centavos, ps.default_min_order_centavos) AS min_order_centavos,
         (SELECT count(*) FROM products p WHERE p.store_id = s.id AND NOT p.is_archived AND p.is_available) AS product_count,
         (SELECT ROUND(AVG(sr.rating)::numeric, 1) FROM store_reviews sr WHERE sr.store_id = s.id) AS rating_avg,
         (SELECT count(*) FROM store_reviews sr WHERE sr.store_id = s.id) AS rating_count
    FROM stores s
    CROSS JOIN platform_settings ps
    JOIN users u ON u.id = s.owner_user_id
    JOIN service_areas sa ON sa.id = s.service_area_id
    LEFT JOIN store_profiles sp ON sp.store_id = s.id`;

const listQuery = z.object({ q: z.string().trim().max(60).optional() });

catalogRouter.get('/stores', async (req, res) => {
  const { q } = parse(listQuery, req.query);
  const params: unknown[] = [env.serviceMunicipality, env.serviceProvince];
  let search = '';
  if (q) {
    params.push(`%${q.replace(/[\\%_]/g, (c) => '\\' + c)}%`);
    search = ` AND s.name ILIKE $${params.length}`;
  }
  const { rows } = await pool.query<StoreRow>(
    `${STORE_SELECT} WHERE ${VISIBLE_STORE}${search} ORDER BY s.is_open DESC, s.name`,
    params,
  );
  res.json({ items: rows.map(toStore) });
});

async function findVisibleStore(storeId: string) {
  const { rows } = await pool.query<StoreRow>(`${STORE_SELECT} WHERE ${VISIBLE_STORE} AND s.id = $3`, [
    env.serviceMunicipality,
    env.serviceProvince,
    storeId,
  ]);
  const store = rows[0];
  if (!store) throw notFound('Store not found');
  return store;
}

catalogRouter.get('/stores/:storeId', async (req, res) => {
  const storeId = parseId(req.params.storeId, 'Store');
  const store = await findVisibleStore(storeId);
  const categories = await pool.query<{ id: string; name: string; product_count: number }>(
    `SELECT c.id, c.name,
            (SELECT count(*) FROM products p WHERE p.category_id = c.id AND NOT p.is_archived) AS product_count
       FROM product_categories c
      WHERE c.store_id = $1
      ORDER BY c.sort_order, c.name`,
    [storeId],
  );
  res.json({
    ...toStore(store),
    categories: categories.rows
      .filter((c) => c.product_count > 0)
      .map((c) => ({ id: c.id, name: c.name, productCount: c.product_count })),
  });
});

const productQuery = z.object({ categoryId: uuid.optional() });

catalogRouter.get('/stores/:storeId/products', async (req, res) => {
  const storeId = parseId(req.params.storeId, 'Store');
  const { categoryId } = parse(productQuery, req.query);
  await findVisibleStore(storeId);

  const params: unknown[] = [storeId];
  let categoryFilter = '';
  if (categoryId) {
    params.push(categoryId);
    categoryFilter = ' AND p.category_id = $2';
  }
  const { rows } = await pool.query<{
    id: string;
    name: string;
    description: string | null;
    price_centavos: number;
    image_url: string | null;
    is_available: boolean;
    stock_quantity: number | null;
    category_id: string | null;
    category_name: string | null;
  }>(
    `SELECT p.id, p.name, p.description, p.price_centavos, p.image_url, p.is_available, p.stock_quantity,
            p.category_id, c.name AS category_name
       FROM products p
       LEFT JOIN product_categories c ON c.id = p.category_id
      WHERE p.store_id = $1 AND NOT p.is_archived${categoryFilter}
      ORDER BY c.sort_order NULLS LAST, c.name NULLS LAST, p.name`,
    params,
  );
  res.json({
    items: rows.map((p) => ({
      id: p.id,
      name: p.name,
      description: p.description,
      priceCentavos: p.price_centavos,
      imageUrl: p.image_url,
      // maxQuantity caps the cart stepper; checkout re-validates stock under a row lock anyway.
      isAvailable: p.is_available && (p.stock_quantity === null || p.stock_quantity > 0),
      maxQuantity: p.stock_quantity === null ? 99 : Math.min(99, p.stock_quantity),
      categoryId: p.category_id,
      categoryName: p.category_name,
    })),
  });
});
