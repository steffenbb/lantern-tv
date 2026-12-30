# Releases and in-app updates

The Lantern apps are sideloaded, never on Google Play, and nothing builds on
GitHub. A build is made in a Claude Code cloud session (the lead's) with
`scripts/lantern/publish.sh`, signed with the key that is already on the
devices and uploaded straight to lantern-tv-api; the apps find the new build
themselves and offer it.

```
cloud session: scripts/lantern/publish.sh
   key from lantern-tv-api's escrow (GET /v1/app/signing-key) when not local
   build phone + TV, arm64-v8a / armeabi-v7a / universal
   POST /v1/app/releases            ◄── the session's network proxy adds X-Release-Key
                          │
                          ▼
                 lantern-tv-api  /data/releases/{phone|tv}/{abi}/{versionCode}.apk (+ .json)
                          ▲
   app start, every 12 h, │ GET /v1/app/{platform}/latest?abi=&current=
   resume when due        │ GET /v1/app/{platform}/{versionCode}/{abi}.apk
                          │ POST /v1/app/started  (once per version, after Hjem loaded)
                          │
                 Lantern app: "Ny version (1.261226.1530) klar" → Opdater → download,
                 SHA-256 check → Android's installer → "Opdater?" → done
```

## Publishing

From the repository root, in a session whose environment has the release
key saved (below):

```sh
scripts/lantern/publish.sh                      # debug build, notes from the commits
scripts/lantern/publish.sh "Hurtigere TV-start" # your own notes (one line a change)
scripts/lantern/publish.sh --release            # an R8 release build (see below)
scripts/lantern/publish.sh --dry-run            # build and check, print the plan, no network
scripts/lantern/publish.sh --no-build           # upload what is built (after a failed upload)
```

The script:

1. Makes sure it has the signing key. It uses `~/.android/debug.keystore`
   when present; otherwise it fetches the key from lantern-tv-api's escrow
   into a 0600 temporary file (the proxy adds the release key; the script
   never sends one itself). Either way it checks with `keytool` that the
   key's **certificate** SHA-256 is the devices' one
   (`<your-signing-cert-sha256>`; override with `LANTERN_CERT_SHA256`, empty
   to skip) and refuses anything else. For a debug build a fetched key is
   installed as `~/.android/debug.keystore` (debug builds sign with that);
   for a release build it is handed to Gradle as `SILO_RELEASE_KEYSTORE` and
   deleted when the script ends.
2. Picks the version from the clock (UTC): base = minutes since
   2026-01-01 00:00 + 1000, phone = base × 2, TV = base × 2 + 1 (the build
   files' scheme, through the Gradle properties `siloVersionCode` and
   `siloVersionName`), name `1.<yyMMdd.HHmm>`, e.g. `1.261226.1530`. Every
   build is higher than the one before and than the debug builds (2/3) the
   devices ran before the updater.
3. Builds `:androidApp:assemble<Type> :androidTvApp:assemble<Type>`
   (`--max-workers=2`), checks every APK's versionCode and signing
   certificate (`aapt2`, `apksigner`), then uploads phone and TV, each
   arm64-v8a, armeabi-v7a and universal last, with the commit it was built
   from. Each upload is retried, must answer 2xx and must come back with the
   APK's SHA-256.
4. Release notes: the argument, else the commit subjects (at most 30) since
   the commit of the newest build on lantern-tv-api (`GET /v1/app/releases`)
   or, failing that, the last commit this clone published
   (`.git/lantern-last-published`), else the last 10 subjects. Write commit
   subjects for the people who use the apps: they are what the dialog shows.

Publishing the same versionCode again replaces that build; every run makes
a new versionCode, so a rerun is a new build. `--no-build` retries the upload
of the APKs already built (same versionCode) after a network failure.

## Secrets

There are two, and neither ever goes through a chat or the repository:

- **The release key**, `RELEASE_UPLOAD_SECRET`: a long random string
  (`openssl rand -hex 32`). It is set in **your host → lantern-tv-api →
  Environment** as `RELEASE_UPLOAD_SECRET`, and saved as the cloud
  environment's network secret for host `your-lantern-api.example.com` with
  header `X-Release-Key` (the session asks for it with the secure
  credential form; nothing is typed into the chat). The proxy adds the header
  to every HTTPS request from the session to that host. Without
  `RELEASE_UPLOAD_SECRET` on your host the publisher routes answer 404.
- **The signing key**: the debug keystore of the machine whose builds are on
  the devices (alias `androiddebugkey`, store and key password `android`,
  certificate SHA-256 ``).
  Android installs an update only when it is signed with the same key as
  the installed app; losing it means every device must uninstall and
  install again (losing the app's data). It is kept in **escrow on
  lantern-tv-api** (`$DATA_DIR/signing/keystore.jks`, 0600 on the volume),
  readable only with the release key, so a fresh session can sign builds.

### Putting the key into escrow (once)

From a machine that has the key (the owner's, or a session that already has
`~/.android/debug.keystore` with the right certificate):

```sh
# In a session with the network secret saved (checks the certificate first):
scripts/lantern/publish.sh --escrow-key
# Or from the owner's own machine:
curl -fsS -X PUT -H "X-Release-Key: $RELEASE_UPLOAD_SECRET" \
  -H 'Content-Type: application/octet-stream' \
  --data-binary @"$HOME/.android/debug.keystore" \
  https://your-lantern-api.example.com/v1/app/signing-key
```

The same key again is a no-op (200); a different key is refused (409) unless
`?replace=true` (`--replace-key`), so the escrow can't be overwritten by
mistake. `GET /v1/app/signing-key/sha256` gives the file's SHA-256 for a
check. The service logs only that hash, never the bytes. The key lives on
the your host volume: keep the owner's own copy too.

## Retention: newest and known good

lantern-tv-api keeps, per platform and ABI, only

- the **newest** build (what `latest` offers), and
- the newest **known-good** build: one that at least one device reported as
  started fine.

Everything older is deleted after each upload and each report. An app
reports `POST /v1/app/started` {platform, abi, versionCode} once per
installed versionCode, after Hjem first showed a page without a failure
(`AppUpdater.onHomeLoaded`, remembered in the app's preferences; a failed
report is tried at the next launch). The server marks that versionCode good
for every ABI of the platform (they are one build), and ignores versions it
doesn't hold (local builds). `GET /v1/app/releases` (release key) lists what
is held, with `good` and `commit`.

### When the newest build is broken

The devices only move up: Android never installs a lower versionCode over a
higher one, and `latest` always offers the newest. So:

- **Fix forward** (the usual way): revert or fix the commit and publish
  again; the new build has a higher versionCode and replaces the broken one
  as newest. A device that still starts updates by itself (or with "Søg efter
  opdatering").
- **A build that crashes before Hjem** can't update itself (and never
  reports good). Publish the fix, then on each affected device uninstall
  and install it by hand (download it with the release key:
  `GET /v1/app/{platform}/{versionCode}/{abi}.apk`, or `--dry-run`'s APKs
  from `androidApp/build/outputs/apk/…` / `androidTvApp/…`), or install the
  kept known-good APK the same way after an uninstall (app data is lost on
  uninstall either way).
- Because a broken build never becomes good, the last good one stays on the
  server until a newer build is reported good.

## Release or debug builds

Builds are **debug** by default for now, the same kind the devices ran
before, so a broken R8 build can't reach a device through the updater.
Release builds are ready (`--release`): R8 (minify + resource shrinking)
halves the APKs (phone arm64-v8a: 45 MB instead of 94 MB; universal: 91 MB
instead of 140 MB) and makes the apps noticeably faster on 2 GB TVs
(debuggable apps run without most ART optimisations and with Compose's debug
checks).

R8 breakage only shows at run time. What was checked before choosing it:

- `proguard-rules.pro` keeps the generated serializers and companions of
  every `@Serializable` class under `io.github.steffenbb.lanterntv.**` (lantern-tv-api's wire
  models in `io.github.steffenbb.lanterntv.api.model`, compiled into the apps, and the app's own),
  as it already did for Silo's models, and keeps the wire models' names.
  Koin view models, Ktor's OkHttp engine, Coil, Media3 FFmpeg, BouncyCastle,
  Room and enums were already covered there.
- `:androidApp:assembleRelease` and `:androidTvApp:assembleRelease` build
  cleanly with R8 (no missing-class errors); the R8 mapping shows the
  `io.github.steffenbb.lanterntv` serializers kept (`build/outputs/mapping/release/mapping.txt`).

Not checked: a run on a device. Before relying on it, install one release
build by hand and go through sign-in, Hjem, a title page, playback, search
and "Søg efter opdatering". Going from release back to debug is an ordinary
update (the versionCode still rises).

## What the owner sets up

1. **your host → lantern-tv-api → Environment:** `RELEASE_UPLOAD_SECRET` = a
   long random string. The service keeps builds under `DATA_DIR` (default
   `/data`, the persistent volume); at most 2 builds × 3 ABIs × 2 apps, about
   0.6 GB of debug APKs (release: about half).
2. **The cloud environment's network secret** for host
   `your-lantern-api.example.com`, header `X-Release-Key`, the same value
   (through the session's secure credential form, or the environment's
   settings). Sessions on that environment can then publish.
3. **The signing key in escrow**, once (above).
4. **Each device, once:** install one build that has the updater (and, to
   take part in "known good", one that has the start report: any build from
   this change on). The first update asks Android for permission to install
   apps from Lantern ("Installer ukendte apps"): the dialog's "Åbn
   Indstillinger" opens that screen, and the update carries on when you come
   back. On some TVs that screen doesn't exist per app; then Settings →
   Security (or Apps) → Unknown sources, and allow Lantern.

The GitHub workflow and its secrets (`LANTERN_KEYSTORE_B64`, …) are gone;
the repository's GitHub secrets can be deleted.

## How the app updates itself

`io.github.steffenbb.lanterntv.core.update` (`:lantern`):

- `AppUpdater` checks when the app's first screen shows, every 12 hours while
  it runs, and on resume when 12 hours have passed (a failed check is tried
  again after an hour). It asks for the platform (`tv` when the app requires
  `android.software.leanback`, else `phone`) and the device's primary ABI
  (`arm64-v8a`, `armeabi-v7a`, else `universal`); the server answers with
  that ABI's build or the universal one, whichever is newer. Checks need a
  signed-in profile (the routes use the app's normal sign-in).
- The dialog (phone: over the tabs; TV: a focused dialog over the shell)
  shows the version, size and notes with **Opdater** and **Senere**.
  "Senere" hides offers for 24 hours. **Søg efter opdatering** (phone: Min
  side; TV: the profile menu, with the installed version) checks at once,
  past the snooze, and says "Du har den nyeste version" when there is
  nothing newer.
- Opdater downloads the APK to the app's cache (`lantern-updates/`) with
  progress, checks its size and SHA-256 (a mismatch is deleted and never
  installed), and writes it into a `PackageInstaller` session. Android shows
  its own confirmation; after the first self-update Android 12+ may skip it,
  because the app is then its own installer. If the person cancels, the offer
  comes back. Downloads of installed versions are removed at start.
- Once Hjem has shown a page without a failure, `AppUpdater.onHomeLoaded`
  reports the installed versionCode to `POST /v1/app/started`, once per
  version (see Retention).
- Without the install permission the dialog asks for it, opens
  `ACTION_MANAGE_UNKNOWN_APP_SOURCES` for the app (falling back to the
  security settings, then Settings) and resumes the install on return.

`REQUEST_INSTALL_PACKAGES` is in both apps' manifests; the session's result
comes back to `UpdateInstallReceiver` (in `:lantern`'s manifest, not
exported).

## Server routes

See `api/README.md`: `POST /v1/app/releases`, `GET /v1/app/releases`,
`PUT`/`GET /v1/app/signing-key`, `GET /v1/app/signing-key/sha256`,
`GET /v1/app/{platform}/latest`, `GET /v1/app/{platform}/{versionCode}/{abi}.apk`,
`POST /v1/app/started`.

## Trying it by hand

`scripts/lantern/publish.sh --dry-run` builds and checks without the
network. A single APK by hand (from a machine that has the release key):

```sh
curl -fsS -H "X-Release-Key: $RELEASE_UPLOAD_SECRET" \
  --form-string platform=phone --form-string abi=arm64-v8a \
  --form-string versionCode=2100 --form-string versionName=1.100 \
  --form-string notes="Test" -F "apk=@androidApp-arm64-v8a-debug.apk" \
  https://your-lantern-api.example.com/v1/app/releases
```

Then "Søg efter opdatering" in the app.

## Update (27 Dec 2026): release builds by default

`scripts/lantern/publish.sh` now builds R8 release APKs unless `--debug` (or
`BUILD_TYPE=debug`) is given: about 40 MB a device instead of 90, and faster.
They are signed with the same key as before (`~/.android/debug.keystore`, the
certificate the devices already have), so they install over the debug builds.
Checked in the first release APK: every `io.github.steffenbb.lanterntv` serializer kept (119),
the YouTube bridge's `state`/`error` with their `@JavascriptInterface`, and the
update receiver. If a release build ever misbehaves, `--debug` publishes the
same commit as a debug build.
