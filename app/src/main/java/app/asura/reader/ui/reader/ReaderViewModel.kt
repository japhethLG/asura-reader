package app.asura.reader.ui.reader

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.ReaderContent
import app.asura.reader.data.ReaderPage
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.ReaderSettings
import app.asura.reader.data.reader.Tiles
import app.asura.reader.data.remote.AsuraClient
import app.asura.reader.data.remote.CommentTarget
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.work.DailyTokenClaimer
import app.asura.reader.data.work.DailyTokenTrigger
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lightweight bridge so MainActivity can hand volume keys to an active ReaderScreen. */
object ReaderKeyHandler {
    private val listener = AtomicReference<((Int) -> Boolean)?>(null)

    fun register(handler: (Int) -> Boolean) {
        listener.set(handler)
    }

    fun unregister(handler: (Int) -> Boolean) {
        listener.compareAndSet(handler, null)
    }

    fun dispatch(keyCode: Int): Boolean = listener.get()?.invoke(keyCode) == true
}

/** Pure chapter-neighbor resolver (sort-order independent, JVM-testable). */
object ChapterNeighbors {
    fun previous(chapters: List<ChapterRow>, current: Double): ChapterRow? =
        chapters.filter { it.number < current }.maxByOrNull { it.number }

    fun next(chapters: List<ChapterRow>, current: Double): ChapterRow? =
        chapters.filter { it.number > current }.minByOrNull { it.number }
}

/**
 * One page slot in the reader. [file] is null while the page is still streaming from CDN;
 * as soon as each panel resolves, its slot updates in-place so the first panel displays
 * immediately without waiting for the entire chapter.
 */
data class ReaderPageFile(
    val file: File?,
    val url: String? = null,
    val width: Int,
    val height: Int,
    val failed: Boolean = false,
)

class ReaderViewModel(
    private val seriesId: Long,
    private val number: Double,
) : ViewModel() {

    private val repo = Graph.repo
    private val store = Graph.store
    private val prefs = Graph.readerPrefs

    val settings: StateFlow<ReaderSettings> = prefs.settings

    var pages by mutableStateOf<List<ReaderPageFile>>(emptyList())
        private set
    var chapters by mutableStateOf<List<ChapterRow>>(emptyList())
        private set
    var recommended by mutableStateOf<List<SeriesSummary>>(emptyList())
        private set
    var seriesTitle by mutableStateOf("")
        private set
    var seriesCover by mutableStateOf("")
        private set
    var chapterId by mutableStateOf(0L)
        private set
    var commentCount by mutableStateOf<Int?>(null)
        private set
    var chapterTitle by mutableStateOf<String?>(null)
        private set
    var offline by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var locked by mutableStateOf(false)
        private set
    var unlockTime by mutableStateOf<String?>(null)
        private set
    var tokenBalance by mutableStateOf<Int?>(null)
        private set
    var loadingBalance by mutableStateOf(false)
        private set
    var unlocking by mutableStateOf(false)
        private set
    var claimingDailyToken by mutableStateOf(false)
        private set
    var unlockError by mutableStateOf<String?>(null)
        private set
    var unlockNotice by mutableStateOf<String?>(null)
        private set

    /** Where the reader should start, in display pixels from the top of the chapter. */
    var initialOffset by mutableStateOf(0)
        private set

    /** Kept as null now that chapters stream progressively; retained for compatibility. */
    private val preparingState = MutableStateFlow<Pair<Int, Int>?>(null)
    val preparing: StateFlow<Pair<Int, Int>?> = preparingState

    private var preloadedNext = false
    private var streamJob: Job? = null

    val chapterLabel: String get() = number.chapterKey()

    /** Neighbor in reading order: chapters are read from low numbers to high. */
    val previous: ChapterRow?
        get() = ChapterNeighbors.previous(chapters, number)
    val next: ChapterRow?
        get() = ChapterNeighbors.next(chapters, number)

    init {
        load()
    }

    fun load(bypassCache: Boolean = false) {
        streamJob?.cancel()
        viewModelScope.launch {
            loading = true
            error = null
            locked = false
            unlockTime = null
            unlockError = null
            preloadedNext = false

            val (seriesRow, localChapter) = withContext(Dispatchers.IO) {
                store.series(seriesId) to store.chapter(seriesId, number)
            }
            seriesTitle = seriesRow?.title ?: ""
            seriesCover = seriesRow?.cover ?: ""
            chapterTitle = localChapter?.title
            chapterId = localChapter?.chapterId ?: 0L
            commentCount = null
            if (chapterId > 0L) {
                val cid = chapterId
                viewModelScope.launch {
                    val total = runCatching {
                        repo.comments(CommentTarget.Chapter(cid), sort = "top", limit = 1).total
                    }.getOrNull()
                    if (total != null) commentCount = total
                }
            }

            runCatching { repo.reader(seriesId, number, bypassCache = bypassCache) }
                .onSuccess { content ->
                    if (content.chapterId > 0L) chapterId = content.chapterId
                    if (!content.chapterTitle.isNullOrBlank()) chapterTitle = content.chapterTitle
                    if (content.locked) {
                        chapters = content.chapters
                        recommended = content.recommended
                        offline = false
                        pages = emptyList()
                        locked = true
                        unlockTime = content.unlockTime
                        loading = false
                        refreshTokenBalance()
                    } else {
                        applyUnlockedContent(content, localChapter)
                    }
                }
                .onFailure {
                    preparingState.value = null
                    error = it.message ?: "Could not open this chapter."
                    loading = false
                }
        }
    }

    private suspend fun applyUnlockedContent(content: ReaderContent, localChapter: ChapterRow?) {
        locked = false
        unlockTime = null
        unlockError = null
        chapters = content.chapters
        recommended = content.recommended
        offline = content.offline
        if (content.chapterId > 0L) chapterId = content.chapterId
        if (!content.chapterTitle.isNullOrBlank()) chapterTitle = content.chapterTitle

        val saved = withContext(Dispatchers.IO) { store.progress(seriesId) }
        initialOffset = when {
            saved != null && saved.first == number -> saved.second.coerceAtLeast(0)
            (localChapter?.scrollOffset ?: 0) > 0 && (localChapter?.readPercent ?: 0) < 95 ->
                localChapter?.scrollOffset ?: 0
            else -> 0
        }

        // Populate initial slots immediately using offline/cached files where available,
        // so already-cached pages render on frame 0 and uncached panels stream in as
        // each one resolves (first panel shown immediately!).
        val initialSlots = withContext(Dispatchers.IO) {
            content.pages.mapIndexed { index, page ->
                val existing = page.file ?: repo.cachedPageFile(seriesId, number, index)
                val size = if (existing != null && (page.width <= 0 || page.height <= 0)) {
                    Tiles.dimensions(existing)
                } else {
                    null
                }
                ReaderPageFile(
                    file = existing,
                    url = page.url,
                    width = page.width.takeIf { it > 0 } ?: size?.first ?: 0,
                    height = page.height.takeIf { it > 0 } ?: size?.second ?: 0,
                )
            }
        }
        pages = initialSlots
        loading = false

        // Record that this chapter was opened (history + site view tracking) without triggering
        // auto-delete on the downloaded files while the user is still reading.
        repo.markChapterOpened(seriesId, number)

        // Stream remaining remote panels concurrently (3 workers, prioritized top-down).
        startProgressiveStream(content.pages, initialSlots)
    }

    fun refreshTokenBalance() {
        if (Graph.accountPrefs.current == null) {
            tokenBalance = null
            loadingBalance = false
            return
        }
        viewModelScope.launch {
            loadingBalance = true
            tokenBalance = repo.fetchTokenBalance()
            loadingBalance = false
        }
    }

    fun unlockWithTokens() {
        if (unlocking) return
        viewModelScope.launch {
            unlocking = true
            unlockError = null
            unlockNotice = null
            runCatching {
                repo.unlockChapterWithTokens(
                    seriesId = seriesId,
                    number = number,
                    chapterId = chapterId,
                    cost = AsuraClient.CHAPTER_UNLOCK_TOKEN_COST,
                )
            }.onSuccess { (content, newBal) ->
                if (newBal != null) tokenBalance = newBal
                unlocking = false
                unlockNotice = "Unlocked with ${AsuraClient.CHAPTER_UNLOCK_TOKEN_COST} tokens!"
                val localChapter = withContext(Dispatchers.IO) { store.chapter(seriesId, number) }
                applyUnlockedContent(content, localChapter)
            }.onFailure { err ->
                unlocking = false
                unlockError = err.message ?: "Failed to unlock chapter."
            }
        }
    }

    fun claimDailyToken(context: Context) {
        if (claimingDailyToken) return
        viewModelScope.launch {
            claimingDailyToken = true
            unlockError = null
            val res = runCatching {
                DailyTokenClaimer.claimIfEligible(
                    context = context,
                    trigger = DailyTokenTrigger.MANUAL,
                    notifyIfClaimed = false,
                )
            }.getOrNull()
            claimingDailyToken = false
            if (res != null) {
                tokenBalance = res.balance
                if (res.justClaimed) {
                    unlockNotice = "Claimed +1 free daily token! Balance: ${res.balance}"
                } else if (!res.error.isNullOrBlank()) {
                    unlockError = res.error
                } else if (res.claimedToday) {
                    unlockNotice = "Today's free token is already claimed (${res.balance} tokens)."
                }
            } else {
                refreshTokenBalance()
            }
        }
    }

    fun consumeUnlockNotice() {
        unlockNotice = null
    }

    private fun startProgressiveStream(
        remote: List<ReaderPage>,
        initialSlots: List<ReaderPageFile>,
    ) {
        val pendingIndices = initialSlots.indices.filter { initialSlots[it].file == null && remote[it].url != null }
        if (pendingIndices.isEmpty()) return

        streamJob = viewModelScope.launch {
            val cursor = AtomicInteger(0)
            val workers = minOf(4, pendingIndices.size)
            repeat(workers) {
                launch(Dispatchers.IO) {
                    while (true) {
                        val pos = cursor.getAndIncrement()
                        if (pos >= pendingIndices.size) break
                        val index = pendingIndices[pos]
                        val url = remote[index].url ?: continue
                        fetchAndResolvePage(index, url)
                    }
                }
            }
        }
    }

    fun retryPage(index: Int) {
        val slot = pages.getOrNull(index) ?: return
        val url = slot.url ?: return
        updateSlot(index) { it.copy(failed = false) }
        viewModelScope.launch(Dispatchers.IO) {
            fetchAndResolvePage(index, url)
        }
    }

    private suspend fun fetchAndResolvePage(index: Int, url: String) {
        runCatching {
            val file = repo.cacheSinglePage(seriesId, number, index, url)
            val current = pages.getOrNull(index)
            val dims = if (current == null || current.width <= 0 || current.height <= 0) {
                Tiles.dimensions(file)
            } else {
                null
            }
            file to dims
        }.onSuccess { (file, dims) ->
            withContext(Dispatchers.Main) {
                updateSlot(index) { existing ->
                    existing.copy(
                        file = file,
                        width = existing.width.takeIf { it > 0 } ?: dims?.first ?: 0,
                        height = existing.height.takeIf { it > 0 } ?: dims?.second ?: 0,
                        failed = false,
                    )
                }
            }
        }.onFailure {
            withContext(Dispatchers.Main) {
                updateSlot(index) { existing -> existing.copy(failed = true) }
            }
        }
    }

    private fun updateSlot(index: Int, transform: (ReaderPageFile) -> ReaderPageFile) {
        val current = pages
        if (index !in current.indices) return
        val mutable = current.toMutableList()
        mutable[index] = transform(mutable[index])
        pages = mutable
    }

    fun saveProgress(offsetPx: Int, percent: Int = -1) {
        viewModelScope.launch {
            repo.saveReadingProgress(seriesId, number, offsetPx, percent)
        }
    }

    fun onReaderExit(offsetPx: Int?, percent: Int?) {
        repo.onChapterExit(seriesId, number, offsetPx, percent)
    }

    /** Best-effort background warm-up of the first 5 panels of the next chapter when reader passes ~70%. */
    fun maybePreloadNext() {
        if (preloadedNext || !settings.value.preloadNextChapter) return
        val upcoming = next ?: return
        if (upcoming.isPremium || upcoming.downloaded) return
        preloadedNext = true
        viewModelScope.launch {
            repo.preloadChapter(seriesId, upcoming.number, maxPages = 5)
        }
    }

    fun updateSettings(transform: (ReaderSettings) -> ReaderSettings) {
        prefs.update(transform)
    }
}
