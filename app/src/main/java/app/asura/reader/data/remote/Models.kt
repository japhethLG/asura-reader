package app.asura.reader.data.remote

/** A genre filter item returned by `/api/genres`. */
data class GenreRef(
    val id: Long,
    val name: String,
    val slug: String,
)

/** A series as it appears in browse, search, trending, or popular lists. */
data class SeriesSummary(
    val id: Long,
    val slug: String,
    val title: String,
    val cover: String,
    val status: String,
    val type: String,
    val chapterCount: Int,
    val rating: Double,
    val genres: List<String> = emptyList(),
    val description: String = "",
    val lastChapterAt: String? = null,
    val latestChapterNumber: Double? = null,
    val popularityRank: Int = 0,
    val bookmarkCount: Long = 0L,
)

/** One chapter row in the homepage Latest Updates section. */
data class LatestChapterEntry(
    val id: Long,
    val number: Double,
    val title: String?,
    val publishedAt: String?,
    val timeAgo: String?,
    val isPremium: Boolean,
    val earlyAccessUntil: String?,
)

/** Series card in the homepage Latest Updates section with its newest chapters. */
data class LatestSeriesUpdate(
    val slug: String,
    val title: String,
    val cover: String,
    val type: String,
    val isPinned: Boolean,
    val chapters: List<LatestChapterEntry>,
)

/** Full homepage payload decoded from the SSR Astro islands on `/`. */
data class HomeFeed(
    val hero: List<SeriesSummary>,
    val trending: List<SeriesSummary>,
    val popularWeekly: List<SeriesSummary>,
    val editorsPick: SeriesSummary?,
    val latestUpdates: List<LatestSeriesUpdate>,
)

/** Filter parameters matching `/browse` (`BrowseFilters`). */
data class BrowseFilter(
    val query: String = "",
    val genres: Set<String> = emptySet(),
    val author: String = "",
    val artist: String = "",
    val status: String = "all",
    val type: String = "all",
    val sort: String = "latest",
    val order: String = "desc",
    val minChapters: Int? = null,
) {
    val activeFilterCount: Int
        get() = genres.size +
            (if (author.isNotBlank()) 1 else 0) +
            (if (artist.isNotBlank()) 1 else 0) +
            (if (status != "all") 1 else 0) +
            (if (type != "all") 1 else 0) +
            (if (minChapters != null && minChapters > 0) 1 else 0)
}

/** One chapter row as listed on a series page. */
data class ChapterRef(
    val id: Long,
    val number: Double,
    val title: String?,
    val publishedAt: String?,
    val pageCount: Int,
    val isPremium: Boolean,
    val earlyAccessUntil: String? = null,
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
    val alternativeTitles: String = "",
    val popularityRank: Int = 0,
    val bookmarkCount: Long = 0L,
    val banner: String = "",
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
    val chapterTitle: String? = null,
    val unlockTime: String? = null,
    val recommended: List<SeriesSummary> = emptyList(),
)

data class BrowsePage(
    val items: List<SeriesSummary>,
    val hasMore: Boolean,
    val total: Int = 0,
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
