package app.asura.reader.data.remote

import app.asura.reader.data.remote.Astro.array
import app.asura.reader.data.remote.Astro.bool
import app.asura.reader.data.remote.Astro.number
import app.asura.reader.data.remote.Astro.obj
import app.asura.reader.data.remote.Astro.string
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Reads the public Asura Scans pages and API. Nothing here needs a session: series pages
 * carry the full chapter list and chapter pages carry every image URL, so a native client
 * only needs plain GETs against the HTML plus the CDN.
 */
class AsuraClient(
    private val base: String = "https://asurascans.com",
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    // Catalog -------------------------------------------------------------------------

    fun browse(offset: Int, limit: Int, sort: String? = null): BrowsePage {
        val url = buildString {
            append(base)
            append("/api/series?limit=").append(limit)
            append("&offset=").append(offset)
            if (!sort.isNullOrBlank()) append("&sort=").append(sort)
        }
        val root = json.parseToJsonElement(get(url)).jsonObject
        val items = root.array("data").orEmpty().mapNotNull { it.asObject()?.toSummary() }
        val meta = root.obj("meta")
        val hasMore = if (meta != null && meta["has_more"] != null) {
            meta.bool("has_more")
        } else {
            items.size >= limit
        }
        return BrowsePage(items = items, hasMore = hasMore)
    }

    fun search(query: String): List<SeriesSummary> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val root = json.parseToJsonElement(get("$base/api/search?q=$encoded")).jsonObject
        return root.array("data").orEmpty().mapNotNull { it.asObject()?.toSummary() }
    }

    // Series and chapters -------------------------------------------------------------

    fun series(slug: String): SeriesDetail {
        val html = get("$base/comics/$slug")
        val meta = Astro.props(html, "DescriptionModal")
            ?: throw IOException("Series metadata missing for $slug")
        val listing = Astro.props(html, "ChapterListReact")
            ?: throw IOException("Chapter list missing for $slug")

        val chapters = listing.array("chapters").orEmpty()
            .mapNotNull { it.asObject()?.toChapterRef() }
        val genres = meta.array("genres").orEmpty().mapNotNull { element ->
            element.asObject()?.string("name")?.takeIf { it.isNotBlank() }
        }
        val publicUrl = listing.string("publicUrl").ifBlank { "/comics/$slug" }
        val resolvedSlug = publicUrl.substringAfterLast('/').ifBlank { slug }

        return SeriesDetail(
            id = meta.number("seriesId").toLong(),
            slug = resolvedSlug,
            title = meta.string("title").ifBlank { resolvedSlug },
            cover = meta.string("coverUrl"),
            description = meta.string("description"),
            status = meta.string("status"),
            type = meta.string("type"),
            author = meta.string("author"),
            artist = meta.string("artist"),
            genres = genres,
            rating = meta.number("rating"),
            chapters = chapters.sortedByDescending { it.number },
        )
    }

    fun chapter(slug: String, number: Double): ChapterDetail {
        val html = get("$base/comics/$slug/chapter/${number.chapterKey()}")
        val props = Astro.props(html, "ChapterReader")
            ?: throw IOException("Chapter payload missing for $slug ${number.chapterKey()}")

        val pages = props.array("pages").orEmpty().mapNotNull { element ->
            val page = element.asObject() ?: return@mapNotNull null
            val url = page.string("url")
            if (url.isBlank()) {
                null
            } else {
                PageRef(
                    url = url,
                    width = page.number("width").toInt(),
                    height = page.number("height").toInt(),
                )
            }
        }

        val chapters = props.array("chapterList").orEmpty()
            .mapNotNull { it.asObject()?.toChapterRef() }

        return ChapterDetail(
            id = props.number("chapterId").toLong(),
            number = props.number("chapterNumber"),
            pages = pages,
            chapters = chapters.sortedByDescending { it.number },
            locked = props.bool("isLocked"),
        )
    }

    // Images --------------------------------------------------------------------------

    fun downloadImage(url: String, target: File) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
            .build()

        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            val body = response.body ?: throw IOException("Empty response for $url")

            target.parentFile?.mkdirs()
            val partial = File(target.parentFile, target.name + ".part")
            partial.outputStream().use { out -> body.byteStream().copyTo(out) }

            if (partial.length() == 0L) {
                partial.delete()
                throw IOException("Empty image for $url")
            }
            if (!partial.renameTo(target)) {
                partial.copyTo(target, overwrite = true)
                partial.delete()
            }
        }
    }

    // Plumbing ------------------------------------------------------------------------

    private fun get(url: String): String {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            return response.body?.string() ?: throw IOException("Empty response for $url")
        }
    }

    private fun JsonElement.asObject(): JsonObject? = this as? JsonObject

    private fun JsonObject.toSummary(): SeriesSummary {
        val publicUrl = string("public_url").ifBlank { "/comics/${string("slug")}" }
        return SeriesSummary(
            id = number("id").toLong(),
            slug = publicUrl.substringAfterLast('/'),
            title = string("title"),
            cover = string("cover"),
            status = string("status"),
            type = string("type"),
            chapterCount = number("chapter_count").toInt(),
            rating = number("rating"),
        )
    }

    private fun JsonObject.toChapterRef(): ChapterRef = ChapterRef(
        id = number("id").toLong(),
        number = number("number"),
        title = string("title").takeIf { it.isNotBlank() },
        publishedAt = string("published_at").takeIf { it.isNotBlank() },
        pageCount = number("page_count").toInt(),
        isPremium = bool("is_premium"),
    )
}
