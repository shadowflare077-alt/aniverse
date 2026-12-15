# AniVerse

Anime and movie streaming platform:

- **Android app** — Kotlin + Jetpack Compose + Media3 (ExoPlayer)
- **Web app** — responsive player site at `/app`
- **Admin dashboard** — browser content management at `/admin`
- **Backend** — Node.js + Express + PostgreSQL + JWT + uploads + FFmpeg/HLS

The app name and API URL are configurable (see [Configuration](#configuration)).

---

## 1. Project structure

```
.
├── server/                 Node.js API + web app + admin dashboard
│   ├── src/
│   │   ├── index.js        Express app and routes
│   │   ├── db.js           PostgreSQL pool + schema (all tables)
│   │   ├── auth.js         JWT, bcrypt, roles, rate limit
│   │   ├── media.js        FFmpeg HLS transcoding (360p-1080p)
│   │   ├── seed.js         Demo catalog + admin account
│   │   └── routes/         auth, catalog, library, admin
│   ├── public/
│   │   ├── admin/          Admin dashboard (vanilla JS SPA)
│   │   ├── app/            User web app (vanilla JS + hls.js)
│   │   └── images/         Demo posters and banners
│   ├── storage/            Uploads + HLS output (runtime)
│   ├── test/smoke.mjs      End-to-end API test (43 checks)
│   └── Dockerfile
├── android/                Android Studio project (Kotlin + Compose)
│   └── app/src/main/java/com/aniverse/app/
│       ├── data/           models, Retrofit API, session store
│       ├── ui/screens/     Splash, Login, Register, Home, Explore,
│       │                   Details, Watchlist, Profile, Settings
│       ├── ui/viewmodel/   State holders
│       └── player/         Full-screen ExoPlayer (HLS, subtitles, speed)
└── docs/API.md             Full API reference
```

---

## 2. Quick start (backend)

Requirements: **Node.js 20 or newer** and a **PostgreSQL** database (local or free Neon).

```bash
cd server
cp .env.example .env      # set DATABASE_URL and secrets
npm install
npm start                 # creates tables + seeds demo content on first start
```

Open:

| URL | Purpose |
| --- | --- |
| http://localhost:4000/app/ | Web streaming app |
| http://localhost:4000/admin/ | Admin dashboard |
| http://localhost:4000/api/health | Health check |

First start seeds demo titles and the admin account:

```
admin@aniverse.app / Admin@12345
```

Change these in `.env` **before** the first start in production.

Run the test suite (needs a disposable PostgreSQL database; it clears the `public` schema):

```bash
cd server && TEST_DATABASE_URL=postgresql://user:pass@host/testdb npm test
```

---

## 3. Android app

### Open and build

1. Open the `android/` folder in Android Studio (Ladybug or newer).
2. Let Gradle sync (it downloads Gradle 8.10.2 via the included wrapper, AGP 8.7.3 and Compose).
3. Run on an emulator or a device.

Command line needs **JDK 17** and `ANDROID_HOME` (or `android/local.properties` with
`sdk.dir`). The Gradle wrapper is included, so no separate Gradle install is needed.

### Build an APK

```bash
cd android
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
```

### Build an App Bundle (AAB) for Google Play

```bash
cd android
./gradlew bundleRelease        # app/build/outputs/bundle/release/app-release.aab
```

### Install on a phone

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Signing (release)

Create `android/keystore.properties`:

```properties
storeFile=aniverse-release.jks
storePassword=...
keyAlias=aniverse
keyPassword=...
```

Create the keystore:

```bash
keytool -genkeypair -v -keystore android/aniverse-release.jks \
  -alias aniverse -keyalg RSA -keysize 2048 -validity 10000
```

`app/build.gradle.kts` picks the file up automatically. Without it, the release
build is unsigned.

### Connect the app to the backend

| Where the app runs | API URL |
| --- | --- |
| Emulator | `http://10.0.2.2:4000/` (default) |
| Physical phone, same Wi-Fi | `http://<your-computer-IP>:4000/` |

Set it in one of three ways:

1. `android/gradle.properties` → `apiBaseUrl=http://192.168.1.20:4000/`
2. Build flag → `./gradlew assembleDebug -PapiBaseUrl=http://192.168.1.20:4000/`
3. In the app → **Profile → Account settings → Server**, then save.

The network policy in `app/src/main/res/xml/network_security_config.xml` is
HTTPS-only by default. Plain HTTP is allowed only for local dev hosts:
`10.0.2.2`, `localhost` and `127.0.0.1`.

- Emulator: works as-is, because `10.0.2.2` is on the allow list.
- Physical phone on your Wi-Fi: add your computer's IP as one more
  `<domain>` entry in that file, or use an HTTPS server URL.
- Before a public release, delete the whole `domain-config` block, so all
traffic must use HTTPS.

### Android notes

- `minSdk 26` (Android 8.0), `targetSdk 35`
- Permissions: `INTERNET` and `ACCESS_NETWORK_STATE` only
- Deep links / push notifications (FCM) are **not** wired: they need a Firebase
  project and `google-services.json`. The API already stores notifications and
  the app shows them in the bell dialog.
- Player: HLS with adaptive quality, play/pause, ±10 s, seek bar, volume,
  playback speed, subtitles, audio track choice, next episode, autoplay and
  resume from the saved position.

---

## 4. Configuration

`server/.env` (copy from `.env.example`):

| Variable | Meaning |
| --- | --- |
| `PORT` | API port (default 4000) |
| `JWT_SECRET` | Token signing secret. **Required in production.** |
| `TOKEN_TTL` | Token lifetime (default `7d`) |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Seed admin account |
| `DATABASE_URL` | PostgreSQL connection string (**required**; Neon: include `?sslmode=require`) |
| `UPLOAD_DIR` | Video/image uploads (default `./storage/uploads`) |
| `HLS_DIR` | HLS output (default `./storage/hls`) |
| `EXPOSE_RESET_TOKEN` | `true` returns the reset code in the API response for testing. Set `false` in production. |

Android name and URL: `android/gradle.properties` → `appName`, `apiBaseUrl`.

---

## 5. Content and video pipeline

1. Open `/admin`, log in as an admin.
2. **Titles** → *New title*: name, description, poster, banner, year, genres,
   age rating, publish state.
3. **Seasons & Episodes** → add a season, then episodes with MP4 or HLS URLs.
4. **Uploads & HLS** → upload an MP4. Use *Transcode to HLS* to build
   360p/480p/720p/1080p renditions. FFmpeg writes `master.m3u8` and the app
   plays `/hls/<assetId>/master.m3u8`. Paste that URL into the episode.
5. Publish the title. Nothing is visible to users before publishing.

FFmpeg is **not** installed in this development environment, so transcoding
returns `FAILED` until you install it:

```bash
# Debian/Ubuntu
sudo apt install ffmpeg
# macOS
brew install ffmpeg
```

Without FFmpeg the player still works with progressive MP4 URLs.

Demo catalog episodes use public Blender Foundation open movies (CC BY) and a
public Mux HLS test stream. Replace them with content you are licensed to use.

---

## 6. Deployment

### Option A: Docker (FFmpeg included)

```bash
cd server
docker build -t aniverse .
docker run -d --name aniverse -p 4000:4000 \
  -e DATABASE_URL="postgresql://user:pass@host/dbname?sslmode=require" \
  -e JWT_SECRET="$(openssl rand -hex 32)" \
  -e ADMIN_PASSWORD="change-me-now" \
  -v aniverse-media:/app/storage \
  aniverse
```

### Option B: Render free web service + Neon Postgres (HTTPS)

1. Create a free PostgreSQL project on Neon and copy its connection string.
2. Push this repo to GitHub, then in Render choose **New → Blueprint** (uses
   `render.yaml`) or **New → Web Service** with Root Directory `server`, Runtime
   **Docker**, Instance Type **Free**, and name `aniverse-api-shadowflare077`.
3. Set environment variables: `DATABASE_URL` (Neon), `ADMIN_EMAIL`,
   `ADMIN_PASSWORD`, `JWT_SECRET` (auto-generated by the Blueprint),
   `EXPOSE_RESET_TOKEN=false`, `PUBLIC_BASE_URL`,
   `NODE_ENV=production`.
4. Check `https://<service>.onrender.com/api/health` → `{"status":"ok"}`.

Notes: the free instance sleeps after 15 minutes without traffic (first request
is slow). Its local disk is temporary — PostgreSQL holds all data, and uploads
should use external MP4/HLS URLs until object storage is added.

### Option C: VPS with Node + systemd

```bash
cd /srv/aniverse/server
npm install --omit=dev
sudo npm i -g pm2
pm2 start src/index.js --name aniverse
pm2 save
```

Then put Nginx in front (TLS, `/api`, `/media`, `/hls` with range support):

```nginx
server {
  server_name stream.example.com;
  client_max_body_size 5G;

  location / {
    proxy_pass http://127.0.0.1:4000;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
  }
  location /hls/ { alias /srv/aniverse/server/storage/hls/; add_header Cache-Control "public, max-age=60"; }
  location /media/ { alias /srv/aniverse/server/storage/uploads/; add_header Cache-Control "public, max-age=86400"; }
}
```

Add `types { application/vnd.apple.mpegurl m3u8; video/mp2t ts; }` so HLS files
are served with the correct MIME types.

### Scaling to millions of viewers

The code keeps storage behind `/media` and `/hls` URLs, so you can swap the
local disk for object storage + CDN without touching app code:

1. Upload to S3/R2/Supabase Storage instead of local disk (`routes/admin.js`
   `storage` config).
2. Run FFmpeg transcoding on a worker or a managed service (MediaConvert, Mux).
3. Put Cloudflare (or CloudFront) in front of the bucket and set the episode
   `hlsUrl` / `videoUrl` to the CDN URL.
4. Use a managed PostgreSQL plan when traffic grows (`db.js` is the only file
   that touches the database).

### Security checklist (already implemented)

- bcrypt password hashes, JWT auth, role-based admin checks on every `/api/admin` route
- Server-side file type and size validation (5 GB limit, MIME allow-list)
- Rate limiting per IP (600 requests/minute)
- Draft content hidden from public endpoints
- Users cannot change their own role or delete their own account from admin
- No video binaries inside the app or database
- Input validation on auth, progress, ratings and reports

Still to do for real production: HTTPS everywhere, `EXPOSE_RESET_TOKEN=false`
plus an email provider, backups, monitoring, and DRM if you need it.

---

## 7. Database schema

`server/src/db.js` creates these tables:

`users`, `profiles`, `genres`, `titles`, `title_genres`, `seasons`, `episodes`,
`watchlist`, `history`, `ratings`, `reports`, `notifications`, `media_assets`.

Key relations:

- `titles 1—N seasons 1—N episodes`
- `titles N—M genres` (through `title_genres`)
- `users 1—N profiles`; `history` and `watchlist` are scoped per profile
- `episodes.subtitles` and `episodes.audios` are JSON arrays
- `media_assets` tracks uploads and HLS status (`UPLOADED → PROCESSING → READY/FAILED`)

---

## 8. What was verified

- `cd server && npm test` → **43/43 checks passed** (auth, reset password,
  catalog filters, search, watchlist, progress/resume, recommendations, ratings,
  reports, admin permissions, admin CRUD, draft hiding, static assets).
- Backend starts and serves `/app`, `/admin`, `/images`, `/media`, `/hls`.
- Web app and admin dashboard were driven in a real browser: register, home
  rows, details modal, HLS playback, admin login, stats, titles and episodes.
- **Android builds**: debug APK, release APK and release AAB all build
  (`./gradlew assembleDebug assembleRelease bundleRelease`).
  - `app/build/outputs/apk/debug/app-debug.apk` (14.4 MB, `com.aniverse.app.debug`)
  - `app/build/outputs/apk/release/app-release.apk` (2.4 MB, minified, signed)
  - `app/build/outputs/bundle/release/app-release.aab` (5.9 MB, signed, for Google Play)
  - `apksigner verify` → signed by `CN=AniVerse`; `jarsigner -verify` on the AAB → `jar verified`.
- **The release APK ran on an emulator** (Android 9, API 28, 480x800).
  Screens verified with screenshots: splash, login, home, details, player.
  The player decoded the sample MP4 and saved progress; autoplay moved from
  episode 1 to the next episode by itself.
- The AAB was **not** uploaded to Google Play. It is signed with a local
  keystore: `android/aniverse-release.jks`, passwords in
  `android/keystore.properties` (both git-ignored). Keep them safe: without them
  you cannot update the app on Play.

### Android toolchain that built the APK

No Android SDK is preinstalled in this VM. The build used:

| Tool | Version | Location |
| --- | --- | --- |
| Temurin JDK | 17.0.21 | `tools/jdk` |
| Android command-line tools | 13114758 | `tools/android-sdk/cmdline-tools/latest` |
| SDK platform / build-tools | android-35 / 35.0.0 | `tools/android-sdk` |
| Gradle | 8.10.2 (wrapper) | `android/gradlew` |

On a 4 GB machine, `android/gradle.properties` keeps Gradle at `-Xmx1400m`
and runs the Kotlin compiler in-process. A larger heap is faster on a normal PC.

Emulator used for the screenshot check (this VM has no KVM, so it runs software
emulation, which is slow):

```bash
sdkmanager "emulator" "system-images;android-28;default;x86_64"
avdmanager create avd -n aniverse28 -k "system-images;android-28;default;x86_64" -d pixel_2
ANDROID_I_WANT_MY_TCG=yes emulator -avd aniverse28 -no-window -no-audio -no-boot-anim \
  -gpu swiftshader_indirect -accel off -cores 4
adb install -r android/app/build/outputs/apk/release/app-release.apk
```

The Android 11 (API 30) Google image crash-looped under software emulation, so the
lighter Android 9 AOSP image was used.

Two real bugs were found and fixed during device testing:

1. Reading and writing the session (DataStore) on the main thread could block the
   UI and cause an ANR. It now loads in the background and the UI waits for it.
2. On small screens the featured banner pushed `Watch now` / `Details` under the
   bottom navigation bar. The banner height is now responsive and the buttons
   are compact.

A later code review fixed more real-phone problems:

- The player now pauses when the app goes to the background and asks for audio
  focus (it also pauses when headphones are unplugged).
- Playback progress is saved on an app-level scope, so the last save is not lost
  when the player screen closes.
- The session token is no longer included in Android cloud backups; an expired
  token (HTTP 401) logs the user out.
- Bottom-tab navigation keeps a correct back stack, so Back returns to Home.
- "Watch now" becomes "Resume" and continues from the last watched episode.
- The banner no longer auto-advances while the user is swiping it.
- Removed dead code: the unused search-suggest API, unused models, an unused
  `isAdmin` helper and one single-colour file. The empty "Browse by genre"
  chips on Home are gone.

After the review, `./gradlew assembleRelease bundleRelease` passes again and the
APK was installed on the emulator: Home, Details (`Resume`) and the player were
checked, with no crash in logcat.

A 1080x1920 check found one more crash: the API returned one history row for
each watched episode, so the same show appeared twice in "Continue watching"
and Compose threw `Key "cw-4" was already used`.

- Server fix: the home and history queries now return one row per title, taken
  from the newest history row (`server/src/routes/catalog.js` and
  `server/src/routes/library.js`). The smoke test covers this case.
- The app now uses the server response as-is: no client-side dedupe is needed.

Home, Details and the player then passed on a 1080x1920 screen (420 dpi).

---

## Ads and premium

The app has one banner slot on Home and a premium screen. Both are set in
`android/app/src/main/java/com/aniverse/app/data/Monetization.kt`:

- `ADS_ENABLED` turns the slot on or off.
- `SUPPORT_UPI_ID`, `SUPPORT_UPI_NAME` and `SUPPORT_EMAIL` are where premium money goes.
  Change them to your own before a public build.
- `plans` holds the price list (monthly ₹99, yearly ₹799 by default).

Ads use Google AdMob. The build defaults to Google's test IDs, so a debug or
test build shows a "Test Ad" banner only. For real ads, create an AdMob account
and build with your own IDs:

```bash
cd android
./gradlew assembleRelease bundleRelease \
  -PadmobAppId=ca-app-pub-XXXXXXXX~YYYYYYYY \
  -PadmobBannerUnitId=ca-app-pub-XXXXXXXX/ZZZZZZZZ
```

Premium is checked on the server, not on the device. The app cannot turn it on
by itself. The steps are:

1. The app calls `POST /api/premium/start` with `{ "plan": "monthly" }`. The
   server makes an order with a short code, for example `AV-7K2QPD`.
2. The app opens the UPI app. The order code goes in the payment note.
3. The user enters the UPI reference (UTR) number in the app, which calls
   `POST /api/premium/claim`. The order becomes `CLAIMED`.
4. An admin checks the money in the bank or UPI app, then opens
   **Admin → Payments** and taps **Mark paid**. That sets `users.premium_until`
   for the account.
5. The app calls `GET /api/premium/status` at start and on login. It hides the
   banner only when the server says the paid period is running.

Server endpoints for admins: `GET /api/admin/premium/orders?status=CLAIMED` and
`PATCH /api/admin/premium/orders/:id` with `{ "status": "PAID" }` or
`{ "status": "REJECTED" }`. Orders live in the `premium_orders` table.

Logging out clears premium on the device. The same account gets it back from the
server on the next login.
