# Lantern waves 1–3: the API contract

What lantern-tv-api (`/v1/…`) adds for the apps in waves 1–3. The Kotlin
classes in `api/model` (package `io.github.steffenbb.lanterntv.api.model`) are the source of
truth; this file explains the routes, fields and their meaning, with JSON.

Status per item is kept in the table at the end ("served" = the server fills
it today; "contract" = the shape is fixed, the server part is still coming).

## Compatibility rules

- Only additions. Every new field is optional with a default, so an older
  app keeps decoding answers, and a newer app decodes an older server.
- New enum values: `Style.LOGO` (`"logo"`), `CardKind.BRAND` (`"brand"`),
  `CardKind.LIST` (`"list"`). The apps' `LanternJson.sanitize` already turns
  an unknown style into the row's `fallbackStyle` and drops cards of unknown
  kinds, so old builds are safe. **New builds**: exhaustive `when`s over
  `Style`, `CardKind` and `Action` need branches for the new values
  (`ActionRouter.kt`, `PhoneRows.kt`, `PhoneRowLogic.kt`, `HygRow.kt`,
  `RowStyles.kt`).
- New actions: `open_brand`, `open_collection`, `open_list` (unknown actions
  fall back to opening the title page in old builds).
- `Trailer.key` now defaults to `""` (local trailers have none).
- `Trailer.youtubeKey` and `TitleDetail.theme` (`ThemeSong`) are optional
  additions; `card.preview` may now be a YouTube trailer (old builds only
  previewed local ones and ignore the rest).
- Every route takes the usual headers (`Authorization: Bearer <Silo token>`,
  `X-Profile-Id`, `X-Profile-Token`, `X-Client-Family`, `Accept-Language`).
  Errors are `{"error": "<code>"}` as before.

## Style map (rows)

| kind | style | notes |
|---|---|---|
| `collection` (one film series, on a title page or its own page) | `collection` | always with `seed` (the series card) and `subtitle` "3 af 8 set" |
| `series` (next films across several series, home) | `poster` | was `collection`: no seed, so it is not a collection row |
| `season` (new seasons, home) | `landscape` | was `collection` |
| `brands` (Netværk og studier, Film/Serier) | `logo`, fallback `mood` | cards of kind `brand` |
| `gems`, `awards`, `short`, `comfort`, `saga`, `decade:<1990>`, `country:<DK>`, `follow:<person id>`, `leaving` | see "New home rows" | |
| `did_you_finish` | `landscape` | "Blev du færdig?" prompt row |

**Rule:** `Style.COLLECTION` is only ever sent for a single film series with
a `seed`. Draw it as the series header (seed) + its films in order, focusing
`Row.focusIndex`.

---

## WAVE 1

### 1. Title detail: formats, versions, tracks, markers, brands, extras, trailers

`GET /v1/titles/{id}` → `TitleDetail`, new fields:

```json
{
  "card": { "id": "movie-tmdb-438631", "kind": "movie", "title": "Dune",
            "preview": { "site": "silo", "contentId": "extra-77", "fileId": "9912",
                         "name": "Trailer", "durationSeconds": 151 } },
  "formats": ["4K", "Dolby Vision", "HDR10", "Atmos", "7.1"],
  "versions": [
    {
      "fileId": "8812", "variantId": "v-1", "label": "4K · Dolby Vision · Atmos",
      "edition": null, "resolution": "4K", "hdr": "Dolby Vision",
      "videoCodec": "HEVC", "container": "mkv", "sizeBytes": 61234567890,
      "durationSeconds": 9300, "bitrate": 52000, "default": true,
      "formats": ["4K", "Dolby Vision", "HDR10", "Atmos", "7.1"],
      "audio": [
        { "index": 1, "language": "eng", "label": "English · Dolby Atmos 7.1",
          "codec": "truehd", "channels": 8, "layout": "7.1", "atmos": true, "default": true },
        { "index": 2, "language": "dan", "label": "Dansk · Dolby Digital+ 5.1",
          "codec": "eac3", "channels": 6, "layout": "5.1", "atmos": false }
      ],
      "subtitles": [
        { "index": 3, "language": "dan", "label": "Dansk", "codec": "subrip" },
        { "index": 4, "language": "dan", "label": "Dansk (tvungen)", "forced": true },
        { "index": 5, "language": "eng", "label": "English (SDH)", "sdh": true },
        { "index": 6, "language": "eng", "label": "English (fil)", "external": true }
      ]
    },
    { "fileId": "8813", "label": "1080p", "resolution": "1080p", "formats": ["5.1"] }
  ],
  "markers": { "intro": null, "credits": { "startSeconds": 9010.0, "endSeconds": 9300.0 } },
  "studios": [ { "id": "company-923", "name": "Legendary Pictures",
                 "logo": "https://image.tmdb.org/t/p/w300/5UQs.png" } ],
  "networks": [],
  "extras": [
    { "contentId": "extra-77", "kind": "trailer", "title": "Trailer", "durationSeconds": 151,
      "fileId": "9912", "still": "https://silo.example.com/…", "thumbHash": "…" }
  ],
  "trailer": { "site": "silo", "key": "", "name": "Trailer", "contentId": "extra-77",
               "fileId": "9912", "durationSeconds": 151 }
}
```

- `formats`: display chips of the default version, ordered: resolution
  ("4K"; 1080p and below are left out of the chips), HDR ("Dolby Vision",
  "HDR10+", "HDR10", "HLG"), then the best audio ("Atmos", "DTS:X",
  "TrueHD", "DTS-HD MA") and its layout ("7.1", "5.1"). Draw as given.
- `versions`: from Silo's `versions[]` (and `playback_variants[]`); the
  default (`default: true`) first — Silo's variant default file, else the
  last file played, else the best quality. Series: empty (episodes have
  their own files; play the episode id and let the player pick).
- Playing a chosen version/track: hand `fileId`, `audio[].index`,
  `subtitles[].index` to the Silo player (the same values Silo's own
  player uses: `file_id`, `audio_track_index`, `subtitle_track_index`).
- `markers`: Silo's `intro`/`credits`/`recap`/`preview` of the item (for a
  film; for a series, the next episode's marks are not included — the
  player reads them from the playback session).
- `studios` (films) / `networks` (series): from Lantern Track (TMDB ids and
  logos) when it has them, else Silo's names with `id: null` (no page).
- `extras`: Silo's local extras. Play with the Silo player by `contentId`.
- `trailer`: a **local** trailer extra comes first (`site: "silo"`,
  `contentId`); else the first official YouTube trailer as before
  (`site: "YouTube"`, `key`). Local trailers play inside the app.
- `card.preview` (title card, hero and row cards): the trailer the TV
  detail area / phone hero may play muted. The local trailer (`contentId`)
  with `youtubeKey` (the title's YouTube trailer) beside it, else the
  YouTube trailer (`site: "YouTube"`, `key`). Silo streams need a playback
  session, so the apps play the YouTube key in YouTube's embedded player for
  now (`Trailer.previewYouTubeKey`). Page cards get it once the title page
  (or a background look-up of the page's hero and first rows) is cached;
  otherwise null. See [trailers-and-themes.md](trailers-and-themes.md).
- `theme` (title pages): the theme song to play quietly on repeat. Silo's
  own theme `{ "site": "silo", "ownerId": "series-tvdb-81189", "themeId":
  "t1" }` (play through Silo's theme grant), else for a series Plex's public
  TV theme `{ "site": "plex", "url": "https://tvthemes.plexapp.com/81189.mp3" }`
  (stream it; HEAD-checked and cached by lantern-tv-api: a 404 means none, a
  blocked check still offers it). Null when there is none.

#### Trailer download job (not built — needs the owner's approval)

Plan only: a Lantern Track Celery job that, for titles in Silo without a
local trailer extra, fetches the official YouTube trailer with `yt-dlp`
(≤1080p, ≤3 min) into the title's folder as `<name>-trailer.mkv` so Silo's
scanner picks it up as an extra; rate limited (20/night), skips titles with
`extras` already, records failures for 30 days, opt-in per library. Needs:
the owner's OK on storage, YouTube ToS, the media volume mounted writable in
the worker, and `yt-dlp` in the image. Nothing in this wave depends on it.

### 2. Film series ("collection")

On a film's `TitleDetail`:

```json
"collection": { "id": "10194", "name": "Toy Story-samlingen", "seen": 3, "total": 4,
                "nextId": "movie-tmdb-301528", "poster": "…", "backdrop": "…" },
"collectionRow": {
  "id": "collection:10194", "kind": "collection", "style": "collection",
  "title": "Toy Story-samlingen", "subtitle": "3 af 4 set",
  "seed": { "id": "collection-10194", "kind": "collection", "title": "Toy Story-samlingen",
            "progress": 0.75, "meta": ["3 af 4 set"],
            "action": { "type": "open_collection", "collectionId": "10194" } },
  "items": [
    { "id": "movie-tmdb-862", "kind": "movie", "title": "Toy Story", "badges": ["watched"], "meta": ["1995", "1"] },
    { "id": "movie-tmdb-863", "kind": "movie", "title": "Toy Story 2", "badges": ["watched"] },
    { "id": "movie-tmdb-10193", "kind": "movie", "title": "Toy Story 3", "badges": ["watched","current"] },
    { "id": "request-movie-301528", "kind": "movie", "title": "Toy Story 4",
      "badges": ["next","request"], "callout": "Ikke på serveren – anmod om den" }
  ],
  "focusIndex": 3, "browsable": false
}
```

- Films in release order. `badges`: `watched`, `current` (the title being
  viewed), `next` (the first unseen other than current), `request` (not on
  the server: the id is `request-movie-<tmdb id>`, which the apps already
  open as a request).
- `GET /v1/collections/{collectionId}[?current=<content id>]` → `Page`
  (`id: "collection:<id>"`, `hero` = the series card with backdrop, `rows`
  = [the collection row]). 404 `unknown_collection`.
- Source: Lantern Track `discover.collection_box` (TMDB collection, watched
  state); fallback Silo's `/catalog/items/{id}/box-set` when Lantern Track
  has nothing (then without request cards).

### 3. Universal search

`GET /v1/search?q=` → `SearchResults`, new `top` and `sections` (rows):

```json
{
  "query": "mads mikelsen",
  "items": [ …titles, as before… ],
  "top": { "id": "person-1019", "kind": "person", "title": "Mads Mikkelsen",
           "artwork": { "poster": "https://image.tmdb.org/t/p/w185/…" },
           "action": { "type": "open_person", "personId": "1019" } },
  "sections": [
    { "id": "search:people", "kind": "people", "style": "people", "title": "Personer", "items": [ …person cards… ] },
    { "id": "search:person_titles:1019", "kind": "person_titles", "style": "poster",
      "title": "Film med Mads Mikkelsen", "items": [ … ] },
    { "id": "search:titles", "kind": "titles", "style": "poster", "title": "Titler", "items": [ … ] },
    { "id": "search:collections", "kind": "collections", "style": "poster", "title": "Filmserier",
      "items": [ { "id": "collection-1241", "kind": "collection", "title": "Harry Potter-samlingen",
                   "action": { "type": "open_collection", "collectionId": "1241" } } ] },
    { "id": "search:genres", "kind": "genres", "style": "mood", "title": "Genrer",
      "items": [ { "id": "genre:movie:Krimi", "kind": "mood", "title": "Krimi",
                   "action": { "type": "open_catalog", "catalogType": "movie", "genre": "Krimi" } } ] }
  ]
}
```

- Typo tolerant (Jaro–Winkler), accents/æøå folded both ways ("ae"↔"æ",
  "oe"↔"ø", "aa"↔"å"), Danish and original titles.
- People come from the catalog's cast and crew (people the user can watch
  something with), with photos, most titles first.
- `person_titles` appears when a person is the top match (strong match).
- Sections with nothing are left out; `top` is null when nothing matches.
  Section rows are not browsable (`browsable: false`) except `titles`.
- Card ids: people `person-<tmdb id>` (kind `person`), film series
  `collection-<tmdb collection id>` (kind `collection`), genres
  `genre:<movie|tv>:<name>` (kind `mood`). Draw people round (Style.PEOPLE).
- Answers are cached 2 minutes per profile **and** language; any change the
  profile makes drops them.

### 4. Live freshness

- Served pages and rows leave out titles the user **finished**: Lantern Track
  drops titles finished (tracked as completed) since it built the page, at
  serve time; lantern-tv-api drops at once the ids the app reported
  `finished` (below), for 6 hours, until Lantern Track knows. Rows of titles
  to watch again (`rewatch`) keep them.
- `POST /v1/events` takes `playback: [{"id", "state": "progress"|"finished",
  "positionSeconds", "durationSeconds"}]`. Any playback event, a
  `POST /v1/feedback`, `/watched` or `/tracking` drops that profile's
  cached pages, rows and overlay at once.
- `GET /v1/pages/{id}/version` → `{"id": "home", "version": "a1b2c3d4e5f6",
  "generatedAt": "2026-12-26T09:00:03+00:00"}`. Cheap (no page build).
  `GET /v1/pages/{id}` also sends `X-Page-Version`. Poll on resume; fetch
  the page when the version differs.
- Lantern Track builds the next 3-hour window's pages ~10 minutes before
  the flip (Celery beat, :50 of the hour before a slot), so the first
  fetch after the flip is warm.

### 5. Caches keyed by profile and language

Search, title, person, genre, catalog and brand answers are cached per
profile (`login#profileId`) **and** language; no cross-profile reuse.

---

## WAVE 2

### 6. Networks & studios

- Film and Serier pages carry a row `{"id": "brands", "kind": "brands",
  "style": "logo", "fallbackStyle": "mood"}` ("Studier" on Film, "Netværk og
  studier" on Serier; 7th row; only with 4+ brands of 3+ titles) of cards:

```json
{ "id": "network-213", "kind": "brand", "title": "Netflix",
  "logo": "https://image.tmdb.org/t/p/w300/wwemzKWzjKYJFfCeiB57q3r4Bcm.png",
  "meta": ["124 titler"], "action": { "type": "open_brand", "brandId": "network-213" } }
```

- `GET /v1/brands/{id}` → `BrandPage`:

```json
{ "brand": { "id": "network-213", "kind": "network", "name": "Netflix",
             "logo": "…", "country": "US", "count": 124, "backdrop": "…" },
  "rows": [ { "id": "brand:network-213:popular", "kind": "brand_popular", "style": "poster", "title": "Populært" },
            { "id": "brand:network-213:new", "kind": "brand_new", "style": "landscape", "title": "Nyeste" },
            { "id": "brand:network-213:genre:Drama", "kind": "brand_genre", "style": "poster", "title": "Drama" } ] }
```

  404 `unknown_brand`. Row "Se alle": `GET /v1/rows/brand:network-213:popular`.
- Brands come from TMDB via Lantern Track's catalog fill-in; until a title
  has been read again (a few days after deploy) its brands may be missing,
  and `TitleDetail.studios/networks` fall back to Silo's names (`id: null`).

### 7. Tracking parity with the website

`TitleDetail.tracking` (`TrackingState`) and `TitleDetail.following`.

| Route | Body | Answer |
|---|---|---|
| `POST /v1/titles/{id}/tracking` | `TrackingUpdate` | `TrackingState` |
| `DELETE /v1/titles/{id}/tracking` | – | `TrackingState` (`tracked: false`) |
| `POST /v1/titles/{id}/watched` | `WatchedRequest` | `TrackingState` |
| `POST /v1/continue/{id}/remove` | `ContinueRemoveRequest` | `Ok` |
| `POST /v1/titles/{id}/recommend` | `RecommendRequest` | `Ok` |
| `GET /v1/friends` | – | `Friends` |
| `GET /v1/lists[?contains=<id>]` | – | `UserLists` |
| `POST /v1/lists` | `CreateListRequest` | `UserList` |
| `GET /v1/lists/{id}?cursor=&limit=` (also `GET /v1/rows/list:<id>`) | – | `BrowsePage` (`rowId: "list:<id>"`, list order only: `sorts` = [recommended]) |
| `POST /v1/lists/{id}/items` | `ListItemRequest` | `Ok` |
| `GET /v1/calendar?days=30[&daysBack=2]` | – | `Calendar` (days with `entries`) |
| `POST /v1/titles/{id}/follow` | `FollowRequest` | `FollowState` |
| `GET /v1/surprise[?type=movie\|tv][&maxMinutes=]` | – | `SurprisePick` (404 `nothing` when there is no pick) |

```json
// POST /v1/titles/series-tvdb-9/tracking
{ "status": "paused", "score": 8.5, "notes": "Sæson 3 venter", "clear": ["endDate"] }
// →
{ "tracked": true, "status": "paused", "score": 8.5, "progress": 14, "progressTotal": 30,
  "startDate": "2026-10-01T20:00:00+00:00", "endDate": null, "notes": "Sæson 3 venter",
  "rewatches": 0, "lists": ["12"] }

// POST /v1/titles/series-tvdb-9/watched
{ "watched": true, "season": 2, "episode": 5 }
```

- Statuses map to the website's: watching = "In progress", completed,
  paused, dropped, planning.
- Series: `startDate`, `endDate` and `progress` follow the episodes
  (read-only; sending them is ignored). Films: all editable.
- `/watched` on a film: `watched: false` turns a finished film back to
  planning (the viewing's date is cleared). On a series: `watched: false`
  removes the watches of that episode / season / every episode (the
  tracking stays). Marking a whole series or season watched marks every
  aired episode (as the website does).
- `/calendar`: each `CalendarDay` keeps `items` (one card per title and
  day, as before) and adds `entries` (`CalendarEntry`, one per episode or
  release): `card` (the series or film), `kind` (`episode`/`movie`),
  `date`, `timeKnown` (false: only the day is known), `season`,
  `episode`, `episodeTitle` and `still` (from Lantern Track's cached
  TMDB seasons; null until TMDB's season was read), `episodeType`
  (`finale`, `mid_season`), `premiere` (a season's first episode),
  `runtime`, `aired` and `playId` (the Silo episode or film to play, for
  what has aired and is on the server). `daysBack` (0–7) adds the days
  just gone; lantern-tv-api passes it on only when it is above 0.
- **Kommer snart** (`upcoming` on page `new`): one card per title, by
  date: new seasons and premieres of series the user follows (a season's
  first episode, not every week's), films the user follows, then coming
  films and series that fit the user's favourite genres (TMDB, `callout`
  "Passer til din smag"); titles not in Silo are request cards. A series
  shown in "Nye afsnit" is left out.
- `/follow` (title): an untracked title is put on "Min liste" (planning), so
  its releases enter the calendar; a finished series gets new-season
  alerts. Unfollow takes a planning title off again and stops the alerts; a
  title being watched stays followed (`following: true` in the answer).
- `/continue/{id}/remove`: `{id}` may be the card's id from "Fortsæt" (an
  episode) or the series/film. Silo's own continue watching dismissal is
  sent (until progress moves again), and the title is left off the
  apps' rows and the stalled prompt for a while; `mode: "stop"` also marks
  the series dropped.
- Lists: own lists, lists shared with the user, and smart lists
  `smart-planning` (Min liste), `smart-watching`, `smart-paused`,
  `smart-completed`. Titles not on the server come as request cards.
- Errors: 404 `unknown_title`, 400 `bad_value` (score out of 0–10, bad
  date, season/episode on a film), 404 `unknown_episode`, 404
  `unknown_friend`, 403 `not_editable` (list).
- **"Blev du færdig?"**: home row `{"kind": "did_you_finish", "style":
  "landscape"}`, series stalled > 30 days with ≤ 3 episodes left (or films
  stopped near the end). Card `callout` "Blev du færdig?". Buttons:
  "Ja" → `/watched` (whole series / film), "Sæt på pause" → `/tracking`
  `{"status": "paused"}`, "Stop" → `/tracking` `{"status": "dropped"}`,
  "Ikke nu" → `/continue/{id}/remove`.
- **Spoilers**: `Episode.spoiler` is true for unseen episodes after the next
  one up. Blur the still and hide the plot until the user asks.
- **Overrask mig**: one pick (`SurprisePick`), different on each call.

### 8. New home rows

Row ids and kinds as served (each only when it has enough titles, 4+, except
`did_you_finish`, 1+; all browsable via `/v1/rows/{id}`):

| id / kind | title (da) | style | notes |
|---|---|---|---|
| `gems` | Skjulte perler | poster | existing start-screen row |
| `awards` | Prisvindere | poster | existing |
| `rewatch` | Se dem igen | poster | the "comfort rewatches" row; finished titles stay in it |
| `series` | (next film of each series under way) | poster | "finish the saga"; was `collection` |
| `season` | (new seasons) | landscape | was `collection` |
| `short` | Under 100 minutter | poster | new, apps only |
| `decade` | 90'erne | poster | new; the user's favourite past decade; `reason.kind` `decade` |
| `country` | Fra Sydkorea | poster | new; the user's favourite non-US country; `reason.kind` `country` |
| `follow:1`, `follow:2` (kind `follow`) | Fordi du følger <navn> | poster | new; `reason.kind` `follow`, the newest followed people |
| `did_you_finish` | Blev du færdig? | landscape | new; stalled series; each card's `callout` "Blev du færdig?" |

"Leaving soon" is not served: neither Silo nor Lantern Track knows when a
title leaves.

---

## WAVE 3

- `SeasonEpisodes.watchedCount` (filled) and `Episode.spoiler` (filled).
  `SeasonEpisodes.recap` stays null: recaps are AI-written and slow, so ask
  `GET /v1/titles/{id}/recap?season=2&upto=4` → `Recap {"text"}` ("Hvad
  skete der sidst?", up to and including episode `upto`, no spoilers; null
  text when there is none; the first ask can take several seconds).
- `TitleDetail.book` (`BookAdaptation`): the book a title is based on.
- `GET /v1/stats?range=year|month|all` → `Stats`;
  `GET /v1/diary?cursor=` → `Diary`; `GET /v1/wrapped?year=` → `Wrapped`.
- `GET /v1/onboarding/taste` → `TasteTest` (20 well-known titles on the
  server the user has not tracked, shuffled); `POST /v1/onboarding/taste`
  `TasteAnswers` → `TasteResult {"ok", "taken"}` (verdicts
  love/like/meh/dislike are tracked as completed with 9/7/5/3, a tracked
  title only gets the score; `love` is also a taste pick; `unseen` skipped).
- `Stats`: films finished and episodes watched in the range (`year` = this
  calendar year, `month` = last 30 days, `all`), minutes from runtimes where
  known, top genres, average film score. `topPeople` is empty for now.
- `Diary`: viewings newest first (films and episodes, `episode` "S1:E2"),
  `rewatch` when an older viewing of the same is on the same page or before.
- `Wrapped`: slides `total` (value = hours), `top_movies`, `top_series`
  (with cards), `genres`, `best_month`, `binge`, `streak`.
- `TitleDetail.book`: from Lantern Track's adaptations (Lantern Books's books).

---

## WAVE 4

Models in `api/model/.../Extras.kt`; routes in `routes/ExtrasRoutes.kt`
(`service/ExtrasService.kt`); Lantern Track in `integrations/app_extras.py`
(`known-from`, `recap-point`, `screensaver`, `wrapup`).

- `GET /v1/titles/{id}/cast[?episode=<episode content id>]` → `CastPanel`
  `{people: [{person, guest, knownFrom: [{id, title, year, kind}]}]}`: the
  title's cast and directors (character "Instruktør"), with the episode's
  guest stars first (`guest: true`); `knownFrom` is up to three titles the
  user has seen the person in (catalog cast within the first 15 billed, or
  directing), newest first, the title itself left out. Cached 30 min per
  profile; dropped when the profile changes something.
- `GET /v1/titles/{id}/recap/point` → `RecapPoint {season, episode,
  lastWatched}`: the newest episode watched and when (nulls when none);
  404 `unknown_title` for a non-series. The apps offer "Hvad skete der
  sidst?" before playing the next episode when it is more than 14 days ago,
  and ask `GET /v1/titles/{id}/recap?season=&upto=` with that point.
- `GET /v1/screensaver[?family=1]` → `ScreensaverPicks {items: [Card]}`:
  up to 24 unseen titles with a backdrop, best match first (the rest
  shuffled per day); `family=1` keeps A/7/11/G/PG/TV-Y…TV-PG. Cached 30 min.
- `GET /v1/wrapup?year=[&month=]` → `Wrapup {year, month, slides}`: with
  `month` that month alone (`total`, `top_titles`, `genres`, then the
  extras); without, `/v1/wrapped`'s slides plus `weekday`, `first`, `last`,
  `person`, `director` (person cards, `Action.OpenPerson`), `friend` ("Du og
  Mette", value = percent of agreement, 5+ titles in common), `milestone`.
  400 `bad_value` for a year outside 2000–2100 or a month outside 1–12.
  Cached 1 h.

App-side: deep links `silo://lantern/title/<id>` and
`silo://lantern/wrapup/<year>[/<month>]` (TV); the TV's Watch Next row
keeps one card per series and adds "New" cards from page `new`'s
`new_episodes` row; the "Lantern" preview channel holds the home page's
`foryou` row.

---

## LISTS AND FRIENDS

The list editor (phone and tablet; TV reads lists) and the friends hub.
Models in `api/model/.../Social.kt`; all additions with defaults. The
website's rules decide (Lantern Track's `lists.models.CustomList` and
`friends.services`): the owner and collaborators edit a list; only the
owner deletes it or changes who is on it; smart lists are read-only (their
rules are not editable: the website has none). A friend's list that the
website lets them see (shared with them, or the owner shares activity with
friends) reads as `role: "viewer"`; anyone else gets 404 `unknown_list`.

### Lists

`UserList` gains `role` (`owner`, `collaborator`, `viewer`, `smart`),
`members` (`ListMember`: owner first, then collaborators by name),
`canDelete` and `canManage`, on `GET /v1/lists` and everywhere a list is
answered. A list's titles (`GET /v1/lists/{id}`) come in the list's own
order: titles ordered by hand in the apps by position, titles added since
first (newest first). The website's sorts are unchanged.

| Route | Body | Answer | Errors |
|---|---|---|---|
| `GET /v1/lists/{id}/info` | – | `UserList` | 404 `unknown_list` |
| `POST /v1/lists/{id}` | `UpdateListRequest {name?, description?}` | `UserList` | 400 `bad_value` (blank name), 403 `not_editable` |
| `DELETE /v1/lists/{id}` | – | `Ok` | 403 `not_owner` |
| `POST /v1/lists/{id}/leave` | – | `Ok` | 400 `owner_cannot_leave` |
| `POST /v1/lists/{id}/move` | `MoveListItemRequest {contentId, position}` | `Ok` | 404 `not_on_list`, 403 `not_editable` |
| `POST /v1/lists/{id}/collaborators` | `CollaboratorRequest {username, add}` | `UserList` | 403 `not_owner`, 404 `unknown_person` |
| `POST /v1/lists/{id}/items` | `ListItemRequest` (as before; a request card's id `request-movie-77` can be taken off now) | `Ok` | |

```json
// GET /v1/lists/12/info (as a collaborator)
{ "id": "12", "name": "Juleklassikere", "description": "Med gløgg", "smart": false,
  "editable": true, "owner": "mette", "count": 9, "posters": ["…"],
  "role": "collaborator", "canDelete": false, "canManage": false,
  "members": [ { "username": "mette", "name": "Mette", "owner": true },
               { "username": "sb", "name": "Steffen" } ] }
```

There is no list cover: a list shows its first four posters, so ordering
it chooses the cover.

### Friends

| Route | Body | Answer |
|---|---|---|
| `GET /v1/friends/hub` | – | `FriendsHub` |
| `GET /v1/friends/u/{username}` | – | `FriendPage` (404 `unknown_friend` for anyone not a friend) |
| `POST /v1/friends/u/{username}/remove` | – | `Ok` (ends a friendship or takes back a request) |
| `POST /v1/friends/requests` | `FriendRequestCreate {username}` | `FriendState {"state": "sent"\|"friends"}` |
| `POST /v1/friends/requests/{id}` | `FriendAnswer {accept}` | `FriendState` (404 `unknown_request` unless sent to the user) |
| `GET /v1/users/search?q=` | – | `PeopleSearch` (2+ letters; `FriendRef.state` none / friends / sent / received) |
| `POST /v1/recommendations/{id}` | `RecommendationAction {action}` | `Ok` |

```json
// GET /v1/friends/hub
{ "friends": [ { "username": "mette", "name": "Mette", "match": 91 } ],
  "incoming": [ { "id": "5", "user": { "username": "jonas", "name": "Jonas" }, "at": "…" } ],
  "outgoing": [],
  "inbox": [ { "id": "11", "card": { …card… }, "from": { "username": "mette", "name": "Mette" },
               "note": "Tag Bo med", "at": "2026-12-23T19:30:00+01:00",
               "seen": false, "thanked": false, "dismissed": false } ],
  "sent": [ { "id": "21", "card": { … }, "to": { "username": "mette", "name": "Mette" }, "thanked": true } ],
  "unseen": 1 }

// GET /v1/friends/u/mette
{ "friend": { "username": "mette", "name": "Mette" }, "shares": true, "match": 91, "common": 23,
  "counts": { "films": 212, "series": 38, "episodes": 1460, "rated": 140, "average": 7.4 },
  "watching": [ …cards… ], "recent": [ { "card": { … }, "rating": 9.0, "episode": "S4:E8" } ],
  "bothLiked": [ … ], "bothPlanned": [ … ], "lists": [ …UserList, role viewer or member… ] }
```

- `match` is the website's taste match (100 minus ten times the average
  difference of the two scores), only with three or more titles both
  rated. `bothLiked`: both scored 7 or more. `bothPlanned`: both have it
  on their watch list. A friend who keeps their activity to themselves
  (`shares: false`) shows only the lists.
- Recommendation actions (`RecommendationAction`): `seen`, `dismiss` (off
  Hjem), `restore`, `thanks` (once; the sender gets a push "Mette siger
  tak"), and for the sender `withdraw` (deletes it). Others get 400
  `bad_value`; someone else's recommendation is 404
  `unknown_recommendation`.
- Avatars: Lantern Track has no pictures, so `avatar` is null for now and
  the apps draw initials in a colour per name.
- "Anbefal til en ven" (`POST /v1/titles/{id}/recommend`) is unchanged.

### "Anbefalet af venner" on Hjem

Home gets the row `{"id": "friend_recs", "kind": "friend_recs", "style":
"friends", "browsable": false}` at serve time (never kept with the cached
page), second among Lantern Track's rows (after continue and "Til dig"):
up to 12 titles friends recommended, not dismissed, newest first, one card
per title. Title "Mette anbefaler" when one friend sent them all, else
"Anbefalet af venner". Each card has `friends` (the friend, with their own
score) and `recommendation` (`RecommendationRef {id, from, note, at}`), and
its `callout` is the note ("“Tag Bo med” – Mette") or "Mette anbefaler". The
page version moves when a recommendation arrives or leaves Hjem.

Apps: phone draws the note under each poster; TV shows the callout in the
detail area and "Mette anbefaler" under the tile. Long-press (phone sheet,
TV panel) offers "Fjern anbefalingen" first; the card leaves at once
(`FeedbackRepository.dismissRecommendation`, hidden key
`recommendation:<id>`) and comes back if the server says no.

### Lantern Track routes behind these

`lists/<id>/info`, `lists/<id>/edit`, `lists/<id>/delete`,
`lists/<id>/leave`, `lists/<id>/move`, `lists/<id>/collaborators`,
`friends/hub`, `friends/user/<username>`, `friends/request`,
`friends/answer`, `friends/remove`, `users/search`,
`recommendations/<id>` (all in `integrations/app_social.py`, documented in
its docstring). Migrations (additive): `lists 0006_customlistitem_position`
(nullable `position`), `friends 0003_recommendation_seen_thanked`
(nullable `seen_at`, `thanked_at`).

---

## Lantern Track routes behind these (for reference)

All under `/api/app/v1/`, bearer `APP_API_SECRET`, `user=<login or login#profile>`, `lang=`:
`titles/<id>` (adds `collection_box`, `studios`, `networks`, `tracking`,
`following`, `book`), `search` (adds `top`, `people`, `person_titles`,
`collections`, `genres`), `page/version`, `brands`, `brands/<id>`,
`rows/brand:<id>:<row>`, `collections/<id>`, `tracking` (POST, `delete`),
`watched` (POST), `continue/remove` (POST), `follow-title` (POST),
`friends`, `recommend` (POST), `lists` (GET/POST), `lists/<id>`,
`lists/<id>/items` (POST), `calendar`, `surprise`, `stats`, `diary`,
`wrapped`, `taste` (GET/POST), `recap`; `events` takes `playback`. Each is
documented in the module docstrings of `integrations/app_api.py`,
`app_more.py`, `app_rows.py` and `app_wave3.py`.

## Status

All served (model, lantern-tv-api and Lantern Track), tested, not deployed:

| Item | Notes |
|---|---|
| 1 formats/versions/tracks/markers/extras/trailer | `card.preview` on hero and row cards once the title page was read or looked up ahead; `theme` on title pages |
| 2 film series | Lantern Track box first, Silo box set fallback |
| 3 universal search | |
| 4 live freshness | pre-build hourly at :50, builds only ≤15 min before a 3-hour flip |
| 5 cache keys | server caches are per profile + language; the app's in-memory caches got `AnswerScope` on wave-phone |
| 6 brands | needs Lantern Track migration users 0101 and a few days of catalog fill-in |
| 7 tracking parity | |
| 8 home rows | "leaving soon" not available |
| 9 wave 3 | recap via its own route; trailer download is a plan only |
| wave 4 | cast/known-from, recap point, screensaver, wrapup (no migrations) |
| lists and friends | list editor, friends hub, "Anbefalet af venner"; needs Lantern Track migrations lists 0006 and friends 0003 |

## For the owner (deploy notes)

- Lantern Track: migration `users 0101_silo_title_brands` (additive: two
  nullable/default columns on SiloTitle). After deploy every title is read
  from TMDB once more for its brands, through the existing catalog fill-in
  (same pace as the keywords roll-out); brand rows appear as titles are
  read and the catalog file is rebuilt.
- Lantern Track: a new Celery beat entry `app_api_prebuild` (hourly at :50;
  does work only within 15 minutes of a 3-hour window's flip).
- Lantern Track: migrations `users 0102_silo_title_ratings`, `lists 0006_customlistitem_position` and
  `friends 0003_recommendation_seen_thanked` (additive, nullable columns).
- No new environment variables. lantern-tv-api has one optional one:
  `THEMES_URL` (default `https://tvthemes.plexapp.com`; blank turns Plex's
  TV themes off).
- Exhaustive `when`s in the apps over `Style`, `CardKind` and `Action` need
  the new values before the apps build against this model.

## TRACKLANTERN WAVE 2 CONTRACT (from app-api-3)

Copied from Lantern Track `docs-app-contract-notes.md`; lantern-tv-api passes these through (see api/README.md).


Everything here is **optional and backwards compatible**: new query params and
body fields may be left out (older behaviour), new JSON fields may be ignored.
All routes stay under `/api/app/v1/` with the bearer `APP_API_SECRET`.

## 1. Users: match by Silo profile id

- Every `GET` takes `profile_id=<Silo profile id>` beside `user=`.
- Every `POST` body takes `"profile_id"` (also accepted: `"silo_profile_id"`)
  beside `"silo_username"`.
- With `profile_id` Lantern Track matches `User.silo_profile_id` (active
  accounts only). **It never falls back** to the login's main account: an
  unknown profile id is `404 {"error": "unknown_user"}`. The login narrows the
  match when two accounts share a profile id.
- Without `profile_id` (older apps) the name rules stay: `login#profileName`
  picks the profile by name; an unknown profile name is now `unknown_user`
  for a login several accounts share (it used to fall back to an arbitrary
  account of the login); a login with one account still answers that account.
  A bare shared login answers its main account: the one whose username or
  profile name is the login, else the oldest active one (explicit order).
- **Please send `profile_id` on every call** and key caches by it.

## 2. Pages (`GET page`)

New top-level field: `"taste_known": bool` — false until the user has ≥5 taste
signals (cold start). While false: every card's `match` is `null` (and
`because` null), no row title says "til dig", the taste-test row leads, then
"Populært på Lantern" and "Danske favoritter".

### Hero

Hero cards (`hero[]`) now come from several sources, each card with
- `"callout"`: a short human line to print on the hero ("Mørk krimi",
  "Nyt i Silo til dig", "Anna gav den 9.5", "Fordi du lige så Dune",
  "Nyt afsnit", "Udvalgt til dig" / "Populært i Silo"),
- the daily pick also has `"why": [text]` (discover_more.why points).
Sources in order: today's pick (scoped to the page: films on Film, series on
Serier), newest new-for-you title with a backdrop, a friend's 9+, what follows
the title just finished, a new episode, then "Til dig"'s head (not the last
window's). Hero cards keep the **full** `overview`; hero titles are moved off
the first 10 cards of the rows below (Top 10 rows keep their ranking).

### Rows

- `reason` on (almost) every personal row: `{"kind", "text", "key"?}`.
  `text` is always a human sentence; `key` is the machine key when the row
  has one (theme key, seed content id, person tmdb id, country code, decade,
  friend name, collection id, genre key). Library pages (Film/Serier) now
  carry reasons and seeds too.
- `subtitle` may hold an evidence line ("Du har set 6 film og serier bygget
  på bøger", "Med i 5 af dine film og serier").
- Row `"action": "taste_test"` (on the `taste_test` row): draw yes/no buttons;
  answers go to the existing `POST taste`.
- New styles: `trailers` (row `trailers` on Nyt og kommende: **lantern-tv-api
  should attach each card's trailer and drop cards without one**),
  `mood` is now also used on Hjem (`moods` row: cards `{"id": "mood:<key>",
  "media_type": "mood", "title", "query"}` — open `GET mood?q=<query>`).
  Unknown styles should fall back to `poster`.
- A `top10` row always has exactly 10 cards; with fewer it is sent as `poster`.

### New row kinds (ids)

Hjem: `new_episodes` (landscape; cards add `unplayed`), `finish_season`
(continue; cards' `because` "Kun 2 afsnit tilbage", `unplayed`), `tonight`
(spotlight, 17–23 local, "I aften: <titel>"), `just_watched` (because, with
`seed`; 2 days after finishing a film or series), `stopped_film` (continue;
films stopped at 10–80 % 1–21 days ago; `because` "Du nåede 42 %" — overlaps
your Fortsæt row: drop it client-side if you prefer), `taste_test`, `moods`
(evenings), `from_list`, `friend_five` (friends), `directors_loved`,
`actor_deep` (`person`), `collection_next` (style `collection` **with seed**
= the next film), `critics`, `divided` (landscape; `because` "Kritikerne 92 %,
publikum 55 %"), `new_this_week`, `docs_love`, `genre_now`, `long_waiting`,
`danish_favourites`.
Film: `movie.critics`, `movie.collection_next`, `movie.stopped_film`.
Serier: `tv.new_episodes`, `tv.finish_season` (pinned under your Fortsæt).
Nyt og kommende: `trailers`.
Retitled existing rows (same ids): `gems` → "Skjulte perler du vil elske"
(cards' `because` "Kun N stemmer"), `rewatch` → "Gensyn med favoritter"
(Sundays, December, late), `mini` → "Serier du kan se færdig i weekenden"
(Fri–Sun), `short` → "Kort til i aften" (Sun–Thu 18–22), `occasion` →
"Udvalgt til din fredag" / "Fredag aften med familien" / "Til en stille
søndag" / "Søndagsfilm"; `decade` → "Klassikere fra 90'erne" (turns daily
among the user's top 3 decades), `country` turns among the top 3; `awards`
cards' `because` names the prize ("Vandt en Oscar").

### Order on Hjem (apps only; Silo keeps its own)

Pinned: `continue` (yours) → `watchlist` → `new_episodes` → `finish_season` →
`tonight` → `foryou` → `just_watched` → `after`. `released` and `season` are
no longer pinned (season appears only once the taste is known). Hjem has at
most 20 rows. Rows below the 6th need ≥8 cards (prompts/spotlights apart).
Kinds the user opens from in the apps move up, passed-over kinds down
(learned from `POST events`).

### Cards

- Row cards' `overview` is cut to ~240 characters with "…"; the hero and
  `GET titles/<id>` keep it whole.
- New optional card fields: `unplayed` (new_episodes, finish_season),
  `callout` and `why` (hero). `content_rating` and `added_at` as before.
  Not available in Lantern Track: seasons count, release day.

## 3. Feedback and events

- `POST feedback` `fewer_row` / `undo_fewer_row` take optional `"row_key"`
  (the row's `reason.key`); without it Lantern Track looks the key up in the
  user's kept pages. Asking for fewer like one row (kind + key) leaves that
  row out and puts the kind's other rows at the bottom; asks on two
  different keys of a kind leave the whole kind out (keyless kinds: twice).
  `foryou`/`foryou-*`/`continue` are refused: `400 {"error":
  "row_not_adjustable"}`.
- `POST feedback` `rate` ≥ 8 or ≤ 4 and `not_for_me` now rebuild the user's
  pages in the background at once (Hjem first); `page_version` changes.
- `POST events` `playback` entries with `"state": "finished"` do the same
  (the next Hjem leads with "Fordi du lige så X").
- `POST events` impressions/opened `row` should be the row's `id` as sent
  (e.g. `because:2`, `movie.theme:1`): Lantern Track learns per row kind.

## 4. Social

- `POST lists/<id>/collaborators` with `add: true` refuses anyone who is not
  an accepted friend of the owner: `403 {"error": "not_friends"}`. Removing
  stays possible.

## 5. Freshness

- The prebuild ~10 minutes before a window now also builds `page=new`, and
  builds time-of-day rows for the window's start (Danish dayparts:
  06–12, 12–17, 17–20, 20–23, 23–06).
