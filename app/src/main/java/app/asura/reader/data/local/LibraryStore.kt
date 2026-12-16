package app.asura.reader.data.local

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import app.asura.reader.data.remote.SeriesDetail
import kotlinx.coroutines.flow.MutableStateFlow

object ChapterState {
    const val NONE = 0
    const val QUEUED = 1
    const val DOWNLOADING = 2
    const val DOWNLOADED = 3
    const val FAILED = 4
}

data class SeriesRow(
    val id: Long,
    val slug: String,
    val title: String,
    val cover: String,
    val description: String,
    val status: String,
    val type: String,
    val author: String,
    val artist: String,
    val genres: List<String>,
    val rating: Double,
    val chapterCount: Int,
    val followed: Boolean,
    val addedAt: Long,
    val refreshedAt: Long,
    val altTitles: String = "",
    val popularityRank: Int = 0,
    val bookmarkCount: Long = 0L,
    val banner: String = "",
    val autoDownload: Boolean = false,
)

data class ChapterRow(
    val seriesId: Long,
    val number: Double,
    val chapterId: Long,
    val title: String?,
    val publishedAt: String?,
    val pageCount: Int,
    val isPremium: Boolean,
    val state: Int,
    val progress: Int,
    val localDir: String?,
    val pagesJson: String?,
    val downloadedAt: Long?,
    val earlyAccessUntil: String? = null,
    val isRead: Boolean = false,
    val readAt: Long? = null,
) {
    val downloaded: Boolean get() = state == ChapterState.DOWNLOADED
}

data class LibraryItem(
    val series: SeriesRow,
    val downloadedChapters: Int,
    val readChapter: Double?,
    val readPage: Int,
    val unreadChapters: Int = 0,
    val lastReadAt: Long = 0L,
)

data class ActiveDownload(
    val seriesId: Long,
    val seriesTitle: String,
    val cover: String,
    val number: Double,
    val state: Int,
    val progress: Int,
    val pageCount: Int,
)

data class DownloadedSeries(
    val seriesId: Long,
    val title: String,
    val cover: String,
    val chapters: Int,
    val pages: Int,
)

/**
 * Thin SQLite layer. Every mutation bumps [changes], which is what the UI collects to
 * re-read; download workers run in the same process, so a single StateFlow is enough.
 */
class LibraryStore(context: Context) {

    private val helper = LibraryDb(context)

    val changes = MutableStateFlow(0L)

    private val read: SQLiteDatabase get() = helper.readableDatabase
    private val write: SQLiteDatabase get() = helper.writableDatabase

    private fun bump() {
        changes.value = changes.value + 1
    }

    // Series ---------------------------------------------------------------------------

    fun series(id: Long): SeriesRow? {
        read.query("series", null, "id = ?", arrayOf(id.toString()), null, null, null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toSeries() else null
        }
    }

    fun seriesBySlug(slug: String): SeriesRow? {
        read.query("series", null, "slug = ?", arrayOf(slug), null, null, null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toSeries() else null
        }
    }

    fun followed(): List<SeriesRow> {
        read.query("series", null, "followed = 1", null, null, null, "title COLLATE NOCASE")
            .use { cursor ->
                val rows = ArrayList<SeriesRow>(cursor.count)
                while (cursor.moveToNext()) rows += cursor.toSeries()
                return rows
            }
    }

    /**
     * Inserts or updates a series and its chapter list. Existing download state, page
     * caches and read progress are preserved.
     */
    fun upsertSeries(detail: SeriesDetail, followed: Boolean) {
        val existing = series(detail.id)
        val now = System.currentTimeMillis()

        val seriesValues = ContentValues().apply {
            put("id", detail.id)
            put("slug", detail.slug)
            put("title", detail.title)
            put("cover", detail.cover)
            put("description", detail.description)
            put("status", detail.status)
            put("type", detail.type)
            put("author", detail.author)
            put("artist", detail.artist)
            put("genres", detail.genres.joinToString(GENRE_SEPARATOR))
            put("rating", detail.rating)
            put("chapter_count", detail.chapters.size)
            put("followed", if (followed || existing?.followed == true) 1 else 0)
            put("added_at", existing?.addedAt ?: now)
            put("refreshed_at", now)
            put("alt_titles", detail.alternativeTitles)
            put("popularity_rank", detail.popularityRank)
            put("bookmark_count", detail.bookmarkCount)
            put("banner", detail.banner.ifBlank { existing?.banner ?: "" })
            put("auto_download", if (existing?.autoDownload == true) 1 else 0)
        }

        write.beginTransaction()
        try {
            write.insertWithOnConflict("series", null, seriesValues, SQLiteDatabase.CONFLICT_REPLACE)

            detail.chapters.forEach { chapter ->
                val previous = chapter(detail.id, chapter.number)
                val chapterValues = ContentValues().apply {
                    put("series_id", detail.id)
                    put("number", chapter.number)
                    put("chapter_id", chapter.id)
                    put("title", chapter.title)
                    put("published_at", chapter.publishedAt)
                    put("page_count", maxOf(chapter.pageCount, previous?.pageCount ?: 0))
                    put("is_premium", if (chapter.isPremium) 1 else 0)
                    put("state", previous?.state ?: ChapterState.NONE)
                    put("progress", previous?.progress ?: 0)
                    put("local_dir", previous?.localDir)
                    put("pages_json", previous?.pagesJson)
                    put("downloaded_at", previous?.downloadedAt)
                    put("early_access_until", chapter.earlyAccessUntil)
                    put("is_read", if (previous?.isRead == true) 1 else 0)
                    put("read_at", previous?.readAt)
                }
                write.insertWithOnConflict(
                    "chapters",
                    null,
                    chapterValues,
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
            }
            write.setTransactionSuccessful()
        } finally {
            write.endTransaction()
        }
        bump()
    }

    fun setFollowed(id: Long, followed: Boolean) {
        val values = ContentValues().apply { put("followed", if (followed) 1 else 0) }
        write.update("series", values, "id = ?", arrayOf(id.toString()))
        bump()
    }

    fun setAutoDownload(id: Long, enabled: Boolean) {
        val values = ContentValues().apply { put("auto_download", if (enabled) 1 else 0) }
        write.update("series", values, "id = ?", arrayOf(id.toString()))
        bump()
    }

    fun deleteSeries(id: Long) {
        write.beginTransaction()
        try {
            write.delete("chapters", "series_id = ?", arrayOf(id.toString()))
            write.delete("progress", "series_id = ?", arrayOf(id.toString()))
            write.delete("series", "id = ?", arrayOf(id.toString()))
            write.setTransactionSuccessful()
        } finally {
            write.endTransaction()
        }
        bump()
    }

    // Chapters -------------------------------------------------------------------------

    fun chapter(seriesId: Long, number: Double): ChapterRow? {
        read.query(
            "chapters",
            null,
            "series_id = ? AND number = ?",
            arrayOf(seriesId.toString(), number.toString()),
            null,
            null,
            null,
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toChapter() else null
        }
    }

    fun chapters(seriesId: Long): List<ChapterRow> {
        read.query(
            "chapters",
            null,
            "series_id = ?",
            arrayOf(seriesId.toString()),
            null,
            null,
            "number DESC",
        ).use { cursor ->
            val rows = ArrayList<ChapterRow>(cursor.count)
            while (cursor.moveToNext()) rows += cursor.toChapter()
            return rows
        }
    }

    fun setChapterState(seriesId: Long, number: Double, state: Int, progress: Int = 0) {
        val values = ContentValues().apply {
            put("state", state)
            put("progress", progress)
        }
        write.update(
            "chapters",
            values,
            "series_id = ? AND number = ?",
            arrayOf(seriesId.toString(), number.toString()),
        )
        bump()
    }

    fun setChapterProgress(seriesId: Long, number: Double, done: Int, total: Int) {
        val values = ContentValues().apply {
            put("state", ChapterState.DOWNLOADING)
            put("progress", done)
            if (total > 0) put("page_count", total)
        }
        write.update(
            "chapters",
            values,
            "series_id = ? AND number = ?",
            arrayOf(seriesId.toString(), number.toString()),
        )
        bump()
    }

    fun markDownloaded(
        seriesId: Long,
        number: Double,
        localDir: String,
        pagesJson: String,
        pageCount: Int,
    ) {
        val values = ContentValues().apply {
            put("state", ChapterState.DOWNLOADED)
            put("progress", pageCount)
            put("page_count", pageCount)
            put("local_dir", localDir)
            put("pages_json", pagesJson)
            put("downloaded_at", System.currentTimeMillis())
        }
        write.update(
            "chapters",
            values,
            "series_id = ? AND number = ?",
            arrayOf(seriesId.toString(), number.toString()),
        )
        bump()
    }

    fun clearChapter(seriesId: Long, number: Double) {
        val values = ContentValues().apply {
            put("state", ChapterState.NONE)
            put("progress", 0)
            putNull("local_dir")
            putNull("pages_json")
            putNull("downloaded_at")
        }
        write.update(
            "chapters",
            values,
            "series_id = ? AND number = ?",
            arrayOf(seriesId.toString(), number.toString()),
        )
        bump()
    }

    fun markChapterRead(seriesId: Long, number: Double, read: Boolean = true) {
        val values = ContentValues().apply {
            put("is_read", if (read) 1 else 0)
            if (read) put("read_at", System.currentTimeMillis()) else putNull("read_at")
        }
        write.update(
            "chapters",
            values,
            "series_id = ? AND number = ?",
            arrayOf(seriesId.toString(), number.toString()),
        )
        bump()
    }

    fun markChaptersReadUpTo(seriesId: Long, maxNumber: Double) {
        val values = ContentValues().apply {
            put("is_read", 1)
            put("read_at", System.currentTimeMillis())
        }
        write.update(
            "chapters",
            values,
            "series_id = ? AND number <= ? AND is_premium = 0",
            arrayOf(seriesId.toString(), maxNumber.toString()),
        )
        bump()
    }

    fun readChapterKeysBySlug(): Map<String, Set<Double>> {
        val sql = """
            SELECT s.slug, c.number
            FROM chapters c
            JOIN series s ON s.id = c.series_id
            WHERE c.is_read = 1
        """.trimIndent()
        read.rawQuery(sql, null).use { cursor ->
            val out = HashMap<String, MutableSet<Double>>()
            while (cursor.moveToNext()) {
                val slug = cursor.getString(0)
                val num = cursor.getDouble(1)
                out.getOrPut(slug) { HashSet() }.add(num)
            }
            return out
        }
    }

    // Reading progress ----------------------------------------------------------------

    /**
     * Stores how far into a chapter the reader is, as a pixel offset in *display* space.
     * Page-level granularity is useless here: Asura pages are 16k-pixel strips, so one
     * page is several screens tall. The column is still called `page` for schema
     * compatibility, but holds the offset.
     */
    fun saveProgress(seriesId: Long, chapter: Double, offsetPx: Int) {
        val previous = progress(seriesId)
        val values = ContentValues().apply {
            put("series_id", seriesId)
            put("chapter", chapter)
            put("page", offsetPx)
            put("updated_at", System.currentTimeMillis())
        }
        write.insertWithOnConflict("progress", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        if (previous == null || previous.first != chapter) {
            bump()
        }
    }

    /** The last chapter read and the offset within it, in display pixels. */
    fun progress(seriesId: Long): Pair<Double, Int>? {
        read.query("progress", null, "series_id = ?", arrayOf(seriesId.toString()), null, null, null)
            .use { cursor ->
                if (!cursor.moveToFirst()) return null
                val chapter = cursor.getDouble(cursor.getColumnIndexOrThrow("chapter"))
                val page = cursor.getInt(cursor.getColumnIndexOrThrow("page"))
                return chapter to page
            }
    }

    fun deleteProgress(seriesId: Long) {
        write.delete("progress", "series_id = ?", arrayOf(seriesId.toString()))
        bump()
    }

    /** Locally recorded reading history ordered most-recent first. */
    fun localReadingHistory(limit: Int = 60): List<app.asura.reader.data.remote.HistoryEntry> {
        val sql = """
            SELECT s.id, s.slug, s.title, s.cover, p.chapter, p.updated_at,
                   (SELECT c.title FROM chapters c WHERE c.series_id = s.id AND c.number = p.chapter LIMIT 1) AS ch_title
            FROM progress p
            JOIN series s ON s.id = p.series_id
            ORDER BY p.updated_at DESC
            LIMIT ?
        """.trimIndent()
        read.rawQuery(sql, arrayOf(limit.toString())).use { cursor ->
            val out = ArrayList<app.asura.reader.data.remote.HistoryEntry>(cursor.count)
            while (cursor.moveToNext()) {
                out += app.asura.reader.data.remote.HistoryEntry(
                    id = cursor.getLong(0),
                    seriesId = cursor.getLong(0),
                    slug = cursor.getString(1),
                    title = cursor.getString(2),
                    cover = cursor.getString(3),
                    chapterNumber = cursor.getDouble(4),
                    chapterTitle = if (cursor.isNull(6)) null else cursor.getString(6),
                    readAt = null,
                    readAtMillis = cursor.getLong(5),
                    fromCloud = false,
                )
            }
            return out
        }
    }

    // Aggregates ----------------------------------------------------------------------

    fun libraryItems(): List<LibraryItem> {
        val sql = """
            SELECT s.*,
                   (SELECT COUNT(*) FROM chapters c WHERE c.series_id = s.id AND c.state = 3) AS downloaded_chapters,
                   (SELECT COUNT(*) FROM chapters c WHERE c.series_id = s.id AND c.is_read = 0 AND c.is_premium = 0) AS unread_chapters,
                   (SELECT p.chapter FROM progress p WHERE p.series_id = s.id) AS read_chapter,
                   (SELECT p.page FROM progress p WHERE p.series_id = s.id) AS read_page,
                   COALESCE((SELECT p.updated_at FROM progress p WHERE p.series_id = s.id), 0) AS last_read_at
            FROM series s
            WHERE s.followed = 1
            ORDER BY s.title COLLATE NOCASE
        """.trimIndent()

        read.rawQuery(sql, null).use { cursor ->
            val rows = ArrayList<LibraryItem>(cursor.count)
            while (cursor.moveToNext()) {
                val readChapter = cursor.columnDoubleOrNull("read_chapter")
                rows += LibraryItem(
                    series = cursor.toSeries(),
                    downloadedChapters = cursor.getInt(
                        cursor.getColumnIndexOrThrow("downloaded_chapters"),
                    ),
                    readChapter = readChapter,
                    readPage = cursor.getInt(cursor.getColumnIndexOrThrow("read_page")),
                    unreadChapters = cursor.getInt(cursor.getColumnIndexOrThrow("unread_chapters")),
                    lastReadAt = cursor.getLong(cursor.getColumnIndexOrThrow("last_read_at")),
                )
            }
            return rows
        }
    }

    fun recentReading(limit: Int = 12): List<LibraryItem> {
        val sql = """
            SELECT s.*,
                   (SELECT COUNT(*) FROM chapters c WHERE c.series_id = s.id AND c.state = 3) AS downloaded_chapters,
                   (SELECT COUNT(*) FROM chapters c WHERE c.series_id = s.id AND c.is_read = 0 AND c.is_premium = 0) AS unread_chapters,
                   p.chapter AS read_chapter,
                   p.page AS read_page,
                   p.updated_at AS last_read_at
            FROM progress p
            JOIN series s ON s.id = p.series_id
            ORDER BY p.updated_at DESC
            LIMIT ?
        """.trimIndent()

        read.rawQuery(sql, arrayOf(limit.toString())).use { cursor ->
            val rows = ArrayList<LibraryItem>(cursor.count)
            while (cursor.moveToNext()) {
                rows += LibraryItem(
                    series = cursor.toSeries(),
                    downloadedChapters = cursor.getInt(cursor.getColumnIndexOrThrow("downloaded_chapters")),
                    readChapter = cursor.columnDoubleOrNull("read_chapter"),
                    readPage = cursor.getInt(cursor.getColumnIndexOrThrow("read_page")),
                    unreadChapters = cursor.getInt(cursor.getColumnIndexOrThrow("unread_chapters")),
                    lastReadAt = cursor.getLong(cursor.getColumnIndexOrThrow("last_read_at")),
                )
            }
            return rows
        }
    }

    fun activeDownloads(): List<ActiveDownload> {
        val sql = """
            SELECT c.series_id, c.number, c.state, c.progress, c.page_count,
                   s.title, s.cover
            FROM chapters c
            JOIN series s ON s.id = c.series_id
            WHERE c.state IN (1, 2, 4)
            ORDER BY c.state DESC, s.title COLLATE NOCASE, c.number DESC
        """.trimIndent()

        read.rawQuery(sql, null).use { cursor ->
            val rows = ArrayList<ActiveDownload>(cursor.count)
            while (cursor.moveToNext()) {
                rows += ActiveDownload(
                    seriesId = cursor.getLong(cursor.getColumnIndexOrThrow("series_id")),
                    seriesTitle = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                    cover = cursor.getString(cursor.getColumnIndexOrThrow("cover")),
                    number = cursor.getDouble(cursor.getColumnIndexOrThrow("number")),
                    state = cursor.getInt(cursor.getColumnIndexOrThrow("state")),
                    progress = cursor.getInt(cursor.getColumnIndexOrThrow("progress")),
                    pageCount = cursor.getInt(cursor.getColumnIndexOrThrow("page_count")),
                )
            }
            return rows
        }
    }

    fun downloadedSeries(): List<DownloadedSeries> {
        val sql = """
            SELECT s.id, s.title, s.cover,
                   COUNT(c.number) AS chapters,
                   SUM(c.page_count) AS pages
            FROM chapters c
            JOIN series s ON s.id = c.series_id
            WHERE c.state = 3
            GROUP BY s.id
            ORDER BY s.title COLLATE NOCASE
        """.trimIndent()

        read.rawQuery(sql, null).use { cursor ->
            val rows = ArrayList<DownloadedSeries>(cursor.count)
            while (cursor.moveToNext()) {
                rows += DownloadedSeries(
                    seriesId = cursor.getLong(cursor.getColumnIndexOrThrow("id")),
                    title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                    cover = cursor.getString(cursor.getColumnIndexOrThrow("cover")),
                    chapters = cursor.getInt(cursor.getColumnIndexOrThrow("chapters")),
                    pages = cursor.getInt(cursor.getColumnIndexOrThrow("pages")),
                )
            }
            return rows
        }
    }

    fun downloadedChapters(seriesId: Long): List<ChapterRow> =
        chapters(seriesId).filter { it.downloaded }

    // Cursor mapping ------------------------------------------------------------------

    private fun Cursor.toSeries(): SeriesRow = SeriesRow(
        id = getLong(getColumnIndexOrThrow("id")),
        slug = getString(getColumnIndexOrThrow("slug")),
        title = getString(getColumnIndexOrThrow("title")),
        cover = getString(getColumnIndexOrThrow("cover")),
        description = getString(getColumnIndexOrThrow("description")),
        status = getString(getColumnIndexOrThrow("status")),
        type = getString(getColumnIndexOrThrow("type")),
        author = getString(getColumnIndexOrThrow("author")),
        artist = getString(getColumnIndexOrThrow("artist")),
        genres = getString(getColumnIndexOrThrow("genres"))
            .split(GENRE_SEPARATOR)
            .filter { it.isNotBlank() },
        rating = getDouble(getColumnIndexOrThrow("rating")),
        chapterCount = getInt(getColumnIndexOrThrow("chapter_count")),
        followed = getInt(getColumnIndexOrThrow("followed")) != 0,
        addedAt = getLong(getColumnIndexOrThrow("added_at")),
        refreshedAt = getLong(getColumnIndexOrThrow("refreshed_at")),
        altTitles = getString(getColumnIndexOrThrow("alt_titles")) ?: "",
        popularityRank = getInt(getColumnIndexOrThrow("popularity_rank")),
        bookmarkCount = getLong(getColumnIndexOrThrow("bookmark_count")),
        banner = getString(getColumnIndexOrThrow("banner")) ?: "",
        autoDownload = getInt(getColumnIndexOrThrow("auto_download")) != 0,
    )

    private fun Cursor.toChapter(): ChapterRow = ChapterRow(
        seriesId = getLong(getColumnIndexOrThrow("series_id")),
        number = getDouble(getColumnIndexOrThrow("number")),
        chapterId = getLong(getColumnIndexOrThrow("chapter_id")),
        title = getString(getColumnIndexOrThrow("title")),
        publishedAt = getString(getColumnIndexOrThrow("published_at")),
        pageCount = getInt(getColumnIndexOrThrow("page_count")),
        isPremium = getInt(getColumnIndexOrThrow("is_premium")) != 0,
        state = getInt(getColumnIndexOrThrow("state")),
        progress = getInt(getColumnIndexOrThrow("progress")),
        localDir = getString(getColumnIndexOrThrow("local_dir")),
        pagesJson = getString(getColumnIndexOrThrow("pages_json")),
        downloadedAt = columnLongOrNull("downloaded_at"),
        earlyAccessUntil = getString(getColumnIndexOrThrow("early_access_until")),
        isRead = getInt(getColumnIndexOrThrow("is_read")) != 0,
        readAt = columnLongOrNull("read_at"),
    )

    private fun Cursor.columnLongOrNull(name: String): Long? {
        val index = getColumnIndexOrThrow(name)
        return if (isNull(index)) null else getLong(index)
    }

    private fun Cursor.columnDoubleOrNull(name: String): Double? {
        val index = getColumnIndexOrThrow(name)
        return if (isNull(index)) null else getDouble(index)
    }

    companion object {
        private const val GENRE_SEPARATOR = "\u001F"
    }
}
