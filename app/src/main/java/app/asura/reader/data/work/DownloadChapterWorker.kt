package app.asura.reader.data.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.remote.PageCodec
import app.asura.reader.data.remote.chapterKey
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
 * Downloads one chapter using 4 concurrent workers into `files/chapters/<seriesId>/<number>/0000.webp`.
 * Reuses already-cached online reader files whenever present so panels you just read aren't re-fetched.
 */
class DownloadChapterWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val seriesId = inputData.getLong(KEY_SERIES_ID, -1L)
        val slug = inputData.getString(KEY_SLUG)
        val number = inputData.getDouble(KEY_NUMBER, Double.NaN)

        if (seriesId <= 0L || slug.isNullOrBlank() || number.isNaN()) return Result.failure()

        val store = Graph.store
        val repo = Graph.repo

        return try {
            // Cap concurrent chapter downloads to 2 so remaining chapters stay QUEUED cleanly
            // and foreground browsing/series pages stay fast and responsive.
            activeChapterSlots.withPermit {
                if (isStopped) throw CancellationException("Download stopped")
                store.setChapterState(seriesId, number, ChapterState.DOWNLOADING)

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
                                }
                            }
                        }
                    }
                }

                if (isStopped) {
                    directory.deleteRecursively()
                    store.setChapterState(seriesId, number, ChapterState.NONE)
                    return@withPermit Result.failure()
                }

                store.markDownloaded(
                    seriesId = seriesId,
                    number = number,
                    localDir = directory.absolutePath,
                    pagesJson = PageCodec.encode(detail.pages),
                    pageCount = total,
                )
                if (Graph.appPrefs.current.notifyDownloads) {
                    val title = store.series(seriesId)?.title.orEmpty()
                    AppNotifications.notifyChapterDownloaded(
                        context = applicationContext,
                        seriesId = seriesId,
                        seriesTitle = title,
                        chapterNumber = number,
                    )
                }
                Result.success()
            }
        } catch (cancelled: CancellationException) {
            val directory = File(Graph.app.filesDir, "chapters/$seriesId/${number.chapterKey()}")
            runCatching { directory.deleteRecursively() }
            store.setChapterState(seriesId, number, ChapterState.NONE)
            throw cancelled
        } catch (error: Exception) {
            store.setChapterState(seriesId, number, ChapterState.FAILED)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_SERIES_ID = "series_id"
        const val KEY_SLUG = "slug"
        const val KEY_NUMBER = "number"
        private val activeChapterSlots = Semaphore(2)
    }
}
