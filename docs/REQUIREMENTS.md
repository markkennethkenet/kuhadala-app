# Kuhadala — Software Requirements Specification (SRS) & Acceptance Criteria

**Project:** Kuhadala (*Kuha ug dala*) — Community Food Delivery & KuhaRun Errand Platform  
**Pilot Service Area:** Barangay Poblacion, Monkayo, Davao de Oro, Philippines  
**Platforms:** Android Mobile App (Kotlin / Jetpack Compose), REST API & Admin Web Panel (Node.js / Express / PostgreSQL), Customer Landing Page (Vercel)

---

## 1. Product Overview & Pilot Scope

Kuhadala connects residents of **Barangay Poblacion, Monkayo** with participating local food stores (carinderias, bakeshops, grills, cafés) and local riders for both **menu-based food orders** and **KuhaRun** (buy-for-me errands for pharmacy, palengke, and grocery items).

### In-Scope (Pilot)
- One Android app serving four roles: **Customer**, **Partner Store**, **Dispatcher**, and **Rider**.
- Web **Admin Panel** (`/admin`), public **Partner Store Application** (`/partner`), and **Customer Landing Page** with direct Android APK download (`https://kuhadala.vercel.app/`).
- **Cash on Delivery (COD)** as primary payment, plus optional **GCash** (direct reference or PayMongo checkout).
- **Manual human dispatch** by a local Monkayo dispatcher plus open-job claiming for riders.
- **KuhaRun** errands (Pharmacy with reseta/box photo upload, Palengke, Grocery) with transparent receipt + service fee settlement.
- **Map pin picker** (recommended) for accurate gate drop-off coordinates.
- Status updates via lightweight polling and Android system notifications.

### Out-of-Scope (Intentional for Pilot)
- Live real-time GPS rider tracking map.
- Automated dispatch algorithms or surge pricing.
- Multi-municipality expansion outside Monkayo.
- Credit/debit card processing or Play Store distribution (direct signed APK distribution is used for the pilot).

---

## 2. User Roles & Access Control

| Role | Platform | Core Capabilities |
|---|---|---|
| **Customer** | Android App | Register/sign in, verify mobile number via OTP, browse open stores, manage cart, place store orders & KuhaRun requests, track order steps, view history, rate/favorite stores. |
| **Partner Store** | Android App | Toggle store open/closed, accept/decline incoming orders, mark orders preparing & ready for pickup, manage menu categories, items, prices, stock, and store profile. |
| **Dispatcher** | Android App | Monitor incoming store orders and KuhaRun requests, assign available riders, track active deliveries, handle reassignments. |
| **Rider** | Android App | Toggle on-duty/off-duty, claim or accept assigned orders & KuhaRun jobs, record KuhaRun receipt total, mark picked up / delivered, record COD collected, track daily cash remittance. |
| **Admin** | Web (`/admin`) | Provision staff accounts, approve partner applications, manage service areas & fees, configure platform settings (min order, KuhaRun fee, GCash, support contact, APK version/URL), review reports & remittances. |

---

## 3. Functional Requirements

### FR-1: Authentication & Phone Verification
- **FR-1.1:** Customers can sign up/log in via **Email + Password**, **Google**, or **Facebook**.
- **FR-1.2:** Customers signing in via Google/Facebook without a verified phone number are automatically routed to **Phone Verification** to enter a valid Philippine mobile number (`09XXXXXXXXX`) and verify a 6-digit OTP code (SMS via Semaphore when configured, or pilot preview code when SMS key is not yet set).
- **FR-1.3:** Staff accounts (`ADMIN`, `STORE`, `RIDER`, `DISPATCHER`) must authenticate with email and password; deactivated accounts are immediately blocked from all API endpoints.
- **FR-1.4:** Customers can reset forgotten passwords using a 6-digit email code.

### FR-2: Store Discovery, Menu & Cart
- **FR-2.1:** Home screen displays delivery address, search bar, category shortcuts (`Food`, `Grocery`, `Medicine`), **KuhaRun & Medicine** promo banner, active order strip, popular stores carousel, and open/closed store list.
- **FR-2.2:** Store menu screen displays store open status, operating hours, flat delivery fee, minimum order, categorized items, prices, and add/quantity steppers.
- **FR-2.3:** Cart screen enforces single-store ordering, displays item quantities with `- / +` steppers, shows order minimum progress (`order minimum met` vs remaining amount), itemized subtotal, delivery fee, and sticky `Checkout` bar.

### FR-3: Checkout & Order Placement
- **FR-3.1:** All prices, delivery fees, and totals are calculated server-side via `/api/v1/customer/orders/preview` (client-sent totals are never trusted).
- **FR-3.2:** Checkout displays Delivery details (with expandable address/barangay/contact editor, **Recommended** map pin picker, and optional rider instructions), Payment method (`Cash on Delivery` and `GCash` when enabled), Order summary with `Edit cart`, and optional add-ons (**Hapit / Quick Stop +₱15** and **Padala sa Balay** gift mode).
- **FR-3.3:** Order submission requires an `Idempotency-Key` header so network retries never create duplicate orders; tracked item stock is reserved atomically under a database row lock.

### FR-4: KuhaRun (Buy-for-Me Errands)
- **FR-4.1:** Dedicated **KuhaRun** screen provides `New request` and `My requests` tabs.
- **FR-4.2:** Customers choose a category (**Pharmacy**, **Palengke**, **Grocery**); selecting **Pharmacy** displays OTC/prescription guidelines and allows attaching a reseta or medicine box photo.
- **FR-4.3:** Customers enter store/pharmacy name, optional landmark, item list/dosage, out-of-stock substitution preference (`Call me first`, `Allow substitute`, `Skip item`), estimated budget (`₱10`–`₱2,000`), barangay, **Recommended** map pin, and receiver contact details.
- **FR-4.4:** Customers pay the exact official store/pharmacy receipt amount plus the configured KuhaRun service fee in cash upon delivery.
- **FR-4.5:** Customers can cancel a KuhaRun request while it is still `PENDING_DISPATCH`.

### FR-5: Order Lifecycle & Delivery Fulfillment
- **FR-5.1:** Store order state flow:  
  `PENDING_CONFIRMATION → CONFIRMED → PREPARING → READY_FOR_PICKUP → ASSIGNED → ON_THE_WAY → DELIVERED` (or `DECLINED` / `CANCELLED` with automatic stock restoration).
- **FR-5.2:** Every state transition records actor, role, timestamp, and sends in-app notifications to relevant parties.
- **FR-5.3:** Riders record COD cash collected and submit daily remittances tracked in the Admin portal.

### FR-6: Customer Landing Page & Direct APK Distribution
- **FR-6.1:** Public landing page (`https://kuhadala.vercel.app/`) showcases real app screenshots, KuhaRun & local store features, 4-step workflow, barangay rates, contact info, social media links, and a 3-step Android APK install guide.
- **FR-6.2:** Clicking any Download APK CTA downloads the signed `kuhadala.apk` directly with `application/vnd.android.package-archive` headers.
- **FR-6.3:** In-app update banner notifies installed users whenever `latestAndroidVersionCode` in `/api/v1/app-config` is higher than their installed `BuildConfig.VERSION_CODE`.

---

## 4. Non-Functional Requirements

- **Security:** Passwords hashed with bcrypt; JWT access tokens + rotatable refresh tokens; Helmet CSP headers; rate limiting on auth endpoints; strict role- and ownership-based API authorization; HTTPS required for all release builds (`usesCleartextTraffic = false`).
- **Reliability & Data Integrity:** PostgreSQL transactions with row-level locks prevent overselling; idempotency keys prevent double orders; automated SQL migrations run on container startup.
- **Performance & Mobile Data:** Release APK minified and resource-shrunk via R8 (`~3.9 MB`); uploaded photos compressed client-side before upload; landing page uses web-optimized JPG previews.
- **Cost Efficiency:** Designed to run at **₱0/month** during pilot using Vercel (landing + APK), Render free tier (API + Admin), Neon PostgreSQL, and optional Cloudflare R2 / Resend / Semaphore SMS.

---

## 5. Acceptance Criteria

| ID | Feature | Acceptance Criteria |
|---|---|---|
| **AC-1** | Social + Phone OTP | Given a new customer taps **Continue with Google/Facebook**, when login succeeds with `phoneVerified = false`, then the app routes to **Phone Verification**, sends a 6-digit OTP, and unlocks Customer Home only after verifying the code. |
| **AC-2** | Cart & Minimum Order | Given a customer adds items to Cart, when subtotal is below store minimum, an amber warning shows the exact remaining amount; when met, a green `order minimum met` pill appears and totals update accurately on `- / +`. |
| **AC-3** | Idempotent Checkout | Given a customer taps **Place order** twice on a slow connection with the same cart, then exactly **1** order is created and stock is decremented once. |
| **AC-4** | KuhaRun Request | Given a customer selects **Pharmacy**, attaches a reseta photo, enters store/items/budget/address, and taps **Submit request**, then the request appears in **My requests** with status `PENDING_DISPATCH` and the photo attached. |
| **AC-5** | End-to-End Fulfillment | Given a customer places a COD order, when Store accepts → marks ready → Dispatcher assigns Rider → Rider picks up → marks delivered → records COD collected, then every role sees accurate live status and final COD totals. |
| **AC-6** | Direct APK Distribution | Given a customer opens `https://kuhadala.vercel.app/` on Android and taps **Download Android APK**, then `kuhadala.apk` downloads with HTTP `200`, installs cleanly on Android 8.0+, and connects to `https://kuhadala-api.onrender.com/`. |

---

## 6. Project Tasks & Launch Readiness

### Completed
- [x] Backend REST API, PostgreSQL schema (16 migrations), and 59/59 integration tests ([TESTING.md](TESTING.md)).
- [x] Android app for all 4 roles (Customer, Store, Dispatcher, Rider) with consistent Flame Orange UI, **KuhaRun**, redesigned **Cart** & **Checkout**, and **Recommended** map pin picker.
- [x] Live production backend deployed on Render (`https://kuhadala-api.onrender.com/`).
- [x] Customer landing page & signed Release APK hosted on Vercel (`https://kuhadala.vercel.app/`).

### Remaining for Public Monkayo Launch
- [ ] Rebuild & publish updated signed Release APK with the latest **KuhaRun / Cart / Checkout** UI upgrades.
- [ ] Provision production Admin account and seed **Barangay Poblacion** + pioneer partner stores in `/admin`.
- [ ] Add `SEMAPHORE_API_KEY` in Render Environment Variables for live PH SMS OTP delivery.
- [ ] Add official Facebook, Messenger, Instagram, TikTok, and support phone links in `/admin` and landing footer.
- [ ] Configure Cloudflare R2 (`R2_*`) in Render so store & product photos persist across container restarts.
