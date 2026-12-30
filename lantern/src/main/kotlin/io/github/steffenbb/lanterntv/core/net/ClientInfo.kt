package io.github.steffenbb.lanterntv.core.net

import org.siloserver.silo.network.DeviceMetadataProvider
import java.util.Locale

/** What lantern-tv-api is told about the device: `X-Client-Family` and `Accept-Language`. */
data class ClientInfo(
    /** "tv", "mobile" or "tablet". */
    val family: String,
    /** "da" or "en". */
    val language: String,
)

fun interface ClientInfoProvider {
    suspend fun current(): ClientInfo
}

/** Reads both from Silo's [DeviceMetadataProvider], so they follow the app's own settings. */
class SiloClientInfoProvider(
    private val metadata: DeviceMetadataProvider?,
) : ClientInfoProvider {
    override suspend fun current(): ClientInfo {
        val device = runCatching { metadata?.current() }
            .onFailure { io.github.steffenbb.lanterntv.core.log.HygLog.w("LanternClient", "No device metadata; using defaults", it) }
            .getOrNull()
        val family = device?.clientFamily?.takeIf { it in FAMILIES } ?: "mobile"
        val tag = device?.acceptLanguage ?: Locale.getDefault().toLanguageTag()
        return ClientInfo(family = family, language = languageOf(tag))
    }

    companion object {
        private val FAMILIES = setOf("tv", "mobile", "tablet")

        /** "en" when the first language named is English, otherwise Danish. */
        fun languageOf(acceptLanguage: String?): String {
            val first = acceptLanguage.orEmpty().split(',').firstOrNull().orEmpty()
                .substringBefore(';').trim().lowercase()
            return if (first == "en" || first.startsWith("en-") || first.startsWith("en_")) "en" else "da"
        }
    }
}
