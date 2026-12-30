# lantern-tv-api

The Lantern apps' one API. It puts screens together from Lantern Track (rows,
the catalog, recommendations) and Silo (live state), so the apps never talk to
more than one service for browsing. Video streams straight from Silo.

- `model/`: the wire models, shared with the Android apps (`io.github.steffenbb.lanterntv.api.model`).
- `server/`: the Ktor service.

```sh
./gradlew test                 # all tests
./gradlew :server:run          # http://localhost:8080/health/live
docker build -t lantern-tv-api . # the image your container host builds
```

Runs on your container host as `lantern-tv-api` (build context `api`, Dockerfile `api/Dockerfile`).

## Settings

| Env | Default | What |
| --- | --- | --- |
| `SILO_URL` | `https://silo.example.com` | Silo (alias: `SILO_SERVER_URL`); the service calls `/api/v2` as the app's own user, never admin paths. |
| `LANTERN_TRACK_URL` | `http://lantern-track:8000` | Lantern Track (alias: `TRACKLANTERN_URL`); the service calls `/api/app/v1/`. |
| `APP_API_SECRET` | (unset) | Bearer for Lantern Track's app API (the same value as Lantern Track's `APP_API_SECRET`). |
| `SILO_RPS` | `5` | Silo calls a second per user (token bucket; burst `SILO_BURST`, default the same). At most `SILO_MAX_CONCURRENT` (3) calls at once per user. |
| `PORT` | `8080` | |
| `DATA_DIR` | `/data` | Files the service keeps (your container host's persistent volume): app builds under `releases/`. |
| `RELEASE_UPLOAD_SECRET` | (unset) | The release key: the publisher sends it in `X-Release-Key` (or as a bearer) to upload app builds and use the signing-key escrow (`/v1/app/releases`, `/v1/app/signing-key`). Unset: those routes answer 404. The same value is saved as the build session's network secret for this host (docs/lantern/releases.md). |
| `APP_DIAG_USERS` | (unset) | Silo logins (comma separated, or `*`) whose apps send diagnostics (`GET /v1/app/flags`). Unset: off. |

## Signing in

The apps send their own Silo session: `Authorization: Bearer <Silo access
token>`, `X-Profile-Id`, `X-Profile-Token` for a PIN profile, and optionally
`X-Client-Family: tv|mobile|tablet` (default mobile) and `Accept-Language`
(Danish unless English comes first). The service asks Silo who that is
(`/account/me`, `/profiles`) and keeps the answer 5 minutes in memory, keyed by
the token's SHA-256 and the profile; tokens are never logged or written down.
Lantern Track knows the primary profile as the Silo login and any other profile
as `login#Profile`; every call to Lantern Track also names the stable Silo
profile id as `profile_id` (query parameter, and in POST bodies beside
`silo_username`), which Lantern Track matches on when it knows it.

A PIN-protected profile (`has_pin`) needs `X-Profile-Token`: without one, or
with one Silo refuses (checked with a profile-scoped call, `GET
/progress?limit=1`), the answer is 403 `profile_verification_required`. The
identity cache key includes the profile token's SHA-256.

Errors are `{"error": "<code>"}`: 401 `unauthorized` (no token, or Silo refused
it), 400 `missing_profile`, 403 `unknown_profile`, 404 `not_found` /
`unknown_page` / Lantern Track's own code (`unknown_user`, `unknown_row`,
`unknown_title`), 403 `profile_verification_required`, 400 `bad_sort` /
`bad_filter` / `bad_cursor` / `bad_request`, 502 `upstream_unavailable`, 503
`silo_busy`, 504 `upstream_timeout`. Answers leave out fields at their default
values (the apps decode with the same models, so a missing field is its
default). Every
answer has an `X-Request-Id` (the app's own, or a new one), also in the log.

## Routes

All JSON, in the shared models (`model/`).

| Route | Answer |
| --- | --- |
| `GET /v1/pages/{home\|movie\|tv\|new}` | `Page`: Lantern Track's hero and rows; on home a first `continue` row from Silo's continue watching. Silo's live state (progress, `watched`, `watchlist`, `4k`/`hdr`/`dolby_vision` badges, logo, thumbhash) is laid over the hero and the first 6 rows. `ETag` + `If-None-Match` → 304; `Cache-Control: private, max-age=30`. A row with a full page of cards (30) has an `itemsCursor` for `/v1/rows`. When Lantern Track fails, the profile's last page from it (kept 12 h) is used: `X-Page-Stale: 1`, `ttlSeconds` 30. With none held, 503 `PartialPage` `{"error":"upstream_unavailable","partial": Page}` (continue watching only; the app keeps a page it holds and never stores the partial one); 502 when there is not even that. Repeat asks are cheap: each profile's page is kept encoded with its ETag for 30 s while Lantern Track's page, continue watching (20 s), the overlay and previews are unchanged; Lantern Track's `page/version` is asked at most every 15 s. |
| `GET /v1/rows/{rowId}?page=&sort=&cursor=&limit=` + filters | `BrowsePage`: the whole row (≤ 200 cards) sorted, filtered and paged here, with facets over the unfiltered row. `rowId=continue` browses Silo's continue watching. |
| `GET /v1/catalog/{movie\|tv}?sort=&cursor=&limit=` + filters | `BrowsePage` (`rowId` `catalog:movie` / `catalog:tv`): every film or series the profile can see in Silo, from Lantern Track's copy, a page at a time (below). `ETag` + `If-None-Match` → 304. |
| `GET /v1/catalog/{movie\|tv}/genres` | `Genres`: each genre's name (Danish on Danish answers), count, a tile backdrop (w780) and colour, most titles first. |
| `GET /v1/people/{tmdbPersonId}[?limit=]` | `PersonPage`: photo (w342), biography, what they are known for, birth year, whether the user follows them in Lantern Track, and rows (`person:<id>:actor` / `director` / `writer`) of their titles in the profile's Silo, newest first, `limit` (default 20, at most 100) cards each, Silo's live state laid over. 404 `unknown_person`. |
| `POST /v1/people/{tmdbPersonId}/follow` `{"follow":true\|false}` | `FollowState` `{"ok":true,"following":…}`: follows the person in Lantern Track (as the website's button; titles by them that come to Silo become alerts). Forgets their cached page. 404 `unknown_person`. |
| `GET /v1/titles/{id}` | `TitleDetail`: Lantern Track's title (taste, friends, cast, more like this) and Silo's (logo, backdrops, trailer, progress, what to play, seasons), fetched side by side; either may be missing. 404 only when both say not found. |
| `GET /v1/titles/{id}/seasons/{n}` | `SeasonEpisodes` with each episode's progress. |
| `GET /v1/titles/{id}/why[?ai=1]` | `Why`. |
| `POST /v1/feedback` `{"action","contentId"?,"rowId"?,"value"?}` | `{"ok":true}`; actions `not_for_me`, `undo_not_for_me`, `rate` (value 0–10), `watchlist_add`, `watchlist_remove`, `seen`, `not_now` (all with `contentId`), and `fewer_row` / `undo_fewer_row` with `rowId` ("Færre som denne række": that row's kind goes to the bottom of the pages for 30 days; asked twice, it is left out; 400 `missing_row_id` without one). Forgets the user's cached pages, rows and catalog pages. |
| `POST /v1/events` `{"impressions":[{"row","ids"}],"opened"?:{"row","id"}}` | 202 `{"ok":true}`; sent on to Lantern Track in the background (at most 200 ids). |
| `GET /v1/search?q=` / `GET /v1/mood?q=[&type=movie\|tv]` | `SearchResults` (`items`: cards). |
| `GET /v1/me` | `Me`: login, profile, the Lantern Track user name and whether Lantern Track knows it. |
| `POST /v1/app/releases` (multipart) | Publisher only, release key in `X-Release-Key` or `Authorization: Bearer` (404 while `RELEASE_UPLOAD_SECRET` is unset, 401 otherwise): fields `platform` (`phone`\|`tv`), `abi` (`arm64-v8a`\|`armeabi-v7a`\|`universal`), `versionCode`, `versionName`, `notes`, `commit` (optional, hex), file `apk` (≤ 400 MB, must be a zip). 201 `AppRelease` with its `sha256` and `size`. Kept under `$DATA_DIR/releases/{platform}/{abi}/`: per platform and ABI only the newest build and the newest good one (see `POST /v1/app/started`); the same versionCode again replaces it. 400 `bad_platform` / `bad_abi` / `bad_version_code` / `bad_version_name` / `bad_commit` / `missing_apk` / `bad_apk`, 413 `too_large`. |
| `GET /v1/app/releases` | Publisher only (release key). Every build held, `[AppRelease]` with `good` and `commit`. |
| `PUT /v1/app/signing-key[?replace=true]` | Publisher only (release key). Body: the apps' signing keystore (≤ 64 KB). Stored at `$DATA_DIR/signing/keystore.jks` (0600, directory 0700); 201 `{sha256, result}` (`stored`/`replaced`), 200 when the same bytes are held already, 409 `different_key_held` when another key is held and `replace=true` is not given, 413 `too_large`. The bytes are never logged. |
| `GET /v1/app/signing-key` / `GET /v1/app/signing-key/sha256` | Publisher only (release key). The keystore bytes (`application/octet-stream`, `no-store`) / their SHA-256 as hex text; 404 `no_key` when none is held. |
| `POST /v1/app/started` | Signed in. `{platform, abi, versionCode}`: the app started and drew Hjem; that build (every ABI of that versionCode) counts as good and is kept until a newer one is good, but only when it is the newest or `/latest` offered it to this profile in the last 7 days. `{"known": false}` otherwise, or for a build the server does not hold (nothing changes). 400 `bad_platform` / `bad_abi` / `bad_version_code` / `bad_request`. |
| `GET /v1/app/{phone\|tv}/latest?abi=&current=` | `AppRelease` (`versionCode`, `versionName`, `notes`, `sha256`, `size`, `url`): the newest build of that ABI or the universal one, whichever is newer; 204 when there is none or `current` (the app's versionCode) is not older. Signed in like every `/v1` route. See `docs/lantern/releases.md`. |
| `GET /v1/app/{phone\|tv}/{versionCode}/{abi}.apk` | The APK (`application/vnd.android.package-archive`, with `Content-Length`, never gzipped). Signed in, or the release key. 404 once it has been pruned. |
| `GET /v1/app/flags` | Signed in. `AppFlags` `{"diag": bool}`: whether the app sends diagnostics. Off unless `APP_DIAG_USERS` names the login (or is `*`) or the publisher turned it on with `PUT /v1/app/flags/diag?minutes=N` (release key; 0 turns it off, at most a day). |
| `POST /v1/app/diag` | Signed in. Text lines; at most 64 KB a post is read (the rest is never read), 30 posts a minute per profile and device (429 `too_many`), each line tagged `login#Profile/family/device`; the last 3000 lines kept in memory, read back with `GET /v1/app/diag` (release key). |
| `GET /health/live` | Always ok while the process runs. |
| `GET /health/ready` | `Readiness`: Lantern Track answers at all, Silo's `/api/v2/system/info` answers 200 (each checked at most once a minute); 503 when either is down. For monitoring only. |

Film and Serier pages carry Lantern Track's genre row third (`kind` `genres`,
style `mood`, not browsable): first an "Alle film (N)" / "Alle serier (N)"
card (`meta` has the count), then a card a genre (backdrop, colour, count),
each with `Action.OpenCatalog(type, genre?)` (on the wire
`{"type":"open_catalog","catalogType":"movie","genre":"Drama"}`). Genre
cards are left out of Silo's overlay.

`new` is "Nyt og kommende": Lantern Track's rows `new_episodes`,
`upcoming` (style `coming`), `new_seasons`, `people_new`, `new_for_you`,
`released` and `requests`, each only when it has something; no hero, no
continue row. Its cards carry `date` (ISO 8601: an episode's air time, when
a season, a title or a request came); episodes get "S4:E2" first in `meta`,
requests their state ("Venter", "Klar") as `callout`. A request for a title
Silo does not have yet has the id `request-<movie|tv>-<tmdb id>` (no title
page answers for it).

A person page's rows are browsable: `/v1/rows/person:<id>:actor` (or
`director`, `writer`) gives the whole row (≤ 200) to sort and filter like any
row.

Person ids (`Person.id`, `Action.OpenPerson`) are TMDB's: a title's cast and
directors take Lantern Track's TMDB id for the same name, else Silo's
`tmdb_id`; a person Silo knows only by its own id gets no id.

### The catalog

`GET /v1/catalog/{type}` is lazy: Lantern Track filters, sorts and pages in
its catalog file and answers only the page asked for (`limit`, default 30,
at most 100; tens of milliseconds for a catalog of 13 000 films once the
user's scores are worked out). The service keeps each answer 2 minutes per
user, type, language and query (cursor included) and lays Silo's state
(progress, watched, watchlist, quality badges, logo) over that page's cards
only, in one batch call kept 30 s. `cursor` is opaque; null on the last page.
Sorts: `recommended` (the user's match score), `popular` (TMDB popularity
with Trakt's watchers mixed in), `added`, `released`, `rating`, `match`,
`friends` (friends' average), `shortest`, `longest`, `title` (Danish order,
worked out by Lantern Track). Filters as for rows (below) except `kinds`
(the type is in the path) and `quality` (ignored: it would need Silo's
state for the whole catalog); `genres` takes the names in the facets
(Danish or English) or TMDB's English ones; `watched=started` is what the
user has begun and not finished in Lantern Track; `friendsSeen` is "a friend
rated it". Facets (genres, decades, languages, countries, age ratings; no
quality) come with the first page only (`cursor` absent) and count the
profile's whole catalog of the type, not narrowed by the filters;
Lantern Track keeps them 10 minutes. Titles marked "Ikke noget for mig" (and
genres the user never wants) are left out.

Browse query: `sort=recommended|match|added|released|rating|friends|shortest|longest|title`
(title uses Danish collation: … Z, Æ, Ø, Å), `kinds=movie,series`, `genres=`,
`yearFrom`, `yearTo`, `runtimeMin`, `runtimeMax`, `languages=da,en`,
`countries=DK`, `maxAgeRating=A|7|11|15`, `minRating=7`,
`watched=any|unwatched|started|watched`, `onMyList=true|false`,
`quality=4k,hdr,dolby_vision`, `friendsSeen=true`, `limit` (default 60, at most
200), `cursor` (opaque, from the previous answer). Lists are comma separated or
repeated; a card matches a list filter when it has any of the values.

Where the data comes from, and where it is approximate:

- Silo's state for the whole row (≤ 200 ids: two batch calls, kept 30 s) is
  looked up on each browse request, so `watched`, `onMyList`, `quality` and
  `languages` (and their facets) see every card. If Silo cannot answer,
  `watched` falls back to Lantern Track's "seen", `onMyList` to its "planned",
  `started` and `quality` match nothing, and the language facet is empty.
- `onMyList` is ignored when neither side says anything about the list.
- The language comes from Lantern Track's cards (`language`), else Silo;
  `countries` from Lantern Track's cards.
- `maxAgeRating` leaves out titles without an age rating.
- `runtime` sorts and filters use Lantern Track's runtime (for series: an episode's).

## Caching (all in memory, bounded; the JVM has 256 MB)

| What | How long | Key |
| --- | --- | --- |
| Identity (Silo account and profile) | 5 min | SHA-256(token) + profile |
| Lantern Track page | 5 min | user + page + language; dropped on feedback |
| Lantern Track full row | 10 min | user + row + language; dropped on feedback |
| Lantern Track catalog page | 2 min | user + type + language + query + cursor; dropped on feedback |
| Genres, person pages | 5 min | user + type / person + language; dropped on feedback |
| Silo batch state per title | 30 s | user + content id |
| Season episode lists (without progress) | 6 h | series + season + language; progress laid over from the 30 s state |
| Lantern Track knows the user (`/v1/me`) | 10 min | Lantern Track user |
| Readiness checks | 60 s | upstream |

Identical upstream calls in flight at once are made once and shared. Upstream
timeouts: connect 3 s, requests 10 s, except Lantern Track pages, full rows and
mood searches (75 s: a page's first build of the day can take a minute). A
failing upstream part leaves its part out of the answer rather than failing it;
Silo 429s are waited out once when Silo asks for at most 2 s, otherwise the
user's optional Silo calls (the overlay) are skipped until the time Silo gave.
