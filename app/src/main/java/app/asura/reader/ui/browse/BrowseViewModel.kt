package app.asura.reader.ui.browse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.BrowseFilter
import app.asura.reader.data.remote.GenreRef
import app.asura.reader.data.remote.SeriesSummary
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** One-shot navigation intent when opening Browse from Home or a Series page. */
data class BrowsePreset(
    val sort: String? = null,
    val genreName: String? = null,
    val author: String? = null,
    val artist: String? = null,
    val focusSearch: Boolean = false,
)

class BrowseViewModel : ViewModel() {

    enum class Sort(val label: String, val param: String, val defaultOrder: String) {
        Latest("Latest Update", "latest", "desc"),
        Popular("Popular", "popular", "desc"),
        Rating("Rating", "rating", "desc"),
        Title("A-Z", "title", "asc"),
        Newest("Newest", "newest", "desc"),
    }

    enum class StatusOption(val label: String, val value: String) {
        All("All", "all"),
        Ongoing("Ongoing", "ongoing"),
        Completed("Completed", "completed"),
        Hiatus("Hiatus", "hiatus"),
        Dropped("Dropped", "dropped"),
        Axed("Axed", "axed"),
    }

    enum class TypeOption(val label: String, val value: String) {
        All("All", "all"),
        Manhwa("Manhwa", "manhwa"),
        Manhua("Manhua", "manhua"),
        Manga("Manga", "manga"),
    }

    private val repo = Graph.repo

    val recentSearches: StateFlow<List<String>> = repo.searchHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var filter by mutableStateOf(BrowseFilter())
        private set
    var availableGenres by mutableStateOf<List<GenreRef>>(emptyList())
        private set
    var items by mutableStateOf<List<SeriesSummary>>(emptyList())
        private set
    var totalCount by mutableIntStateOf(0)
        private set
    var loading by mutableStateOf(true)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var hasMore by mutableStateOf(true)
        private set

    private var offset = 0
    private var searchJob: Job? = null
    private var loadJob: Job? = null

    init {
        loadGenres()
        reload()
    }

    private fun loadGenres() {
        viewModelScope.launch {
            runCatching { repo.genres() }
                .onSuccess { availableGenres = it }
        }
    }

    fun applyPreset(preset: BrowsePreset) {
        val genreSlug = preset.genreName?.let { name ->
            availableGenres.firstOrNull { it.name.equals(name, ignoreCase = true) }?.slug
                ?: name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
        }
        val sortOption = preset.sort?.let { p -> Sort.entries.firstOrNull { it.param == p } }

        val updated = BrowseFilter(
            query = "",
            genres = if (genreSlug != null) setOf(genreSlug) else emptySet(),
            author = preset.author.orEmpty(),
            artist = preset.artist.orEmpty(),
            status = "all",
            type = "all",
            sort = sortOption?.param ?: "latest",
            order = sortOption?.defaultOrder ?: "desc",
            minChapters = null,
        )
        if (updated != filter || items.isEmpty()) {
            filter = updated
            reload()
        }
    }

    fun onQueryChange(value: String) {
        filter = filter.copy(query = value)
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(if (value.isBlank()) 0L else 320L)
            reload()
            if (value.trim().length >= 2) {
                delay(900L)
                if (filter.query.trim() == value.trim()) repo.recordSearch(value)
            }
        }
    }

    fun submitSearch() {
        val q = filter.query.trim()
        if (q.length >= 2) {
            viewModelScope.launch { repo.recordSearch(q) }
        }
        reload()
    }

    fun deleteRecentSearch(query: String) {
        viewModelScope.launch { repo.deleteSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { repo.clearSearchHistory() }
    }

    fun selectSort(option: Sort) {
        if (filter.sort == option.param) {
            toggleOrder()
            return
        }
        filter = filter.copy(sort = option.param, order = option.defaultOrder)
        reload()
    }

    fun toggleOrder() {
        val next = if (filter.order == "desc") "asc" else "desc"
        filter = filter.copy(order = next)
        reload()
    }

    fun applyFilters(
        status: String,
        type: String,
        genres: Set<String>,
        minChapters: Int?,
    ) {
        filter = filter.copy(
            status = status,
            type = type,
            genres = genres,
            minChapters = minChapters,
        )
        reload()
    }

    fun removeGenre(slug: String) {
        filter = filter.copy(genres = filter.genres - slug)
        reload()
    }

    fun clearStatus() {
        filter = filter.copy(status = "all")
        reload()
    }

    fun clearType() {
        filter = filter.copy(type = "all")
        reload()
    }

    fun clearMinChapters() {
        filter = filter.copy(minChapters = null)
        reload()
    }

    fun selectStatus(value: String) {
        if (filter.status == value) return
        filter = filter.copy(status = value)
        reload()
    }

    fun selectType(value: String) {
        if (filter.type == value) return
        filter = filter.copy(type = value)
        reload()
    }

    fun clearAuthor() {
        filter = filter.copy(author = "")
        reload()
    }

    fun clearArtist() {
        filter = filter.copy(artist = "")
        reload()
    }

    fun clearAllFilters() {
        filter = filter.copy(
            genres = emptySet(),
            author = "",
            artist = "",
            status = "all",
            type = "all",
            minChapters = null,
        )
        reload()
    }

    fun genreName(slug: String): String =
        availableGenres.firstOrNull { it.slug == slug }?.name
            ?: slug.replace('-', ' ').replaceFirstChar { it.uppercase() }

    fun refresh() {
        reload(isRefresh = true)
    }

    fun reload(isRefresh: Boolean = false) {
        loadJob?.cancel()
        val snapshot = filter
        loadJob = viewModelScope.launch {
            if (isRefresh) refreshing = true else loading = true
            error = null
            offset = 0
            hasMore = true
            runCatching { repo.browse(0, PAGE_SIZE, snapshot) }
                .onSuccess { page ->
                    items = page.items
                    offset = page.items.size
                    hasMore = page.hasMore
                    totalCount = page.total
                }
                .onFailure {
                    if (it is CancellationException) throw it
                    error = friendly(it)
                }
            loading = false
            refreshing = false
        }
    }

    fun loadMore() {
        if (loading || refreshing || loadingMore || !hasMore) return
        val snapshot = filter
        viewModelScope.launch {
            loadingMore = true
            runCatching { repo.browse(offset, PAGE_SIZE, snapshot) }
                .onSuccess { page ->
                    val known = items.mapTo(HashSet()) { it.id }
                    val fresh = page.items.filter { known.add(it.id) }
                    items = items + fresh
                    offset += page.items.size
                    hasMore = page.hasMore && fresh.isNotEmpty()
                }
                .onFailure {
                    if (it !is CancellationException) error = friendly(it)
                }
            loadingMore = false
        }
    }

    private fun friendly(error: Throwable): String = when (error) {
        is IOException -> "Couldn't reach Asura Scans. Check your connection and try again."
        else -> error.message ?: "Something went wrong."
    }

    companion object {
        private const val PAGE_SIZE = 24
        val MIN_CHAPTER_OPTIONS = listOf<Pair<Int?, String>>(
            null to "Any",
            10 to "10+",
            30 to "30+",
            50 to "50+",
            100 to "100+",
        )
    }
}
