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
import kotlinx.coroutines.CancellationException

/**
 * Downloads one chapter: fetch the chapter page, then pull every image to
 * `files/chapters/<seriesId>/<number>/0000.webp`. Progress is written to the database on
 * every few pages, so the UI only has to observe the library.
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

        return try {
            store.setChapterState(seriesId, number, ChapterState.DOWNLOADING)

            val detail = Graph.api.chapter(slug, number)
            if (detail.locked || detail.pages.isEmpty()) {
                store.setChapterState(seriesId, number, ChapterState.FAILED)
                return Result.failure()
            }

            val directory = File(
                Graph.app.filesDir,
                "chapters/$seriesId/${number.chapterKey()}",
            )
            if (directory.exists()) directory.deleteRecursively()
            if (!directory.mkdirs()) throw IOException("Could not create $directory")

            detail.pages.forEachIndexed { index, page ->
                if (isStopped) {
                    directory.deleteRecursively()
                    store.setChapterState(seriesId, number, ChapterState.NONE)
                    return Result.failure()
                }
                Graph.api.downloadImage(page.url, File(directory, pageFileName(index)))
                if (index % 3 == 0 || index == detail.pages.lastIndex) {
                    store.setChapterProgress(seriesId, number, index + 1, detail.pages.size)
                }
            }

            store.markDownloaded(
                seriesId = seriesId,
                number = number,
                localDir = directory.absolutePath,
                pagesJson = PageCodec.encode(detail.pages),
                pageCount = detail.pages.size,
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
        } catch (cancelled: CancellationException) {
            store.setChapterState(seriesId, number, ChapterState.NONE)
            throw cancelled
        } catch (error: Exception) {
            store.setChapterState(seriesId, number, ChapterState.FAILED)
            if (runAttemptCount < 2) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_SERIES_ID = "seriesId"
        const val KEY_SLUG = "slug"
        const val KEY_NUMBER = "number"
    }
}
