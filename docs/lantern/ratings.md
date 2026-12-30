# Ratings: Rotten Tomatoes, IMDb, TMDB (and Trakt)

What the apps show of other sites' ratings, where it comes from, and why.

## Source: Silo (no key, no extra service)

Silo already knows each title's ratings and puts them on every catalog card
and item: `rating_imdb`, `rating_tmdb` (0–10), `rating_rt_critic`
(Rotten Tomatoes' Tomatometer, %) and `rating_rt_audience` (Popcornmeter, %).
Lantern Track reads Silo's catalog anyway (`integrations/silo_catalog.py`),
so we keep what Silo gives and pass it on. There is no API key to set, no
quota and no new scheduled job.

Silo does **not** give Metacritic, Letterboxd, review counts or Rotten
Tomatoes' "Certified Fresh", so the apps show none of them. Trakt's rating
comes from Lantern Track's own Trakt read (`integrations/trakt.py`, already
running) and is shown when at least 5 Trakt users rated the title.

### Alternatives considered (not used)

| Service | What it has | Free limit | Why not |
| --- | --- | --- | --- |
| MDBList (api.mdblist.com) | IMDb, RT critics + audience, Metacritic, Letterboxd, Trakt, TMDB, in one call; batch of 200 ids | 1 000 requests/day, 1 000 reads per 5 min | Needs a key and a job; Silo already has RT and IMDb |
| OMDb (omdbapi.com) | IMDb, RT critics, Metacritic; one title per call, by IMDb id | 1 000/day | No RT audience; a key |
| TMDB | Its own score only | – | Already in Silo |

If Metacritic or Letterboxd are wanted later, MDBList is the one to add: a
batch lookup (`POST /tmdb/{movie|show}/`, up to 200 ids, `?apikey=`) would
cover the whole catalog in a few requests a day.

## The path

1. **Lantern Track** – `silo_catalog._card_fields` keeps the four numbers on
   `SiloTitle` (`imdb_rating`, `tmdb_rating`, `rt_critics`, `rt_audience`;
   additive migration `users 0102`). They change when the next catalog read
   sees a new value. The catalog file (DuckDB) carries `imdb_rating`,
   `rt_critics` and `rt_audience` for sorting.
2. **Lantern Track app API** (`integrations/silo_ratings.py`):
   - every card: `"ratings": {"imdb", "rt_critics", "rt_audience", "tmdb", "trakt"}`
     or null; read from one cached map of rated titles (cache key follows the
     catalog version; a process keeps its copy 5 min), so cards cost no query;
   - title view: `"ratings_detail": {source: {"value", "votes", "state"}}`,
     with `state` `fresh`/`rotten` (critics) and `upright`/`spilled`
     (audience) from the score: **60 % and up is fresh/upright**;
   - catalog sorts `rt` (critics, then audience) and `imdb`; titles without a
     number last. A catalog file built before the columns existed sorts as
     `rating` instead of failing, until the next build.
3. **lantern-tv-api** – `Ratings` gains optional `rtCritics`, `rtAudience`,
   `trakt`, `rtState`; `TitleDetail.externalRatings` lists
   `ExternalRating(source, value, votes, state)` in display order
   (RT critics, RT audience, IMDb, TMDB, Trakt). On a title page Silo's own
   item (`rating_rt_critic`, `rating_rt_audience`, `rating_imdb`) is read live
   and wins over Lantern Track's copy; a title only Silo knows still gets
   them. New `Sort.ROTTEN_TOMATOES` (`"rt"`) and `Sort.IMDB` (`"imdb"`) for the
   catalog and for "Se alle" rows. All fields optional: old apps and old
   servers decode as before (old apps drop unknown sorts in
   `LanternJson.sanitize`).
4. **Apps** (`lantern/core/ratings`):
   - title pages (phone and TV): chips, drawn as plain shapes and words, no
     copied logos: a tomato (red, fresh) or green round (rotten) with the %;
     a popcorn bucket (gold upright, grey spilled); "IMDb", "TMDB" (only
     without IMDb) and "Trakt" word badges. Phone shows at most 4.
   - TV detail area and long-press panel: the meta line ends with
     `🍅 92 % · IMDb 7,8` (RT critics, else 🍿 audience; IMDb, else TMDB).
   - sort sheets: "Rotten Tomatoes" and "IMDb".

## What the owner needs to do

Nothing beyond deploying: no environment variables. After the deploy, new
titles get their numbers at once (the hourly "catalog news" read); titles
already known get them at the weekly full catalog pass (Sunday 05:11,
`silo_catalog_full`) or a user's next full read. The next catalog file build
after that enables the two sorts. To fill everything at once, run the task
"Silo: catalog full" by hand once.
