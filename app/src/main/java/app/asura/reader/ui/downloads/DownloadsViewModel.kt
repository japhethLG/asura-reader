package app.asura.reader.ui.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ActiveDownload
import app.asura.reader.data.local.DownloadedSeries
import app.asura.reader.data.work.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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

    fun cancel(item: ActiveDownload) {
        viewModelScope.launch { Downloads.cancel(app, item.seriesId, item.number) }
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
}
