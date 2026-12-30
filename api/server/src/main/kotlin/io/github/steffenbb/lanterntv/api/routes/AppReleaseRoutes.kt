package io.github.steffenbb.lanterntv.api.routes

import io.github.steffenbb.lanterntv.api.auth.ApiProblem
import io.github.steffenbb.lanterntv.api.model.AppFlags
import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.api.service.AppDiagnostics
import io.github.steffenbb.lanterntv.api.service.CrashStore
import io.github.steffenbb.lanterntv.api.service.DownloadLinks
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.cancel
import io.github.steffenbb.lanterntv.api.model.AppStartedRequest
import io.github.steffenbb.lanterntv.api.model.AppStartedResponse
import io.github.steffenbb.lanterntv.api.service.ReleaseStore
import io.github.steffenbb.lanterntv.api.service.Services
import io.github.steffenbb.lanterntv.api.service.SigningKeyStore
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.put
import kotlinx.serialization.Serializable
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.request.contentType
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.response.respondFile
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.jvm.javaio.toInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.security.MessageDigest

/** An APK as served to the updater. */
val ApkContentType = ContentType("application", "vnd.android.package-archive")

/**
 * The in-app updater's routes (docs/lantern/releases.md):
 *
 * The publisher's routes need `RELEASE_UPLOAD_SECRET`, in the header
 * `X-Release-Key` (what the build session's network proxy adds) or as a
 * bearer token, and answer 404 while that is unset:
 *
 * - `POST /v1/app/releases`: uploads a build (multipart: platform, abi,
 *   versionCode, versionName, notes, commit (optional), apk).
 * - `GET /v1/app/releases`: every build held, with `good` and `commit`.
 * - `PUT /v1/app/signing-key[?replace=true]`: the signing keystore into escrow
 *   (the body, at most 64 KB); 409 when a different one is held and
 *   `replace` is not given.
 * - `GET /v1/app/signing-key`: the keystore; `GET /v1/app/signing-key/sha256`: its SHA-256.
 *
 * The app's routes need the app's normal sign-in:
 *
 * - `GET /v1/app/{platform}/latest?abi=&current=`: the newest build for the
 *   device, or 204 when [current] is already that new.
 * - `GET /v1/app/{platform}/{versionCode}/{abi}.apk`: the APK (also with the release key).
 * - `POST /v1/app/started` {platform, abi, versionCode}: the build started
 *   fine on a device, so it counts as good (kept until a newer good one);
 *   only a build `/latest` offered to that profile (7 days) or the newest.
 * - `GET /v1/app/flags`: [AppFlags] (diagnostics on or off).
 * - `POST /v1/app/diag`: diagnostic lines (at most 64 KB a post, 30 posts a
 *   minute per profile and device).
 *
 * With the release key: `GET /v1/app/diag` reads the lines back, `PUT
 * /v1/app/flags/diag?minutes=` turns diagnostics on for every app a while.
 */
fun Route.appReleaseRoutes(services: Services) {
    post("/v1/app/releases") {
        requireReleaseKey(call, services)

        var incoming: ReleaseStore.Incoming? = null
        try {
            val (fields, receivedApk) = streamMultipartRelease(call, services.releases)
            incoming = receivedApk
            val apk = incoming ?: throw ApiProblem(400, "missing_apk")
            val platform = fields["platform"]?.trim()?.takeIf { it in AppRelease.PLATFORMS } ?: throw ApiProblem(400, "bad_platform")
            val abi = fields["abi"]?.trim()?.takeIf { it in AppRelease.ABIS } ?: throw ApiProblem(400, "bad_abi")
            val versionCode = fields["versionCode"]?.trim()?.toIntOrNull()?.takeIf { it > 0 } ?: throw ApiProblem(400, "bad_version_code")
            val versionName = fields["versionName"]?.trim()?.takeIf { it.isNotEmpty() && it.length <= 64 }
                ?: throw ApiProblem(400, "bad_version_name")
            val notes = fields["notes"]?.trim()?.take(NOTES_MOST).orEmpty()
            val commit = fields["commit"]?.trim()?.ifEmpty { null }?.let {
                it.takeIf { COMMIT.matches(it) } ?: throw ApiProblem(400, "bad_commit")
            }
            val release = withContext(Dispatchers.IO) {
                services.releases.publish(apk, platform, abi, versionCode, versionName, notes, commit)
            }
            incoming = null
            call.respond(HttpStatusCode.Created, release)
        } finally {
            incoming?.let { leftover ->
                withContext(NonCancellable + Dispatchers.IO) { services.releases.discard(leftover) }
            }
        }
    }

    get("/v1/app/releases") {
        requireReleaseKey(call, services)
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respond(withContext(Dispatchers.IO) { services.releases.all() })
    }

    put("/v1/app/signing-key") {
        requireReleaseKey(call, services)
        val stream = call.receiveChannel().toInputStream()
        val bytes = withContext(Dispatchers.IO) { stream.use { readAtMost(it, SigningKeyStore.MAX_BYTES) } }
            ?: throw ApiProblem(413, "too_large")
        if (bytes.isEmpty()) throw ApiProblem(400, "empty")
        val replace = call.request.queryParameters["replace"]?.trim()?.lowercase() == "true"
        val result = withContext(Dispatchers.IO) { services.signingKey.put(bytes, replace) }
        if (result == SigningKeyStore.PutResult.CONFLICT) throw ApiProblem(409, "different_key_held")
        call.respond(
            if (result == SigningKeyStore.PutResult.UNCHANGED) HttpStatusCode.OK else HttpStatusCode.Created,
            SigningKeyStored(sha256 = SigningKeyStore.sha256Of(bytes), result = result.name.lowercase()),
        )
    }

    get("/v1/app/signing-key") {
        requireReleaseKey(call, services)
        val bytes = withContext(Dispatchers.IO) { services.signingKey.get() } ?: throw ApiProblem(404, "no_key")
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respondBytes(bytes, ContentType.Application.OctetStream)
    }

    get("/v1/app/signing-key/sha256") {
        requireReleaseKey(call, services)
        val sha = withContext(Dispatchers.IO) { services.signingKey.sha256() } ?: throw ApiProblem(404, "no_key")
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respondText(sha, ContentType.Text.Plain)
    }

    // Diagnostics the apps send while the server's flag is on (key presses and focus moves), read
    // back with the release key. In memory only; nothing about titles beyond ids.
    post("/v1/app/diag") {
        val identity = services.identities.resolve(call)
        val text = readTextAtMost(call, AppDiagnostics.BODY_MOST)
        val added = withContext(Dispatchers.IO) { services.appDiag.add(identity, text) }
        if (!added) {
            call.response.header(HttpHeaders.RetryAfter, "60")
            throw ApiProblem(429, "too_many")
        }
        call.respond(HttpStatusCode.NoContent)
    }

    get("/v1/app/diag") {
        requireReleaseKey(call, services)
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respondText(services.appDiag.text(), ContentType.Text.Plain)
    }

    // Crash reports the apps send on their next start, kept on disk for the developer.
    post("/v1/app/crash") {
        val identity = services.identities.resolve(call)
        val text = readTextStrict(call, CrashStore.BODY_MOST)
        val report = runCatching { CrashJson.decodeFromString(io.github.steffenbb.lanterntv.api.model.CrashReport.serializer(), text) }
            .getOrElse { throw ApiProblem(400, "bad_request") }
        val from = "${identity.trackUser}/${identity.clientFamily}/${identity.device}"
        val kept = withContext(Dispatchers.IO) { services.crashes.add(from, report) }
        if (!kept) {
            call.response.header(HttpHeaders.RetryAfter, "60")
            throw ApiProblem(429, "too_many")
        }
        call.respond(HttpStatusCode.NoContent)
    }

    // With the release key: the newest crash reports, newest first (?limit=, at most 300).
    get("/v1/app/crashes") {
        requireReleaseKey(call, services)
        val limit = call.request.queryParameters["limit"]?.toIntOrNull() ?: 50
        val found = withContext(Dispatchers.IO) { services.crashes.recent(limit) }
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respond(found)
    }

    // With the release key: trigger fresh page rebuilds, Silo collections, plot_build and/or catalog_build.
    post("/v1/app/admin/rebuild") {
        requireReleaseKey(call, services)
        val params = call.request.queryParameters
        val pages = strictBoolParam(params["pages"], default = true)
        val collections = strictBoolParam(params["collections"], default = true)
        val plots = strictBoolParam(params["plots"], default = false)
        val catalog = strictBoolParam(params["catalog"], default = false)
        val answer = services.track.adminRebuild(
            pages = pages,
            collections = collections,
            plots = plots,
            catalog = catalog,
        )
        call.response.header(HttpHeaders.CacheControl, "no-store")
        if (answer.status == 429) {
            call.response.header(HttpHeaders.RetryAfter, answer.retryAfter?.trim()?.ifEmpty { null } ?: "30")
            call.respondText(answer.body, ContentType.Application.Json, HttpStatusCode.TooManyRequests)
            return@post
        }
        if (pages || collections || catalog) {
            services.invalidateAllCaches()
        }
        call.respondText(answer.body, ContentType.Application.Json, HttpStatusCode.fromValue(answer.status))
    }

    // With the release key: inspect plots_q8, title_plot_q8, and active mood_search mode in Lantern Track.
    get("/v1/app/admin/status") {
        requireReleaseKey(call, services)
        val body = services.track.adminStatus()
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respondText(body, ContentType.Application.Json)
    }

    get("/v1/app/flags") {
        val identity = services.identities.resolve(call)
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respond(AppFlags(diag = services.appDiag.diagOn(identity)))
    }

    // The publisher turns diagnostics on for every app for a while (?minutes=30; 0 turns it off).
    put("/v1/app/flags/diag") {
        requireReleaseKey(call, services)
        val minutes = call.request.queryParameters["minutes"]?.trim()?.toLongOrNull()?.takeIf { it >= 0 }
            ?: throw ApiProblem(400, "bad_minutes")
        withContext(Dispatchers.IO) { services.appDiag.turnOn(minutes) }
        call.respond(HttpStatusCode.NoContent)
    }

    post("/v1/app/started") {
        val identity = services.identities.resolve(call)
        val body = try {
            call.receive<AppStartedRequest>()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            throw ApiProblem(400, "bad_request")
        }
        if (body.platform !in AppRelease.PLATFORMS) throw ApiProblem(400, "bad_platform")
        if (body.abi !in AppRelease.ABIS) throw ApiProblem(400, "bad_abi")
        if (body.versionCode <= 0) throw ApiProblem(400, "bad_version_code")
        // Only a build this server offered to this profile, or the newest, can be counted good:
        // a device cannot vouch for builds it was never given.
        val known = withContext(Dispatchers.IO) {
            val newest = services.releases.latest(body.platform, body.abi)?.versionCode
            val vouched = body.versionCode == newest || services.appDiag.wasOffered(identity, body.platform, body.versionCode)
            vouched && services.releases.markGood(body.platform, body.versionCode)
        }
        call.respond(AppStartedResponse(known))
    }

    get("/v1/app/{platform}/latest") {
        val platform = call.parameters["platform"].orEmpty()
        if (platform !in AppRelease.PLATFORMS) throw ApiProblem(404, "unknown_platform")
        val abi = call.request.queryParameters["abi"]?.trim()?.ifEmpty { null } ?: AppRelease.UNIVERSAL
        if (abi !in AppRelease.ABIS) throw ApiProblem(400, "bad_abi")
        val current = call.request.queryParameters["current"]?.trim()?.ifEmpty { null }?.let {
            it.toIntOrNull() ?: throw ApiProblem(400, "bad_current")
        }
        val identity = services.identities.resolve(call)
        call.response.header(HttpHeaders.CacheControl, "no-store")
        val latest = withContext(Dispatchers.IO) { services.releases.latest(platform, abi) }
        if (latest == null || (current != null && latest.versionCode <= current)) {
            call.respond(HttpStatusCode.NoContent)
        } else {
            services.appDiag.offered(identity, platform, latest.versionCode)
            call.respond(latest)
        }
    }

    // The download page's link token (Lantern Track serves the page at /lantern/<token>/), with the release key.
    get("/v1/app/download-link") {
        requireReleaseKey(call, services)
        val token = DownloadLinks.token(services.config.appApiSecret) ?: throw ApiProblem(404, "off")
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respond(DownloadLink(token))
    }

    // The download page's builds: the newest of each platform and ABI, for anyone with the link.
    get("/v1/app/download/{token}/info") {
        if (!DownloadLinks.matches(services.config.appApiSecret, call.parameters["token"])) throw ApiProblem(404, "not_found")
        call.response.header("X-Robots-Tag", "noindex, nofollow")
        call.response.header(HttpHeaders.CacheControl, "no-store")
        val builds = withContext(Dispatchers.IO) {
            AppRelease.PLATFORMS.sorted().flatMap { platform ->
                AppRelease.ABIS.sorted().mapNotNull { abi -> services.releases.latest(platform, abi)?.let { DownloadBuild(platform, abi, it.versionName, it.versionCode, it.size, it.sha256) } }
            }
        }
        call.respond(builds)
    }

    // The newest APK of a platform and ABI, for anyone with the download page's link.
    get("/v1/app/download/{token}/{platform}/{file}") {
        if (!DownloadLinks.matches(services.config.appApiSecret, call.parameters["token"])) throw ApiProblem(404, "not_found")
        val platform = call.parameters["platform"].orEmpty()
        val abi = call.parameters["file"].orEmpty().removeSuffix(".apk")
        if (platform !in AppRelease.PLATFORMS || abi !in AppRelease.ABIS || !call.parameters["file"].orEmpty().endsWith(".apk")) {
            throw ApiProblem(404, "not_found")
        }
        val (release, file) = withContext(Dispatchers.IO) {
            val latest = services.releases.latest(platform, abi) ?: throw ApiProblem(404, "not_found")
            val apk = services.releases.apk(platform, latest.versionCode, abi)
                ?: services.releases.apk(platform, latest.versionCode, AppRelease.UNIVERSAL)
                ?: throw ApiProblem(404, "not_found")
            latest to apk
        }
        val name = "Lantern-${if (platform == "tv") "TV" else "telefon"}-${release.versionName}-$abi.apk"
        call.response.header(
            HttpHeaders.ContentDisposition,
            ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, name).toString(),
        )
        call.response.header("X-Robots-Tag", "noindex, nofollow")
        call.response.header(HttpHeaders.CacheControl, "no-store")
        call.respondFile(file.toFile()) { }
    }

    get("/v1/app/{platform}/{versionCode}/{file}") {
        val platform = call.parameters["platform"].orEmpty()
        val versionCode = call.parameters["versionCode"]?.toIntOrNull()
        val abi = call.parameters["file"].orEmpty().removeSuffix(".apk")
        if (platform !in AppRelease.PLATFORMS || versionCode == null || abi !in AppRelease.ABIS ||
            !call.parameters["file"].orEmpty().endsWith(".apk")
        ) {
            throw ApiProblem(404, "not_found")
        }
        if (!hasReleaseKey(call, services)) services.identities.resolve(call)
        val file = withContext(Dispatchers.IO) { services.releases.apk(platform, versionCode, abi) } ?: throw ApiProblem(404, "not_found")
        call.response.header(
            HttpHeaders.ContentDisposition,
            ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, "lantern-$platform-$versionCode-$abi.apk").toString(),
        )
        // No `immutable`: publishing the same versionCode overwrites the stored APK in place.
        call.response.header(HttpHeaders.CacheControl, "private, max-age=3600")
        call.respondFile(file.toFile()) { }
    }
}

private const val FIELD_MOST = 8_000
private const val FORM_FIELD_TOTAL_MOST = 64 * 1024
private const val PART_HEADER_MOST = 16 * 1024
private const val PREAMBLE_MOST = 4 * 1024
private const val IGNORED_FILE_MOST = 1024 * 1024L
private const val MAX_PARTS = 32
private const val MULTIPART_OVERHEAD_BYTES = 2L * 1024 * 1024
private const val NOTES_MOST = 4_000
private val COMMIT = Regex("[0-9a-fA-F]{7,64}")

private fun strictBoolParam(raw: String?, default: Boolean): Boolean = when (raw?.trim()?.lowercase()) {
    null, "" -> default
    "true" -> true
    "false" -> false
    else -> throw ApiProblem(400, "bad_value")
}

/**
 * Streams a `multipart/form-data` release upload directly off the socket channel:
 * - Form metadata fields are strictly bounded in memory ([FORM_FIELD_TOTAL_MOST] total).
 * - The `apk` file part streams directly to a temp file in `.incoming/` via [ReleaseStore.openIncoming]
 *   with a hard [ReleaseStore.MAX_APK_BYTES] byte counter, never buffering the APK on the heap.
 */
private suspend fun streamMultipartRelease(
    call: ApplicationCall,
    releases: ReleaseStore,
): Pair<Map<String, String>, ReleaseStore.Incoming?> {
    val contentType = call.request.contentType()
    if (!contentType.match(ContentType.MultiPart.FormData)) throw ApiProblem(400, "bad_request")
    val boundary = contentType.parameter("boundary")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 200 }
        ?: throw ApiProblem(400, "bad_request")
    val contentLength = call.request.headers[HttpHeaders.ContentLength]?.trim()?.toLongOrNull()
    if (contentLength != null && contentLength > ReleaseStore.MAX_APK_BYTES + MULTIPART_OVERHEAD_BYTES) {
        throw ApiProblem(413, "too_large")
    }

    val channel = call.receiveChannel()
    val reader = MultipartStreamReader(channel, "--$boundary".toByteArray(Charsets.ISO_8859_1))
    val fields = mutableMapOf<String, String>()
    var incoming: ReleaseStore.Incoming? = null
    var activeWriter: ReleaseStore.IncomingWriter? = null
    var totalFormBytes = 0
    var ignoredFileBytes = 0L

    try {
        val hasParts = reader.skipToFirstPart()
        if (!hasParts) return fields to null
        var partCount = 0
        while (true) {
            if (++partCount > MAX_PARTS) throw ApiProblem(400, "bad_request")
            val headers = reader.readHeaders()
            val cdRaw = headers["content-disposition"] ?: throw ApiProblem(400, "bad_request")
            val cd = runCatching { ContentDisposition.parse(cdRaw) }.getOrElse { throw ApiProblem(400, "bad_request") }
            val name = cd.parameter(ContentDisposition.Parameters.Name)
            val isFile = cd.parameter(ContentDisposition.Parameters.FileName) != null || name == "apk"

            val done = if (isFile && name == "apk") {
                if (incoming != null) throw ApiProblem(400, "bad_request")
                val writer = withContext(Dispatchers.IO) { releases.openIncoming() }
                activeWriter = writer
                val reachedEnd = reader.consumePartBody { buf, off, len ->
                    withContext(Dispatchers.IO) { writer.write(buf, off, len) }
                }
                incoming = withContext(Dispatchers.IO) { writer.finish() }
                activeWriter = null
                reachedEnd
            } else if (isFile) {
                reader.consumePartBody { _, _, len ->
                    ignoredFileBytes += len.toLong()
                    if (ignoredFileBytes > IGNORED_FILE_MOST) throw ApiProblem(413, "too_large")
                }
            } else {
                val out = ByteArrayOutputStream(256)
                val reachedEnd = reader.consumePartBody { buf, off, len ->
                    totalFormBytes += len
                    if (totalFormBytes > FORM_FIELD_TOTAL_MOST) throw ApiProblem(413, "too_large")
                    out.write(buf, off, len)
                }
                if (name != null) {
                    fields[name] = out.toString(Charsets.UTF_8.name()).take(FIELD_MOST)
                }
                reachedEnd
            }
            if (done) break
        }
        return fields to incoming
    } catch (e: Throwable) {
        channel.cancel(null)
        activeWriter?.let { w -> withContext(NonCancellable + Dispatchers.IO) { w.abort() } }
        incoming?.let { inc -> withContext(NonCancellable + Dispatchers.IO) { releases.discard(inc) } }
        throw e
    }
}

private class MultipartStreamReader(
    private val channel: ByteReadChannel,
    private val bare: ByteArray,
) {
    private val buf = ByteArray(maxOf(64 * 1024, bare.size * 2 + 16) + bare.size + 4)
    private var pos = 0
    private var end = 0
    private var eof = false

    private suspend fun ensure(minBytes: Int) {
        if (pos > 0) {
            val rem = end - pos
            if (rem > 0) System.arraycopy(buf, pos, buf, 0, rem)
            pos = 0
            end = rem
        }
        while (end < minBytes && end < buf.size && !eof) {
            val n = channel.readAvailable(buf, end, buf.size - end)
            if (n < 0) {
                eof = true
                break
            }
            if (n == 0) {
                if (!channel.awaitContent()) {
                    eof = true
                    break
                }
            } else {
                end += n
            }
        }
    }

    suspend fun skipToFirstPart(): Boolean {
        var skipped = 0
        while (true) {
            ensure(bare.size + 2)
            val idx = findBytes(buf, pos, end, bare)
            if (idx < 0) {
                if (eof) throw ApiProblem(400, "bad_request")
                val discard = (end - bare.size).coerceAtLeast(0)
                if (discard == 0) {
                    ensure(buf.size)
                    if (eof && findBytes(buf, pos, end, bare) < 0) throw ApiProblem(400, "bad_request")
                    continue
                }
                skipped += discard - pos
                if (skipped > PREAMBLE_MOST) throw ApiProblem(400, "bad_request")
                pos = discard
                continue
            }
            skipped += idx - pos
            if (skipped > PREAMBLE_MOST) throw ApiProblem(400, "bad_request")
            val after = idx + bare.size
            if (end - after < 2 && !eof) {
                pos = idx
                ensure(end - pos + 2)
                continue
            }
            val isEnd = after + 1 < end && buf[after] == '-'.code.toByte() && buf[after + 1] == '-'.code.toByte()
            val isCrLf = after + 1 < end && buf[after] == '\r'.code.toByte() && buf[after + 1] == '\n'.code.toByte()
            val isLf = after < end && buf[after] == '\n'.code.toByte()
            if (isEnd) {
                pos = after + 2
                return false
            }
            if (isCrLf) {
                pos = after + 2
                return true
            }
            if (isLf) {
                pos = after + 1
                return true
            }
            pos = idx + 1
            skipped++
        }
    }

    suspend fun readHeaders(): Map<String, String> {
        val headers = mutableMapOf<String, String>()
        var total = 0
        while (true) {
            val line = readLine { len ->
                total += len
                if (total > PART_HEADER_MOST) throw ApiProblem(400, "bad_request")
            }
            if (line.isEmpty()) return headers
            val colon = line.indexOf(':')
            if (colon > 0) {
                val name = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                headers[name] = value
            }
        }
    }

    private suspend fun readLine(onBytes: (Int) -> Unit): String {
        val out = ByteArrayOutputStream(128)
        while (true) {
            if (pos >= end) {
                ensure(1)
                if (pos >= end) throw ApiProblem(400, "bad_request")
            }
            var nl = -1
            for (i in pos until end) {
                if (buf[i] == '\n'.code.toByte()) {
                    nl = i
                    break
                }
            }
            if (nl >= 0) {
                val len = nl - pos
                onBytes(len + 1)
                out.write(buf, pos, len)
                pos = nl + 1
                val bytes = out.toByteArray()
                val trimmed = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return bytes.decodeToString(0, trimmed)
            }
            val len = end - pos
            onBytes(len)
            out.write(buf, pos, len)
            pos = end
        }
    }

    suspend fun consumePartBody(emit: suspend (ByteArray, Int, Int) -> Unit): Boolean {
        val keep = bare.size + 2
        while (true) {
            ensure(keep + 2)
            val idx = findBytes(buf, pos, end, bare)
            if (idx < 0) {
                if (eof) throw ApiProblem(400, "bad_request")
                val flushEnd = end - keep
                if (flushEnd > pos) {
                    emit(buf, pos, flushEnd - pos)
                    pos = flushEnd
                } else {
                    ensure(buf.size)
                    if (eof && findBytes(buf, pos, end, bare) < 0) throw ApiProblem(400, "bad_request")
                }
                continue
            }
            val after = idx + bare.size
            if (end - after < 2 && !eof) {
                val safeEnd = (idx - 2).coerceAtLeast(pos)
                if (safeEnd > pos) {
                    emit(buf, pos, safeEnd - pos)
                    pos = safeEnd
                }
                ensure(end - pos + 2)
                continue
            }
            val isEnd = after + 1 < end && buf[after] == '-'.code.toByte() && buf[after + 1] == '-'.code.toByte()
            val isCrLf = after + 1 < end && buf[after] == '\r'.code.toByte() && buf[after + 1] == '\n'.code.toByte()
            val isLf = after < end && buf[after] == '\n'.code.toByte()
            if (isEnd || isCrLf || isLf) {
                val bodyEnd = when {
                    idx - 2 >= pos && buf[idx - 2] == '\r'.code.toByte() && buf[idx - 1] == '\n'.code.toByte() -> idx - 2
                    idx - 1 >= pos && buf[idx - 1] == '\n'.code.toByte() -> idx - 1
                    else -> idx
                }
                if (bodyEnd > pos) emit(buf, pos, bodyEnd - pos)
                pos = when {
                    isEnd -> after + 2
                    isCrLf -> after + 2
                    else -> after + 1
                }
                return isEnd
            }
            emit(buf, pos, idx + 1 - pos)
            pos = idx + 1
        }
    }

    private fun findBytes(haystack: ByteArray, from: Int, to: Int, needle: ByteArray): Int {
        val lastStart = to - needle.size
        if (lastStart < from) return -1
        val first = needle[0]
        var i = from
        while (i <= lastStart) {
            if (haystack[i] == first) {
                var match = true
                for (j in 1 until needle.size) {
                    if (haystack[i + j] != needle[j]) {
                        match = false
                        break
                    }
                }
                if (match) return i
            }
            i++
        }
        return -1
    }
}

/** The answer to `PUT /v1/app/signing-key`: the stored keystore's SHA-256, and "stored", "replaced" or "unchanged". */
@Serializable
data class SigningKeyStored(val sha256: String, val result: String)

/** `GET /v1/app/download-link`: the download page's token. */
@Serializable
data class DownloadLink(val token: String)

/** One build on the download page. */
@Serializable
data class DownloadBuild(val platform: String, val abi: String, val versionName: String, val versionCode: Int, val size: Long, val sha256: String)

/** The header the build session's network proxy adds the release key in. */
const val RELEASE_KEY_HEADER = "X-Release-Key"

/**
 * The request's body as text, reading at most [most] bytes from the channel
 * (the rest is never read into memory); a cut line at the end is dropped.
 */
private suspend fun readTextAtMost(call: ApplicationCall, most: Int): String {
    val channel = call.receiveChannel()
    val buffer = ByteArray(most)
    var read = 0
    while (read < most) {
        val n = channel.readAvailable(buffer, read, most - read)
        if (n < 0) break
        if (n == 0 && !channel.awaitContent()) break
        read += n
    }
    val cut = read == most && !channel.isClosedForRead
    channel.cancel(null)
    val text = buffer.decodeToString(0, read)
    return if (cut) text.substringBeforeLast('\n', "") else text
}

/** Reads the whole request body as UTF-8 text up to [most] bytes, else throws 413 `too_large`. */
private suspend fun readTextStrict(call: ApplicationCall, most: Int): String {
    val contentLength = call.request.headers[HttpHeaders.ContentLength]?.trim()?.toLongOrNull()
    if (contentLength != null && contentLength > most.toLong()) throw ApiProblem(413, "too_large")
    val channel = call.receiveChannel()
    val buffer = ByteArray(most + 1)
    var read = 0
    while (read < buffer.size) {
        val n = channel.readAvailable(buffer, read, buffer.size - read)
        if (n < 0) break
        if (n == 0 && !channel.awaitContent()) break
        read += n
    }
    if (read > most) {
        channel.cancel(null)
        throw ApiProblem(413, "too_large")
    }
    return buffer.decodeToString(0, read)
}

/** True when the request carries `RELEASE_UPLOAD_SECRET` ([RELEASE_KEY_HEADER], or bearer) and it is set. */
private fun hasReleaseKey(call: ApplicationCall, services: Services): Boolean {
    val secret = services.config.releaseUploadSecret
    if (secret.isEmpty()) return false
    val key = call.request.headers[RELEASE_KEY_HEADER]?.trim().orEmpty()
    if (key.isNotEmpty() && constantTimeEquals(key, secret)) return true
    val header = call.request.headers[HttpHeaders.Authorization].orEmpty()
    val token = header.removePrefix("Bearer ").removePrefix("bearer ").trim()
    return token.isNotEmpty() && token != header.trim() && constantTimeEquals(token, secret)
}

/** 404 while no release key is configured, 401 without the right one. */
private val CrashJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

private fun requireReleaseKey(call: ApplicationCall, services: Services) {
    if (services.config.releaseUploadSecret.isEmpty()) throw ApiProblem(404, "not_found")
    if (!hasReleaseKey(call, services)) throw ApiProblem(401, "unauthorized")
}

/** The whole of [input], or null when it is longer than [most] bytes. */
private fun readAtMost(input: java.io.InputStream, most: Int): ByteArray? {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        out.write(buffer, 0, read)
        if (out.size() > most) return null
    }
    return out.toByteArray()
}

private fun constantTimeEquals(a: String, b: String): Boolean {
    val digest = { s: String -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()) }
    return MessageDigest.isEqual(digest(a), digest(b))
}

