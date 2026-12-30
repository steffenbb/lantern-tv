package io.github.steffenbb.lanterntv.phone

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Episode
import io.github.steffenbb.lanterntv.api.model.Facets
import io.github.steffenbb.lanterntv.api.model.Friend
import io.github.steffenbb.lanterntv.api.model.FriendActivity
import io.github.steffenbb.lanterntv.api.model.MyState
import io.github.steffenbb.lanterntv.api.model.Person
import io.github.steffenbb.lanterntv.api.model.Reason
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Ratings
import io.github.steffenbb.lanterntv.api.model.SeasonEpisodes
import io.github.steffenbb.lanterntv.api.model.SeasonSummary
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.TitleDetail
import io.github.steffenbb.lanterntv.api.model.Trailer
import io.github.steffenbb.lanterntv.api.model.Why
import io.github.steffenbb.lanterntv.api.model.WhyFriends
import io.github.steffenbb.lanterntv.api.model.WhyTitle

/**
 * Rich fake data for the screenshot tests: Danish titles with æ, ø and å,
 * long titles, cards without images, dark and light logos. Image links use
 * the fake:// scheme that [FakeImages] paints.
 */
object FakeData {
    private fun art(slug: String, color: String, logo: Boolean = true, dark: Boolean = false, still: Boolean = false) = Artwork(
        poster = "fake://poster/$slug",
        backdrop = "fake://backdrop/$slug",
        logo = if (logo) "fake://logo/$slug" + if (dark) "?dark=1" else "" else null,
        logoIsDark = dark,
        still = if (still) "fake://still/$slug" else null,
        color = color,
    )

    fun card(
        slug: String,
        title: String,
        kind: CardKind = CardKind.MOVIE,
        year: Int? = 2020,
        color: String = "#4a2f3c",
        logo: Boolean = true,
        dark: Boolean = false,
        meta: List<String> = emptyList(),
        badges: List<String> = emptyList(),
        callout: String? = null,
        match: Int? = null,
        progress: Float? = null,
        friends: List<Friend> = emptyList(),
        overview: String? = null,
        noImages: Boolean = false,
        action: Action? = null,
    ) = Card(
        id = "${kind.name.lowercase()}-$slug",
        kind = kind,
        title = title,
        year = year,
        artwork = if (noImages) Artwork() else art(slug, color, logo, dark, still = progress != null),
        progress = progress,
        meta = meta,
        badges = badges,
        callout = callout,
        match = match,
        friends = friends,
        overview = overview,
        action = action ?: Action.OpenDetail("${kind.name.lowercase()}-$slug"),
    )

    val borgen = card(
        "borgen", "Borgen – Magt & Ære", CardKind.SERIES, 2022, "#2c3e57",
        meta = listOf("4 sæsoner"), badges = listOf("Ny sæson"), callout = "Ny sæson med Birgitte Nyborg", match = 94,
        overview = "Birgitte Nyborg er blevet udenrigsminister, og et oliefund på Grønland sætter både hendes idealer og hendes familie på prøve.",
    )
    val forbrydelsen = card(
        "forbrydelsen", "Forbrydelsen", CardKind.SERIES, 2007, "#24323a", dark = true,
        meta = listOf("3 sæsoner"), match = 91, callout = "Mest gensete i huset",
        overview = "Vicekriminalkommissær Sarah Lund opklarer drabet på Nanna Birk Larsen, mens valgkampen i København raser.",
    )
    val druk = card(
        "druk", "Druk", year = 2020, color = "#5a3b22", meta = listOf("1 t 57 min"), badges = listOf("Oscar"), match = 88,
        callout = "Fordi du kunne lide Jagten",
        overview = "Fire venner og lærere tester en teori om, at mennesket er født med en halv promille for lidt i blodet.",
    )
    val jagten = card("jagten", "Jagten", year = 2012, color = "#3b4a2c", meta = listOf("1 t 55 min"), match = 86)
    val flammen = card("flammen", "Flammen & Citronen", year = 2008, color = "#5b2a22", meta = listOf("2 t 10 min"), match = 74, dark = true)
    val longTitle = card(
        "kongens", "Kongens Fald – Den Lange Fortælling om Mikkel Thøgersens Sidste Sommer", year = 1999, color = "#40304f", logo = false,
        meta = listOf("2 t 20 min"), match = 72,
    )
    val oernen = card("oernen", "Ørnen: En krimi-odyssé", CardKind.SERIES, 2004, "#2f3448", meta = listOf("3 sæsoner"), badges = listOf("4K", "HDR"), match = 81)
    val stoevet = card("stoevet", "Når støvet har lagt sig", CardKind.SERIES, 2020, "#4b3a2a", meta = listOf("1 sæson"), match = 79)
    val boelgen = card("boelgen", "Bølgen", year = 2015, color = "#22404a", meta = listOf("1 t 44 min"), match = 70)
    val klovn = card("klovn", "Klovn: The Movie", year = 2010, color = "#5c4a1e", meta = listOf("1 t 29 min"), badges = listOf("Komedie"))
    val riget = card("riget", "Riget Exodus", CardKind.SERIES, 2022, "#2a3a2a", dark = true, meta = listOf("1 sæson"), match = 83)
    val ryttere = card("ryttere", "Retfærdighedens ryttere", year = 2020, color = "#433025", meta = listOf("1 t 56 min"), match = 92)
    val nattevagten = card("nattevagten", "Nattevagten", year = 1994, color = "#1f2b3b", meta = listOf("1 t 47 min"))
    val smaa = card("smaa", "Små ulykker", year = 2002, color = "#3a3349", meta = listOf("1 t 49 min"), match = 77)
    val skammer = card("skammer", "Skammerens datter", year = 2015, color = "#4a2a4a", meta = listOf("1 t 36 min"))
    val ditte = card("ditte", "Ditte Menneskebarn", year = 1946, color = "#3d3a33", logo = false, meta = listOf("1 t 46 min"))
    val broen = card("broen", "Broen", CardKind.SERIES, 2011, "#283848", meta = listOf("4 sæsoner"), match = 90)
    val frisoer = card("frisoer", "Den skaldede frisør", year = 2012, color = "#5a4a32", meta = listOf("1 t 56 min"))
    val noArt = card("efterklang", "Efterklang", year = 2023, noImages = true, meta = listOf("1 t 31 min"), match = 71)
    val laerkevej = card("laerkevej", "Lærkevej", CardKind.SERIES, 2009, "#3e4a2e", meta = listOf("3 sæsoner"))
    val matador = card("matador", "Matador", CardKind.SERIES, 1978, "#4a3826", meta = listOf("24 afsnit"), badges = listOf("Klassiker"), match = 87)
    val pusher = card("pusher", "Pusher", year = 1996, color = "#3a2222", meta = listOf("1 t 45 min"))
    val babette = card("babette", "Babettes gæstebud", year = 1987, color = "#4a3a2e", meta = listOf("1 t 43 min"), match = 80)
    val dronningen = card("dronningen", "Dronningen", year = 2019, color = "#3c2a33", meta = listOf("2 t 7 min"))

    val all = listOf(
        borgen, forbrydelsen, druk, jagten, flammen, longTitle, oernen, stoevet, boelgen, klovn, riget, ryttere,
        nattevagten, smaa, skammer, ditte, broen, frisoer, noArt, laerkevej, matador, pusher, babette, dronningen,
    )

    private val mette = Friend("Mette", rating = 9)
    private val jonas = Friend("Jonas", rating = 8)
    private val sofie = Friend("Sofie")
    private val ali = Friend("Ali", rating = 7)

    val hero = listOf(
        borgen.copy(badges = listOf("Ny sæson")),
        druk,
        forbrydelsen,
        riget.copy(callout = "Lars von Triers sidste kapitel", overview = "Karen går i søvne og ender på Riget, hvor spøgelser og bureaukrati spærrer vejen."),
        longTitle.copy(callout = "Et mesterværk i fire akter"),
    )

    private fun cont(card: Card, progress: Float, vararg meta: String) =
        card.copy(
            progress = progress,
            meta = meta.toList(),
            artwork = if (card.artwork.poster == null) card.artwork else card.artwork.copy(still = "fake://still/${card.id}"),
            action = Action.Play(card.id, 600),
        )

    val continueRow = Row(
        id = "continue", kind = "continue", style = Style.CONTINUE, title = "Fortsæt med at se",
        items = listOf(
            cont(borgen, 0.62f, "S4:E5", "12 min tilbage"),
            cont(oernen, 0.3f, "S2:E1", "41 min tilbage"),
            cont(druk, 0.85f, "17 min tilbage"),
            cont(noArt, 0.1f, "1 t 20 min tilbage"),
        ),
        browsable = false,
    )

    val top10Row = Row(id = "top10", kind = "top10", style = Style.TOP10, title = "Top 10 i Danmark i dag", items = all.take(10))

    val becauseRow = Row(
        id = "because-borgen", kind = "because", style = Style.BECAUSE, title = "Fordi du så Borgen",
        subtitle = "Politik, magt og familie", seed = borgen, items = listOf(oernen, broen, forbrydelsen, matador, stoevet, laerkevej, riget),
        reason = Reason("because", "Fordi du så Borgen"),
    )

    val posterRow = Row(
        id = "nordic-crime", kind = "genre", style = Style.POSTER, title = "Nordisk krimi",
        items = listOf(forbrydelsen, broen, oernen, longTitle, riget, nattevagten, pusher), itemsCursor = "c2",
    )

    val spotlightRow = Row(
        id = "spotlight", kind = "spotlight", style = Style.SPOTLIGHT, title = "Ugens perle", subtitle = "Udvalgt til dig",
        items = listOf(
            ryttere.copy(callout = "92 % match · Mads Mikkelsen i topform", overview = "Da Markus' kone dør i en togulykke, dukker en matematiker op med beviser for, at det var et attentat."),
            babette.copy(callout = "Et festmåltid for sanserne", overview = "En fransk flygtning i et jysk fiskerleje bruger sin lotterigevinst på et måltid, ingen glemmer."),
        ),
    )

    val landscapeRow = Row(
        id = "new", kind = "new", style = Style.LANDSCAPE, title = "Nyt i Lantern",
        items = listOf(dronningen.copy(badges = listOf("Ny")), skammer, frisoer.copy(callout = "Romantisk komedie"), smaa, ditte),
    )

    val friendsRow = Row(
        id = "friends", kind = "friends", style = Style.FRIENDS, title = "Dine venner ser",
        subtitle = "Mette, Jonas og Sofie",
        items = listOf(
            druk.copy(friends = listOf(mette, jonas, sofie)),
            matador.copy(friends = listOf(jonas)),
            klovn.copy(friends = listOf(ali, mette)),
            babette.copy(friends = listOf(sofie, mette)),
            jagten.copy(friends = listOf(jonas, ali, sofie)),
        ),
    )

    val collectionRow = Row(
        id = "pusher-collection", kind = "collection", style = Style.COLLECTION, title = "Pusher-trilogien",
        subtitle = "Københavns underverden i tre film",
        seed = pusher.copy(title = "Pusher-trilogien", artwork = pusher.artwork.copy(logo = "fake://logo/pusher-trilogien")),
        items = listOf(pusher, pusher.copy(id = "movie-pusher2", title = "Pusher II", artwork = Artwork(poster = "fake://poster/pusher2", color = "#2a2a3a")), pusher.copy(id = "movie-pusher3", title = "Pusher 3", artwork = Artwork(poster = "fake://poster/pusher3", color = "#3a2a2a"))),
    )

    val comingRow = Row(
        id = "coming", kind = "coming", style = Style.COMING, title = "Snart på Lantern",
        items = listOf(
            card("bastarden", "Bastarden", year = 2023, color = "#4d3a24", meta = listOf("2027-01-03")).copy(callout = "Mads Mikkelsen"),
            card("vogter", "Vogteren", CardKind.SERIES, 2026, "#28323e", meta = listOf("2027-01-15", "Sæson 2")),
            card("hygge", "Hyggens hemmelighed", year = 2026, color = "#5a3a2a", meta = listOf("2026-12-26")),
        ),
    )

    val peopleRow = Row(
        id = "people", kind = "people", style = Style.PEOPLE, title = "Danske stjerner",
        items = listOf(
            person("mads", "Mads Mikkelsen", "Martin i Druk"),
            person("sidse", "Sidse Babett Knudsen", "Birgitte Nyborg"),
            person("nikolaj", "Nikolaj Lie Kaas"),
            person("trine", "Trine Dyrholm"),
            person("birgitte", "Birgitte Hjort Sørensen", photo = false),
            person("soeren", "Søren Malling"),
        ),
    )

    fun person(slug: String, name: String, role: String? = null, photo: Boolean = true) = Card(
        id = "person-tmdb-${slug.hashCode() and 0xffff}",
        kind = CardKind.PERSON,
        title = name,
        artwork = Artwork(poster = if (photo) "fake://person/$slug" else null),
        meta = listOfNotNull(role),
        action = Action.OpenPerson("person-tmdb-${slug.hashCode() and 0xffff}"),
    )

    val trailerRow = Row(
        id = "trailers", kind = "trailers", style = Style.TRAILERS, title = "Nye trailere",
        items = listOf(
            card("bastarden", "Bastarden", year = 2023, color = "#4d3a24", meta = listOf("2:31")),
            card("vogter", "Vogteren", CardKind.SERIES, 2026, "#28323e", meta = listOf("1:58")),
            riget.copy(meta = listOf("2:04")),
        ),
    )

    val moodRow = Row(
        id = "mood", kind = "mood", style = Style.MOOD, title = "Hvad er du i humør til?",
        items = listOf("Hyggeligt", "Spænding", "Grin", "Tudefilm", "Kort og godt", "Nordisk noir").mapIndexed { i, t ->
            Card(id = "mood-$i", kind = CardKind.MOOD, title = t, action = Action.OpenRow("mood-row-$i"))
        },
        browsable = false,
    )

    val gridRow = Row(
        id = "my-list", kind = "watchlist", style = Style.GRID, title = "Min liste",
        items = listOf(matador, babette, ditte, broen, smaa, jagten, klovn), itemsCursor = "next",
    )

    val homeRows = listOf(
        continueRow, top10Row, becauseRow, spotlightRow, posterRow, landscapeRow, friendsRow,
        collectionRow, comingRow, peopleRow, trailerRow, moodRow, gridRow,
    )

    val browsePage = BrowsePage(
        rowId = "nordic-crime",
        title = "Nordisk krimi",
        items = all,
        total = 48,
        facets = Facets(
            genres = mapOf("Krimi" to 31, "Drama" to 27, "Thriller" to 18, "Komedie" to 4, "Dokumentar" to 2),
            decades = mapOf(2020 to 12, 2010 to 19, 2000 to 11, 1990 to 5, 1970 to 1),
            languages = mapOf("da" to 30, "sv" to 9, "no" to 7, "is" to 2),
            quality = mapOf("4k" to 14, "hdr" to 9, "dolby_vision" to 3),
        ),
    )

    val filmDetail = TitleDetail(
        card = druk.copy(meta = listOf("1 t 57 min"), callout = "Fordi du kunne lide Jagten"),
        overview = "Fire venner, alle lærere på det samme gymnasium, beslutter at teste en teori om, at mennesket er født med en halv promille for lidt i blodet. Det begynder som et videnskabeligt eksperiment, men snart tager det overhånd – med både sjove og sørgelige følger for dem og deres familier.",
        tagline = "En halv promille til lykken",
        genres = listOf("Drama", "Komedie"),
        runtimeMinutes = 117,
        ageRating = "15",
        cast = listOf(
            Person("1", "Mads Mikkelsen", "Martin", "fake://person/mads"),
            Person("2", "Thomas Bo Larsen", "Tommy", "fake://person/thomas"),
            Person("3", "Magnus Millang", "Nikolaj", null),
            Person("4", "Lars Ranthe", "Peter", "fake://person/lars"),
            Person("5", "Maria Bonnevie", "Anika", "fake://person/maria"),
        ),
        directors = listOf(Person("9", "Thomas Vinterberg")),
        friendsActivity = listOf(
            FriendActivity("Mette", 9f, "Completed"),
            FriendActivity("Jonas", 8.5f, "Completed"),
            FriendActivity("Sofie", null, "Planning"),
        ),
        mine = MyState(score = 8f),
        moreLikeThis = listOf(jagten, ryttere, frisoer, smaa, flammen, noArt),
        trailer = Trailer(key = "abc123"),
        playContentId = "movie-druk",
        inWatchlist = true,
    )

    val seriesDetail = TitleDetail(
        card = borgen.copy(meta = listOf("S4:E5", "12 min tilbage"), progress = 0.4f, callout = "Fordi du så Forbrydelsen"),
        overview = "Birgitte Nyborg er blevet udenrigsminister, og et oliefund på Grønland sætter både hendes idealer og hendes familie på prøve.",
        genres = listOf("Drama", "Politik"),
        ageRating = "11",
        seasons = listOf(
            SeasonSummary(1, episodeCount = 10, contentId = "season-1"),
            SeasonSummary(2, episodeCount = 10, contentId = "season-2"),
            SeasonSummary(3, episodeCount = 10, contentId = "season-3"),
            SeasonSummary(4, name = "Magt & Ære", episodeCount = 8, contentId = "episode-405"),
        ),
        playContentId = "episode-405",
        resumeSeconds = 1980,
        moreLikeThis = listOf(forbrydelsen, broen, oernen, matador),
    )

    val season4 = SeasonEpisodes(
        seriesId = borgen.id,
        number = 4,
        episodes = listOf(
            Episode("episode-401", 1, "Det nye Grønland", "Et oliefund i Grønland splitter regeringen, og Birgitte må vælge side.", "fake://still/e401", runtimeMinutes = 58, airDate = "2022-02-13", progress = 1f, watched = true),
            Episode("episode-402", 2, "Kunsten at tabe ansigt", "Katrine får en ny chef på nyhedsredaktionen, og Birgitte rejser til Nuuk.", "fake://still/e402", runtimeMinutes = 55, airDate = "2022-02-20", progress = 1f, watched = true),
            Episode("episode-403", 3, "Øen", null, null, runtimeMinutes = 57, airDate = "2022-02-27", progress = 1f, watched = true),
            Episode("episode-404", 4, "Sandheden om Søren", "En lækket rapport sætter spørgsmålstegn ved Birgittes dømmekraft.", "fake://still/e404", runtimeMinutes = 59, airDate = "2022-03-06"),
            Episode("episode-405", 5, "Et land med lange skygger", "Forhandlingerne i Arktisk Råd spidser til, og Magnus vil hjem.", "fake://still/e405", runtimeMinutes = 56, airDate = "2022-03-13", progress = 0.62f, resumeSeconds = 1980),
        ),
    )

    val why = Why(
        id = druk.id,
        match = 92,
        points = listOf("Dansk drama", "Mads Mikkelsen", "Thomas Vinterberg", "Venskab", "Tragikomedie"),
        like = WhyTitle(jagten.id, "Jagten", 2012, "fake://poster/jagten"),
        also = WhyTitle(ryttere.id, "Retfærdighedens ryttere", 2020, "fake://poster/ryttere"),
        friends = WhyFriends(8.7f, listOf("Mette", "Jonas")),
        rating = 7.7f,
        votes = 3412,
        sentence = "En varm og vemodig fortælling om venskab, som minder om Jagten – bare med mere latter.",
    )

    val ratingsMine = Ratings(mine = 8)

    // --- Wave contract: versions and tracks, brands, film series, tracking ---

    private val uhd = io.github.steffenbb.lanterntv.api.model.MediaVersion(
        fileId = "8812", label = "4K · Dolby Vision · Atmos", default = true, sizeBytes = 61_234_567_890,
        formats = listOf("4K", "Dolby Vision", "Atmos", "7.1"),
        audio = listOf(
            io.github.steffenbb.lanterntv.api.model.AudioTrackInfo(1, "dan", "Dansk · Dolby Atmos 7.1", default = true, atmos = true),
            io.github.steffenbb.lanterntv.api.model.AudioTrackInfo(2, "eng", "English · Dolby Digital+ 5.1"),
        ),
        subtitles = listOf(
            io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo(3, "dan", "Dansk"),
            io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo(4, "dan", "Dansk (tvungen)", forced = true),
            io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo(5, "eng", "English (SDH)", sdh = true),
            io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo(6, "swe", "Svenska"),
            io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo(7, "nob", "Norsk"),
        ),
    )
    private val hd = io.github.steffenbb.lanterntv.api.model.MediaVersion(
        fileId = "8813", label = "1080p · 5.1", resolution = "1080p", sizeBytes = 9_800_000_000, formats = listOf("5.1"),
        audio = listOf(io.github.steffenbb.lanterntv.api.model.AudioTrackInfo(1, "dan", "Dansk · 5.1", default = true)),
        subtitles = listOf(io.github.steffenbb.lanterntv.api.model.SubtitleTrackInfo(2, "dan", "Dansk")),
    )

    val filmSeriesRow = Row(
        id = "collection:druk",
        kind = "collection",
        style = io.github.steffenbb.lanterntv.api.model.Style.COLLECTION,
        title = "Filmserien Vinterberg",
        subtitle = "2 af 4 set",
        browsable = false,
        focusIndex = 2,
        items = listOf(
            jagten.copy(badges = listOf("watched")),
            flammen.copy(badges = listOf("watched")),
            druk.copy(badges = listOf("current")),
            card("kollektivet", "Kollektivet", year = 2016).copy(id = "request-movie-1234", badges = listOf("next", "request")),
        ),
    )

    val waveFilmDetail = filmDetail.copy(
        formats = listOf("4K", "Dolby Vision", "Atmos", "7.1"),
        versions = listOf(uhd, hd),
        studios = listOf(
            io.github.steffenbb.lanterntv.api.model.BrandRef("company-1", "Zentropa", "fake://logo/zentropa?dark=1"),
            io.github.steffenbb.lanterntv.api.model.BrandRef(null, "Film i Väst"),
        ),
        collectionRow = filmSeriesRow,
        extras = listOf(
            io.github.steffenbb.lanterntv.api.model.Extra("extra-1", "trailer", "Trailer", 151, "9912", "fake://still/trailer"),
            io.github.steffenbb.lanterntv.api.model.Extra("extra-2", "behind_the_scenes", "Bag om Druk", 734, "9913", "fake://still/bagom"),
        ),
        tracking = io.github.steffenbb.lanterntv.api.model.TrackingState(tracked = true, status = io.github.steffenbb.lanterntv.api.model.TrackStatus.PLANNING),
    )

    val waveSeriesDetail = seriesDetail.copy(
        networks = listOf(io.github.steffenbb.lanterntv.api.model.BrandRef("network-1", "DR1", "fake://logo/dr1?dark=1")),
        tracking = io.github.steffenbb.lanterntv.api.model.TrackingState(tracked = true, status = io.github.steffenbb.lanterntv.api.model.TrackStatus.WATCHING, progress = 33, progressTotal = 38),
    )

    val waveSeason4 = season4.copy(
        episodes = season4.episodes + listOf(
            Episode("episode-406", 6, "Splittelse", "Birgitte opdager, hvem der lækkede rapporten, og må vælge mellem partiet og sin samvittighed.", "fake://still/e406", runtimeMinutes = 58, airDate = "2022-03-20", spoiler = true),
            Episode("episode-407", 7, "Den sidste aftale", "Valget nærmer sig, og en gammel ven vender tilbage med et tilbud.", "fake://still/e407", runtimeMinutes = 57, airDate = "2022-03-27", spoiler = true),
        ),
    )
}
