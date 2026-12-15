package app.asura.reader.data.remote

/** A series as it appears in browse/search results. */
data class SeriesSummary(
    val id: Long,
    val slug: String,
    val title: String,
    val cover: String,
    val status: String,
    val type: String,
    val chapterCount: Int,
    val rating: Double,
)

/** One chapter row as listed on a series page. */
data class ChapterRef(
    val id: Long,
    val number: Double,
    val title: String?,
    val publishedAt: String?,
    val pageCount: Int,
    val isPremium: Boolean,
)

/** Full series metadata plus its complete chapter list. */
data class SeriesDetail(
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
    val chapters: List<ChapterRef>,
)

data class PageRef(
    val url: String,
    val width: Int,
    val height: Int,
)

data class ChapterDetail(
    val id: Long,
    val number: Double,
    val pages: List<PageRef>,
    val chapters: List<ChapterRef>,
    val locked: Boolean,
)

data class BrowsePage(
    val items: List<SeriesSummary>,
    val hasMore: Boolean,
)

/**
 * Chapter numbers are doubles on the site (12, 12.5, ...) but must appear in URLs and
 * folder names as "12" rather than "12.0".
 */
fun Double.chapterKey(): String =
    if (this % 1.0 == 0.0) this.toLong().toString() else this.toString()

/** "Chapter 12" / "Chapter 12.5" */
fun Double.chapterLabel(): String = "Chapter ${chapterKey()}"

/** On-disk name for a page inside a downloaded chapter folder. */
fun pageFileName(index: Int): String = "%04d.webp".format(java.util.Locale.US, index)
