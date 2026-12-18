# Testing

Results recorded on 18 December 2026 on Windows 11 with Node.js 22.18, PostgreSQL 18.4
(through `scripts/dev-db.ps1`), JDK 17, Android Gradle Plugin 8.13 and an Android 16
(API 36) Pixel 9 emulator.

## Summary

| Check | How | Result |
|---|---|---|
| Backend type check | `npm run typecheck` | No errors |
| Backend integration tests | `npm test` (Vitest + Supertest against a real PostgreSQL database) | **59 / 59 passed**, 6 files; passed on every run (5 runs during development, the last one after all changes) |
| Backend production build | `npm run build` | Succeeds |
| Android compile | `gradlew assembleDebug` | Succeeds, no Kotlin warnings |
| Android unit tests | `gradlew testDebugUnitTest` | **6 / 6 passed** (money and phone helpers) |
| Android lint | `gradlew lintDebug` | **0 errors**. The remaining warnings are newer dependency versions, plus one icon-folder note that does not apply (see below). |
| Android release build | `gradlew assembleRelease` (R8 minified) | Builds (unsigned). Not installed or run (see "Not tested"). |
| End-to-end on the emulator | All four roles driven through the real app against the running API and database | Full workflow passed (details below) |

## Running the tests

Backend tests need the `kuhadala_test` database. `scripts/dev-db.ps1` creates it; otherwise create it yourself:

```powershell
cd backend; Copy-Item .env.test.example .env.test
```

```powershell
npm test
```

Before running, the test setup **drops and recreates** the schema of the database named in
`.env.test`. It refuses to run against a database whose name doesn't contain `test`. Each test
starts from a truncated database with its own fixtures. Files run one at a time so they don't
interfere with each other.

Android unit tests:

```powershell
cd android; .\gradlew.bat testDebugUnitTest
```

## What the backend tests cover

Grouped by the requirement they verify. Each line is one test case.

**Complete workflow** (`workflow.test.ts`)
- Customer → store accepts → store marks ready → dispatcher assigns → rider acknowledges → pickup → delivered → COD collected. At every step it checks the status, the history row (who, which role), the payment status and the notifications for each party.
- A store decline restores reserved stock, voids the payment and notifies the customer.

**Checkout** (`checkout.test.ts`)
- Prices or totals sent by the client are ignored; the server computes every amount.
- Duplicate lines for the same product are merged; the price paid is kept even if the store changes it later; fractional or invalid quantities are rejected.
- The `Idempotency-Key` header is required; a retry with the same key returns the same order; **identical requests fired at the same time create exactly one order**; keys are scoped per customer.
- Quantities above tracked stock are rejected; **customers competing for the last items never oversell**; unavailable, archived and other-store products are rejected.
- Closed and non-participating stores are rejected; delivery outside the configured municipality or to an inactive barangay is rejected; contact details are validated; only customers can place orders.

**Permissions and ownership** (`permissions.test.ts`)
- Requests without a valid token are rejected; each role is kept inside its own endpoints; only dispatchers can assign riders; deactivation takes effect immediately, even with an unexpired token.
- Customers only see their own orders; stores only see and process their own orders, products and categories; riders only see deliveries assigned to them; users can only mark their own notifications as read.
- Status changes are enforced on the server: a store can't skip steps, a dispatcher can't assign before the order is ready, a rider must pick up before delivering and deliver before collecting cash. Malformed ids are treated as not found.

**Dispatching** (`dispatch.test.ts`)
- Off-duty, busy, deactivated and unknown riders can't be assigned.
- **A rider raced onto two orders ends up with exactly one; two dispatchers assigning one order at once: one wins, the other gets a conflict.**
- Reassignment moves an order that hasn't been picked up to another rider and removes the first rider's access; it isn't possible after pickup.
- Dispatchers can put riders on and off duty; riders can change their own duty status; the dashboard counts are correct.

**Accounts** (`auth.test.ts`)
- Registration creates customers only, rejects duplicate emails regardless of case, validates input and strips control characters.
- Login works with correct credentials only; `/me` returns the session; refresh tokens rotate and **reusing an old one revokes all sessions**; logout revokes the token; changing the password requires the current one and signs out other sessions.

**Store catalog** (`store-catalog.test.ts`)
- Products are created, updated and archived; invalid prices are rejected; duplicate category names in a store are rejected; image upload accepts real images and rejects non-images; the store profile and open/closed status update.
- Customers see participating stores with their status, see products with availability but not archived ones, and get 404 for stores outside the program.

## End-to-end run on the emulator

The debug APK was installed on the emulator and driven through its UI (via `adb` and the
accessibility tree), against the API on the host (`10.0.2.2:4000`) and the seeded development
database. Every step below was confirmed on screen:

| Step | Role | Observed |
|---|---|---|
| Log in, browse stores (open and closed shown) | Customer | Stores and products loaded from the API |
| Add 2× Chicken Adobo and 1× Beef Kaldereta, adjust quantity in the cart | Customer | Cart total updated |
| Checkout with the saved address and an instruction for the rider | Customer | Server quote: ₱290.00 + ₱30.00 delivery fee = ₱320.00; confirmation dialog shown |
| Place order | Customer | KHD-001001 created, "Waiting for the store", COD pending |
| Dashboard shows the new order and a notification badge; accept; mark ready | Store | Pending → Preparing → Ready for pickup; stock dropped 15 → 14 |
| Dashboard counts; assign Ana Cruz; then **change rider** to Rey Santos | Dispatcher | Off-duty rider shown but not selectable; both assignments recorded |
| Delivery listed as "New"; accept; picked up; mark delivered | Rider | Rider assigned → On the way → Delivered; payment still **pending** |
| Confirm cash ₱320.00 | Rider | Payment "Cash collected"; delivery complete |
| Inbox and order history | Customer | 7 notifications (accepted, ready, assigned ×2, on the way, delivered, payment); timeline lists every step with the person, role and time |
| Second order placed through the API, then the same request retried with the same idempotency key | API | `201` then `200` with the same order number (KHD-001002) |
| Android system notification while the store app is open | Store | "New order received · KHD-001002" appeared in the notification shade |
| Decline KHD-001002 with a preset reason | Store | "Declined by store", payment voided, stock restored to 14 |
| Upload a product photo from the gallery | Store | Photo resized on the device to 1280×960 JPEG (19 KB from a 2400×1800 original), shown in the menu |
| Edit a price to ₱125.50 and back | Store | Saved exactly; the menu list refreshed on return |
| Rider list and duty toggle; history queue | Dispatcher | Rider set on duty; history shows the delivered and the declined order |
| Reinstall the app | — | Session restored from the encrypted token store without logging in again |

Bugs found and fixed during this run:

- After editing a product, the menu list showed the old price when you went back. The
  "refresh on return" effect reset itself whenever Navigation rebuilt the screen. It now
  keeps its state with the destination, and all order screens share one refresh helper.
- The dispatcher's "Cash unconfirmed" tile label was cut off; it now reads "Cash pending".
- Lint error: the account section read the session state in a way that wouldn't update the
  screen when the session changed. It now observes the session.

## Not tested

- **Docker Compose:** Docker isn't installed on the test machine, so `docker compose up` and
  the `Dockerfile` have not been run. The same migrations, seed and server were run directly with Node.
- **Physical phones:** only the emulator. Older Android versions (8–12), small screens and
  real-world mobile networks still need a check before the pilot.
- **Background notifications:** the 15-minute WorkManager job is scheduled but was not
  observed firing (Android decides when it runs). Foreground notifications were verified.
- **Signed release build:** the minified release APK builds, but it hasn't been signed,
  installed or run. Check one with a real signing key before distributing it, in case R8
  strips something the app needs.
- **Load:** no load testing. The pilot's scale (a few stores and riders) is far below what
  one API process and PostgreSQL handle, but this was not measured.
- **Customer registration in the UI:** covered by the backend tests; the app's sign-up
  screen was not driven on the emulator.

Lint's `ObsoleteSdkInt` warning suggests renaming `mipmap-anydpi-v26` to `mipmap-anydpi`.
Doing so makes AGP tag the adaptive icon as `anydpi-v4` and drop it, which breaks the build,
so the folder keeps its `-v26` suffix.
