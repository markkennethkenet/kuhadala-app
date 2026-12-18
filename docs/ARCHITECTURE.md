# Architecture

Kuhadala is one Android app used by four roles, talking to one REST API backed by one
PostgreSQL database. There are no microservices or message brokers: the pilot is one town
with a handful of stores and riders, and a single API process is enough.

```
┌──────────────────────────┐   HTTPS / JSON    ┌─────────────────────────┐    SQL    ┌────────────┐
│ Android app              │ ────────────────▶ │ Express API (/api/v1)   │ ────────▶ │ PostgreSQL │
│  Customer · Store ·      │ ◀──────────────── │  auth · roles · rules   │ ◀──────── │            │
│  Dispatcher · Rider      │   Bearer JWT      │  uploads (/uploads)     │           └────────────┘
└──────────────────────────┘                   └─────────────────────────┘
```

## Order lifecycle

The lifecycle lives in one place, [`workflow.ts`](../backend/src/modules/orders/workflow.ts).
Each allowed edge names the single role that may take it:

| From | To | Who | Endpoint |
|---|---|---|---|
| Pending store confirmation | Preparing | Store | `POST /store/orders/:id/accept` |
| Pending store confirmation | Declined by store | Store | `POST /store/orders/:id/decline` |
| Preparing | Ready for pickup | Store | `POST /store/orders/:id/ready` |
| Ready for pickup | Rider assigned | Dispatcher | `POST /dispatch/orders/:id/assign` |
| Rider assigned | On the way | Assigned rider | `POST /rider/deliveries/:id/pickup` |
| On the way | Delivered | Assigned rider | `POST /rider/deliveries/:id/deliver` |

The brief's workflow says "Order becomes ready for delivery" before a dispatcher assigns
a rider, so **Ready for pickup** is its own status. Without it, a dispatcher could not
tell a cooking order from a packed one.

Every change happens in a database transaction that:

1. locks the order row (`SELECT … FOR UPDATE`) and re-reads its status,
2. checks the edge against the table, returning `409 INVALID_STATUS_TRANSITION` if it is not allowed,
3. updates the order and its timestamp column (`accepted_at`, `ready_at`, `delivered_at`, `declined_at`; pickup and delivery times also go to `delivery_records`),
4. writes a row to `order_status_history` (from, to, who, role, note, time),
5. writes the notifications for the people affected.

So an order's status, its history and its notifications can never disagree.

**Payment is tracked apart from delivery.** Each order has a `payments` row (`PENDING`,
`COLLECTED` or `VOIDED`). A delivered order stays on the rider's active list until the rider
confirms the cash. The amount they confirm must equal the order total, or the API rejects it.
A declined order's payment becomes `VOIDED`.

## Backend (`backend/`)

```
src/
  config/env.ts            environment parsing and validation (refuses weak secrets in production)
  db/                      pg pool, transactions, migration runner, development seed
  lib/                     AppError, zod validation helpers, input sanitizing
  middleware/              authenticate, requireRole, loadOwnStore, error handler
  modules/
    auth/                  register (customers only), login, refresh, logout, me, change password
    catalog/               service areas, stores and products for customers
    customer/              profile, checkout preview, place order, order history
    orders/                workflow state machine, checkout service, shared order queries
    store/                 store profile, dashboard, categories, products, images, order actions
    dispatch/              dashboard, all orders, riders, assignment, rider availability
    rider/                 profile, duty status, assigned deliveries, pickup/deliver/collect
    notifications/         in-app notifications (created inside the business transactions)
    uploads/               image upload validation and storage
    accounts/              staff account provisioning (used by the CLI)
  cli/                     migrate, seed, reset, provision
  app.ts, server.ts
migrations/                plain SQL migrations, applied in order and tracked in schema_migrations
tests/                     integration tests against a real PostgreSQL database
```

Each module is an Express router. Routes validate input with zod, call a service or
query, and return JSON. Business rules that span tables (checkout, status changes,
assignment) are written as SQL inside `withTransaction`.

### Authentication

- Passwords are hashed with bcrypt (12 rounds by default).
- **Access token:** a JWT signed with HS256, valid for 15 minutes, carrying the user id and role.
- **Refresh token:** a random 256-bit value, valid for 30 days. Only its SHA-256 hash is stored.
  Every refresh rotates it. If an already-used token is presented again, the API assumes it
  was stolen and revokes all of that user's sessions.
- Changing a password revokes every refresh token.
- `authenticate` re-reads the user's role and `is_active` flag from the database on every
  request, so deactivating an account takes effect immediately, even with an unexpired token.
- Public registration only creates **customers**. Store, rider and dispatcher accounts are
  created by an administrator with `npm run provision` (see [SETUP.md](SETUP.md)).
- Login and registration are rate limited per IP.

### Authorization

There are three layers:

1. `requireRole(...)` on each router (`/customer` → CUSTOMER, `/store` → STORE, and so on).
2. Ownership is part of the SQL itself: store queries filter by the caller's `store_id`,
   rider queries join on an assignment belonging to the caller, and customer queries filter
   by `customer_id`. A record that belongs to someone else returns **404**, not 403, so the
   API never confirms that it exists.
3. The workflow table checks the role for every status change.

The API never trusts a price, total, status or role sent by the app. Checkout reads prices
from `products`, computes line totals, subtotal, delivery fee and total on the server, and
stores a snapshot of each product's name and price in `order_items`.

### Money

All amounts are integer **centavos** (`₱85.00` is `8500`) in the database, API and app.
The Android app turns typed prices into centavos with `BigDecimal` and formats them for
display, so floating-point arithmetic never touches money.

### Concurrency and duplicate protection

| Risk | Protection |
|---|---|
| Customer taps "Place order" twice, or the network retries | `Idempotency-Key` header is required. `UNIQUE (customer_id, idempotency_key)` plus a transaction-level advisory lock on that key. A replay returns the original order with `200` instead of `201`. |
| Two customers buy the last items | Products are locked `FOR UPDATE` in id order. Stock is checked and decremented in the same transaction. |
| Two dispatchers assign the same order | The order row is locked. The second request gets `409 ORDER_ALREADY_ASSIGNED` unless it explicitly asks to `reassign`. |
| One rider assigned to two orders at once | The rider row is locked, plus a partial unique index: one active assignment per rider and one per order. |
| A status change racing another | Every change locks the order row and re-checks the status. |

### Notifications

Notifications are rows in the `notifications` table, written in the same transaction as the
change that caused them:

| Event | Who is notified |
|---|---|
| Order placed | Store owner (`ORDER_RECEIVED`) |
| Accepted / declined | Customer (`ORDER_ACCEPTED`, `ORDER_DECLINED`) |
| Ready for pickup | All active dispatchers, and the customer (`ORDER_READY`) |
| Rider assigned | Rider (`DELIVERY_ASSIGNED`), customer and store owner (`RIDER_ASSIGNED`), previous rider on reassignment (`DELIVERY_UNASSIGNED`) |
| Picked up | Customer (`ORDER_ON_THE_WAY`) |
| Delivered | Customer and store owner (`ORDER_DELIVERED`) |
| Cash collected | Customer (`PAYMENT_COLLECTED`) |

The Android app polls `GET /notifications?since=…`: every 10 seconds while the app is open,
and every 15 minutes in the background through WorkManager. It shows new items as Android
system notifications. This needs no Firebase project or Google account, which keeps the pilot
simple. Background delivery can lag by up to 15 minutes; if that becomes a problem, Firebase
Cloud Messaging can be added later without changing the data model.

### Images

Uploads (product photos, store logo) accept JPEG, PNG or WebP up to 2 MB. The type is checked
from the file's first bytes, not from its name or the client's content type. Files are saved
under `UPLOAD_DIR` with random names and served from `/uploads/...`. The app resizes photos to at
most 1280 px and compresses them to JPEG before uploading.

### Errors

Every error has the same shape:

```json
{ "error": { "code": "CART_INVALID", "message": "Some items in your cart are no longer available", "details": { … } } }
```

Validation errors return `400 VALIDATION_ERROR` with `details.fields` (field → message),
which the app shows under the matching input.

## Android app (`android/`)

```
ph.kuhadala.app
  KuhadalaApp, MainActivity         app start, splash, notification channel, WorkManager setup
  di/AppContainer                   manual dependency injection (one place that builds everything)
  core/                             peso formatting and parsing, Manila time formatting, image compression
  data/remote/                      Retrofit API, DTOs, network module, Result-based apiCall + errors
  data/local/                       Keystore-encrypted token store, cart store
  data/repository/                  Auth, Customer, StoreOwner, Dispatch, Rider, Notification repositories
  notifications/                    foreground poller, background worker, system notifier
  ui/theme/                         colors, typography, shapes, spacing
  ui/components/                    reusable buttons, fields, cards, chips, order views, scaffold
  ui/common/                        UiState, LoadViewModel, effects (polling, resume, live refresh)
  ui/navigation/                    type-safe routes, root navigation, role shell with bottom bar
  ui/auth, ui/account, ui/notifications
  ui/customer, ui/store, ui/rider, ui/dispatcher   one feature package per role
```

- **MVVM:** each screen has a ViewModel holding Compose state. `LoadViewModel` provides
  loading, error, pull-to-refresh, silent refresh and "one action at a time" handling, so the
  screens stay small and behave the same way.
- **Role shells:** after login the root shows exactly one of `CustomerApp`, `StoreApp`,
  `DispatcherApp` or `RiderApp`, each with its own bottom navigation. A role never sees
  another role's screens; the API enforces the same rule regardless.
- **Sessions:** tokens are encrypted with an AES-256-GCM key kept in the Android Keystore.
  An OkHttp interceptor adds the access token. An `Authenticator` refreshes it once on a 401,
  and logs the user out if the refresh fails. App backup is disabled.
- **Cart:** the cart holds items from a single store, saved locally. Adding an item from a
  different store asks before replacing the cart.
- **Checkout:** the app asks the server for a quote (`/orders/preview`) and shows the
  server's totals. It sends a fresh idempotency key per cart version, so a retry after a
  timeout can never create a second order.
- **Keeping screens current:** order screens refresh when a new notification arrives, when
  you return to them, and every 10–15 seconds while visible (polling stops once an order is
  finished).

## Decisions and assumptions

These choices were not spelled out in the brief. Each can be changed later.

- **Delivery fee:** a flat fee per barangay, stored in `service_areas`. The seed sets Poblacion
  to ₱30.00.
- **Ready for pickup:** added as an explicit status between Preparing and Rider assigned (see above).
- **Reassignment:** a dispatcher can change the rider until the order is picked up. The old
  assignment is kept as `CANCELLED` for the record, and the old rider loses access to the order.
- **Stock:** optional per product (`stock_quantity` NULL means not tracked). It is reserved
  when the order is placed and restored if the store declines.
- **Rider availability:** riders can set themselves on or off duty, and dispatchers can too.
  Only on-duty riders with no active delivery can be assigned.
- **Staff accounts:** created by an administrator with the provisioning CLI, with a one-time
  temporary password. There is no admin web panel in the pilot.
- **Notifications:** delivered by polling instead of push (see above).
