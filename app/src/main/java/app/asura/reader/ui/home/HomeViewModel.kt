package app.asura.reader.ui.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.HomeFeed
import app.asura.reader.data.remote.SeriesSummary
import java.io.IOException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel : ViewModel() {

    enum class PopularPeriod(val label: String, val apiParam: String) {
        Weekly("Weekly", "week"),
        Monthly("Monthly", "month"),
        AllTime("All Time", "all"),
    }

    private val repo = Graph.repo

    var feed by mutableStateOf<HomeFeed?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var popularPeriod by mutableStateOf(PopularPeriod.Weekly)
        private set
    var popularLoading by mutableStateOf(false)
        private set
    private var popularCache by mutableStateOf<Map<PopularPeriod, List<SeriesSummary>>>(emptyMap())

    var latestVisibleCount by mutableIntStateOf(INITIAL_LATEST)
        private set
    var openingChapter by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
        private set

    val readChaptersBySlug: StateFlow<Map<String, Set<Double>>> = repo.readChaptersBySlug()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val unlockedChaptersBySlug: StateFlow<Map<String, Set<Double>>> = repo.unlockedChaptersBySlug()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val popularItems: List<SeriesSummary>
        get() = popularCache[popularPeriod] ?: feed?.popularWeekly.orEmpty()

    init {
        load(isRefresh = false)
    }

    fun refresh() {
        load(isRefresh = true)
    }

    private fun load(isRefresh: Boolean) {
        viewModelScope.launch {
            if (isRefresh) refreshing = true else loading = true
            error = null
            runCatching { repo.home() }
                .onSuccess { home ->
                    feed = home
                    popularCache = mapOf(PopularPeriod.Weekly to home.popularWeekly)
                    if (popularPeriod != PopularPeriod.Weekly) {
                        fetchPeriod(popularPeriod)
                    }
                }
                .onFailure { err ->
                    val message = when (err) {
                        is IOException -> "Couldn't reach Asura Scans. Check your connection and try again."
                        else -> err.message ?: "Could not load homepage."
                    }
                    if (feed == null) error = message else notice = message
                }
            loading = false
            refreshing = false
        }
    }

    fun selectPopularPeriod(period: PopularPeriod) {
        if (period == popularPeriod) return
        popularPeriod = period
        if (popularCache[period].isNullOrEmpty()) {
            fetchPeriod(period)
        }
    }

    private fun fetchPeriod(period: PopularPeriod) {
        viewModelScope.launch {
            popularLoading = true
            runCatching { repo.trending(period.apiParam, limit = 10) }
                .onSuccess { list ->
                    if (list.isNotEmpty()) {
                        popularCache = popularCache + (period to list)
                    }
                }
                .onFailure {
                    notice = "Could not load ${period.label.lowercase()} rankings."
                }
            popularLoading = false
        }
    }

    fun showMoreLatest() {
        latestVisibleCount += INITIAL_LATEST
    }

    fun openChapterDirect(slug: String, chapterNumber: Double, onReady: (Long, Double) -> Unit) {
        if (openingChapter) return
        viewModelScope.launch {
            openingChapter = true
            runCatching { repo.ensureSeriesId(slug) }
                .onSuccess { seriesId -> onReady(seriesId, chapterNumber) }
                .onFailure { notice = it.message ?: "Could not open chapter." }
            openingChapter = false
        }
    }

    fun clearNotice() {
        notice = null
    }

    companion object {
        private const val INITIAL_LATEST = 12
    }
}
