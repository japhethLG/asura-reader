package app.asura.reader.data

import android.content.Context
import app.asura.reader.data.local.ActiveDownload
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.DownloadedSeries
import app.asura.reader.data.local.LibraryItem
import app.asura.reader.data.local.LibraryStore
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.remote.AsuraClient
import app.asura.reader.data.remote.BrowsePage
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
)

class LibraryRepository(
    private val api: AsuraClient,
    private val store: LibraryStore,
    private val context: Context,
) {

    val changes = store.changes

    // Observation --------------------------------------------------------------------

    fun library(): Flow<List<LibraryItem>> =
        changes.map { store.libraryItems() }.flowOn(Dispatchers.IO)

    fun series(id: Long): Flow<SeriesRow?> =
        changes.map { store.series(id) }.flowOn(Dispatchers.IO)

    fun chapters(id: Long): Flow<List<ChapterRow>> =
        changes.map { store.chapters(id) }.flowOn(Dispatchers.IO)

    fun activeDownloads(): Flow<List<ActiveDownload>> =
        changes.map { store.activeDownloads() }.flowOn(Dispatchers.IO)

    fun downloadedSeries(): Flow<List<DownloadedSeries>> =
        changes.map { store.downloadedSeries() }.flowOn(Dispatchers.IO)

    // Network -------------------------------------------------------------------------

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

    suspend fun refresh(id: Long) = withContext(Dispatchers.IO) {
        val row = store.series(id) ?: return@withContext
        val detail = api.series(row.slug)
        store.upsertSeries(detail, followed = row.followed)
    }

    suspend fun follow(id: Long) = withContext(Dispatchers.IO) { store.setFollowed(id, true) }

    suspend fun unfollow(id: Long) = withContext(Dispatchers.IO) { store.setFollowed(id, false) }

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

    // Downloads -----------------------------------------------------------------------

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
