package io.github.steffenbb.lanterntv.api.service

import com.github.benmanes.caffeine.cache.Ticker
import io.github.steffenbb.lanterntv.api.ApiJson
import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.auth.Identity
import io.github.steffenbb.lanterntv.api.auth.IdentityResolver
import io.github.steffenbb.lanterntv.api.cache.TtlCache
import io.github.steffenbb.lanterntv.api.config.Config
import io.github.steffenbb.lanterntv.api.mapping.Audience
import io.github.steffenbb.lanterntv.api.mapping.Cards
import io.github.steffenbb.lanterntv.api.model.EventsRequest
import io.github.steffenbb.lanterntv.api.model.FeedbackAction
import io.github.steffenbb.lanterntv.api.model.FeedbackRequest
import io.github.steffenbb.lanterntv.api.model.Me
import io.github.steffenbb.lanterntv.api.model.SearchResults
import io.github.steffenbb.lanterntv.api.silo.SiloClient
import io.github.steffenbb.lanterntv.api.silo.SiloRateLimiter
import io.github.steffenbb.lanterntv.api.lanterntrack.ThEvents
import io.github.steffenbb.lanterntv.api.lanterntrack.ThFeedback
import io.github.steffenbb.lanterntv.api.lanterntrack.ThImpression
import io.github.steffenbb.lanterntv.api.lanterntrack.ThOpened
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackCaller
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackClient
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackFailed
import io.github.steffenbb.lanterntv.api.lanterntrack.TrackNotFound
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import io.github.steffenbb.lanterntv.api.lanterntrack.ThPlayback
import io.github.steffenbb.lanterntv.api.model.CardKind
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Everything the routes use, built once per application. Tests pass a mock [engine] and a fake [clock]. */
class Services(
    val config: Config,
    engine: HttpClientEngine? = null,
    clock: () -> Long = System::nanoTime,
    ticker: Ticker = Ticker.systemTicker(),
) : AutoCloseable {
    private val log = LoggerFactory.getLogger(Services::class.java)

    val http: HttpClient = (engine?.let { HttpClient(it) { setUp() } } ?: HttpClient(CIO) { setUp() })

    private fun io.ktor.client.HttpClientConfig<*>.setUp() {
        expectSuccess = false
        install(io.github.steffenbb.lanterntv.api.http.GzipResponses)
        install(ContentNegotiation) { json(ApiJson) }
        install(HttpTimeout) {
            connectTimeoutMillis = 3_000
            requestTimeoutMillis = 10_000
            socketTimeoutMillis = 10_000
        }
    }

    /** Bounded fire-and-forget work (events, preview warming) that outlives the request. */
    val background = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(BACKGROUND_PARALLELISM))
    private val eventPermits = Semaphore(MAX_IN_FLIGHT_EVENTS)

    val limiter = SiloRateLimiter(config.siloRps, config.siloBurst, config.siloMaxConcurrent, clock)
    val silo = SiloClient(http, config.siloUrl, limiter)
    val track = TrackClient(http, config.lanterntrackUrl, config.appApiSecret, ApiJson)
    val identities = IdentityResolver(silo)
    init {
        silo.onUnauthorized = identities::invalidate
    }
    val overlay = Overlay(silo, ticker, identities::invalidate)
    val themeSongs = ThemeSongs(http, config.themesUrl, ticker, themerrBase = config.themerrUrl)
    val titles = TitleService(track, silo, overlay, ticker, themeSongs)
    val pages = PageService(
        track, silo, overlay, ticker,
        previewOf = titles::cachedPreview,
        warmPreviews = { identity, ids -> titles.warmPreviews(identity, ids, background) },
    )
    val browse = BrowseService(track, pages, overlay, ticker)
    val catalog = CatalogService(track, overlay, ticker)
    val wave = WaveService(track, silo, pages, overlay, { identity, id -> fresh(identity, id) }, ticker)
    val social = SocialService(track, overlay) { identity, id -> fresh(identity, id) }
    val extras = ExtrasService(track, silo, titles, ticker)

    /** Diagnostics from the apps, whether they send them, and which builds were offered to whom. */
    val appDiag = AppDiagnostics(config.appDiagUsers, ticker, dir = java.nio.file.Path.of(config.dataDir, "diag"))

    /** The app builds the in-app updater offers, on the service's disk. */
    val releases: ReleaseStore by lazy { ReleaseStore(java.nio.file.Path.of(config.dataDir, "releases")) }

    /** The apps' crash reports, kept on disk beside the releases. */
    val crashes: CrashStore by lazy { CrashStore(java.nio.file.Path.of(config.dataDir, "crashes"), ticker) }

    /** The apps' signing keystore in escrow for the build session (`$DATA_DIR/signing`). */
    val signingKey: SigningKeyStore by lazy { SigningKeyStore(java.nio.file.Path.of(config.dataDir, "signing")) }

    /** A count per profile of changes made here, for page versions (kept a day). */
    private val epochs = TtlCache<String, Long>(ttl = 24.hours, maxSize = 20_000, ticker = ticker)
    private val epochLock = Any()
    private val globalEpoch = AtomicLong(0L)

    fun epoch(identity: Identity): Long = (epochs.getIfPresent(identity.cacheKey) ?: 0L) + globalEpoch.get()

    private fun bumpEpoch(identity: Identity) {
        synchronized(epochLock) {
            epochs.put(identity.cacheKey, (epochs.getIfPresent(identity.cacheKey) ?: 0L) + 1)
        }
    }

    /**
     * The profile changed something (a mark, playback, tracking): its pages,
     * rows, catalog pages, search answers and overlay are asked for anew, and
     * its page version moves on. [contentId] is the title, when one.
     */
    fun fresh(identity: Identity, contentId: String?) {
        pages.invalidate(identity)
        browse.invalidate(identity)
        catalog.invalidate(identity)
        titles.invalidate(identity)
        wave.invalidate(identity)
        extras.invalidate(identity)
        if (contentId != null) overlay.forget(identity, contentId)
        bumpEpoch(identity)
    }

    /** Forget cached pages/catalog/titles/rows/overlay across all profiles (after an accepted admin rebuild). */
    fun invalidateAllCaches() {
        pages.invalidateAll()
        browse.invalidateAll()
        catalog.invalidateAll()
        titles.invalidateAll()
        wave.invalidateAll()
        extras.invalidateAll()
        overlay.invalidateAll()
        globalEpoch.incrementAndGet()
    }

    private val knownUsers = TtlCache<String, Boolean>(ttl = 10.minutes, maxSize = 10_000, ticker = ticker)
    private val readiness = TtlCache<String, String>(ttl = 60.seconds, maxSize = 4, ticker = ticker)

    suspend fun feedback(identity: Identity, request: FeedbackRequest) {
        val forRow = request.action == FeedbackAction.FEWER_ROW || request.action == FeedbackAction.UNDO_FEWER_ROW
        val rowId = request.rowId?.trim()?.take(100)?.ifEmpty { null }
        if (forRow && rowId == null) throw ApiProblem(400, "missing_row_id")
        if (!forRow && request.contentId.isBlank()) throw ApiProblem(400, "missing_content_id")
        request.value?.let {
            if (!it.isFinite() || it < 0f || it > 10f) throw ApiProblem(400, "bad_value")
        }
        try {
            track.feedback(
                ThFeedback(
                    siloUsername = identity.trackUser,
                    action = request.action.wire(),
                    contentId = if (forRow) "" else request.contentId,
                    value = request.value?.toDouble(),
                    rowId = if (forRow) rowId else null,
                    rowKey = if (forRow) request.rowKey?.trim()?.take(100)?.ifEmpty { null } else null,
                ),
            )
            fresh(identity, if (forRow) null else request.contentId)
        } catch (e: TrackNotFound) {
            throw ApiProblem(404, e.code)
        } catch (e: TrackFailed) {
            throw ApiProblem(if (e.status == 400 || e.status == 403) e.status else 502, e.code ?: "upstream_unavailable")
        }
    }

    fun events(identity: Identity, request: EventsRequest) {
        var left = EVENTS_MOST
        val impressions = request.impressions.mapNotNull { entry ->
            val ids = entry.ids.filter { it.isNotBlank() }.map { it.take(100) }.take(left.coerceAtLeast(0))
            left -= ids.size
            if (ids.isEmpty()) null else ThImpression(entry.row?.take(40), ids)
        }
        val opened = request.opened?.takeIf { it.id.isNotBlank() }?.let { ThOpened(it.row?.take(40), it.id.take(100)) }
        val playback = request.playback.filter { it.id.isNotBlank() && it.state in PLAYBACK_STATES }.take(20)
        if (playback.isNotEmpty()) {
            val finished = playback.filter { it.state == "finished" }.map { it.id.take(100) }
            val stateChanged = playback.any { it.state != "progress" }
            if (finished.isNotEmpty()) {
                // What was played moved on: the next page shows it (a finished title leaves the rows)
                pages.noteFinished(identity, finished)
            }
            if (stateChanged) {
                fresh(identity, null)
                overlay.forgetAll(identity)
            } else {
                pages.invalidateContinue(identity)
                bumpEpoch(identity)
                playback.forEach { overlay.forget(identity, it.id.take(100)) }
            }
        }
        if (impressions.isEmpty() && opened == null && playback.isEmpty()) return
        val body = ThEvents(
            identity.trackUser,
            impressions,
            opened,
            playback.map { ThPlayback(it.id.take(100), it.state, it.positionSeconds, it.durationSeconds) }.ifEmpty { null },
        )
        if (!eventPermits.tryAcquire()) {
            log.warn("Dropping Lantern Track events batch: too many in flight")
            return
        }
        background.launch(TrackCaller(identity.profileId)) {
            try {
                attempt(log, "Lantern Track events") { track.events(body) }
            } finally {
                eventPermits.release()
            }
        }
    }

    suspend fun search(identity: Identity, query: String): SearchResults = wave.search(identity, query)

    suspend fun suggest(identity: Identity, query: String) = wave.suggest(identity, query)

    suspend fun searchRequestable(identity: Identity, query: String): SearchResults = wave.searchRequestable(identity, query)

    suspend fun mood(identity: Identity, query: String, type: String?): SearchResults {
        val found = track.mood(identity.trackUser, query, identity.lang, type)
        val audience = Audience(identity.clientFamily, identity.lang)
        val raw = found.results.map { Cards.fromTrack(it, audience) }
        val overlayIds = raw.asSequence()
            .filter { it.kind != CardKind.MOOD && it.kind != CardKind.BRAND && it.kind != CardKind.PERSON && !it.id.startsWith("request-") }
            .map { it.id }
            .distinct()
            .toList()
        val live = if (overlayIds.isEmpty()) emptyMap() else overlay.items(identity, overlayIds)
        val items = if (live.isEmpty()) raw else raw.map { Cards.overlay(it, live[it.id]) }
        return SearchResults(
            query = found.query.ifBlank { query },
            items = items,
            total = found.total,
            simple = found.simple,
            understood = found.understood.map { io.github.steffenbb.lanterntv.api.model.MoodChip(it.key, it.label, it.value) },
        )
    }

    suspend fun me(identity: Identity): Me {
        val userKey = identity.trackUser
        val known = knownUsers.getIfPresent(userKey) ?: run {
            val result = attempt(log, "Lantern Track user check") { track.visible(userKey) }
            val failure = result.exceptionOrNull()
            when {
                result.isSuccess -> true.also { knownUsers.put(userKey, true) }
                failure is TrackNotFound && failure.code == "unknown_user" -> false.also { knownUsers.put(userKey, false) }
                else -> false // not cached: Lantern Track could not say
            }
        }
        return Me(
            username = identity.username,
            profileId = identity.profileId,
            profileName = identity.profileName,
            primaryProfile = identity.isPrimary,
            lanterntrackUser = identity.trackUser,
            lanterntrackKnown = known,
        )
    }

    suspend fun ready(): Map<String, String> = coroutineScope {
        val th = async { readiness.get("lanterntrack") { track.readiness() } }
        val si = async { readiness.get("silo") { if (silo.systemInfoOk()) "ok" else "unreachable" } }
        mapOf("lanterntrack" to th.await(), "silo" to si.await())
    }

    override fun close() {
        background.cancel()
        http.close()
    }

    companion object {
        const val EVENTS_MOST = 200
        const val BACKGROUND_PARALLELISM = 4
        const val MAX_IN_FLIGHT_EVENTS = 64
        val PLAYBACK_STATES = setOf("progress", "finished")
    }
}

/** The action's name on Lantern Track's wire ("not_for_me"). */
fun FeedbackAction.wire(): String = FeedbackAction.serializer().descriptor.getElementName(ordinal)
