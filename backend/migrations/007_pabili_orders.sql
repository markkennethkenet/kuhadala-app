-- Pabili (Buy-for-Me / custom orders from any unpartnered store in Monkayo).

ALTER TABLE platform_settings
  ADD COLUMN pabili_service_fee_centavos  integer NOT NULL DEFAULT 4500 CHECK (pabili_service_fee_centavos BETWEEN 0 AND 100000),
  ADD COLUMN pabili_platform_cut_centavos integer NOT NULL DEFAULT 1000 CHECK (pabili_platform_cut_centavos BETWEEN 0 AND 100000);

CREATE SEQUENCE pabili_number_seq START 1001;

CREATE TABLE pabili_orders (
  id                        uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  request_number            text NOT NULL UNIQUE DEFAULT ('PBL-' || lpad(nextval('pabili_number_seq')::text, 6, '0')),
  customer_id               uuid NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
  service_area_id           uuid NOT NULL REFERENCES service_areas (id) ON DELETE RESTRICT,
  store_name                text NOT NULL CHECK (length(btrim(store_name)) BETWEEN 2 AND 120),
  store_location            text CHECK (length(store_location) <= 200),
  items_text                text NOT NULL CHECK (length(btrim(items_text)) BETWEEN 3 AND 1000),
  estimated_budget_centavos integer NOT NULL CHECK (estimated_budget_centavos BETWEEN 1000 AND 200000),
  actual_items_centavos     integer CHECK (actual_items_centavos BETWEEN 0 AND 300000),
  service_fee_centavos      integer NOT NULL CHECK (service_fee_centavos >= 0),
  platform_fee_centavos     integer NOT NULL CHECK (platform_fee_centavos >= 0),
  rider_earning_centavos    integer NOT NULL CHECK (rider_earning_centavos >= 0),
  delivery_address_line     text NOT NULL CHECK (length(btrim(delivery_address_line)) BETWEEN 1 AND 255),
  delivery_landmark         text CHECK (length(delivery_landmark) <= 255),
  contact_name              text NOT NULL CHECK (length(btrim(contact_name)) BETWEEN 1 AND 120),
  contact_phone             text NOT NULL CHECK (contact_phone ~ '^09[0-9]{9}$'),
  status                    text NOT NULL DEFAULT 'PENDING_DISPATCH'
                            CHECK (status IN ('PENDING_DISPATCH', 'RIDER_ASSIGNED', 'BUYING', 'ON_THE_WAY', 'DELIVERED', 'CANCELLED', 'FAILED_DELIVERY')),
  rider_id                  uuid REFERENCES rider_profiles (user_id) ON DELETE RESTRICT,
  assigned_by               uuid REFERENCES users (id) ON DELETE SET NULL,
  rider_note                text CHECK (length(rider_note) <= 500),
  cancel_reason             text CHECK (length(cancel_reason) <= 300),
  failure_reason            text CHECK (length(failure_reason) <= 300),
  assigned_at               timestamptz,
  bought_at                 timestamptz,
  delivered_at              timestamptz,
  cancelled_at              timestamptz,
  failed_at                 timestamptz,
  created_at                timestamptz NOT NULL DEFAULT now(),
  updated_at                timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT pabili_fee_split CHECK (platform_fee_centavos + rider_earning_centavos = service_fee_centavos)
);

CREATE INDEX pabili_orders_customer_idx ON pabili_orders (customer_id, created_at DESC);
CREATE INDEX pabili_orders_rider_idx ON pabili_orders (rider_id, status, created_at DESC);
CREATE INDEX pabili_orders_status_idx ON pabili_orders (status, created_at DESC);
CREATE TRIGGER pabili_orders_updated_at BEFORE UPDATE ON pabili_orders FOR EACH ROW EXECUTE FUNCTION set_updated_at();
