package io.github.steffenbb.lanterntv.core.net

import io.github.steffenbb.lanterntv.api.model.BrandPage
import io.github.steffenbb.lanterntv.api.model.BrowsePage
import io.github.steffenbb.lanterntv.api.model.BrowseQuery
import io.github.steffenbb.lanterntv.api.model.Calendar
import io.github.steffenbb.lanterntv.api.model.EventsRequest
import io.github.steffenbb.lanterntv.api.model.Ok
import io.github.steffenbb.lanterntv.api.model.Page
import io.github.steffenbb.lanterntv.api.model.PageVersion
import io.github.steffenbb.lanterntv.api.model.PlaybackEvent
import io.github.steffenbb.lanterntv.api.model.SurprisePick
import io.github.steffenbb.lanterntv.api.model.UserLists
import io.github.steffenbb.lanterntv.api.model.TrackingState
import io.github.steffenbb.lanterntv.api.model.TrackingUpdate
import io.github.steffenbb.lanterntv.api.model.TrackStatus
import io.github.steffenbb.lanterntv.api.model.WatchedRequest
import io.github.steffenbb.lanterntv.api.model.ContinueRemoveRequest
import io.github.steffenbb.lanterntv.core.net.LanternApi.Companion.browseParameters

// Browsing and discovery routes of the wave contract (docs/lantern/wave-contract.md),
// kept apart from LanternApi so the title and tracking routes can grow there.

/** `GET /v1/brands/{id}`: a studio's or network's page. */
suspend fun LanternApi.brand(id: String): LanternResult<BrandPage> =
    get(BrandPage.serializer(), url("v1", "brands", id))

/** `GET /v1/collections/{id}`: a film series as a page (hero = the series, one collection row). */
suspend fun LanternApi.collection(id: String): LanternResult<Page> =
    get(Page.serializer(), url("v1", "collections", id))

/** `GET /v1/lists`: the person's lists, custom and smart. */
suspend fun LanternApi.myLists(): LanternResult<UserLists> =
    get(UserLists.serializer(), url("v1", "lists"))

/** `GET /v1/lists/{id}`: one list as a sortable, filterable grid (`rowId` "list:<id>"). */
suspend fun LanternApi.list(id: String, query: BrowseQuery = BrowseQuery()): LanternResult<BrowsePage> =
    get(BrowsePage.serializer(), url("v1", "lists", id) { browseParameters(null, query) })

/**
 * `GET /v1/calendar?days=&daysBack=`: episodes and releases, by day, from
 * [daysBack] days ago (what just aired) to [days] days ahead.
 */
suspend fun LanternApi.calendar(days: Int = 30, daysBack: Int = 0): LanternResult<Calendar> =
    get(Calendar.serializer(), url("v1", "calendar") {
        append("days", days.toString())
        if (daysBack > 0) append("daysBack", daysBack.toString())
    })

/** `GET /v1/surprise`: one pick, different each call; [type] "movie" or "tv" narrows it. */
suspend fun LanternApi.surprise(type: String? = null, maxMinutes: Int? = null): LanternResult<SurprisePick> =
    get(SurprisePick.serializer(), url("v1", "surprise") {
        type?.let { append("type", it) }
        maxMinutes?.let { append("maxMinutes", it.toString()) }
    })

/** `GET /v1/pages/{id}/version`: cheap, for polling on resume. */
suspend fun LanternApi.pageVersion(pageId: String): LanternResult<PageVersion> =
    get(PageVersion.serializer(), url("v1", "pages", pageId, "version"))

/** `POST /v1/events` with playback only: the server drops the profile's cached pages at once. */
suspend fun LanternApi.playback(events: List<PlaybackEvent>): LanternResult<Ok> =
    events(EventsRequest(playback = events))
