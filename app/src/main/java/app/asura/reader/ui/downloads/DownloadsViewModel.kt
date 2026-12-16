package app.asura.reader.ui.downloads

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ActiveDownload
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.local.DownloadedSeries
import app.asura.reader.data.work.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DownloadsViewModel : ViewModel() {

    private val repo = Graph.repo
    private val app = Graph.app

    val active: StateFlow<List<ActiveDownload>> = repo.activeDownloads()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val series: StateFlow<List<DownloadedSeries>> = repo.downloadedSeries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var seriesBytes by mutableStateOf<Map<Long, Long>>(emptyMap())
        private set
    var cacheBytes by mutableLongStateOf(0L)
        private set
    var notice by mutableStateOf<String?>(null)
        private set

    init {
        viewModelScope.launch {
            refreshStorage()
            repo.changes.collectLatest {
                delay(350L)
                refreshStorage()
            }
        }
    }

    fun refreshStorage() {
        viewModelScope.launch {
            val (perSeries, cache) = withContext(Dispatchers.IO) {
                val downloaded = Graph.store.downloadedSeries()
                val map = downloaded.associate { it.seriesId to repo.seriesStorageBytes(it.seriesId) }
                map to repo.onlineCacheBytes()
            }
            seriesBytes = perSeries
            cacheBytes = cache
        }
    }

    fun clearOnlineCache() {
        viewModelScope.launch {
            repo.clearOnlineCache()
            refreshStorage()
            notice = "Online reader cache cleared."
        }
    }

    fun cancel(item: ActiveDownload) {
        viewModelScope.launch { Downloads.cancel(app, item.seriesId, item.number) }
    }

    fun cancelSeries(seriesId: Long, seriesTitle: String) {
        viewModelScope.launch {
            Downloads.cancelSeries(app, seriesId)
            notice = "Cancelled downloads for $seriesTitle."
        }
    }

    fun retrySeriesFailed(seriesId: Long) {
        val failed = active.value.filter { it.seriesId == seriesId && it.state == ChapterState.FAILED }
        if (failed.isEmpty()) return
        viewModelScope.launch {
            val slug = withContext(Dispatchers.IO) {
                Graph.store.series(seriesId)?.slug
            } ?: return@launch
            failed.forEach { Downloads.cancel(app, seriesId, it.number) }
            Downloads.enqueue(app, seriesId, slug, failed.map { it.number }, replace = true)
            notice = "Retrying ${failed.size} failed chapter(s)."
        }
    }

    fun cancelAll() {
        val current = active.value
        if (current.isEmpty()) return
        viewModelScope.launch {
            current.map { it.seriesId }.distinct().forEach { sid ->
                Downloads.cancelSeries(app, sid)
            }
            notice = "Cancelled ${current.size} downloads."
        }
    }

    fun retry(item: ActiveDownload) {
        viewModelScope.launch {
            val slug = withContext(Dispatchers.IO) {
                Graph.store.series(item.seriesId)?.slug
            } ?: return@launch
            Downloads.cancel(app, item.seriesId, item.number)
            Downloads.enqueue(app, item.seriesId, slug, listOf(item.number), replace = true)
        }
    }

    fun retryAllFailed() {
        val failed = active.value.filter { it.state == ChapterState.FAILED }
        if (failed.isEmpty()) return
        viewModelScope.launch {
            failed.groupBy { it.seriesId }.forEach { (seriesId, list) ->
                val slug = withContext(Dispatchers.IO) {
                    Graph.store.series(seriesId)?.slug
                } ?: return@forEach
                list.forEach { Downloads.cancel(app, seriesId, it.number) }
                Downloads.enqueue(app, seriesId, slug, list.map { it.number }, replace = true)
            }
            notice = "Retrying ${failed.size} failed chapters."
        }
    }

    fun clearNotice() {
        notice = null
    }
}
