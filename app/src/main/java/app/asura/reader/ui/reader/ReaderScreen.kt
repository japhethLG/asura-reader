package app.asura.reader.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.ReaderSettings
import app.asura.reader.data.local.ReadingWidth
import app.asura.reader.data.reader.Tile
import app.asura.reader.data.reader.TileCache
import app.asura.reader.data.reader.Tiles
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.common.TrendingSeriesCard
import app.asura.reader.ui.common.appViewModel
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraBg
import app.asura.reader.ui.theme.AsuraHiatus
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.util.formatCountdown
import app.asura.reader.util.formatRelativeTime
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One renderable slice: a tile of a page, resolved to a file on disk. */
private data class Strip(
    val pageIndex: Int,
    val isPageEnd: Boolean,
    val file: File,
    val pageWidth: Int,
    val tile: Tile,
)

@Composable
fun ReaderScreen(
    seriesId: Long,
    number: Double,
    onBack: () -> Unit,
    onNavigate: (Double) -> Unit,
    onOpenSeries: (String) -> Unit = {},
) {
    val viewModel: ReaderViewModel = appViewModel(key = "reader-$seriesId-$number") {
        ReaderViewModel(seriesId, number)
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()

    var chromeVisible by remember { mutableStateOf(true) }
    var restored by remember(number) { mutableStateOf(false) }
    var showResumeToast by remember(number) { mutableStateOf(false) }
    var showChapterPicker by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    // Zoom & horizontal pan state (only intercepts horizontal pan / pinch when zoomed)
    var zoomScale by remember(number) { mutableFloatStateOf(1f) }
    var zoomOffsetX by remember(number) { mutableFloatStateOf(0f) }

    val pages = viewModel.pages
    val strips = remember(pages) { buildStrips(pages) }

    val density = LocalDensity.current
    val config = LocalConfiguration.current
    val screenWidthPx = with(density) { config.screenWidthDp.dp.roundToPx() }
    val screenHeightPx = with(density) { config.screenHeightDp.dp.roundToPx() }
    val contentWidthPx = (screenWidthPx * settings.width.fraction).toInt().coerceAtLeast(1)

    val stripStarts = remember(strips, contentWidthPx) { cumulativeHeights(strips, contentWidthPx) }
    val totalHeightPx = remember(strips, stripStarts, contentWidthPx) {
        if (strips.isEmpty()) {
            1
        } else {
            val last = strips.last()
            val lastH = if (last.pageWidth > 0) {
                (contentWidthPx.toLong() * last.tile.height / last.pageWidth).toInt()
            } else {
                contentWidthPx
            }
            (stripStarts.last() + lastH).coerceAtLeast(1)
        }
    }

    val currentScrollPx by remember(stripStarts) {
        derivedStateOf {
            val idx = listState.firstVisibleItemIndex
            (stripStarts.getOrElse(idx) { totalHeightPx } + listState.firstVisibleItemScrollOffset)
                .coerceIn(0, totalHeightPx)
        }
    }
    val maxScrollPx = (totalHeightPx - screenHeightPx).coerceAtLeast(1)
    val scrollFraction by remember(maxScrollPx) {
        derivedStateOf { (currentScrollPx.toFloat() / maxScrollPx).coerceIn(0f, 1f) }
    }

    // Keep screen on synced with preference
    val view = LocalView.current
    val context = LocalContext.current
    DisposableEffect(view, settings.keepScreenOn) {
        view.keepScreenOn = settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }

    // True fullscreen immersive mode: hide system bars whenever chrome is hidden
    DisposableEffect(context, chromeVisible) {
        val window = context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (chromeVisible) {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }
    DisposableEffect(context) {
        onDispose {
            val window = context.findActivity()?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    // Hardware volume-key scrolling
    DisposableEffect(settings.volumeKeyScroll, screenHeightPx) {
        val handler: (Int) -> Boolean = handler@{ keyCode ->
            if (!settings.volumeKeyScroll) return@handler false
            val delta = (screenHeightPx * 0.78f) * if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) 1f else -1f
            scope.launch {
                chromeVisible = false
                listState.scrollBy(delta)
            }
            true
        }
        ReaderKeyHandler.register(handler)
        onDispose { ReaderKeyHandler.unregister(handler) }
    }

    // Restore saved reading offset
    LaunchedEffect(strips, viewModel.loading, stripStarts) {
        if (!viewModel.loading && !restored && strips.isNotEmpty() && stripStarts.size == strips.size) {
            restored = true
            val saved = viewModel.initialOffset
            val target = stripStarts.indexOfLast { it <= saved }.coerceAtLeast(0)
            val delta = (saved - stripStarts[target]).coerceAtLeast(0)
            if (target > 0 || delta > 0) {
                listState.scrollToItem(target, delta)
                if (saved > 320) showResumeToast = true
            }
        }
    }

    // Auto-dismiss "Continued where you left off" toast
    LaunchedEffect(showResumeToast) {
        if (showResumeToast) {
            delay(4_500)
            showResumeToast = false
        }
    }

    // Persist scroll position + auto-hide chrome on scroll + preload next chapter past 65%
    LaunchedEffect(strips, stripStarts, restored) {
        if (!restored) return@LaunchedEffect
        var lastPx = currentScrollPx
        snapshotFlow {
            val index = listState.firstVisibleItemIndex
            stripStarts.getOrElse(index) { totalHeightPx } + listState.firstVisibleItemScrollOffset
        }
            .distinctUntilChanged { a, b -> (a / 128) == (b / 128) }
            .collect { px ->
                viewModel.saveProgress((px / 128) * 128)
                if (px > lastPx + 240 && chromeVisible && listState.isScrollInProgress) {
                    chromeVisible = false
                }
                lastPx = px
                if (px.toFloat() / maxScrollPx >= 0.65f) {
                    viewModel.maybePreloadNext()
                }
            }
    }

    fun scrollToPixel(px: Int) {
        if (strips.isEmpty() || stripStarts.size != strips.size) return
        val clamped = px.coerceIn(0, totalHeightPx)
        val target = stripStarts.indexOfLast { it <= clamped }.coerceAtLeast(0)
        val delta = (clamped - stripStarts[target]).coerceAtLeast(0)
        scope.launch { listState.scrollToItem(target, delta) }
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
                CircularProgressIndicator(color = AsuraPurple)
            }

            viewModel.error != null -> ReaderError(
                message = viewModel.error ?: "",
                onBack = onBack,
                onRetry = viewModel::load,
            )

            else -> {
                val widthFraction = settings.width.fraction
                val pageGap = settings.pageGapDp.dp

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(settings.tapZones, screenHeightPx, screenWidthPx) {
                            detectTapGestures(
                                onDoubleTap = { tapOffset ->
                                    if (zoomScale > 1.05f) {
                                        zoomScale = 1f
                                        zoomOffsetX = 0f
                                    } else {
                                        zoomScale = 2.2f
                                        val maxPan = screenWidthPx * (zoomScale - 1f) / 2f
                                        val desired = (screenWidthPx / 2f - tapOffset.x) * (zoomScale - 1f)
                                        zoomOffsetX = desired.coerceIn(-maxPan, maxPan)
                                    }
                                },
                                onTap = { tapOffset ->
                                    if (settings.tapZones) {
                                        val yRatio = tapOffset.y / size.height.coerceAtLeast(1)
                                        when {
                                            yRatio < 0.25f -> scope.launch {
                                                chromeVisible = false
                                                listState.scrollBy(-screenHeightPx * 0.78f)
                                            }
                                            yRatio > 0.75f -> scope.launch {
                                                chromeVisible = false
                                                listState.scrollBy(screenHeightPx * 0.78f)
                                            }
                                            else -> chromeVisible = !chromeVisible
                                        }
                                    } else {
                                        chromeVisible = !chromeVisible
                                    }
                                },
                            )
                        }
                        .pointerInput(screenWidthPx) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pointerCount = event.changes.count { it.pressed }
                                    if (pointerCount >= 2) {
                                        val zoom = event.calculateZoom()
                                        val pan = event.calculatePan()
                                        val newScale = (zoomScale * zoom).coerceIn(1f, 3f)
                                        zoomScale = newScale
                                        val maxPan = screenWidthPx * (newScale - 1f) / 2f
                                        zoomOffsetX = if (newScale <= 1.01f) {
                                            0f
                                        } else {
                                            (zoomOffsetX + pan.x).coerceIn(-maxPan, maxPan)
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (pointerCount == 1 && zoomScale > 1.02f) {
                                        val pan = event.calculatePan()
                                        if (kotlin.math.abs(pan.x) > kotlin.math.abs(pan.y)) {
                                            val maxPan = screenWidthPx * (zoomScale - 1f) / 2f
                                            zoomOffsetX = (zoomOffsetX + pan.x).coerceIn(-maxPan, maxPan)
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                ) {
                    LazyColumn(
                        state = listState,
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = zoomScale
                                scaleY = zoomScale
                                translationX = zoomOffsetX
                            },
                    ) {
                        itemsIndexed(strips) { _, strip ->
                            val sample = remember(strip.pageWidth, contentWidthPx) {
                                Tiles.sampleFor(strip.pageWidth, contentWidthPx)
                            }
                            val aspect = if (strip.pageWidth > 0 && strip.tile.height > 0) {
                                strip.pageWidth.toFloat() / strip.tile.height
                            } else {
                                1f
                            }
                            StripImage(
                                strip = strip,
                                sample = sample,
                                modifier = Modifier
                                    .fillMaxWidth(widthFraction)
                                    .aspectRatio(aspect),
                            )
                            if (strip.isPageEnd && settings.pageGapDp > 0) {
                                Spacer(Modifier.height(pageGap))
                            }
                        }

                        // Website-style End-of-Chapter Card
                        item(key = "end") {
                            EndOfChapterFooter(
                                seriesTitle = viewModel.seriesTitle,
                                currentNumber = number,
                                previous = viewModel.previous,
                                next = viewModel.next,
                                recommended = viewModel.recommended,
                                onPrev = { viewModel.previous?.let { onNavigate(it.number) } },
                                onNext = { viewModel.next?.let { if (!it.isPremium) onNavigate(it.number) } },
                                onSeries = onBack,
                                onOpenRecommended = onOpenSeries,
                            )
                        }
                    }
                }

                // Night dimmer scrim overlay (strictly non-interactive)
                if (settings.dimmer > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = settings.dimmer)),
                    )
                }

                // Subtle persistent thin reading progress bar when chrome is hidden
                if (settings.showProgressBar && !chromeVisible) {
                    LinearProgressIndicator(
                        progress = { scrollFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .align(Alignment.BottomCenter),
                        color = AsuraPurple,
                        trackColor = Color.White.copy(alpha = 0.12f),
                    )
                }

                // "Continue where you left off" toast (matching ChapterReader.js)
                AnimatedVisibility(
                    visible = showResumeToast && !chromeVisible,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .systemBarsPadding()
                        .padding(bottom = 18.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(24.dp))
                            .background(AsuraSurface.copy(alpha = 0.94f))
                            .border(1.dp, AsuraPurple.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
                            .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Continued where you left off",
                            fontSize = 12.sp,
                            color = Color.White,
                        )
                        TextButton(
                            onClick = {
                                showResumeToast = false
                                scrollToPixel(0)
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text("Top", fontSize = 12.sp, color = AsuraAccent, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Top & Bottom Chrome Overlays
                Box(modifier = Modifier.fillMaxSize()) {
                    AnimatedVisibility(
                        visible = chromeVisible,
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                        modifier = Modifier.align(Alignment.TopCenter),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AsuraSurface.copy(alpha = 0.94f))
                                .statusBarsPadding()
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = Color.White,
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showChapterPicker = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = viewModel.seriesTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = buildString {
                                            append(number.chapterLabel())
                                            viewModel.chapterTitle?.takeIf { it.isNotBlank() }?.let {
                                                append(" — ").append(it)
                                            }
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AsuraAccent,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ArrowDropDown,
                                        contentDescription = "Select chapter",
                                        tint = AsuraAccent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                            if (viewModel.offline) {
                                Text(
                                    text = "OFFLINE",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AsuraAccent,
                                    modifier = Modifier
                                        .background(AsuraPurple.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                            IconButton(onClick = { showSettingsSheet = true }) {
                                Icon(
                                    Icons.Default.Tune,
                                    contentDescription = "Reader settings",
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    // Return to top floating button (when scrolled down + chrome visible)
                    AnimatedVisibility(
                        visible = chromeVisible && scrollFraction > 0.12f,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 14.dp, bottom = 108.dp),
                    ) {
                        SmallFloatingActionButton(
                            onClick = { scrollToPixel(0) },
                            containerColor = AsuraSurface,
                            contentColor = Color.White,
                            shape = CircleShape,
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Return to top")
                        }
                    }

                    AnimatedVisibility(
                        visible = chromeVisible,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(AsuraSurface.copy(alpha = 0.94f))
                                .navigationBarsPadding()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            // Interactive chapter scrub bar
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                            ) {
                                Slider(
                                    value = scrollFraction,
                                    onValueChange = { frac ->
                                        scrollToPixel((frac * maxScrollPx).toInt())
                                    },
                                    modifier = Modifier.weight(1f).height(28.dp),
                                    colors = SliderDefaults.colors(
                                        thumbColor = AsuraPurple,
                                        activeTrackColor = AsuraPurple,
                                        inactiveTrackColor = AsuraOutline,
                                    ),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${(scrollFraction * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AsuraTextMuted,
                                    modifier = Modifier.width(34.dp),
                                    textAlign = TextAlign.End,
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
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

                                // Chapter picker trigger pill
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 8.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(AsuraSurfaceHigh)
                                        .border(1.dp, AsuraOutline, RoundedCornerShape(8.dp))
                                        .clickable { showChapterPicker = true }
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "Ch. ${number.chapterKey()}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                    )
                                    Icon(
                                        Icons.Default.ArrowDropDown,
                                        contentDescription = "Choose chapter",
                                        tint = AsuraTextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                val next = viewModel.next
                                val canGoNext = next != null && !next.isPremium
                                TextButton(
                                    onClick = { if (canGoNext) onNavigate(next.number) },
                                    enabled = canGoNext,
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

    if (showChapterPicker) {
        ChapterPickerSheet(
            chapters = viewModel.chapters,
            currentNumber = number,
            onDismiss = { showChapterPicker = false },
            onSelect = { ch ->
                showChapterPicker = false
                if (!ch.isPremium && ch.number != number) {
                    onNavigate(ch.number)
                }
            },
        )
    }

    if (showSettingsSheet) {
        ReaderSettingsSheet(
            settings = settings,
            onUpdate = viewModel::updateSettings,
            onDismiss = { showSettingsSheet = false },
        )
    }
}

@Composable
private fun EndOfChapterFooter(
    seriesTitle: String,
    currentNumber: Double,
    previous: ChapterRow?,
    next: ChapterRow?,
    recommended: List<SeriesSummary>,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeries: () -> Unit,
    onOpenRecommended: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AsuraBg)
            .padding(horizontal = 18.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = seriesTitle,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Finished ${currentNumber.chapterLabel()}",
            style = MaterialTheme.typography.bodySmall,
            color = AsuraTextSubtle,
        )

        Spacer(Modifier.height(18.dp))

        when {
            next != null && !next.isPremium -> {
                Button(
                    onClick = onNext,
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                ) {
                    Text(
                        text = "Next: ${next.number.chapterLabel()}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null)
                }
            }

            next != null -> {
                val countdown = formatCountdown(next.earlyAccessUntil)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AsuraHiatus.copy(alpha = 0.14f))
                        .border(1.dp, AsuraHiatus.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Lock,
                            contentDescription = null,
                            tint = AsuraHiatus,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (countdown != null) {
                                "${next.number.chapterLabel()} unlocks in $countdown"
                            } else {
                                "${next.number.chapterLabel()} is in Early Access"
                            },
                            color = AsuraHiatus,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                        )
                    }
                }
            }

            else -> {
                Text(
                    text = "You're all caught up!",
                    style = MaterialTheme.typography.titleSmall,
                    color = AsuraAccent,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = onPrev,
                enabled = previous != null,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(previous?.let { "Ch. ${it.number.chapterKey()}" } ?: "First")
            }
            OutlinedButton(
                onClick = onSeries,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp),
            ) {
                Text("Series Page")
            }
        }

        if (recommended.isNotEmpty()) {
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Recommended Series",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(recommended, key = { "rec-${it.id}" }) { rec ->
                    TrendingSeriesCard(
                        summary = rec,
                        onClick = { onOpenRecommended(rec.slug) },
                        modifier = Modifier.width(114.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(48.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChapterPickerSheet(
    chapters: List<ChapterRow>,
    currentNumber: Double,
    onDismiss: () -> Unit,
    onSelect: (ChapterRow) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(chapters, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            chapters
        } else {
            chapters.filter {
                it.number.chapterKey().lowercase().contains(q) ||
                    (it.title?.lowercase()?.contains(q) == true)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AsuraSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = "Jump to Chapter (${chapters.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search chapter…", fontSize = 13.sp, color = AsuraTextSubtle) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AsuraTextSubtle) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(8.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AsuraBg,
                    unfocusedContainerColor = AsuraBg,
                    focusedBorderColor = AsuraPurple,
                    unfocusedBorderColor = AsuraOutline,
                ),
            )
            Spacer(Modifier.height(10.dp))

            LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                items(filtered, key = { it.number }) { chapter ->
                    val current = chapter.number == currentNumber
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (current) AsuraPurple.copy(alpha = 0.22f) else Color.Transparent)
                            .clickable(enabled = !chapter.isPremium) { onSelect(chapter) }
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (chapter.isRead) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = AsuraPurple.copy(alpha = 0.8f),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chapter.number.chapterLabel(),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (current) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    current -> AsuraAccent
                                    chapter.isPremium -> AsuraTextSubtle
                                    chapter.isRead -> AsuraTextSubtle
                                    else -> Color.White
                                },
                            )
                            val sub = listOfNotNull(
                                chapter.title?.takeIf { it.isNotBlank() },
                                formatRelativeTime(chapter.publishedAt).takeIf { it.isNotBlank() },
                            ).joinToString(" · ")
                            if (sub.isNotBlank()) {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AsuraTextSubtle,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (chapter.isPremium) {
                            Icon(
                                Icons.Default.Lock,
                                contentDescription = "Early access",
                                tint = AsuraHiatus,
                                modifier = Modifier.size(16.dp),
                            )
                        } else if (chapter.downloaded) {
                            Icon(
                                Icons.Default.DownloadDone,
                                contentDescription = "Downloaded",
                                tint = AsuraPurple,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    HorizontalDivider(color = AsuraOutline.copy(alpha = 0.4f))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    settings: ReaderSettings,
    onUpdate: ((ReaderSettings) -> ReaderSettings) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AsuraSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Reader Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Reading Width", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                AsuraSegmentedTabs(
                    options = ReadingWidth.entries.map { it to it.label },
                    selected = settings.width,
                    onSelect = { w -> onUpdate { it.copy(width = w) } },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Page Spacing", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                AsuraSegmentedTabs(
                    options = listOf(0 to "Seamless", 4 to "Small", 8 to "Wide"),
                    selected = settings.pageGapDp,
                    onSelect = { gap -> onUpdate { it.copy(pageGapDp = gap) } },
                )
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Night Dimmer", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                    Text("${(settings.dimmer * 100).toInt()}%", style = MaterialTheme.typography.labelSmall, color = AsuraAccent)
                }
                Slider(
                    value = settings.dimmer,
                    onValueChange = { d -> onUpdate { it.copy(dimmer = d) } },
                    valueRange = 0f..0.7f,
                    colors = SliderDefaults.colors(thumbColor = AsuraPurple, activeTrackColor = AsuraPurple),
                )
            }

            HorizontalDivider(color = AsuraOutline)

            SettingSwitchRow(
                title = "Volume-key scrolling",
                subtitle = "Use volume buttons to scroll up or down",
                checked = settings.volumeKeyScroll,
                onCheckedChange = { v -> onUpdate { it.copy(volumeKeyScroll = v) } },
            )
            SettingSwitchRow(
                title = "Tap-zone scrolling",
                subtitle = "Tap top/bottom edge to scroll, center for controls",
                checked = settings.tapZones,
                onCheckedChange = { v -> onUpdate { it.copy(tapZones = v) } },
            )
            SettingSwitchRow(
                title = "Show reading progress bar",
                subtitle = "Thin bar along the bottom edge while reading",
                checked = settings.showProgressBar,
                onCheckedChange = { v -> onUpdate { it.copy(showProgressBar = v) } },
            )
            SettingSwitchRow(
                title = "Keep screen awake",
                subtitle = "Prevent the display from sleeping while reading",
                checked = settings.keepScreenOn,
                onCheckedChange = { v -> onUpdate { it.copy(keepScreenOn = v) } },
            )
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = AsuraTextSubtle)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun buildStrips(pages: List<ReaderPageFile>): List<Strip> = buildList {
    pages.forEachIndexed { index, page ->
        if (page.height <= 0) return@forEachIndexed
        val tiles = Tiles.split(page.height)
        tiles.forEachIndexed { tileIdx, tile ->
            add(
                Strip(
                    pageIndex = index,
                    isPageEnd = tileIdx == tiles.lastIndex,
                    file = page.file,
                    pageWidth = page.width,
                    tile = tile,
                ),
            )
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
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(6.dp))
        Text(
            text = chapter.chapterLabel(),
            style = MaterialTheme.typography.bodyMedium,
            color = AsuraAccent,
        )
        Spacer(Modifier.size(20.dp))
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
            color = AsuraPurple,
            trackColor = AsuraOutline,
        )
        Spacer(Modifier.size(10.dp))
        Text(
            text = if (total > 0) "$done / $total pages" else "Fetching chapter…",
            style = MaterialTheme.typography.labelMedium,
            color = AsuraTextMuted,
        )
        Spacer(Modifier.size(14.dp))
        Text(
            text = "Pages are cached as they arrive, so this chapter opens instantly next time.",
            style = MaterialTheme.typography.labelSmall,
            color = AsuraTextSubtle,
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
                color = AsuraTextMuted,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onBack) { Text("Go back") }
                Button(onClick = onRetry) { Text("Try again") }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
