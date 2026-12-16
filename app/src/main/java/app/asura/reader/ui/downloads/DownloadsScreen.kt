package app.asura.reader.ui.downloads

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.local.ActiveDownload
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.local.DownloadedSeries
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.EmptyState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.appViewModel
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.util.formatBytes

@Composable
fun DownloadsScreen(
    onOpenSeries: (Long) -> Unit,
    onBrowse: () -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val viewModel: DownloadsViewModel = appViewModel { DownloadsViewModel() }
    val active by viewModel.active.collectAsStateWithLifecycle()
    val series by viewModel.series.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel.notice) {
        val message = viewModel.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearNotice()
    }

    val totalDownloadBytes = viewModel.seriesBytes.values.sum()
    val downloadingCount = active.count { it.state == ChapterState.DOWNLOADING }
    val queuedCount = active.count { it.state == ChapterState.QUEUED }
    val failedCount = active.count { it.state == ChapterState.FAILED }
    val hasFailed = failedCount > 0

    ScreenScaffold(
        title = "Downloads",
        purpleHeader = true,
        showLogo = true,
        actions = {
            app.asura.reader.ui.account.AccountHeaderButton(onClick = onOpenSettings)
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (active.isEmpty() && series.isEmpty() && viewModel.cacheBytes == 0L) {
                EmptyState(
                    title = "No downloads yet",
                    message = "Open a series and download individual chapters or batches — they'll stay readable offline.",
                ) {
                    Button(onClick = onBrowse) { Text("Browse comics") }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    // Storage summary card
                    item(key = "storage-card") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AsuraSurface)
                                .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Offline Storage",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Downloads: ${formatBytes(totalDownloadBytes)} · Reader cache: ${formatBytes(viewModel.cacheBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AsuraTextSubtle,
                                )
                            }
                            if (viewModel.cacheBytes > 0L) {
                                TextButton(onClick = viewModel::clearOnlineCache) {
                                    Icon(
                                        Icons.Default.DeleteSweep,
                                        contentDescription = null,
                                        tint = AsuraAccent,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear cache", fontSize = 12.sp, color = AsuraAccent)
                                }
                            }
                        }
                    }

                    // Dedicated Downloading section (always visible when active, compact idle status otherwise)
                    item(key = "active-section-header") {
                        DownloadingHeaderCard(
                            active = active,
                            downloadingCount = downloadingCount,
                            queuedCount = queuedCount,
                            failedCount = failedCount,
                            hasFailed = hasFailed,
                            onRetryAllFailed = viewModel::retryAllFailed,
                            onCancelAll = viewModel::cancelAll,
                        )
                    }
                    if (active.isNotEmpty()) {
                        items(active, key = { "active-${it.seriesId}-${it.number}" }) { item ->
                            ActiveRow(
                                item = item,
                                onOpenSeries = { onOpenSeries(item.seriesId) },
                                onCancel = { viewModel.cancel(item) },
                                onRetry = { viewModel.retry(item) },
                            )
                        }
                    }

                    if (series.isNotEmpty()) {
                        item(key = "done-title") { SectionTitle("Available offline (${series.size})") }
                        items(series, key = { "done-${it.seriesId}" }) { item ->
                            DownloadedRow(
                                item = item,
                                sizeBytes = viewModel.seriesBytes[item.seriesId] ?: 0L,
                                onClick = { onOpenSeries(item.seriesId) },
                            )
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = AsuraTextMuted,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp),
    )
}

@Composable
private fun DownloadingHeaderCard(
    active: List<ActiveDownload>,
    downloadingCount: Int,
    queuedCount: Int,
    failedCount: Int,
    hasFailed: Boolean,
    onRetryAllFailed: () -> Unit,
    onCancelAll: () -> Unit,
) {
    val isBusy = downloadingCount > 0 || queuedCount > 0
    val statusText = when {
        active.isEmpty() -> "No active downloads"
        else -> buildList {
            if (downloadingCount > 0) add("$downloadingCount downloading")
            if (queuedCount > 0) add("$queuedCount queued")
            if (failedCount > 0) add("$failedCount failed")
        }.joinToString(" · ")
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isBusy) AsuraPurple.copy(alpha = 0.14f) else AsuraSurface)
            .border(
                1.dp,
                if (isBusy) AsuraPurple.copy(alpha = 0.55f) else AsuraOutline,
                RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isBusy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = AsuraPurple,
                )
            } else {
                Icon(
                    imageVector = Icons.Default.Download,
                    contentDescription = null,
                    tint = AsuraTextSubtle,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (active.isEmpty()) "Downloading" else "Downloading (${active.size})",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isBusy) AsuraAccent else AsuraTextSubtle,
                )
            }
            if (hasFailed) {
                TextButton(
                    onClick = onRetryAllFailed,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Retry", fontSize = 12.sp, color = AsuraAccent)
                }
            }
            if (active.isNotEmpty()) {
                TextButton(
                    onClick = onCancelAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Cancel all", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            }
        }
        if (isBusy) {
            val activeItems = active.filter { it.state == ChapterState.DOWNLOADING }
            val knownTotal = activeItems.sumOf { it.pageCount }
            val knownDone = activeItems.sumOf { it.progress }
            Spacer(Modifier.height(8.dp))
            if (knownTotal > 0) {
                LinearProgressIndicator(
                    progress = { (knownDone.toFloat() / knownTotal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = AsuraPurple,
                    trackColor = AsuraOutline,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                    color = AsuraPurple,
                    trackColor = AsuraOutline,
                )
            }
        }
    }
}

@Composable
private fun ActiveRow(
    item: ActiveDownload,
    onOpenSeries: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
) {
    val failed = item.state == ChapterState.FAILED
    val downloading = item.state == ChapterState.DOWNLOADING
    val queued = item.state == ChapterState.QUEUED
    val hasPages = item.pageCount > 0
    val fraction = if (hasPages) (item.progress.toFloat() / item.pageCount).coerceIn(0f, 1f) else 0f

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AsuraSurface)
            .border(
                1.dp,
                if (downloading) AsuraPurple.copy(alpha = 0.45f) else AsuraOutline.copy(alpha = 0.7f),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onOpenSeries)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            when {
                queued -> Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(AsuraSurfaceHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Default.Schedule,
                        contentDescription = "Queued",
                        tint = AsuraTextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
                failed -> Icon(
                    Icons.Default.Refresh,
                    contentDescription = "Failed",
                    tint = MaterialTheme.colorScheme.error,
                )
                !hasPages -> CircularProgressIndicator(
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.5.dp,
                    color = AsuraPurple,
                )
                else -> {
                    CircularProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 3.dp,
                        color = AsuraPurple,
                        trackColor = AsuraOutline,
                    )
                    Text(
                        text = "${(fraction * 100).toInt()}",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.seriesTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(item.number.chapterLabel())
                    when {
                        queued -> append(" · Queued")
                        failed -> append(" · Failed — tap retry")
                        hasPages -> append(" · Downloading ${item.progress}/${item.pageCount} pages")
                        else -> append(" · Fetching pages…")
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = when {
                    failed -> MaterialTheme.colorScheme.error
                    downloading -> AsuraAccent
                    else -> AsuraTextSubtle
                },
            )
            if (downloading) {
                Spacer(Modifier.height(5.dp))
                if (hasPages) {
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                        color = AsuraPurple,
                        trackColor = AsuraOutline,
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                        color = AsuraPurple,
                        trackColor = AsuraOutline,
                    )
                }
            }
        }

        if (failed) {
            IconButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = "Retry download", tint = AsuraAccent)
            }
        }
        IconButton(onClick = onCancel) {
            Icon(Icons.Default.Close, contentDescription = "Cancel download", tint = AsuraTextMuted)
        }
    }
}

@Composable
private fun DownloadedRow(item: DownloadedSeries, sizeBytes: Long, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(
            url = item.cover,
            modifier = Modifier
                .size(width = 46.dp, height = 64.dp)
                .clip(RoundedCornerShape(6.dp)),
            contentDescription = item.title,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            val meta = buildString {
                append("${item.chapters} ch. · ${item.pages} pages")
                if (sizeBytes > 0L) append(" · ").append(formatBytes(sizeBytes))
            }
            Text(
                text = meta,
                style = MaterialTheme.typography.labelSmall,
                color = AsuraTextSubtle,
            )
        }
        Icon(
            Icons.Default.DownloadDone,
            contentDescription = null,
            tint = AsuraPurple,
        )
    }
}
