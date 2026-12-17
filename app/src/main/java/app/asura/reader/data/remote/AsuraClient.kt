package app.asura.reader.data.remote

import android.content.res.Resources
import app.asura.reader.data.local.AccountSession
import app.asura.reader.data.remote.Astro.array
import app.asura.reader.data.remote.Astro.bool
import app.asura.reader.data.remote.Astro.number
import app.asura.reader.data.remote.Astro.obj
import app.asura.reader.data.remote.Astro.string
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Reads the public Asura Scans pages and API. Nothing here needs a session: series pages
 * carry the full chapter list and chapter pages carry every image URL, so a native client
 * only needs plain GETs against the HTML plus the CDN.
 */
class AsuraClient(
    private val base: String = "https://asurascans.com",
    private val tokenProvider: () -> String? = { null },
    private val tokenRefresher: () -> String? = { null },
) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val http = OkHttpClient.Builder()
        .dispatcher(tunedDispatcher())
        .connectionPool(tunedConnectionPool())
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .build()

    // Dedicated pool for background chapter downloads so foreground series/reader/home requests never queue behind them.
    private val downloadHttp = OkHttpClient.Builder()
        .dispatcher(okhttp3.Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 6
        })
        .connectionPool(okhttp3.ConnectionPool(8, 3, TimeUnit.MINUTES))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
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

    fun chapter(slug: String, number: Double, useDownloadPool: Boolean = false): ChapterDetail {
        val html = get(
            url = "$base/comics/$slug/chapter/${number.chapterKey()}",
            client = if (useDownloadPool) downloadHttp else http,
        )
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

        val ssrDetail = ChapterDetail(
            id = props.number("chapterId").toLong(),
            number = props.number("chapterNumber"),
            pages = pages,
            chapters = chapters.sortedByDescending { it.number },
            locked = props.bool("isLocked"),
            chapterTitle = props.string("chapterTitle").takeIf { it.isNotBlank() },
            unlockTime = props.string("unlockTime").takeIf { it.isNotBlank() },
            recommended = recommended,
        )

        // CDN-cached SSR HTML marks early-access chapters as locked for everyone; when signed in,
        // verify personal access (token-unlocked or Asura+ Premium) via the live JSON API just like LockedChapter.js.
        if ((ssrDetail.locked || ssrDetail.pages.isEmpty()) && !tokenProvider().isNullOrBlank()) {
            var apiDetail = runCatching {
                chapterAccess(
                    slug = slug,
                    number = number,
                    bypassCache = true,
                    useDownloadPool = useDownloadPool,
                )
            }.getOrNull()

            // Optional-auth endpoint returns HTTP 200 with is_locked=true (not 401) if the JWT
            // expired or clock-skewed; force one token refresh and re-check access once.
            if (apiDetail == null || apiDetail.locked || apiDetail.pages.isEmpty()) {
                val refreshed = tokenRefresher()?.takeIf { it.isNotBlank() }
                if (refreshed != null) {
                    apiDetail = runCatching {
                        chapterAccess(
                            slug = slug,
                            number = number,
                            bypassCache = true,
                            useDownloadPool = useDownloadPool,
                            explicitToken = refreshed,
                        )
                    }.getOrNull()
                }
            }

            if (apiDetail != null && !apiDetail.locked && apiDetail.pages.isNotEmpty()) {
                return ssrDetail.copy(
                    id = apiDetail.id.takeIf { it > 0L } ?: ssrDetail.id,
                    number = apiDetail.number.takeIf { it > 0.0 } ?: ssrDetail.number,
                    pages = apiDetail.pages,
                    chapters = apiDetail.chapters.ifEmpty { ssrDetail.chapters },
                    locked = false,
                    chapterTitle = apiDetail.chapterTitle ?: ssrDetail.chapterTitle,
                    unlockTime = null,
                )
            }
        }
        return ssrDetail
    }

    /**
     * Queries `GET /api/series/{slug}/chapters/{number}` with the user's Bearer token to check
     * whether a locked chapter is unlocked (via tokens or Asura+ Premium) and fetch its pages.
     */
    fun chapterAccess(
        slug: String,
        number: Double,
        bypassCache: Boolean = true,
        useDownloadPool: Boolean = false,
        explicitToken: String? = null,
    ): ChapterDetail {
        val qs = if (bypassCache) "?unlock_check=${System.currentTimeMillis()}" else ""
        val url = "$base/api/series/$slug/chapters/${number.chapterKey()}$qs"
        val client = if (useDownloadPool) downloadHttp else http
        val raw = if (!explicitToken.isNullOrBlank()) {
            executeGet(url, explicitToken, client, noStore = true)
                ?: throw IOException("HTTP 401 for $url")
        } else {
            get(url = url, client = client, noStore = true)
        }
        return parseChapterAccessJson(raw, fallbackNumber = number)
    }

    // Images --------------------------------------------------------------------------

    fun downloadImage(url: String, target: File) {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
            .header("Referer", SITE_REFERER)
            .build()

        downloadHttp.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code} for $url")
            val body = response.body ?: throw IOException("Empty response for $url")

            target.parentFile?.mkdirs()
            val partial = File(target.parentFile, target.name + ".part")
            partial.outputStream().use { out -> body.byteStream().copyTo(out, bufferSize = 64 * 1024) }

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

        downloadHttp.newCall(request).execute().use { response ->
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

    fun addBookmark(seriesId: Long): Boolean =
        runCatching { authedMutation("POST", "$base/api/bookmarks/$seriesId", "") }.isSuccess

    fun removeBookmark(seriesId: Long): Boolean =
        runCatching { authedMutation("DELETE", "$base/api/bookmarks/$seriesId", null) }.isSuccess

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

    /**
     * Mirrors the website reader's read registration so the server sees the same signals:
     * `POST /api/views/session` (device fingerprint), `POST /api/views/chapter` (view), and
     * `POST /api/bookmarks/{slug}/read/{number}` (cloud read marker).
     *
     * Returns the device id issued by `/api/views/session` so callers can persist it and
     * reuse it on later reads, exactly like the site's `__cf_vid`.
     */
    fun recordChapterRead(
        seriesId: Long,
        seriesSlug: String,
        chapterId: Long,
        chapterNumber: Double,
        deviceVid: String? = null,
        markRead: Boolean = true,
    ): String? {
        if (seriesId <= 0L || chapterId <= 0L) return deviceVid
        var vid = deviceVid
        val sessionBody = buildJsonObject {
            put("chapter_id", chapterId)
            put("fingerprint", deviceFingerprint())
            if (!vid.isNullOrBlank()) put("vid", vid)
        }.toString()
        runCatching {
            val raw = authedMutation("POST", "$base/api/views/session", sessionBody)
            val fresh = json.parseToJsonElement(raw).jsonObject.string("vid")
            if (fresh.isNotBlank()) vid = fresh
        }
        val viewBody = buildJsonObject {
            put("chapter_id", chapterId)
            put("series_id", seriesId)
        }.toString()
        runCatching { authedMutation("POST", "$base/api/views/chapter", viewBody) }
        if (markRead && seriesSlug.isNotBlank()) {
            runCatching {
                authedMutation("POST", "$base/api/bookmarks/$seriesSlug/read/${chapterNumber.chapterKey()}", "")
            }
        }
        return vid
    }

    /** Payload shaped like the website's `deviceFingerprint.js` (values the server expects). */
    private fun deviceFingerprint(): JsonObject {
        val langTag = Locale.getDefault().toLanguageTag().ifBlank { "en-US" }
        val metrics = runCatching { Resources.getSystem().displayMetrics }.getOrNull()
        return buildJsonObject {
            put("tz", TimeZone.getDefault().id)
            put("lang", langTag)
            put("langs", langTag)
            put("platform", "Linux armv8l")
            put("ua", BROWSER_USER_AGENT)
            put("vendor", "Google Inc.")
            put("cores", Runtime.getRuntime().availableProcessors().coerceAtLeast(1))
            put("memory", 8)
            put("touch", 5)
            put("ck", true)
            put("online", true)
            if (metrics != null) {
                put("screen", "${metrics.widthPixels}x${metrics.heightPixels}x${metrics.densityDpi}")
                put("dpr", (metrics.density * 100).roundToInt() / 100.0)
                val widthDp = (metrics.widthPixels / metrics.density).roundToInt()
                val heightDp = (metrics.heightPixels / metrics.density).roundToInt()
                put("vp", "${widthDp}x${heightDp}")
            }
        }
    }

    /** Submits a 1..10 series rating for the signed-in account. */
    fun rateSeries(seriesId: Long, rating: Int): Double? {
        val body = buildJsonObject {
            put("id", seriesId)
            put("rating", rating.coerceIn(1, 10))
        }.toString()
        val raw = authedMutation("POST", "$base/api/series/rate", body)
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val data = root.obj("data") ?: root
        return data.number("rating").takeIf { it > 0.0 }
    }

    // Comments ------------------------------------------------------------------------

    fun comments(
        target: CommentTarget,
        sort: String = "top",
        offset: Int = 0,
        limit: Int = 20,
    ): CommentsPage {
        val safeSort = when (sort) {
            "top", "newest", "oldest" -> sort
            else -> "top"
        }
        val url = "$base/api/${target.apiSegment}/${target.id}/comments?sort=$safeSort&limit=$limit&offset=$offset"
        return parseCommentsPage(get(url))
    }

    fun commentReplies(commentId: Long): List<CommentItem> {
        val raw = get("$base/api/comments/$commentId/replies")
        val root = json.parseToJsonElement(raw)
        val array = when (root) {
            is JsonObject -> root.array("data").orEmpty()
            is JsonArray -> root
            else -> emptyList()
        }
        return array.mapNotNull { (it as? JsonObject)?.let(::parseCommentItem) }
    }

    fun postComment(
        target: CommentTarget,
        content: String,
        parentId: Long? = null,
        gifUrl: String? = null,
        imageUrl: String? = null,
    ): CommentItem {
        val media = buildList {
            gifUrl?.takeIf { it.isNotBlank() }?.let { add(it) }
            imageUrl?.takeIf { it.isNotBlank() && it !in this }?.let { add(it) }
        }
        val body = buildJsonObject {
            put("content", content.trim())
            if (parentId != null && parentId > 0L) put("parent_id", parentId)
            if (media.isNotEmpty()) {
                put("media_urls", JsonArray(media.map { JsonPrimitive(it) }))
            }
            gifUrl?.takeIf { it.isNotBlank() }?.let { put("gif_url", it) }
            imageUrl?.takeIf { it.isNotBlank() }?.let { put("image_url", it) }
        }.toString()
        val raw = authedMutation("POST", "$base/api/${target.apiSegment}/${target.id}/comments", body)
        val root = json.parseToJsonElement(raw).jsonObject
        val obj = root.obj("data") ?: root
        return parseCommentItem(obj)
    }

    /** Uploads a JPEG/PNG/GIF/WebP image for attachment to a comment. Returns the hosted CDN URL. */
    fun uploadCommentImage(bytes: ByteArray, fileName: String, mimeType: String): String {
        val mediaType = mimeType.ifBlank { "image/jpeg" }.toMediaType()
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("image", fileName.ifBlank { "upload.jpg" }, bytes.toRequestBody(mediaType))
            .build()
        val raw = authedRequest("POST", "$base/api/comments/upload-image", form)
        val root = json.parseToJsonElement(raw).jsonObject
        val url = root.obj("data")?.string("url").orEmpty().ifBlank { root.string("url") }
        if (url.isBlank()) throw IOException("Upload succeeded without returning an image URL.")
        return url
    }

    /** Searches Asura's GIF library (empty query returns trending GIFs). */
    fun searchGifs(query: String = "", offset: Int = 0, limit: Int = 24): List<GifItem> {
        val params = buildString {
            append("limit=").append(limit).append("&offset=").append(offset)
            val q = query.trim()
            if (q.isNotBlank()) append("&q=").append(URLEncoder.encode(q, "UTF-8"))
        }
        return parseGifList(get("$base/api/gifs/search?$params"))
    }

    /** Returns the signed-in user's favorited GIFs. */
    fun favoriteGifs(limit: Int = 100): List<GifItem> =
        parseGifList(get("$base/api/gifs/favorites?limit=$limit"))

    /** Adds or removes a GIF from the user's favorites. */
    fun setFavoriteGif(sourceUrl: String, favorite: Boolean) {
        val body = buildJsonObject { put("source_url", sourceUrl) }.toString()
        authedMutation(if (favorite) "POST" else "DELETE", "$base/api/gifs/favorite", body)
    }

    /** Reports a comment to Asura moderators via POST /api/comments/{id}/report. */
    fun reportComment(commentId: Long, reason: String, explanation: String = "") {
        val body = buildJsonObject {
            put("reason", reason)
            if (explanation.isNotBlank()) put("explanation", explanation.trim())
        }.toString()
        authedMutation("POST", "$base/api/comments/$commentId/report", body)
    }

    /** Blocks a user from appearing in comments via POST /api/comments/blocks/{userId}. */
    fun blockCommentUser(userId: Long) {
        authedMutation("POST", "$base/api/comments/blocks/$userId", "{}")
    }

    /** Fetches users who upvoted ("up") or downvoted ("down") a comment. */
    fun commentVoters(commentId: Long, type: String = "up"): List<CommentUser> {
        val safeType = if (type == "down") "down" else "up"
        val raw = get("$base/api/comments/$commentId/voters?type=$safeType")
        val parsed = json.parseToJsonElement(raw)
        val arr = when (parsed) {
            is JsonArray -> parsed
            is JsonObject -> parsed.array("data") ?: parsed.array("voters") ?: emptyList()
            else -> emptyList()
        }
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val u = obj.obj("user") ?: obj
            val username = u.string("username")
            if (username.isBlank()) return@mapNotNull null
            CommentUser(
                id = u.number("id").toLong(),
                username = username,
                avatarUrl = u.string("profile_picture_url").ifBlank { u.string("profile_picture") },
                role = u.string("role"),
                isPremium = u.bool("is_premium"),
            )
        }
    }

    fun editComment(commentId: Long, content: String): CommentItem? {
        val body = buildJsonObject { put("content", content.trim()) }.toString()
        val raw = authedMutation("PUT", "$base/api/comments/$commentId", body)
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return null
        val obj = root.obj("data") ?: root
        return if (obj.number("id").toLong() > 0L) parseCommentItem(obj) else null
    }

    fun deleteComment(commentId: Long) {
        authedMutation("DELETE", "$base/api/comments/$commentId", null)
    }

    /** `vote`: 1 = upvote, -1 = downvote (sending current vote again toggles it off server-side). */
    fun voteComment(commentId: Long, vote: Int) {
        val body = buildJsonObject { put("vote", vote) }.toString()
        authedMutation("POST", "$base/api/comments/$commentId/vote", body)
    }

    // Public Profile & Account Settings -----------------------------------------------

    fun publicProfile(username: String): PublicProfile {
        val enc = URLEncoder.encode(username.trim(), "UTF-8")
        return parsePublicProfile(get("$base/api/users/$enc"))
    }

    fun userComments(username: String, limit: Int = 20, offset: Int = 0): List<UserCommentActivity> {
        val enc = URLEncoder.encode(username.trim(), "UTF-8")
        return parseUserComments(get("$base/api/users/$enc/comments?limit=$limit&offset=$offset"))
    }

    fun checkUsernameAvailable(username: String): Pair<Boolean, String?> {
        val enc = URLEncoder.encode(username.trim(), "UTF-8")
        val raw = get("$base/api/users/check-username?username=$enc")
        val obj = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        val data = obj?.obj("data") ?: obj
        val ok = data?.bool("available") == true
        val reason = data?.string("reason")?.takeIf { it.isNotBlank() }
        return ok to reason
    }

    /** Updates username and/or bio via PUT /api/me/profile (multipart/form-data). */
    fun updateProfile(username: String? = null, description: String? = null): String? {
        val multipart = MultipartBody.Builder().setType(MultipartBody.FORM).apply {
            if (username != null) addFormDataPart("username", username.trim())
            if (description != null) addFormDataPart("description", description)
        }.build()
        val raw = authedRequest("PUT", "$base/api/me/profile", multipart)
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        return (root?.obj("data") ?: root)?.string("username")?.takeIf { it.isNotBlank() }
    }

    fun updateProfileVisibility(section: String, visibility: String) {
        val key = "${section}_visibility"
        val body = buildJsonObject { put(key, visibility) }.toString()
        authedMutation("PATCH", "$base/api/me/profile-visibility", body)
    }

    fun updatePassword(currentPassword: String, newPassword: String) {
        val body = buildJsonObject {
            put("current_password", currentPassword)
            put("new_password", newPassword)
        }.toString()
        authedMutation("PUT", "$base/api/me/password", body)
    }

    fun changeEmail(newEmail: String, password: String) {
        val body = buildJsonObject {
            put("new_email", newEmail.trim().lowercase())
            put("password", password)
        }.toString()
        authedMutation("POST", "$base/api/me/change-email", body)
    }

    fun fetchAccountSettings(username: String, skipTokenBalance: Boolean = false): AccountSettingsState {
        val continueEnabled = runCatching {
            val o = json.parseToJsonElement(get("$base/api/me/continue-reading/setting")).jsonObject
            (o.obj("data") ?: o).bool("enabled")
        }.getOrDefault(true)

        val newSeriesNotif = runCatching {
            val o = json.parseToJsonElement(get("$base/api/me/notification-settings")).jsonObject
            (o.obj("data") ?: o).bool("new_series")
        }.getOrDefault(true)

        var tint = ""
        var tintOptions = emptyList<String>()
        runCatching {
            val o = json.parseToJsonElement(get("$base/api/me/comment-tint")).jsonObject
            val d = o.obj("data") ?: o
            tint = d.string("tint").ifBlank { d.string("selected") }
            tintOptions = d.array("options").orEmpty().mapNotNull { el ->
                when (el) {
                    is JsonPrimitive -> el.content.takeIf { it.isNotBlank() }
                    is JsonObject -> el.string("id").ifBlank { el.string("value") }.takeIf { it.isNotBlank() }
                    else -> null
                }
            }
        }

        var discordLinked = false
        var discordName = ""
        runCatching {
            val o = json.parseToJsonElement(get("$base/api/me/discord-link")).jsonObject
            val d = o.obj("data") ?: o
            discordLinked = d.bool("linked")
            discordName = d.string("discord_username").ifBlank { d.string("username") }
        }

        val blocked = runCatching {
            val o = json.parseToJsonElement(get("$base/api/comments/blocks")).jsonObject
            o.array("data").orEmpty().mapNotNull { el ->
                val u = el as? JsonObject ?: return@mapNotNull null
                BlockedUser(
                    id = u.number("id").toLong().takeIf { it > 0L } ?: u.number("blocked_user_id").toLong(),
                    username = u.string("username").ifBlank { u.string("blocked_username") },
                    avatarUrl = u.string("profile_picture_url").ifBlank { u.string("profile_picture") },
                )
            }
        }.getOrDefault(emptyList())

        val tokens = if (skipTokenBalance) {
            0
        } else {
            runCatching {
                val o = json.parseToJsonElement(get("$base/api/tokens/balance")).jsonObject
                (o.obj("data") ?: o).number("balance").toInt()
            }.getOrDefault(0)
        }

        val shards = runCatching {
            val o = json.parseToJsonElement(get("$base/api/shards/balance")).jsonObject
            (o.obj("data") ?: o).number("balance").toInt()
        }.getOrDefault(0)

        val profile = if (username.isNotBlank()) runCatching { publicProfile(username) }.getOrNull() else null

        return AccountSettingsState(
            continueReadingEnabled = continueEnabled,
            newSeriesNotifications = newSeriesNotif,
            commentTint = tint,
            availableTints = tintOptions,
            discordLinked = discordLinked,
            discordUsername = discordName,
            blockedUsers = blocked,
            tokenBalance = tokens,
            shardBalance = shards,
            commentsVisibility = profile?.commentsVisibility ?: "everyone",
            bookmarksVisibility = profile?.bookmarksVisibility ?: "everyone",
            activityVisibility = profile?.activityVisibility ?: "everyone",
        )
    }

    fun setContinueReadingEnabled(enabled: Boolean) {
        val body = buildJsonObject { put("enabled", enabled) }.toString()
        authedMutation("PATCH", "$base/api/me/continue-reading", body)
    }

    fun setNewSeriesNotifications(enabled: Boolean) {
        val body = buildJsonObject { put("new_series", enabled) }.toString()
        authedMutation("PATCH", "$base/api/me/notification-settings", body)
    }

    fun setCommentTint(tint: String) {
        val body = buildJsonObject { put("tint", tint) }.toString()
        authedMutation("PATCH", "$base/api/me/comment-tint", body)
    }

    fun generateDiscordLinkCode(): String {
        val raw = authedMutation("POST", "$base/api/me/discord-link-code", "{}")
        val o = json.parseToJsonElement(raw).jsonObject
        val d = o.obj("data") ?: o
        return d.string("code")
    }

    fun unlinkDiscord() {
        authedMutation("DELETE", "$base/api/me/discord-link", null)
    }

    fun unblockCommentUser(userId: Long) {
        authedMutation("DELETE", "$base/api/comments/blocks/$userId", null)
    }

    // History -------------------------------------------------------------------------

    fun historyPage(limit: Int = 30, offset: Int = 0): List<HistoryEntry> {
        val raw = get("$base/api/me/history?limit=$limit&offset=$offset")
        return parseHistoryEntries(raw)
    }

    fun deleteHistoryEntry(id: Long) {
        authedMutation("DELETE", "$base/api/me/history/$id", null)
    }

    // Messages & Friends --------------------------------------------------------------

    fun unreadMessageCount(): Int = runCatching {
        val raw = get("$base/api/me/messages/unread")
        val o = json.parseToJsonElement(raw).jsonObject
        val d = o.obj("data") ?: o
        d.number("unread").toInt().takeIf { it > 0 } ?: d.number("count").toInt()
    }.getOrDefault(0)

    fun conversations(): List<ConversationSummary> {
        val raw = get("$base/api/me/conversations")
        return parseConversations(raw)
    }

    fun conversationMessages(conversationId: Long, myUsername: String): List<DirectMessage> {
        val raw = get("$base/api/conversations/$conversationId/messages")
        return parseDirectMessages(raw, myUsername)
    }

    fun markConversationRead(conversationId: Long) {
        runCatching { authedMutation("POST", "$base/api/conversations/$conversationId/read", "{}") }
    }

    fun sendConversationMessage(conversationId: Long, text: String, myUsername: String): DirectMessage {
        val body = buildJsonObject {
            put("body", text.trim())
            put("media_urls", JsonArray(emptyList()))
        }.toString()
        val raw = authedMutation("POST", "$base/api/conversations/$conversationId/messages", body)
        val root = json.parseToJsonElement(raw).jsonObject
        val msg = root.obj("message") ?: root.obj("data") ?: root
        return parseSingleMessage(msg, myUsername)
    }

    fun deleteConversationMessage(conversationId: Long, messageId: Long) {
        authedMutation("DELETE", "$base/api/conversations/$conversationId/messages/$messageId", null)
    }

    fun startDmConversation(username: String): Long {
        val enc = URLEncoder.encode(username.trim(), "UTF-8")
        val raw = authedMutation("POST", "$base/api/me/conversations/dm/$enc", "{}")
        val o = json.parseToJsonElement(raw).jsonObject
        return (o.obj("data") ?: o).number("conversation_id").toLong()
    }

    fun friends(): List<FriendItem> {
        val raw = get("$base/api/me/friends")
        return parseFriends(raw, defaultDirection = "friend")
    }

    fun friendRequests(): List<FriendItem> {
        val raw = get("$base/api/me/friends/requests")
        return parseFriendRequests(raw)
    }

    fun sendFriendRequest(username: String): String {
        val enc = URLEncoder.encode(username.trim().removePrefix("@"), "UTF-8")
        val raw = authedMutation("POST", "$base/api/users/$enc/friend", "{}")
        val o = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
        return (o?.obj("data") ?: o)?.string("status").orEmpty()
    }

    fun respondFriendRequest(friendshipId: Long, accept: Boolean) {
        val action = if (accept) "accept" else "decline"
        authedMutation("POST", "$base/api/me/friends/$friendshipId/$action", "{}")
    }

    fun removeFriend(friendshipId: Long) {
        authedMutation("DELETE", "$base/api/me/friends/$friendshipId", null)
    }

    /** Best-effort fetch of website account notifications (gracefully returns empty if unavailable). */
    fun siteNotifications(limit: Int = 40): List<SiteNotification> = runCatching {
        val raw = get("$base/api/me/notifications?limit=$limit")
        val root = json.parseToJsonElement(raw)
        val arr = when (root) {
            is JsonArray -> root
            is JsonObject -> root.array("notifications")
                ?: root.array("items")
                ?: root.obj("data")?.array("notifications")
                ?: root.obj("data")?.array("items")
                ?: root.array("data")
            else -> null
        }.orEmpty()
        arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val type = o.string("type").ifBlank { o.string("kind") }.lowercase()
            val title = o.string("title").ifBlank {
                when {
                    type.contains("reply") -> "New comment reply"
                    type.contains("like") -> "Someone liked your comment"
                    type.contains("friend") -> "Friend activity"
                    type.contains("chapter") || type.contains("series") -> "New release"
                    else -> "Notification"
                }
            }
            val body = o.string("body").ifBlank { o.string("message").ifBlank { o.string("content") } }
            val slug = o.string("series_slug").ifBlank { o.string("slug") }
            val ch = o.number("chapter_number").takeIf { it > 0.0 }
            val user = o.string("actor_username").ifBlank { o.string("username") }
            val isRead = o.bool("is_read") || o.bool("read") || o.string("read_at").isNotBlank()
            val createdAt = o.string("created_at").takeIf { it.isNotBlank() }
            if (body.isBlank() && title.isBlank()) return@mapNotNull null
            val rawId = o.string("id").ifBlank {
                val n = o.number("id").toLong()
                if (n > 0L) n.toString() else ""
            }
            val id = rawId.ifBlank {
                "${type}|${title}|${body}|${createdAt.orEmpty()}".hashCode().toString()
            }
            SiteNotification(
                id = id,
                kind = type.ifBlank { "site" },
                title = title,
                body = body.ifBlank { title },
                seriesSlug = slug,
                chapterNumber = ch,
                username = user,
                isRead = isRead,
                createdAt = createdAt,
            )
        }.distinctBy { it.id }
    }.getOrDefault(emptyList())

    fun markSiteNotificationRead(id: String) {
        val clean = id.trim()
        if (clean.isBlank()) return
        val ok = runCatching { authedMutation("POST", "$base/api/me/notifications/$clean/read", "{}") }.isSuccess
        if (!ok) {
            runCatching { authedMutation("PATCH", "$base/api/me/notifications/$clean", """{"is_read":true,"read":true}""") }
        }
    }

    fun markAllSiteNotificationsRead() {
        val ok = runCatching { authedMutation("POST", "$base/api/me/notifications/read-all", "{}") }.isSuccess
        if (!ok) {
            val ok2 = runCatching { authedMutation("POST", "$base/api/me/notifications/mark-all-read", "{}") }.isSuccess
            if (!ok2) {
                runCatching { authedMutation("PATCH", "$base/api/me/notifications", """{"is_read":true,"read":true}""") }
            }
        }
    }

    fun deleteSiteNotification(id: String) {
        val clean = id.trim()
        if (clean.isBlank()) return
        runCatching { authedMutation("DELETE", "$base/api/me/notifications/$clean", null) }
    }

    fun clearSiteNotifications() {
        val ok = runCatching { authedMutation("DELETE", "$base/api/me/notifications", null) }.isSuccess
        if (!ok) {
            runCatching { authedMutation("POST", "$base/api/me/notifications/clear", "{}") }
        }
    }

    // For You / Discovery & Site Reports ----------------------------------------------

    fun discoveryRecommendations(): ForYouFeed {
        val raw = runCatching { get("$base/api/me/discovery") }.getOrNull()
            ?: return ForYouFeed(emptyList(), isPersonalizedCloud = false, requiresMythic = true)
        val root = runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
            ?: return ForYouFeed(emptyList(), isPersonalizedCloud = false, requiresMythic = true)
        val data = root.obj("data") ?: root
        val recs = (data.array("recommendations") ?: data.array("items") ?: data.array("series")).orEmpty()
            .mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val target = obj.obj("series") ?: obj
                val parsed = parseSummary(target)
                parsed.takeIf { it.slug.isNotBlank() && it.title.isNotBlank() }
            }
        val locked = data.bool("requires_mythic") || data.bool("locked") || (recs.isEmpty() && root.string("error").contains("mythic", ignoreCase = true))
        return ForYouFeed(
            items = recs,
            isPersonalizedCloud = recs.isNotEmpty(),
            requiresMythic = locked,
        )
    }

    fun submitChapterReport(
        seriesSlug: String,
        chapterNumber: Double,
        category: String,
        details: String,
    ) {
        val pageUrl = "$base/comics/$seriesSlug/chapter/${chapterNumber.chapterKey()}"
        val form = MultipartBody.Builder().setType(MultipartBody.FORM)
            .addFormDataPart("category", category)
            .addFormDataPart("description", details.trim())
            .addFormDataPart("page_url", pageUrl)
            .build()
        authedRequest("POST", "$base/api/reports/site", form)
    }

    // Daily Free Tokens ---------------------------------------------------------------

    /** Returns `(balance, totalEarned)` from GET /api/tokens/balance. */
    fun tokenBalance(): Pair<Int, Int> = parseTokenBalance(get("$base/api/tokens/balance"))

    /** Returns `true` if today's free daily token has already been claimed. */
    fun dailyTokenClaimStatus(): Boolean = parseDailyTokenClaimStatus(get("$base/api/tokens/claim-status"))

    /** Claims today's free daily token via POST /api/tokens/claim. Returns `(claimed, newBalance)`. */
    fun claimDailyToken(): Pair<Boolean, Int?> =
        parseDailyTokenClaimResult(authedMutation("POST", "$base/api/tokens/claim", "{}"))

    /**
     * Spends tokens to permanently unlock an early-access chapter via `POST /api/tokens/spend`
     * with `{"chapter_id": chapterId, "cost": cost}` (website cost is 5 tokens).
     * Returns the optional updated balance if included in the response payload.
     */
    fun spendTokensToUnlock(chapterId: Long, cost: Int = CHAPTER_UNLOCK_TOKEN_COST): Int? {
        if (chapterId <= 0L) throw IOException("Chapter ID is unavailable for token unlock.")
        val body = buildJsonObject {
            put("chapter_id", chapterId)
            put("cost", cost)
        }.toString()
        val raw = authedMutation("POST", "$base/api/tokens/spend", body)
        return parseTokenSpendResult(raw)
    }

    // Plumbing ------------------------------------------------------------------------

    private fun authedMutation(method: String, url: String, jsonBody: String?): String {
        val reqBody = jsonBody?.toRequestBody(JSON_MEDIA)
        return authedRequest(method, url, reqBody)
    }

    /**
     * Returns a non-expired access token, proactively refreshing when the JWT is expired or
     * within 2 minutes of expiry (mirrors website `user.js` so optional-auth endpoints like
     * `/api/series/{slug}/chapters/{n}` never silently fall back to guest mode with HTTP 200).
     */
    private fun activeToken(): String? {
        val current = tokenProvider()?.takeIf { it.isNotBlank() } ?: return null
        if (!isJwtExpiringSoon(current)) return current
        return tokenRefresher()?.takeIf { it.isNotBlank() } ?: current
    }

    private fun authedRequest(method: String, url: String, body: RequestBody?): String {
        val initialToken = activeToken() ?: throw IOException("Sign in to perform this action.")
        var responseText = executeMutation(method, url, body, initialToken)
        if (responseText == null) {
            val refreshed = tokenRefresher() ?: throw IOException("Session expired. Please sign in again.")
            responseText = executeMutation(method, url, body, refreshed)
                ?: throw IOException("Session expired. Please sign in again.")
        }
        return responseText
    }

    /** Returns null strictly on HTTP 401 so caller can refresh and retry once. */
    private fun executeMutation(method: String, url: String, body: RequestBody?, token: String): String? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "application/json")
            .header("Authorization", "Bearer $token")
            .header("Cookie", "access_token=$token")
        when (method) {
            "POST" -> builder.post(body ?: "".toRequestBody(JSON_MEDIA))
            "PUT" -> builder.put(body ?: "".toRequestBody(JSON_MEDIA))
            "PATCH" -> builder.patch(body ?: "".toRequestBody(JSON_MEDIA))
            "DELETE" -> if (body != null) builder.delete(body) else builder.delete()
            else -> builder.method(method, body)
        }
        http.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (response.code == 401) return null
            if (!response.isSuccessful) {
                val errMsg = runCatching {
                    json.parseToJsonElement(text).jsonObject.string("error")
                }.getOrDefault("").ifBlank { "HTTP ${response.code}" }
                throw IOException(errMsg)
            }
            return text
        }
    }

    private fun get(url: String, client: OkHttpClient = http, noStore: Boolean = false): String {
        val initialToken = activeToken()
        val first = executeGet(url, initialToken, client, noStore)
        if (first != null) return first
        // HTTP 401 while signed in -> refresh access token and retry once.
        val refreshed = tokenRefresher()?.takeIf { it.isNotBlank() }
        return executeGet(url, refreshed, client, noStore)
            ?: throw IOException("HTTP 401 for $url")
    }

    private fun executeGet(
        url: String,
        token: String?,
        client: OkHttpClient = http,
        noStore: Boolean = false,
    ): String? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "en-US,en;q=0.9")
        if (noStore) {
            builder.header("Cache-Control", "no-store")
        }

        if (!token.isNullOrBlank()) {
            builder.header("Authorization", "Bearer $token")
            builder.header("Cookie", "access_token=$token")
        }

        client.newCall(builder.build()).execute().use { response ->
            if (response.code == 401 && !token.isNullOrBlank()) return null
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

        fun parseCommentsPage(rawJson: String): CommentsPage {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val items = root.array("data").orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseCommentItem) }
            val meta = root.obj("meta")
            val total = meta?.number("total")?.toInt() ?: items.size
            val hasMore = meta?.bool("has_more") ?: false
            return CommentsPage(items = items, total = total, hasMore = hasMore)
        }

        fun parseCommentItem(obj: JsonObject): CommentItem {
            val userObj = obj.obj("user") ?: JsonObject(emptyMap())
            val user = CommentUser(
                id = userObj.number("id").toLong(),
                username = userObj.string("username").ifBlank { "Reader" },
                avatarUrl = userObj.string("profile_picture_url").ifBlank { userObj.string("profile_picture") },
                role = userObj.string("role"),
                isPremium = userObj.bool("is_premium"),
            )
            val vote = (obj["user_vote"] as? JsonPrimitive)?.intOrNull?.takeIf { it == 1 || it == -1 }
            val replies = obj.array("replies").orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseCommentItem) }
            val mediaUrls = LinkedHashSet<String>()
            obj.array("media_urls").orEmpty().forEach { el ->
                val url = when (el) {
                    is JsonPrimitive -> el.content.trim()
                    is JsonObject -> el.string("url").trim()
                    else -> ""
                }
                if (url.startsWith("http")) mediaUrls.add(url)
            }
            obj.string("gif_url").trim().takeIf { it.startsWith("http") }?.let { mediaUrls.add(it) }
            obj.string("image_url").trim().takeIf { it.startsWith("http") }?.let { mediaUrls.add(it) }
            return CommentItem(
                id = obj.number("id").toLong(),
                content = obj.string("content"),
                createdAt = obj.string("created_at").takeIf { it.isNotBlank() },
                isEdited = obj.bool("is_edited"),
                isPinned = obj.bool("is_pinned"),
                upvotes = obj.number("upvotes").toInt(),
                downvotes = obj.number("downvotes").toInt(),
                userVote = vote,
                replyCount = maxOf(obj.number("reply_count").toInt(), replies.size),
                user = user,
                replies = replies,
                mediaUrls = mediaUrls.toList(),
            )
        }

        fun parseGifList(rawJson: String): List<GifItem> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val data = root.obj("data") ?: root
            val arr = data.array("results") ?: data.array("favorites") ?: root.array("data") ?: emptyList()
            return arr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val url = o.string("url").ifBlank { o.string("source_url") }
                if (url.isBlank()) return@mapNotNull null
                GifItem(
                    id = o.number("id").toLong(),
                    url = url,
                    thumbnailUrl = o.string("thumbnail_url").ifBlank { url },
                    title = o.string("title"),
                )
            }
        }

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
            val roleLower = role.lowercase()
            val premium = user.bool("has_active_subscription") ||
                roleLower in setOf("premium", "mythic", "staff", "moderator", "uploader", "admin")
            val flags = user.obj("flags")
            val hasVerifiedAt = user.string("email_verified_at").isNotBlank()
            val emailVerified = when {
                flags != null && "email_verified" in flags -> flags.bool("email_verified")
                "email_verified_at" in user -> hasVerifiedAt
                else -> true
            } || roleLower in setOf("basic", "premium", "mythic", "staff", "moderator", "uploader", "admin")
            val tokenDisabled = user.bool("token_features_disabled")
            return AccountSession(
                accessToken = accessToken,
                refreshToken = refreshToken,
                userId = user.number("id").toLong(),
                username = user.string("username").ifBlank { user.string("email").substringBefore('@') },
                email = user.string("email"),
                avatarUrl = user.string("profile_picture_url").ifBlank { user.string("profile_picture") },
                role = role,
                hasPremium = premium,
                tokenFeaturesDisabled = tokenDisabled,
                emailVerified = emailVerified,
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
            val ratingBySlug = buildMap {
                (hero + trending + popularWeekly + listOfNotNull(editorsPick)).forEach { item ->
                    if (item.rating > 0.0 && item.slug.isNotBlank()) {
                        put(item.slug, item.rating)
                    }
                }
            }
            val latestUpdates = parseLatestUpdates(latestProps, ratingBySlug)

            return HomeFeed(
                hero = hero,
                trending = trending,
                popularWeekly = popularWeekly,
                editorsPick = editorsPick,
                latestUpdates = latestUpdates,
            )
        }

        private fun parseLatestUpdates(
            props: JsonObject?,
            ratingBySlug: Map<String, Double> = emptyMap(),
        ): List<LatestSeriesUpdate> {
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
                val directRating = first.number("comic_rating").takeIf { it > 0.0 }
                    ?: first.number("rating").takeIf { it > 0.0 }
                    ?: ratingBySlug[slug]
                    ?: 0.0
                LatestSeriesUpdate(
                    slug = slug,
                    title = first.string("comic_name").ifBlank { slug },
                    cover = first.string("comic_cover"),
                    type = first.string("type").ifBlank { "manhwa" },
                    isPinned = first.bool("is_pinned"),
                    chapters = chapters,
                    rating = directRating,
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

        fun parsePublicProfile(rawJson: String): PublicProfile {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val d = root.obj("data") ?: root
            val guild = d.obj("guild")
            val achievements = d.array("achievements").orEmpty().mapNotNull {
                (it as? JsonPrimitive)?.content?.takeIf { s -> s.isNotBlank() }
            }
            val bookmarks = d.array("bookmarks").orEmpty().mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val s = parseSummary(obj.obj("series") ?: obj)
                s.takeIf { it.slug.isNotBlank() }
            }
            return PublicProfile(
                id = d.number("id").toLong(),
                username = d.string("username"),
                avatarUrl = d.string("profile_picture_url").ifBlank { d.string("profile_picture") },
                bannerUrl = d.string("banner_url"),
                description = d.string("description"),
                role = d.string("role"),
                hasPremium = d.bool("has_premium"),
                chaptersRead = d.number("chapters_read").toInt(),
                karma = d.number("karma").toInt(),
                seasonKarma = d.number("season_karma").toInt(),
                commentCount = d.number("comment_count").toInt(),
                totalBookmarks = d.number("total_bookmarks").toInt(),
                createdAt = d.string("created_at").takeIf { it.isNotBlank() },
                achievements = achievements,
                guildName = guild?.string("name")?.takeIf { it.isNotBlank() },
                guildColor = guild?.string("color")?.takeIf { it.isNotBlank() },
                commentsVisibility = d.string("comments_visibility").ifBlank { "everyone" },
                bookmarksVisibility = d.string("bookmarks_visibility").ifBlank { "everyone" },
                activityVisibility = d.string("activity_visibility").ifBlank { "everyone" },
                canSeeBookmarks = d.bool("can_see_bookmarks"),
                canSeeComments = d.bool("can_see_comments"),
                isOwnProfile = d.bool("is_own_profile"),
                bookmarks = bookmarks,
            )
        }

        fun parseUserComments(rawJson: String): List<UserCommentActivity> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val dataObj = root.obj("data")
            val list = dataObj?.array("comments") ?: root.array("data") ?: root.array("comments") ?: emptyList()
            return list.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                UserCommentActivity(
                    id = obj.number("id").toLong(),
                    body = obj.string("body").ifBlank { obj.string("content") },
                    createdAt = obj.string("created_at").takeIf { it.isNotBlank() },
                    upvotes = obj.number("upvotes").toInt(),
                    downvotes = obj.number("downvotes").toInt(),
                    replyCount = obj.number("reply_count").toInt(),
                    seriesSlug = obj.string("series_slug"),
                    seriesTitle = obj.string("series_title"),
                    seriesCover = obj.string("series_cover"),
                    chapterNumber = obj.string("chapter_number").takeIf { it.isNotBlank() },
                )
            }
        }

        fun parseHistoryEntries(rawJson: String): List<HistoryEntry> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val list = root.array("data").orEmpty()
            return list.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                if (obj.string("content_type").equals("novel", ignoreCase = true)) return@mapNotNull null
                val seriesObj = obj.obj("series")
                val rawSlug = seriesObj?.string("slug").orEmpty().ifBlank { obj.string("series_slug") }.ifBlank { obj.string("slug") }
                val publicUrl = seriesObj?.string("public_url").orEmpty().ifBlank { obj.string("public_url") }
                val slug = publicUrl.substringAfterLast('/').ifBlank { rawSlug }
                val title = seriesObj?.string("title").orEmpty().ifBlank { obj.string("series_title") }.ifBlank { obj.string("title") }.ifBlank { slug }
                val cover = seriesObj?.string("cover").orEmpty()
                    .ifBlank { seriesObj?.string("cover_url").orEmpty() }
                    .ifBlank { obj.string("series_cover") }
                    .ifBlank { obj.string("cover") }
                val chapNum = obj.number("chapter_number").takeIf { it > 0.0 }
                    ?: obj.obj("chapter")?.number("number")?.takeIf { it > 0.0 }
                    ?: obj.number("last_chapter_number")
                HistoryEntry(
                    id = obj.number("id").toLong(),
                    seriesId = seriesObj?.number("id")?.toLong()?.takeIf { it > 0L } ?: obj.number("series_id").toLong(),
                    slug = slug,
                    title = title,
                    cover = cover,
                    chapterNumber = chapNum,
                    chapterTitle = obj.string("chapter_title").takeIf { it.isNotBlank() },
                    readAt = obj.string("updated_at").ifBlank { obj.string("read_at") }.ifBlank { obj.string("created_at") }.takeIf { it.isNotBlank() },
                    fromCloud = true,
                )
            }
        }

        fun parseConversations(rawJson: String): List<ConversationSummary> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val arr = root.array("conversations") ?: root.obj("data")?.array("conversations") ?: root.array("data") ?: emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val other = obj.obj("other") ?: obj.obj("other_user")
                val otherName = other?.string("username").orEmpty().ifBlank { obj.string("title") }
                ConversationSummary(
                    id = obj.number("id").toLong(),
                    title = obj.string("title").ifBlank { otherName },
                    otherUsername = otherName,
                    otherAvatar = other?.string("profile_picture_url").orEmpty()
                        .ifBlank { other?.string("profile_picture").orEmpty() }
                        .ifBlank { obj.string("avatar_url") },
                    lastMessage = obj.string("last_message").ifBlank { obj.obj("last_message")?.string("body").orEmpty() },
                    lastMessageAt = obj.string("last_message_at").ifBlank { obj.string("updated_at") }.takeIf { it.isNotBlank() },
                    unread = obj.number("unread").toInt(),
                )
            }
        }

        fun parseDirectMessages(rawJson: String, myUsername: String): List<DirectMessage> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val arr = root.array("messages") ?: root.obj("data")?.array("messages") ?: root.array("data") ?: emptyList()
            return arr.mapNotNull { (it as? JsonObject)?.let { o -> parseSingleMessage(o, myUsername) } }
                .reversed()
        }

        fun parseSingleMessage(obj: JsonObject, myUsername: String): DirectMessage {
            val sender = obj.obj("sender") ?: obj.obj("user")
            val username = sender?.string("username").orEmpty().ifBlank { obj.string("sender_username") }
            val mine = obj.bool("mine") || (myUsername.isNotBlank() && username.equals(myUsername, ignoreCase = true))
            return DirectMessage(
                id = obj.number("id").toLong(),
                senderUsername = username.ifBlank { "Reader" },
                senderAvatar = sender?.string("profile_picture_url").orEmpty().ifBlank { sender?.string("profile_picture").orEmpty() },
                body = obj.string("body").ifBlank { obj.string("content") },
                createdAt = obj.string("created_at").takeIf { it.isNotBlank() },
                mine = mine,
            )
        }

        fun parseFriends(rawJson: String, defaultDirection: String): List<FriendItem> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val arr = root.array("friends") ?: root.obj("data")?.array("friends") ?: root.array("data") ?: emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val u = obj.obj("user") ?: obj
                FriendItem(
                    friendshipId = obj.number("friendship_id").toLong().takeIf { it > 0L } ?: obj.number("id").toLong(),
                    username = u.string("username"),
                    avatarUrl = u.string("profile_picture_url").ifBlank { u.string("profile_picture") },
                    role = u.string("role"),
                    direction = defaultDirection,
                )
            }
        }

        fun parseFriendRequests(rawJson: String): List<FriendItem> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val arr = root.array("requests") ?: root.obj("data")?.array("requests") ?: root.array("data") ?: emptyList()
            return arr.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                val u = obj.obj("user") ?: obj.obj("sender") ?: obj
                val dir = obj.string("direction").ifBlank {
                    if (obj.bool("outgoing") || obj.bool("is_outgoing")) "sent" else "incoming"
                }
                FriendItem(
                    friendshipId = obj.number("friendship_id").toLong().takeIf { it > 0L } ?: obj.number("id").toLong(),
                    username = u.string("username"),
                    avatarUrl = u.string("profile_picture_url").ifBlank { u.string("profile_picture") },
                    role = u.string("role"),
                    direction = dir,
                )
            }
        }

        fun parseTokenBalance(rawJson: String): Pair<Int, Int> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val d = root.obj("data") ?: root
            return d.number("balance").toInt() to d.number("total_earned").toInt()
        }

        fun parseDailyTokenClaimStatus(rawJson: String): Boolean {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val d = root.obj("data") ?: root
            return d.bool("claimed_today")
        }

        const val CHAPTER_UNLOCK_TOKEN_COST = 5
        const val JWT_REFRESH_BUFFER_MS = 120_000L

        /**
         * Decodes the `exp` claim from a JWT access token and returns true when it is already
         * expired or within [bufferMs] (default 2 minutes, matching website `user.js`) of expiring.
         */
        fun isJwtExpiringSoon(
            jwt: String?,
            bufferMs: Long = JWT_REFRESH_BUFFER_MS,
            nowMs: Long = System.currentTimeMillis(),
        ): Boolean {
            if (jwt.isNullOrBlank()) return false
            val parts = jwt.split('.')
            if (parts.size < 2) return false
            return runCatching {
                val decoded = Base64.getUrlDecoder().decode(parts[1]).toString(Charsets.UTF_8)
                val expSec = (companionJson.parseToJsonElement(decoded).jsonObject["exp"] as? JsonPrimitive)
                    ?.longOrNull ?: return false
                expSec * 1_000L <= nowMs + bufferMs
            }.getOrDefault(false)
        }

        fun parseDailyTokenClaimResult(rawJson: String): Pair<Boolean, Int?> {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val d = root.obj("data") ?: root
            val claimed = d.bool("claimed") || d.bool("claimed_today") || root.string("error").isBlank()
            val newBal = (d["new_balance"] as? JsonPrimitive)?.intOrNull
                ?: (d["balance"] as? JsonPrimitive)?.intOrNull
            return claimed to newBal
        }

        fun parseTokenSpendResult(rawJson: String): Int? {
            if (rawJson.isBlank()) return null
            val root = runCatching { companionJson.parseToJsonElement(rawJson).jsonObject }.getOrNull() ?: return null
            val err = root.string("error")
            if (err.isNotBlank()) throw IOException(err)
            val d = root.obj("data") ?: root
            return (d["new_balance"] as? JsonPrimitive)?.intOrNull
                ?: (d["balance"] as? JsonPrimitive)?.intOrNull
        }

        /** Parses `GET /api/series/{slug}/chapters/{number}` JSON payload (used by website LockedChapter.js). */
        fun parseChapterAccessJson(rawJson: String, fallbackNumber: Double = 0.0): ChapterDetail {
            val root = companionJson.parseToJsonElement(rawJson).jsonObject
            val data = root.obj("data") ?: root
            val isLocked = data.bool("is_locked") || data.bool("isLocked")
            val ch = data.obj("chapter")
            val pages = ch?.array("pages").orEmpty().mapNotNull { el ->
                val p = el as? JsonObject ?: return@mapNotNull null
                val url = p.string("url").ifBlank { p.string("image_url") }
                if (url.isBlank()) {
                    null
                } else {
                    PageRef(
                        url = url,
                        width = p.number("width").toInt(),
                        height = p.number("height").toInt(),
                    )
                }
            }
            val chapterList = (data.array("chapter_list") ?: data.array("chapterList")).orEmpty()
                .mapNotNull { (it as? JsonObject)?.let(::parseChapterRef) }
                .sortedByDescending { it.number }
            val chNum = ch?.number("number")?.takeIf { it > 0.0 } ?: fallbackNumber
            val chId = ch?.number("id")?.toLong() ?: data.number("chapter_id").toLong()
            val chTitle = ch?.string("title")?.takeIf { it.isNotBlank() }
            val unlockTime = data.string("unlock_time").ifBlank {
                ch?.string("early_access_until").orEmpty()
            }.takeIf { it.isNotBlank() }
            return ChapterDetail(
                id = chId,
                number = chNum,
                pages = pages,
                chapters = chapterList,
                locked = isLocked,
                chapterTitle = chTitle,
                unlockTime = unlockTime,
            )
        }
    }
}
