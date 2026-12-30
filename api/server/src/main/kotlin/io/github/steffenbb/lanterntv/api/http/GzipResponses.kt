package io.github.steffenbb.lanterntv.api.http

import io.ktor.client.call.replaceResponse
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.statement.HttpReceivePipeline
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream

/**
 * Asks Silo and Lantern Track for gzip (`Accept-Encoding: gzip`) and
 * unpacks gzip answers before anything reads them; other answers pass as
 * they are. Pages and catalogs are JSON that packs 5-10 times smaller.
 * (Ktor's ContentEncoding plugin is a dependency this service does not have.)
 * Rejects chained encodings and answers that exceed [MAX_PACKED_BYTES] or
 * unpack to more than [MAX_BYTES] with an [IOException].
 */
@OptIn(InternalAPI::class)
val GzipResponses = createClientPlugin("GzipResponses") {
    onRequest { request, _ ->
        if (!request.headers.contains(HttpHeaders.AcceptEncoding)) request.headers.append(HttpHeaders.AcceptEncoding, "gzip")
    }
    client.receivePipeline.intercept(HttpReceivePipeline.After) { response ->
        val encodings = response.headers.getAll(HttpHeaders.ContentEncoding).orEmpty()
            .flatMap { it.split(',') }
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
        if (encodings.isEmpty()) return@intercept
        if (encodings.size > 1) {
            response.rawContent.cancel(null)
            throw IOException("Unsupported chained Content-Encoding: ${encodings.joinToString(",")}")
        }
        val encoding = encodings[0]
        if (encoding != "gzip" && encoding != "x-gzip") return@intercept
        val packed = readChannelAtMost(response.rawContent, MAX_PACKED_BYTES)
        val unpacked = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { gunzip(packed) }
        val headers = Headers.build {
            response.headers.forEach { name, values ->
                if (!name.equals(HttpHeaders.ContentEncoding, true) && !name.equals(HttpHeaders.ContentLength, true)) appendAll(name, values)
            }
            append(HttpHeaders.ContentLength, unpacked.size.toString())
        }
        proceedWith(response.call.replaceResponse(headers) { ByteReadChannel(unpacked) }.response)
    }
}

private suspend fun readChannelAtMost(channel: ByteReadChannel, maxBytes: Long): ByteArray {
    val out = ByteArrayOutputStream(16 * 1024)
    val buffer = ByteArray(16 * 1024)
    var total = 0L
    try {
        while (true) {
            val n = channel.readAvailable(buffer, 0, buffer.size)
            if (n < 0) break
            if (n == 0) {
                if (!channel.awaitContent()) break
                continue
            }
            total += n.toLong()
            if (total > maxBytes) {
                channel.cancel(null)
                throw IOException("An upstream compressed answer exceeds $maxBytes bytes")
            }
            out.write(buffer, 0, n)
        }
    } catch (e: Throwable) {
        channel.cancel(null)
        throw e
    }
    return out.toByteArray()
}

/** Unpacks gzip [bytes], at most [MAX_BYTES]; an empty body stays empty. */
fun gunzip(bytes: ByteArray): ByteArray {
    if (bytes.isEmpty()) return bytes
    val initialSize = (bytes.size.toLong() * 4L).coerceIn(1024L, 256L * 1024L).toInt()
    val out = ByteArrayOutputStream(initialSize)
    var total = 0L
    GZIPInputStream(bytes.inputStream()).use { input ->
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n.toLong()
            if (total > MAX_BYTES.toLong()) throw IOException("An upstream answer unpacks to more than $MAX_BYTES bytes")
            out.write(buffer, 0, n)
        }
    }
    return out.toByteArray()
}

/** The most an upstream compressed answer may be before unpacking. */
const val MAX_PACKED_BYTES = 12L * 1024 * 1024

/** The most an upstream answer may unpack to (a 200-card row is well under 2 MB). */
const val MAX_BYTES = 12 * 1024 * 1024

