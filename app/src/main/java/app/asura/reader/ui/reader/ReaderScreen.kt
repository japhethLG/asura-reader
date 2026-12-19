package app.asura.reader.ui.reader

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.text.format.DateFormat
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BatteryStd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.ColorFilterMode
import app.asura.reader.data.local.ReaderSettings
import app.asura.reader.data.local.ReadingMode
import app.asura.reader.data.local.ReadingWidth
import app.asura.reader.data.reader.AmbilightIntensity
import app.asura.reader.data.reader.AmbilightSlice
import app.asura.reader.data.reader.DeviceStillnessMonitor
import app.asura.reader.data.reader.EyeHeightPacer
import app.asura.reader.data.reader.FocusSlice
import app.asura.reader.data.reader.GazeAttentionController
import app.asura.reader.data.reader.GazeAttentionStatus
import app.asura.reader.data.reader.PanelAmbilightMath
import app.asura.reader.data.reader.PanelAmbilightSampler
import app.asura.reader.data.reader.ScrollPaceZone
import app.asura.reader.data.reader.SleepDriftBookmark
import app.asura.reader.data.reader.SleepDriftBookmarkStore
import app.asura.reader.data.reader.SleepDriftEvaluator
import app.asura.reader.data.reader.SmartScrollAnalyzer
import app.asura.reader.data.reader.SmartScrollMath
import app.asura.reader.data.reader.Tile
import app.asura.reader.data.reader.TileCache
import app.asura.reader.data.reader.Tiles
import app.asura.reader.data.remote.CommentTarget
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.common.CommentsBottomSheet
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.TrendingSeriesCard
import app.asura.reader.ui.common.appViewModel
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraBg
import app.asura.reader.ui.theme.AsuraGold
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Carries an active auto-scroll session seamlessly across chapter transitions within the same series,
 * while clearing automatically if the user manually stops auto-scroll or exits the reader.
 */
object ReaderAutoScrollSession {
    @Volatile private var resumeSeriesId: Long = -1L

    fun armForNextChapter(seriesId: Long) {
        if (seriesId > 0L) resumeSeriesId = seriesId
    }

    fun clear() {
        resumeSeriesId = -1L
    }

    fun consumeForSeries(seriesId: Long): Boolean {
        val match = seriesId > 0L && resumeSeriesId == seriesId
        resumeSeriesId = -1L
        return match
    }
}

/** One renderable slice: a tile of a page, or a progressive loading/retry placeholder slot. */
private data class Strip(
    val pageIndex: Int,
    val isPageEnd: Boolean,
    val file: File?,
    val pageWidth: Int,
    val tile: Tile,
    val failed: Boolean = false,
)

@Composable
fun ReaderScreen(
    seriesId: Long,
    number: Double,
    onBack: () -> Unit,
    onNavigate: (Double) -> Unit,
    onOpenSeries: (String) -> Unit = {},
    onOpenLogin: () -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
) {
    val viewModel: ReaderViewModel = appViewModel(key = "reader-$seriesId-$number") {
        ReaderViewModel(seriesId, number)
    }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appSettings by Graph.appPrefs.settings.collectAsStateWithLifecycle()
    val accountSession by Graph.accountPrefs.session.collectAsStateWithLifecycle()
    val preparing by viewModel.preparing.collectAsStateWithLifecycle()

    val resumeAutoScroll = remember(seriesId, number) {
        ReaderAutoScrollSession.consumeForSeries(seriesId)
    }
    var chromeVisible by remember(number) { mutableStateOf(!resumeAutoScroll) }
    var restored by remember(number) { mutableStateOf(false) }
    var showResumeToast by remember(number) { mutableStateOf(false) }
    var showChapterPicker by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showSmartScrollSheet by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportToast by remember { mutableStateOf<String?>(null) }
    var autoScrolling by remember(number) { mutableStateOf(resumeAutoScroll) }
    var autoScrollReachedEnd by remember(number) { mutableStateOf(false) }
    var autoScrollPaused by remember(number) { mutableStateOf(false) }
    var autoScrollHeld by remember(number) { mutableStateOf(false) }
    var gazeAwayState by remember(number) { mutableStateOf(false) }
    var autoScrollZone by remember(number) { mutableStateOf<ScrollPaceZone?>(null) }
    var subPixelOffset by remember(number) { mutableFloatStateOf(0f) }
    var panelMenuTarget by remember { mutableStateOf<Pair<Int, File>?>(null) }
    var autoNextCancelled by remember(number) { mutableStateOf(false) }

    fun navigateToChapter(targetNumber: Double) {
        if (autoScrolling || autoScrollReachedEnd) {
            ReaderAutoScrollSession.armForNextChapter(seriesId)
        } else {
            ReaderAutoScrollSession.clear()
        }
        onNavigate(targetNumber)
    }

    fun exitReader() {
        ReaderAutoScrollSession.clear()
        onBack()
    }

    val latestSpeed by rememberUpdatedState(settings.autoScrollSpeed)
    val latestSmart by rememberUpdatedState(settings.smartAutoScroll)
    val latestSmartConfig by rememberUpdatedState(settings.smartScroll)

    LaunchedEffect(reportToast) {
        if (reportToast != null) {
            delay(3_000)
            reportToast = null
        }
    }

    // Zoom & horizontal pan state (only intercepts horizontal pan / pinch when zoomed)
    var zoomScale by remember(number) { mutableFloatStateOf(1f) }
    var zoomOffsetX by remember(number) { mutableFloatStateOf(0f) }

    val pages = viewModel.pages
    val strips = remember(pages) { buildStrips(pages) }
    val latestStrips by rememberUpdatedState(strips)
    val latestPages by rememberUpdatedState(pages)
    val isPagedMode = settings.readingMode != ReadingMode.Vertical
    val latestIsPagedMode by rememberUpdatedState(isPagedMode)
    val pagerState = rememberPagerState(pageCount = { (pages.size + 1).coerceAtLeast(1) })

    val density = LocalDensity.current
    // Base speed calibrated at 180 dp/s so 1.0x matches natural webtoon reading pace (0.4x..3.0x spans 72..540 dp/s).
    val latestBasePxPerSec by rememberUpdatedState(with(density) { 180.dp.toPx() })
    val config = LocalConfiguration.current
    val screenWidthPx = with(density) { config.screenWidthDp.dp.roundToPx() }
    val screenHeightPx = with(density) { config.screenHeightDp.dp.roundToPx() }
    val contentWidthPx = (screenWidthPx * settings.width.fraction).toInt().coerceAtLeast(1)

    val stripStarts = remember(strips, contentWidthPx) { cumulativeHeights(strips, contentWidthPx) }
    val latestStripStarts by rememberUpdatedState(stripStarts)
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
    val latestTotalHeightPx by rememberUpdatedState(totalHeightPx)
    fun currentScrollPixelOffset(): Int {
        val starts = latestStripStarts
        val total = latestTotalHeightPx
        if (latestIsPagedMode || starts.isEmpty()) return 0
        val idx = listState.firstVisibleItemIndex
        return (starts.getOrElse(idx) { total } + listState.firstVisibleItemScrollOffset).coerceIn(0, total)
    }

    val maxScrollPx = (totalHeightPx - screenHeightPx).coerceAtLeast(1)
    // Keep as State objects (never read .value in ReaderScreen's body) so scrolling doesn't recompose the whole screen every frame.
    val scrollFractionState = remember(stripStarts, totalHeightPx, maxScrollPx, isPagedMode, pages.size) {
        derivedStateOf {
            if (isPagedMode) {
                if (pages.isEmpty()) 0f
                else (pagerState.currentPage.toFloat() / pages.size.coerceAtLeast(1)).coerceIn(0f, 1f)
            } else {
                if (stripStarts.isEmpty() || totalHeightPx <= screenHeightPx) {
                    0f
                } else {
                    val idx = listState.firstVisibleItemIndex
                    val px = (stripStarts.getOrElse(idx) { totalHeightPx } + listState.firstVisibleItemScrollOffset)
                        .coerceIn(0, totalHeightPx)
                    (px.toFloat() / maxScrollPx).coerceIn(0f, 1f)
                }
            }
        }
    }
    val readPercentState = remember(scrollFractionState) {
        derivedStateOf { (scrollFractionState.value * 100f).toInt().coerceIn(0, 100) }
    }

    // Keep native high refresh rate locked while auto-scroll is running (don't churn display mode on brief thumb Hold).
    val highRefreshRateActive = autoScrolling &&
        !autoScrollPaused &&
        !chromeVisible &&
        !showSmartScrollSheet &&
        !isPagedMode

    // Keep screen on synced with preference
    val view = LocalView.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val gazeController = remember(context) { GazeAttentionController(context) }
    val gazeStatus by gazeController.status.collectAsStateWithLifecycle()
    val gazeTelemetry by gazeController.telemetry.collectAsStateWithLifecycle()

    // Modular Lab 1: Eye-Height Paced Scroll + Micro-Rewind on Resume
    val eyePacer = remember(number) { EyeHeightPacer() }
    var eyePaceMultiplier by remember(number) { mutableFloatStateOf(1.0f) }
    var gazeAwayStartedMs by remember(number) { mutableStateOf(0L) }

    // Modular Lab 2: Sleep-Drift Protection (motionless phone + eyes closed/away)
    val stillnessMonitor = remember(context) { DeviceStillnessMonitor(context) }
    val sleepDriftEvaluator = remember(number) { SleepDriftEvaluator() }
    val sleepDriftStore = remember(context) { SleepDriftBookmarkStore(context) }
    var sleepDriftRewindPx by remember(number) { mutableStateOf<Int?>(null) }
    var sleepDriftReleaseWakeLock by remember(number) { mutableStateOf(false) }

    // Modular Lab 3: Panel Ambilight (dominant focus-zone accent color)
    var ambientArgb by remember(number) { mutableIntStateOf(PanelAmbilightMath.NEUTRAL_DARK_ARGB) }

    DisposableEffect(gazeController, stillnessMonitor) {
        onDispose {
            gazeController.release()
            stillnessMonitor.release()
        }
    }

    // Surface any overnight Sleep-Drift bookmark for this chapter when opened.
    LaunchedEffect(seriesId, number) {
        val saved = sleepDriftStore.forChapter(seriesId, number)
        if (saved != null) sleepDriftRewindPx = saved.scrollPx
    }

    LaunchedEffect(gazeStatus, settings.smartScroll.gazeMicroRewindEnabled, isPagedMode) {
        val nowAway = gazeStatus == GazeAttentionStatus.Away
        val wasAway = gazeAwayState
        gazeAwayState = nowAway
        if (nowAway && !wasAway) {
            gazeAwayStartedMs = android.os.SystemClock.elapsedRealtime()
        } else if (!nowAway && wasAway) {
            val awayMs = if (gazeAwayStartedMs > 0L) {
                android.os.SystemClock.elapsedRealtime() - gazeAwayStartedMs
            } else {
                0L
            }
            gazeAwayStartedMs = 0L
            if (gazeStatus == GazeAttentionStatus.Attentive &&
                settings.smartScroll.gazeMicroRewindEnabled &&
                !isPagedMode &&
                autoScrolling &&
                !autoScrollPaused
            ) {
                val rewindPx = EyeHeightPacer.microRewindPx(awayMs, screenHeightPx)
                if (rewindPx > 0) {
                    runCatching { listState.animateScrollBy(-rewindPx.toFloat()) }
                }
            }
        }
    }

    // Eye-Height Paced Scroll feed (MediaPipe vertical gaze -> speed multiplier).
    LaunchedEffect(
        gazeTelemetry,
        autoScrolling,
        autoScrollPaused,
        showSmartScrollSheet,
        settings.smartScroll.eyeHeightPacingEnabled,
        settings.smartScroll.eyePacingStrength,
        settings.smartScroll.eyePacingSensitivity,
    ) {
        if (!autoScrolling ||
            autoScrollPaused ||
            showSmartScrollSheet ||
            !settings.smartScroll.gazePauseEnabled ||
            !settings.smartScroll.eyeHeightPacingEnabled ||
            !gazeTelemetry.hasVerticalGaze ||
            gazeTelemetry.status != GazeAttentionStatus.Attentive
        ) {
            if (!autoScrolling || autoScrollPaused || showSmartScrollSheet || !settings.smartScroll.eyeHeightPacingEnabled) {
                eyePacer.reset()
            }
            eyePaceMultiplier = 1.0f
        } else if (!gazeTelemetry.eyesBlinking) {
            // Skip mid-blink frames so eyelid droop doesn't spike speed or corrupt neutral baseline.
            eyePaceMultiplier = eyePacer.onSample(
                rawVerticalGaze = gazeTelemetry.verticalGaze,
                strength = settings.smartScroll.eyePacingStrength,
                sensitivity = settings.smartScroll.eyePacingSensitivity,
            )
        }
    }

    // Sleep-Drift Protection loop: stops scrolling & releases keepScreenOn when user dozes off.
    LaunchedEffect(
        autoScrolling,
        autoScrollPaused,
        settings.smartScroll.gazePauseEnabled,
        settings.smartScroll.sleepDriftEnabled,
        settings.smartScroll.sleepDriftSeconds,
        isPagedMode,
    ) {
        val active = autoScrolling &&
            !autoScrollPaused &&
            settings.smartScroll.gazePauseEnabled &&
            settings.smartScroll.sleepDriftEnabled
        stillnessMonitor.setActive(active)
        if (!active) return@LaunchedEffect

        sleepDriftReleaseWakeLock = false
        val startPx = currentScrollPixelOffset()
        sleepDriftEvaluator.reset(startPx)
        while (true) {
            delay(1_000L)
            val nowMs = android.os.SystemClock.elapsedRealtime()
            val curPx = currentScrollPixelOffset()
            val rewindPx = sleepDriftEvaluator.onTick(
                telemetry = gazeController.telemetry.value,
                phoneStillMs = stillnessMonitor.stillDurationMs(nowMs),
                currentScrollPx = curPx,
                timeoutSec = settings.smartScroll.sleepDriftSeconds,
                nowMs = nowMs,
            )
            if (rewindPx != null) {
                sleepDriftStore.save(
                    SleepDriftBookmark(
                        seriesId = seriesId,
                        chapterNumber = number,
                        scrollPx = rewindPx,
                        savedAtMs = System.currentTimeMillis(),
                    ),
                )
                autoScrolling = false
                autoScrollReachedEnd = false
                ReaderAutoScrollSession.clear()
                autoScrollPaused = false
                autoScrollHeld = false
                autoScrollZone = null
                subPixelOffset = 0f
                sleepDriftReleaseWakeLock = true
                sleepDriftRewindPx = rewindPx
                stillnessMonitor.setActive(false)
                break
            }
        }
    }

    // Panel Ambilight sampler & live focus-zone color evaluator (works with or without Auto-Scroll).
    LaunchedEffect(settings.panelAmbilight, strips, pages, contentWidthPx, isPagedMode) {
        if (settings.panelAmbilight == AmbilightIntensity.Off) {
            ambientArgb = PanelAmbilightMath.NEUTRAL_DARK_ARGB
            return@LaunchedEffect
        }
        while (true) {
            if (isPagedMode) {
                val pIdx = pagerState.currentPage
                val file = pages.getOrNull(pIdx)?.file
                if (file != null) {
                    val key = PanelAmbilightSampler.tileKey(file, -1)
                    val bands = PanelAmbilightSampler.getCached(key) ?: PanelAmbilightSampler.sampleIfNeeded(key) {
                        TileCache.get("paged:${file.absolutePath}") ?: withContext(Dispatchers.Default) {
                            runCatching {
                                val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }
                                android.graphics.BitmapFactory.decodeFile(file.path, opts)
                            }.getOrNull()
                        }
                    }
                    if (bands != null) {
                        ambientArgb = PanelAmbilightMath.evaluateFocusColor(
                            listOf(AmbilightSlice(bands, 0f, 1f, 1000f)),
                        )
                    }
                }
            } else if (strips.isNotEmpty()) {
                val info = listState.layoutInfo
                val vpStart = info.viewportStartOffset.toFloat()
                val vpH = (info.viewportEndOffset - info.viewportStartOffset).toFloat().coerceAtLeast(1f)
                val fTop = vpStart + vpH * 0.12f
                val fBot = vpStart + vpH * 0.88f
                val slices = ArrayList<AmbilightSlice>(4)
                for (item in info.visibleItemsInfo) {
                    val strip = strips.getOrNull(item.index) ?: continue
                    val file = strip.file ?: continue
                    val itemTop = item.offset.toFloat()
                    val itemSize = item.size.toFloat().coerceAtLeast(1f)
                    val ovTop = maxOf(fTop, itemTop)
                    val ovBot = minOf(fBot, itemTop + itemSize)
                    if (ovBot <= ovTop) continue
                    val key = PanelAmbilightSampler.tileKey(file, strip.tile.top)
                    val bands = PanelAmbilightSampler.getCached(key) ?: PanelAmbilightSampler.sampleIfNeeded(key) {
                        val sample = Tiles.sampleFor(strip.pageWidth, contentWidthPx)
                        val cacheKey = "${file.absolutePath}:${strip.tile.top}:$sample"
                        TileCache.get(cacheKey) ?: withContext(Dispatchers.Default) {
                            Tiles.decode(file, strip.tile, 4)
                        }
                    } ?: continue
                    slices += AmbilightSlice(
                        bandColors = bands,
                        startFrac = (ovTop - itemTop) / itemSize,
                        endFrac = (ovBot - itemTop) / itemSize,
                        overlapPx = ovBot - ovTop,
                    )
                }
                if (slices.isNotEmpty()) {
                    ambientArgb = PanelAmbilightMath.evaluateFocusColor(slices)
                }
            }
            delay(260L)
        }
    }

    LaunchedEffect(
        autoScrolling,
        autoScrollPaused,
        chromeVisible,
        showSmartScrollSheet,
        settings.smartScroll,
        lifecycleOwner,
    ) {
        val active = autoScrolling && !autoScrollPaused && !chromeVisible && !showSmartScrollSheet
        gazeController.setState(active = active, owner = lifecycleOwner, config = settings.smartScroll)
    }
    DisposableEffect(view, settings.keepScreenOn, sleepDriftReleaseWakeLock) {
        view.keepScreenOn = settings.keepScreenOn && !sleepDriftReleaseWakeLock
        onDispose { view.keepScreenOn = false }
    }

    // Lock highest native display refresh rate while actively auto-scrolling so LTPO displays don't drop to 30Hz/60Hz.
    DisposableEffect(context, view, highRefreshRateActive) {
        val activity = context.findActivity()
        val window = activity?.window
        val prevModeId = window?.attributes?.preferredDisplayModeId ?: 0
        if (highRefreshRateActive) {
            if (Build.VERSION.SDK_INT >= 35) {
                runCatching { view.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_HIGH }
            }
            if (activity != null && window != null) {
                runCatching {
                    val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        activity.display
                    } else {
                        @Suppress("DEPRECATION")
                        activity.windowManager.defaultDisplay
                    }
                    val activeMode = display?.mode
                    val bestMode = display?.supportedModes
                        ?.filter {
                            activeMode == null ||
                                (it.physicalWidth == activeMode.physicalWidth && it.physicalHeight == activeMode.physicalHeight)
                        }
                        ?.maxByOrNull { it.refreshRate }
                    if (bestMode != null) {
                        val attrs = window.attributes
                        if (attrs.preferredDisplayModeId != bestMode.modeId) {
                            attrs.preferredDisplayModeId = bestMode.modeId
                            window.attributes = attrs
                        }
                    }
                }
            }
        }
        onDispose {
            if (highRefreshRateActive) {
                if (Build.VERSION.SDK_INT >= 35) {
                    runCatching { view.requestedFrameRate = View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT }
                }
                if (window != null) {
                    runCatching {
                        val attrs = window.attributes
                        if (attrs.preferredDisplayModeId != prevModeId) {
                            attrs.preferredDisplayModeId = prevModeId
                            window.attributes = attrs
                        }
                    }
                }
            }
        }
    }

    // Per-reader brightness override (automatically restores system brightness on exit)
    DisposableEffect(context, settings.brightness) {
        val window = context.findActivity()?.window
        if (window != null) {
            val attrs = window.attributes
            attrs.screenBrightness = if (settings.brightness < 0f) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                settings.brightness.coerceIn(0.05f, 1.0f)
            }
            window.attributes = attrs
        }
        onDispose {
            val w = context.findActivity()?.window
            if (w != null) {
                val attrs = w.attributes
                attrs.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = attrs
            }
        }
    }

    // Lookahead on-device OCR + empty-gutter analyzer (runs only while Smart Auto-Scroll is active)
    LaunchedEffect(autoScrolling, settings.smartAutoScroll, strips, pages, contentWidthPx, isPagedMode) {
        if (!autoScrolling || !settings.smartAutoScroll) return@LaunchedEffect
        if (isPagedMode) {
            if (pages.isEmpty()) return@LaunchedEffect
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .collect { pageIdx ->
                    val end = (pageIdx + 2).coerceAtMost(pages.lastIndex)
                    for (i in pageIdx.coerceAtLeast(0)..end) {
                        val f = pages[i].file ?: continue
                        val profileKey = SmartScrollAnalyzer.tileKey(f, -1)
                        if (SmartScrollAnalyzer.getCached(profileKey) != null) continue
                        SmartScrollAnalyzer.analyzeIfNeeded(profileKey) {
                            TileCache.get("paged:${f.absolutePath}") ?: withContext(Dispatchers.Default) {
                                runCatching {
                                    val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                    android.graphics.BitmapFactory.decodeFile(f.path, opts)
                                    val maxDim = maxOf(opts.outWidth, opts.outHeight)
                                    val sample = if (maxDim > 2048) (maxDim / 1024).coerceAtLeast(2) else 1
                                    android.graphics.BitmapFactory.decodeFile(
                                        f.path,
                                        android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
                                    )
                                }.getOrNull()
                            }
                        }
                    }
                }
        } else {
            if (strips.isEmpty()) return@LaunchedEffect
            snapshotFlow { listState.firstVisibleItemIndex }
                .distinctUntilChanged()
                .collect { anchor ->
                    val end = (anchor + 3).coerceAtMost(strips.lastIndex)
                    for (i in anchor.coerceAtLeast(0)..end) {
                        val s = strips[i]
                        val f = s.file ?: continue
                        val profileKey = SmartScrollAnalyzer.tileKey(f, s.tile.top)
                        if (SmartScrollAnalyzer.getCached(profileKey) != null) continue
                        val sample = Tiles.sampleFor(s.pageWidth, contentWidthPx)
                        val tileCacheKey = "${f.absolutePath}:${s.tile.top}:$sample"
                        SmartScrollAnalyzer.analyzeIfNeeded(profileKey) {
                            TileCache.get(tileCacheKey) ?: withContext(Dispatchers.Default) {
                                Tiles.decode(f, s.tile, sample)?.also { TileCache.put(tileCacheKey, it) }
                            }
                        }
                    }
                }
        }
    }

    // Smooth hands-free Auto-Scroll loop (Smart text-aware cruise control or Constant speed)
    LaunchedEffect(autoScrolling, isPagedMode) {
        if (!autoScrolling) {
            autoScrollZone = null
            autoScrollHeld = false
            subPixelOffset = 0f
            return@LaunchedEffect
        }
        // Wait until the chapter finishes loading & initial layout completes (critical when
        // auto-scroll persists automatically into the next chapter!).
        while (autoScrolling) {
            if (viewModel.locked || viewModel.error != null) {
                autoScrolling = false
                chromeVisible = true
                return@LaunchedEffect
            }
            val contentReady = !viewModel.loading &&
                latestPages.isNotEmpty() &&
                (isPagedMode || (latestStrips.isNotEmpty() && restored && listState.layoutInfo.totalItemsCount > 1))
            if (contentReady) break
            delay(64L)
        }
        if (!autoScrolling) return@LaunchedEffect
        // Let LazyColumn / HorizontalPager settle one frame after loading before reading canScrollForward.
        withFrameNanos { }

        if (isPagedMode) {
            while (autoScrolling) {
                while (autoScrolling && (autoScrollPaused || autoScrollHeld || gazeAwayState || chromeVisible || showSmartScrollSheet)) {
                    if (autoScrollHeld) {
                        autoScrollZone = ScrollPaceZone.Hold
                    } else if (gazeAwayState) {
                        autoScrollZone = ScrollPaceZone.Away
                    }
                    delay(60L)
                }
                if (!autoScrolling) break
                val pageIdx = pagerState.currentPage
                val curPages = latestPages
                if (pageIdx >= curPages.size) {
                    autoScrollReachedEnd = true
                    autoScrolling = false
                    break
                }
                val file = curPages.getOrNull(pageIdx)?.file
                val profile = if (latestSmart && file != null) {
                    val key = SmartScrollAnalyzer.tileKey(file, -1)
                    SmartScrollAnalyzer.getCached(key) ?: SmartScrollAnalyzer.analyzeIfNeeded(key) {
                        TileCache.get("paged:${file.absolutePath}") ?: withContext(Dispatchers.Default) {
                            runCatching {
                                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                android.graphics.BitmapFactory.decodeFile(file.path, opts)
                                val maxDim = maxOf(opts.outWidth, opts.outHeight)
                                val sample = if (maxDim > 2048) (maxDim / 1024).coerceAtLeast(2) else 1
                                android.graphics.BitmapFactory.decodeFile(
                                    file.path,
                                    android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
                                )
                            }.getOrNull()
                        }
                    }
                } else {
                    null
                }
                var elapsedMs = 0L
                while (autoScrolling && pagerState.currentPage == pageIdx) {
                    if (autoScrollPaused || autoScrollHeld || gazeAwayState || chromeVisible || showSmartScrollSheet) {
                        if (autoScrollHeld) {
                            autoScrollZone = ScrollPaceZone.Hold
                        } else if (gazeAwayState) {
                            autoScrollZone = ScrollPaceZone.Away
                        }
                        delay(60L)
                        continue
                    }
                    val cfg = latestSmartConfig
                    val words = profile?.totalWords(cfg.discountSfx) ?: 0f
                    autoScrollZone = if (!latestSmart) {
                        ScrollPaceZone.Fixed
                    } else {
                        profile?.let {
                            when {
                                words >= 10f -> ScrollPaceZone.Read
                                words >= 1.5f -> ScrollPaceZone.Light
                                else -> ScrollPaceZone.Art
                            }
                        }
                    }
                    val dwellMs = if (latestSmart && profile != null) {
                        SmartScrollMath.pagedDwellMs(words, latestSpeed, cfg)
                    } else {
                        (4_200L / latestSpeed.coerceAtLeast(0.4f)).toLong().coerceIn(1_200L, 10_000L)
                    }
                    if (elapsedMs >= dwellMs) break
                    delay(100L)
                    elapsedMs += 100L
                }
                if (autoScrolling && pagerState.currentPage == pageIdx &&
                    !autoScrollPaused && !autoScrollHeld && !gazeAwayState && !chromeVisible && !showSmartScrollSheet
                ) {
                    try {
                        pagerState.animateScrollToPage(pageIdx + 1)
                    } catch (_: CancellationException) {
                        currentCoroutineContext().ensureActive()
                        delay(80L)
                    }
                }
            }
        } else {
            var smoothedMult = 1.0f
            var cachedTargetMult = 1.0f
            var cachedZone: ScrollPaceZone? = null
            var lastEvalNanos = 0L
            var lastZoneUpdateMs = 0L
            var prevSmart = latestSmart
            var prevConfig = latestSmartConfig

            while (autoScrolling) {
                // Read MutableState directly (not rememberUpdatedState) so pause/hold/gaze/user-scroll changes are seen immediately,
                // and wait for any active user drag/fling to finish before acquiring MutatorMutex.
                if (autoScrollPaused || autoScrollHeld || gazeAwayState || chromeVisible || showSmartScrollSheet || listState.isScrollInProgress) {
                    if (autoScrollHeld && autoScrollZone != ScrollPaceZone.Hold) {
                        autoScrollZone = ScrollPaceZone.Hold
                    } else if (!autoScrollHeld && gazeAwayState && autoScrollZone != ScrollPaceZone.Away) {
                        autoScrollZone = ScrollPaceZone.Away
                    }
                    delay(48L)
                    continue
                }
                try {
                    // Single continuous scroll session keeps isScrollInProgress=true (no per-frame mutex flicker)
                    // while subPixelOffset drives GPU translationY for buttery native 90/120/144Hz sub-pixel motion.
                    listState.scroll(MutatePriority.Default) {
                        var prevFrameNanos = 0L
                        while (autoScrolling && !autoScrollPaused && !autoScrollHeld && !gazeAwayState && !chromeVisible && !showSmartScrollSheet) {
                            val nowNanos = withFrameNanos { it }
                            val dtSec = if (prevFrameNanos == 0L) {
                                0f
                            } else {
                                ((nowNanos - prevFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                            }
                            prevFrameNanos = nowNanos
                            if (dtSec <= 0f) continue

                            val smartNow = latestSmart
                            val cfgNow = latestSmartConfig
                            val needEval = !smartNow ||
                                smartNow != prevSmart ||
                                cfgNow != prevConfig ||
                                lastEvalNanos == 0L ||
                                (nowNanos - lastEvalNanos) >= 60_000_000L

                            if (needEval) {
                                lastEvalNanos = nowNanos
                                prevSmart = smartNow
                                prevConfig = cfgNow
                                if (!smartNow) {
                                    cachedTargetMult = 1.0f
                                    cachedZone = ScrollPaceZone.Fixed
                                } else {
                                    val info = listState.layoutInfo
                                    val vpStart = info.viewportStartOffset.toFloat()
                                    val vpH = (info.viewportEndOffset - info.viewportStartOffset).toFloat().coerceAtLeast(1f)
                                    val focusTop = vpStart + vpH * cfgNow.focusTopInset
                                    val focusBottom = vpStart + vpH * cfgNow.focusBottomFraction
                                    val curStrips = latestStrips
                                    val slices = ArrayList<FocusSlice>(4)
                                    for (item in info.visibleItemsInfo) {
                                        val strip = curStrips.getOrNull(item.index) ?: continue
                                        val file = strip.file ?: continue
                                        val itemTop = item.offset.toFloat()
                                        val itemSize = item.size.toFloat().coerceAtLeast(1f)
                                        val overlapTop = maxOf(focusTop, itemTop)
                                        val overlapBottom = minOf(focusBottom, itemTop + itemSize)
                                        if (overlapBottom <= overlapTop) continue
                                        val profile = SmartScrollAnalyzer.getCached(
                                            SmartScrollAnalyzer.tileKey(file, strip.tile.top),
                                        ) ?: continue
                                        slices += FocusSlice(
                                            profile = profile,
                                            startFrac = (overlapTop - itemTop) / itemSize,
                                            endFrac = (overlapBottom - itemTop) / itemSize,
                                            overlapPx = overlapBottom - overlapTop,
                                        )
                                    }
                                    val pace = SmartScrollMath.evaluateFocusWindow(slices, focusBottom - focusTop, cfgNow)
                                    cachedTargetMult = pace?.multiplier ?: 1.0f
                                    cachedZone = pace?.zone
                                }
                            }

                            val effectiveTarget = if (cfgNow.eyeHeightPacingEnabled && cfgNow.gazePauseEnabled) {
                                (cachedTargetMult * eyePaceMultiplier).coerceIn(0.15f, 4.5f)
                            } else {
                                cachedTargetMult
                            }
                            smoothedMult = if (smartNow || (cfgNow.eyeHeightPacingEnabled && cfgNow.gazePauseEnabled)) {
                                SmartScrollMath.smoothMultiplier(smoothedMult, effectiveTarget, dtSec, cfgNow.transition)
                            } else {
                                1.0f
                            }

                            val nowMs = nowNanos / 1_000_000L
                            if (nowMs - lastZoneUpdateMs >= 180L) {
                                lastZoneUpdateMs = nowMs
                                if (autoScrollZone != cachedZone) autoScrollZone = cachedZone
                            }

                            val exactPx = latestBasePxPerSec * latestSpeed * smoothedMult * dtSec
                            val total = subPixelOffset + exactPx
                            val wholePx = kotlin.math.floor(total.toDouble()).toInt()
                            if (wholePx > 0) {
                                val consumed = scrollBy(wholePx.toFloat())
                                if (consumed < wholePx - 0.5f && !listState.canScrollForward) {
                                    subPixelOffset = 0f
                                    autoScrollReachedEnd = true
                                    autoScrolling = false
                                    break
                                }
                                subPixelOffset = (total - wholePx).coerceIn(0f, 0.999f)
                            } else if (!listState.canScrollForward) {
                                subPixelOffset = 0f
                                autoScrollReachedEnd = true
                                autoScrolling = false
                                break
                            } else {
                                subPixelOffset = total.coerceIn(0f, 0.999f)
                            }
                        }
                    }
                } catch (_: CancellationException) {
                    currentCoroutineContext().ensureActive()
                    subPixelOffset = 0f
                    // Always yield when interrupted by a user drag/fling so we never spin against MutatorMutex.
                    delay(80L)
                }
            }
            subPixelOffset = 0f
        }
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

    LaunchedEffect(viewModel.unlockNotice) {
        val msg = viewModel.unlockNotice ?: return@LaunchedEffect
        reportToast = msg
        viewModel.consumeUnlockNotice()
    }

    // Re-check chapter access automatically if user signs in while viewing a locked chapter.
    LaunchedEffect(accountSession?.userId) {
        if (viewModel.locked && accountSession != null) {
            viewModel.load(bypassCache = true)
        }
    }

    // Trigger automatic daily token claim naturally after the user opens and reads a chapter
    // (runs after markChapterRead / POST /api/views/chapter registers real reading activity).
    LaunchedEffect(viewModel.loading, viewModel.locked, viewModel.chapterId) {
        if (!viewModel.loading && !viewModel.locked && viewModel.error == null && viewModel.chapterId > 0L) {
            delay(4_000)
            val result = app.asura.reader.data.work.DailyTokenClaimer.claimIfEligible(
                context = context,
                trigger = app.asura.reader.data.work.DailyTokenTrigger.CHAPTER_READ,
                notifyIfClaimed = false,
            )
            if (result?.justClaimed == true) {
                reportToast = "Daily token claimed! (+1 · ${result.balance}/5 tokens)"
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

    // Persist scroll position + chapter read percentage + preload next chapter past 70%.
    // Bucketed at 384px while scrolling (3x fewer DB writes) + guaranteed final flush on exit.
    LaunchedEffect(strips, stripStarts, restored, isPagedMode) {
        if (!restored) return@LaunchedEffect
        if (isPagedMode) {
            snapshotFlow { pagerState.currentPage }
                .distinctUntilChanged()
                .collect { pageIdx ->
                    val pct = if (pages.isEmpty()) 0 else ((pageIdx + 1) * 100 / pages.size).coerceIn(0, 100)
                    val approxPx = stripStarts.getOrElse(
                        strips.indexOfFirst { it.pageIndex == pageIdx }.coerceAtLeast(0),
                    ) { 0 }
                    viewModel.saveProgress(approxPx, pct)
                    if (pct >= 70) viewModel.maybePreloadNext()
                }
        } else {
            snapshotFlow {
                val index = listState.firstVisibleItemIndex
                stripStarts.getOrElse(index) { totalHeightPx } + listState.firstVisibleItemScrollOffset
            }
                .distinctUntilChanged { a, b -> (a / 384) == (b / 384) }
                .collect { px ->
                    if (totalHeightPx <= screenHeightPx) return@collect
                    val pct = ((px.toFloat() / maxScrollPx) * 100f).toInt().coerceIn(0, 100)
                    viewModel.saveProgress((px / 128) * 128, pct)
                    if (pct >= 70) {
                        viewModel.maybePreloadNext()
                    }
                }
        }
    }

    // Flush exact final reading position and run auto-delete for finished downloads only on exit
    DisposableEffect(number, restored) {
        onDispose {
            if (!restored) {
                viewModel.onReaderExit(null, null)
            } else if (latestIsPagedMode) {
                val pIdx = pagerState.currentPage
                val curPages = latestPages
                val pct = if (curPages.isEmpty()) null else ((pIdx + 1) * 100 / curPages.size).coerceIn(0, 100)
                val approxPx = latestStripStarts.getOrElse(
                    latestStrips.indexOfFirst { it.pageIndex == pIdx }.coerceAtLeast(0),
                ) { 0 }
                viewModel.onReaderExit(if (pct != null) approxPx else null, pct)
            } else if (latestTotalHeightPx > screenHeightPx) {
                val px = currentScrollPixelOffset()
                val curMax = (latestTotalHeightPx - screenHeightPx).coerceAtLeast(1)
                val pct = ((px.toFloat() / curMax) * 100f).toInt().coerceIn(0, 100)
                viewModel.onReaderExit(px, pct)
            } else {
                viewModel.onReaderExit(null, null)
            }
        }
    }

    // Proactive lookahead tile pre-decoding: warms the next 3 tiles (and 1 behind) into TileCache
    // before they enter the viewport so fast webtoon scrolling has zero blank flash frames.
    LaunchedEffect(strips, contentWidthPx, isPagedMode) {
        if (isPagedMode || strips.isEmpty()) return@LaunchedEffect
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { anchor ->
                val range = (anchor - 1).coerceAtLeast(0)..(anchor + 4).coerceAtMost(strips.lastIndex)
                withContext(Dispatchers.Default) {
                    for (i in range) {
                        val s = strips[i]
                        val f = s.file ?: continue
                        val sample = Tiles.sampleFor(s.pageWidth, contentWidthPx)
                        val key = "${f.absolutePath}:${s.tile.top}:$sample"
                        if (TileCache.get(key) == null) {
                            val decoded = Tiles.decode(f, s.tile, sample)
                            if (decoded != null) TileCache.put(key, decoded)
                        }
                    }
                }
            }
    }

    // Immediately auto-hide reader overlay (and pause auto-scroll) on any user scroll in the manga panel
    // (ignores programmatic scrolls such as the bottom progress scrubber or restore).
    val autoHideOnScroll = remember(number) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 0.5f) {
                    if (chromeVisible) chromeVisible = false
                    if (autoScrolling && !autoScrollPaused) autoScrollPaused = true
                    subPixelOffset = 0f
                }
                return Offset.Zero
            }
        }
    }

    fun scrollToPixel(px: Int) {
        if (isPagedMode) {
            if (pages.isEmpty()) return
            val targetPage = ((px.toFloat() / maxScrollPx) * pages.size).toInt().coerceIn(0, pages.lastIndex)
            scope.launch { pagerState.scrollToPage(targetPage) }
            return
        }
        if (strips.isEmpty() || stripStarts.size != strips.size) return
        val clamped = px.coerceIn(0, totalHeightPx)
        val target = stripStarts.indexOfLast { it <= clamped }.coerceAtLeast(0)
        val delta = (clamped - stripStarts[target]).coerceAtLeast(0)
        subPixelOffset = 0f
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

            viewModel.locked -> {
                val todayUtc = app.asura.reader.data.work.DailyTokenPolicy.utcDayKey()
                val canClaimDaily = accountSession != null &&
                    !accountSession!!.hasPremium &&
                    accountSession!!.emailVerified &&
                    appSettings.lastTokenClaimUtcDay != todayUtc
                LockedChapterScreen(
                    seriesTitle = viewModel.seriesTitle,
                    seriesCover = viewModel.seriesCover,
                    chapterNumber = number,
                    chapterTitle = viewModel.chapterTitle,
                    unlockTimeIso = viewModel.unlockTime,
                    signedIn = accountSession != null,
                    tokenBalance = viewModel.tokenBalance,
                    loadingBalance = viewModel.loadingBalance,
                    unlocking = viewModel.unlocking,
                    claimingDailyToken = viewModel.claimingDailyToken,
                    canClaimDailyToken = canClaimDaily,
                    unlockError = viewModel.unlockError,
                    previousChapter = viewModel.previous,
                    onUnlockWithTokens = viewModel::unlockWithTokens,
                    onClaimDailyToken = { viewModel.claimDailyToken(context) },
                    onRefreshBalance = viewModel::refreshTokenBalance,
                    onRetryAccess = { viewModel.load(bypassCache = true) },
                    onSignIn = onOpenLogin,
                    onPrevChapter = { viewModel.previous?.let { navigateToChapter(it.number) } },
                    onBack = ::exitReader,
                )
            }

            viewModel.error != null -> ReaderError(
                message = viewModel.error ?: "",
                onBack = ::exitReader,
                onRetry = viewModel::load,
            )

            else -> {
                val widthFraction = settings.width.fraction
                val pageGap = settings.pageGapDp.dp

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                sleepDriftReleaseWakeLock = false
                                stillnessMonitor.noteMotion()
                                if (latestSmartConfig.sleepDriftEnabled) {
                                    sleepDriftEvaluator.onUserActivity(currentScrollPixelOffset())
                                }
                                try {
                                    if (autoScrolling && !autoScrollPaused && !chromeVisible &&
                                        !showSmartScrollSheet && latestSmartConfig.holdToPause
                                    ) {
                                        autoScrollHeld = true
                                    }
                                    do {
                                        val event = awaitPointerEvent(PointerEventPass.Initial)
                                    } while (event.changes.any { it.pressed })
                                } finally {
                                    autoScrollHeld = false
                                }
                            }
                        },
                ) {
                if (isPagedMode) {
                    PagedReaderContent(
                        pages = pages,
                        pagerState = pagerState,
                        reverseLayout = settings.readingMode == ReadingMode.PagedRtl,
                        cropMargins = settings.cropMargins,
                        zoomScale = zoomScale,
                        zoomOffsetX = zoomOffsetX,
                        onToggleChrome = { chromeVisible = !chromeVisible },
                        onStepPage = { delta ->
                            scope.launch {
                                chromeVisible = false
                                val target = (pagerState.currentPage + delta).coerceIn(0, pages.size)
                                pagerState.animateScrollToPage(target)
                            }
                        },
                        onDoubleTapZoom = { tapX ->
                            if (zoomScale > 1.05f) {
                                zoomScale = 1f
                                zoomOffsetX = 0f
                            } else {
                                zoomScale = 2.2f
                                val maxPan = screenWidthPx * (zoomScale - 1f) / 2f
                                zoomOffsetX = ((screenWidthPx / 2f - tapX) * (zoomScale - 1f)).coerceIn(-maxPan, maxPan)
                            }
                        },
                        onLongPressPage = { idx, file -> panelMenuTarget = idx to file },
                        onRetryPage = { viewModel.retryPage(it) },
                        suppressLongPress = { autoScrolling && !autoScrollPaused && latestSmartConfig.holdToPause },
                        endOfChapterSlot = {
                            EndOfChapterFooter(
                                seriesTitle = viewModel.seriesTitle,
                                currentNumber = number,
                                previous = viewModel.previous,
                                next = viewModel.next,
                                recommended = viewModel.recommended,
                                hasComments = viewModel.chapterId > 0L,
                                autoAdvanceEnabled = settings.autoNextChapter && !autoNextCancelled,
                                onCancelAutoAdvance = {
                                    autoNextCancelled = true
                                    autoScrollReachedEnd = false
                                    ReaderAutoScrollSession.clear()
                                },
                                onPrev = { viewModel.previous?.let { navigateToChapter(it.number) } },
                                onNext = { viewModel.next?.let { navigateToChapter(it.number) } },
                                onSeries = ::exitReader,
                                onOpenComments = { showCommentsSheet = true },
                                onOpenRecommended = onOpenSeries,
                            )
                        },
                    )
                } else {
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
                                    onLongPress = {
                                        if (autoScrolling && !autoScrollPaused && latestSmartConfig.holdToPause) return@detectTapGestures
                                        val visIdx = listState.firstVisibleItemIndex.coerceIn(0, strips.lastIndex.coerceAtLeast(0))
                                        val strip = strips.getOrNull(visIdx)
                                        val file = strip?.file
                                        if (strip != null && file != null) {
                                            panelMenuTarget = strip.pageIndex to file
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
                        val cropScale = if (settings.cropMargins) 1.05f else 1f
                        LazyColumn(
                            state = listState,
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxSize()
                                .preferredFrameRate(
                                    if (highRefreshRateActive) FrameRateCategory.High else FrameRateCategory.Default,
                                )
                                .nestedScroll(autoHideOnScroll)
                                .graphicsLayer {
                                    scaleX = zoomScale * cropScale
                                    scaleY = zoomScale
                                    translationX = zoomOffsetX
                                    translationY = -subPixelOffset * zoomScale
                                },
                        ) {
                            itemsIndexed(
                                items = strips,
                                key = { _, s -> "${s.pageIndex}-${s.tile.top}" },
                            ) { _, strip ->
                                val sample = remember(strip.pageWidth, contentWidthPx) {
                                    Tiles.sampleFor(strip.pageWidth, contentWidthPx)
                                }
                                val aspect = if (strip.pageWidth > 0 && strip.tile.height > 0) {
                                    strip.pageWidth.toFloat() / strip.tile.height
                                } else {
                                    0.65f
                                }
                                StripImage(
                                    strip = strip,
                                    sample = sample,
                                    onRetry = { viewModel.retryPage(strip.pageIndex) },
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
                                    hasComments = viewModel.chapterId > 0L,
                                    autoAdvanceEnabled = settings.autoNextChapter && !autoNextCancelled,
                                    onCancelAutoAdvance = {
                                        autoNextCancelled = true
                                        autoScrollReachedEnd = false
                                        ReaderAutoScrollSession.clear()
                                    },
                                    onPrev = { viewModel.previous?.let { navigateToChapter(it.number) } },
                                    onNext = { viewModel.next?.let { navigateToChapter(it.number) } },
                                    onSeries = ::exitReader,
                                    onOpenComments = { showCommentsSheet = true },
                                    onOpenRecommended = onOpenSeries,
                                )
                            }
                        }
                    }
                }
                }

                // Modular Panel Ambilight OLED edge glow (strictly non-interactive)
                PanelAmbilightOverlay(
                    targetArgb = ambientArgb,
                    intensity = settings.panelAmbilight,
                )

                // Warm/Sepia/Night color filter overlay + Night dimmer scrim (strictly non-interactive)
                ReaderColorFilterOverlay(settings.colorFilter)
                if (settings.dimmer > 0.01f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = settings.dimmer)),
                    )
                }

                // Non-interactive Focus Zone border guide lines (while Smart Scroll guide is enabled or tuning borders)
                if (!isPagedMode &&
                    ((autoScrolling && settings.smartAutoScroll && settings.smartScroll.showFocusGuide) || showSmartScrollSheet)
                ) {
                    FocusZoneGuideOverlay(
                        topInset = settings.smartScroll.focusTopInset,
                        bottomInset = settings.smartScroll.focusBottomInset,
                    )
                }

                // Subtle persistent thin reading progress bar + chapter read % pill when chrome is hidden
                if (settings.showProgressBar && !chromeVisible) {
                    LinearProgressIndicator(
                        progress = { scrollFractionState.value },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .align(Alignment.BottomCenter),
                        color = AsuraPurple,
                        trackColor = Color.White.copy(alpha = 0.12f),
                    )
                }
                if (settings.showPercentBadge && !chromeVisible && !autoScrolling) {
                    ReaderPercentBadge(
                        readPercentState = readPercentState,
                        isPagedMode = isPagedMode,
                        currentPageProvider = { pagerState.currentPage },
                        totalPages = pages.size,
                        chapterNumber = number,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 10.dp, bottom = 10.dp),
                    )
                }

                // Layer 2 contextual micro-tip #1: first-time Reader hint (auto-dismisses or 1-tap dismiss)
                val showReaderIntroTip = pages.isNotEmpty() &&
                    !appSettings.seenReaderIntroTip &&
                    !autoScrolling &&
                    !chromeVisible &&
                    sleepDriftRewindPx == null
                LaunchedEffect(showReaderIntroTip) {
                    if (showReaderIntroTip) {
                        kotlinx.coroutines.delay(9_500L)
                        Graph.appPrefs.update { it.copy(seenReaderIntroTip = true) }
                    }
                }
                LaunchedEffect(autoScrolling) {
                    if (autoScrolling && !appSettings.seenReaderIntroTip) {
                        Graph.appPrefs.update { it.copy(seenReaderIntroTip = true) }
                    }
                }
                AnimatedVisibility(
                    visible = showReaderIntroTip,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(start = 16.dp, end = 16.dp, bottom = 44.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(AsuraSurface.copy(alpha = 0.95f))
                            .border(1.dp, AsuraPurple.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .clickable {
                                Graph.appPrefs.update { it.copy(seenReaderIntroTip = true) }
                                chromeVisible = true
                            }
                            .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = AsuraGold,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Tip: Tap center → Auto-Scroll for text-aware & eye-paced reading · Hold to pause",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        IconButton(
                            onClick = { Graph.appPrefs.update { it.copy(seenReaderIntroTip = true) } },
                            modifier = Modifier.size(24.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss tip",
                                tint = AsuraTextSubtle,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                // Floating Auto-Scroll controls pill (+ one-time Tune micro-tip on first Auto-Scroll)
                val showAutoScrollTuneTip = autoScrolling && !chromeVisible && !appSettings.seenAutoScrollTuneTip
                AnimatedVisibility(
                    visible = autoScrolling && !chromeVisible,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 16.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (showAutoScrollTuneTip) {
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = 18.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(AsuraSurface.copy(alpha = 0.95f))
                                    .border(1.dp, AsuraGold.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                                    .clickable {
                                        Graph.appPrefs.update { it.copy(seenAutoScrollTuneTip = true) }
                                        showSmartScrollSheet = true
                                    }
                                    .padding(start = 10.dp, end = 4.dp, top = 5.dp, bottom = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = AsuraGold,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = "Tap Tune for Focus Zone, Gaze Pause & Eye-Height Pacing",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                                IconButton(
                                    onClick = { Graph.appPrefs.update { it.copy(seenAutoScrollTuneTip = true) } },
                                    modifier = Modifier.size(22.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Dismiss tune tip",
                                        tint = AsuraTextSubtle,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                        }
                        AutoScrollControlsBar(
                            paused = autoScrollPaused,
                            speed = settings.autoScrollSpeed,
                            smart = settings.smartAutoScroll,
                            held = autoScrollHeld,
                            paceZone = autoScrollZone,
                            gazeStatus = gazeStatus,
                            highlightTune = showAutoScrollTuneTip,
                            onTogglePause = { autoScrollPaused = !autoScrollPaused },
                            onToggleSmart = {
                                viewModel.updateSettings { it.copy(smartAutoScroll = !it.smartAutoScroll) }
                            },
                            onOpenSmartSettings = {
                                if (!appSettings.seenAutoScrollTuneTip) {
                                    Graph.appPrefs.update { it.copy(seenAutoScrollTuneTip = true) }
                                }
                                showSmartScrollSheet = true
                            },
                            onChangeSpeed = { sp -> viewModel.updateSettings { it.copy(autoScrollSpeed = sp) } },
                            onStop = {
                                autoScrolling = false
                                autoScrollReachedEnd = false
                                ReaderAutoScrollSession.clear()
                                autoScrollPaused = false
                                autoScrollHeld = false
                                autoScrollZone = null
                                subPixelOffset = 0f
                            },
                        )
                    }
                }

                // Sleep-Drift Protection rewind banner (shown if you dozed off while reading)
                AnimatedVisibility(
                    visible = sleepDriftRewindPx != null && !chromeVisible,
                    enter = fadeIn() + slideInVertically { it },
                    exit = fadeOut() + slideOutVertically { it },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 20.dp),
                ) {
                    SleepDriftBanner(
                        onRewind = {
                            val targetPx = sleepDriftRewindPx ?: 0
                            sleepDriftRewindPx = null
                            sleepDriftReleaseWakeLock = false
                            sleepDriftStore.clear()
                            if (!isPagedMode) scrollToPixel(targetPx)
                        },
                        onDismiss = {
                            sleepDriftRewindPx = null
                            sleepDriftReleaseWakeLock = false
                            sleepDriftStore.clear()
                        },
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

                // Top & Bottom Website-Matched Chrome Overlays
                Box(modifier = Modifier.fillMaxSize()) {
                    val overlayBg = Color(0xFF18181B).copy(alpha = 0.96f)
                    val overlayButtonBg = Color(0xFF26252F)

                    AnimatedVisibility(
                        visible = chromeVisible,
                        enter = fadeIn() + slideInVertically { -it },
                        exit = fadeOut() + slideOutVertically { -it },
                        modifier = Modifier.align(Alignment.TopCenter),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(overlayBg)
                                .statusBarsPadding(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                // Website Home / Back rounded-square button
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(overlayButtonBg)
                                        .clickable(onClick = ::exitReader),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Home,
                                        contentDescription = "Back to series",
                                        tint = Color.White,
                                        modifier = Modifier.size(21.dp),
                                    )
                                }

                                // Series cover thumbnail + stacked Series Title / Chapter label
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showChapterPicker = true }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                ) {
                                    if (viewModel.seriesCover.isNotBlank()) {
                                        Cover(
                                            url = viewModel.seriesCover,
                                            contentDescription = viewModel.seriesTitle,
                                            modifier = Modifier
                                                .size(width = 34.dp, height = 46.dp)
                                                .clip(RoundedCornerShape(6.dp)),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = viewModel.seriesTitle,
                                            fontSize = 12.sp,
                                            color = AsuraTextSubtle,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = buildString {
                                                    append(number.chapterLabel())
                                                    viewModel.chapterTitle?.takeIf { it.isNotBlank() }?.let {
                                                        append(" — ").append(it)
                                                    }
                                                },
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (viewModel.offline) {
                                                Text(
                                                    text = "OFFLINE",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = AsuraAccent,
                                                    modifier = Modifier
                                                        .background(AsuraPurple.copy(alpha = 0.25f), RoundedCornerShape(4.dp))
                                                        .padding(horizontal = 5.dp, vertical = 1.dp),
                                                )
                                            }
                                            if (appSettings.incognitoMode) {
                                                Icon(
                                                    imageVector = Icons.Default.VisibilityOff,
                                                    contentDescription = "Incognito active",
                                                    tint = AsuraHiatus,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }

                                // Website Warning / Report Issue button
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(overlayButtonBg)
                                        .clickable { showReportDialog = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = "Report chapter issue",
                                        tint = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.size(20.dp),
                                    )
                                }

                                // Website Comments pill button with live comment count
                                if (viewModel.chapterId > 0L) {
                                    Row(
                                        modifier = Modifier
                                            .height(40.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(overlayButtonBg)
                                            .clickable { showCommentsSheet = true }
                                            .padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.ChatBubbleOutline,
                                            contentDescription = "Chapter comments",
                                            tint = Color.White,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        viewModel.commentCount?.let { total ->
                                            Text(
                                                text = total.toString(),
                                                color = AsuraTextMuted,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }

                                // Reader Settings trigger
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(overlayButtonBg)
                                        .clickable { showSettingsSheet = true },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = "Reader settings",
                                        tint = Color.White,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }
                            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                        }
                    }

                    // Website-matched purple circular Return-to-Top FAB (auto-hides with reader overlay)
                    AnimatedVisibility(
                        visible = chromeVisible,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .navigationBarsPadding()
                            .padding(end = 16.dp, bottom = 108.dp),
                    ) {
                        SmallFloatingActionButton(
                            onClick = { scrollToPixel(0) },
                            containerColor = AsuraPurple,
                            contentColor = Color.White,
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.KeyboardArrowUp,
                                contentDescription = "Return to top",
                                modifier = Modifier.size(26.dp),
                            )
                        }
                    }

                    // Transient report feedback toast
                    AnimatedVisibility(
                        visible = reportToast != null,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 112.dp),
                    ) {
                        Text(
                            text = reportToast.orEmpty(),
                            color = Color.White,
                            fontSize = 13.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(AsuraSurface.copy(alpha = 0.95f))
                                .border(1.dp, AsuraPurple.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    // Website-matched Bottom Overlay Bar (< Prev | ≡ Chapter X ⌄ | Next >)
                    AnimatedVisibility(
                        visible = chromeVisible,
                        enter = fadeIn() + slideInVertically { it },
                        exit = fadeOut() + slideOutVertically { it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(overlayBg)
                                .navigationBarsPadding(),
                        ) {
                            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
                            // Compact interactive scrub bar + Auto-Scroll quick button
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 10.dp, end = 12.dp, top = 4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(if (autoScrolling) AsuraPurple else overlayButtonBg)
                                        .clickable {
                                            autoScrolling = !autoScrolling
                                            autoScrollReachedEnd = false
                                            if (!autoScrolling) ReaderAutoScrollSession.clear()
                                            autoScrollPaused = false
                                            autoScrollHeld = false
                                            if (autoScrolling) chromeVisible = false
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PlayArrow,
                                        contentDescription = "Toggle auto-scroll",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Slider(
                                    value = scrollFractionState.value,
                                    onValueChange = { frac ->
                                        scrollToPixel((frac * maxScrollPx).toInt())
                                    },
                                    modifier = Modifier.weight(1f).height(24.dp),
                                    colors = SliderDefaults.colors(
                                        thumbColor = AsuraPurple,
                                        activeTrackColor = AsuraPurple,
                                        inactiveTrackColor = AsuraOutline,
                                    ),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "${readPercentState.value}% read",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AsuraAccent,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.End,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val previous = viewModel.previous
                                val hasPrev = previous != null
                                Row(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (hasPrev) AsuraPurple else AsuraPurple.copy(alpha = 0.32f))
                                        .clickable(enabled = hasPrev) { previous?.let { navigateToChapter(it.number) } }
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.NavigateBefore,
                                        contentDescription = null,
                                        tint = if (hasPrev) Color.White else Color.White.copy(alpha = 0.5f),
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = "Prev",
                                        color = if (hasPrev) Color.White else Color.White.copy(alpha = 0.5f),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                    )
                                }

                                // Center Chapter Dropdown Pill: ≡ Chapter 128 ⌄
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(overlayButtonBg)
                                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                                        .clickable { showChapterPicker = true }
                                        .padding(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Menu,
                                        contentDescription = null,
                                        tint = AsuraTextMuted,
                                        modifier = Modifier.size(17.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = number.chapterLabel(),
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = "Choose chapter",
                                        tint = AsuraTextMuted,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }

                                val next = viewModel.next
                                val canGoNext = next != null
                                Row(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (canGoNext) AsuraPurple else AsuraPurple.copy(alpha = 0.32f))
                                        .clickable(enabled = canGoNext) { if (canGoNext) navigateToChapter(next.number) }
                                        .padding(horizontal = 14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    if (next?.isPremium == true) {
                                        Icon(
                                            imageVector = Icons.Default.Lock,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                    Text(
                                        text = "Next",
                                        color = if (canGoNext) Color.White else Color.White.copy(alpha = 0.5f),
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                                        contentDescription = null,
                                        tint = if (canGoNext) Color.White else Color.White.copy(alpha = 0.5f),
                                        modifier = Modifier.size(18.dp),
                                    )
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
                if (ch.number != number) {
                    navigateToChapter(ch.number)
                }
            },
        )
    }

    if (showSettingsSheet) {
        ReaderSettingsSheet(
            settings = settings,
            autoScrolling = autoScrolling,
            onToggleAutoScroll = {
                autoScrolling = !autoScrolling
                autoScrollReachedEnd = false
                if (!autoScrolling) ReaderAutoScrollSession.clear()
                autoScrollPaused = false
                autoScrollHeld = false
                if (!autoScrolling) subPixelOffset = 0f
                if (autoScrolling) {
                    showSettingsSheet = false
                    chromeVisible = false
                }
            },
            onOpenSmartSettings = {
                showSettingsSheet = false
                showSmartScrollSheet = true
            },
            onUpdate = viewModel::updateSettings,
            onDismiss = { showSettingsSheet = false },
        )
    }

    if (showSmartScrollSheet) {
        SmartScrollSettingsSheet(
            config = settings.smartScroll,
            gazeStatus = gazeStatus,
            onUpdate = { transform ->
                viewModel.updateSettings { cur -> cur.copy(smartScroll = transform(cur.smartScroll).coerced()) }
            },
            onDismiss = { showSmartScrollSheet = false },
        )
    }

    panelMenuTarget?.let { (pageIdx, file) ->
        PanelActionSheet(
            pageIndex = pageIdx,
            onSave = {
                scope.launch {
                    val res = savePanelToGallery(context, file, viewModel.seriesTitle, number, pageIdx)
                    reportToast = res.getOrElse { it.message ?: "Could not save panel." }
                }
            },
            onShare = {
                sharePanelFile(context, file, viewModel.seriesTitle, number, pageIdx)
                    .onFailure { reportToast = it.message ?: "Could not share panel." }
            },
            onReload = { viewModel.retryPage(pageIdx) },
            onDismiss = { panelMenuTarget = null },
        )
    }

    if (showCommentsSheet && viewModel.chapterId > 0L) {
        CommentsBottomSheet(
            title = "Ch. ${number.chapterKey()} Comments",
            target = CommentTarget.Chapter(viewModel.chapterId),
            onSignIn = onOpenLogin,
            onOpenProfile = onOpenProfile,
            onDismiss = { showCommentsSheet = false },
        )
    }

    if (showReportDialog) {
        ReportChapterDialog(
            chapterLabel = number.chapterLabel(),
            onDismiss = { showReportDialog = false },
            onSubmit = { category, details ->
                showReportDialog = false
                scope.launch {
                    runCatching {
                        app.asura.reader.data.Graph.repo.submitChapterReport(
                            seriesId = seriesId,
                            chapterNumber = number,
                            category = category,
                            details = details,
                        )
                    }.onSuccess {
                        reportToast = "Report submitted. Thank you!"
                    }.onFailure { err ->
                        reportToast = err.message ?: "Sign in to submit chapter reports."
                    }
                }
            },
        )
    }
}

@Composable
private fun ReportChapterDialog(
    chapterLabel: String,
    onDismiss: () -> Unit,
    onSubmit: (category: String, details: String) -> Unit,
) {
    val categories = listOf(
        "missing_pages" to "Missing or cut-off pages",
        "broken_images" to "Broken or blurry images",
        "wrong_chapter" to "Wrong chapter / out of order",
        "translation" to "Translation or typesetting issue",
        "other" to "Other issue",
    )
    var selected by remember { mutableStateOf(categories.first().first) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AsuraSurface,
        title = { Text("Report $chapterLabel", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                categories.forEach { (id, label) ->
                    val active = selected == id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) AsuraPurple.copy(alpha = 0.22f) else AsuraSurfaceHigh)
                            .border(1.dp, if (active) AsuraPurple else AsuraOutline, RoundedCornerShape(8.dp))
                            .clickable { selected = id }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else AsuraTextMuted,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("Optional details…", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    shape = RoundedCornerShape(8.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selected, note) },
                colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
            ) {
                Text("Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun EndOfChapterFooter(
    seriesTitle: String,
    currentNumber: Double,
    previous: ChapterRow?,
    next: ChapterRow?,
    recommended: List<SeriesSummary>,
    hasComments: Boolean,
    autoAdvanceEnabled: Boolean = false,
    onCancelAutoAdvance: () -> Unit = {},
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeries: () -> Unit,
    onOpenComments: () -> Unit,
    onOpenRecommended: (String) -> Unit,
) {
    var countdownSecs by remember(currentNumber, autoAdvanceEnabled) { mutableStateOf<Int?>(null) }
    LaunchedEffect(currentNumber, autoAdvanceEnabled, next?.number) {
        if (!autoAdvanceEnabled || next == null || next.isPremium) {
            countdownSecs = null
            return@LaunchedEffect
        }
        for (sec in 3 downTo 1) {
            countdownSecs = sec
            delay(1_000)
        }
        countdownSecs = null
        onNext()
    }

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
                    val label = if (countdownSecs != null) {
                        "Auto-advancing to ${next.number.chapterLabel()} (${countdownSecs}s)…"
                    } else {
                        "Next: ${next.number.chapterLabel()}"
                    }
                    Text(
                        text = label,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                    )
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = null)
                }
                if (countdownSecs != null) {
                    TextButton(onClick = onCancelAutoAdvance) {
                        Text("Cancel auto-advance", fontSize = 12.sp, color = AsuraTextSubtle)
                    }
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
                        .clickable(onClick = onNext)
                        .padding(14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp),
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
                        Text(
                            text = "Tap to unlock with 5 tokens",
                            color = AsuraAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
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

        if (hasComments) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenComments,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Comment, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Chapter Comments")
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
                            .clickable { onSelect(chapter) }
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
                        if (chapter.readPercent in 1..99) {
                            Text(
                                text = "${chapter.readPercent}%",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AsuraAccent,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .background(AsuraPurple.copy(alpha = 0.2f), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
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

@Composable
private fun ReaderPercentBadge(
    readPercentState: State<Int>,
    isPagedMode: Boolean,
    currentPageProvider: () -> Int,
    totalPages: Int,
    chapterNumber: Double,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var batteryPercent by remember { mutableIntStateOf(-1) }
    var isCharging by remember { mutableStateOf(false) }
    var timeText by remember {
        mutableStateOf(DateFormat.getTimeFormat(context).format(java.util.Date()))
    }

    DisposableEffect(context) {
        val batteryFilter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent == null) return
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                if (level >= 0) {
                    batteryPercent = (level * 100f / scale).toInt().coerceIn(0, 100)
                }
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
            }
        }
        val sticky = ContextCompat.registerReceiver(
            context,
            batteryReceiver,
            batteryFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        if (sticky != null) batteryReceiver.onReceive(context, sticky)

        val timeFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                timeText = DateFormat.getTimeFormat(context).format(java.util.Date())
            }
        }
        ContextCompat.registerReceiver(
            context,
            timeReceiver,
            timeFilter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        timeText = DateFormat.getTimeFormat(context).format(java.util.Date())

        onDispose {
            runCatching { context.unregisterReceiver(batteryReceiver) }
            runCatching { context.unregisterReceiver(timeReceiver) }
        }
    }

    val pct = readPercentState.value
    val hudLabel = if (isPagedMode && totalPages > 0) {
        "${(currentPageProvider() + 1).coerceAtMost(totalPages)}/$totalPages · $pct%"
    } else {
        "Ch. ${chapterNumber.chapterKey()} · $pct%"
    }
    val subtleColor = Color.White.copy(alpha = 0.86f)
    val dimColor = Color.White.copy(alpha = 0.45f)
    val batteryColor = when {
        isCharging -> Color(0xFF86EFAC)
        batteryPercent in 0..15 -> Color(0xFFFCA5A5)
        else -> subtleColor
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.56f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = hudLabel,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = subtleColor,
        )
        Text(
            text = "·",
            fontSize = 11.sp,
            color = dimColor,
        )
        Text(
            text = timeText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = subtleColor,
        )
        if (batteryPercent >= 0) {
            Text(
                text = "·",
                fontSize = 11.sp,
                color = dimColor,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = when {
                        isCharging -> Icons.Default.BatteryChargingFull
                        batteryPercent <= 15 -> Icons.Default.BatteryAlert
                        else -> Icons.Default.BatteryStd
                    },
                    contentDescription = null,
                    tint = batteryColor,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = "$batteryPercent%",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = batteryColor,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    settings: ReaderSettings,
    autoScrolling: Boolean,
    onToggleAutoScroll: () -> Unit,
    onOpenSmartSettings: () -> Unit,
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Reader Settings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Reading Mode", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                AsuraSegmentedTabs(
                    options = ReadingMode.entries.map { it to it.label },
                    selected = settings.readingMode,
                    onSelect = { m -> onUpdate { it.copy(readingMode = m) } },
                )
            }

            if (settings.readingMode == ReadingMode.Vertical) {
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
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Color Filter", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                AsuraSegmentedTabs(
                    options = ColorFilterMode.entries.map { it to it.label },
                    selected = settings.colorFilter,
                    onSelect = { f -> onUpdate { it.copy(colorFilter = f) } },
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Panel Ambilight", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                AsuraSegmentedTabs(
                    options = AmbilightIntensity.entries.map { it to it.label },
                    selected = settings.panelAmbilight,
                    onSelect = { a -> onUpdate { it.copy(panelAmbilight = a) } },
                )
                if (settings.panelAmbilight != AmbilightIntensity.Off) {
                    Text(
                        text = "Subtle edge glow synced to the dominant color of the current panel.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraTextSubtle,
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Reader Brightness", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (settings.brightness < 0f) "System" else "${(settings.brightness * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = AsuraAccent,
                        )
                        if (settings.brightness >= 0f) {
                            Text(
                                text = "Reset",
                                fontSize = 11.sp,
                                color = AsuraTextSubtle,
                                modifier = Modifier.clickable { onUpdate { it.copy(brightness = -1f) } },
                            )
                        }
                    }
                }
                Slider(
                    value = if (settings.brightness < 0f) 0.5f else settings.brightness,
                    onValueChange = { b -> onUpdate { it.copy(brightness = b) } },
                    valueRange = 0.05f..1f,
                    colors = SliderDefaults.colors(thumbColor = AsuraPurple, activeTrackColor = AsuraPurple),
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

            Column {
                Text("Auto-Scroll Mode", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                Spacer(Modifier.height(6.dp))
                AsuraSegmentedTabs(
                    options = listOf(true to "Smart (Text)", false to "Constant"),
                    selected = settings.smartAutoScroll,
                    onSelect = { s -> onUpdate { it.copy(smartAutoScroll = s) } },
                )
                if (settings.smartAutoScroll) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Slows down on dialogue, glides past art & blank gaps. Hold screen to pause.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraTextSubtle,
                    )
                }
                Spacer(Modifier.height(8.dp))
                val sc = settings.smartScroll
                val activePct = ((1f - sc.focusTopInset - sc.focusBottomInset) * 100f).toInt().coerceIn(20, 100)
                val gazeLabel = if (sc.gazePauseEnabled) sc.gazeEngine.label else "Gaze OFF"
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AsuraSurfaceHigh)
                        .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                        .clickable(onClick = onOpenSmartSettings)
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                        Text(
                            text = "Smart Scroll, Focus Zone & Gaze",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                        Text(
                            text = "Zone $activePct% · $gazeLabel · Skip ${formatMultiplier(sc.skipMultiplier)} · Read ${formatMultiplier(sc.readMultiplier)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AsuraAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.NavigateNext,
                        contentDescription = "Customize Smart Scroll states",
                        tint = AsuraTextMuted,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Auto-Scroll Speed", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                    Text(
                        text = String.format(java.util.Locale.US, "%.2gx", settings.autoScrollSpeed),
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraAccent,
                    )
                }
                Slider(
                    value = settings.autoScrollSpeed,
                    onValueChange = { s -> onUpdate { it.copy(autoScrollSpeed = s) } },
                    valueRange = 0.4f..3.0f,
                    colors = SliderDefaults.colors(thumbColor = AsuraPurple, activeTrackColor = AsuraPurple),
                )
                Button(
                    onClick = onToggleAutoScroll,
                    modifier = Modifier.fillMaxWidth().height(38.dp),
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (autoScrolling) AsuraSurfaceHigh else AsuraPurple,
                    ),
                ) {
                    Text(if (autoScrolling) "Stop Auto-Scroll" else "Start Auto-Scroll", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            HorizontalDivider(color = AsuraOutline)

            SettingSwitchRow(
                title = "Auto-advance next chapter",
                subtitle = "Automatically open next chapter after 3s at chapter end",
                checked = settings.autoNextChapter,
                onCheckedChange = { v -> onUpdate { it.copy(autoNextChapter = v) } },
            )
            SettingSwitchRow(
                title = "Preload next chapter panels",
                subtitle = "Warm first 5 panels of next chapter past 70%",
                checked = settings.preloadNextChapter,
                onCheckedChange = { v -> onUpdate { it.copy(preloadNextChapter = v) } },
            )
            SettingSwitchRow(
                title = "Crop side margins",
                subtitle = "Slightly trim thin white side borders on panels",
                checked = settings.cropMargins,
                onCheckedChange = { v -> onUpdate { it.copy(cropMargins = v) } },
            )
            SettingSwitchRow(
                title = "Show chapter % badge",
                subtitle = "Subtle corner pill displaying read percentage",
                checked = settings.showPercentBadge,
                onCheckedChange = { v -> onUpdate { it.copy(showPercentBadge = v) } },
            )
            SettingSwitchRow(
                title = "Show reading progress bar",
                subtitle = "Thin bar along the bottom edge while reading",
                checked = settings.showProgressBar,
                onCheckedChange = { v -> onUpdate { it.copy(showProgressBar = v) } },
            )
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
        val w = page.width.takeIf { it > 0 } ?: 800
        val h = page.height.takeIf { it > 0 } ?: 1280
        val file = page.file
        if (file == null) {
            add(
                Strip(
                    pageIndex = index,
                    isPageEnd = true,
                    file = null,
                    pageWidth = w,
                    tile = Tile(index = 0, top = 0, height = h.coerceAtMost(1600)),
                    failed = page.failed,
                ),
            )
            return@forEachIndexed
        }
        val tiles = Tiles.split(h)
        tiles.forEachIndexed { tileIdx, tile ->
            add(
                Strip(
                    pageIndex = index,
                    isPageEnd = tileIdx == tiles.lastIndex,
                    file = file,
                    pageWidth = w,
                    tile = tile,
                    failed = false,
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
private fun StripImage(
    strip: Strip,
    sample: Int,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    val file = strip.file
    if (file == null) {
        Box(
            modifier = modifier
                .background(Color(0xFF110F17))
                .let { if (strip.failed) it.clickable(onClick = onRetry) else it },
            contentAlignment = Alignment.Center,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (strip.failed) {
                    Text(
                        text = "Page ${strip.pageIndex + 1} failed to load",
                        fontSize = 13.sp,
                        color = AsuraTextMuted,
                    )
                    Text(
                        text = "Tap to retry",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AsuraAccent,
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = AsuraPurple.copy(alpha = 0.75f),
                    )
                    Text(
                        text = "Loading panel ${strip.pageIndex + 1}…",
                        fontSize = 11.sp,
                        color = AsuraTextSubtle,
                    )
                }
            }
        }
        return
    }

    val key = "${file.absolutePath}:${strip.tile.top}:$sample"
    val bitmap by produceState(initialValue = TileCache.get(key), key1 = key) {
        if (value == null) {
            val decoded = withContext(Dispatchers.Default) {
                Tiles.decode(file, strip.tile, sample)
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
