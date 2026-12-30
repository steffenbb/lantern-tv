package io.github.steffenbb.lanterntv.core.extras

import io.github.steffenbb.lanterntv.api.model.CastPanel
import io.github.steffenbb.lanterntv.api.model.Recap
import io.github.steffenbb.lanterntv.api.model.RecapPoint
import io.github.steffenbb.lanterntv.api.model.ScreensaverPicks
import io.github.steffenbb.lanterntv.api.model.Wrapup
import io.github.steffenbb.lanterntv.core.net.LanternApi
import io.github.steffenbb.lanterntv.core.net.LanternResult

// Wave 4 extras (docs/lantern/wave-contract.md, "Wave 4"), kept apart from
// LanternApi and its wave files.

/** `GET /v1/titles/{id}/cast[?episode=]`: the cast with guest stars and where the user saw them. */
suspend fun LanternApi.castPanel(id: String, episodeId: String? = null): LanternResult<CastPanel> =
    get(CastPanel.serializer(), url("v1", "titles", id, "cast") { episodeId?.let { append("episode", it) } })

/** `GET /v1/titles/{id}/recap?season=&upto=`: "Hvad skete der sidst?" (slow the first time). */
suspend fun LanternApi.recap(id: String, season: Int, upto: Int): LanternResult<Recap> =
    get(Recap.serializer(), url("v1", "titles", id, "recap") {
        append("season", season.toString())
        append("upto", upto.toString())
    })

/** `GET /v1/titles/{id}/recap/point`: the newest episode watched, and when. */
suspend fun LanternApi.recapPoint(id: String): LanternResult<RecapPoint> =
    get(RecapPoint.serializer(), url("v1", "titles", id, "recap", "point"))

/** `GET /v1/screensaver[?family=1]`: unseen, well-matched backdrops. */
suspend fun LanternApi.screensaver(family: Boolean): LanternResult<ScreensaverPicks> =
    get(ScreensaverPicks.serializer(), url("v1", "screensaver") { if (family) append("family", "1") })

/** `GET /v1/wrapup?year=[&month=]`: Wrapped (with more slides) or a month's recap. */
suspend fun LanternApi.wrapup(year: Int, month: Int?): LanternResult<Wrapup> =
    get(Wrapup.serializer(), url("v1", "wrapup") {
        append("year", year.toString())
        month?.let { append("month", it.toString()) }
    })
