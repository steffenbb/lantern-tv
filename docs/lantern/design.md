# Lantern design spec

The browsing screens of the Lantern apps (TV and phone): home, Film, Serier,
"Se alle" grids with sort and filter, the title page, search and the feedback
sheet. Player, sign-in, profiles and settings stay as the forked client draws
them for now.

The product idea in one line: **calm, cinematic and personal.** The picture
moves with focus; nothing jumps. Every row says why it is there. Nothing
autoplays unless you let it.

## Principles

1. **Fast before fancy.** Every frame under 16 ms while moving across rows on a
   2 GB Google TV. No real-time blur, no animated shadows, no layout changes on
   focus. Images are requested at the size they are drawn.
2. **Tiles never change size on focus.** The focused tile grows by scale only
   (`graphicsLayer`), never by layout. Details go to the detail area at the top,
   not into the tile.
3. **A stable top, a lively bottom.** Hero, Continue watching and the list sit
   still; personal rows follow; discovery rows rotate below.
4. **Every row says why.** The row title is the reason ("Fordi du så Borgen").
   A row that grew from a title shows that title's small poster in its header.
5. **Feedback that visibly works.** "Ikke for mig" removes the tile at once, the
   row closes the gap, and an Undo pill stays for 5 s.
6. **Danish first.** Danish strings and age ratings by default (the
   default resources, `values/`, are Danish; English is `values-en/`, so a
   device in any other language gets Danish), English available. Æ, ø and å
   must look good in every weight.

## Colour

Dark only. Warm, not blue.

| Token | Hex | Use |
| --- | --- | --- |
| `background` | `#0E0B12` | Screen background |
| `surface` | `#17121C` | Sheets, cards without art, rail |
| `surface2` | `#211A28` | Raised sheets, chips, input fields |
| `outline` | `#3A3042` | Hairlines, unfocused chip borders |
| `accent` | `#F09A55` | Primary buttons, progress bars, selected chip |
| `accentDeep` | `#E8794A` | Accent gradient end, pressed state |
| `text` | `#FBF6F0` | Primary text, focus ring |
| `textMuted` | `#B9AFC2` | Secondary text, metadata |
| `textFaint` | `#7E7488` | Disabled, hints |
| `success` | `#7BC8A4` | "Set", match ≥ 85 % |
| `scrim` | `#0E0B12` at 0–92 % | Gradients over backdrops |

The **ambient tint** is the card's `artwork.color` (from the API), used at 35 %
over `background` in the gradient behind the detail area. When missing, use
`#2A1E33`.

Accent gradient: `accent → accentDeep`, 135°. Use it on the primary Play button
and the selected sort chip only.

## Type

Headings: **Outfit** (bundled). Body: the app's existing body font.

| Style | TV (dp/sp) | Phone (sp) | Weight | Use |
| --- | --- | --- | --- | --- |
| `display` | 48 | 32 | SemiBold | Title name in the detail area when no logo |
| `headline` | 28 | 22 | SemiBold | Screen titles, title page name |
| `rowTitle` | 22 | 18 | SemiBold | Row titles |
| `body` | 18 | 15 | Regular | Plot, reason lines |
| `meta` | 16 | 13 | Medium | Year · runtime · age · match |
| `label` | 14 | 12 | Medium | Badges, chips, buttons on cards |
| `top10` | 120 | 88 | Bold, outlined 3 dp | Top 10 numerals |

Line height 1.25 for headings, 1.4 for body. No text under 14 sp on TV.

## Spacing and layout

8 dp grid. TV is designed at 960 × 540 dp.

- **TV safe area:** 48 dp left and right, 27 dp top and bottom. Backdrops bleed
  past it; text and focusable items never do.
- **TV rail:** 72 dp collapsed (icons), 240 dp expanded (icons and names) when it
  has focus. It overlays the content when expanded; content doesn't reflow.
- **Row gap:** TV 32 dp between rows, 16 dp between title and tiles. Phone 24 / 12.
- **Tile gap:** TV 16 dp, phone 10 dp.
- **Corner radius:** tiles 10 dp, sheets 24 dp, chips and buttons fully rounded.

## Focus (TV)

- Focused tile: scale 1.06, 2 dp ring in `text` at 2 dp offset, soft glow
  `accent` at 25 % (a pre-drawn 9-patch or a static shadow, not animated
  blur). 150 ms, emphasised decelerate.
- Unfocused tiles in the focused row: 100 % opacity. Tiles in other rows: 85 %.
- The focused row sits at a fixed height: its top at 55 % of the screen.
  Rows scroll under it (`BringIntoViewSpec`).
- Every row remembers its horizontal position (`focusRestorer`).
- Holding left or right accelerates after 400 ms.
- Long-press OK on a tile opens the feedback sheet. The Play key plays the tile
  directly (Continue and Play actions).
- Back: close sheet → start of row → top of page → rail → "Afslut Lantern?".

## Motion

| What | Duration | Easing |
| --- | --- | --- |
| Focus scale and ring | 150 ms | emphasised decelerate `(0.05, 0.7, 0.1, 1.0)` |
| Backdrop crossfade (TV ambient) | 500 ms, starts 250 ms after focus settles | linear |
| Detail-area text swap | 200 ms fade, 8 dp rise | standard decelerate |
| Sheet in / out | 250 / 200 ms | emphasised |
| Tile removal ("Ikke for mig") | 200 ms fade + 250 ms gap close | standard |
| Preview video (TV detail area, phone hero) | starts 1.5 s after focus/page settles, 500 ms fade in once playing | linear |

**Calm mode** (setting, and automatic when the system "Remove animations" is on):
no preview videos, no backdrop crossfades (instant swap), no scale (ring only).
On devices where `ActivityManager.isLowRamDevice` is true: no preview videos,
ambient backdrop is the pre-resized image without crossfade.

## Images

- Always request the size drawn: the API already returns sized TMDB links.
- Placeholder: the card's `artwork.thumbHash` with `ThumbhashImage`; otherwise a
  flat `surface` tile with the title in `label` style.
- Logos over backdrops: use `artwork.logo` when present; when `logoIsDark` is
  true, add a soft 12 dp `text` glow at 30 %. Without a logo, set the title in
  `display` style.
- Never put a logo over a backdrop that already has the title in it (the API
  sends textless backdrops for heroes).

## Row styles

TV sizes are chosen so the visible counts hold on the 960 dp layout: a
row's tiles run from the rail plus the safe area (96 dp) to the screen's
edge, 864 dp, so a tile plus its 16 dp gap is 864 / visible.

Each style is one composable, chosen by `Row.style`; an unknown style uses
`Row.fallbackStyle`, then `POSTER`. Sizes are TV / phone.

| Style | Tile | Visible | Notes |
| --- | --- | --- | --- |
| `HERO` | Full width; TV: backdrop behind the top 60 %, phone: 16:10 card 92 % wide, paged | 1 | Logo or title, one-line hook, Play / Mere info. TV: the hero is the detail area on page open. Rotates per session, not per visit. |
| `CONTINUE` | 16:9, TV 176 × 99, phone 240 × 135 | TV 4.5, phone 1.6 | Still image, progress bar 4 dp in `accent` at the bottom, "S2:E5 · 12 min tilbage" under it. Play key / tap plays. |
| `POSTER` | 2:3, TV 100 × 150, phone 112 × 168 | TV 7.5, phone 3.2 | Default. Badges top-left (max 2), match bottom-left on every title with one (85 %+ green, 70–84 % white, under 70 % muted). |
| `LANDSCAPE` | 16:9, TV 142 × 80, phone 200 × 113 | TV 5.5, phone 1.9 | Title over a bottom gradient. |
| `TOP10` | Poster 2:3 TV 110 × 165 with the numeral 0.8 × tile height to its left (55 dp of it beside the poster) | TV 5, phone 2.6 | Numerals 1–10 in `top10` style, outlined `text`, filled dark (`background` with `surface` at 60 %), so they never compete with the posters. Exactly 10 items. |
| `SPOTLIGHT` | TV: 16:9 feature tiles (300 × 169) with logo and callout; while the row has focus each card fills the whole screen (backdrop, logo, callout, plot, OK/Play hints, page dots) and Left/Right turn the cards. Phone: full width 16:9, paged | 2.7 (TV), paged (phone) | Every 4–6 rows. |
| `BECAUSE` | Like `POSTER`, header shows the seed's 2:3 thumbnail (TV 36 × 54) left of the title | as POSTER | The seed is never in the row. |
| `COLLECTION` | One film series or season, only with its `seed`; without one it is drawn as posters. TV: a 16:9 lead tile (series art and logo; opens "Se alle") then all the posters, poster height; while the row has focus it fills the screen (focused film's backdrop, series eyebrow with "2 af 5 set", the film's title, facts and plot above the same tiles) | 6 | A franchise or season with its seed. |
| `PEOPLE` | Round 1:1 photos, TV 107, phone 88, name under | TV 7, phone 3.6 | Opens a person grid. |
| `FRIENDS` | Like `POSTER`, with up to 3 overlapping 28 dp avatars and the friend's rating bottom-right | as POSTER | Says who, never just a count. |
| `MOOD` | Row of chips; choosing one filters the row under it in place | — | One per page, low down. |
| `COMING` | 16:9 with a date chip ("Fre 3. jan") and countdown | as LANDSCAPE | Sorted by date. |
| `TRAILERS` | 16:9; TV previews the focused trailer muted in the detail-area backdrop after 1.5 s (not in Calm mode), never inside the tile | as LANDSCAPE | Phone: tap opens the trailer. |
| `GRID` | 2 × 3 mini grid with a "Se alle" tile | 1 | Opens the full grid. |

Each row ends with a **"Se alle"** tile when `browsable` is true and the row has
more than the visible count. Pressing the row title (phone) or Up/OK on the row
header (TV) opens the same grid.

## Screens

### TV home (also Film and Serier)

- **Top 40 %: the detail area.** Behind it, the focused card's ambient
  backdrop (`artwork.ambient`, else backdrop) with a left-to-right scrim
  (92 % → 0 % over the first 60 % of the width) and a bottom scrim into
  `background`. In front, left-aligned in the safe area: logo (max 360 × 120 dp)
  or title, then meta line (year · runtime · age · match %), then the one-line
  reason or callout in `accent`, then two lines of plot in `textMuted`.
  On page open the hero item fills it, with Play and Mere info buttons
  focusable above the first row.
- **Rows** below, as above.
- **Rail** on the left: Søg, Hjem, Film, Serier, Min liste, then the profile
  avatar at the bottom. Hjem selected on open.

### "Se alle" grid (TV and phone)

- Header: row title, item count ("48 titler").
- **Sort and filter bar** (TV: reached with Up from the grid; phone: sticky under
  the top bar):
  - Sort chip showing the current sort; opens a list of the row's `sorts`.
  - Filter chips for the facets the row actually has: Type (Film/Serier),
    Genre, Årti, Længde, Sprog, Aldersgrænse, Min. vurdering, Set/Ikke set/Startet,
    På min liste, Kvalitet (4K/HDR/Dolby Vision), Venner har set.
  - Active filters show as removable chips; "Ryd filtre" clears all.
  - Counts next to facet values come from `facets`; values with 0 are hidden.
  - The result count updates as you choose; the grid keeps focus on the first
    tile after a change.
- Grid: posters, TV 6 columns, phone 3 (4 on tablets). Paging by cursor; the
  next page loads 2 rows before the end.
- The chosen sort and filters are remembered per row kind for the session.

### Title page

- Full-bleed backdrop, logo, meta line, genres, plot (3 lines, "Mere" expands).
- Buttons: **Afspil** / **Fortsæt S2:E5** (accent gradient), Trailer (when the
  title has one), Min liste (toggle), Bedøm (1–10 with thumbs shortcut), Hvorfor?.
- "Fordi du så X" / friends line under the buttons when present.
- Series: season tabs, then episodes as 16:9 stills with number, title,
  runtime, progress and two lines of plot.
- Rows: Medvirkende (`PEOPLE`), Mere som denne (`POSTER`), Venner (when any).
- Playback, versions, audio and subtitle choices use the forked client's
  existing title-page logic and player.

### Feedback sheet

Long-press a tile (TV and phone). A bottom sheet (TV: right-side panel 360 dp)
with the title's poster and name, then:

1. Hvorfor? (opens the Why panel: match %, up to 5 reasons, friends, and the
   seed title)
2. Ikke for mig
3. Ikke nu (30 dage)
4. Har set den
5. Færre som denne række
6. Tilføj til / Fjern fra Min liste
7. Bedøm

### Search

TV: on-screen keyboard left, results grid right, voice button. Phone: search
field at the top. Typing searches titles; a "Prøv en stemning" chip switches to
mood search ("noget varmt og sjovt i aften"). Recent searches and a few mood
suggestions when empty.

### Phone home

- Top bar: Lantern wordmark left, cast and profile avatar right; mood chips
  under it scroll away.
- Hero: 16:10 paged card at the top (swipe for the 5 hero items), dots under it.
- Rows as specified, vertical scroll; status bar tinted by the hero's colour.
- Bottom tabs: Hjem, Søg, Nyt og kommende, Min side.
- Poster → title page uses the existing shared-element transition.
- Long-press opens the feedback sheet; haptic tick on open.

## States

- **Loading:** show the cached page instantly when there is one; otherwise
  skeleton rows (flat `surface2` tiles, no shimmer on TV).
- **Empty row:** never shown; the server drops rows with fewer than 4 titles.
- **Errors:** a calm one-line message with "Prøv igen"; never a blank screen.
  If lantern-tv-api is unreachable, fall back to the forked client's own Silo
  home so the app still works.

## Accessibility

- Every focusable item has a content description (title, year, progress).
- Contrast: text on scrims at least 4.5:1.
- Font scale up to 1.3 without clipping on phone; TV uses the forked theme's
  0.86 scale baseline.

## Phone tabs, catalog and people (round 2)

### Bottom tabs

Hjem, Film, Serier, Nyt og kommende, Min side (this replaces the earlier
"Hjem, Søg, …" list: search stays in every tab's top bar). Built without
touching the forked client's `Tab` enum or its bar: the five tabs live
inside the upstream Home tab (`LanternHomeTab` in the androidApp glue
draws the chosen one), and MainScreen's bar call is wrapped in
`LanternBottomBarOr`, which draws Lantern's bar instead (2 upstream lines).
The upstream tabs that are not Lantern tabs (Biblioteker, Til dig,
Kalender, Downloads) stay real upstream destinations, opened from Min side;
while one is showing, Lantern's bar marks Min side. When Hjem falls back to
the Silo home (lantern-tv-api unreachable), the upstream bar comes back.
"Nyt og kommende" gets a slightly wider slot so its name fits at 10.5 sp.
Back on any tab but Hjem goes to Hjem.

### Film and Serier

The pages "movie" and "tv" drawn like Hjem, with the tab's name in the top
bar instead of the wordmark and no mood shortcuts. The genres row (kind
`genres`, cards with `open_catalog`) is drawn as genre tiles: 168 × 94 dp,
backdrop with a left scrim, name and count, two lines that scroll sideways,
and an "Alle film (1.204)" pill in its header. When the page has no genres
row, the phone builds one from `GET /v1/catalog/{type}/genres` and puts it
after the first row; the count comes from the card's meta or a `limit=1`
catalog request.

### Catalog grid

`lantern_catalog/{type}?genre=`: "Se alle" over the whole catalog. Genre
chips across the top ("Alle" first) switch in place; sort defaults to
Populære; every filter (Årti, Længde, Sprog, Land, Aldersgrænse, Min.
vurdering, Set, Min liste, Venner, Kvalitet) with facet counts; no Type
filter. Aldersgrænse counts are cumulative ("Op til 11 år" counts A, 7 and
11). "Nulstil" in the header whenever sort or filters differ from a fresh
grid. Sort and filters are remembered for the session per catalog type and,
in "Se alle", per row base kind ("movie.theme:2" → "theme").

**Lazy loading** (grids, catalog, person rows): 30 cards per request, cursor
paging when the grid is two rows from its end, skeleton tiles for the page
on its way (never a full-screen spinner after the first page). A new sort,
filter or genre cancels the request in flight and keeps the old grid dimmed
(40 %) with a thin accent line until the new first page lands. Images are
requested at tile size with ThumbHash placeholders.

### Nyt og kommende

Built on the phone from the home page's rows, by base kind: `new` / `added`
(Nyt på Lantern), `released`, anything with `season` (Nye sæsoner), and
`coming` or COMING style (Kommer snart). Large 296 × 166 dp landscape cards
with a date chip, a countdown and the title under them. Empty state when
none of these rows exist.

What the server could add to make it better: a page `GET /v1/pages/new`
with these sections built for the purpose (more than a row's worth each,
release dates on every card as ISO dates in `meta`, the season number for
new seasons, "Tilføjet i går" callouts), and "Påmind mig" (a reminder) for
coming titles.

### Min side

Profile header (avatar, name, "Skift profil"), "Fortsæt med at se" and
"Min liste" from the home page's rows when present, then entries: Min liste
(the forked client's watchlist), Downloads (only when something is
downloaded, as the upstream tab), Kalender, Historik, Biblioteker, Til dig,
Ønsker (when requests are on), Indstillinger; Rolig tilstand; Log ud.

### Person page

`lantern_person/{tmdbId}` from `GET /v1/people/{id}`: blurred photo wash,
2:3 portrait, name, "Kendt for …", "Født 1965", biography (four lines,
"Mere"), then the server's rows ("Som skuespiller", "Som instruktør").
Under the facts a **Følg / Følger** button (`POST /v1/people/{id}/follow`):
it flips at once (phone: with a haptic tick) and rolls back with a calm
line when the server says no. Each person row (browsable through
`/v1/rows/person:<id>:<role>`) says "Se alle" in its header (phone: text
and chevron; TV: shown beside the title, OK on the header opens the grid).

### "Færre som denne række"

Sends `fewer_row` with the row id. The row, and every row of the same kind
on the page, leaves at once; the snackbar says "Du vil se færre rækker som
“…”" with Fortryd for 5 s (`undo_fewer_row`). A failed request brings the
rows back with a line.

## Nyt og kommende (round 3)

Both apps draw lantern-tv-api's page `new` (`GET /v1/pages/new`): rows
`new_episodes`, `upcoming` (COMING), `new_seasons`, `people_new`,
`new_for_you`, `released`, `requests`, in the server's order, no hero.
The phone falls back to the home page's rows (above) only when that page
fails with nothing to show. TV: "Nyt og kommende" sits in the rail between
Serier and Min liste.

- Dates come from `Card.date` (ISO 8601, read in the device's zone):
  chips say "I dag", "I morgen", "I går", else "Fre 3. jan"; what is still
  to come more than a day off gets "om 3 dage" (English: Today, Tomorrow,
  Fri 3 Jan, in 3 days). `LanternFormat.dayLabel` / `countdown` / `ago`.
- Episodes keep "S4:E2" first in their meta line; a countdown goes right
  after it so a long episode title never hides it.
- Request cards show their state (`callout`) as a chip on the poster,
  "Klar" in `success`, anything else in `accent`, with "for 5 dage siden"
  under. A request id (`request-<movie|tv>-<tmdb id>`) opens the forked
  client's own request page (`NavIntent.OpenRequest`; the client calls
  series "series").
- Phone: the server's row title is the header (a coloured dot per
  section); "Se alle" when a row has more than four large cards or six
  posters, or more on the server. TV: the detail area's meta line starts
  with the day.

### TV page rows must fit (rule)

A TV page row sits with its top at the focused-row line (55 % down a 540 dp
screen), so no tile in a page row is taller than 170 dp (`TvTileSize.maxRowTile`,
checked by a test). Rows that need more (SPOTLIGHT, HERO, COLLECTION) are
compact until they get focus and then take the whole screen: the page scrolls
the row to the top, hides the detail area and the rows above, and gives the
row the screen's size (`RowStage`).

## Browsing and discovery (wave)

From `docs/lantern/wave-contract.md`. Strings live in
`values/strings_browse_wave.xml` (`hyg_w_*`, Danish; English in `values-en`).

- **Universal search** (both apps): when the answer has `top` or
  `sections`, the results are the top match drawn large ("Bedste match":
  a person with a round photo, a title with its backdrop), then the
  server's sections in its order (Personer → person page, "Film med …",
  Titler, Filmserier → series page, Genrer → the catalog with the genre
  chosen); each card once across sections. An older server's plain
  `items` still show as the grid. Recent searches are kept per profile on
  the device (`RecentSearches`, newest first, eight, "Ryd"). Phone: a
  microphone in the empty field uses the system recogniser
  (`RecognizerIntent`); TV keeps its keyboard and the app's voice key.
- **Netværk og studier**: `Style.LOGO` rows draw each brand's logo on a
  light 16:9 card (TV 176 × 99 dp, inside the 170 dp rule; phone
  144 × 81 dp) with "124 titler" under it; no "Se alle". A brand opens its
  page: the logo card, name, "Tv-netværk · 124 titler" over the detail area
  (TV) or a washed backdrop (phone), then its rows; "Se alle" on a row sorts
  and filters like the catalog. Film series (`open_collection`) open as a
  page of their own (the series as hero, the collection row).
- **Mine lister**: from Min liste (TV: a chip beside Film/Serier) and Min
  side (phone): own lists, then "Smarte lister"; four posters per list,
  "Smart" chip; a list opens as the browse grid (`GET /v1/lists/{id}`).
- **Kalender** (`GET /v1/calendar?days=30&daysBack=2`): "Kommer snart"
  shows *titles* (one card per premiere, new season or coming film, from
  what the user follows and what fits their taste; never a series already
  in "Nye afsnit"); the calendar shows *what airs when*. On "Nyt og
  kommende" it is a compact **"Denne uge"** block after "Kommer snart"
  (`CalendarAgenda.onPage`): the next seven days, at most six entries,
  grouped by day ("I dag", "I morgen", "Tirs 29. dec"), each a line with
  the time (when known), the series, "S2:E5 · Episodetitel" and a chip
  (Se nu, Ny serie, Ny sæson, Sæsonfinale); films "Kommer snart" already
  shows are left out; "+2 mere i denne uge" and "Hele kalenderen ›" open
  the full calendar. Phone: the block is a card of lines; TV: a row of
  236 × 100 dp agenda cards ending in a "Hele kalenderen" tile (inside the
  170 dp rule). **Hele kalenderen** is its own screen (`lantern_calendar`
  on both apps): the last two days (what just aired; "Se nu" plays it when
  it is on the server) and the next 30, by day. Phone: a vertical agenda
  with sticky day headers and stills, opening near today. TV: the agenda
  on the right (Up/Down), the focused entry large on the left. OK opens
  the title, holding OK (long-press) the feedback sheet, Play plays what
  has aired. Strings in `values/strings_calendar.xml` (`hyg_cal_*`).
- **Blev du færdig?** (`did_you_finish` row): a card opens the question
  (TV side panel, phone sheet): Ja / Sæt på pause / Stop / Ikke nu. The card
  leaves at once and comes back if the server says no.
- **Overrask mig**: TV: a third hero button on Hjem; phone: a die in the top
  bar. One pick with its reason, Afspil, Mere info, En anden.
- **Badges**: codes get labels (`BadgeLabels`): "Sidste chance" and "Nyt
  afsnit" in accent first, then "4K", "HDR", "Set", "Dansk tale"; layout
  codes (`watchlist`, `next`, `current`, `request`) are not drawn.
- **Live pages**: Silo's home socket revalidates the pages on screen; a page
  shown again after playback is fetched again; finished titles leave every
  row at once (`FinishedTitles`); a fresh page polls
  `GET /v1/pages/{id}/version` on resume. The cached page still shows first.
- **Impressions** count only rows really on screen (TV: not hidden above the
  focused row, middle inside the screen; phone: half the row inside the
  window), never prefetched or deferred rows below the fold.
- **Motion** (none in Calm mode): tiles spring to 1.06 on focus, the first
  rows rise in one after another on a page's first show, progress bars fill,
  the focused card's colour washes the page, the phone hero moves at half
  speed as the page scrolls, TV titles open with a short fade and scale.
  Low-RAM TVs keep the spring but skip the entrance, fills and crossfades.

## Phone remote for the TV app

The forked phone→TV remote only carried playback (launch, transport,
tracks), so with nothing playing the phone could not move around the TV,
and the TV covered its screens with a standby page while a phone was
connected. Lantern adds to it, keeping the protocol compatible:

- **Protocol:** feature `lantern_remote_v1` in both hellos, and two frame
  types sent only to peers that list it (older peers drop unknown types):
  `hyg_remote` (phone→TV: `key` up/down/left/right/ok/long_ok/back/home/
  play_pause/search, or `text` for the TV's search, or `openContentId`) and
  `hyg_screen` (TV→phone: browse/title/search/player/other, the focused
  title with its poster, and whether search takes text).
- **TV:** keys are played into the app as the TV remote's (through the
  player's key bridge and the window; Back through the views, then the back
  dispatcher). Hjem and Søg pick the rail page, typed text lands in search,
  "open" opens the title page; Home, Søg, typing and "open" leave a playing
  title alone. No standby cover for a controller that lists the feature.
- **Phone:** picking a TV in the header opens the remote. With nothing
  playing it is the pad: "På Stue" with what the TV shows, a round pad
  (tap the arrows or OK, swipe like a touchpad, one press per 56 dp, hold OK
  for the feedback panel), then Tilbage, Hjem, Søg (typing goes to the TV
  250 ms after the last letter) and Afspil/Pause. While a title plays,
  "Afspilning | Fjernbetjening" switches between the forked now-playing
  controls and the pad. "Vis på tv" in the title page's Mere sheet opens the
  title on the TV. The now-playing bar rests in a 52 dp card above
  Lantern's tabs.

## Lists and friends (phone and tablet)

Strings in `values/strings_social.xml` (`hyg_so_*`, Danish; English in `values-en`).
Contract: wave-contract.md, "Lists and friends".

- **Mine lister** (Min side): own lists (with the members' avatars), then
  smart lists; "+" makes a new list (a name, "Opret") and opens it.
  Windows 840 dp and wider (tablets) show two panes: the lists (360 dp) on
  the left, the chosen list with its editor on the right.
- **A list** (`lantern_list/{id}`, also a friend's list): name,
  description, "9 titler · Delt af Mette", the members' avatars ("Med Mette
  og Bo", opens Deltagere), then the posters in the list's own order. The
  owner and collaborators get **Rediger**: name and description (Gem shows
  once something changed), "Tilføj titler" (a search sheet; + adds, ✓ when
  on the list; new titles come first), "Deltagere", then each title as a
  row: hold the handle and drag to move (the row follows the finger and
  lands where it is let go) or the arrows, and the cross takes it off.
  Every change shows at once and goes back with a line if the server says
  no. The owner ends with "Slet liste", a collaborator with "Forlad
  listen", each asked once more in a sheet. **Deltagere**: who is on it
  (Ejer first); the owner removes people and adds friends. A friend's list
  and smart lists read only (no Rediger).
- **Venner** (Min side, with the count of recommendations not opened):
  "Find venner" (search by name: Tilføj / Sendt / Venner / Accepter),
  Venneanmodninger (Afvis / Accepter; sent ones "Venter på svar"),
  **Anbefalet til dig** (poster, "Mette anbefaler den · for 2 dage siden",
  a "Ny" tag until opened, the note in quotes, "Fjern" and "Tak" → "Tak
  sendt"), Dine venner ("91 % match", opens their page), Du har anbefalet
  ("Mette sagde tak"). Tablets: two columns (people left, recommendations
  right).
- **A friend's page** (`lantern_friend/{username}`): big avatar, name,
  "Jeres match" (green from 85 %, "23 titler I begge har bedømt"), counts
  and their average, then rows Ser nu, Set for nylig (their score on each
  poster), I kan begge lide, I vil begge se, their Lister, and a quiet
  "Fjern som ven" (asked once more).
- **Hjem** (phone and TV): "Anbefalet af venner" / "Mette anbefaler" as a
  FRIENDS row; the phone writes the note (or "Mette anbefaler den") under
  each poster, the TV shows the note as the detail area's callout and
  "Mette anbefaler den" under the tile. Long-press: "Fjern anbefalingen"
  first.
- **Title page**: "Anbefal til en ven" picks a friend (avatar, name,
  @username) and takes a note; "Tilføj til liste" has "Ny liste" — as before.

## Wave 4: the year, the season and the screen at rest

Strings in `values/strings_extras.xml` (`hyg_x_*`, Danish; English in
`values-en`). Logic in `io.github.steffenbb.lanterntv.core.extras` (tested).

- **Sæsonpynt** (setting, on by default; Min side / the TV profile menu): a
  draw-only particle layer over Hjem — snow 1–26 Dec, a few firework sparks
  28 Dec–2 Jan, confetti the week before fastelavnssøndag and its Monday,
  petals Palm Sunday–2nd Easter Day, embers 21–24 June, leaves 25–31 Oct.
  Never in Calm mode or on low-RAM devices; no focus, no accessibility node.
- **Screensaver** (TV): Android's screensaver "Lantern" (a DreamService)
  and, when that is not chosen, the app's own after 10 minutes on Hjem
  without a key press (profile menu: Fra / 5 / 10 / 15 / 30 min). Backdrops
  of unseen, well-matched titles, 12 s each, slow Ken Burns (Calm mode:
  crossfade only), logo or title, clock, "Ikke set endnu · 94 % match",
  "OK åbner titlen"; any other key ends it. "Familievenlig pauseskærm".
- **Dit år / Din måned**: TV full-screen slides (Left/Right, OK opens the
  slide's first title or person, dots and "2 af 9"); phone stories (tap
  right/left, bars on top, 7 s each, still in Calm mode). Entries: Min side,
  the TV profile menu; Hjem offers it once per period (1–14 January for the
  year before, the 1st–5th for last month) when it has slides.
- **Hvad skete der sidst?**: TV side panel / phone sheet, "Sæson 2 til og
  med afsnit 4 · uden spoilere", from Mere on a started series and before
  playing on after more than 14 days away (Afspil / Spring over).
- **Hvor kender jeg dem fra?**: the cast with "Set i Borgen (2022)" (people
  the user knows first, guest stars marked): Mere on the title page (TV
  panel, phone sheet), the TV player's Info pane (read only), and the phone
  remote while a title plays on the TV. The line is gender-neutral ("Set
  i …"): the data has no pronouns.
- **Player**: skip preview ("Spring forsmag over") from Silo's preview
  marker; "Ser du stadig med?" after 3 autoplays, 2 from 23:00 to 05:00;
  resume rewinds 5 s.
