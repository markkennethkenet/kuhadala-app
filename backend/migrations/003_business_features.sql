-- Business features: admin role, platform settings, commission and minimum order,
-- customer cancellation and failed deliveries, partner applications and rider cash remittances.

-- ---------------------------------------------------------------------------
-- Platform settings (a single row)
-- ---------------------------------------------------------------------------
CREATE TABLE platform_settings (
  id                                boolean PRIMARY KEY DEFAULT true CHECK (id),
  -- Commission on the food subtotal, in basis points (1000 = 10%).
  default_commission_bps            integer NOT NULL DEFAULT 1000 CHECK (default_commission_bps BETWEEN 0 AND 5000),
  -- Minimum food subtotal per order. 0 turns the minimum off.
  default_min_order_centavos        integer NOT NULL DEFAULT 10000 CHECK (default_min_order_centavos BETWEEN 0 AND 1000000),
  -- Part of each delivery fee kept by Kuhadala; the rest is the rider's earning.
  platform_delivery_cut_centavos    integer NOT NULL DEFAULT 500 CHECK (platform_delivery_cut_centavos BETWEEN 0 AND 100000),
  -- Order total limit for customers with fewer than new_customer_delivered_threshold delivered orders. 0 = no limit.
  new_customer_order_limit_centavos integer NOT NULL DEFAULT 50000 CHECK (new_customer_order_limit_centavos BETWEEN 0 AND 10000000),
  new_customer_delivered_threshold  integer NOT NULL DEFAULT 2 CHECK (new_customer_delivered_threshold BETWEEN 0 AND 100),
  -- Failed COD deliveries (since the last reset) that block a customer from ordering. 0 = never block.
  max_failed_deliveries             integer NOT NULL DEFAULT 2 CHECK (max_failed_deliveries BETWEEN 0 AND 100),
  -- When true, Kuhadala still pays the rider's delivery earning for a failed delivery.
  platform_covers_failed_delivery   boolean NOT NULL DEFAULT true,
  updated_at                        timestamptz NOT NULL DEFAULT now(),
  updated_by                        uuid REFERENCES users (id) ON DELETE SET NULL
);
INSERT INTO platform_settings DEFAULT VALUES;
CREATE TRIGGER platform_settings_updated_at BEFORE UPDATE ON platform_settings FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Stores: partnership terms (NULL = use the platform default)
-- ---------------------------------------------------------------------------
ALTER TABLE stores
  ADD COLUMN commission_bps        integer CHECK (commission_bps BETWEEN 0 AND 5000),
  ADD COLUMN min_order_centavos    integer CHECK (min_order_centavos BETWEEN 0 AND 1000000),
  -- Launch promo: no commission on orders placed up to and including this date (Asia/Manila).
  ADD COLUMN commission_free_until date,
  ADD COLUMN partner_since         date NOT NULL DEFAULT current_date,
  ADD COLUMN suspended_reason      text CHECK (length(suspended_reason) <= 300);

-- ---------------------------------------------------------------------------
-- Orders: money split, cancellation and failed delivery
-- ---------------------------------------------------------------------------
ALTER TABLE orders
  ADD COLUMN commission_bps         integer NOT NULL DEFAULT 0 CHECK (commission_bps BETWEEN 0 AND 5000),
  ADD COLUMN commission_centavos    integer NOT NULL DEFAULT 0,
  ADD COLUMN platform_fee_centavos  integer NOT NULL DEFAULT 0 CHECK (platform_fee_centavos >= 0),
  ADD COLUMN rider_earning_centavos integer NOT NULL DEFAULT 0 CHECK (rider_earning_centavos >= 0),
  ADD COLUMN cancelled_at           timestamptz,
  ADD COLUMN cancel_reason          text CHECK (length(cancel_reason) <= 300),
  ADD COLUMN failed_at              timestamptz,
  ADD COLUMN failure_reason         text CHECK (length(failure_reason) <= 300),
  -- Set on a failed delivery when Kuhadala pays the rider's earning anyway.
  ADD COLUMN failure_compensated    boolean NOT NULL DEFAULT false;

-- Orders placed before this migration: the whole delivery fee went to the rider, no commission.
UPDATE orders SET rider_earning_centavos = delivery_fee_centavos;

ALTER TABLE orders
  ADD CONSTRAINT orders_commission_range CHECK (commission_centavos BETWEEN 0 AND subtotal_centavos),
  ADD CONSTRAINT orders_delivery_split CHECK (platform_fee_centavos + rider_earning_centavos = delivery_fee_centavos),
  ADD CONSTRAINT orders_cancel_has_reason CHECK (status <> 'CANCELLED' OR cancel_reason IS NOT NULL),
  ADD CONSTRAINT orders_failure_has_reason CHECK (status <> 'FAILED_DELIVERY' OR failure_reason IS NOT NULL);

CREATE INDEX orders_customer_failed_idx ON orders (customer_id, failed_at) WHERE status = 'FAILED_DELIVERY';

ALTER TABLE delivery_records
  ADD COLUMN failed_at      timestamptz,
  ADD COLUMN failure_reason text CHECK (length(failure_reason) <= 300),
  ADD COLUMN call_attempts  integer CHECK (call_attempts BETWEEN 0 AND 20);

-- Failed deliveries before this timestamp no longer count against the customer.
ALTER TABLE customer_profiles ADD COLUMN strikes_cleared_at timestamptz;

-- ---------------------------------------------------------------------------
-- "Become a partner" applications
-- ---------------------------------------------------------------------------
CREATE TABLE partner_applications (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  store_name      text NOT NULL CHECK (length(btrim(store_name)) BETWEEN 1 AND 120),
  owner_name      text NOT NULL CHECK (length(btrim(owner_name)) BETWEEN 1 AND 120),
  email           citext NOT NULL CHECK (length(email) BETWEEN 3 AND 254),
  phone           text NOT NULL CHECK (phone ~ '^09[0-9]{9}$'),
  service_area_id uuid REFERENCES service_areas (id) ON DELETE SET NULL,
  address_line    text NOT NULL CHECK (length(btrim(address_line)) BETWEEN 1 AND 255),
  description     text CHECK (length(description) <= 1000),
  message         text CHECK (length(message) <= 1000),
  status          text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
  review_note     text CHECK (length(review_note) <= 500),
  reviewed_by     uuid REFERENCES users (id) ON DELETE SET NULL,
  reviewed_at     timestamptz,
  store_id        uuid REFERENCES stores (id) ON DELETE SET NULL,
  created_at      timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT partner_applications_reviewed CHECK ((status = 'PENDING') = (reviewed_at IS NULL))
);
-- One open application per email.
CREATE UNIQUE INDEX partner_applications_pending_email_uq ON partner_applications (email) WHERE status = 'PENDING';
CREATE INDEX partner_applications_status_idx ON partner_applications (status, created_at DESC);

-- ---------------------------------------------------------------------------
-- Rider cash ledger
--   REMITTANCE: the rider hands Kuhadala its share of collected cash.
--   PAYOUT:     Kuhadala pays the rider (e.g. earnings for failed deliveries).
-- ---------------------------------------------------------------------------
CREATE TABLE rider_cash_movements (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  rider_id        uuid NOT NULL REFERENCES rider_profiles (user_id) ON DELETE RESTRICT,
  kind            text NOT NULL CHECK (kind IN ('REMITTANCE', 'PAYOUT')),
  amount_centavos integer NOT NULL CHECK (amount_centavos BETWEEN 1 AND 10000000),
  note            text CHECK (length(note) <= 300),
  recorded_by     uuid NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
  created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX rider_cash_movements_rider_idx ON rider_cash_movements (rider_id, created_at DESC);
