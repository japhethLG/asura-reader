package app.asura.reader.ui.series

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.work.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SeriesViewModel(
    initialId: Long,
    private val slug: String?,
) : ViewModel() {

    private val repo = Graph.repo
    private val store = Graph.store
    private val idState = MutableStateFlow(initialId.takeIf { it > 0L })

    var series by mutableStateOf<SeriesRow?>(null)
        private set
    var chapters by mutableStateOf<List<ChapterRow>>(emptyList())
        private set
    var continueChapter by mutableStateOf<Double?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    val seriesId: Long? get() = idState.value

    init {
        viewModelScope.launch {
            resolve()
            idState.filterNotNull().collectLatest { id ->
                repo.changes.collect { applyLocal(id) }
            }
        }
    }

    /**
     * Reads the cached series, its chapters and the saved position, then publishes them in
     * one go: assigning `chapters` before `continueChapter` would flash an empty
     * "No chapters" button for a frame on a slow device.
     */
    private suspend fun applyLocal(id: Long) {
        val loaded = withContext(Dispatchers.IO) { store.chapters(id) }
        val row = withContext(Dispatchers.IO) { store.series(id) }
        val saved = withContext(Dispatchers.IO) { store.progress(id) }
        val target = when {
            saved != null && loaded.any { it.number == saved.first } -> saved.first
            loaded.isNotEmpty() -> loaded.last().number
            else -> null
        }
        chapters = loaded
        series = row
        continueChapter = target
    }

    private suspend fun resolve() {
        val known = idState.value
        if (known != null) {
            // Show what is cached first, then refresh quietly.
            applyLocal(known)
            loading = false
            runCatching { repo.refresh(known) }
            return
        }

        val seriesSlug = slug
        if (seriesSlug.isNullOrBlank()) {
            error = "This series could not be found."
            loading = false
            return
        }

        runCatching { repo.fetchAndStore(seriesSlug) }
            .onSuccess {
                loading = false
                idState.value = it.id
            }
            .onFailure {
                error = it.message ?: "Could not load this series."
                loading = false
            }
    }

    fun retry() {
        viewModelScope.launch {
            error = null
            loading = true
            resolve()
        }
    }

    fun refresh() {
        val id = idState.value ?: return
        viewModelScope.launch {
            busy = true
            runCatching { repo.refresh(id) }
                .onFailure { notice = "Could not refresh: ${it.message ?: "network error"}" }
            busy = false
        }
    }

    fun toggleFollow() {
        val id = idState.value ?: return
        val followed = series?.followed == true
        viewModelScope.launch {
            if (followed) repo.unfollow(id) else repo.follow(id)
        }
    }

    fun download(numbers: List<Double>, replace: Boolean = false) {
        val id = idState.value ?: return
        val row = series ?: return
        if (numbers.isEmpty()) return
        viewModelScope.launch {
            Downloads.enqueue(Graph.app, id, row.slug, numbers, replace)
        }
    }

    fun downloadAll() {
        val downloaded = chapters.filter { it.downloaded }.map { it.number }.toSet()
        val targets = chapters
            .filter { !it.isPremium && it.number !in downloaded }
            .map { it.number }
        if (targets.isEmpty()) {
            notice = "Every available chapter is already downloaded."
            return
        }
        download(targets)
    }

    fun removeDownload(number: Double) {
        val id = idState.value ?: return
        viewModelScope.launch {
            Downloads.cancel(Graph.app, id, number)
            repo.deleteDownload(id, number)
        }
    }

    fun cancelDownload(number: Double) {
        val id = idState.value ?: return
        viewModelScope.launch { Downloads.cancel(Graph.app, id, number) }
    }

    fun deleteAllDownloads() {
        val id = idState.value ?: return
        viewModelScope.launch {
            Downloads.cancelSeries(Graph.app, id)
            repo.deleteAllDownloads(id)
            notice = "Downloads deleted."
        }
    }

    fun clearNotice() {
        notice = null
    }
}
