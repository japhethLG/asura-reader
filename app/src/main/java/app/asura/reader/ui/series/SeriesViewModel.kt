package app.asura.reader.ui.series

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.ReadingStatus
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.work.ChapterChecker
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

    enum class ChapterFilter(val label: String) {
        All("All"),
        Unread("Unread"),
        Downloaded("Downloaded"),
    }

    private val repo = Graph.repo
    private val store = Graph.store
    private val idState = MutableStateFlow(initialId.takeIf { it > 0L })

    var series by mutableStateOf<SeriesRow?>(null)
        private set
    var chapters by mutableStateOf<List<ChapterRow>>(emptyList())
        private set
    var continueChapter by mutableStateOf<Double?>(null)
        private set
    var continuePercent by mutableStateOf(0)
        private set
    var hasProgress by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set

    // Chapter list controls (matching ChapterListReact + offline reader filters)
    var chapterQuery by mutableStateOf("")
        private set
    var ascending by mutableStateOf(false)
        private set
    var chapterFilter by mutableStateOf(ChapterFilter.All)
        private set

    val seriesId: Long? get() = idState.value

    val firstFreeChapter: Double?
        get() = chapters.lastOrNull { !it.isPremium }?.number ?: chapters.lastOrNull()?.number

    val latestFreeChapter: Double?
        get() = chapters.firstOrNull { !it.isPremium }?.number ?: chapters.firstOrNull()?.number

    val filteredChapters: List<ChapterRow>
        get() {
            val q = chapterQuery.trim().lowercase()
            val base = chapters.filter { ch ->
                val matchesFilter = when (chapterFilter) {
                    ChapterFilter.All -> true
                    ChapterFilter.Unread -> !ch.isRead && !ch.isPremium
                    ChapterFilter.Downloaded -> ch.downloaded
                }
                if (!matchesFilter) return@filter false
                if (q.isEmpty()) return@filter true
                ch.number.chapterKey().lowercase().contains(q) ||
                    (ch.title?.lowercase()?.contains(q) == true)
            }
            return if (ascending) base.sortedBy { it.number } else base.sortedByDescending { it.number }
        }

    init {
        // Subscribe to local DB changes immediately in its own coroutine so live download progress
        // updates never wait behind a background network refresh.
        viewModelScope.launch {
            idState.filterNotNull().collectLatest { id ->
                repo.changes.collect { applyLocal(id) }
            }
        }
        viewModelScope.launch {
            resolve()
        }
    }

    private suspend fun applyLocal(id: Long) {
        val (loaded, row, saved) = withContext(Dispatchers.IO) {
            Triple(store.chapters(id), store.series(id), store.progressDetail(id))
        }
        val hasSaved = saved != null && loaded.any { it.number == saved.chapter }
        val target = when {
            hasSaved -> saved.chapter
            loaded.isNotEmpty() -> loaded.lastOrNull { !it.isPremium }?.number ?: loaded.last().number
            else -> null
        }
        chapters = loaded
        series = row
        continueChapter = target
        continuePercent = if (hasSaved) saved.percent else 0
        hasProgress = hasSaved
    }

    private suspend fun resolve() {
        val known = idState.value
        if (known != null) {
            applyLocal(known)
            loading = false
            viewModelScope.launch { runCatching { repo.refresh(known) } }
            return
        }

        val seriesSlug = slug
        if (seriesSlug.isNullOrBlank()) {
            error = "This series could not be found."
            loading = false
            return
        }

        // Show cached version immediately if we have visited this slug before.
        val cached = withContext(Dispatchers.IO) { store.seriesBySlug(seriesSlug) }
        if (cached != null) {
            idState.value = cached.id
            applyLocal(cached.id)
            loading = false
            viewModelScope.launch { runCatching { repo.refresh(cached.id) } }
            return
        }

        runCatching { repo.fetchAndStore(seriesSlug) }
            .onSuccess {
                idState.value = it.id
                applyLocal(it.id)
                loading = false
            }
            .onFailure {
                error = it.message ?: "Could not load this series."
                loading = false
            }
    }

    fun onChapterQueryChange(value: String) {
        chapterQuery = value
    }

    fun toggleSortOrder() {
        ascending = !ascending
    }

    fun selectChapterFilter(filter: ChapterFilter) {
        chapterFilter = filter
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
            refreshing = true
            runCatching { repo.refresh(id) }
                .onFailure { notice = "Could not refresh: ${it.message ?: "network error"}" }
            refreshing = false
        }
    }

    fun toggleFollow() {
        val id = idState.value ?: return
        val followed = series?.followed == true
        viewModelScope.launch {
            if (followed) {
                repo.unfollow(id)
                notice = "Removed from Library."
            } else {
                repo.follow(id)
                notice = "Added to Library."
            }
        }
    }

    fun toggleAutoDownload() {
        val id = idState.value ?: return
        val current = series ?: return
        val next = !current.autoDownload
        viewModelScope.launch {
            if (next && !current.followed) {
                repo.follow(id)
            }
            repo.setAutoDownload(id, next)
            if (next) {
                Graph.appPrefs.update { it.copy(checkNewChapters = true, autoDownloadEnabled = true) }
                ChapterChecker.syncSchedule(Graph.app)
                notice = "Auto-download enabled for new chapters."
            } else {
                notice = "Auto-download turned off for this series."
            }
        }
    }

    fun markRead(number: Double, read: Boolean) {
        val id = idState.value ?: return
        viewModelScope.launch {
            repo.markChapterRead(id, number, read)
        }
    }

    fun setReadingStatus(status: ReadingStatus) {
        val id = idState.value ?: return
        viewModelScope.launch {
            if (series?.followed != true) repo.follow(id)
            repo.setReadingStatus(id, status)
            notice = "Status set to ${status.label}."
        }
    }

    fun markBatchRead(numbers: Collection<Double>, read: Boolean) {
        val id = idState.value ?: return
        if (numbers.isEmpty()) return
        viewModelScope.launch {
            repo.markChaptersRead(id, numbers, read)
            notice = if (read) "Marked ${numbers.size} chapter(s) as read." else "Marked ${numbers.size} chapter(s) as unread."
        }
    }

    fun deleteBatchDownloads(numbers: Collection<Double>) {
        val id = idState.value ?: return
        if (numbers.isEmpty()) return
        viewModelScope.launch {
            numbers.forEach { Downloads.cancel(Graph.app, id, it) }
            repo.deleteDownloads(id, numbers)
            notice = "Deleted ${numbers.size} downloaded chapter(s)."
        }
    }

    fun markReadUpTo(number: Double) {
        val id = idState.value ?: return
        viewModelScope.launch {
            repo.markChaptersReadUpTo(id, number)
            notice = "Marked through Chapter ${number.chapterKey()} as read."
        }
    }

    fun download(numbers: List<Double>, replace: Boolean = false) {
        val id = idState.value ?: return
        val row = series ?: return
        if (numbers.isEmpty()) return
        viewModelScope.launch {
            Downloads.enqueue(Graph.app, id, row.slug, numbers, replace)
            notice = if (numbers.size == 1) {
                "Queued Chapter ${numbers.first().chapterKey()}."
            } else {
                "Queued ${numbers.size} chapters for download."
            }
        }
    }

    fun downloadAll() {
        val targets = chapters
            .filter { !it.isPremium && !it.downloaded }
            .sortedBy { it.number }
            .map { it.number }
        if (targets.isEmpty()) {
            notice = "Every available chapter is already downloaded."
            return
        }
        download(targets)
    }

    fun downloadUnread() {
        val targets = chapters
            .filter { !it.isPremium && !it.downloaded && !it.isRead }
            .sortedBy { it.number }
            .map { it.number }
        if (targets.isEmpty()) {
            notice = "No unread chapters left to download."
            return
        }
        download(targets)
    }

    fun downloadNext(count: Int) {
        val anchor = continueChapter ?: firstFreeChapter ?: 0.0
        val targets = chapters
            .filter { !it.isPremium && !it.downloaded && !it.isRead && it.number >= anchor }
            .sortedBy { it.number }
            .take(count)
            .map { it.number }
        if (targets.isEmpty()) {
            notice = "No upcoming unread chapters to download."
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

    fun cancelActiveDownloads() {
        val id = idState.value ?: return
        viewModelScope.launch {
            Downloads.cancelSeries(Graph.app, id)
            notice = "Cancelled active downloads."
        }
    }

    fun retryFailedDownloads() {
        val failed = chapters
            .filter { it.state == app.asura.reader.data.local.ChapterState.FAILED }
            .sortedBy { it.number }
            .map { it.number }
        if (failed.isEmpty()) return
        download(failed, replace = true)
    }

    fun deleteAllDownloads() {
        val id = idState.value ?: return
        viewModelScope.launch {
            Downloads.cancelSeries(Graph.app, id)
            repo.deleteAllDownloads(id)
            notice = "Downloads deleted."
        }
    }

    fun rateSeries(rating: Int) {
        val id = idState.value ?: return
        viewModelScope.launch {
            runCatching { repo.rateSeries(id, rating) }
                .onSuccess { notice = "Rated $rating / 10." }
                .onFailure { notice = it.message ?: "Could not save rating." }
        }
    }

    fun clearNotice() {
        notice = null
    }
}
