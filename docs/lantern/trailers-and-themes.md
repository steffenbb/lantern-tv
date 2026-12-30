# Trailers that play by themselves, and theme songs

The owner asked for two things:

- **A)** auto-playing (muted) trailers on the home screen on TV and tablet,
  without storing YouTube videos on your server;
- **B)** a series' theme song on repeat on its title page (Silo's own theme
  setting has never played anything for the owner).

This page is the research (December 2026), the decision, and what was built.

## What the others do

| App | Trailers / previews | Theme music |
| --- | --- | --- |
| **Plex** | "Trailers & Extras" from a *licensed online provider*, streamed on demand, Plex Pass only ([Plex support](https://support.plex.tv/articles/202934883-cinema-trailers-extras/)). Not open to other apps. Hero autoplay is a forum request, not a feature ([forum](https://forums.plex.tv/t/nextflix-background-trailer-player/288440)). | TV themes from Plex's own service, `https://tvthemes.plexapp.com/<TheTVDB id>.mp3`, MP3s of at most 30 s "to abide by copyright restrictions" ([Plex support](https://support.plex.tv/articles/201572843-tv-theme-music-submissions/)); or a local `theme.mp3` in the show folder ([Plex support](https://support.plex.tv/articles/201448016-how-do-i-add-theme-music-for-a-tv-show/)). |
| **Jellyfin** | The official Android TV app has no spotlight trailers; the YouTube trailer plugin "no longer works with the changes to YouTube" (Jan 2025) ([forum](https://forum.jellyfin.org/t-solved-tmdb-trailers-don%E2%80%99t-work-in-jellyfin-android-tv-app?pid=49598)). Users point to Moonfin ([forum](https://forum.jellyfin.org/t-spotlight-trailers-on-the-homepage?pid=70174)). | Server plugins download `theme.mp3` files: the old *TV Theme Songs* plugin used Plex's service; *Themerr* uses ThemerrDB (a list of **YouTube** links) and downloads them ([Themerr docs](https://docs.lizardbyte.dev/projects/themerr-jellyfin/latest/about/overview.html)). |
| **Moonfin** (Jellyfin fork, Android TV) | YouTube trailer previews in the app via **Invidious** with SponsorBlock ([Emby forum](https://emby.media/community/topic/148700-moonfin-a-new-cross-platform-client/?tab=comments)). | Plays the server's theme files. |
| **Emby** | Local trailers, "cinema intros" from downloaded trailers. | *TV Theme Music* plugin, which downloads from Plex's service ([Emby forum](https://emby.media/community/topic/1073-tv-theme-music-plugin-questions-and-support-thread/page/15)). |
| **Kodi / SmartTube / NewPipe** | YouTube streams extracted on the device (NewPipeExtractor, SmartTube's own core), played in their own player. | — |
| **Silo** (our server) | Local trailer extras, played like any item through a playback session; a server-side "find trailer" job (`/catalog/items/{id}/trailers/refresh`). | Local themes (`themes` on the item), played through a short-lived grant (`POST …/themes/{id}/playback`). |

## Trailers: the options for us

| Option | Storage | Dependency / licence | Risk | Verdict |
| --- | --- | --- | --- | --- |
| **Silo's local trailer extras**, muted | none new (the files are on the owner's server) | none | Needs a full Silo **playback session** (protocol v3: codec capabilities, admission, progress, the app's one `PlaybackSessionManager` that also runs the real player). A preview would start, replan and stop real sessions while browsing and could disturb "Fortsæt". | Right source, but **not built now**: it needs a separate, light session path in the forked player. Kept first in the source order (`siloInline`) for when it exists. Most titles have no local trailer today anyway. |
| **YouTube on-device extraction** (NewPipeExtractor → ExoPlayer) | none | GPL-3.0 (fine for a private AGPL fork) but published **only on JitPack** (Maven Central has snapshots only) ([README](https://github.com/TeamNewPipe/NewPipeExtractor)); our build only reaches Maven Central/Google with strict checksum verification. | Breaks whenever YouTube changes; needs frequent updates; against YouTube's terms (downloading/stream extraction). | **No.** Not addable without loosening the build, and fragile. |
| **YouTube's embedded player** (IFrame Player API in the system WebView) | none: YouTube streams it | none (platform `WebView`) | YouTube's [Required Minimum Functionality](https://developers.google.com/youtube/terms/required-minimum-functionality): at least 200×200, one autoplaying player per screen, start only when visible, identify the app through the `Referer` (`https://<application id>`), **no overlays in front of the player**, no changes to the player beyond the API. Error 153 when the Referer is missing ([Iframely](https://iframely.com/help/501993-you-tube-error-153-in-android-web-view)). Android TV and Google TV ship the system WebView. | **Chosen.** Works today, no dependency, no storage, nothing downloaded. Two deviations, see below. |
| **KinoCheck API** | — | API key | Its videos are YouTube uploads; the API returns `youtube_video_id`s, no files ([api.kinocheck.com](https://api.kinocheck.com/)). | Same as YouTube; not needed (TMDB already gives the keys). |
| Apple trailers / Internet Video Archive | — | IVA is paid and licensed (what Plex uses) | Apple's trailer site is gone. | No. |
| Silo's "find trailer" job (downloads to the **Silo server**) or a Lantern Track `yt-dlp` job | on the owner's media disk, not your server | `yt-dlp` | YouTube's terms; storage | Plan only (wave-contract "Trailer download job"); the owner's call. Would turn YouTube trailers into local ones. |

## Theme songs: the options

| Source | How | Verdict |
| --- | --- | --- |
| **Silo `themes`** (`theme.mp3` beside the series) | The item detail carries `themes {owner_id, items[]}`; the app asks Silo for a grant and streams it. Silo's own setting only plays on the forked detail pages, which Lantern replaced — that is why it "never worked". | **First.** |
| **Plex's TV themes** `https://tvthemes.plexapp.com/<tvdb>.mp3` | Public, keyed by TheTVDB id (Silo's item detail has `tvdb_id`), 30-second MP3s, still used by Emby's plugin in 2025. Cloudflare answers **403** to data-centre addresses (this sandbox, likely your server too), so the server-side HEAD check cannot always tell. | **Second.** lantern-tv-api offers the URL unless Plex said 404; the app streams it from the owner's network. |
| ThemerrDB / TelevisionTunes | YouTube links / a website to download from | No (YouTube extraction or downloading). |

Terms: Plex's themes are meant for Plex's own agents; using them from a private
app for one household is low-risk but not a licence. Nothing is stored or
re-published.

## Decision and what was built

**Trailers (A).** The TV detail area (home, Film, Serier, …) and the phone and
tablet hero play the focused title's YouTube trailer **muted** in YouTube's
own embedded player:

- lantern-tv-api gives cards a `preview`: the local trailer with
  `youtubeKey` beside it, else the YouTube trailer (TMDB's, through Silo's
  `videos`). Title pages fill a cache; a page also looks up its hero's and
  first rows' previews in the background (≤ 6 Silo reads, never waited on),
  so they appear on the next load.
- The app (`io.github.steffenbb.lanterntv.core.media`): `TrailerPreviews.source` picks the
  source (local inline when possible — not yet —, then YouTube);
  `YouTubePreview` is a passive WebView (never focusable, no keys or touches,
  so the D-pad is untouched) loading the IFrame API from a page with base URL
  `https://io.github.steffenbb.lanterntv/` (the Referer YouTube requires), `mute=1`,
  `autoplay=1`, `controls=0`, `loop=1`. It stays invisible until YouTube
  reports "playing", fades in over 500 ms, and disappears if YouTube refuses
  (embedding off, autoplay blocked). It pauses with the app and is destroyed
  on focus change.
- TV: starts 1.5 s after focus settles, in the detail-area backdrop (not in
  tiles; one player per screen; no tile grows). Never in Calm mode, on
  low-RAM TVs, or with "Spil previews automatisk" off (that switch is the
  TV's "Trailere fra YouTube").
- Phone/tablet: the settled hero page, 1.5 s in; the hero then waits 45 s
  instead of 7 s before moving on. Never in Calm mode, on low-RAM devices,
  **on mobile data** (metered networks), or with "Trailere fra YouTube" off
  (Min side, on by default).

**Owner decisions (YouTube's terms):** the detail text and the backdrop's
shade are drawn **over** the playing video on TV (the RMF forbids overlays in
front of the player), and the video is cropped to fill the backdrop. Both are
needed for the design; turning "Spil previews automatisk" / "Trailere fra
YouTube" off removes them entirely. A private, sideloaded app is not
reviewed by YouTube, but this is not "by the book".

**Theme songs (B).** lantern-tv-api returns `theme` on `TitleDetail`: Silo's
own theme, else Plex's by TheTVDB id for series. Both title pages (TV and
phone/tablet) play it through Silo's own theme engine
(`ThemeMusicCoordinator`/`ThemeMusicPlayer`, our own instance
`LanternThemeSongs`): fades in 1 s after the page opens to 35 % volume,
loops, fades out when the page leaves or the app goes to the background,
continues on a next page with the same theme, and stops at once when a video
starts (and audio focus would stop it anyway). Not in Calm mode; the setting
"Titelmelodier" (TV profile menu, phone Min side) is on by default.

## Not built, and why

- **Muted previews of Silo's local trailers.** Needs a light playback path
  beside the real player (a session that never touches progress or the
  active video attempt). Worth doing once local trailers are common (e.g.
  after the trailer download job).
- **On-device YouTube extraction** (higher quality, no YouTube UI): JitPack
  only, would need the build's verification loosened; fragile; ToS.
- **Theme songs on film pages from Plex**: Plex's service is TV only. Films
  play Silo's own theme when the owner adds one.


## Owner's decision (26 Dec 2026)

Keep both as built: muted YouTube previews in the TV detail area and the
phone/tablet hero (with the title text and shading drawn over them), and
Plex's public TV themes after Silo's own. "Private household app: we take
the chance." Silo's local trailers become the first source once the player
has a lightweight preview session.

## Update (27 Dec 2026): ThemerrDB instead of Plex

The Shield's diagnostics showed every Plex theme failing: `tvthemes.plexapp.com`
now answers Cloudflare's "you have been blocked" to everything outside Plex's own
apps, home networks included. Plex themes are off by default (`THEMES_URL` blank).

Theme order now: Silo's own `themes` → **ThemerrDB** (LizardByte's community list
of YouTube theme songs by TMDB id, read from
`https://raw.githubusercontent.com/LizardByte/ThemerrDB/database/{movies|tv_shows}/themoviedb/<id>.json`,
`THEMERR_URL`, answers kept 7 days) → Plex when `THEMES_URL` is set. A ThemerrDB
theme reaches the app as `ThemeSong(site = "youtube", themeId = <video id>)` and
plays in the screen's pooled YouTube player, invisible and taking no room, its
sound fading in to 35 (trailers: 70). Films get themes too. Never with
"Titelmelodier" off, in Calm mode or on a metered network.
