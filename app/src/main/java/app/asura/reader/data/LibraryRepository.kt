package app.asura.reader.data

import android.content.Context
import app.asura.reader.data.local.AccountPrefs
import app.asura.reader.data.local.AccountSession
import app.asura.reader.data.local.ActiveDownload
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.DownloadedSeries
import app.asura.reader.data.local.LibraryItem
import app.asura.reader.data.local.LibraryStore
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.remote.AsuraClient
import app.asura.reader.data.remote.BrowseFilter
import app.asura.reader.data.remote.BrowsePage
import app.asura.reader.data.remote.GenreRef
import app.asura.reader.data.remote.HomeFeed
import app.asura.reader.data.remote.PageCodec
import app.asura.reader.data.remote.SeriesDetail
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.pageFileName
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** A page the reader can show: either a local file or a remote URL. */
data class ReaderPage(
    val file: File?,
    val url: String?,
    val width: Int,
    val height: Int,
)

data class ReaderContent(
    val pages: List<ReaderPage>,
    val chapters: List<ChapterRow>,
    val offline: Boolean,
    val recommended: List<SeriesSummary> = emptyList(),
)

data class SyncSummary(
    val bookmarksImported: Int,
    val historyUpdated: Int,
)

class LibraryRepository(
    private val api: AsuraClient,
    private val store: LibraryStore,
    private val accountPrefs: AccountPrefs,
    private val context: Context,
) {

    val changes = store.changes

    // Observation --------------------------------------------------------------------

    fun library(): Flow<List<LibraryItem>> =
        changes.map { store.libraryItems() }.flowOn(Dispatchers.IO)

    fun recentReading(): Flow<List<LibraryItem>> =
        changes.map { store.recentReading() }.flowOn(Dispatchers.IO)

    fun readChaptersBySlug(): Flow<Map<String, Set<Double>>> =
        changes.map { store.readChapterKeysBySlug() }.flowOn(Dispatchers.IO)

    fun series(id: Long): Flow<SeriesRow?> =
        changes.map { store.series(id) }.flowOn(Dispatchers.IO)

    fun chapters(id: Long): Flow<List<ChapterRow>> =
        changes.map { store.chapters(id) }.flowOn(Dispatchers.IO)

    fun activeDownloads(): Flow<List<ActiveDownload>> =
        changes.map { store.activeDownloads() }.flowOn(Dispatchers.IO)

    fun downloadedSeries(): Flow<List<DownloadedSeries>> =
        changes.map { store.downloadedSeries() }.flowOn(Dispatchers.IO)

    // Network -------------------------------------------------------------------------

    suspend fun home(): HomeFeed = withContext(Dispatchers.IO) { api.home() }

    suspend fun trending(period: String, limit: Int = 10): List<SeriesSummary> =
        withContext(Dispatchers.IO) { api.trending(period, limit) }

    suspend fun genres(): List<GenreRef> = withContext(Dispatchers.IO) { api.genres() }

    suspend fun browse(offset: Int, limit: Int, filter: BrowseFilter): BrowsePage =
        withContext(Dispatchers.IO) { api.browse(offset, limit, filter) }

    suspend fun browse(offset: Int, limit: Int, sort: String? = null): BrowsePage =
        withContext(Dispatchers.IO) { api.browse(offset, limit, sort) }

    suspend fun search(query: String): List<SeriesSummary> =
        withContext(Dispatchers.IO) { api.search(query) }

    /**
     * Fetches a series page and writes it to the library. Every series the app shows is
     * stored, so the reader and the download queue only ever need a local id.
     */
    suspend fun fetchAndStore(slug: String, follow: Boolean = false): SeriesDetail =
        withContext(Dispatchers.IO) {
            val detail = api.series(slug)
            store.upsertSeries(detail, followed = follow)
            detail
        }

    /** Returns the local series id if already cached, otherwise fetches and stores it. */
    suspend fun ensureSeriesId(slug: String): Long = withContext(Dispatchers.IO) {
        store.seriesBySlug(slug)?.id ?: fetchAndStore(slug).id
    }

    suspend fun refresh(id: Long) = withContext(Dispatchers.IO) {
        val row = store.series(id) ?: return@withContext
        val detail = api.series(row.slug)
        store.upsertSeries(detail, followed = row.followed)
    }

    /** Refreshes every followed series sequentially, returning how many succeeded. */
    suspend fun refreshFollowed(): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val followed = store.followed()
        var ok = 0
        for (row in followed) {
            if (runCatching {
                    val detail = api.series(row.slug)
                    store.upsertSeries(detail, followed = true)
                }.isSuccess
            ) {
                ok++
            }
        }
        ok to followed.size
    }

    suspend fun follow(id: Long) = withContext(Dispatchers.IO) {
        store.setFollowed(id, true)
        if (accountPrefs.current != null) runCatching { api.addBookmark(id) }
    }

    suspend fun unfollow(id: Long) = withContext(Dispatchers.IO) {
        store.setFollowed(id, false)
        if (accountPrefs.current != null) runCatching { api.removeBookmark(id) }
    }

    suspend fun setAutoDownload(id: Long, enabled: Boolean) = withContext(Dispatchers.IO) {
        store.setAutoDownload(id, enabled)
    }

    // Account & Cloud Sync ------------------------------------------------------------

    /** Verifies a pasted refresh_token (or access_token), stores the session, and syncs library. */
    suspend fun signInWithToken(rawToken: String): AccountSession = withContext(Dispatchers.IO) {
        val trimmed = rawToken.trim().removePrefix("Bearer ").trim()
        require(trimmed.isNotBlank()) { "Please paste a valid token." }
        val session = runCatching { api.refreshSession(trimmed) }
            .recoverCatching { api.fetchProfile(accessToken = trimmed) }
            .getOrThrow()
        accountPrefs.save(session)
        runCatching { syncAccountInternal() }
        accountPrefs.current ?: session
    }

    /** Completes sign-in after the interactive Asura login screen yields browser tokens. */
    suspend fun signInFromBrowser(accessToken: String, refreshToken: String): AccountSession =
        withContext(Dispatchers.IO) {
            val session = when {
                refreshToken.isNotBlank() -> runCatching { api.refreshSession(refreshToken) }
                    .recoverCatching { api.fetchProfile(accessToken, refreshToken) }
                    .getOrThrow()
                accessToken.isNotBlank() -> api.fetchProfile(accessToken)
                else -> error("No session tokens were returned.")
            }
            accountPrefs.save(session)
            runCatching { syncAccountInternal() }
            accountPrefs.current ?: session
        }

    suspend fun syncAccount(): SyncSummary = withContext(Dispatchers.IO) {
        syncAccountInternal()
    }

    private suspend fun syncAccountInternal(): SyncSummary {
        val current = accountPrefs.current ?: error("Not signed in")
        val refreshed = if (current.refreshToken.isNotBlank()) {
            runCatching { api.refreshSession(current.refreshToken) }.getOrDefault(current)
        } else {
            current
        }
        accountPrefs.save(refreshed)

        var imported = 0
        val cloudBookmarks = runCatching { api.bookmarks(limit = 100) }.getOrDefault(emptyList())
        for (summary in cloudBookmarks) {
            val local = store.series(summary.id) ?: store.seriesBySlug(summary.slug)
            if (local == null) {
                if (runCatching { fetchAndStore(summary.slug, follow = true) }.isSuccess) imported++
            } else if (!local.followed) {
                store.setFollowed(local.id, true)
                imported++
            }
        }

        var historyUpdated = 0
        val cloudRead = runCatching { api.readChapters() }.getOrDefault(emptyMap())
        for ((key, maxChapter) in cloudRead) {
            val local = key.toLongOrNull()?.let { store.series(it) }
                ?: store.seriesBySlug(key)
                ?: store.seriesBySlug("$key-a2cee785")
                ?: continue
            store.markChaptersReadUpTo(local.id, maxChapter)
            historyUpdated++
        }

        accountPrefs.markSynced()
        return SyncSummary(bookmarksImported = imported, historyUpdated = historyUpdated)
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val refresh = accountPrefs.current?.refreshToken
        api.logout(refresh)
        accountPrefs.clear()
    }

    suspend fun markChapterRead(seriesId: Long, number: Double, read: Boolean = true) =
        withContext(Dispatchers.IO) { store.markChapterRead(seriesId, number, read) }

    suspend fun markChaptersReadUpTo(seriesId: Long, number: Double) =
        withContext(Dispatchers.IO) { store.markChaptersReadUpTo(seriesId, number) }

    // Reader --------------------------------------------------------------------------

    /**
     * Reads a chapter. Downloaded chapters come back as local files; otherwise the page
     * URLs are returned and the caller caches them through [cachePages] before rendering.
     */
    suspend fun reader(seriesId: Long, number: Double): ReaderContent =
        withContext(Dispatchers.IO) {
            val row = store.series(seriesId)
            val chapter = store.chapter(seriesId, number)
            val chapters = store.chapters(seriesId)

            val localDir = chapter?.localDir
            if (chapter?.pagesJson != null && localDir != null) {
                val stored = PageCodec.decode(chapter.pagesJson)
                val pages = stored.mapIndexed { index, page ->
                    ReaderPage(
                        file = File(localDir, pageFileName(index)),
                        url = null,
                        width = page.width,
                        height = page.height,
                    )
                }
                if (pages.isNotEmpty() && pages.all { it.file?.exists() == true }) {
                    return@withContext ReaderContent(pages, chapters, offline = true)
                }
            }

            val slug = row?.slug ?: error("Series $seriesId is not in the library")
            val detail = api.chapter(slug, number)
            if (detail.locked) error("This chapter is still locked behind early access.")
            if (detail.pages.isEmpty()) error("This chapter has no pages.")

            ReaderContent(
                pages = detail.pages.map { page ->
                    ReaderPage(
                        file = null,
                        url = page.url,
                        width = page.width,
                        height = page.height,
                    )
                },
                chapters = chapters,
                offline = false,
                recommended = detail.recommended,
            )
        }

    /**
     * Pulls an online chapter into the cache so the reader can slice it into tiles. Files
     * are reused between reads, so flicking back to a chapter is instant.
     */
    suspend fun cachePages(
        seriesId: Long,
        number: Double,
        pages: List<ReaderPage>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): List<File> = withContext(Dispatchers.IO) {
        val directory = File(context.cacheDir, "online/$seriesId/${number.chapterKey()}")
        if (!directory.exists() && !directory.mkdirs()) {
            error("Could not create the offline cache")
        }

        pages.mapIndexed { index, page ->
            val target = File(directory, pageFileName(index))
            if (!target.exists() || target.length() == 0L) {
                val url = page.url ?: error("Page ${index + 1} has no source")
                api.downloadImage(url, target)
            }
            onProgress(index + 1, pages.size)
            target
        }
    }

    /**
     * Silently warms the online cache for the next chapter so tapping "Next Chapter" opens
     * almost immediately. Swallows failures because preloading is strictly best-effort.
     */
    suspend fun preloadChapter(seriesId: Long, number: Double) = withContext(Dispatchers.IO) {
        runCatching {
            val chapter = store.chapter(seriesId, number)
            if (chapter?.downloaded == true || chapter?.isPremium == true) return@runCatching
            val slug = store.series(seriesId)?.slug ?: return@runCatching
            val detail = api.chapter(slug, number)
            if (detail.locked || detail.pages.isEmpty()) return@runCatching
            val directory = File(context.cacheDir, "online/$seriesId/${number.chapterKey()}")
            directory.mkdirs()
            detail.pages.forEachIndexed { index, page ->
                val target = File(directory, pageFileName(index))
                if (!target.exists() || target.length() == 0L) {
                    api.downloadImage(page.url, target)
                }
            }
        }
    }

    // Downloads & Storage -------------------------------------------------------------

    fun seriesStorageBytes(seriesId: Long): Long = directoryBytes(downloadsDir(seriesId))

    fun onlineCacheBytes(): Long = directoryBytes(File(context.cacheDir, "online"))

    suspend fun clearOnlineCache() = withContext(Dispatchers.IO) {
        runCatching { File(context.cacheDir, "online").deleteRecursively() }
    }

    private fun directoryBytes(dir: File): Long {
        if (!dir.exists()) return 0L
        var total = 0L
        dir.walkTopDown().forEach { file ->
            if (file.isFile) total += file.length()
        }
        return total
    }

    suspend fun deleteDownload(seriesId: Long, number: Double) = withContext(Dispatchers.IO) {
        val chapter = store.chapter(seriesId, number)
        chapter?.localDir?.let { runCatching { File(it).deleteRecursively() } }
        store.clearChapter(seriesId, number)
    }

    suspend fun deleteAllDownloads(seriesId: Long) = withContext(Dispatchers.IO) {
        store.downloadedChapters(seriesId).forEach { chapter ->
            chapter.localDir?.let { runCatching { File(it).deleteRecursively() } }
            store.clearChapter(seriesId, chapter.number)
        }
        runCatching { downloadsDir(seriesId).deleteRecursively() }
    }

    fun downloadsDir(seriesId: Long): File = File(context.filesDir, "chapters/$seriesId")

    fun chapterDir(seriesId: Long, number: Double): File =
        File(downloadsDir(seriesId), number.chapterKey())
}
