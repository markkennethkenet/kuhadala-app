-- Delivery map pin coordinates (latitude / longitude) for accurate drop-offs
-- across regular orders, Pabili requests, and saved customer profiles.

ALTER TABLE orders
  ADD COLUMN IF NOT EXISTS delivery_lat double precision CHECK (delivery_lat BETWEEN -90 AND 90),
  ADD COLUMN IF NOT EXISTS delivery_lng double precision CHECK (delivery_lng BETWEEN -180 AND 180);

ALTER TABLE pabili_orders
  ADD COLUMN IF NOT EXISTS delivery_lat double precision CHECK (delivery_lat BETWEEN -90 AND 90),
  ADD COLUMN IF NOT EXISTS delivery_lng double precision CHECK (delivery_lng BETWEEN -180 AND 180);

ALTER TABLE customer_profiles
  ADD COLUMN IF NOT EXISTS default_lat double precision CHECK (default_lat BETWEEN -90 AND 90),
  ADD COLUMN IF NOT EXISTS default_lng double precision CHECK (default_lng BETWEEN -180 AND 180);
