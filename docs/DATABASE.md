# Database

PostgreSQL 17 or newer (developed on 18.4). The schema is in
[`backend/migrations/001_initial_schema.sql`](../backend/migrations/001_initial_schema.sql).
Migrations are plain SQL files applied in name order by `npm run db:migrate`. Each one runs in
a transaction, is recorded in `schema_migrations`, and is protected by an advisory lock so two
API instances starting together can't both run it.

Conventions:

- Primary keys are `uuid` (`gen_random_uuid()`), except `order_status_history`, which uses an identity `bigint`.
- All money is `integer` centavos, with `CHECK` constraints on ranges and arithmetic.
- Timestamps are `timestamptz`. `updated_at` is maintained by a trigger.
- Emails are `citext`, so uniqueness ignores case.
- Philippine mobile numbers are stored normalized as `09XXXXXXXXX` (the API accepts `+63…` and spaces).
- Records referenced by orders are never hard-deleted (`ON DELETE RESTRICT`). Products are archived instead.

## Relationships

```mermaid
erDiagram
  service_areas ||--o{ stores : "located in"
  service_areas ||--o{ orders : "delivered to"
  users ||--o| customer_profiles : has
  users ||--o| stores : owns
  users ||--o| rider_profiles : has
  users ||--o{ refresh_tokens : has
  users ||--o{ notifications : receives
  stores ||--|| store_profiles : has
  stores ||--o{ product_categories : has
  stores ||--o{ products : sells
  product_categories |o--o{ products : groups
  users ||--o{ orders : "places (customer)"
  stores ||--o{ orders : receives
  orders ||--|{ order_items : contains
  products ||--o{ order_items : "ordered as"
  orders ||--o{ order_status_history : "changes"
  orders ||--o{ rider_assignments : "assigned via"
  rider_profiles ||--o{ rider_assignments : "works"
  orders ||--o| delivery_records : "delivered as"
  orders ||--|| payments : "paid by"
```

## Enums

| Type | Values |
|---|---|
| `user_role` | `CUSTOMER`, `STORE`, `RIDER`, `DISPATCHER` |
| `order_status` | `PENDING_STORE_CONFIRMATION`, `PREPARING`, `READY_FOR_PICKUP`, `RIDER_ASSIGNED`, `ON_THE_WAY`, `DELIVERED`, `DECLINED_BY_STORE` |
| `payment_method` | `COD` |
| `payment_status` | `PENDING`, `COLLECTED`, `VOIDED` |
| `rider_availability` | `AVAILABLE`, `OFF_DUTY` |
| `assignment_status` | `ASSIGNED`, `ACKNOWLEDGED`, `COMPLETED`, `CANCELLED` |

## Tables

### Areas and accounts

| Table | Purpose | Notable constraints |
|---|---|---|
| `service_areas` | Deliverable barangays and their delivery fee | `UNIQUE (barangay, municipality, province)`; fee 0–₱1,000. Checkout also requires the configured municipality and province (`SERVICE_MUNICIPALITY`, `SERVICE_PROVINCE`) and `is_active`. |
| `users` | Every account, with exactly one role | `email` unique (case-insensitive); phone format check; `is_active` for deactivation |
| `refresh_tokens` | Hashed refresh tokens | `token_hash` unique; `replaced_by` chains rotations for reuse detection; cascade on user delete |
| `customer_profiles` | Default delivery address | 1:1 with a customer user |

### Stores and catalog

| Table | Purpose | Notable constraints |
|---|---|---|
| `stores` | A participating business | `owner_user_id` unique (one store per store account); `is_participating` (set by operators) and `is_open` (set by the store) are separate |
| `store_profiles` | Address, contact, hours, logo | 1:1 with `stores` |
| `product_categories` | Menu sections per store | name unique per store (case-insensitive); `UNIQUE (id, store_id)` as the target of a composite FK |
| `products` | Items for sale | price ₱0.01–₱100,000; `stock_quantity` NULL = untracked, else 0–100,000; composite FK `(category_id, store_id)`, so a product can only use its own store's categories; deleting a category sets `category_id` to NULL without touching `store_id` |

### Orders

| Table | Purpose | Notable constraints |
|---|---|---|
| `orders` | One order, from one store, for one customer | `order_number` like `KHD-001001` from a sequence; `CHECK (total = subtotal + delivery_fee)`; a declined order must have a reason; `UNIQUE (customer_id, idempotency_key)` blocks duplicate submissions |
| `order_items` | Lines of an order | Snapshot of product name and unit price; `CHECK (line_total = unit_price × quantity)`; quantity 1–99; one line per product per order |
| `order_status_history` | Audit trail of every status change | `from_status`, `to_status`, `changed_by`, `changed_by_role`, optional note, timestamp |
| `payments` | COD payment record, one per order | `order_id` unique; status is separate from order status; `CHECK` that collected-by/at/amount are set exactly when the status is `COLLECTED` |

### Delivery

| Table | Purpose | Notable constraints |
|---|---|---|
| `rider_profiles` | Vehicle, plate and duty status | 1:1 with a rider user |
| `rider_assignments` | Each time a dispatcher assigns a rider | **Partial unique indexes:** one `ASSIGNED`/`ACKNOWLEDGED` row per order, and one per rider. This guarantees at the database level that a rider can't hold two active deliveries and an order can't have two riders. Reassignment marks the old row `CANCELLED`; history is kept. |
| `delivery_records` | Pickup and delivery times, delivery note | 1:1 with an order that reached a rider |

### Notifications

| Table | Purpose | Notable constraints |
|---|---|---|
| `notifications` | In-app inbox per user, polled by the app | Written in the same transaction as the event; `read_at` NULL = unread |

## Indexes

Besides primary keys and unique constraints, these support the app's actual queries:

| Index | Used by |
|---|---|
| `orders (customer_id, created_at DESC)` | Customer order history |
| `orders (store_id, status, created_at DESC)` | Store order queue and dashboard |
| `orders (status, created_at DESC)` | Dispatcher queues |
| `rider_assignments (rider_id, assigned_at DESC)`, `(order_id, assigned_at DESC)` | Rider deliveries; current rider of an order |
| `products (store_id) WHERE NOT is_archived` | Store menu and customer catalog |
| `stores (service_area_id) WHERE is_participating` | Store list |
| `notifications (user_id, created_at DESC)`, `(user_id) WHERE read_at IS NULL` | Inbox and unread badge |
| `order_status_history (order_id, created_at)` | Order timeline |
| `payments (status)`, `delivery_records (rider_id, delivered_at DESC)` | COD-pending count; rider history |
| `users (role) WHERE is_active` | Notifying all active dispatchers |

## Seed data (development only)

`npm run db:seed` fills an empty database with one service area (Poblacion, Monkayo, ₱30.00
fee), a dispatcher, three stores (one closed) with categories and products, three riders (one
off duty) and a customer. The accounts and the shared development password are listed at the
top of [`backend/src/db/seed.ts`](../backend/src/db/seed.ts). Set `SEED_PASSWORD` to use your
own. The seed refuses to run when `NODE_ENV=production`, and does nothing if users already exist.
`npm run db:reset` drops and recreates the schema (also refused in production).
