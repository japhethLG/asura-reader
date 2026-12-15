package app.asura.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.reader.Tile
import app.asura.reader.data.reader.TileCache
import app.asura.reader.data.reader.Tiles
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.appViewModel
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext

/** One renderable slice: a tile of a page, resolved to a file on disk. */
private data class Strip(
    val pageIndex: Int,
    val file: File,
    val pageWidth: Int,
    val tile: Tile,
)

/**
 * Continuous vertical reader. Asura pages are single webtoon strips (about 900x16000), so
 * each page is cut into tiles with [Tiles] and the tiles are stacked full-width. That keeps
 * textures within GPU limits and memory bounded, without the seams a naive split would show.
 */
@Composable
fun ReaderScreen(
    seriesId: Long,
    number: Double,
    onBack: () -> Unit,
    onNavigate: (Double) -> Unit,
) {
    val viewModel: ReaderViewModel = appViewModel(key = "reader-$seriesId-$number") {
        ReaderViewModel(seriesId, number)
    }
    val listState = rememberLazyListState()
    var chromeVisible by remember { mutableStateOf(true) }
    var restored by remember(number) { mutableStateOf(false) }
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()

    val pages = viewModel.pages
    val strips = remember(pages) { buildStrips(pages) }

    val density = LocalDensity.current
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val screenWidthPx = with(density) { screenWidthDp.dp.roundToPx() }

    // Start offset of every strip in display pixels, so reading progress can be stored
    // as a scroll position rather than a page index (one page is several screens tall).
    val stripStarts = remember(strips, screenWidthPx) { cumulativeHeights(strips, screenWidthPx) }

    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    LaunchedEffect(strips, viewModel.loading, stripStarts) {
        if (!viewModel.loading && !restored && strips.isNotEmpty() && stripStarts.size == strips.size) {
            restored = true
            val saved = viewModel.initialOffset
            val target = stripStarts.indexOfLast { it <= saved }.coerceAtLeast(0)
            val delta = (saved - stripStarts[target]).coerceAtLeast(0)
            if (target > 0 || delta > 0) listState.scrollToItem(target, delta)
        }
    }

    // Persist the scroll position once the saved one has been applied, so opening a
    // chapter does not overwrite the stored position with the top of the page.
    // Positions are bucketed so a fling does not hit SQLite on every frame.
    LaunchedEffect(strips, stripStarts, restored) {
        if (!restored) return@LaunchedEffect
        snapshotFlow {
            val index = listState.firstVisibleItemIndex
            (stripStarts.getOrElse(index) { 0 } + listState.firstVisibleItemScrollOffset) / 128
        }
            .distinctUntilChanged()
            .collect { bucket -> viewModel.saveProgress(bucket * 128) }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        when {
            preparing != null -> {
                val progress = preparing ?: (0 to 0)
                PreparingChapter(
                    seriesTitle = viewModel.seriesTitle,
                    chapter = number,
                    done = progress.first,
                    total = progress.second,
                )
            }

            viewModel.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }

            viewModel.error != null -> ReaderError(
                message = viewModel.error ?: "",
                onBack = onBack,
                onRetry = viewModel::load,
            )

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) { chromeVisible = !chromeVisible },
                ) {
                    itemsIndexed(strips) { _, strip ->
                        val sample = remember(strip.pageWidth, screenWidthPx) {
                            Tiles.sampleFor(strip.pageWidth, screenWidthPx)
                        }
                        val aspect = if (strip.pageWidth > 0 && strip.tile.height > 0) {
                            strip.pageWidth.toFloat() / strip.tile.height
                        } else {
                            1f
                        }
                        StripImage(
                            strip = strip,
                            sample = sample,
                            modifier = Modifier.fillMaxWidth().aspectRatio(aspect),
                        )
                    }

                    item(key = "end") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF121212))
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "${viewModel.seriesTitle} · ${number.chapterLabel()}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                            )
                            if (viewModel.next == null) {
                                Text(
                                    text = "You're all caught up.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF9A93A8),
                                )
                            }
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxSize().systemBarsPadding()) {
                    AnimatedVisibility(
                        visible = chromeVisible,
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                        modifier = Modifier.align(Alignment.TopCenter),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.82f))
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = viewModel.seriesTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = number.chapterLabel(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFB9B2C6),
                                )
                            }
                            if (viewModel.offline) {
                                Text(
                                    text = "Offline",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 10.dp),
                                )
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = chromeVisible,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.Black.copy(alpha = 0.82f))
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val previous = viewModel.previous
                            TextButton(
                                onClick = { previous?.let { onNavigate(it.number) } },
                                enabled = previous != null,
                            ) {
                                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null)
                                Spacer(Modifier.width(2.dp))
                                Text("Prev")
                            }

                            Text(
                                text = "Ch. ${number.chapterKey()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )

                            val next = viewModel.next
                            TextButton(
                                onClick = { next?.let { onNavigate(it.number) } },
                                enabled = next != null,
                            ) {
                                Text("Next")
                                Spacer(Modifier.width(2.dp))
                                Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun buildStrips(pages: List<ReaderPageFile>): List<Strip> = buildList {
    pages.forEachIndexed { index, page ->
        if (page.height <= 0) return@forEachIndexed
        Tiles.split(page.height).forEach { tile ->
            add(Strip(index, page.file, page.width, tile))
        }
    }
}

/** Start offset of each strip in display pixels, matching the aspect ratios used to draw. */
private fun cumulativeHeights(strips: List<Strip>, widthPx: Int): IntArray {
    val starts = IntArray(strips.size)
    var y = 0
    strips.forEachIndexed { index, strip ->
        starts[index] = y
        val height = if (strip.pageWidth > 0) {
            (widthPx.toLong() * strip.tile.height / strip.pageWidth).toInt()
        } else {
            widthPx
        }
        y += height
    }
    return starts
}

@Composable
private fun StripImage(strip: Strip, sample: Int, modifier: Modifier) {
    val key = "${strip.file.absolutePath}:${strip.tile.top}:$sample"
    val bitmap by produceState(initialValue = TileCache.get(key), key1 = key) {
        if (value == null) {
            val decoded = withContext(Dispatchers.IO) {
                Tiles.decode(strip.file, strip.tile, sample)
            }
            if (decoded != null) TileCache.put(key, decoded)
            value = decoded
        }
    }

    val image = bitmap
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.FillWidth,
            modifier = modifier.background(Color(0xFF0A0A0C)),
        )
    } else {
        Box(modifier.background(Color(0xFF141019)))
    }
}

@Composable
private fun PreparingChapter(seriesTitle: String, chapter: Double, done: Int, total: Int) {
    val fraction = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = seriesTitle.ifBlank { "Loading chapter" },
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = chapter.chapterLabel(),
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFB9B2C6),
        )
        Spacer(Modifier.size(20.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.size(10.dp))
        Text(
            text = if (total > 0) "$done / $total pages" else "Fetching chapter…",
            style = MaterialTheme.typography.labelMedium,
            color = Color(0xFF9A93A8),
        )
        Spacer(Modifier.size(14.dp))
        Text(
            text = "Pages are cached as they arrive, so this chapter opens instantly next time.",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF6F687C),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun ReaderError(message: String, onBack: () -> Unit, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = message,
                color = Color(0xFFD8D3E1),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack) { Text("Go back") }
                TextButton(onClick = onRetry) { Text("Try again") }
            }
        }
    }
}
