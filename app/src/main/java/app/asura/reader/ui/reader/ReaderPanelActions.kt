package app.asura.reader.ui.reader

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import app.asura.reader.BuildConfig
import app.asura.reader.data.local.ColorFilterMode
import app.asura.reader.data.reader.GazeAttentionStatus
import app.asura.reader.data.reader.ScrollPaceZone
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraHiatus
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Saves a manga panel file to the user's Gallery (Pictures/AsuraReader). */
suspend fun savePanelToGallery(
    context: Context,
    source: File,
    seriesTitle: String,
    chapterNumber: Double,
    pageIndex: Int,
): Result<String> = withContext(Dispatchers.IO) {
    runCatching {
        val safeTitle = seriesTitle.replace(Regex("[^A-Za-z0-9_-]+"), "_").take(32).ifBlank { "Asura" }
        val ext = source.extension.ifBlank { "webp" }.lowercase(Locale.US)
        val mime = when (ext) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            else -> "image/webp"
        }
        val displayName = "${safeTitle}_ch${chapterNumber.chapterKey()}_p${pageIndex + 1}.$ext"
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AsuraReader")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("Could not create MediaStore entry")
        resolver.openOutputStream(uri)?.use { out ->
            source.inputStream().use { it.copyTo(out) }
        } ?: error("Could not open output stream")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        "Saved to Pictures/AsuraReader/$displayName"
    }
}

/** Shares a manga panel file via Android share sheet using FileProvider. */
fun sharePanelFile(context: Context, source: File, seriesTitle: String, chapterNumber: Double, pageIndex: Int): Result<Unit> =
    runCatching {
        val sharedDir = File(context.cacheDir, "shared_panels").also { it.mkdirs() }
        val ext = source.extension.ifBlank { "webp" }
        val copy = File(sharedDir, "panel_${System.currentTimeMillis()}.$ext")
        source.copyTo(copy, overwrite = true)
        val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.updates", copy)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "$seriesTitle — Chapter ${chapterNumber.chapterKey()} (Panel ${pageIndex + 1})")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share panel"))
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanelActionSheet(
    pageIndex: Int,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onReload: () -> Unit,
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
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Panel ${pageIndex + 1}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            PanelActionRow(
                icon = Icons.Default.Download,
                label = "Save panel to Gallery",
                subtitle = "Saves to Pictures/AsuraReader",
                onClick = { onDismiss(); onSave() },
            )
            HorizontalDivider(color = AsuraOutline.copy(alpha = 0.45f))
            PanelActionRow(
                icon = Icons.Default.Share,
                label = "Share panel",
                subtitle = "Send image to another app",
                onClick = { onDismiss(); onShare() },
            )
            HorizontalDivider(color = AsuraOutline.copy(alpha = 0.45f))
            PanelActionRow(
                icon = Icons.Default.Refresh,
                label = "Reload panel",
                subtitle = "Re-fetch this page image",
                onClick = { onDismiss(); onReload() },
            )
        }
    }
}

@Composable
private fun PanelActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(AsuraPurple.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = AsuraAccent, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(subtitle, fontSize = 11.5.sp, color = AsuraTextSubtle)
        }
    }
}

/** Floating compact controls pill shown while Auto-Scroll is active. */
@Composable
fun AutoScrollControlsBar(
    paused: Boolean,
    speed: Float,
    smart: Boolean = true,
    held: Boolean = false,
    paceZone: ScrollPaceZone? = null,
    gazeStatus: GazeAttentionStatus = GazeAttentionStatus.Off,
    highlightTune: Boolean = false,
    onTogglePause: () -> Unit,
    onToggleSmart: () -> Unit = {},
    onOpenSmartSettings: (() -> Unit)? = null,
    onChangeSpeed: (Float) -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val gazeAway = gazeStatus == GazeAttentionStatus.Away
    val gazeNotice: Pair<String, Color>? = when (gazeStatus) {
        GazeAttentionStatus.DarkFallback -> "Gaze fallback · Dark room" to AsuraGold
        GazeAttentionStatus.LowBattery -> "Gaze off · Low battery" to AsuraHiatus
        GazeAttentionStatus.Unavailable -> "Gaze · Camera unavailable" to AsuraHiatus
        else -> null
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        if (gazeNotice != null) {
            val (noticeText, noticeColor) = gazeNotice
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(AsuraSurface.copy(alpha = 0.92f))
                    .border(1.dp, noticeColor.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.VisibilityOff,
                    contentDescription = null,
                    tint = noticeColor,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = noticeText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = noticeColor,
                    maxLines = 1,
                )
            }
        }
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .background(AsuraSurface.copy(alpha = 0.94f))
                .border(
                    1.dp,
                    if (gazeAway) AsuraGold.copy(alpha = 0.75f) else AsuraPurple.copy(alpha = 0.65f),
                    RoundedCornerShape(24.dp),
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onTogglePause, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (paused) Icons.Default.PlayArrow else Icons.Default.Pause,
                    contentDescription = if (paused) "Resume auto-scroll" else "Pause auto-scroll",
                    tint = AsuraAccent,
                    modifier = Modifier.size(19.dp),
                )
            }
            val modeShape = RoundedCornerShape(14.dp)
            if (smart || gazeAway) {
                val label = when {
                    held -> ScrollPaceZone.Hold.label
                    gazeAway -> ScrollPaceZone.Away.label
                    paused -> if (smart) "Smart" else "Fixed"
                    paceZone != null -> paceZone.label
                    else -> if (smart) "Smart" else "Fixed"
                }
                val tint = when {
                    held || gazeAway -> AsuraGold
                    paceZone == ScrollPaceZone.Read -> AsuraGold
                    paceZone == ScrollPaceZone.Skip || paceZone == ScrollPaceZone.Light -> AsuraAccent
                    else -> Color.White.copy(alpha = 0.85f)
                }
                Row(
                    modifier = Modifier
                        .height(26.dp)
                        .clip(modeShape)
                        .background(if (gazeAway) AsuraGold.copy(alpha = 0.16f) else AsuraPurple.copy(alpha = 0.24f))
                        .border(1.dp, if (gazeAway) AsuraGold.copy(alpha = 0.65f) else AsuraPurple.copy(alpha = 0.6f), modeShape)
                        .clickable(onClick = onToggleSmart)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (gazeAway) Icons.Default.VisibilityOff else Icons.Default.AutoAwesome,
                        contentDescription = if (gazeAway) "Paused — looking away" else "Smart auto-scroll",
                        tint = tint,
                        modifier = Modifier.size(12.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tint,
                        maxLines = 1,
                    )
                    if (!gazeAway && gazeStatus == GazeAttentionStatus.Attentive) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = "Gaze tracking active",
                            tint = AsuraAccent.copy(alpha = 0.85f),
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .height(26.dp)
                        .clip(modeShape)
                        .background(AsuraSurfaceHigh)
                        .clickable(onClick = onToggleSmart)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Fixed",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = AsuraTextMuted,
                        maxLines = 1,
                    )
                    if (gazeStatus == GazeAttentionStatus.Attentive) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = "Gaze tracking active",
                            tint = AsuraAccent.copy(alpha = 0.85f),
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }
            }
            IconButton(
                onClick = { onChangeSpeed((speed - 0.25f).coerceAtLeast(0.4f)) },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Slower", tint = AsuraTextMuted, modifier = Modifier.size(16.dp))
            }
            Text(
                text = String.format(Locale.US, "%.2gx", speed),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            IconButton(
                onClick = { onChangeSpeed((speed + 0.25f).coerceAtMost(3.0f)) },
                modifier = Modifier.size(28.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = "Faster", tint = AsuraTextMuted, modifier = Modifier.size(16.dp))
            }
            if (onOpenSmartSettings != null) {
                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = onOpenSmartSettings,
                        modifier = Modifier
                            .size(28.dp)
                            .then(
                                if (highlightTune) {
                                    Modifier
                                        .clip(CircleShape)
                                        .background(AsuraGold.copy(alpha = 0.2f))
                                        .border(1.dp, AsuraGold.copy(alpha = 0.8f), CircleShape)
                                } else {
                                    Modifier
                                },
                            ),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Smart scroll settings",
                            tint = if (highlightTune) AsuraGold else AsuraAccent,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    if (highlightTune) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(AsuraGold),
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(AsuraSurfaceHigh)
                    .clickable(onClick = onStop),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Close, contentDescription = "Stop auto-scroll", tint = Color.White, modifier = Modifier.size(14.dp))
            }
        }
    }
}

/** Non-interactive dashed guide lines & subtle shaded margins for the Smart Scroll Focus Zone. */
@Composable
fun FocusZoneGuideOverlay(
    topInset: Float,
    bottomInset: Float,
) {
    val dash = remember { PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f) }
    val clampedTop = topInset.coerceIn(0f, 0.45f)
    val clampedBottom = bottomInset.coerceIn(0f, 0.45f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val h = size.height
        val w = size.width
        if (h <= 1f || w <= 1f) return@Canvas
        val topY = h * clampedTop
        val bottomY = h * (1f - clampedBottom)
        val veil = Color.Black.copy(alpha = 0.16f)
        val lineColor = AsuraAccent.copy(alpha = 0.72f)
        val strokePx = 1.25.dp.toPx()

        if (topY > 1f) {
            drawRect(color = veil, topLeft = Offset.Zero, size = Size(w, topY))
            drawLine(
                color = lineColor,
                start = Offset(0f, topY),
                end = Offset(w, topY),
                strokeWidth = strokePx,
                pathEffect = dash,
            )
        }
        if (bottomY < h - 1f) {
            drawRect(color = veil, topLeft = Offset(0f, bottomY), size = Size(w, h - bottomY))
            drawLine(
                color = lineColor,
                start = Offset(0f, bottomY),
                end = Offset(w, bottomY),
                strokeWidth = strokePx,
                pathEffect = dash,
            )
        }
    }
}

/** Non-interactive warm/sepia/night tint scrim overlay. */
@Composable
fun ReaderColorFilterOverlay(mode: ColorFilterMode) {
    val color = when (mode) {
        ColorFilterMode.None -> return
        ColorFilterMode.Warm -> Color(0xFFFFB74D).copy(alpha = 0.13f)
        ColorFilterMode.Sepia -> Color(0xFFD7A86E).copy(alpha = 0.22f)
        ColorFilterMode.DarkTint -> Color(0xFF0D1B2A).copy(alpha = 0.22f)
    }
    Box(modifier = Modifier.fillMaxSize().background(color))
}

/** Horizontal paged reader (LTR or RTL manga mode) with zoom, edge tap-to-turn, and long-press save/share. */
@Composable
fun PagedReaderContent(
    pages: List<ReaderPageFile>,
    pagerState: PagerState,
    reverseLayout: Boolean,
    cropMargins: Boolean,
    zoomScale: Float,
    zoomOffsetX: Float,
    onToggleChrome: () -> Unit,
    onStepPage: (Int) -> Unit,
    onDoubleTapZoom: (Float) -> Unit,
    onLongPressPage: (Int, File) -> Unit,
    onRetryPage: (Int) -> Unit,
    suppressLongPress: () -> Boolean = { false },
    endOfChapterSlot: @Composable () -> Unit,
) {
    HorizontalPager(
        state = pagerState,
        reverseLayout = reverseLayout,
        beyondViewportPageCount = 1,
        modifier = Modifier.fillMaxSize(),
    ) { index ->
        if (index == pages.size) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                endOfChapterSlot()
            }
            return@HorizontalPager
        }
        val page = pages[index]
        val file = page.file
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(index, file, reverseLayout) {
                    detectTapGestures(
                        onDoubleTap = { tap -> onDoubleTapZoom(tap.x) },
                        onLongPress = { if (file != null && !suppressLongPress()) onLongPressPage(index, file) },
                        onTap = { tap ->
                            val xRatio = tap.x / size.width.coerceAtLeast(1)
                            when {
                                xRatio < 0.25f -> onStepPage(if (reverseLayout) +1 else -1)
                                xRatio > 0.75f -> onStepPage(if (reverseLayout) -1 else +1)
                                else -> onToggleChrome()
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                page.failed -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable { onRetryPage(index) }.padding(24.dp),
                ) {
                    Text("Page ${index + 1} failed to load", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Tap to retry", color = AsuraAccent, fontSize = 12.sp)
                }

                file == null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(color = AsuraPurple, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                    Text("Loading page ${index + 1}…", color = AsuraTextSubtle, fontSize = 12.sp)
                }

                else -> {
                    val cacheKey = "paged:${file.absolutePath}"
                    var bitmap by remember(cacheKey) {
                        mutableStateOf(app.asura.reader.data.reader.TileCache.get(cacheKey))
                    }
                    LaunchedEffect(cacheKey) {
                        if (bitmap != null) return@LaunchedEffect
                        val decoded = withContext(Dispatchers.Default) {
                            runCatching {
                                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                                BitmapFactory.decodeFile(file.path, opts)
                                val maxDim = maxOf(opts.outWidth, opts.outHeight)
                                val sample = if (maxDim > 3200) (maxDim / 2048).coerceAtLeast(2) else 1
                                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                            }.getOrNull()
                        }
                        if (decoded != null) {
                            app.asura.reader.data.reader.TileCache.put(cacheKey, decoded)
                            bitmap = decoded
                        }
                    }
                    val bmp = bitmap
                    if (bmp != null) {
                        val extraScale = if (cropMargins) 1.05f else 1f
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Page ${index + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = zoomScale * extraScale
                                    scaleY = zoomScale * extraScale
                                    translationX = zoomOffsetX
                                },
                        )
                    } else {
                        CircularProgressIndicator(color = AsuraPurple, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}
