package app.asura.reader.ui.downloads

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
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.local.ActiveDownload
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.local.DownloadedSeries
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.EmptyState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.appViewModel

@Composable
fun DownloadsScreen(onOpenSeries: (Long) -> Unit, onBrowse: () -> Unit) {
    val viewModel: DownloadsViewModel = appViewModel { DownloadsViewModel() }
    val active by viewModel.active.collectAsStateWithLifecycle()
    val series by viewModel.series.collectAsStateWithLifecycle()

    ScreenScaffold(title = "Downloads") { padding ->
        if (active.isEmpty() && series.isEmpty()) {
            EmptyState(
                title = "No downloads yet",
                message = "Open a series and tap the download icon beside a chapter — it will be readable without a connection.",
                modifier = Modifier.padding(padding),
            ) {
                androidx.compose.material3.Button(onClick = onBrowse) { Text("Browse series") }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (active.isNotEmpty()) {
                    item(key = "active-title") { SectionTitle("In progress") }
                    items(active, key = { "active-${it.seriesId}-${it.number}" }) { item ->
                        ActiveRow(
                            item = item,
                            onCancel = { viewModel.cancel(item) },
                            onRetry = { viewModel.retry(item) },
                        )
                    }
                }

                if (series.isNotEmpty()) {
                    item(key = "done-title") { SectionTitle("Available offline") }
                    items(series, key = { "done-${it.seriesId}" }) { item ->
                        DownloadedRow(item = item, onClick = { onOpenSeries(item.seriesId) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp),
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.seriesTitle,
                style = MaterialTheme.typography.bodyMedium,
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
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (item.state == ChapterState.DOWNLOADING && item.pageCount > 0) {
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (item.progress.toFloat() / item.pageCount).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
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
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun DownloadedRow(item: DownloadedSeries, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(
            url = item.cover,
            modifier = Modifier
                .size(width = 44.dp, height = 62.dp)
                .clip(RoundedCornerShape(6.dp)),
            contentDescription = item.title,
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.chapters} chapters · ${item.pages} pages",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Default.DownloadDone,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
    }
}
