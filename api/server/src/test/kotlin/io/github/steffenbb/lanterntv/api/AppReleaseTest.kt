package io.github.steffenbb.lanterntv.api

import io.github.steffenbb.lanterntv.api.model.AppRelease
import io.github.steffenbb.lanterntv.api.service.ReleaseStore
import io.github.steffenbb.lanterntv.api.service.Services
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import java.nio.file.attribute.PosixFilePermissions
import kotlinx.serialization.builtins.ListSerializer
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsText
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.ApplicationTestBuilder
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import kotlin.io.path.listDirectoryEntries
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val UPLOAD_SECRET = "upload-secret"

/** A tiny "APK": any zip-looking bytes, distinct per [seed]. */
private fun fakeApk(seed: Int, size: Int = 3000): ByteArray =
    byteArrayOf(0x50, 0x4B, 0x03, 0x04) + ByteArray(size) { ((it * 31 + seed) % 251).toByte() }

private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

private suspend fun ApplicationTestBuilder.upload(
    platform: String = "phone",
    abi: String = "arm64-v8a",
    versionCode: Int = 2042,
    versionName: String = "1.42",
    notes: String = "Opdatering",
    apk: ByteArray? = fakeApk(versionCode),
    secret: String? = UPLOAD_SECRET,
    keyHeader: Boolean = false,
    commit: String? = null,
): HttpResponse = client.submitFormWithBinaryData(
    url = "/v1/app/releases",
    formData = formData {
        append("platform", platform)
        append("abi", abi)
        append("versionCode", versionCode.toString())
        append("versionName", versionName)
        append("notes", notes)
        commit?.let { append("commit", it) }
        if (apk != null) {
            append(
                "apk", apk,
                Headers.build {
                    append(HttpHeaders.ContentType, "application/vnd.android.package-archive")
                    append(HttpHeaders.ContentDisposition, "filename=\"app.apk\"")
                },
            )
        }
    },
) {
    secret?.let { if (keyHeader) header("X-Release-Key", it) else header(HttpHeaders.Authorization, "Bearer $it") }
}

class AppReleaseTest {
    private val dir: Path = Files.createTempDirectory("releases-test")

    private fun releaseTest(secret: String = UPLOAD_SECRET, block: suspend ApplicationTestBuilder.() -> Unit) {
        val up = Upstreams()
        val services = Services(testConfig.copy(dataDir = dir.toString(), releaseUploadSecret = secret), up.engine)
        apiTest(up, services, block)
    }

    @Test
    fun `upload is off without a secret`() = releaseTest(secret = "") {
        assertEquals(HttpStatusCode.NotFound, upload().status)
    }

    @Test
    fun `upload needs the secret`() = releaseTest {
        assertEquals(HttpStatusCode.Unauthorized, upload(secret = null).status)
        assertEquals(HttpStatusCode.Unauthorized, upload(secret = "wrong").status)
        assertEquals(HttpStatusCode.Unauthorized, upload(secret = GOOD_TOKEN).status)
    }

    @Test
    fun `upload checks its fields`() = releaseTest {
        assertEquals(HttpStatusCode.BadRequest, upload(platform = "watch").status)
        assertEquals(HttpStatusCode.BadRequest, upload(abi = "x86").status)
        assertEquals(HttpStatusCode.BadRequest, upload(versionCode = 0).status)
        assertEquals(HttpStatusCode.BadRequest, upload(versionName = " ").status)
        assertEquals(HttpStatusCode.BadRequest, upload(apk = null).status)
        val notZip = upload(apk = "hello, not an apk".toByteArray())
        assertEquals(HttpStatusCode.BadRequest, notZip.status)
        assertTrue("bad_apk" in notZip.bodyAsText())
        // Nothing half-written is left behind.
        assertTrue(dir.resolve("releases/.incoming").listDirectoryEntries().isEmpty())
    }

    @Test
    fun `an upload is stored with its checksum and offered to older apps`() = releaseTest {
        val apk = fakeApk(1, size = 200_000)
        val response = upload(versionCode = 2042, versionName = "1.42", notes = "Hurtigere TV", apk = apk)
        assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
        val stored = ApiJson.decodeFromString(AppRelease.serializer(), response.bodyAsText())
        assertEquals(sha256(apk), stored.sha256)
        assertEquals(apk.size.toLong(), stored.size)
        assertEquals("/v1/app/phone/2042/arm64-v8a.apk", stored.url)

        val latest = client.get("/v1/app/phone/latest?abi=arm64-v8a&current=2") { signedIn() }
        assertEquals(HttpStatusCode.OK, latest.status)
        val offered = ApiJson.decodeFromString(AppRelease.serializer(), latest.bodyAsText())
        assertEquals(2042, offered.versionCode)
        assertEquals("1.42", offered.versionName)
        assertEquals("Hurtigere TV", offered.notes)
        assertEquals(sha256(apk), offered.sha256)

        val download = client.get(offered.url) { signedIn() }
        assertEquals(HttpStatusCode.OK, download.status)
        assertEquals("application/vnd.android.package-archive", download.headers[HttpHeaders.ContentType]?.substringBefore(';'))
        assertContentEquals(apk, download.bodyAsBytes())
    }

    @Test
    fun `an upload past Ktor's default 50 MB part limit gets through`() = releaseTest {
        val apk = fakeApk(7, size = 55 * 1024 * 1024)
        val response = upload(platform = "tv", abi = "universal", versionCode = 2043, apk = apk)
        assertEquals(HttpStatusCode.Created, response.status, response.bodyAsText())
        assertEquals(sha256(apk), ApiJson.decodeFromString(AppRelease.serializer(), response.bodyAsText()).sha256)
    }

    @Test
    fun `latest is 204 when the app is already that new`() = releaseTest {
        upload(versionCode = 2042)
        assertEquals(HttpStatusCode.NoContent, client.get("/v1/app/phone/latest?abi=arm64-v8a&current=2042") { signedIn() }.status)
        assertEquals(HttpStatusCode.NoContent, client.get("/v1/app/phone/latest?abi=arm64-v8a&current=2044") { signedIn() }.status)
        // Nothing for TV yet.
        assertEquals(HttpStatusCode.NoContent, client.get("/v1/app/tv/latest?abi=arm64-v8a&current=3") { signedIn() }.status)
    }

    @Test
    fun `latest falls back to the newer universal build`() = releaseTest {
        upload(platform = "tv", abi = "universal", versionCode = 2045)
        upload(platform = "tv", abi = "armeabi-v7a", versionCode = 2043)
        val body = client.get("/v1/app/tv/latest?abi=armeabi-v7a&current=3") { signedIn() }.bodyAsText()
        val offered = ApiJson.decodeFromString(AppRelease.serializer(), body)
        assertEquals(2045, offered.versionCode)
        assertEquals("universal", offered.abi)
        // The ABI's own build wins a tie.
        upload(platform = "tv", abi = "armeabi-v7a", versionCode = 2045)
        val tie = ApiJson.decodeFromString(
            AppRelease.serializer(),
            client.get("/v1/app/tv/latest?abi=armeabi-v7a&current=3") { signedIn() }.bodyAsText(),
        )
        assertEquals("armeabi-v7a", tie.abi)
    }

    @Test
    fun `app routes need the app's sign-in`() = releaseTest {
        upload(versionCode = 2042)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/phone/latest?abi=arm64-v8a").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/phone/2042/arm64-v8a.apk").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/phone/2042/arm64-v8a.apk") { signedIn(token = "nope") }.status)
    }

    @Test
    fun `bad app requests`() = releaseTest {
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/watch/latest") { signedIn() }.status)
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/app/phone/latest?abi=mips") { signedIn() }.status)
        assertEquals(HttpStatusCode.BadRequest, client.get("/v1/app/phone/latest?current=x") { signedIn() }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/phone/9/arm64-v8a.apk") { signedIn() }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/phone/9/..%2F..%2Fsecret.apk") { signedIn() }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/phone/9/arm64-v8a.zip") { signedIn() }.status)
    }

    @Test
    fun `upload takes the key in X-Release-Key`() = releaseTest {
        assertEquals(HttpStatusCode.Created, upload(keyHeader = true, commit = "abc1234").status)
        assertEquals(HttpStatusCode.Unauthorized, upload(secret = "wrong", keyHeader = true).status)
        assertEquals(HttpStatusCode.BadRequest, upload(commit = "not a sha").status)
        val listed = client.get("/v1/app/releases") { header("X-Release-Key", UPLOAD_SECRET) }
        assertEquals(HttpStatusCode.OK, listed.status)
        val all = ApiJson.decodeFromString(ListSerializer(AppRelease.serializer()), listed.bodyAsText())
        assertEquals(listOf(2042), all.map { it.versionCode })
        assertEquals("abc1234", all.single().commit)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/releases").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/releases") { signedIn() }.status)
        // The publisher may fetch an APK with the key too (recovery).
        assertEquals(HttpStatusCode.OK, client.get("/v1/app/phone/2042/arm64-v8a.apk") { header("X-Release-Key", UPLOAD_SECRET) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/phone/2042/arm64-v8a.apk") { header("X-Release-Key", "wrong") }.status)
    }

    @Test
    fun `publisher routes are off without a secret`() = releaseTest(secret = "") {
        assertEquals(HttpStatusCode.NotFound, upload(keyHeader = true).status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/releases") { header("X-Release-Key", "") }.status)
        assertEquals(HttpStatusCode.NotFound, client.put("/v1/app/signing-key") { setBody(byteArrayOf(1, 2, 3)) }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/signing-key").status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/signing-key/sha256").status)
    }

    @Test
    fun `the signing key goes into escrow and comes back`() = releaseTest {
        val key = ByteArray(2500) { (it * 7 + 3).toByte() }
        fun io.ktor.client.request.HttpRequestBuilder.release() = header("X-Release-Key", UPLOAD_SECRET)

        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/signing-key") { release() }.status)
        assertEquals(HttpStatusCode.NotFound, client.get("/v1/app/signing-key/sha256") { release() }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.put("/v1/app/signing-key") { setBody(key) }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.put("/v1/app/signing-key") { signedIn(); setBody(key) }.status)

        val stored = client.put("/v1/app/signing-key") { release(); setBody(key) }
        assertEquals(HttpStatusCode.Created, stored.status, stored.bodyAsText())
        assertTrue(sha256(key) in stored.bodyAsText())
        val file = dir.resolve("signing/keystore.jks")
        assertContentEquals(key, Files.readAllBytes(file))
        assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)))
        assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file.parent)))

        // The same key again is fine; a different one needs ?replace=true.
        assertEquals(HttpStatusCode.OK, client.put("/v1/app/signing-key") { release(); setBody(key) }.status)
        val other = key.copyOf().also { it[0] = 99 }
        assertEquals(HttpStatusCode.Conflict, client.put("/v1/app/signing-key") { release(); setBody(other) }.status)
        assertContentEquals(key, Files.readAllBytes(file))

        val back = client.get("/v1/app/signing-key") { release() }
        assertEquals(HttpStatusCode.OK, back.status)
        assertEquals("no-store", back.headers[HttpHeaders.CacheControl])
        assertContentEquals(key, back.bodyAsBytes())
        assertEquals(sha256(key), client.get("/v1/app/signing-key/sha256") { release() }.bodyAsText())
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/signing-key").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/signing-key") { signedIn() }.status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/signing-key/sha256") { signedIn() }.status)

        assertEquals(HttpStatusCode.Created, client.put("/v1/app/signing-key?replace=true") { release(); setBody(other) }.status)
        assertContentEquals(other, client.get("/v1/app/signing-key") { release() }.bodyAsBytes())

        // Too big, or empty.
        assertEquals(HttpStatusCode.PayloadTooLarge, client.put("/v1/app/signing-key?replace=true") { release(); setBody(ByteArray(64 * 1024 + 1)) }.status)
        assertEquals(HttpStatusCode.BadRequest, client.put("/v1/app/signing-key?replace=true") { release(); setBody(ByteArray(0)) }.status)
        assertContentEquals(other, Files.readAllBytes(file))
    }

    @Test
    fun `a device reports a build that started, and it is kept`() = releaseTest {
        upload(versionCode = 2042)
        upload(platform = "phone", abi = "universal", versionCode = 2042)
        suspend fun started(body: String, signed: Boolean = true) = client.post("/v1/app/started") {
            if (signed) signedIn()
            contentType(ContentType.Application.Json)
            setBody(body)
        }
        assertEquals(HttpStatusCode.Unauthorized, started("""{"platform":"phone","abi":"arm64-v8a","versionCode":2042}""", signed = false).status)
        assertEquals(HttpStatusCode.BadRequest, started("""{"platform":"watch","abi":"arm64-v8a","versionCode":2042}""").status)
        assertEquals(HttpStatusCode.BadRequest, started("""{"platform":"phone","abi":"mips","versionCode":2042}""").status)
        assertEquals(HttpStatusCode.BadRequest, started("""{"platform":"phone"}""").status)

        val ok = started("""{"platform":"phone","abi":"arm64-v8a","versionCode":2042}""")
        assertEquals(HttpStatusCode.OK, ok.status, ok.bodyAsText())
        assertEquals("""{"known":true}""", ok.bodyAsText())
        val unknown = started("""{"platform":"phone","abi":"arm64-v8a","versionCode":2}""")
        assertEquals("""{"known":false}""", unknown.bodyAsText())

        // Good for every ABI of that build; newer uploads keep it.
        upload(versionCode = 2044)
        upload(versionCode = 2046)
        upload(platform = "phone", abi = "universal", versionCode = 2046)
        val store = ReleaseStore(dir.resolve("releases"))
        assertEquals(listOf(2046, 2042), store.releases("phone", "arm64-v8a").map { it.versionCode })
        assertEquals(listOf(2046, 2042), store.releases("phone", "universal").map { it.versionCode })
        // latest is still the newest.
        val latest = client.get("/v1/app/phone/latest?abi=arm64-v8a&current=2") { signedIn() }.bodyAsText()
        assertEquals(2046, ApiJson.decodeFromString(AppRelease.serializer(), latest).versionCode)
    }

    @Test
    fun `diagnostic lines go in signed in and come out with the release key`() = releaseTest {
        suspend fun send(body: String, signed: Boolean = true) = client.post("/v1/app/diag") {
            if (signed) signedIn()
            setBody(body)
        }
        assertEquals(HttpStatusCode.Unauthorized, send("key DPAD_DOWN", signed = false).status)
        assertEquals(HttpStatusCode.NoContent, send("12 key DPAD_DOWN window handled=true\n\n40 row home #1/9 foryou POSTER").status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/diag").status)
        val text = client.get("/v1/app/diag") { header("X-Release-Key", UPLOAD_SECRET) }.bodyAsText()
        assertTrue("12 key DPAD_DOWN window handled=true" in text)
        assertTrue("40 row home #1/9 foryou POSTER" in text)
    }

    @Test
    fun `diagnostics stay on and keep their lines through a restart`() {
        val dir = Files.createTempDirectory("diag")
        var clock = 1_000_000L
        val identity = io.github.steffenbb.lanterntv.api.auth.Identity(
            username = "anna", profileId = "p1", profileName = "Anna", isPrimary = true,
            silo = io.github.steffenbb.lanterntv.api.silo.SiloAuth("token", "p1", limiterKey = "k"), lang = "da", clientFamily = "tv", device = "abc123",
        )
        val first = io.github.steffenbb.lanterntv.api.service.AppDiagnostics(emptySet(), now = { clock }, dir = dir)
        first.turnOn(60)
        repeat(io.github.steffenbb.lanterntv.api.service.AppDiagnostics.LINES_MOST + 10) { first.add(identity.copy(device = "d$it"), "line $it") }
        val again = io.github.steffenbb.lanterntv.api.service.AppDiagnostics(emptySet(), now = { clock }, dir = dir)
        assertTrue(again.diagOn(identity))
        val lines = again.text().lines()
        assertEquals(io.github.steffenbb.lanterntv.api.service.AppDiagnostics.LINES_MOST, lines.size)
        assertTrue(lines.last().endsWith("line ${io.github.steffenbb.lanterntv.api.service.AppDiagnostics.LINES_MOST + 9}"), lines.last())
        clock += 61 * 60_000
        assertFalse(io.github.steffenbb.lanterntv.api.service.AppDiagnostics(emptySet(), now = { clock }, dir = dir).diagOn(identity))
    }

    @Test
    fun `the download page's link gives the newest builds to anyone with it, and nothing without`() = releaseTest {
        upload(platform = "tv", abi = "armeabi-v7a", versionCode = 2043, versionName = "1.43")
        upload(platform = "tv", abi = "arm64-v8a", versionCode = 2043, versionName = "1.43")
        upload(platform = "phone", abi = "universal", versionCode = 2042, versionName = "1.42")
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/download-link").status)
        val token = ApiJson.decodeFromString(
            io.github.steffenbb.lanterntv.api.routes.DownloadLink.serializer(),
            client.get("/v1/app/download-link") { header("X-Release-Key", UPLOAD_SECRET) }.bodyAsText(),
        ).token
        assertEquals(io.github.steffenbb.lanterntv.api.service.DownloadLinks.token("th-secret"), token)
        // Stable HMAC token derived for Lantern TV download links
        assertEquals("78TLr8qTQh0upXDMtpckBP7b", token)
        assertEquals(24, token.length)
        val tv = client.get("/v1/app/download/$token/tv/armeabi-v7a.apk")
        assertEquals(HttpStatusCode.OK, tv.status)
        assertTrue("Lantern-TV-1.43-armeabi-v7a.apk" in tv.headers[HttpHeaders.ContentDisposition].orEmpty())
        assertEquals("noindex, nofollow", tv.headers["X-Robots-Tag"])
        // A phone ABI with only a universal build gets the universal APK
        assertEquals(HttpStatusCode.OK, client.get("/v1/app/download/$token/phone/arm64-v8a.apk").status)
        val info = client.get("/v1/app/download/$token/info").bodyAsText()
        assertTrue("\"versionName\":\"1.43\"" in info, info)
        for (path in listOf("/v1/app/download/wrong-token-0123456789ab/tv/arm64-v8a.apk", "/v1/app/download/x/info", "/v1/app/download/$token/radio/arm64-v8a.apk")) {
            assertEquals(HttpStatusCode.NotFound, client.get(path).status, path)
        }
    }

    @Test
    fun `crash reports go in signed in, without secrets, and come out with the release key`() = releaseTest {
        val trace = "java.lang.IllegalStateException: boom at https://silo.example.com/api/v2/items?token=abc123&x=1\n" +
            "\tat io.github.steffenbb.lanterntv.Foo.bar(Foo.kt:12)\nCaused by: Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload.sig"
        val body = """{"at":"2026-12-27T13:00:00Z","platform":"tv","versionName":"1.261227.1314","versionCode":1040389,""" +
            """"sdk":30,"device":"NVIDIA SHIELD Android TV","thread":"main","trace":"$trace","screen":"lantern/home"}"""
        suspend fun send(signed: Boolean = true, text: String = body) = client.post("/v1/app/crash") {
            if (signed) signedIn()
            contentType(ContentType.Application.Json)
            setBody(text)
        }
        assertEquals(HttpStatusCode.Unauthorized, send(signed = false).status)
        assertEquals(HttpStatusCode.BadRequest, send(text = "not json").status)
        assertEquals(HttpStatusCode.NoContent, send().status)
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/crashes").status)
        val read = client.get("/v1/app/crashes") { header("X-Release-Key", UPLOAD_SECRET) }.bodyAsText()
        val kept = ApiJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(io.github.steffenbb.lanterntv.api.model.StoredCrash.serializer()), read)
        assertEquals(1, kept.size)
        val crash = kept.single()
        assertTrue(crash.from.startsWith("anna/"), crash.from)
        assertEquals("tv", crash.report.platform)
        assertTrue("IllegalStateException: boom" in crash.report.trace)
        assertTrue("Foo.kt:12" in crash.report.trace)
        assertFalse("abc123" in crash.report.trace, crash.report.trace)
        assertFalse("eyJhbGciOiJIUzI1NiJ9" in crash.report.trace, crash.report.trace)
        // Ten a minute from one profile and device
        repeat(9) { assertEquals(HttpStatusCode.NoContent, send().status) }
        assertEquals(HttpStatusCode.TooManyRequests, send().status)
    }

    @Test
    fun `only a build offered to the profile, or the newest, is counted good`() = releaseTest {
        upload(versionCode = 2042)
        suspend fun started(versionCode: Int, profile: String) = client.post("/v1/app/started") {
            signedIn(profile)
            contentType(ContentType.Application.Json)
            setBody("""{"platform":"phone","abi":"arm64-v8a","versionCode":$versionCode}""")
        }.bodyAsText()
        // p1 is offered 2042 and it starts; then 2044 comes (2042 stays: it is the newest good one).
        assertEquals(HttpStatusCode.OK, client.get("/v1/app/phone/latest?abi=arm64-v8a&current=1") { signedIn("p1") }.status)
        assertEquals("""{"known":true}""", started(2042, "p1"))
        upload(versionCode = 2044)
        // p2 was never offered 2042 and it is not the newest: not vouched for.
        assertEquals("""{"known":false}""", started(2042, "p2"))
        assertEquals("""{"known":true}""", started(2042, "p1"))
        assertEquals("""{"known":true}""", started(2044, "p2"))
    }

    @Test
    fun `diagnostics are tagged, capped at 64 KB a post and 30 posts a minute`() = releaseTest {
        suspend fun send(body: String, profile: String = "p1") = client.post("/v1/app/diag") {
            signedIn(profile)
            setBody(body)
        }
        val line = "x".repeat(99)
        assertEquals(HttpStatusCode.NoContent, send((1..2000).joinToString("\n") { line }).status)
        val text = client.get("/v1/app/diag") { header("X-Release-Key", UPLOAD_SECRET) }.bodyAsText()
        val lines = text.lines()
        assertTrue(lines.size in 600..656, "${lines.size} lines")
        // Who sent it: login#profile (or login), family and a device tag.
        assertTrue(lines.all { Regex("anna/mobile/[0-9a-f]{6} x{99}").matches(it) }, lines.first())
        repeat(29) { assertEquals(HttpStatusCode.NoContent, send("a").status) }
        assertEquals(HttpStatusCode.TooManyRequests, send("a").status)
        // Another profile has its own allowance.
        assertEquals(HttpStatusCode.NoContent, send("b", "p2").status)
        assertTrue(client.get("/v1/app/diag") { header("X-Release-Key", UPLOAD_SECRET) }.bodyAsText().endsWith("anna#Børn/mobile/${lines.first().substringAfter("mobile/").take(6)} b"))
    }

    @Test
    fun `diagnostics are off unless the owner turns them on`() = releaseTest {
        assertEquals("""{"diag":false}""", client.get("/v1/app/flags") { signedIn() }.bodyAsText())
        assertEquals(HttpStatusCode.Unauthorized, client.get("/v1/app/flags").status)
        assertEquals(HttpStatusCode.Unauthorized, client.put("/v1/app/flags/diag?minutes=30") { signedIn() }.status)
        assertEquals(HttpStatusCode.NoContent, client.put("/v1/app/flags/diag?minutes=30") { header("X-Release-Key", UPLOAD_SECRET) }.status)
        assertEquals("""{"diag":true}""", client.get("/v1/app/flags") { signedIn() }.bodyAsText())
        client.put("/v1/app/flags/diag?minutes=0") { header("X-Release-Key", UPLOAD_SECRET) }
        assertEquals("""{"diag":false}""", client.get("/v1/app/flags") { signedIn() }.bodyAsText())
    }

    @Test
    fun `APP_DIAG_USERS turns diagnostics on for those logins`() {
        val up = Upstreams()
        val services = Services(testConfig.copy(dataDir = dir.toString(), appDiagUsers = setOf("anna")), up.engine)
        apiTest(up, services) {
            assertEquals("""{"diag":true}""", client.get("/v1/app/flags") { signedIn() }.bodyAsText())
        }
    }

    @Test
    fun `the store keeps the newest build and the newest good one`() {
        val store = ReleaseStore(dir.resolve("r"))
        (1..3).forEach { store.save("phone", "arm64-v8a", 2000 + it * 2, "1.$it", "", fakeApk(it).inputStream()) }
        // Nothing good yet: only the newest.
        assertEquals(listOf(2006), store.releases("phone", "arm64-v8a").map { it.versionCode })
        assertNull(store.apk("phone", 2004, "arm64-v8a"))

        assertTrue(store.markGood("phone", 2006))
        store.save("phone", "arm64-v8a", 2008, "1.4", "", fakeApk(4).inputStream())
        store.save("phone", "arm64-v8a", 2010, "1.5", "", fakeApk(5).inputStream())
        assertEquals(listOf(2010, 2006), store.releases("phone", "arm64-v8a").map { it.versionCode })
        assertTrue(store.releases("phone", "arm64-v8a").last().good)
        assertEquals(2010, store.latest("phone", "arm64-v8a")!!.versionCode)

        // A newer good build: the older good one goes.
        assertTrue(store.markGood("phone", 2010))
        assertEquals(listOf(2010), store.releases("phone", "arm64-v8a").map { it.versionCode })
        assertNull(store.apk("phone", 2006, "arm64-v8a"))

        // Other platforms and ABIs are their own.
        store.save("phone", "universal", 2002, "1.1", "", fakeApk(9).inputStream())
        store.save("tv", "arm64-v8a", 2003, "1.1", "", fakeApk(8).inputStream())
        assertEquals(listOf(2002), store.releases("phone", "universal").map { it.versionCode })
        assertEquals(listOf(2010), store.releases("phone", "arm64-v8a").map { it.versionCode })

        // The same build uploaded again replaces it (and is no longer counted good).
        store.save("phone", "arm64-v8a", 2010, "1.5b", "again", fakeApk(42).inputStream())
        val again = store.latest("phone", "arm64-v8a")!!
        assertEquals("1.5b", again.versionName)
        assertEquals(sha256(fakeApk(42)), again.sha256)
        assertEquals(false, again.good)
    }

    @Test
    fun `marking good is idempotent and ignores unknown builds`() {
        val store = ReleaseStore(dir.resolve("g"))
        store.save("tv", "armeabi-v7a", 2003, "1.1", "", fakeApk(1).inputStream())
        store.save("tv", "armeabi-v7a", 2005, "1.2", "", fakeApk(2).inputStream())
        assertEquals(false, store.markGood("tv", 9999))
        assertEquals(false, store.markGood("phone", 2005))
        assertEquals(listOf(2005), store.releases("tv", "armeabi-v7a").map { it.versionCode })
        assertTrue(store.markGood("tv", 2005))
        val first = store.releases("tv", "armeabi-v7a").single()
        assertTrue(first.good)
        assertTrue(store.markGood("tv", 2005))
        assertEquals(first, store.releases("tv", "armeabi-v7a").single())
        assertEquals(listOf(2005), store.all().map { it.versionCode })
    }

    @Test
    fun `retention picks the newest and the newest good`() {
        fun r(code: Int, good: Boolean) = AppRelease(code, "n", sha256 = "", size = 1, url = "", good = good)
        assertEquals(emptySet(), ReleaseStore.retained(emptyList()))
        assertEquals(setOf(5), ReleaseStore.retained(listOf(r(3, false), r(5, false), r(4, false))))
        assertEquals(setOf(5, 3), ReleaseStore.retained(listOf(r(2, true), r(3, true), r(5, false), r(4, false))))
        assertEquals(setOf(5), ReleaseStore.retained(listOf(r(3, true), r(5, true))))
    }
}
