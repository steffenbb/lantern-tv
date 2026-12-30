# Lantern TV

An open-source streaming-style **Android Phone**, **Android TV**, and **Kotlin Ktor BFF** client built on top of [Silo Media Player (`Silo-Server/silo-android`)](https://github.com/Silo-Server/silo-android), designed to pair with the rest of the **Lantern** suite for Silo Media Server:

- **Lantern TV** (this repo) — Android Phone & TV apps + `lantern-tv-api` BFF (`ghcr.io/steffenbb/lantern-tv-api`)
- **[Lantern Track](https://github.com/steffenbb/lantern-track)** — Tracking, taste engine, DuckDB 2.0 catalog, mood search, and recommendation backend
- **[Lantern Books](https://github.com/steffenbb/lantern-books)** — E-book & audiobook companion client
- **[Lantern Bridge](https://github.com/steffenbb/lantern-bridge)** — Real-time Silo ↔ Lantern Track sync bridge

> **Note:** Lantern TV does **not** ship prebuilt APKs. Build and sign the Phone and TV apps yourself using the instructions below. Prebuilt multi-arch Docker images are published only for the **`lantern-tv-api`** BFF service (`ghcr.io/steffenbb/lantern-tv-api`).

> **Disclaimer:** "Silo" and "Silo Media Player" are trademarks of their respective owners. Lantern TV is an independent, unofficial project and is not affiliated with or endorsed by Silo Media Server.

---

## Screenshots

*Illustrative mock-data UI previews generated with fictional titles and artwork (no copyrighted posters or real user data).*

<p align="center">
  <img src="docs/screenshots/lantern-tv-icon.jpg" width="96" alt="Lantern TV icon" />
</p>

### Android TV — Home
![Lantern TV Home (mock data)](docs/screenshots/tv-home.jpg)

### Android TV — Title Detail (Ratings, Awards & Franchise)
![Lantern TV Title Detail (mock data)](docs/screenshots/tv-title-detail.jpg)

### Android Phone — Home, Pick 3 & Mood Chips
<p align="center">
  <img src="docs/screenshots/phone-home.jpg" width="320" alt="Lantern TV Phone Home (mock data)" />
</p>

---

## Highlights

- **Streaming-style discovery rows** across Home, Movies, Shows, and New (powered by Lantern Track's DuckDB 2.0 catalog, BroadCF cold-start, lexical BM25 + dense RRF search, and GenPage row-sequence optimization).
- **Anti-paralysis discovery:** *Pick 3* quick chooser, *Surprise me*, explainable removable mood search chips, and in-session realtime pivot.
- **Rich detail pages:** ratings strip (IMDb / critics / audience / TMDB / Trakt), director & writers/creators, awards highlights, clickable franchise/collection cards, backdrop gallery, and episode downloads.
- **Social & custom lists:** friends activity and taste match, AI-assisted lists with Home toggle, and synced playlists.
- **Full playback & accessibility:** inherits Silo Media Player's Media3 + libass playback stack, swipe volume/brightness gestures on mobile, and configurable primary/secondary subtitle languages (with automatic rewind subtitles).
- **Companion BFF (`api/`):** lightweight Kotlin Ktor service exposing cached page/title/search/social endpoints (`ghcr.io/steffenbb/lantern-tv-api`).

---

## Repository Structure

| Path | Description |
| --- | --- |
| `androidApp/` | Android Phone & Tablet app (`applicationId = io.github.steffenbb.lanterntv`) |
| `androidTvApp/` | Android TV / Google TV app (`applicationId = io.github.steffenbb.lanterntv`) |
| `lantern/` | Shared Lantern core module (networking, repositories, design tokens, strings) |
| `lantern-phone/` | Lantern Phone UI screens & navigation |
| `lantern-tv/` | Lantern TV D-pad UI screens & navigation |
| `api/` | Kotlin Ktor BFF server (`lantern-tv-api`) + shared wire models (`:model`) |
| `branding/` | Brand resource overrides generated from upstream Silo catalog (`scripts/branding/brand_strings.py`) |
| `shared/`, `android-shared/`, `libass-bridge/` | Upstream Silo shared modules & subtitle bridge |

---

## How to Build (Android Apps)

No APKs are committed or attached to GitHub Releases. To build locally:

### Prerequisites

- **JDK 21** (Android apps and BFF `api/`)
- **Android SDK** (compile/target SDK configured in `build.gradle.kts`, with `build-tools` installed)
- `ANDROID_HOME` (or `sdk.dir=...` in `local.properties`)

### 1. Configure your BFF URL

Pass your self-hosted `lantern-tv-api` URL via Gradle property or environment variable:

```bash
export LANTERN_API_URL="https://your-lantern-api.example.com"
```

*(Or pass `-Plantern.apiUrl=https://your-lantern-api.example.com` directly to `./gradlew`.)*

### 2. Create a Signing Keystore

For release builds (and consistent in-place upgrades on your devices), generate your own keystore and **never commit it**:

```bash
keytool -genkeypair -v \
  -keystore lantern-release.jks \
  -alias lantern \
  -keyalg RSA -keysize 4096 -validity 10000
```

Export the signing variables read by `androidApp/build.gradle.kts` and `androidTvApp/build.gradle.kts`:

```bash
export SILO_RELEASE_KEYSTORE="$PWD/lantern-release.jks"
export SILO_RELEASE_KEYSTORE_PASSWORD="your-keystore-password"
export SILO_RELEASE_KEY_ALIAS="lantern"
export SILO_RELEASE_KEY_PASSWORD="your-key-password"
```

### 3. Build Phone & TV APKs

```bash
# Debug builds
./gradlew :androidApp:assembleDebug :androidTvApp:assembleDebug

# Release builds (R8)
./gradlew :androidApp:assembleRelease :androidTvApp:assembleRelease \
  -Plantern.apiUrl="https://your-lantern-api.example.com"
```

Outputs are written under:
- `androidApp/build/outputs/apk/`
- `androidTvApp/build/outputs/apk/`

Verify signatures (and 16 KB ELF page alignment) with Android build-tools:

```bash
apksigner verify --print-certs androidApp/build/outputs/apk/release/*.apk
zipalign -c -P 16 4 androidApp/build/outputs/apk/release/*.apk
```

### 4. Run Tests

```bash
# BFF API tests
(cd api && ./gradlew test)

# Android unit tests
./gradlew :lantern:testDebugUnitTest :lantern-phone:testDebugUnitTest :lantern-tv:testDebugUnitTest
```

---

## Deploying the BFF (`lantern-tv-api`)

Pull the multi-arch image (`linux/amd64`, `linux/arm64`) from GitHub Container Registry:

```bash
docker run -d \
  --name lantern-tv-api \
  -p 8080:8080 \
  -v lantern_api_data:/data \
  -e SILO_URL="https://your-silo-server.example.com" \
  -e LANTERN_TRACK_URL="https://your-lantern-track.example.com" \
  -e APP_API_SECRET="replace-with-random-secret" \
  -e RELEASE_UPLOAD_SECRET="replace-with-another-random-secret" \
  ghcr.io/steffenbb/lantern-tv-api:latest
```

See [`api/README.md`](api/README.md) for all endpoints and configuration options.

---

## Required Secrets & Configuration

### BFF Server (`lantern-tv-api`)

| Variable | Required | Description |
| --- | --- | --- |
| `SILO_URL` | Yes | Base URL of your Silo Media Server (alias: `SILO_SERVER_URL`) |
| `LANTERN_TRACK_URL` | Yes | Base URL of your Lantern Track instance (alias: `TRACKLANTERN_URL`) |
| `APP_API_SECRET` | Yes | Shared secret matching Lantern Track's `APP_API_SECRET` |
| `RELEASE_UPLOAD_SECRET` | Optional | Bearer secret enabling admin rebuild/status and self-hosted updater endpoints |
| `DATA_DIR` | Optional | Persistent data directory inside container (default: `/data`) |
| `PORT` | Optional | HTTP listen port (default: `8080`) |
| `APP_COMMIT` | Optional | Commit SHA exposed on the health endpoint |

### Android Build / CI (if you fork and build your own APKs)

| Secret / Property | Required | Description |
| --- | --- | --- |
| `LANTERN_API_URL` / `-Plantern.apiUrl` | Yes | Public HTTPS URL of your `lantern-tv-api` BFF |
| `SILO_RELEASE_KEYSTORE` | For signed releases | Path to your `.jks` / `.keystore` file |
| `SILO_RELEASE_KEYSTORE_PASSWORD` | For signed releases | Keystore password |
| `SILO_RELEASE_KEY_ALIAS` | For signed releases | Key alias inside the keystore |
| `SILO_RELEASE_KEY_PASSWORD` | For signed releases | Private key password (defaults to keystore password) |

Never commit keystores, `.env` files, or API secrets.

---

## License & Attribution

- Licensed under **GNU Affero General Public License v3.0 (AGPL-3.0)** with the **Platform Distribution Exception** — see [`LICENSE`](LICENSE) and [`PLATFORM-EXCEPTION.md`](PLATFORM-EXCEPTION.md).
- Builds upon **[`Silo-Server/silo-android`](https://github.com/Silo-Server/silo-android)** and its third-party libraries — see [`NOTICE`](NOTICE), [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md), and [`TRADEMARK.md`](TRADEMARK.md).
- All brand overrides for Lantern TV live under `branding/res/` and can be regenerated cleanly via `python3 scripts/branding/brand_strings.py`.
