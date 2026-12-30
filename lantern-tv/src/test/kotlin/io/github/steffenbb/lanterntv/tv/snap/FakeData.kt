package io.github.steffenbb.lanterntv.tv.snap

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.Artwork
import io.github.steffenbb.lanterntv.api.model.Card
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Friend
import io.github.steffenbb.lanterntv.api.model.Ratings
import io.github.steffenbb.lanterntv.api.model.Reason
import io.github.steffenbb.lanterntv.api.model.Row
import io.github.steffenbb.lanterntv.api.model.Style

/** Rich fake data: Danish titles with æøå, long titles, missing images, dark and light logos. */
object FakeData {
    // ThumbHashes from the ThumbHash demo set.
    val hashes = listOf(
        "1QcSHQRnh493V4dIh4eXh1h4kJUI",
        "3PcNNYSFeXh/d3eld0iHZoZgVwh2",
        "3OcRJYB4d3h/iIeHeEh3eIhw+j2w",
        "HBkSHYSIeHiPiHh8eJd4eTN0EEQG",
        "VggKDYAW6lZvdYd6d2iZh/p4GE/k",
    )

    private fun slug(s: String) = s.replace(' ', '_').replace('/', '_')

    fun art(
        seed: String,
        title: String,
        poster: Boolean = true,
        logo: String? = null,
        logoDark: Boolean = false,
        color: String? = "#3a2a4f",
        missing: Boolean = false,
        hashOnly: Boolean = false,
    ): Artwork = when {
        missing -> Artwork(color = color)
        hashOnly -> Artwork(thumbHash = hashes[kotlin.math.abs(seed.hashCode()) % hashes.size], color = color)
        else -> Artwork(
            poster = if (poster) "fake://poster/$seed/${slug(title)}" else null,
            backdrop = "fake://backdrop/$seed",
            ambient = "fake://backdrop/$seed",
            still = "fake://still/$seed",
            logo = logo?.let { "fake://logo/${if (logoDark) "dark" else "light"}/${slug(it)}" },
            logoIsDark = logoDark,
            thumbHash = hashes[kotlin.math.abs(seed.hashCode()) % hashes.size],
            color = color,
        )
    }

    fun movie(
        id: String,
        title: String,
        year: Int,
        meta: List<String> = listOf("1 t 52 min", "Fra 11 år"),
        match: Int? = null,
        badges: List<String> = emptyList(),
        callout: String? = null,
        overview: String? = null,
        artwork: Artwork = art(id, title),
        progress: Float? = null,
        kind: CardKind = CardKind.MOVIE,
        friends: List<Friend> = emptyList(),
        action: Action? = null,
    ) = Card(
        id = id,
        kind = kind,
        title = title,
        year = year,
        artwork = artwork,
        meta = meta,
        match = match,
        badges = badges,
        callout = callout,
        overview = overview,
        progress = progress,
        friends = friends,
        rating = Ratings(imdb = 7.8f, friends = friends.mapNotNull { it.rating }.takeIf { it.isNotEmpty() }?.average()?.toFloat()),
        action = action ?: Action.OpenDetail(id),
    )

    val borgen = movie(
        "series-borgen", "Borgen", 2010, listOf("4 sæsoner", "Fra 11 år"), 94,
        badges = listOf("Ny sæson"), callout = "Ny sæson: Riget, magten og æren",
        overview = "Birgitte Nyborg bliver Danmarks første kvindelige statsminister og må vælge mellem idealer, familie og magtens hårde spil på Christiansborg.",
        artwork = art("series-borgen", "Borgen", logo = "BORGEN", color = "#2b3a55"), kind = CardKind.SERIES,
        action = Action.Play("ep-borgen-2-5", 2400),
    ).copy(seasons = 4, ageRating = "11", rating = Ratings(imdb = 8.4f, rtCritics = 92))
    val druk = movie(
        "movie-druk", "Druk", 2020, listOf("1 t 57 min", "Fra 15 år"), 91,
        overview = "Fire lærere tester en teori om, at mennesket er født med for lidt alkohol i blodet. Det går godt – indtil det ikke gør.",
        artwork = art("movie-druk", "Druk", logo = "DRUK", logoDark = true, color = "#4a3020"),
    ).copy(ageRating = "15", meta = listOf("1 t 57 min"), addedAt = "2026-12-24", rating = Ratings(imdb = 7.7f, rtCritics = 93, rtAudience = 85))
    val jagten = movie("movie-jagten", "Jagten", 2012, match = 88, overview = "En pædagog i en lille by bliver anklaget for noget, han ikke har gjort, og et helt samfund vender sig mod ham.")
    val ryttere = movie("movie-ryttere", "Retfærdighedens ryttere", 2020, match = 86, badges = listOf("4K", "HDR"))
    val kongekabale = movie("movie-kongekabale", "Kongekabale", 2004, match = 72)
    val oen = movie("movie-oen", "Øen", 2023, match = 64, badges = listOf("Ny"))
    val laerkevej = movie("series-laerkevej", "Lærkevej", 2009, listOf("3 sæsoner"), kind = CardKind.SERIES).copy(seasons = 3, newEpisodes = 3)
    val longTitle = movie(
        "movie-long", "Pirates of the Caribbean: Ved verdens ende – Den forlængede udgave", 2007,
        listOf("2 t 49 min", "Fra 11 år"), 77, artwork = art("movie-long", "Pirates", missing = false),
    )
    val noImage = movie("movie-noimage", "Ålborg-drømme og æblegrød", 2019, match = 81, artwork = art("x", "x", missing = true))
    val hashOnly = movie("movie-hash", "Kød & blod", 2018, artwork = art("movie-hash", "Kød & blod", hashOnly = true))
    val matador = movie("series-matador", "Matador", 1978, listOf("24 afsnit"), 97, kind = CardKind.SERIES, badges = listOf("Klassiker"))
    val riget = movie("series-riget", "Riget: Exodus", 2022, listOf("5 afsnit", "Fra 15 år"), 83, kind = CardKind.SERIES)
    val flammen = movie("movie-flammen", "Flammen & Citronen", 2008, match = 79)
    val frisoer = movie("movie-frisoer", "Den skaldede frisør", 2012, match = 70)

    val posters = listOf(druk, jagten, ryttere, kongekabale, oen, laerkevej, longTitle, noImage, hashOnly, matador, riget, flammen, frisoer)

    val continueCards = listOf(
        borgen.copy(id = "ep-borgen-2-5", kind = CardKind.EPISODE, title = "Borgen", meta = listOf("S2:E5", "12 min tilbage"), progress = 0.82f, action = Action.Play("ep-borgen-2-5", 2400), episodeTitle = "Over stregen"),
        druk.copy(id = "c-druk", meta = listOf("48 min tilbage"), progress = 0.58f, action = Action.Play("movie-druk", 4100)),
        riget.copy(id = "ep-riget-1-3", kind = CardKind.EPISODE, meta = listOf("S1:E3", "31 min tilbage"), progress = 0.32f, episodeTitle = "Kirurgen"),
        matador.copy(id = "ep-matador-1-12", kind = CardKind.EPISODE, title = "Matador", meta = listOf("S1:E12", "5 min tilbage"), progress = 0.93f),
        noImage.copy(id = "c-noimage", meta = listOf("1 t 2 min tilbage"), progress = 0.12f),
    )

    val people = listOf(
        "Mads Mikkelsen" to "Martin", "Sidse Babett Knudsen" to "Birgitte Nyborg", "Nikolaj Lie Kaas" to "Otto",
        "Trine Dyrholm" to "Anna", "Thomas Bo Larsen" to "Tommy", "Pilou Asbæk" to "Kasper Juul",
        "Søren Malling" to "Torben Friis", "Birgitte Hjort Sørensen" to "Katrine Fønsmark",
    ).mapIndexed { i, (name, role) ->
        Card(
            id = "person-$i", kind = CardKind.PERSON, title = name, meta = listOf(role),
            artwork = if (i == 3) Artwork() else Artwork(poster = "fake://person/p$i"),
            action = Action.OpenPerson("person-$i"),
        )
    }

    val friends = listOf(Friend("Mette Hansen", rating = 9), Friend("Jonas Ø.", rating = 8), Friend("Åse Lund", rating = 7))

    val friendCards = listOf(
        jagten.copy(friends = friends), druk.copy(friends = friends.take(1)), matador.copy(friends = friends.take(2)),
        ryttere.copy(friends = friends.drop(1)), kongekabale.copy(friends = friends), oen.copy(friends = friends.take(1)),
        riget.copy(friends = friends.take(2)), flammen.copy(friends = friends),
    )

    val comingCards = listOf(
        movie("coming-1", "Bølgen 2", 2025, listOf("Fre 3. jan", "Om 9 dage")),
        movie("coming-2", "Ørkenens sønner: Den sidste rejse", 2025, listOf("Tir 14. jan", "Om 3 uger")),
        movie("coming-3", "Klovn: Forever", 2025, listOf("Tor 6. feb", "Om 6 uger")),
        movie("coming-4", "Riget: Exodus – sæson 2", 2025, listOf("Mar 2025", "Snart")),
        movie("coming-5", "Fars drenge", 2025, listOf("Apr 2025", "Snart")),
        movie("coming-6", "Kastanjemanden 2", 2025, listOf("Maj 2025", "Snart")),
    )

    val moods = listOf("Hyggeligt", "Spændende", "Sjovt", "Rørende", "Nordisk noir", "Til hele familien", "Kort og godt", "Kan ses med mor").mapIndexed { i, m ->
        Card("mood-$i", CardKind.MOOD, m, action = Action.OpenRow("mood-$i"))
    }

    fun row(
        id: String,
        style: Style,
        title: String,
        items: List<Card>,
        subtitle: String? = null,
        reason: Reason? = null,
        seed: Card? = null,
        browsable: Boolean = true,
    ) = Row(id = id, kind = style.name.lowercase(), style = style, title = title, items = items, subtitle = subtitle, reason = reason, seed = seed, browsable = browsable)

    val continueRow = row("continue", Style.CONTINUE, "Fortsæt med at se", continueCards)
    val posterRow = row("foryou", Style.POSTER, "Udvalgt til dig", posters, reason = Reason("foryou", "Ud fra det, du har set i år"))
    val landscapeRow = row("nordic", Style.LANDSCAPE, "Nordisk noir med nerve", posters.shuffled(kotlin.random.Random(3)))
    val top10Row = row("top10", Style.TOP10, "Top 10 i huset denne uge", (posters + posters).take(12))
    val spotlightRow = row("spotlight", Style.SPOTLIGHT, "Spotlight", listOf(druk, jagten))
    val becauseRow = row("because", Style.BECAUSE, "Fordi du så Borgen", posters.drop(2), seed = borgen)
    val collectionRow = row(
        "collection", Style.COLLECTION, "Olsen-banden – hele samlingen",
        listOf(flammen, kongekabale, oen, jagten, ryttere),
        seed = flammen.copy(artwork = art("olsen", "Olsen-banden", logo = "Olsen-banden", color = "#5a3d1e")),
    )
    val peopleRow = row("people", Style.PEOPLE, "Skuespillere du følger", people)
    val friendsRow = row("friends", Style.FRIENDS, "Mette og Jonas har set", friendCards)
    val moodRow = row("mood", Style.MOOD, "Hvad er du i humør til?", moods, browsable = false)
    val comingRow = row("coming", Style.COMING, "Snart på din server", comingCards)
    val trailersRow = row("trailers", Style.TRAILERS, "Nye trailere", posters.take(7))
    val gridRow = row("grid", Style.GRID, "Senest tilføjet", posters.take(8))
    val heroRow = row("herorow", Style.HERO, "Fremhævet", listOf(borgen))

    val allRows = listOf(
        continueRow, posterRow, landscapeRow, top10Row, spotlightRow, becauseRow, collectionRow,
        peopleRow, friendsRow, moodRow, comingRow, trailersRow, gridRow, heroRow,
    )

    // Round 2: genres, catalog, people.
    val genreNames = listOf("Drama" to 212, "Krimi" to 98, "Komedie" to 143, "Thriller" to 77, "Familie" to 64, "Dokumentar" to 41, "Gyser" to 29, "Æventyr" to 33)

    val genresRow = Row(
        id = "movie.genres",
        kind = "genres",
        style = Style.MOOD,
        title = "Genrer",
        browsable = false,
        items = listOf(
            Card("genre-all", CardKind.MOOD, "Alle film (412)", meta = listOf("412 titler"), action = Action.OpenCatalog("movie", null)),
        ) + genreNames.mapIndexed { i, (g, n) ->
            Card(
                "genre-$g", CardKind.MOOD, g,
                meta = listOf("$n titler"),
                artwork = if (i == 5) Artwork(color = "#3a4a2a") else Artwork(backdrop = "fake://backdrop/genre$i", color = "#2a3550"),
                action = Action.OpenCatalog("movie", g),
            )
        },
    )

    val deferredRow = Row(id = "movie.theme:7", kind = "theme", style = Style.POSTER, title = "Stille nordiske dramaer", deferred = true)
}
