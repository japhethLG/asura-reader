package app.asura.reader.data.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.remote.ChapterRef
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

data class ChapterCheckReport(
    val seriesChecked: Int,
    val newChaptersFound: Int,
    val chaptersAutoQueued: Int,
)

/**
 * Periodic worker that checks followed series for new (or newly unlocked) chapters,
 * posts notifications, and queues auto-downloads for marked titles.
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
            ChapterChecker.runCheck(applicationContext)
            Result.success()
        }.getOrElse {
            if (runAttemptCount < 2) Result.retry() else Result.success()
        }
    }
}

object ChapterChecker {

    private const val WORK_NAME = "asura-chapter-check"

    fun syncSchedule(context: Context) {
        val settings = Graph.appPrefs.current
        val wm = WorkManager.getInstance(context)
        if (!settings.checkNewChapters) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }

        val network = if (settings.checkWifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = PeriodicWorkRequestBuilder<ChapterCheckWorker>(
            settings.checkIntervalHours.toLong().coerceAtLeast(1L),
            TimeUnit.HOURS,
        )
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .build()

        wm.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    suspend fun runCheck(context: Context): ChapterCheckReport = withContext(Dispatchers.IO) {
        val store = Graph.store
        val api = Graph.api
        val settings = Graph.appPrefs.current
        val includePremium = Graph.accountPrefs.current?.hasPremium == true

        val followed = store.followed()
        var checked = 0
        var totalNew = 0
        var totalQueued = 0

        for (series in followed) {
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
        ChapterCheckReport(
            seriesChecked = checked,
            newChaptersFound = totalNew,
            chaptersAutoQueued = totalQueued,
        )
    }
}
