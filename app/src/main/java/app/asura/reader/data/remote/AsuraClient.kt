package app.asura.reader.data.remote

import app.asura.reader.data.local.AccountSession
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
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Reads the public Asura Scans pages and API. Nothing here needs a session: series pages
 * carry the full chapter list and chapter pages carry every image URL, so a native client
 * only needs plain GETs against the HTML plus the CDN.
 */
class AsuraClient(
    private val base: String = "https://asurascans.com",
    private val tokenProvider: () -> String? = { null },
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

    // Home & Discovery ----------------------------------------------------------------

    fun home(): HomeFeed = parseHomeHtml(get("$base/"))

    fun trending(period: String, limit: Int = 10): List<SeriesSummary> {
        val safePeriod = when (period) {
            "week", "month", "all" -> period
            else -> "week"
        }
        val root = json.parseToJsonElement(get("$base/api/trending/$safePeriod?limit=$limit")).jsonObject
        return root.array("data").orEmpty().mapNotNull { it.asObject()?.toSummary() }
    }

    fun genres(): List<GenreRef> {
        val root = json.parseToJsonElement(get("$base/api/genres")).jsonObject
        return root.array("data").orEmpty().mapNotNull { element ->
            val obj = element.asObject() ?: return@mapNotNull null
            val name = obj.string("name")
            val slug = obj.string("slug")
            if (name.isBlank() || slug.isBlank()) {
                null
            } else {
                GenreRef(
                    id = obj.number("id").toLong(),
                    name = name,
                    slug = slug,
                )
            }
        }.sortedBy { it.name }
    }

    // Catalog -------------------------------------------------------------------------

    fun browse(offset: Int, limit: Int, filter: BrowseFilter = BrowseFilter()): BrowsePage {
        val url = buildString {
            append(base)
            append("/api/series?limit=").append(limit)
            append("&offset=").append(offset)
            if (filter.query.isNotBlank()) {
                append("&search=").append(URLEncoder.encode(filter.query.trim(), "UTF-8"))
            }
            if (filter.genres.isNotEmpty()) {
                append("&genres=").append(URLEncoder.encode(filter.genres.joinToString(","), "UTF-8"))
            }
            if (filter.author.isNotBlank()) {
                append("&author=").append(URLEncoder.encode(filter.author.trim(), "UTF-8"))
            }
            if (filter.artist.isNotBlank()) {
                append("&artist=").append(URLEncoder.encode(filter.artist.trim(), "UTF-8"))
            }
            if (filter.status != "all") {
                append("&status=").append(URLEncoder.encode(filter.status, "UTF-8"))
            }
            if (filter.type != "all") {
                append("&type=").append(URLEncoder.encode(filter.type, "UTF-8"))
            }
            if (filter.sort.isNotBlank()) {
                append("&sort=").append(URLEncoder.encode(filter.sort, "UTF-8"))
            }
            if (filter.order.isNotBlank()) {
                append("&order=").append(URLEncoder.encode(filter.order, "UTF-8"))
            }
            val minChapters = filter.minChapters
            if (minChapters != null && minChapters > 0) {
                append("&min_chapters=").append(minChapters)
            }
        }
        val root = json.parseToJsonElement(get(url)).jsonObject
        val items = root.array("data").orEmpty().mapNotNull { it.asObject()?.toSummary() }
        val meta = root.obj("meta")
        val hasMore = if (meta != null && meta["has_more"] != null) {
            meta.bool("has_more")
        } else {
            items.size >= limit
        }
        val total = meta?.number("total")?.toInt() ?: items.size
        return BrowsePage(items = items, hasMore = hasMore, total = total)
    }

    fun browse(offset: Int, limit: Int, sort: String? = null): BrowsePage =
        browse(offset, limit, BrowseFilter(sort = sort ?: "latest"))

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
        val banner = BANNER_REGEX.find(html)?.value ?: ""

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
            alternativeTitles = meta.string("alternativeTitles"),
            popularityRank = meta.number("popularityRank").toInt(),
            bookmarkCount = meta.number("bookmarkCount").toLong(),
            banner = banner,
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
        val recommended = props.array("recommendedSeries").orEmpty()
            .mapNotNull { it.asObject()?.toSummary() }

        return ChapterDetail(
            id = props.number("chapterId").toLong(),
            number = props.number("chapterNumber"),
            pages = pages,
            chapters = chapters.sortedByDescending { it.number },
            locked = props.bool("isLocked"),
            chapterTitle = props.string("chapterTitle").takeIf { it.isNotBlank() },
            unlockTime = props.string("unlockTime").takeIf { it.isNotBlank() },
            recommended = recommended,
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

    // Account & Cloud Sync ------------------------------------------------------------

    /**
     * Exchanges a refresh token for a fresh access/refresh token pair + user profile.
     * Matches `user.js` (`POST /api/auth/refresh`).
     */
    fun refreshSession(refreshToken: String): AccountSession {
        val body = buildJsonObject { put("refresh_token", refreshToken) }
            .toString()
            .toRequestBody(JSON_MEDIA)
        val request = Request.Builder()
            .url("$base/api/auth/refresh")
            .post(body)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .header("Content-Type", "application/json")
            .build()

        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Session refresh failed (HTTP ${response.code})")
            }
            return parseAuthRefresh(raw, fallbackRefresh = refreshToken)
        }
    }

    /** Reads `/api/me/profile` with an existing access token (fallback if no refresh token). */
    fun fetchProfile(accessToken: String, refreshToken: String = ""): AccountSession {
        val request = Request.Builder()
            .url("$base/api/me/profile")
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $accessToken")
            .build()

        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("Could not verify session (HTTP ${response.code})")
            }
            val root = json.parseToJsonElement(raw).jsonObject
            val user = root.obj("data") ?: root.obj("user") ?: root
            return parseUserObject(user, accessToken = accessToken, refreshToken = refreshToken)
        }
    }

    fun logout(refreshToken: String?) {
        val body = buildJsonObject {
            if (!refreshToken.isNullOrBlank()) put("refresh_token", refreshToken)
        }.toString().toRequestBody(JSON_MEDIA)
        val builder = Request.Builder()
            .url("$base/api/auth/logout")
            .post(body)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Content-Type", "application/json")
        tokenProvider()?.let { builder.header("Authorization", "Bearer $it") }
        runCatching { http.newCall(builder.build()).execute().close() }
    }

    fun bookmarks(limit: Int = 100): List<SeriesSummary> {
        val root = json.parseToJsonElement(get("$base/api/me/bookmarks?limit=$limit")).jsonObject
        return root.array("data").orEmpty().mapNotNull { element ->
            val obj = element.asObject() ?: return@mapNotNull null
            val target = obj.obj("series") ?: obj
            val summary = target.toSummary()
            if (summary.slug.isBlank()) null else summary
        }
    }

    fun addBookmark(seriesId: Long): Boolean {
        val token = tokenProvider() ?: return false
        val request = Request.Builder()
            .url("$base/api/bookmarks/$seriesId")
            .post("".toRequestBody(JSON_MEDIA))
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Authorization", "Bearer $token")
            .build()
        return runCatching { http.newCall(request).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    fun removeBookmark(seriesId: Long): Boolean {
        val token = tokenProvider() ?: return false
        val request = Request.Builder()
            .url("$base/api/bookmarks/$seriesId")
            .delete()
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Authorization", "Bearer $token")
            .build()
        return runCatching { http.newCall(request).execute().use { it.isSuccessful } }.getOrDefault(false)
    }

    /** Returns map of series slug/id key -> highest chapter number read on the website. */
    fun readChapters(): Map<String, Double> {
        val root = json.parseToJsonElement(get("$base/api/me/read-chapters")).jsonObject
        val data = root.obj("data") ?: return emptyMap()
        val out = HashMap<String, Double>()
        for ((key, value) in data) {
            val highest = when (value) {
                is JsonPrimitive -> value.doubleOrNull ?: 0.0
                is JsonArray -> value.mapNotNull { (it as? JsonPrimitive)?.doubleOrNull }.maxOrNull() ?: 0.0
                else -> 0.0
            }
            if (highest > 0.0) out[key] = highest
        }
        return out
    }

    // Plumbing ------------------------------------------------------------------------

    private fun get(url: String): String {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")

        tokenProvider()?.takeIf { it.isNotBlank() }?.let { token ->
            builder.header("Authorization", "Bearer $token")
            builder.header("Cookie", "access_token=$token")
        }

        http.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            return response.body?.string() ?: throw IOException("Empty response for $url")
        }
    }

    private fun JsonElement.asObject(): JsonObject? = this as? JsonObject

    private fun JsonObject.toSummary(): SeriesSummary = parseSummary(this)

    private fun JsonObject.toChapterRef(): ChapterRef = parseChapterRef(this)

    companion object {

        const val SITE_LOGO_URL = "https://asurascans.com/images/logo.webp"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val BANNER_REGEX = Regex("https://cdn\\.asurascans\\.com/asura-images/banners/[^\"'\\s>]+")
        private val companionJson = Json { ignoreUnknownKeys = true; isLenient = true }

        fun parseAuthRefresh(rawJson: String, fallbackRefresh: String = ""): AccountSession {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val data = root.obj("data") ?: root
            val access = data.string("access_token")
            if (access.isBlank()) throw IOException("Missing access token in auth response")
            val refresh = data.string("refresh_token").ifBlank { fallbackRefresh }
            val user = data.obj("user") ?: JsonObject(emptyMap())
            return parseUserObject(user, accessToken = access, refreshToken = refresh)
        }

        private fun parseUserObject(
            user: JsonObject,
            accessToken: String,
            refreshToken: String,
        ): AccountSession {
            val role = user.string("role")
            val premium = user.bool("has_active_subscription") ||
                role.lowercase() in setOf("premium", "mythic", "staff", "moderator", "uploader", "admin")
            return AccountSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                userId = user.number("id").toLong(),
                username = user.string("username").ifBlank { user.string("email").substringBefore('@') },
                email = user.string("email"),
                avatarUrl = user.string("profile_picture_url").ifBlank { user.string("profile_picture") },
                role = role,
                hasPremium = premium,
            )
        }

        /**
         * Decodes the homepage SSR Astro islands into a structured [HomeFeed].
         * Pure function so JVM tests can exercise it directly against HTML fixtures.
         */
        fun parseHomeHtml(html: String): HomeFeed {
            val heroProps = Astro.props(html, "HeroCarouselEmbla")
            val hero = heroProps?.array("items").orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseSummary) }

            val trendingProps = Astro.allProps(html, "TrendingSection")
                .firstOrNull { !it.bool("novelBeta") && !it.string("title").contains("Novel", ignoreCase = true) }
                ?: Astro.props(html, "TrendingSection")
            val trending = trendingProps?.array("items").orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseSummary) }

            val popularProps = Astro.props(html, "PopularSidebar")
            val popularWeekly = popularProps?.array("items").orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseSummary) }
            val editorsPick = popularProps?.obj("editorsPick")?.let(::parseSummary)

            val latestProps = Astro.props(html, "LatestUpdates")
            val latestUpdates = parseLatestUpdates(latestProps)

            return HomeFeed(
                hero = hero,
                trending = trending,
                popularWeekly = popularWeekly,
                editorsPick = editorsPick,
                latestUpdates = latestUpdates,
            )
        }

        private fun parseLatestUpdates(props: JsonObject?): List<LatestSeriesUpdate> {
            val rawChapters = props?.array("chapters").orEmpty()
            val grouped = LinkedHashMap<String, MutableList<JsonObject>>()
            for (element in rawChapters) {
                val obj = element as? JsonObject ?: continue
                val publicUrl = obj.string("comic_public_url")
                val fallbackSlug = obj.string("comic_slug")
                val slug = publicUrl.substringAfterLast('/').ifBlank { fallbackSlug }
                if (slug.isBlank()) continue
                grouped.getOrPut(slug) { mutableListOf() }.add(obj)
            }

            return grouped.mapNotNull { (slug, entries) ->
                val first = entries.firstOrNull() ?: return@mapNotNull null
                val chapters = entries.take(3).map { ch ->
                    LatestChapterEntry(
                        id = ch.number("id").toLong(),
                        number = ch.number("number"),
                        title = ch.string("title").takeIf { it.isNotBlank() },
                        publishedAt = ch.string("published_at").takeIf { it.isNotBlank() },
                        timeAgo = ch.string("time_ago").takeIf { it.isNotBlank() },
                        isPremium = ch.bool("is_premium"),
                        earlyAccessUntil = ch.string("early_access_until").takeIf { it.isNotBlank() },
                    )
                }
                LatestSeriesUpdate(
                    slug = slug,
                    title = first.string("comic_name").ifBlank { slug },
                    cover = first.string("comic_cover"),
                    type = first.string("type").ifBlank { "manhwa" },
                    isPinned = first.bool("is_pinned"),
                    chapters = chapters,
                )
            }
        }

        fun parseSummary(obj: JsonObject): SeriesSummary {
            val rawSlug = obj.string("slug")
            val publicUrl = obj.string("public_url").ifBlank { "/comics/$rawSlug" }
            val resolvedSlug = publicUrl.substringAfterLast('/').ifBlank { rawSlug }
            val cover = obj.string("cover").ifBlank { obj.string("cover_url") }
            val genres = obj.array("genres").orEmpty().mapNotNull { el ->
                when (el) {
                    is JsonObject -> el.string("name").takeIf { it.isNotBlank() }
                    else -> null
                }
            }
            val latestNumber = obj["latest_chapter_number"]?.let {
                obj.number("latest_chapter_number").takeIf { n -> n > 0.0 }
            }
            return SeriesSummary(
                id = obj.number("id").toLong(),
                slug = resolvedSlug,
                title = obj.string("title"),
                cover = cover,
                status = obj.string("status"),
                type = obj.string("type"),
                chapterCount = obj.number("chapter_count").toInt(),
                rating = obj.number("rating"),
                genres = genres,
                description = obj.string("description"),
                lastChapterAt = obj.string("last_chapter_at").takeIf { it.isNotBlank() },
                latestChapterNumber = latestNumber,
                popularityRank = obj.number("popularity_rank").toInt(),
                bookmarkCount = obj.number("bookmark_count").toLong(),
            )
        }

        fun parseChapterRef(obj: JsonObject): ChapterRef = ChapterRef(
            id = obj.number("id").toLong(),
            number = obj.number("number"),
            title = obj.string("title").takeIf { it.isNotBlank() },
            publishedAt = obj.string("published_at").takeIf { it.isNotBlank() },
            pageCount = obj.number("page_count").toInt(),
            isPremium = obj.bool("is_premium"),
            earlyAccessUntil = obj.string("early_access_until").takeIf { it.isNotBlank() },
        )
    }
}
