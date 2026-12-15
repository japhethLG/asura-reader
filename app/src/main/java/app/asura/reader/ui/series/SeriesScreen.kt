package app.asura.reader.ui.series

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.ErrorState
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.Tag
import app.asura.reader.ui.common.appViewModel
import app.asura.reader.util.formatDate
import app.asura.reader.util.formatRating
import app.asura.reader.util.stripHtml

@Composable
fun SeriesScreen(
    routeId: Long,
    slug: String?,
    onBack: () -> Unit,
    onRead: (Long, Double) -> Unit,
) {
    val viewModel: SeriesViewModel = appViewModel(key = "series-$routeId-$slug") {
        SeriesViewModel(routeId, slug)
    }
    val series = viewModel.series
    val chapters = viewModel.chapters
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel.notice) {
        val message = viewModel.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearNotice()
    }

    ScreenScaffold(
        title = series?.title ?: "Series",
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        },
        actions = {
            IconButton(onClick = viewModel::refresh, enabled = !viewModel.busy) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh series")
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when {
                series == null && viewModel.loading -> LoadingState()
                series == null -> ErrorState(
                    message = viewModel.error ?: "Series not found.",
                    onRetry = viewModel::retry,
                )
                else -> SeriesBody(
                    series = series,
                    chapters = chapters,
                    continueChapter = viewModel.continueChapter,
                    onRead = {
                        val target = viewModel.continueChapter ?: return@SeriesBody
                        onRead(series.id, target)
                    },
                    onToggleFollow = viewModel::toggleFollow,
                    onDownloadAll = viewModel::downloadAll,
                    onDeleteDownloads = viewModel::deleteAllDownloads,
                    onChapterClick = { chapter -> onRead(series.id, chapter.number) },
                    onDownload = viewModel::download,
                    onRemove = viewModel::removeDownload,
                    onCancel = viewModel::cancelDownload,
                )
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun SeriesBody(
    series: SeriesRow,
    chapters: List<ChapterRow>,
    continueChapter: Double?,
    onRead: () -> Unit,
    onToggleFollow: () -> Unit,
    onDownloadAll: () -> Unit,
    onDeleteDownloads: () -> Unit,
    onChapterClick: (ChapterRow) -> Unit,
    onDownload: (List<Double>) -> Unit,
    onRemove: (Double) -> Unit,
    onCancel: (Double) -> Unit,
) {
    val downloadedCount = chapters.count { it.downloaded }

    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item(key = "header") {
            SeriesHeader(
                series = series,
                chapterCount = chapters.size,
                downloadedCount = downloadedCount,
                continueChapter = continueChapter,
                onRead = onRead,
                onToggleFollow = onToggleFollow,
                onDownloadAll = onDownloadAll,
                onDeleteDownloads = onDeleteDownloads,
            )
        }

        item(key = "chapters-title") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Chapters",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${chapters.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(chapters, key = { "${it.seriesId}-${it.number}" }) { chapter ->
            ChapterRowItem(
                chapter = chapter,
                onClick = { onChapterClick(chapter) },
                onDownload = { onDownload(listOf(chapter.number)) },
                onRemove = { onRemove(chapter.number) },
                onCancel = { onCancel(chapter.number) },
            )
        }

        item(key = "footer") { Spacer(Modifier.height(28.dp)) }
    }
}

@Composable
private fun SeriesHeader(
    series: SeriesRow,
    chapterCount: Int,
    downloadedCount: Int,
    continueChapter: Double?,
    onRead: () -> Unit,
    onToggleFollow: () -> Unit,
    onDownloadAll: () -> Unit,
    onDeleteDownloads: () -> Unit,
) {
    var descriptionExpanded by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val description = remember(series.description) { stripHtml(series.description) }

    Column(modifier = Modifier.padding(16.dp)) {
        Row {
            Cover(
                url = series.cover,
                modifier = Modifier
                    .width(112.dp)
                    .aspectRatio(2f / 3f)
                    .clip(RoundedCornerShape(8.dp)),
                contentDescription = series.title,
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = series.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))

                val meta = listOfNotNull(
                    series.status.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() },
                    series.type.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() },
                    if (series.rating > 0.0) "★ ${formatRating(series.rating)}" else null,
                ).joinToString(" · ")
                if (meta.isNotBlank()) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (series.author.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = series.author,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (series.genres.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        series.genres.take(6).forEach { genre -> Tag(genre) }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRead,
                modifier = Modifier.weight(1f),
                enabled = continueChapter != null,
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (continueChapter != null) {
                        "Read ${continueChapter.chapterLabel()}"
                    } else {
                        "No chapters"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            OutlinedButton(onClick = onToggleFollow, modifier = Modifier.weight(1f)) {
                Text(if (series.followed) "Following" else "Follow")
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = onDownloadAll, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Download all", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }

            Text(
                text = if (downloadedCount > 0) "$downloadedCount downloaded" else "$chapterCount chapters",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "More actions")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text("Delete all downloads") },
                        onClick = {
                            menuOpen = false
                            onDeleteDownloads()
                        },
                    )
                }
            }
        }

        if (description.isNotBlank()) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (descriptionExpanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(onClick = { descriptionExpanded = !descriptionExpanded }) {
                Text(if (descriptionExpanded) "Show less" else "Show more")
            }
        }
    }
}

@Composable
private fun ChapterRowItem(
    chapter: ChapterRow,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    val date = formatDate(chapter.publishedAt)
    val subtitle = when (chapter.state) {
        ChapterState.DOWNLOADING -> "Downloading ${chapter.progress} / ${chapter.pageCount}"
        ChapterState.QUEUED -> "Queued"
        ChapterState.DOWNLOADED -> listOfNotNull("Downloaded", date.takeIf { it.isNotBlank() }).joinToString(" · ")
        ChapterState.FAILED -> "Download failed — tap to retry"
        else -> date
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chapter.number.chapterLabel(),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                )
                if (chapter.isPremium) {
                    Spacer(Modifier.width(6.dp))
                    Tag("Early access")
                }
            }
            if (!chapter.title.isNullOrBlank()) {
                Text(
                    text = chapter.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        ChapterControl(
            chapter = chapter,
            onDownload = onDownload,
            onRemove = onRemove,
            onCancel = onCancel,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun ChapterControl(
    chapter: ChapterRow,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
) {
    when (chapter.state) {
        ChapterState.NONE -> IconButton(onClick = onDownload) {
            Icon(Icons.Default.Download, contentDescription = "Download chapter")
        }

        ChapterState.QUEUED -> IconButton(onClick = onCancel) {
            Icon(
                Icons.Default.Schedule,
                contentDescription = "Queued — tap to cancel",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        ChapterState.DOWNLOADING -> {
            val fraction = if (chapter.pageCount > 0) {
                (chapter.progress.toFloat() / chapter.pageCount).coerceIn(0f, 1f)
            } else {
                0f
            }
            Box(
                modifier = Modifier.size(40.dp).clickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 3.dp,
                )
                Text(
                    text = "${(fraction * 100).toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }

        ChapterState.DOWNLOADED -> IconButton(onClick = onRemove) {
            Icon(
                Icons.Default.DeleteOutline,
                contentDescription = "Delete download",
                tint = MaterialTheme.colorScheme.primary,
            )
        }

        else -> IconButton(onClick = onDownload) {
            Icon(
                Icons.Default.Refresh,
                contentDescription = "Retry download",
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}
