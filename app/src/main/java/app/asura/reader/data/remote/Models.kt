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
    val rating: Double = 0.0,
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

/** Author metadata on an Asura Scans comment. */
data class CommentUser(
    val id: Long,
    val username: String,
    val avatarUrl: String,
    val role: String,
    val isPremium: Boolean,
)

/** One comment or reply on a series or chapter. */
data class CommentItem(
    val id: Long,
    val content: String,
    val createdAt: String?,
    val isEdited: Boolean,
    val isPinned: Boolean,
    val upvotes: Int,
    val downvotes: Int,
    val userVote: Int?, // 1 = up, -1 = down, null = none
    val replyCount: Int,
    val user: CommentUser,
    val replies: List<CommentItem> = emptyList(),
    val mediaUrls: List<String> = emptyList(),
)

/** One GIF/sticker result from /api/gifs/search or /api/gifs/favorites. */
data class GifItem(
    val id: Long,
    val url: String,
    val thumbnailUrl: String,
    val title: String,
)

data class CommentsPage(
    val items: List<CommentItem>,
    val total: Int,
    val hasMore: Boolean,
)

sealed interface CommentTarget {
    val apiSegment: String
    val id: Long

    data class Series(override val id: Long) : CommentTarget {
        override val apiSegment: String = "series"
    }

    data class Chapter(override val id: Long) : CommentTarget {
        override val apiSegment: String = "chapters"
    }
}

/** Public user profile from GET /api/users/{username}. */
data class PublicProfile(
    val id: Long,
    val username: String,
    val avatarUrl: String,
    val bannerUrl: String,
    val description: String,
    val role: String,
    val hasPremium: Boolean,
    val chaptersRead: Int,
    val karma: Int,
    val seasonKarma: Int,
    val commentCount: Int,
    val totalBookmarks: Int,
    val createdAt: String?,
    val achievements: List<String> = emptyList(),
    val guildName: String? = null,
    val guildColor: String? = null,
    val commentsVisibility: String = "everyone",
    val bookmarksVisibility: String = "everyone",
    val activityVisibility: String = "everyone",
    val canSeeBookmarks: Boolean = false,
    val canSeeComments: Boolean = true,
    val isOwnProfile: Boolean = false,
    val bookmarks: List<SeriesSummary> = emptyList(),
)

/** One comment posted by a user on their public profile. */
data class UserCommentActivity(
    val id: Long,
    val body: String,
    val createdAt: String?,
    val upvotes: Int,
    val downvotes: Int,
    val replyCount: Int,
    val seriesSlug: String,
    val seriesTitle: String,
    val seriesCover: String,
    val chapterNumber: String?,
)

/** One reading history entry from GET /api/me/history or local DB. */
data class HistoryEntry(
    val id: Long,
    val seriesId: Long,
    val slug: String,
    val title: String,
    val cover: String,
    val chapterNumber: Double,
    val chapterTitle: String?,
    val readAt: String?,
    val readAtMillis: Long = 0L,
    val fromCloud: Boolean = false,
)

/** Conversation thread summary from GET /api/me/conversations. */
data class ConversationSummary(
    val id: Long,
    val title: String,
    val otherUsername: String,
    val otherAvatar: String,
    val lastMessage: String,
    val lastMessageAt: String?,
    val unread: Int,
)

/** One message inside a DM conversation. */
data class DirectMessage(
    val id: Long,
    val senderUsername: String,
    val senderAvatar: String,
    val body: String,
    val createdAt: String?,
    val mine: Boolean,
)

/** Friend or pending friend request entry. */
data class FriendItem(
    val friendshipId: Long,
    val username: String,
    val avatarUrl: String,
    val role: String,
    val direction: String = "friend", // "friend", "incoming", "sent"
)

data class BlockedUser(
    val id: Long,
    val username: String,
    val avatarUrl: String,
)

/** Server-synced Asura Scans account settings snapshot. */
data class AccountSettingsState(
    val continueReadingEnabled: Boolean = true,
    val newSeriesNotifications: Boolean = true,
    val commentTint: String = "",
    val availableTints: List<String> = emptyList(),
    val discordLinked: Boolean = false,
    val discordUsername: String = "",
    val blockedUsers: List<BlockedUser> = emptyList(),
    val tokenBalance: Int = 0,
    val shardBalance: Int = 0,
    val commentsVisibility: String = "everyone",
    val bookmarksVisibility: String = "everyone",
    val activityVisibility: String = "everyone",
)

/** Personalized For You recommendations result. */
data class ForYouFeed(
    val items: List<SeriesSummary>,
    val isPersonalizedCloud: Boolean,
    val requiresMythic: Boolean,
)

/** Daily free token claim state & wallet balance from /api/tokens/{claim-status,claim,balance}. */
data class DailyTokenStatus(
    val claimedToday: Boolean,
    val balance: Int,
    val totalEarned: Int = 0,
    val justClaimed: Boolean = false,
    val error: String? = null,
)

/** Notification entry from the Asura Scans website inbox (best-effort remote sync). */
data class SiteNotification(
    val id: String,
    val kind: String, // "reply", "like", "friend", "series", "system"
    val title: String,
    val body: String,
    val seriesSlug: String = "",
    val chapterNumber: Double? = null,
    val username: String = "",
    val isRead: Boolean = false,
    val createdAt: String? = null,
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
