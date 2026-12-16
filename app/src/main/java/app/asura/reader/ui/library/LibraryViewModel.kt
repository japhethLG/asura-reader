package app.asura.reader.ui.library

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.local.LibraryItem
import app.asura.reader.data.local.ReadingStatus
import app.asura.reader.data.work.ChapterChecker
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LibraryViewModel : ViewModel() {

    enum class Sort(val label: String) {
        Recent("Recently Read"),
        Title("A-Z"),
        Unread("Most Unread"),
        Added("Recently Added"),
    }

    enum class Filter(val label: String) {
        All("All"),
        Unread("Unread"),
        Downloaded("Downloaded"),
    }

    private val repo = Graph.repo

    val items: StateFlow<List<LibraryItem>> = repo.library()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    val recentReading: StateFlow<List<LibraryItem>> = repo.recentReading()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList(),
        )

    var query by mutableStateOf("")
        private set
    var sort by mutableStateOf(Sort.Recent)
        private set
    var filter by mutableStateOf(Filter.All)
        private set
    var statusFilter by mutableStateOf<ReadingStatus?>(null)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var notice by mutableStateOf<String?>(null)
        private set

    fun onQueryChange(value: String) {
        query = value
    }

    fun selectSort(value: Sort) {
        sort = value
    }

    fun selectFilter(value: Filter) {
        filter = value
    }

    fun selectStatusFilter(value: ReadingStatus?) {
        statusFilter = value
    }

    fun applyFilterAndSort(raw: List<LibraryItem>): List<LibraryItem> {
        val q = query.trim().lowercase()
        val filtered = raw.filter { item ->
            val matchesFilter = when (filter) {
                Filter.All -> true
                Filter.Unread -> item.unreadChapters > 0
                Filter.Downloaded -> item.downloadedChapters > 0
            }
            if (!matchesFilter) return@filter false
            val targetStatus = statusFilter
            if (targetStatus != null && item.series.readingStatus != targetStatus.key) return@filter false
            if (q.isEmpty()) return@filter true
            item.series.title.lowercase().contains(q)
        }
        return when (sort) {
            Sort.Recent -> filtered.sortedWith(
                compareByDescending<LibraryItem> { it.lastReadAt }.thenBy { it.series.title.lowercase() },
            )
            Sort.Title -> filtered.sortedBy { it.series.title.lowercase() }
            Sort.Unread -> filtered.sortedWith(
                compareByDescending<LibraryItem> { it.unreadChapters }.thenBy { it.series.title.lowercase() },
            )
            Sort.Added -> filtered.sortedByDescending { it.series.addedAt }
        }
    }

    fun refreshAll() {
        if (refreshing) return
        viewModelScope.launch {
            refreshing = true
            val report = ChapterChecker.runCheck(Graph.app)
            notice = when {
                report.seriesChecked == 0 -> null
                report.newChaptersFound > 0 && report.chaptersAutoQueued > 0 ->
                    "Found ${report.newChaptersFound} new chapter(s); auto-queued ${report.chaptersAutoQueued}."
                report.newChaptersFound > 0 ->
                    "Found ${report.newChaptersFound} new chapter(s) across ${report.seriesChecked} series."
                else -> "Checked ${report.seriesChecked} series — all caught up."
            }
            refreshing = false
        }
    }

    fun clearNotice() {
        notice = null
    }
}
