# Live deployment guide (₱0/month pilot stack)

This guide takes Kuhadala from your local PC to a live HTTPS server + signed Android APK using free tiers designed for a solo founder:

| Piece | Service | Free tier |
|---|---|---|
| PostgreSQL database | **Neon** (`neon.tech`) | 0.5 GB storage, always-on SSL |
| Product & store photos | **Cloudflare R2** (`dash.cloudflare.com`) | 10 GB storage, free egress |
| Transactional email | **Resend** (`resend.com`) | 3,000 emails/month |
| API + Admin Panel (`/admin`) + Partner Form (`/partner`) | **Render** (`render.com`, Singapore region) | Free web service via `render.yaml` |
| Android APK distribution | Facebook Page / Google Drive / GitHub Releases | Free (no $25 Play Store fee needed) |

---

## Step 1: Create your PostgreSQL database (Neon)

1. Sign up at https://neon.tech and create a project (choose **Singapore** region for fastest speed in Davao de Oro).
2. Copy the **Connection string** (`postgres://user:pass@ep-xxxx.ap-southeast-1.aws.neon.tech/neondb?sslmode=require`).
3. Save it — you will paste it into Render as `DATABASE_URL`.

---

## Step 2: Set up persistent image storage (Cloudflare R2)

Free hosts like Render wipe local disk files on every restart, so store photos and product photos should live in Cloudflare R2.

1. Sign in at https://dash.cloudflare.com → **R2 Object Storage** → **Create bucket** (e.g. `kuhadala-media`).
2. Open the bucket → **Settings** → **Public Access** → enable the `r2.dev` subdomain (or attach a custom domain) and copy the URL (e.g. `https://pub-xxxxxxxx.r2.dev`). That is your **`R2_PUBLIC_URL`**.
3. Go back to **R2 Overview** → **Manage R2 API Tokens** → **Create API token**:
   - Permission: **Object Read & Write**, scoped to `kuhadala-media`.
   - Copy **Access Key ID** (`R2_ACCESS_KEY_ID`), **Secret Access Key** (`R2_SECRET_ACCESS_KEY`), and the **S3 API Endpoint** (`https://<account-id>.r2.cloudflarestorage.com` → `R2_ENDPOINT`).
   - `R2_BUCKET` = `kuhadala-media`.

---

## Step 3: Set up email (Resend)

1. Sign up at https://resend.com → **API Keys** → **Create API Key** → copy it as **`RESEND_API_KEY`**.
2. Set **`ADMIN_NOTIFICATION_EMAIL`** to your own email address (this is where new "Become a partner" alerts go).
3. For the pilot, you can keep `EMAIL_FROM=Kuhadala <onboarding@resend.dev>` (once you buy a domain like `kuhadala.ph`, verify it in Resend and change to `Kuhadala <noreply@kuhadala.ph>`).

---

## Step 4: Deploy the backend on Render

1. Push this repo to a **private** GitHub repository (`.gitignore` already excludes `.env`, `local.properties`, `keystore.properties`, and `*.jks`).
2. Go to https://dashboard.render.com → **New +** → **Blueprint** → select your GitHub repo.
3. Render automatically reads [`render.yaml`](../render.yaml) and asks for your secret environment variables:
   - `DATABASE_URL` (from Neon)
   - `RESEND_API_KEY`, `ADMIN_NOTIFICATION_EMAIL` (from Resend)
   - `R2_ENDPOINT`, `R2_BUCKET`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`, `R2_PUBLIC_URL` (from Cloudflare R2)
4. Click **Apply**. Render builds the Docker container, runs all SQL migrations automatically on startup, and exposes:
   - Health check: `https://kuhadala-api.onrender.com/health`
   - Admin panel: `https://kuhadala-api.onrender.com/admin`
   - Public partner form: `https://kuhadala-api.onrender.com/partner`

> **Tip on Render free tier sleep:** Free Render instances sleep after 15 minutes of inactivity (first wake-up takes ~30s). When you start getting daily orders, either upgrade Render to Starter ($7/mo) or move to a low-cost VPS.

---

## Step 5: Create your production Admin account & first barangay

1. In Render, open your service → **Shell** (or run locally once with `DATABASE_URL` pointing to Neon):
   ```bash
   node dist/src/cli/provision.js --role admin --email you@example.com --name "Your Name" --phone 09171234567
   ```
2. Copy the one-time temporary password printed in the console.
3. Open `https://your-app.onrender.com/admin` and log in.
4. Immediately configure:
   - **Service areas** → Add `Poblacion` (`Monkayo`, `Davao de Oro`, fee `₱30`).
   - **Reports & settings** → Set your **Support mobile number** and **Facebook/Messenger URL**, and verify commission (`10%`), minimum order (`₱100`), and delivery fee cut (`₱5`).
   - **Users & staff** → Add your first dispatcher and riders.
   - **Stores** → Add your first partner stores (or share `https://your-app.onrender.com/partner` so stores can apply themselves!).

---

## Step 6: Build your signed release Android APK

1. Generate your permanent release keystore **once**:
   ```powershell
   .\scripts\make-keystore.ps1
   ```
   **Back up `android/kuhadala-release.jks` and `android/keystore.properties` immediately** to a USB drive or private Google Drive. If you lose them, you cannot ship updates over installed apps.
2. Add your live Render HTTPS URL to `android/local.properties` (note the trailing `/`):
   ```properties
   kuhadala.releaseApiBaseUrl=https://kuhadala-api.onrender.com/
   ```
3. Build the signed release APK:
   ```powershell
   cd android
   .\gradlew.bat assembleRelease
   ```
4. Your ready-to-share APK is at:
   ```
   android\app\build\outputs\apk\release\app-release.apk
   ```

---

## Step 7: Share & ship updates without the Play Store

1. Upload `app-release.apk` to Google Drive or GitHub Releases and pin the download link on your **Kuhadala Facebook Page**.
2. Install it directly on your pilot stores' and riders' phones during onboarding.
3. **When you release a new version later:**
   - Bump `versionCode` (e.g. `1` → `2`) and `versionName` in `android/app/build.gradle.kts`.
   - Rebuild `assembleRelease` with the same keystore and upload the new APK.
   - In `/admin` → **Reports & settings**, set **Latest Android versionCode** to `2` and paste the **Latest APK download URL**. Every user on version 1 will automatically see a `"New Kuhadala version available — Download"` banner at the top of the app!
