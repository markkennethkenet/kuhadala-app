# Kuhadala

Kuhadala is a community ordering and delivery app for the pilot in **Barangay Poblacion,
Monkayo, Davao de Oro**. Customers order from participating local stores and pay cash on
delivery. Stores confirm and prepare orders, a dispatcher assigns a local rider by hand,
and the rider delivers and records the cash collected.

```
Customer orders → Store confirms → Store prepares → Ready for pickup
  → Dispatcher assigns rider → Rider picks up (On the way) → Delivered → COD collected
```

| Part | Stack | Folder |
|---|---|---|
| Android app (all four roles) | Kotlin, Jetpack Compose, Material 3, MVVM, Navigation Compose, Retrofit, Coroutines/Flow | [`android/`](android) |
| REST API | Node.js 22, Express 5, TypeScript, JWT auth with role checks | [`backend/`](backend) |
| Database | PostgreSQL 17+, SQL migrations, development seed data | [`backend/migrations/`](backend/migrations) |
| Local stack | Docker Compose, or [`scripts/dev-db.ps1`](scripts/dev-db.ps1) without Docker | repo root |

## Documentation

- [Setup and deployment](docs/SETUP.md): run everything locally, seed accounts, staff provisioning, production checklist
- [Architecture](docs/ARCHITECTURE.md): how the app and API are structured, and the key design decisions
- [Database](docs/DATABASE.md): tables, relationships, constraints and indexes
- [API reference](docs/API.md): every endpoint, its role and its errors
- [Testing](docs/TESTING.md): what was tested, how, and the results

## Quick start (Windows, no Docker)

```powershell
.\scripts\dev-db.ps1
```

```powershell
cd backend; npm install; Copy-Item .env.example .env
```

Then set `JWT_ACCESS_SECRET` in `backend/.env` (see [SETUP.md](docs/SETUP.md)), and:

```powershell
npm run db:migrate; npm run db:seed; npm run dev
```

Open `android/` in Android Studio and run the app on an emulator. It reaches the API at
`http://10.0.2.2:4000/`. The development accounts are listed in
[`backend/src/db/seed.ts`](backend/src/db/seed.ts).

## Pilot scope

Included: COD payments, manual dispatching, one municipality, in-app and system
notifications by polling.

Not included, on purpose: online payments, live GPS tracking, automatic dispatch,
promotions, multiple municipalities, analytics.
