-- Kuhadala initial schema
-- Money is stored as integer centavos. All timestamps are timestamptz (UTC in storage).

CREATE EXTENSION IF NOT EXISTS citext;

CREATE TYPE user_role AS ENUM ('CUSTOMER', 'STORE', 'RIDER', 'DISPATCHER');

CREATE TYPE order_status AS ENUM (
  'PENDING_STORE_CONFIRMATION',
  'PREPARING',
  'READY_FOR_PICKUP',
  'RIDER_ASSIGNED',
  'ON_THE_WAY',
  'DELIVERED',
  'DECLINED_BY_STORE'
);

CREATE TYPE payment_method AS ENUM ('COD');
CREATE TYPE payment_status AS ENUM ('PENDING', 'COLLECTED', 'VOIDED');
CREATE TYPE rider_availability AS ENUM ('AVAILABLE', 'OFF_DUTY');
CREATE TYPE assignment_status AS ENUM ('ASSIGNED', 'ACKNOWLEDGED', 'COMPLETED', 'CANCELLED');

CREATE FUNCTION set_updated_at() RETURNS trigger AS $$
BEGIN
  NEW.updated_at := now();
  RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- ---------------------------------------------------------------------------
-- Service areas (barangays the pilot delivers to)
-- ---------------------------------------------------------------------------
CREATE TABLE service_areas (
  id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  barangay              text NOT NULL CHECK (length(btrim(barangay)) BETWEEN 1 AND 100),
  municipality          text NOT NULL CHECK (length(btrim(municipality)) BETWEEN 1 AND 100),
  province              text NOT NULL CHECK (length(btrim(province)) BETWEEN 1 AND 100),
  delivery_fee_centavos integer NOT NULL CHECK (delivery_fee_centavos BETWEEN 0 AND 100000),
  is_active             boolean NOT NULL DEFAULT true,
  created_at            timestamptz NOT NULL DEFAULT now(),
  UNIQUE (barangay, municipality, province)
);

-- ---------------------------------------------------------------------------
-- Users and authentication
-- ---------------------------------------------------------------------------
CREATE TABLE users (
  id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  email         citext NOT NULL UNIQUE CHECK (length(email) BETWEEN 3 AND 254),
  password_hash text NOT NULL,
  full_name     text NOT NULL CHECK (length(btrim(full_name)) BETWEEN 1 AND 120),
  phone         text CHECK (phone ~ '^09[0-9]{9}$'),
  role          user_role NOT NULL,
  is_active     boolean NOT NULL DEFAULT true,
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX users_active_role_idx ON users (role) WHERE is_active;
CREATE TRIGGER users_updated_at BEFORE UPDATE ON users FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE refresh_tokens (
  id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id     uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  token_hash  text NOT NULL UNIQUE,
  expires_at  timestamptz NOT NULL,
  revoked_at  timestamptz,
  replaced_by uuid REFERENCES refresh_tokens (id) ON DELETE SET NULL,
  created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);

CREATE TABLE customer_profiles (
  user_id                 uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
  default_service_area_id uuid REFERENCES service_areas (id) ON DELETE SET NULL,
  default_address_line    text CHECK (length(default_address_line) <= 255),
  default_landmark        text CHECK (length(default_landmark) <= 255),
  updated_at              timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER customer_profiles_updated_at BEFORE UPDATE ON customer_profiles FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Stores and catalog
-- ---------------------------------------------------------------------------
CREATE TABLE stores (
  id               uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  owner_user_id    uuid NOT NULL UNIQUE REFERENCES users (id) ON DELETE RESTRICT,
  service_area_id  uuid NOT NULL REFERENCES service_areas (id) ON DELETE RESTRICT,
  name             text NOT NULL CHECK (length(btrim(name)) BETWEEN 1 AND 120),
  -- Eligibility to take orders in the pilot (controlled by operators, not the store).
  is_participating boolean NOT NULL DEFAULT true,
  -- Operating status (controlled by the store).
  is_open          boolean NOT NULL DEFAULT false,
  created_at       timestamptz NOT NULL DEFAULT now(),
  updated_at       timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX stores_participating_idx ON stores (service_area_id) WHERE is_participating;
CREATE TRIGGER stores_updated_at BEFORE UPDATE ON stores FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE store_profiles (
  store_id        uuid PRIMARY KEY REFERENCES stores (id) ON DELETE CASCADE,
  description     text CHECK (length(description) <= 1000),
  address_line    text NOT NULL CHECK (length(btrim(address_line)) BETWEEN 1 AND 255),
  contact_phone   text CHECK (contact_phone ~ '^09[0-9]{9}$'),
  operating_hours text CHECK (length(operating_hours) <= 200),
  logo_url        text CHECK (length(logo_url) <= 500),
  updated_at      timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER store_profiles_updated_at BEFORE UPDATE ON store_profiles FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE product_categories (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  store_id   uuid NOT NULL REFERENCES stores (id) ON DELETE CASCADE,
  name       text NOT NULL CHECK (length(btrim(name)) BETWEEN 1 AND 60),
  sort_order integer NOT NULL DEFAULT 0 CHECK (sort_order BETWEEN 0 AND 9999),
  created_at timestamptz NOT NULL DEFAULT now(),
  -- Target of the composite foreign key on products, so a product can only use its own store's categories.
  UNIQUE (id, store_id)
);
CREATE UNIQUE INDEX product_categories_store_name_uq ON product_categories (store_id, lower(name));

CREATE TABLE products (
  id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  store_id       uuid NOT NULL REFERENCES stores (id) ON DELETE RESTRICT,
  category_id    uuid,
  name           text NOT NULL CHECK (length(btrim(name)) BETWEEN 1 AND 120),
  description    text CHECK (length(description) <= 1000),
  price_centavos integer NOT NULL CHECK (price_centavos BETWEEN 1 AND 10000000),
  image_url      text CHECK (length(image_url) <= 500),
  is_available   boolean NOT NULL DEFAULT true,
  -- NULL means stock is not tracked for this product.
  stock_quantity integer CHECK (stock_quantity BETWEEN 0 AND 100000),
  -- "Removed" products are archived, never deleted, so past orders keep their references.
  is_archived    boolean NOT NULL DEFAULT false,
  created_at     timestamptz NOT NULL DEFAULT now(),
  updated_at     timestamptz NOT NULL DEFAULT now(),
  FOREIGN KEY (category_id, store_id) REFERENCES product_categories (id, store_id) ON DELETE SET NULL (category_id)
);
CREATE INDEX products_store_idx ON products (store_id) WHERE NOT is_archived;
CREATE INDEX products_category_idx ON products (category_id);
CREATE TRIGGER products_updated_at BEFORE UPDATE ON products FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Riders
-- ---------------------------------------------------------------------------
CREATE TABLE rider_profiles (
  user_id                 uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
  vehicle_type            text NOT NULL CHECK (length(btrim(vehicle_type)) BETWEEN 1 AND 40),
  plate_number            text CHECK (length(plate_number) <= 20),
  availability            rider_availability NOT NULL DEFAULT 'OFF_DUTY',
  availability_updated_at timestamptz NOT NULL DEFAULT now(),
  updated_at              timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER rider_profiles_updated_at BEFORE UPDATE ON rider_profiles FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- Orders
-- ---------------------------------------------------------------------------
CREATE SEQUENCE order_number_seq START 1001;

CREATE TABLE orders (
  id                    uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  order_number          text NOT NULL UNIQUE DEFAULT ('KHD-' || lpad(nextval('order_number_seq')::text, 6, '0')),
  customer_id           uuid NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
  store_id              uuid NOT NULL REFERENCES stores (id) ON DELETE RESTRICT,
  service_area_id       uuid NOT NULL REFERENCES service_areas (id) ON DELETE RESTRICT,
  status                order_status NOT NULL DEFAULT 'PENDING_STORE_CONFIRMATION',
  delivery_address_line text NOT NULL CHECK (length(btrim(delivery_address_line)) BETWEEN 1 AND 255),
  delivery_landmark     text CHECK (length(delivery_landmark) <= 255),
  delivery_instructions text CHECK (length(delivery_instructions) <= 500),
  contact_name          text NOT NULL CHECK (length(btrim(contact_name)) BETWEEN 1 AND 120),
  contact_phone         text NOT NULL CHECK (contact_phone ~ '^09[0-9]{9}$'),
  subtotal_centavos     integer NOT NULL CHECK (subtotal_centavos > 0),
  delivery_fee_centavos integer NOT NULL CHECK (delivery_fee_centavos >= 0),
  total_centavos        integer NOT NULL,
  payment_method        payment_method NOT NULL DEFAULT 'COD',
  idempotency_key       uuid NOT NULL,
  decline_reason        text CHECK (length(decline_reason) <= 300),
  accepted_at           timestamptz,
  ready_at              timestamptz,
  delivered_at          timestamptz,
  declined_at           timestamptz,
  created_at            timestamptz NOT NULL DEFAULT now(),
  updated_at            timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT orders_total_matches CHECK (total_centavos = subtotal_centavos + delivery_fee_centavos),
  CONSTRAINT orders_decline_has_reason CHECK (status <> 'DECLINED_BY_STORE' OR decline_reason IS NOT NULL),
  CONSTRAINT orders_idempotency_uq UNIQUE (customer_id, idempotency_key)
);
CREATE INDEX orders_customer_idx ON orders (customer_id, created_at DESC);
CREATE INDEX orders_store_status_idx ON orders (store_id, status, created_at DESC);
CREATE INDEX orders_status_idx ON orders (status, created_at DESC);
CREATE TRIGGER orders_updated_at BEFORE UPDATE ON orders FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE order_items (
  id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  order_id            uuid NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
  product_id          uuid NOT NULL REFERENCES products (id) ON DELETE RESTRICT,
  -- Snapshots: what the customer saw and paid at checkout, unaffected by later edits.
  product_name        text NOT NULL,
  unit_price_centavos integer NOT NULL CHECK (unit_price_centavos > 0),
  quantity            integer NOT NULL CHECK (quantity BETWEEN 1 AND 99),
  line_total_centavos integer NOT NULL,
  CONSTRAINT order_items_line_total CHECK (line_total_centavos = unit_price_centavos * quantity),
  UNIQUE (order_id, product_id)
);
CREATE INDEX order_items_product_idx ON order_items (product_id);

CREATE TABLE order_status_history (
  id              bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  order_id        uuid NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
  from_status     order_status,
  to_status       order_status NOT NULL,
  changed_by      uuid NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
  changed_by_role user_role NOT NULL,
  note            text CHECK (length(note) <= 500),
  created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX order_status_history_order_idx ON order_status_history (order_id, created_at);

CREATE TABLE rider_assignments (
  id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  order_id        uuid NOT NULL REFERENCES orders (id) ON DELETE RESTRICT,
  rider_id        uuid NOT NULL REFERENCES rider_profiles (user_id) ON DELETE RESTRICT,
  assigned_by     uuid NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
  status          assignment_status NOT NULL DEFAULT 'ASSIGNED',
  assigned_at     timestamptz NOT NULL DEFAULT now(),
  acknowledged_at timestamptz,
  completed_at    timestamptz,
  cancelled_at    timestamptz
);
-- An order has at most one active assignment, and a rider has at most one active delivery.
-- These are the database-level guard against concurrent/conflicting assignments.
CREATE UNIQUE INDEX rider_assignments_active_order_uq ON rider_assignments (order_id) WHERE status IN ('ASSIGNED', 'ACKNOWLEDGED');
CREATE UNIQUE INDEX rider_assignments_active_rider_uq ON rider_assignments (rider_id) WHERE status IN ('ASSIGNED', 'ACKNOWLEDGED');
CREATE INDEX rider_assignments_rider_idx ON rider_assignments (rider_id, assigned_at DESC);
CREATE INDEX rider_assignments_order_idx ON rider_assignments (order_id, assigned_at DESC);

CREATE TABLE delivery_records (
  order_id      uuid PRIMARY KEY REFERENCES orders (id) ON DELETE RESTRICT,
  rider_id      uuid NOT NULL REFERENCES rider_profiles (user_id) ON DELETE RESTRICT,
  picked_up_at  timestamptz,
  delivered_at  timestamptz,
  delivery_note text CHECK (length(delivery_note) <= 500),
  created_at    timestamptz NOT NULL DEFAULT now(),
  updated_at    timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX delivery_records_rider_idx ON delivery_records (rider_id, delivered_at DESC);
CREATE TRIGGER delivery_records_updated_at BEFORE UPDATE ON delivery_records FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE payments (
  id                        uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  order_id                  uuid NOT NULL UNIQUE REFERENCES orders (id) ON DELETE RESTRICT,
  method                    payment_method NOT NULL,
  amount_centavos           integer NOT NULL CHECK (amount_centavos > 0),
  status                    payment_status NOT NULL DEFAULT 'PENDING',
  collected_by              uuid REFERENCES users (id) ON DELETE RESTRICT,
  collected_at              timestamptz,
  collected_amount_centavos integer CHECK (collected_amount_centavos > 0),
  created_at                timestamptz NOT NULL DEFAULT now(),
  updated_at                timestamptz NOT NULL DEFAULT now(),
  CONSTRAINT payments_collected_fields CHECK (
    (status = 'COLLECTED') = (collected_by IS NOT NULL AND collected_at IS NOT NULL AND collected_amount_centavos IS NOT NULL)
  )
);
CREATE INDEX payments_status_idx ON payments (status);
CREATE TRIGGER payments_updated_at BEFORE UPDATE ON payments FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- ---------------------------------------------------------------------------
-- In-app notifications (polled by the Android app)
-- ---------------------------------------------------------------------------
CREATE TABLE notifications (
  id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id    uuid NOT NULL REFERENCES users (id) ON DELETE CASCADE,
  order_id   uuid REFERENCES orders (id) ON DELETE CASCADE,
  type       text NOT NULL CHECK (length(type) <= 40),
  title      text NOT NULL CHECK (length(title) <= 120),
  body       text NOT NULL CHECK (length(body) <= 500),
  read_at    timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX notifications_user_idx ON notifications (user_id, created_at DESC);
CREATE INDEX notifications_unread_idx ON notifications (user_id) WHERE read_at IS NULL;
