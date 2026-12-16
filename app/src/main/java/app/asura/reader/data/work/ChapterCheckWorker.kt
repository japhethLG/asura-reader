package app.asura.reader.data.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.remote.BrowseFilter
import app.asura.reader.data.remote.ChapterRef
import app.asura.reader.data.remote.SeriesSummary
import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Pure diffing helper so JVM unit tests can verify new-chapter & unlock detection. */
object NewChapterDetector {
    fun findNewlyAvailable(
        previous: List<ChapterRow>,
        latest: List<ChapterRef>,
        includePremium: Boolean,
    ): List<ChapterRef> {
        if (previous.isEmpty()) return emptyList()
        val knownAvailable = previous
            .filter { !it.isPremium || includePremium }
            .mapTo(HashSet()) { it.number }
        return latest
            .filter { (!it.isPremium || includePremium) && it.number !in knownAvailable }
            .sortedBy { it.number }
    }
}

/**
 * Pure dynamic-update planner (JVM-testable):
 * 1. Matches followed titles against the single-request `/api/series?sort=latest` feed so we
 *    only fetch full series HTML for titles that actually changed, had an early-access timer
 *    expire, or haven't been checked in 24h.
 * 2. Computes the exact next `early_access_until` unlock instant so WorkManager can wake up
 *    ~90 seconds after a chapter unlocks.
 * 3. Adapts background polling frequency to your library's actual release cadence:
 *    - 30m when an ongoing title is due within 12h (or overdue),
 *    - 90m for an active ongoing library,
 *    - 360m (6h) when all followed titles are completed/hiatus/quiet.
 */
object DynamicUpdatePlanner {

    private val STALE_FALLBACK = Duration.ofHours(24)

    fun selectCandidates(
        followed: List<SeriesRow>,
        chaptersBySeries: Map<Long, List<ChapterRow>>,
        latestFeed: List<SeriesSummary>,
        now: Instant = Instant.now(),
    ): List<SeriesRow> {
        val byId = latestFeed.associateBy { it.id }
        val bySlug = latestFeed.associateBy { it.slug }

        return followed.filter { series ->
            val localChapters = chaptersBySeries[series.id].orEmpty()
            val remote = byId[series.id] ?: bySlug[series.slug]

            // 1. Appears in the latest feed with newer count or newer timestamp
            val feedChanged = remote != null && (
                remote.chapterCount > series.chapterCount ||
                    isNewerTimestamp(remote.lastChapterAt, newestLocalTimestamp(localChapters))
                )

            // 2. A previously locked early-access chapter has reached its unlock time
            val unlockExpired = localChapters.any { ch ->
                ch.isPremium && parseInstant(ch.earlyAccessUntil)?.let { !it.isAfter(now) } == true
            }

            // 3. Safety net if not refreshed in 24h (e.g., dropped out of top 50 latest)
            val stale = series.refreshedAt <= 0L ||
                Duration.between(Instant.ofEpochMilli(series.refreshedAt), now) >= STALE_FALLBACK

            feedChanged || unlockExpired || stale
        }
    }

    fun nextUnlockInstant(
        chaptersBySeries: Map<Long, List<ChapterRow>>,
        now: Instant = Instant.now(),
    ): Instant? = chaptersBySeries.values
        .asSequence()
        .flatten()
        .filter { it.isPremium }
        .mapNotNull { parseInstant(it.earlyAccessUntil) }
        .filter { it.isAfter(now) }
        .minOrNull()

    fun recommendedIntervalMinutes(
        followed: List<SeriesRow>,
        chaptersBySeries: Map<Long, List<ChapterRow>>,
        now: Instant = Instant.now(),
    ): Int {
        val ongoing = followed.filter {
            it.status.isBlank() || it.status.equals("ongoing", ignoreCase = true)
        }
        if (ongoing.isEmpty()) return 360

        val dueSoon = ongoing.any { series ->
            val times = chaptersBySeries[series.id].orEmpty()
                .mapNotNull { parseInstant(it.publishedAt) }
                .sortedDescending()
            if (times.size < 2) return@any false
            val gapsHours = times.take(6).zipWithNext { newer, older ->
                Duration.between(older, newer).toHours().coerceIn(24L, 24L * 30L)
            }.sorted()
            val medianGapHours = gapsHours[gapsHours.size / 2]
            val predictedNext = times.first().plus(Duration.ofHours(medianGapHours))
            // Due within 12 hours or already overdue (up to 48h past expected release)
            val hoursUntil = Duration.between(now, predictedNext).toHours()
            hoursUntil in -48L..12L
        }

        return if (dueSoon) 30 else 90
    }

    private fun newestLocalTimestamp(chapters: List<ChapterRow>): Instant? =
        chapters.mapNotNull { parseInstant(it.publishedAt) }.maxOrNull()

    private fun isNewerTimestamp(remoteIso: String?, localLatest: Instant?): Boolean {
        val remote = parseInstant(remoteIso) ?: return false
        if (localLatest == null) return true
        return remote.isAfter(localLatest.plusSeconds(5))
    }

    fun parseInstant(iso: String?): Instant? {
        if (iso.isNullOrBlank()) return null
        return runCatching { OffsetDateTime.parse(iso).toInstant() }.getOrNull()
    }
}

data class ChapterCheckReport(
    val seriesChecked: Int,
    val newChaptersFound: Int,
    val chaptersAutoQueued: Int,
    val usedFastFeed: Boolean = false,
)

/**
 * Periodic & one-shot worker that runs a fast 1-request delta check against Asura's latest
 * feed, fetches only changed or newly unlocked titles, notifies the user, and queues
 * auto-downloads for marked titles.
 */
class ChapterCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = Graph.appPrefs.current
        if (!settings.checkNewChapters && !settings.autoDownloadEnabled) {
            return Result.success()
        }
        return runCatching {
            ChapterChecker.runFastCheck(applicationContext)
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}

object ChapterChecker {

    private const val PERIODIC_WORK_NAME = "asura-chapter-check"
    private const val UNLOCK_WORK_NAME = "asura-unlock-check"
    private const val FOREGROUND_DEBOUNCE_MS = 10 * 60 * 1000L // 10 minutes
    private const val UNLOCK_BUFFER_SECONDS = 90L

    fun syncSchedule(context: Context) {
        val settings = Graph.appPrefs.current
        val wm = WorkManager.getInstance(context)
        if (!settings.checkNewChapters && !settings.autoDownloadEnabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(UNLOCK_WORK_NAME)
            return
        }

        val intervalMinutes = if (settings.smartSchedule) {
            settings.nextAdaptiveMinutes.toLong().coerceIn(15L, 360L)
        } else {
            (settings.checkIntervalHours.toLong().coerceAtLeast(1L)) * 60L
        }

        val network = if (settings.checkWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = PeriodicWorkRequestBuilder<ChapterCheckWorker>(intervalMinutes, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .build()

        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )

        // Schedule exact precision wakeup for the earliest upcoming early-access unlock.
        val unlockAt = settings.nextUnlockCheckAt
        val nowMs = System.currentTimeMillis()
        if (settings.smartSchedule && unlockAt > nowMs) {
            val delayMs = (unlockAt - nowMs) + UNLOCK_BUFFER_SECONDS * 1000L
            val unlockRequest = OneTimeWorkRequestBuilder<ChapterCheckWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                .build()
            wm.enqueueUniqueWork(
                UNLOCK_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                unlockRequest,
            )
        } else {
            wm.cancelUniqueWork(UNLOCK_WORK_NAME)
        }
    }

    /** Lightweight foreground check when returning to the app (debounced to 10 min). */
    suspend fun checkOnResumeIfStale(context: Context) {
        val settings = Graph.appPrefs.current
        if (!settings.checkNewChapters) return
        val elapsed = System.currentTimeMillis() - settings.lastChapterCheckAt
        if (elapsed < FOREGROUND_DEBOUNCE_MS) return
        runCatching { runFastCheck(context) }
    }

    /**
     * Dynamic 1-request fast check: reads the top-50 latest updated series in a single JSON
     * call and only fetches full HTML for followed titles that changed, unlocked, or went stale.
     */
    suspend fun runFastCheck(context: Context): ChapterCheckReport = withContext(Dispatchers.IO) {
        val store = Graph.store
        val followed = store.followed()
        if (followed.isEmpty()) {
            Graph.appPrefs.update { it.copy(lastChapterCheckAt = System.currentTimeMillis()) }
            return@withContext ChapterCheckReport(0, 0, 0, usedFastFeed = true)
        }

        val chaptersMap = followed.associate { it.id to store.chapters(it.id) }
        val latestFeed = runCatching {
            Graph.api.browse(0, 50, BrowseFilter(sort = "latest", order = "desc")).items
        }.getOrNull()

        val targets = if (latestFeed != null) {
            DynamicUpdatePlanner.selectCandidates(followed, chaptersMap, latestFeed)
        } else {
            followed
        }

        val report = checkTargets(context, targets, usedFastFeed = latestFeed != null)
        recomputeSmartSchedule(context)
        report
    }

    /** Full check across every followed series (used by explicit manual refresh). */
    suspend fun runCheck(context: Context): ChapterCheckReport = withContext(Dispatchers.IO) {
        val followed = Graph.store.followed()
        val report = checkTargets(context, followed, usedFastFeed = false)
        recomputeSmartSchedule(context)
        report
    }

    private suspend fun checkTargets(
        context: Context,
        targets: List<SeriesRow>,
        usedFastFeed: Boolean,
    ): ChapterCheckReport {
        val store = Graph.store
        val api = Graph.api
        val settings = Graph.appPrefs.current
        val includePremium = Graph.accountPrefs.current?.hasPremium == true

        var checked = 0
        var totalNew = 0
        var totalQueued = 0

        for (series in targets) {
            val previous = store.chapters(series.id)
            val detail = runCatching { api.series(series.slug) }.getOrNull() ?: continue
            checked++
            store.upsertSeries(detail, followed = true)

            val fresh = NewChapterDetector.findNewlyAvailable(
                previous = previous,
                latest = detail.chapters,
                includePremium = includePremium,
            )
            if (fresh.isEmpty()) continue

            val numbers = fresh.map { it.number }
            totalNew += numbers.size

            val shouldAutoDownload = series.autoDownload ||
                (settings.autoDownloadEnabled && settings.autoDownloadAllFollowed)
            if (shouldAutoDownload) {
                Downloads.enqueue(
                    context = context,
                    seriesId = series.id,
                    slug = detail.slug,
                    numbers = numbers,
                    wifiOnly = settings.autoDownloadWifiOnly,
                )
                totalQueued += numbers.size
            }

            if (settings.notifyNewChapters) {
                AppNotifications.notifyNewChapters(
                    context = context,
                    seriesId = series.id,
                    seriesTitle = detail.title,
                    newChapters = numbers,
                    autoDownloading = shouldAutoDownload,
                )
            }
        }

        Graph.appPrefs.update { it.copy(lastChapterCheckAt = System.currentTimeMillis()) }

        // Also check unread Asura DMs & incoming friend requests if signed in and social alerts are on.
        if (settings.notifySocialAlerts && Graph.accountPrefs.current != null) {
            runCatching {
                val unreadDms = api.unreadMessageCount()
                val incomingReqs = api.friendRequests().count { it.direction == "incoming" }
                val newDms = unreadDms > settings.lastNotifiedUnreadDms
                val newReqs = incomingReqs > settings.lastNotifiedFriendReqs
                if (newDms || newReqs) {
                    AppNotifications.notifySocialAlert(context, unreadDms, incomingReqs)
                }
                Graph.appPrefs.update {
                    it.copy(
                        lastNotifiedUnreadDms = unreadDms,
                        lastNotifiedFriendReqs = incomingReqs,
                    )
                }
            }
        }

        return ChapterCheckReport(
            seriesChecked = checked,
            newChaptersFound = totalNew,
            chaptersAutoQueued = totalQueued,
            usedFastFeed = usedFastFeed,
        )
    }

    /** Recomputes adaptive cadence + next early-access unlock alarm and updates WorkManager. */
    fun recomputeSmartSchedule(context: Context) {
        val store = Graph.store
        val followed = store.followed()
        val chaptersMap = followed.associate { it.id to store.chapters(it.id) }
        val now = Instant.now()
        val adaptiveMin = DynamicUpdatePlanner.recommendedIntervalMinutes(followed, chaptersMap, now)
        val nextUnlockMs = DynamicUpdatePlanner.nextUnlockInstant(chaptersMap, now)?.toEpochMilli() ?: 0L

        Graph.appPrefs.update {
            it.copy(
                nextAdaptiveMinutes = adaptiveMin,
                nextUnlockCheckAt = nextUnlockMs,
            )
        }
        syncSchedule(context)
    }
}
