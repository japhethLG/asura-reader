package app.asura.reader.data.work

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import app.asura.reader.MainActivity
import app.asura.reader.R
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.remote.PageCodec
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.data.remote.pageFileName
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * Downloads one chapter using up to 3 concurrent page workers into `files/chapters/<seriesId>/<number>/0000.webp`.
 * Promotes itself to a `dataSync` Foreground Service while active so downloads continue reliably in the background,
 * and reuses already-cached online reader files whenever present.
 */
class DownloadChapterWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val seriesId = inputData.getLong(KEY_SERIES_ID, -1L)
        val number = inputData.getDouble(KEY_NUMBER, Double.NaN)
        val title = runCatching { if (seriesId > 0L) Graph.store.series(seriesId)?.title else null }
            .getOrNull()
            .orEmpty()
        return buildForegroundInfo(
            title = title.ifBlank { "Downloading chapters" },
            subtitle = if (number.isNaN()) "Preparing offline download…" else "${number.chapterLabel()} · Preparing…",
            done = 0,
            total = 0,
        )
    }

    override suspend fun doWork(): Result {
        val seriesId = inputData.getLong(KEY_SERIES_ID, -1L)
        val slug = inputData.getString(KEY_SLUG)
        val number = inputData.getDouble(KEY_NUMBER, Double.NaN)

        if (seriesId <= 0L || slug.isNullOrBlank() || number.isNaN()) return Result.failure()

        val store = Graph.store
        val repo = Graph.repo
        val seriesTitle = store.series(seriesId)?.title.orEmpty()

        return try {
            // Cap concurrent chapter downloads to 2 so remaining chapters stay QUEUED cleanly
            // and foreground browsing/series pages stay fast and responsive.
            activeChapterSlots.withPermit {
                if (isStopped) throw CancellationException("Download stopped")
                store.setChapterState(seriesId, number, ChapterState.DOWNLOADING)
                // Best-effort foreground promotion: keeps downloads alive in background when started
                // in foreground or with battery optimization disabled; falls back cleanly otherwise.
                runCatching {
                    setForeground(
                        buildForegroundInfo(
                            title = seriesTitle.ifBlank { "Downloading chapters" },
                            subtitle = "${number.chapterLabel()} · Fetching pages…",
                            done = 0,
                            total = 0,
                        ),
                    )
                }

                val detail = Graph.api.chapter(slug, number, useDownloadPool = true)
                if (detail.locked || detail.pages.isEmpty()) {
                    store.setChapterState(seriesId, number, ChapterState.FAILED)
                    return@withPermit Result.failure()
                }

                val directory = File(
                    Graph.app.filesDir,
                    "chapters/$seriesId/${number.chapterKey()}",
                )
                if (directory.exists()) directory.deleteRecursively()
                if (!directory.mkdirs()) throw IOException("Could not create $directory")

                val total = detail.pages.size
                store.setChapterProgress(seriesId, number, 0, total)
                updateProgressNotification(seriesTitle, number, 0, total)
                val cursor = AtomicInteger(0)
                val completed = AtomicInteger(0)

                coroutineScope {
                    val workers = minOf(3, total)
                    repeat(workers) {
                        launch(Dispatchers.IO) {
                            while (true) {
                                if (isStopped) throw CancellationException("Download stopped")
                                val index = cursor.getAndIncrement()
                                if (index >= total) break
                                val page = detail.pages[index]
                                val target = File(directory, pageFileName(index))
                                val cached = repo.cachedPageFile(seriesId, number, index)
                                if (cached != null) {
                                    cached.copyTo(target, overwrite = true)
                                } else {
                                    Graph.api.downloadImage(page.url, target)
                                }
                                val done = completed.incrementAndGet()
                                if (done == 1 || done % 2 == 0 || done == total) {
                                    store.setChapterProgress(seriesId, number, done, total)
                                    if (done == 1 || done % 4 == 0 || done == total) {
                                        updateProgressNotification(seriesTitle, number, done, total)
                                    }
                                }
                            }
                        }
                    }
                }

                if (isStopped) {
                    directory.deleteRecursively()
                    restoreStateAfterStop(store, seriesId, number)
                    return@withPermit Result.retry()
                }

                store.markDownloaded(
                    seriesId = seriesId,
                    number = number,
                    localDir = directory.absolutePath,
                    pagesJson = PageCodec.encode(detail.pages),
                    pageCount = total,
                )
                if (Graph.appPrefs.current.notifyDownloads) {
                    AppNotifications.notifyChapterDownloaded(
                        context = applicationContext,
                        seriesId = seriesId,
                        seriesTitle = seriesTitle,
                        chapterNumber = number,
                    )
                }
                Result.success()
            }
        } catch (cancelled: CancellationException) {
            val directory = File(Graph.app.filesDir, "chapters/$seriesId/${number.chapterKey()}")
            runCatching { directory.deleteRecursively() }
            restoreStateAfterStop(store, seriesId, number)
            throw cancelled
        } catch (error: Exception) {
            store.setChapterState(seriesId, number, ChapterState.FAILED)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    /**
     * Distinguishes explicit user cancellation (Downloads.cancel sets NONE and STOP_REASON_CANCELLED_BY_APP)
     * from OS/WorkManager background preemption, keeping preempted chapters QUEUED so they resume cleanly.
     */
    private fun restoreStateAfterStop(
        store: app.asura.reader.data.local.LibraryStore,
        seriesId: Long,
        number: Double,
    ) {
        val currentState = runCatching { store.chapter(seriesId, number)?.state }.getOrNull()
        val cancelledByApp = stopReason == WorkInfo.STOP_REASON_CANCELLED_BY_APP || currentState == ChapterState.NONE
        if (cancelledByApp) {
            store.setChapterState(seriesId, number, ChapterState.NONE)
        } else if (currentState == ChapterState.DOWNLOADING) {
            store.setChapterState(seriesId, number, ChapterState.QUEUED)
        }
    }

    private fun updateProgressNotification(
        seriesTitle: String,
        number: Double,
        done: Int,
        total: Int,
    ) {
        runCatching {
            val nm = applicationContext.getSystemService(NotificationManager::class.java) ?: return
            if (!nm.areNotificationsEnabled()) return
            val info = buildForegroundInfo(
                title = seriesTitle.ifBlank { "Downloading chapters" },
                subtitle = "${number.chapterLabel()} · $done / $total pages",
                done = done,
                total = total,
            )
            nm.notify(FOREGROUND_NOTIFICATION_ID, info.notification)
        }
    }

    private fun buildForegroundInfo(
        title: String,
        subtitle: String,
        done: Int,
        total: Int,
    ): ForegroundInfo {
        AppNotifications.ensureChannels(applicationContext)
        val openDownloads = PendingIntent.getActivity(
            applicationContext,
            FOREGROUND_NOTIFICATION_ID,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(AppNotifications.EXTRA_OPEN_ROUTE, "downloads")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val indeterminate = total <= 0
        val notif = NotificationCompat.Builder(applicationContext, AppNotifications.CHANNEL_DOWNLOAD_PROGRESS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total.coerceAtLeast(0), done.coerceIn(0, total.coerceAtLeast(0)), indeterminate)
            .setContentIntent(openDownloads)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                FOREGROUND_NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            ForegroundInfo(FOREGROUND_NOTIFICATION_ID, notif)
        }
    }

    companion object {
        const val KEY_SERIES_ID = "series_id"
        const val KEY_SLUG = "slug"
        const val KEY_NUMBER = "number"
        private const val FOREGROUND_NOTIFICATION_ID = 201
        private val activeChapterSlots = Semaphore(2)
    }
}
