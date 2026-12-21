package app.asura.reader.data

import android.content.Context
import app.asura.reader.data.local.AccountPrefs
import app.asura.reader.data.local.AccountSession
import app.asura.reader.data.local.ActiveDownload
import app.asura.reader.data.local.AppPrefs
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.DownloadedSeries
import app.asura.reader.data.local.LibraryItem
import app.asura.reader.data.local.LibraryStore
import app.asura.reader.data.local.LocalNotification
import app.asura.reader.data.local.ReadingStatus
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.remote.AccountSettingsState
import app.asura.reader.data.remote.SiteNotification
import app.asura.reader.data.remote.AsuraClient
import app.asura.reader.data.remote.BrowseFilter
import app.asura.reader.data.remote.BrowsePage
import app.asura.reader.data.remote.CommentItem
import app.asura.reader.data.remote.CommentTarget
import app.asura.reader.data.remote.CommentUser
import app.asura.reader.data.remote.CommentsPage
import app.asura.reader.data.remote.ConversationSummary
import app.asura.reader.data.remote.DailyTokenStatus
import app.asura.reader.data.remote.DirectMessage
import app.asura.reader.data.remote.ForYouFeed
import app.asura.reader.data.remote.FriendItem
import app.asura.reader.data.remote.GenreRef
import app.asura.reader.data.remote.GifItem
import app.asura.reader.data.remote.HistoryEntry
import app.asura.reader.data.remote.HomeFeed
import app.asura.reader.data.remote.PageCodec
import app.asura.reader.data.remote.PublicProfile
import app.asura.reader.data.remote.SeriesDetail
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.data.remote.UserCommentActivity
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.pageFileName
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
    val locked: Boolean = false,
    val chapterId: Long = 0L,
    val chapterTitle: String? = null,
    val unlockTime: String? = null,
)

data class SyncSummary(
    val bookmarksImported: Int,
    val bookmarksPushed: Int,
    val historyUpdated: Int,
)

class LibraryRepository(
    private val api: AsuraClient,
    private val store: LibraryStore,
    private val accountPrefs: AccountPrefs,
    private val appPrefs: AppPrefs,
    private val context: Context,
) {

    /** App-scoped, best-effort cloud write lane so reading never waits on telemetry. */
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Short-lived in-memory cache of parsed chapter metadata so preloaded Next Chapter opens with 0ms HTML wait. */
    private data class CachedChapterDetail(val detail: app.asura.reader.data.remote.ChapterDetail, val fetchedAt: Long)
    private val chapterDetailCache = ConcurrentHashMap<String, CachedChapterDetail>()
    private var lastWidgetChapterKey: String = ""
    private var lastWidgetPercent: Int = -1

    private fun chapterCacheKey(slug: String, number: Double): String = "$slug:${number.chapterKey()}"

    private fun fetchChapterDetailCached(slug: String, number: Double): app.asura.reader.data.remote.ChapterDetail {
        val key = chapterCacheKey(slug, number)
        val now = System.currentTimeMillis()
        chapterDetailCache[key]?.let { hit ->
            if (now - hit.fetchedAt <= 10 * 60 * 1000L) return hit.detail
        }
        val fresh = api.chapter(slug, number)
        if (!fresh.locked && fresh.pages.isNotEmpty()) {
            if (chapterDetailCache.size >= 16) chapterDetailCache.clear()
            chapterDetailCache[key] = CachedChapterDetail(fresh, now)
        }
        return fresh
    }

    val changes = store.changes

    // Observation --------------------------------------------------------------------

    fun library(): Flow<List<LibraryItem>> =
        changes.map { store.libraryItems() }.flowOn(Dispatchers.IO)

    fun recentReading(): Flow<List<LibraryItem>> =
        changes.map { store.recentReading() }.flowOn(Dispatchers.IO)

    fun readChaptersBySlug(): Flow<Map<String, Set<Double>>> =
        changes.map { store.readChapterKeysBySlug() }.flowOn(Dispatchers.IO)

    fun unlockedChaptersBySlug(): Flow<Map<String, Set<Double>>> =
        changes.map { store.unlockedChapterKeysBySlug() }.flowOn(Dispatchers.IO)

    fun series(id: Long): Flow<SeriesRow?> =
        changes.map { store.series(id) }.flowOn(Dispatchers.IO)

    fun chapters(id: Long): Flow<List<ChapterRow>> =
        changes.map { store.chapters(id) }.flowOn(Dispatchers.IO)

    fun activeDownloads(): Flow<List<ActiveDownload>> =
        changes.map { store.activeDownloads() }.flowOn(Dispatchers.IO)

    fun downloadedSeries(): Flow<List<DownloadedSeries>> =
        changes.map { store.downloadedSeries() }.flowOn(Dispatchers.IO)

    fun searchHistory(): Flow<List<String>> =
        changes.map { store.searchHistory() }.flowOn(Dispatchers.IO)

    fun localNotifications(): Flow<List<LocalNotification>> =
        changes.map { store.localNotifications() }.flowOn(Dispatchers.IO)

    fun unreadLocalNotificationCount(): Flow<Int> =
        changes.map { store.unreadLocalNotificationCount() }.flowOn(Dispatchers.IO)

    // Network -------------------------------------------------------------------------

    suspend fun home(): HomeFeed = withContext(Dispatchers.IO) {
        val feed = api.home()
        if (feed.latestUpdates.none { it.rating <= 0.0 }) return@withContext feed
        val localRatings = runCatching { store.ratingsBySlug() }.getOrDefault(emptyMap())
        if (localRatings.isEmpty()) return@withContext feed
        feed.copy(
            latestUpdates = feed.latestUpdates.map { item ->
                if (item.rating > 0.0) item else item.copy(rating = localRatings[item.slug] ?: 0.0)
            },
        )
    }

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

    /** Refreshes the stored session via /api/auth/refresh so server flags like token_features_disabled stay current. */
    suspend fun refreshSessionFlags(): AccountSession? = withContext(Dispatchers.IO) {
        val current = accountPrefs.current ?: return@withContext null
        if (current.refreshToken.isBlank()) return@withContext current
        val refreshed = runCatching { api.refreshSession(current.refreshToken) }.getOrNull()
        if (refreshed != null) {
            accountPrefs.save(refreshed.copy(syncedAt = current.syncedAt))
            refreshed
        } else {
            current
        }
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
        val cloudIds = cloudBookmarks.mapTo(HashSet()) { it.id }
        for (summary in cloudBookmarks) {
            val local = store.series(summary.id) ?: store.seriesBySlug(summary.slug)
            if (local == null) {
                if (runCatching { fetchAndStore(summary.slug, follow = true) }.isSuccess) imported++
            } else if (!local.followed) {
                store.setFollowed(local.id, true)
                imported++
            }
        }

        // Push locally followed titles that aren't bookmarked on the website yet (two-way sync).
        var pushed = 0
        val localFollowed = store.followed()
        for (row in localFollowed) {
            if (row.id !in cloudIds) {
                if (api.addBookmark(row.id)) pushed++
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
        return SyncSummary(
            bookmarksImported = imported,
            bookmarksPushed = pushed,
            historyUpdated = historyUpdated,
        )
    }

    suspend fun signOut() = withContext(Dispatchers.IO) {
        val refresh = accountPrefs.current?.refreshToken
        api.logout(refresh)
        accountPrefs.clear()
        store.clearUnlockedChapters()
        chapterDetailCache.clear()
    }

    /**
     * Marks a chapter as opened/started in the reader (history + site view tracking) without
     * marking it 100% finished or deleting its downloaded files while the user is still reading.
     */
    suspend fun markChapterOpened(seriesId: Long, number: Double) =
        withContext(Dispatchers.IO) {
            if (appPrefs.current.incognitoMode) return@withContext
            store.markChapterRead(seriesId, number, read = true, completed = false)
            backgroundScope.launch { registerChapterRead(seriesId, number, markRead = true) }
        }

    suspend fun markChapterRead(seriesId: Long, number: Double, read: Boolean = true) =
        withContext(Dispatchers.IO) {
            if (appPrefs.current.incognitoMode && read) return@withContext
            store.markChapterRead(seriesId, number, read = read, completed = read)
            if (read) {
                backgroundScope.launch { registerChapterRead(seriesId, number, markRead = true) }
                if (appPrefs.current.autoDeleteAfterRead) {
                    cleanupReadDownloads(seriesId)
                }
            }
        }

    suspend fun markChaptersRead(seriesId: Long, numbers: Collection<Double>, read: Boolean) =
        withContext(Dispatchers.IO) {
            store.markChaptersRead(seriesId, numbers, read)
            if (read) {
                numbers.maxOrNull()?.let { maxNum ->
                    backgroundScope.launch { registerChapterRead(seriesId, maxNum, markRead = true) }
                }
                if (appPrefs.current.autoDeleteAfterRead) {
                    cleanupReadDownloads(seriesId)
                }
            }
        }

    suspend fun saveReadingProgress(seriesId: Long, number: Double, offsetPx: Int, percent: Int) =
        withContext(Dispatchers.IO) {
            if (appPrefs.current.incognitoMode) return@withContext
            store.saveProgress(seriesId, number, offsetPx, percent)
            val key = "$seriesId:${number.chapterKey()}"
            if (key != lastWidgetChapterKey || kotlin.math.abs(percent - lastWidgetPercent) >= 5) {
                lastWidgetChapterKey = key
                lastWidgetPercent = percent
                app.asura.reader.widget.AsuraWidgetProvider.requestUpdate(context)
            }
        }

    /**
     * Flushes final scroll progress when leaving a chapter (on [backgroundScope] so Back
     * navigation never cancels it), then runs auto-delete only for genuinely finished downloads.
     */
    fun onChapterExit(seriesId: Long, number: Double, offsetPx: Int?, percent: Int?) {
        backgroundScope.launch {
            if (offsetPx != null && percent != null) {
                saveReadingProgress(seriesId, number, offsetPx, percent)
            }
            if (!appPrefs.current.incognitoMode && appPrefs.current.autoDeleteAfterRead) {
                cleanupReadDownloads(seriesId)
            }
        }
    }

    suspend fun setReadingStatus(seriesId: Long, status: ReadingStatus) =
        withContext(Dispatchers.IO) {
            store.setReadingStatus(seriesId, status)
        }

    suspend fun recordSearch(query: String) = withContext(Dispatchers.IO) {
        store.recordSearch(query)
    }

    suspend fun deleteSearch(query: String) = withContext(Dispatchers.IO) {
        store.deleteSearch(query)
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        store.clearSearchHistory()
    }

    /** Persistent local state for remote site notifications so read/unread/delete never reset on refresh. */
    private val remoteNotifPrefs = context.getSharedPreferences("remote_notifications_state", Context.MODE_PRIVATE)
    private val _remoteReadIds = MutableStateFlow(
        remoteNotifPrefs.getStringSet("read_ids", emptySet()).orEmpty().toSet(),
    )
    private val _remoteUnreadIds = MutableStateFlow(
        remoteNotifPrefs.getStringSet("unread_ids", emptySet()).orEmpty().toSet(),
    )
    private val _remoteDismissedIds = MutableStateFlow(
        remoteNotifPrefs.getStringSet("dismissed_ids", emptySet()).orEmpty().toSet(),
    )
    val remoteNotificationReadIds: StateFlow<Set<String>> = _remoteReadIds.asStateFlow()
    val remoteNotificationUnreadIds: StateFlow<Set<String>> = _remoteUnreadIds.asStateFlow()
    val remoteNotificationDismissedIds: StateFlow<Set<String>> = _remoteDismissedIds.asStateFlow()

    private fun saveRemoteNotifSets(read: Set<String>, unread: Set<String>, dismissed: Set<String>) {
        // Keep bounded to most recent 300 entries so SharedPreferences never grows unboundedly.
        val trimmedRead = if (read.size > 300) read.toList().takeLast(300).toSet() else read
        val trimmedUnread = if (unread.size > 300) unread.toList().takeLast(300).toSet() else unread
        val trimmedDismissed = if (dismissed.size > 300) dismissed.toList().takeLast(300).toSet() else dismissed
        _remoteReadIds.value = trimmedRead
        _remoteUnreadIds.value = trimmedUnread
        _remoteDismissedIds.value = trimmedDismissed
        remoteNotifPrefs.edit()
            .putStringSet("read_ids", trimmedRead)
            .putStringSet("unread_ids", trimmedUnread)
            .putStringSet("dismissed_ids", trimmedDismissed)
            .apply()
    }

    suspend fun siteNotifications(): List<SiteNotification> = withContext(Dispatchers.IO) {
        if (accountPrefs.current == null) return@withContext emptyList()
        api.siteNotifications()
    }

    suspend fun markAllNotificationsRead(remoteIds: Collection<String> = emptyList()) = withContext(Dispatchers.IO) {
        store.markAllLocalNotificationsRead()
        if (remoteIds.isNotEmpty()) {
            saveRemoteNotifSets(
                read = _remoteReadIds.value + remoteIds,
                unread = _remoteUnreadIds.value - remoteIds.toSet(),
                dismissed = _remoteDismissedIds.value,
            )
        }
        if (accountPrefs.current != null) {
            backgroundScope.launch { api.markAllSiteNotificationsRead() }
        }
    }

    suspend fun markLocalNotificationRead(id: Long) = withContext(Dispatchers.IO) {
        store.markLocalNotificationRead(id)
    }

    suspend fun setLocalNotificationRead(id: Long, read: Boolean) = withContext(Dispatchers.IO) {
        store.setLocalNotificationRead(id, read)
    }

    suspend fun deleteLocalNotification(id: Long) = withContext(Dispatchers.IO) {
        store.deleteLocalNotification(id)
    }

    suspend fun setRemoteNotificationRead(remoteId: String, read: Boolean) = withContext(Dispatchers.IO) {
        val nextRead = if (read) _remoteReadIds.value + remoteId else _remoteReadIds.value - remoteId
        val nextUnread = if (read) _remoteUnreadIds.value - remoteId else _remoteUnreadIds.value + remoteId
        saveRemoteNotifSets(nextRead, nextUnread, _remoteDismissedIds.value)
        if (read && accountPrefs.current != null) {
            backgroundScope.launch { api.markSiteNotificationRead(remoteId) }
        }
    }

    suspend fun deleteRemoteNotification(remoteId: String) = withContext(Dispatchers.IO) {
        saveRemoteNotifSets(
            read = _remoteReadIds.value - remoteId,
            unread = _remoteUnreadIds.value - remoteId,
            dismissed = _remoteDismissedIds.value + remoteId,
        )
        if (accountPrefs.current != null) {
            backgroundScope.launch { api.deleteSiteNotification(remoteId) }
        }
    }

    suspend fun clearAllNotifications(remoteIds: Collection<String> = emptyList()) = withContext(Dispatchers.IO) {
        store.clearLocalNotifications()
        if (remoteIds.isNotEmpty()) {
            val idSet = remoteIds.toSet()
            saveRemoteNotifSets(
                read = _remoteReadIds.value - idSet,
                unread = _remoteUnreadIds.value - idSet,
                dismissed = _remoteDismissedIds.value + idSet,
            )
        }
        if (accountPrefs.current != null) {
            backgroundScope.launch { api.clearSiteNotifications() }
        }
    }

    suspend fun clearLocalNotifications() = withContext(Dispatchers.IO) {
        store.clearLocalNotifications()
    }

    /** Resolves a series by slug (from deep links or notifications), fetching it if not yet cached. */
    suspend fun resolveSeriesBySlug(slug: String): SeriesRow? = withContext(Dispatchers.IO) {
        val clean = slug.trim().trim('/')
        if (clean.isBlank()) return@withContext null
        store.seriesBySlug(clean) ?: runCatching {
            val detail = api.series(clean)
            store.upsertSeries(detail, followed = false)
            store.series(detail.id)
        }.getOrNull()
    }

    suspend fun markChaptersReadUpTo(seriesId: Long, number: Double) =
        withContext(Dispatchers.IO) {
            store.markChaptersReadUpTo(seriesId, number)
            backgroundScope.launch { registerChapterRead(seriesId, number, markRead = true) }
        }

    /**
     * Sends the same read signals the website reader sends when a chapter page opens:
     * device fingerprint session, chapter view, and cloud read marker. Best-effort.
     */
    private suspend fun registerChapterRead(seriesId: Long, number: Double, markRead: Boolean) {
        if (accountPrefs.current == null) return
        val series = store.series(seriesId) ?: return
        val chapter = store.chapter(seriesId, number) ?: return
        if (chapter.chapterId <= 0L) return
        val vid = runCatching {
            api.recordChapterRead(
                seriesId = seriesId,
                seriesSlug = series.slug,
                chapterId = chapter.chapterId,
                chapterNumber = number,
                deviceVid = appPrefs.current.deviceVid.takeIf { it.isNotBlank() },
                markRead = markRead,
            )
        }.getOrNull()
        if (!vid.isNullOrBlank() && vid != appPrefs.current.deviceVid) {
            appPrefs.update { it.copy(deviceVid = vid) }
        }
    }

    /**
     * Stand-in chapter read used before automatic claims: re-registers the most recent
     * chapter from local history, or the newest unlocked chapter of a followed series when
     * history is empty, so the server sees a read in the same request shape as the site.
     */
    suspend fun simulateChapterRead(): Boolean = withContext(Dispatchers.IO) {
        if (accountPrefs.current == null) return@withContext false
        val history = store.localReadingHistory(1).firstOrNull()
        if (history != null) {
            val chapter = store.chapter(history.seriesId, history.chapterNumber)
            if (chapter != null && chapter.chapterId > 0L) {
                registerChapterRead(history.seriesId, history.chapterNumber, markRead = true)
                return@withContext true
            }
        }
        for (series in store.followed()) {
            val chapter = store.chapters(series.id)
                .lastOrNull { it.chapterId > 0L && !it.isPremium }
                ?: continue
            registerChapterRead(series.id, chapter.number, markRead = false)
            return@withContext true
        }
        false
    }

    // Ratings & Comments --------------------------------------------------------------

    suspend fun rateSeries(seriesId: Long, rating: Int): Double? = withContext(Dispatchers.IO) {
        val updated = api.rateSeries(seriesId, rating)
        runCatching { refresh(seriesId) }
        updated
    }

    suspend fun comments(
        target: CommentTarget,
        sort: String = "top",
        offset: Int = 0,
        limit: Int = 20,
    ): CommentsPage = withContext(Dispatchers.IO) {
        api.comments(target, sort, offset, limit)
    }

    suspend fun commentReplies(commentId: Long): List<CommentItem> = withContext(Dispatchers.IO) {
        api.commentReplies(commentId)
    }

    suspend fun postComment(
        target: CommentTarget,
        content: String,
        parentId: Long? = null,
        gifUrl: String? = null,
        imageUrl: String? = null,
    ): CommentItem = withContext(Dispatchers.IO) {
        api.postComment(target, content, parentId, gifUrl, imageUrl)
    }

    suspend fun uploadCommentImage(bytes: ByteArray, fileName: String, mimeType: String): String =
        withContext(Dispatchers.IO) { api.uploadCommentImage(bytes, fileName, mimeType) }

    suspend fun searchGifs(query: String = "", offset: Int = 0, limit: Int = 24): List<GifItem> =
        withContext(Dispatchers.IO) { api.searchGifs(query, offset, limit) }

    suspend fun favoriteGifs(limit: Int = 100): List<GifItem> =
        withContext(Dispatchers.IO) { api.favoriteGifs(limit) }

    suspend fun setFavoriteGif(sourceUrl: String, favorite: Boolean) =
        withContext(Dispatchers.IO) { api.setFavoriteGif(sourceUrl, favorite) }

    suspend fun reportComment(commentId: Long, reason: String, explanation: String = "") =
        withContext(Dispatchers.IO) { api.reportComment(commentId, reason, explanation) }

    suspend fun blockCommentUser(userId: Long) =
        withContext(Dispatchers.IO) { api.blockCommentUser(userId) }

    suspend fun commentVoters(commentId: Long, type: String = "up"): List<CommentUser> =
        withContext(Dispatchers.IO) { api.commentVoters(commentId, type) }

    suspend fun editComment(commentId: Long, content: String): CommentItem? =
        withContext(Dispatchers.IO) { api.editComment(commentId, content) }

    suspend fun deleteComment(commentId: Long) = withContext(Dispatchers.IO) {
        api.deleteComment(commentId)
    }

    suspend fun voteComment(commentId: Long, vote: Int) = withContext(Dispatchers.IO) {
        api.voteComment(commentId, vote)
    }

    // Profile, Account Settings, History, Messages & For You --------------------------

    suspend fun publicProfile(username: String): PublicProfile = withContext(Dispatchers.IO) {
        api.publicProfile(username)
    }

    suspend fun userComments(username: String, limit: Int = 20, offset: Int = 0): List<UserCommentActivity> =
        withContext(Dispatchers.IO) { api.userComments(username, limit, offset) }

    suspend fun checkUsernameAvailable(username: String): Pair<Boolean, String?> =
        withContext(Dispatchers.IO) { api.checkUsernameAvailable(username) }

    suspend fun updateProfile(username: String? = null, description: String? = null) =
        withContext(Dispatchers.IO) {
            val updatedUsername = api.updateProfile(username, description)
            val current = accountPrefs.current
            if (current != null && !updatedUsername.isNullOrBlank()) {
                accountPrefs.save(current.copy(username = updatedUsername))
            }
        }

    suspend fun updateProfileVisibility(section: String, visibility: String) =
        withContext(Dispatchers.IO) { api.updateProfileVisibility(section, visibility) }

    suspend fun updatePassword(currentPassword: String, newPassword: String) =
        withContext(Dispatchers.IO) { api.updatePassword(currentPassword, newPassword) }

    suspend fun changeEmail(newEmail: String, password: String) =
        withContext(Dispatchers.IO) { api.changeEmail(newEmail, password) }

    suspend fun fetchAccountSettings(): AccountSettingsState = withContext(Dispatchers.IO) {
        val session = accountPrefs.current
        api.fetchAccountSettings(
            username = session?.username.orEmpty(),
            skipTokenBalance = session?.tokenFeaturesDisabled == true,
        )
    }

    suspend fun setContinueReadingEnabled(enabled: Boolean) =
        withContext(Dispatchers.IO) { api.setContinueReadingEnabled(enabled) }

    suspend fun setNewSeriesNotifications(enabled: Boolean) =
        withContext(Dispatchers.IO) { api.setNewSeriesNotifications(enabled) }

    suspend fun setCommentTint(tint: String) =
        withContext(Dispatchers.IO) { api.setCommentTint(tint) }

    suspend fun generateDiscordLinkCode(): String =
        withContext(Dispatchers.IO) { api.generateDiscordLinkCode() }

    suspend fun unlinkDiscord() = withContext(Dispatchers.IO) { api.unlinkDiscord() }

    suspend fun unblockCommentUser(userId: Long) =
        withContext(Dispatchers.IO) { api.unblockCommentUser(userId) }

    /** Combines synced cloud reading history with local reading progress (deduplicated by slug). */
    suspend fun readingHistory(): List<HistoryEntry> = withContext(Dispatchers.IO) {
        val local = store.localReadingHistory()
        val cloud = if (accountPrefs.current != null) {
            runCatching { api.historyPage(limit = 40, offset = 0) }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val merged = LinkedHashMap<String, HistoryEntry>()
        for (entry in cloud) {
            val key = entry.slug.ifBlank { entry.seriesId.toString() }
            merged[key] = entry
        }
        for (entry in local) {
            val key = entry.slug.ifBlank { entry.seriesId.toString() }
            val existing = merged[key]
            if (existing == null || entry.chapterNumber > existing.chapterNumber) {
                merged[key] = entry.copy(
                    id = existing?.id ?: entry.id,
                    fromCloud = existing != null,
                )
            }
        }
        merged.values.toList()
    }

    suspend fun deleteHistoryItem(entry: HistoryEntry) = withContext(Dispatchers.IO) {
        if (entry.fromCloud && accountPrefs.current != null && entry.id > 0L) {
            runCatching { api.deleteHistoryEntry(entry.id) }
        }
        val localSeriesId = entry.seriesId.takeIf { it > 0L }
            ?: store.seriesBySlug(entry.slug)?.id
        if (localSeriesId != null) {
            store.deleteProgress(localSeriesId)
        }
    }

    suspend fun unreadMessageCount(): Int = withContext(Dispatchers.IO) {
        if (accountPrefs.current == null) 0 else api.unreadMessageCount()
    }

    suspend fun conversations(): List<ConversationSummary> =
        withContext(Dispatchers.IO) { api.conversations() }

    suspend fun conversationMessages(conversationId: Long): List<DirectMessage> =
        withContext(Dispatchers.IO) {
            val me = accountPrefs.current?.username.orEmpty()
            api.conversationMessages(conversationId, me)
        }

    suspend fun markConversationRead(conversationId: Long) =
        withContext(Dispatchers.IO) { api.markConversationRead(conversationId) }

    suspend fun sendConversationMessage(conversationId: Long, text: String): DirectMessage =
        withContext(Dispatchers.IO) {
            val me = accountPrefs.current?.username.orEmpty()
            api.sendConversationMessage(conversationId, text, me)
        }

    suspend fun deleteConversationMessage(conversationId: Long, messageId: Long) =
        withContext(Dispatchers.IO) { api.deleteConversationMessage(conversationId, messageId) }

    suspend fun startDmConversation(username: String): Long =
        withContext(Dispatchers.IO) { api.startDmConversation(username) }

    suspend fun friends(): List<FriendItem> = withContext(Dispatchers.IO) { api.friends() }

    suspend fun friendRequests(): List<FriendItem> =
        withContext(Dispatchers.IO) { api.friendRequests() }

    suspend fun sendFriendRequest(username: String): String =
        withContext(Dispatchers.IO) { api.sendFriendRequest(username) }

    suspend fun respondFriendRequest(friendshipId: Long, accept: Boolean) =
        withContext(Dispatchers.IO) { api.respondFriendRequest(friendshipId, accept) }

    suspend fun removeFriend(friendshipId: Long) =
        withContext(Dispatchers.IO) { api.removeFriend(friendshipId) }

    /** Fetches cloud For You recommendations when eligible, falling back to local genre taste picks. */
    suspend fun forYouFeed(): ForYouFeed = withContext(Dispatchers.IO) {
        val cloud = if (accountPrefs.current != null) {
            runCatching { api.discoveryRecommendations() }.getOrNull()
        } else {
            null
        }
        if (cloud != null && cloud.items.isNotEmpty()) return@withContext cloud

        // Taste-based local fallback from followed genres + popular catalog
        val followed = store.followed()
        val followedSlugs = followed.mapTo(HashSet()) { it.slug }
        val topGenre = followed
            .flatMap { it.genres }
            .groupingBy { it.lowercase() }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
        val genres = runCatching { api.genres() }.getOrDefault(emptyList())
        val matchedSlug = topGenre?.let { g -> genres.firstOrNull { it.name.equals(g, ignoreCase = true) }?.slug }
        val candidates = runCatching {
            api.browse(
                offset = 0,
                limit = 24,
                filter = BrowseFilter(
                    genres = if (matchedSlug != null) setOf(matchedSlug) else emptySet(),
                    sort = "popular",
                    order = "desc",
                ),
            ).items
        }.getOrDefault(emptyList())
            .filterNot { it.slug in followedSlugs }

        ForYouFeed(
            items = candidates,
            isPersonalizedCloud = false,
            requiresMythic = cloud?.requiresMythic ?: (accountPrefs.current?.hasPremium != true),
        )
    }

    suspend fun submitChapterReport(
        seriesId: Long,
        chapterNumber: Double,
        category: String,
        details: String,
    ) = withContext(Dispatchers.IO) {
        val slug = store.series(seriesId)?.slug ?: error("Series not found")
        api.submitChapterReport(slug, chapterNumber, category, details)
    }

    /** Checks today's daily token claim status and current wallet balance without claiming. */
    suspend fun fetchDailyTokenStatus(): DailyTokenStatus = withContext(Dispatchers.IO) {
        val claimed = api.dailyTokenClaimStatus()
        val (balance, totalEarned) = runCatching { api.tokenBalance() }.getOrDefault(0 to 0)
        DailyTokenStatus(
            claimedToday = claimed,
            balance = balance,
            totalEarned = totalEarned,
            justClaimed = false,
        )
    }

    /** Checks status and claims today's free daily token if not yet claimed. */
    suspend fun claimDailyTokenIfNeeded(): DailyTokenStatus = withContext(Dispatchers.IO) {
        val alreadyClaimed = runCatching { api.dailyTokenClaimStatus() }.getOrDefault(false)
        if (alreadyClaimed) {
            val (balance, totalEarned) = runCatching { api.tokenBalance() }.getOrDefault(0 to 0)
            return@withContext DailyTokenStatus(
                claimedToday = true,
                balance = balance,
                totalEarned = totalEarned,
                justClaimed = false,
            )
        }
        val (claimed, newBalance) = api.claimDailyToken()
        val (balance, totalEarned) = if (newBalance != null) {
            newBalance to 0
        } else {
            runCatching { api.tokenBalance() }.getOrDefault(0 to 0)
        }
        DailyTokenStatus(
            claimedToday = claimed,
            balance = balance,
            totalEarned = totalEarned,
            justClaimed = claimed,
        )
    }

    // Reader --------------------------------------------------------------------------

    /**
     * Reads a chapter. Downloaded chapters come back as local files; otherwise the page
     * URLs are returned and the caller caches them through [cachePages] before rendering.
     */
    suspend fun reader(
        seriesId: Long,
        number: Double,
        bypassCache: Boolean = false,
    ): ReaderContent =
        withContext(Dispatchers.IO) {
            val row = store.series(seriesId)
            val chapter = store.chapter(seriesId, number)
            val chapters = store.chapters(seriesId)

            val localDir = chapter?.localDir
            if (!bypassCache && chapter?.pagesJson != null && localDir != null) {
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
                    return@withContext ReaderContent(
                        pages = pages,
                        chapters = chapters,
                        offline = true,
                        chapterId = chapter.chapterId,
                        chapterTitle = chapter.title,
                    )
                }
            }

            val slug = row?.slug ?: error("Series $seriesId is not in the library")
            if (bypassCache) chapterDetailCache.remove(chapterCacheKey(slug, number))
            val detail = fetchChapterDetailCached(slug, number)
            val resolvedChapterId = detail.id.takeIf { it > 0L } ?: (chapter?.chapterId ?: 0L)
            val resolvedTitle = detail.chapterTitle ?: chapter?.title
            if (detail.locked) {
                return@withContext ReaderContent(
                    pages = emptyList(),
                    chapters = chapters,
                    offline = false,
                    recommended = detail.recommended,
                    locked = true,
                    chapterId = resolvedChapterId,
                    chapterTitle = resolvedTitle,
                    unlockTime = detail.unlockTime ?: chapter?.earlyAccessUntil,
                )
            }
            if (detail.pages.isEmpty()) error("This chapter has no pages.")

            if (chapter?.isPremium == true) {
                store.markChapterUnlocked(seriesId, number)
            }

            ReaderContent(
                pages = detail.pages.map { page ->
                    ReaderPage(
                        file = null,
                        url = page.url,
                        width = page.width,
                        height = page.height,
                    )
                },
                chapters = store.chapters(seriesId).ifEmpty { chapters },
                offline = false,
                recommended = detail.recommended,
                locked = false,
                chapterId = resolvedChapterId,
                chapterTitle = resolvedTitle,
            )
        }

    /** Fetches current token balance from `/api/tokens/balance`, caching it locally. */
    suspend fun fetchTokenBalance(): Int? = withContext(Dispatchers.IO) {
        if (accountPrefs.current == null) return@withContext null
        val live = runCatching { api.tokenBalance().first }.getOrNull()
        if (live != null) {
            appPrefs.update { it.copy(lastKnownTokenBalance = live) }
            return@withContext live
        }
        appPrefs.current.lastKnownTokenBalance.takeIf { it >= 0 }
    }

    /**
     * Spends [cost] tokens (default 5) via `POST /api/tokens/spend`, marks the chapter unlocked
     * locally, refreshes token balance, and immediately fetches the unlocked chapter pages.
     */
    suspend fun unlockChapterWithTokens(
        seriesId: Long,
        number: Double,
        chapterId: Long,
        cost: Int = AsuraClient.CHAPTER_UNLOCK_TOKEN_COST,
    ): Pair<ReaderContent, Int?> = withContext(Dispatchers.IO) {
        if (accountPrefs.current == null) error("Sign in to unlock chapters with tokens.")
        val row = store.series(seriesId) ?: error("Series not found.")
        val resolvedId = chapterId.takeIf { it > 0L }
            ?: store.chapter(seriesId, number)?.chapterId?.takeIf { it > 0L }
            ?: api.chapter(row.slug, number).id.takeIf { it > 0L }
            ?: error("Could not resolve chapter ID for token unlock.")

        val spendBalance = api.spendTokensToUnlock(resolvedId, cost)
        val updatedBalance = runCatching { api.tokenBalance().first }.getOrNull()
            ?: spendBalance
            ?: appPrefs.current.lastKnownTokenBalance.takeIf { it >= 0 }?.let { (it - cost).coerceAtLeast(0) }
        if (updatedBalance != null) {
            appPrefs.update { it.copy(lastKnownTokenBalance = updatedBalance) }
        }

        store.markChapterUnlocked(seriesId, number)
        chapterDetailCache.remove(chapterCacheKey(row.slug, number))

        // Fetch freshly unlocked pages via `/api/series/{slug}/chapters/{number}?unlock_check=...`
        val content = reader(seriesId, number, bypassCache = true)
        if (content.locked || content.pages.isEmpty()) {
            val apiDetail = api.chapterAccess(row.slug, number, bypassCache = true)
            if (!apiDetail.locked && apiDetail.pages.isNotEmpty()) {
                val unlocked = ReaderContent(
                    pages = apiDetail.pages.map { p -> ReaderPage(null, p.url, p.width, p.height) },
                    chapters = store.chapters(seriesId),
                    offline = false,
                    recommended = content.recommended,
                    locked = false,
                    chapterId = apiDetail.id.takeIf { it > 0L } ?: resolvedId,
                    chapterTitle = apiDetail.chapterTitle ?: content.chapterTitle,
                )
                return@withContext unlocked to updatedBalance
            }
            error("Chapter was unlocked, but pages aren't ready yet. Tap Retry.")
        }
        content to updatedBalance
    }

    /** Returns the online cache folder for a chapter (creating it on demand). */
    fun onlineCacheDir(seriesId: Long, number: Double): File =
        File(context.cacheDir, "online/$seriesId/${number.chapterKey()}").also { it.mkdirs() }

    /** Returns an already-cached local file for a page if present and non-empty. */
    fun cachedPageFile(seriesId: Long, number: Double, index: Int): File? {
        val file = File(context.cacheDir, "online/$seriesId/${number.chapterKey()}/${pageFileName(index)}")
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    /** Downloads a single online chapter page into the online cache and returns its local file. */
    suspend fun cacheSinglePage(
        seriesId: Long,
        number: Double,
        index: Int,
        url: String,
    ): File = withContext(Dispatchers.IO) {
        val directory = onlineCacheDir(seriesId, number)
        val target = File(directory, pageFileName(index))
        if (!target.exists() || target.length() == 0L) {
            api.downloadImage(url, target)
        }
        target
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
     * Silently warms the online cache for the next chapter (first [maxPages] panels in parallel,
     * plus caches its parsed page list in memory) so tapping "Next Chapter" opens Panel 1 on frame 0.
     */
    suspend fun preloadChapter(seriesId: Long, number: Double, maxPages: Int = 5) = withContext(Dispatchers.IO) {
        runCatching {
            val chapter = store.chapter(seriesId, number)
            if (chapter?.downloaded == true || chapter?.isPremium == true) return@runCatching
            val slug = store.series(seriesId)?.slug ?: return@runCatching
            val detail = fetchChapterDetailCached(slug, number)
            if (detail.locked || detail.pages.isEmpty()) return@runCatching
            val directory = File(context.cacheDir, "online/$seriesId/${number.chapterKey()}")
            directory.mkdirs()
            val limit = if (maxPages > 0) minOf(maxPages, detail.pages.size) else detail.pages.size
            val cursor = AtomicInteger(0)
            coroutineScope {
                repeat(minOf(3, limit)) {
                    launch(Dispatchers.IO) {
                        while (true) {
                            val index = cursor.getAndIncrement()
                            if (index >= limit) break
                            val page = detail.pages[index]
                            val target = File(directory, pageFileName(index))
                            if (!target.exists() || target.length() == 0L) {
                                runCatching { api.downloadImage(page.url, target) }
                            }
                        }
                    }
                }
            }
            enforceOnlineCacheCap()
        }
    }

    /** Prunes oldest cached online chapter folders if total online cache exceeds user's MB cap. */
    fun enforceOnlineCacheCap() {
        runCatching {
            val root = File(context.cacheDir, "online")
            if (!root.exists()) return@runCatching
            val capBytes = appPrefs.current.onlineCacheCapMb.toLong().coerceAtLeast(50L) * 1024L * 1024L
            val chapterDirs = mutableListOf<Triple<File, Long, Long>>()
            var total = 0L
            root.listFiles()?.forEach { seriesDir ->
                seriesDir.listFiles()?.forEach { chDir ->
                    if (chDir.isDirectory) {
                        val size = directoryBytes(chDir)
                        total += size
                        chapterDirs += Triple(chDir, chDir.lastModified(), size)
                    }
                }
            }
            if (total <= capBytes) return@runCatching
            chapterDirs.sortBy { it.second } // oldest modified first
            for ((dir, _, size) in chapterDirs) {
                if (total <= capBytes * 8 / 10) break
                if (dir.deleteRecursively()) total -= size
            }
        }
    }

    /**
     * Deletes finished downloaded chapters for [seriesId] (`readPercent >= FINISHED_READ_PERCENT`),
     * keeping the [keepLast] most recently finished chapters as a re-read buffer (unread/unfinished
     * downloads are never deleted and never consume the buffer) and never removing [excludeChapter].
     */
    suspend fun cleanupReadDownloads(seriesId: Long, excludeChapter: Double? = null): Int = withContext(Dispatchers.IO) {
        val keepLast = appPrefs.current.keepLastDownloaded.coerceAtLeast(0)
        val downloaded = store.downloadedChapters(seriesId)
        val victims = selectFinishedDownloadsToDelete(downloaded, keepLast, excludeChapter)
        var removed = 0
        for (ch in victims) {
            ch.localDir?.let { runCatching { File(it).deleteRecursively() } }
            store.clearChapter(seriesId, ch.number)
            removed++
        }
        removed
    }

    companion object {
        const val FINISHED_READ_PERCENT = 92

        /**
         * Pure-JVM selector: keeps the [keepLast] most recently finished downloaded chapters as a
         * re-read buffer, and marks only older finished downloads (`isRead && readPercent >= 92`)
         * for deletion. Unread/partial downloads are never deleted and do not consume the buffer.
         */
        internal fun selectFinishedDownloadsToDelete(
            downloaded: List<ChapterRow>,
            keepLast: Int,
            excludeChapter: Double? = null,
        ): List<ChapterRow> {
            val finished = downloaded
                .filter { ch -> ch.isRead && ch.readPercent >= FINISHED_READ_PERCENT }
                .sortedWith(
                    compareByDescending<ChapterRow> { it.readAt ?: 0L }
                        .thenByDescending { it.number },
                )
            val toKeep = finished.take(keepLast.coerceAtLeast(0)).mapTo(HashSet()) { it.number }
            return finished.filter { ch ->
                ch.number != excludeChapter && ch.number !in toKeep
            }
        }
    }

    suspend fun deleteDownloads(seriesId: Long, numbers: Collection<Double>) = withContext(Dispatchers.IO) {
        numbers.forEach { num ->
            val chapter = store.chapter(seriesId, num)
            chapter?.localDir?.let { runCatching { File(it).deleteRecursively() } }
            store.clearChapter(seriesId, num)
        }
    }

    // Downloads & Storage -------------------------------------------------------------

    fun seriesStorageBytes(seriesId: Long): Long = directoryBytes(downloadsDir(seriesId))

    fun onlineCacheBytes(): Long = directoryBytes(File(context.cacheDir, "online"))

    suspend fun clearOnlineCache() = withContext(Dispatchers.IO) {
        runCatching { File(context.cacheDir, "online").deleteRecursively() }
        app.asura.reader.data.reader.SmartScrollAnalyzer.clear()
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
