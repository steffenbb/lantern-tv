package io.github.steffenbb.lanterntv.core.net

import io.github.steffenbb.lanterntv.api.model.Action
import io.github.steffenbb.lanterntv.api.model.CardKind
import io.github.steffenbb.lanterntv.api.model.Sort
import io.github.steffenbb.lanterntv.api.model.Style
import io.github.steffenbb.lanterntv.api.model.Watched
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

/** The wire name of an enum value, as `@SerialName` gives it ("dolby_vision", "recommended"). */
fun <E : Enum<E>> KSerializer<E>.wireName(value: E): String = descriptor.getElementName(value.ordinal)

fun Sort.wireName(): String = Sort.serializer().wireName(this)
fun CardKind.wireName(): String = CardKind.serializer().wireName(this)
fun Watched.wireName(): String = Watched.serializer().wireName(this)
fun Style.wireName(): String = Style.serializer().wireName(this)

/**
 * JSON as lantern-tv-api speaks it, read leniently: the server only ever adds
 * fields, styles and kinds, so what this build does not know must not break a
 * screen. See [LanternJson.sanitize].
 */
object LanternJson {
    val json: Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        encodeDefaults = true
        coerceInputValues = true
        serializersModule = SerializersModule {
            polymorphic(Action::class) {
                defaultDeserializer { UnknownActionSerializer }
            }
        }
    }

    private val styles = Style.entries.map { it.wireName() }.toSet()
    private val kinds = CardKind.entries.map { it.wireName() }.toSet()
    private val sorts = Sort.entries.map { it.wireName() }.toSet()
    private val cardLists = setOf(
        "items",
        "moreLikeThis",
        "requestable",
        "watching",
        "bothLiked",
        "bothPlanned",
        "cards",
    )
    private val nullableCardFields = setOf("top", "seed")
    private val requiredCardFields = setOf("card")

    fun <T> decode(deserializer: DeserializationStrategy<T>, text: String): T =
        json.decodeFromJsonElement(deserializer, sanitize(json.parseToJsonElement(text)))

    /**
     * Makes a newer server's answer readable here: a row style this build
     * cannot draw becomes the row's `fallbackStyle` (then "poster"); a card of
     * a kind it does not know is dropped from card lists, wrapper-entry lists,
     * and nullable single-card fields (or falls back to `"movie"` on required
     * single-card fields); unknown sorts are dropped from `sorts`.
     * Uses copy-on-write so valid responses allocate no intermediate trees.
     */
    fun sanitize(element: JsonElement, key: String? = null): JsonElement = when (element) {
        is JsonObject -> sanitizeObject(element)
        is JsonArray -> sanitizeArray(element, key)
        else -> element
    }

    private fun sanitizeObject(element: JsonObject): JsonObject {
        var out: LinkedHashMap<String, JsonElement>? = null
        var seen = 0
        for ((k, v) in element.entries) {
            if (k in nullableCardFields && hasUnknownCardKind(v)) {
                if (out == null) out = copyPrefix(element, seen)
                seen++
                continue
            }
            val next = if (k in requiredCardFields && v is JsonObject && hasUnknownCardKind(v)) {
                val inner = sanitizeObject(v)
                JsonObject(LinkedHashMap(inner).apply { put("kind", JsonPrimitive("movie")) })
            } else {
                sanitize(v, k)
            }
            if (next !== v && out == null) out = copyPrefix(element, seen)
            out?.put(k, next)
            seen++
        }
        val currentFallback = ((out?.get("fallbackStyle") ?: element["fallbackStyle"]) as? JsonPrimitive)?.contentOrNull
        if (currentFallback != null && currentFallback !in styles) {
            if (out == null) out = LinkedHashMap(element)
            out["fallbackStyle"] = JsonPrimitive("poster")
        }
        val currentStyle = ((out?.get("style") ?: element["style"]) as? JsonPrimitive)?.contentOrNull
        if (currentStyle != null && currentStyle !in styles) {
            val fallback = ((out?.get("fallbackStyle") ?: element["fallbackStyle"]) as? JsonPrimitive)
                ?.contentOrNull?.takeIf { it in styles } ?: "poster"
            if (out == null) out = LinkedHashMap(element)
            out["style"] = JsonPrimitive(fallback)
        }
        return if (out != null) JsonObject(out) else element
    }

    private fun sanitizeArray(element: JsonArray, key: String?): JsonArray {
        var out: ArrayList<JsonElement>? = null
        val isCardList = key in cardLists
        val isSorts = key == "sorts"
        for (i in element.indices) {
            val item = element[i]
            val drop = when {
                isSorts -> (item as? JsonPrimitive)?.contentOrNull !in sorts
                isCardList && hasUnknownCardKind(item) -> true
                item is JsonObject && item["card"]?.let(::hasUnknownCardKind) == true -> true
                else -> false
            }
            if (drop) {
                if (out == null) out = ArrayList<JsonElement>(element.size).apply {
                    for (j in 0 until i) add(element[j])
                }
                continue
            }
            val next = if (isSorts) item else sanitize(item)
            if (next !== item && out == null) {
                out = ArrayList<JsonElement>(element.size).apply {
                    for (j in 0 until i) add(element[j])
                }
            }
            out?.add(next)
        }
        return if (out != null) JsonArray(out) else element
    }

    private fun copyPrefix(source: JsonObject, count: Int): LinkedHashMap<String, JsonElement> {
        val copy = LinkedHashMap<String, JsonElement>(source.size)
        var i = 0
        for ((k, v) in source.entries) {
            if (i++ >= count) break
            copy[k] = v
        }
        return copy
    }

    private fun isCardObject(obj: JsonObject): Boolean {
        val kind = obj["kind"] as? JsonPrimitive ?: return false
        return kind.isString && obj["id"] is JsonPrimitive && obj["title"] is JsonPrimitive
    }

    private fun hasUnknownCardKind(element: JsonElement): Boolean {
        val obj = element as? JsonObject ?: return false
        if (!isCardObject(obj)) return false
        val kind = (obj["kind"] as? JsonPrimitive)?.contentOrNull ?: return false
        return kind !in kinds
    }
}

/**
 * An action this build does not know: "Unknown actions open the title page".
 * Read as [Action.OpenDetail] with the action's `id` when it has one, else an
 * empty id that [io.github.steffenbb.lanterntv.core.nav.ActionRouter] replaces with the card's.
 */
internal object UnknownActionSerializer : KSerializer<Action> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor("io.github.steffenbb.lanterntv.UnknownAction")

    override fun deserialize(decoder: Decoder): Action {
        val element = (decoder as? JsonDecoder)?.decodeJsonElement()
        val id = (element as? JsonObject)?.get("id")?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }
        return Action.OpenDetail(id.orEmpty())
    }

    override fun serialize(encoder: Encoder, value: Action) =
        throw SerializationException("Unknown actions are only read")
}
