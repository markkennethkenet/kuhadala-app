# Setup and deployment

## Requirements

| For | Version |
|---|---|
| API | Node.js 22 or newer |
| Database | PostgreSQL 17 or newer, installed locally **or** through Docker |
| Android app | Android Studio (recent stable) with JDK 17 and Android SDK 36; an emulator or a phone with Android 8.0+ |

## 1. Start PostgreSQL

**Option A: Windows, PostgreSQL installed, no Docker.**
[`scripts/dev-db.ps1`](../scripts/dev-db.ps1) creates a private cluster in `.devdb\` on port
**5433**, so it never touches a PostgreSQL service you already run on 5432. It also creates the
`kuhadala` and `kuhadala_test` databases.

```powershell
.\scripts\dev-db.ps1
```

Stop it with:

```powershell
.\scripts\dev-db.ps1 -Stop
```

**Option B: Docker Compose** (database and API together):

```powershell
Copy-Item .env.example .env
```

Set `JWT_ACCESS_SECRET` in `.env` (see the next section), then:

```powershell
docker compose up --build
```

```powershell
docker compose exec api node dist/src/cli/seed.js
```

With Docker the API runs on port 4000 and applies migrations on start; you can skip to step 3.
The compose database listens on `127.0.0.1:5432`. To run the API from source against it instead,
use `DATABASE_URL=postgres://kuhadala:kuhadala_dev@localhost:5432/kuhadala`.

## 2. Run the API from source

```powershell
cd backend
```

```powershell
npm install
```

```powershell
Copy-Item .env.example .env
```

Generate a secret and paste it as `JWT_ACCESS_SECRET` in `backend/.env`:

```powershell
node -e "console.log(require('crypto').randomBytes(48).toString('base64url'))"
```

Create the schema, load the demo data and start the API with auto-reload:

```powershell
npm run db:migrate
```

```powershell
npm run db:seed
```

```powershell
npm run dev
```

Check it is up at `http://localhost:4000/health`, open the Admin Panel at `http://localhost:4000/admin`, or view the public partner application form at `http://localhost:4000/partner`.

| Script | What it does |
|---|---|
| `npm run dev` | Start with auto-reload (tsx watch) |
| `npm run build` then `npm start` | Compile to `dist/` and run the compiled server |
| `npm run typecheck` | TypeScript check without emitting |
| `npm run db:migrate` | Apply pending migrations |
| `npm run db:seed` | Load development data into an empty database |
| `npm run db:reset` | Drop everything, migrate and seed again (refused in production) |
| `npm run provision -- …` | Create a store, rider or dispatcher account (below) |
| `npm test` | Run the integration tests (below) |

### Development accounts

The seed creates an admin (`admin@kuhadala.test`), a dispatcher, three store owners, three riders and a customer. Their emails and
the shared development password are listed at the top of
[`backend/src/db/seed.ts`](../backend/src/db/seed.ts). Set `SEED_PASSWORD` before seeding to choose
your own password. Never seed a production database (the script refuses when `NODE_ENV=production`).

### Environment variables (`backend/.env`)

| Variable | Default | Purpose |
|---|---|---|
| `DATABASE_URL` | required | PostgreSQL connection string |
| `DATABASE_SSL` | `false` | `true` to connect over TLS (managed databases) |
| `JWT_ACCESS_SECRET` | required | 32+ random characters; production refuses the placeholder |
| `ACCESS_TOKEN_TTL_SECONDS` | `900` | Access token lifetime |
| `REFRESH_TOKEN_TTL_DAYS` | `30` | Refresh token lifetime |
| `BCRYPT_ROUNDS` | `12` | Password hashing cost |
| `PORT` | `4000` | HTTP port |
| `CORS_ORIGINS` | empty | Comma-separated browser origins (the Android app doesn't need CORS) |
| `TRUST_PROXY` | `0` | Number of reverse proxies in front of the API (for correct client IPs in rate limiting) |
| `UPLOAD_DIR` | `uploads` | Where images are stored |
| `MAX_UPLOAD_BYTES` | `2097152` | Image size limit |
| `AUTH_RATE_LIMIT_MAX` | `20` | Login/registration attempts per IP per 15 minutes |
| `SERVICE_MUNICIPALITY` / `SERVICE_PROVINCE` | `Monkayo` / `Davao de Oro` | The only area checkout accepts |
| `APP_TIMEZONE` | `Asia/Manila` | Defines "today" for dashboards |
| `RESEND_API_KEY` | empty | Optional Resend API key for partner application/approval emails (logs to console if empty) |
| `EMAIL_FROM` | `Kuhadala <onboarding@resend.dev>` | Sender address for transactional emails |
| `ADMIN_NOTIFICATION_EMAIL` | empty | Email address notified when a store submits a partner application |

## 3. Run the Android app

1. Open the `android/` folder in Android Studio and let Gradle sync.
2. Start an emulator and press **Run**. The debug build calls `http://10.0.2.2:4000/`, which
   is how the emulator reaches the API on your computer.
3. Log in with one of the development accounts.

**Real phone on the same Wi-Fi:** find your computer's LAN IP (`ipconfig`), allow port 4000
through Windows Firewall, and add this line to `android/local.properties` (not committed):

```properties
kuhadala.apiBaseUrl=http://192.168.1.10:4000/
```

Plain HTTP is allowed in debug builds only. Release builds require HTTPS.

From the command line:

```powershell
cd android; .\gradlew.bat assembleDebug
```

The APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.

## 4. Create real staff accounts

Customers sign up in the app. Store, rider and dispatcher accounts are created by an
administrator. Each command prints a **one-time temporary password**: give it to the person
privately and ask them to change it right away with **Change password** in the app's account section (Profile, Store or Account tab).

```powershell
npm run provision -- --role dispatcher --email ops@example.com --name "Full Name" --phone 09171234567
```

```powershell
npm run provision -- --role rider --email rider@example.com --name "Full Name" --phone 09171234567 --vehicle Motorcycle --plate 123-ABC
```

```powershell
npm run provision -- --role store --email store@example.com --name "Owner Name" --phone 09171234567 --store-name "Store Name" --address "Street, Poblacion"
```

New stores start **closed**; the owner opens them from the app. In the Docker image, run
`node dist/src/cli/provision.js` with the same arguments.

Deliverable barangays and their fees live in the `service_areas` table. To add a barangay
(still within the configured municipality):

```sql
INSERT INTO service_areas (barangay, municipality, province, delivery_fee_centavos)
VALUES ('<Barangay name>', 'Monkayo', 'Davao de Oro', 4000);  -- ₱40.00 fee
```

## 5. Production checklist

API and database:

- [ ] Use a managed PostgreSQL or a server with automatic daily backups. Set `DATABASE_SSL=true` when connecting over a network.
- [ ] `NODE_ENV=production` and a fresh `JWT_ACCESS_SECRET` (never reuse the development one).
- [ ] Put the API behind HTTPS (for example Caddy or nginx with a certificate) and set `TRUST_PROXY=1`.
- [ ] Mount `UPLOAD_DIR` on persistent storage and include it in backups.
- [ ] Run `npm run db:migrate` (or the Docker image, which migrates on start) before each new version starts serving.
- [ ] Do **not** run the seed. Create the first dispatcher and the stores with `provision`.
- [ ] Watch `GET /health` (it returns 503 when the database is unreachable).

Android release:

- [ ] Set `kuhadala.releaseApiBaseUrl=https://your-api-host/` in `android/gradle.properties` or `local.properties`.
- [ ] Create an upload keystore and a signing config. Keep the keystore and its passwords out of git; `*.jks` and `*.keystore` are already ignored.
- [ ] Build with `.\gradlew.bat bundleRelease` (minified with R8) and distribute through Google Play or as a signed APK.
