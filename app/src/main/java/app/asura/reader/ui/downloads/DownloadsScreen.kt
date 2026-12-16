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
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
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
    val hasFailed = active.any { it.state == ChapterState.FAILED }

    ScreenScaffold(
        title = "Downloads",
        purpleHeader = true,
        showLogo = true,
        actions = {
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
            }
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

                    if (active.isNotEmpty()) {
                        item(key = "active-title") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "In progress (${active.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AsuraTextMuted,
                                    modifier = Modifier.weight(1f),
                                )
                                if (hasFailed) {
                                    TextButton(onClick = viewModel::retryAllFailed) {
                                        Text("Retry failed", fontSize = 12.sp, color = AsuraAccent)
                                    }
                                }
                                TextButton(onClick = viewModel::cancelAll) {
                                    Text("Cancel all", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        items(active, key = { "active-${it.seriesId}-${it.number}" }) { item ->
                            ActiveRow(
                                item = item,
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
private fun ActiveRow(item: ActiveDownload, onCancel: () -> Unit, onRetry: () -> Unit) {
    val failed = item.state == ChapterState.FAILED
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            when (item.state) {
                ChapterState.QUEUED -> CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.dp,
                    color = AsuraTextSubtle,
                )
                ChapterState.FAILED -> Icon(
                    Icons.Default.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
                else -> {
                    val fraction = if (item.pageCount > 0) {
                        (item.progress.toFloat() / item.pageCount).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    CircularProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 3.dp,
                        color = AsuraPurple,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.seriesTitle,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(item.number.chapterLabel())
                    when (item.state) {
                        ChapterState.QUEUED -> append(" · queued")
                        ChapterState.FAILED -> append(" · failed")
                        else -> if (item.pageCount > 0) {
                            append(" · ").append(item.progress).append("/").append(item.pageCount)
                        }
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = if (failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    AsuraTextSubtle
                },
            )
            if (item.state == ChapterState.DOWNLOADING && item.pageCount > 0) {
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (item.progress.toFloat() / item.pageCount).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(2.dp)),
                    color = AsuraPurple,
                )
            }
        }

        if (failed) {
            IconButton(onClick = onRetry) {
                Icon(Icons.Default.Refresh, contentDescription = "Retry download")
            }
        }
        IconButton(onClick = onCancel) {
            Icon(Icons.Default.Close, contentDescription = "Cancel download")
        }
    }
    HorizontalDivider(color = AsuraOutline.copy(alpha = 0.5f))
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
