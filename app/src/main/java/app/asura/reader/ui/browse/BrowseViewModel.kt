package app.asura.reader.ui.browse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.SeriesSummary
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class BrowseViewModel : ViewModel() {

    enum class Sort(val label: String, val param: String?) {
        Latest("Latest", null),
        Popular("Popular", "popular"),
    }

    private val repo = Graph.repo

    var query by mutableStateOf("")
        private set
    var results by mutableStateOf<List<SeriesSummary>>(emptyList())
        private set
    var items by mutableStateOf<List<SeriesSummary>>(emptyList())
        private set
    var loading by mutableStateOf(true)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var sort by mutableStateOf(Sort.Latest)
        private set
    var hasMore by mutableStateOf(true)
        private set

    private var offset = 0
    private var searchJob: Job? = null
    private var loadJob: Job? = null

    init {
        reload()
    }

    fun onQueryChange(value: String) {
        query = value
        searchJob?.cancel()
        if (value.isBlank()) {
            results = emptyList()
            error = null
            loading = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(320)
            loading = true
            error = null
            runCatching { repo.search(value) }
                .onSuccess { results = it }
                .onFailure {
                    if (it is CancellationException) throw it
                    error = friendly(it)
                }
            loading = false
        }
    }

    fun selectSort(value: Sort) {
        if (value == sort) return
        sort = value
        reload()
    }

    fun reload() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            loading = true
            error = null
            offset = 0
            hasMore = true
            runCatching { repo.browse(0, PAGE_SIZE, sort.param) }
                .onSuccess { page ->
                    items = page.items
                    offset = page.items.size
                    hasMore = page.hasMore
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    error = friendly(it)
                }
            loading = false
        }
    }

    fun loadMore() {
        if (loading || loadingMore || !hasMore || query.isNotBlank()) return
        viewModelScope.launch {
            loadingMore = true
            runCatching { repo.browse(offset, PAGE_SIZE, sort.param) }
                .onSuccess { page ->
                    val known = items.mapTo(HashSet()) { it.id }
                    val fresh = page.items.filter { known.add(it.id) }
                    items = items + fresh
                    offset += page.items.size
                    // Guard against an API that ignores the offset: no new rows means stop.
                    hasMore = page.hasMore && fresh.isNotEmpty()
                }
                .onFailure { error = friendly(it) }
            loadingMore = false
        }
    }

    private fun friendly(error: Throwable): String = when (error) {
        is IOException -> "Couldn't reach Asura Scans. Check your connection and try again."
        else -> error.message ?: "Something went wrong."
    }

    companion object {
        private const val PAGE_SIZE = 24
    }
}
