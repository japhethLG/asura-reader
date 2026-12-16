package app.asura.reader.data.remote

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * Asura Scans is an Astro site. Everything interesting (series metadata, the complete
 * chapter list, the page list for a chapter) is serialised into the `props` attribute of
 * an `<astro-island>` element, in Astro's own encoding:
 *
 *     {"key":[0,"value"], "list":[1,[[0,{...}],[0,{...}]]], "empty":[0]}
 *
 * Every value is a `[type, payload]` pair: 0 = plain value, 1 = array of encoded values,
 * and a lone `[0]` means null. This file is deliberately free of Android imports so the
 * parser can be unit tested on the JVM.
 */
object Astro {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    /** Returns the decoded props of the first island whose component starts with [component]. */
    fun props(html: String, component: String): JsonObject? =
        allProps(html, component).firstOrNull()

    /** Returns decoded props of every island whose component starts with [component]. */
    fun allProps(html: String, component: String): List<JsonObject> {
        val marker = "component-url=\"/_astro/$component."
        val out = mutableListOf<JsonObject>()
        var searchFrom = 0
        while (true) {
            val at = html.indexOf(marker, searchFrom)
            if (at < 0) break

            val tagEnd = html.indexOf('>', at)
            if (tagEnd < 0) break
            searchFrom = tagEnd + 1

            val propsAt = html.indexOf("props=\"", at)
            if (propsAt < 0 || propsAt > tagEnd) continue

            val start = propsAt + "props=\"".length
            val end = html.indexOf('"', start)
            if (end < 0 || end > tagEnd) continue

            val raw = unescape(html.substring(start, end))
            runCatching { decode(json.parseToJsonElement(raw).jsonObject) }.getOrNull()?.let(out::add)
        }
        return out
    }

    fun decode(raw: JsonObject): JsonObject =
        JsonObject(raw.mapValues { (_, value) -> decodeValue(value) })

    private fun decodeValue(value: JsonElement): JsonElement {
        if (value !is JsonArray || value.size !in 1..2) return value
        val type = (value[0] as? JsonPrimitive)?.intOrNull ?: return value
        val payload = if (value.size == 2) value[1] else JsonNull
        return when (type) {
            0 -> decodeNested(payload)
            1 -> JsonArray((payload as? JsonArray)?.map { decodeValue(it) } ?: emptyList())
            else -> payload
        }
    }

    private fun decodeNested(value: JsonElement): JsonElement = when (value) {
        is JsonObject -> JsonObject(value.mapValues { (_, v) -> decodeValue(v) })
        is JsonArray -> JsonArray(value.map { decodeValue(it) })
        else -> value
    }

    /** Decodes the HTML entities Astro leaves in attribute values. */
    fun unescape(input: String): String {
        if ('&' !in input) return input
        val out = StringBuilder(input.length)
        var i = 0
        while (i < input.length) {
            val c = input[i]
            if (c != '&') {
                out.append(c)
                i++
                continue
            }
            val semi = input.indexOf(';', i + 1)
            if (semi < 0 || semi - i > 10) {
                out.append(c)
                i++
                continue
            }
            val entity = input.substring(i + 1, semi)
            val replacement = when {
                entity == "quot" -> "\""
                entity == "amp" -> "&"
                entity == "lt" -> "<"
                entity == "gt" -> ">"
                entity == "apos" -> "'"
                entity == "nbsp" -> "\u00A0"
                entity.startsWith("#x") || entity.startsWith("#X") ->
                    entity.substring(2).toIntOrNull(16)?.let(::codePoint)
                entity.startsWith("#") ->
                    entity.substring(1).toIntOrNull()?.let(::codePoint)
                else -> null
            }
            if (replacement == null) {
                out.append(c)
                i++
            } else {
                out.append(replacement)
                i = semi + 1
            }
        }
        return out.toString()
    }

    private fun codePoint(value: Int): String =
        if (value in 0..0x10FFFF) String(Character.toChars(value)) else ""

    // Typed readers -------------------------------------------------------------------

    fun JsonObject.string(key: String, fallback: String = ""): String =
        (this[key] as? JsonPrimitive)?.contentOrNullSafe() ?: fallback

    fun JsonObject.number(key: String, fallback: Double = 0.0): Double =
        (this[key] as? JsonPrimitive)?.doubleOrNull ?: fallback

    fun JsonObject.bool(key: String, fallback: Boolean = false): Boolean =
        (this[key] as? JsonPrimitive)?.booleanOrNull ?: fallback

    fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    fun JsonObject.array(key: String): JsonArray? = this[key] as? JsonArray
}

/** `contentOrNull`, but treats JSON null as absent even when the value is a [JsonNull]. */
fun JsonPrimitive.contentOrNullSafe(): String? =
    if (this is JsonNull) null else contentOrNull

/** Encodes page references for offline storage. */
object PageCodec {
    fun encode(pages: List<PageRef>): String = JsonArray(
        pages.map { page ->
            buildJsonObject {
                put("u", page.url)
                put("w", page.width)
                put("h", page.height)
            }
        },
    ).toString()

    fun decode(raw: String?): List<PageRef> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            Json.parseToJsonElement(raw).jsonArray.mapNotNull { element ->
                val obj = element as? JsonObject ?: return@mapNotNull null
                val url = (obj["u"] as? JsonPrimitive)?.contentOrNullSafe() ?: return@mapNotNull null
                PageRef(
                    url = url,
                    width = (obj["w"] as? JsonPrimitive)?.intOrNull ?: 0,
                    height = (obj["h"] as? JsonPrimitive)?.intOrNull ?: 0,
                )
            }
        }.getOrDefault(emptyList())
    }
}
