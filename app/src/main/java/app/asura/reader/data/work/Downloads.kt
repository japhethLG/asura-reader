package app.asura.reader.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.remote.chapterKey
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Queues chapter downloads; each chapter is one unique piece of work. */
object Downloads {

    fun workName(seriesId: Long, number: Double): String =
        "chapter-$seriesId-${number.chapterKey()}"

    fun tag(seriesId: Long): String = "series-$seriesId"

    suspend fun enqueue(
        context: Context,
        seriesId: Long,
        slug: String,
        numbers: List<Double>,
        replace: Boolean = false,
        wifiOnly: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        if (numbers.isEmpty()) return@withContext

        val workManager = WorkManager.getInstance(context)
        val store = Graph.store
        val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED

        val unique = numbers.distinct()
        store.setChaptersState(seriesId, unique, ChapterState.QUEUED)

        unique.forEach { number ->
            val request = OneTimeWorkRequestBuilder<DownloadChapterWorker>()
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(networkType)
                        .build(),
                )
                .setInputData(
                    workDataOf(
                        DownloadChapterWorker.KEY_SERIES_ID to seriesId,
                        DownloadChapterWorker.KEY_SLUG to slug,
                        DownloadChapterWorker.KEY_NUMBER to number,
                    ),
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .addTag(tag(seriesId))
                .build()

            workManager.enqueueUniqueWork(
                workName(seriesId, number),
                if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                request,
            )
        }
    }

    suspend fun cancel(context: Context, seriesId: Long, number: Double) =
        withContext(Dispatchers.IO) {
            WorkManager.getInstance(context).cancelUniqueWork(workName(seriesId, number))
            Graph.store.setChapterState(seriesId, number, ChapterState.NONE)
        }

    suspend fun cancelSeries(context: Context, seriesId: Long) = withContext(Dispatchers.IO) {
        WorkManager.getInstance(context).cancelAllWorkByTag(tag(seriesId))
        val activeNums = Graph.store.chapters(seriesId)
            .filter { it.state == ChapterState.QUEUED || it.state == ChapterState.DOWNLOADING || it.state == ChapterState.FAILED }
            .map { it.number }
        if (activeNums.isNotEmpty()) {
            Graph.store.setChaptersState(seriesId, activeNums, ChapterState.NONE)
        }
    }
}
