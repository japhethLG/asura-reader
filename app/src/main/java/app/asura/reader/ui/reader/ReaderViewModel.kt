package app.asura.reader.ui.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.asura.reader.data.Graph
import app.asura.reader.data.ReaderPage
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.reader.Tiles
import app.asura.reader.data.remote.chapterKey
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A page backed by a local file, with the pixel size the tiler needs. */
data class ReaderPageFile(
    val file: File,
    val width: Int,
    val height: Int,
)

class ReaderViewModel(
    private val seriesId: Long,
    private val number: Double,
) : ViewModel() {

    private val repo = Graph.repo
    private val store = Graph.store

    var pages by mutableStateOf<List<ReaderPageFile>>(emptyList())
        private set
    var chapters by mutableStateOf<List<ChapterRow>>(emptyList())
        private set
    var seriesTitle by mutableStateOf("")
        private set
    var offline by mutableStateOf(false)
        private set
    var loading by mutableStateOf(true)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    /** Where the reader should start, in display pixels from the top of the chapter. */
    var initialOffset by mutableStateOf(0)
        private set

    /** Non-null while an online chapter is being cached: (done, total). */
    private val preparingState = MutableStateFlow<Pair<Int, Int>?>(null)
    val preparing: StateFlow<Pair<Int, Int>?> = preparingState

    val chapterLabel: String get() = number.chapterKey()

    /** Neighbour in reading order: chapters are read from low numbers to high. */
    val previous: ChapterRow?
        get() = chapters.firstOrNull { it.number < number }
    val next: ChapterRow?
        get() = chapters.firstOrNull { it.number > number }

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            // Read the title first: the preparing screen shows it while pages arrive.
            seriesTitle = withContext(Dispatchers.IO) { store.series(seriesId)?.title ?: "" }
            runCatching { repo.reader(seriesId, number) }
                .onSuccess { content ->
                    pages = localize(content.pages)
                    chapters = content.chapters
                    offline = content.offline

                    val saved = withContext(Dispatchers.IO) { store.progress(seriesId) }
                    initialOffset = if (saved != null && saved.first == number) {
                        saved.second.coerceAtLeast(0)
                    } else {
                        0
                    }
                    loading = false
                }
                .onFailure {
                    preparingState.value = null
                    error = it.message ?: "Could not open this chapter."
                    loading = false
                }
        }
    }

    /**
     * Turns remote page URLs into local files. Tiling needs a file to seek in, and this
     * also makes a re-read instant.
     */
    private suspend fun localize(remote: List<ReaderPage>): List<ReaderPageFile> {
        if (remote.all { it.file != null }) {
            return remote.map { page ->
                val file = page.file!!
                val size = withContext(Dispatchers.IO) { Tiles.dimensions(file) }
                ReaderPageFile(
                    file = file,
                    width = page.width.takeIf { it > 0 } ?: size?.first ?: 0,
                    height = page.height.takeIf { it > 0 } ?: size?.second ?: 0,
                )
            }
        }

        preparingState.value = 0 to remote.size
        val files = repo.cachePages(seriesId, number, remote) { done, total ->
            preparingState.value = done to total
        }
        preparingState.value = null

        return files.mapIndexed { index, file ->
            val page = remote[index]
            val size = withContext(Dispatchers.IO) { Tiles.dimensions(file) }
            ReaderPageFile(
                file = file,
                width = page.width.takeIf { it > 0 } ?: size?.first ?: 0,
                height = page.height.takeIf { it > 0 } ?: size?.second ?: 0,
            )
        }
    }

    fun saveProgress(offsetPx: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            store.saveProgress(seriesId, number, offsetPx)
        }
    }
}
