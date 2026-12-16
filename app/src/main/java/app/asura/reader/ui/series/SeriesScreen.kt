package app.asura.reader.ui.series

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.ErrorState
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.StatusBadge
import app.asura.reader.ui.common.Tag
import app.asura.reader.ui.common.TypeBadge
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
import app.asura.reader.util.formatCompactCount
import app.asura.reader.util.formatCountdown
import app.asura.reader.util.formatDate
import app.asura.reader.util.formatRating
import app.asura.reader.util.formatRelativeTime
import app.asura.reader.util.stripHtml

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesScreen(
    routeId: Long,
    slug: String?,
    onBack: () -> Unit,
    onRead: (Long, Double) -> Unit,
    onGenreClick: (String) -> Unit = {},
) {
    val viewModel: SeriesViewModel = appViewModel(key = "series-$routeId-$slug") {
        SeriesViewModel(routeId, slug)
    }
    val series = viewModel.series
    val allChapters = viewModel.chapters
    val visibleChapters = viewModel.filteredChapters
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
            if (series != null) {
                IconButton(onClick = viewModel::toggleFollow) {
                    Icon(
                        imageVector = if (series.followed) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (series.followed) "Unfollow" else "Follow",
                        tint = if (series.followed) AsuraPurple else Color.White,
                    )
                }
            }
            IconButton(onClick = viewModel::refresh, enabled = !viewModel.refreshing) {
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

                else -> PullToRefreshBox(
                    isRefreshing = viewModel.refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    SeriesBody(
                        series = series,
                        totalChapterCount = allChapters.size,
                        downloadedCount = allChapters.count { it.downloaded },
                        chapters = visibleChapters,
                        continueChapter = viewModel.continueChapter,
                        hasProgress = viewModel.hasProgress,
                        firstChapter = viewModel.firstFreeChapter,
                        latestChapter = viewModel.latestFreeChapter,
                        chapterQuery = viewModel.chapterQuery,
                        ascending = viewModel.ascending,
                        chapterFilter = viewModel.chapterFilter,
                        onQueryChange = viewModel::onChapterQueryChange,
                        onToggleSort = viewModel::toggleSortOrder,
                        onSelectFilter = viewModel::selectChapterFilter,
                        onRead = { target -> onRead(series.id, target) },
                        onToggleFollow = viewModel::toggleFollow,
                        onGenreClick = onGenreClick,
                        onDownloadAll = viewModel::downloadAll,
                        onDownloadUnread = viewModel::downloadUnread,
                        onDownloadNext = viewModel::downloadNext,
                        onDeleteDownloads = viewModel::deleteAllDownloads,
                        onDownload = viewModel::download,
                        onRemove = viewModel::removeDownload,
                        onCancel = viewModel::cancelDownload,
                        onMarkRead = viewModel::markRead,
                        onMarkReadUpTo = viewModel::markReadUpTo,
                    )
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
private fun SeriesBody(
    series: SeriesRow,
    totalChapterCount: Int,
    downloadedCount: Int,
    chapters: List<ChapterRow>,
    continueChapter: Double?,
    hasProgress: Boolean,
    firstChapter: Double?,
    latestChapter: Double?,
    chapterQuery: String,
    ascending: Boolean,
    chapterFilter: SeriesViewModel.ChapterFilter,
    onQueryChange: (String) -> Unit,
    onToggleSort: () -> Unit,
    onSelectFilter: (SeriesViewModel.ChapterFilter) -> Unit,
    onRead: (Double) -> Unit,
    onToggleFollow: () -> Unit,
    onGenreClick: (String) -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadUnread: () -> Unit,
    onDownloadNext: (Int) -> Unit,
    onDeleteDownloads: () -> Unit,
    onDownload: (List<Double>) -> Unit,
    onRemove: (Double) -> Unit,
    onCancel: (Double) -> Unit,
    onMarkRead: (Double, Boolean) -> Unit,
    onMarkReadUpTo: (Double) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
    ) {
        item(key = "header") {
            SeriesHeader(
                series = series,
                chapterCount = totalChapterCount,
                downloadedCount = downloadedCount,
                continueChapter = continueChapter,
                hasProgress = hasProgress,
                firstChapter = firstChapter,
                latestChapter = latestChapter,
                onRead = onRead,
                onToggleFollow = onToggleFollow,
                onGenreClick = onGenreClick,
                onDownloadAll = onDownloadAll,
                onDownloadUnread = onDownloadUnread,
                onDownloadNext = onDownloadNext,
                onDeleteDownloads = onDeleteDownloads,
            )
        }

        // Website-style ChapterListReact panel header
        item(key = "chapters-panel-header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                    .background(AsuraSurface)
                    .border(1.dp, AsuraOutline, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                    .padding(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Chapters",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${chapters.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AsuraAccent,
                        modifier = Modifier
                            .background(AsuraPurple.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = onToggleSort,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapVert,
                            contentDescription = null,
                            tint = AsuraAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (ascending) "Oldest first" else "Newest first",
                            fontSize = 12.sp,
                            color = AsuraAccent,
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))

                OutlinedTextField(
                    value = chapterQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search chapter number or title…", fontSize = 13.sp, color = AsuraTextSubtle) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AsuraTextSubtle, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (chapterQuery.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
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

                Spacer(Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SeriesViewModel.ChapterFilter.entries.forEach { option ->
                        val selected = chapterFilter == option
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectFilter(option) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AsuraPurple,
                                selectedLabelColor = Color.White,
                                containerColor = AsuraSurfaceHigh,
                                labelColor = AsuraTextMuted,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = AsuraOutline,
                            ),
                            label = {
                                val text = when (option) {
                                    SeriesViewModel.ChapterFilter.Downloaded ->
                                        if (downloadedCount > 0) "Downloaded ($downloadedCount)" else option.label
                                    else -> option.label
                                }
                                Text(text, fontSize = 12.sp)
                            },
                        )
                    }
                }
            }
        }

        if (chapters.isEmpty()) {
            item(key = "chapters-empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .background(AsuraSurface)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (chapterQuery.isNotBlank() || chapterFilter != SeriesViewModel.ChapterFilter.All) {
                            "No chapters match this filter."
                        } else {
                            "No chapters available yet."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = AsuraTextSubtle,
                    )
                }
            }
        } else {
            items(chapters, key = { "${it.seriesId}-${it.number}" }) { chapter ->
                ChapterRowItem(
                    chapter = chapter,
                    isCurrent = continueChapter == chapter.number && hasProgress,
                    onClick = { onRead(chapter.number) },
                    onDownload = { onDownload(listOf(chapter.number)) },
                    onRemove = { onRemove(chapter.number) },
                    onCancel = { onCancel(chapter.number) },
                    onMarkRead = { read -> onMarkRead(chapter.number, read) },
                    onMarkReadUpTo = { onMarkReadUpTo(chapter.number) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeriesHeader(
    series: SeriesRow,
    chapterCount: Int,
    downloadedCount: Int,
    continueChapter: Double?,
    hasProgress: Boolean,
    firstChapter: Double?,
    latestChapter: Double?,
    onRead: (Double) -> Unit,
    onToggleFollow: () -> Unit,
    onGenreClick: (String) -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadUnread: () -> Unit,
    onDownloadNext: (Int) -> Unit,
    onDeleteDownloads: () -> Unit,
) {
    var descriptionExpanded by remember { mutableStateOf(false) }
    var altTitlesExpanded by remember { mutableStateOf(false) }
    var downloadMenuOpen by remember { mutableStateOf(false) }
    val description = remember(series.description) { stripHtml(series.description) }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Blurred hero backdrop like asurascans.com/comics/<slug>
        Box(modifier = Modifier.fillMaxWidth()) {
            Cover(
                url = series.cover,
                modifier = Modifier
                    .matchParentSize()
                    .blur(24.dp)
                    .alpha(0.32f),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                AsuraBg.copy(alpha = 0.35f),
                                AsuraBg.copy(alpha = 0.85f),
                                AsuraBg,
                            ),
                        ),
                    ),
            )

            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        modifier = Modifier
                            .width(118.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                    ) {
                        Cover(
                            url = series.cover,
                            modifier = Modifier.fillMaxSize(),
                            contentDescription = series.title,
                        )
                        TypeBadge(
                            type = series.type,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp),
                        )
                        if (series.popularityRank > 0) {
                            Text(
                                text = "RANK #${series.popularityRank}",
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(AsuraPurple.copy(alpha = 0.92f))
                                    .padding(vertical = 3.dp),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }

                    Spacer(Modifier.width(14.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = series.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            StatusBadge(series.status)
                            if (downloadedCount > 0) {
                                Tag(
                                    text = "$downloadedCount offline",
                                    containerColor = AsuraPurple.copy(alpha = 0.24f),
                                    contentColor = AsuraAccent,
                                )
                            }
                        }

                        if (series.author.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            MetaLine(label = "Author", value = series.author)
                        }
                        if (series.artist.isNotBlank() && !series.artist.equals(series.author, ignoreCase = true)) {
                            Spacer(Modifier.height(2.dp))
                            MetaLine(label = "Artist", value = series.artist)
                        }

                        if (series.altTitles.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = series.altTitles,
                                style = MaterialTheme.typography.labelSmall,
                                color = AsuraTextSubtle,
                                maxLines = if (altTitlesExpanded) Int.MAX_VALUE else 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .combinedClickable(onClick = { altTitlesExpanded = !altTitlesExpanded }),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // 3-Column Stats Bar (matching asurascans.com Rating | Chapters | Bookmarks)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AsuraSurface.copy(alpha = 0.92f))
                        .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatCell(
                        icon = Icons.Default.Star,
                        iconTint = AsuraGold,
                        value = formatRating(series.rating),
                        label = "Rating",
                        modifier = Modifier.weight(1f),
                    )
                    StatDivider()
                    StatCell(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        iconTint = AsuraAccent,
                        value = chapterCount.toString(),
                        label = "Chapters",
                        modifier = Modifier.weight(1f),
                    )
                    StatDivider()
                    StatCell(
                        icon = Icons.Default.Bookmark,
                        iconTint = AsuraPurple,
                        value = if (series.bookmarkCount > 0) formatCompactCount(series.bookmarkCount) else "—",
                        label = "Bookmarks",
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Primary CTA row: Continue/First + Quick Jump (Latest or First)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val primaryTarget = continueChapter ?: firstChapter
                    Button(
                        onClick = { primaryTarget?.let(onRead) },
                        modifier = Modifier.weight(1.35f),
                        enabled = primaryTarget != null,
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = when {
                                primaryTarget == null -> "No chapters"
                                hasProgress -> "Continue Ch. ${primaryTarget.chapterKey()}"
                                else -> "First Chapter"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold,
                        )
                    }

                    val secondaryTarget = if (hasProgress && latestChapter != null && latestChapter != continueChapter) {
                        latestChapter
                    } else if (!hasProgress && latestChapter != null && latestChapter != firstChapter) {
                        latestChapter
                    } else {
                        firstChapter
                    }
                    val secondaryLabel = if (secondaryTarget == latestChapter && secondaryTarget != null) {
                        "Latest Ch. ${secondaryTarget.chapterKey()}"
                    } else if (secondaryTarget != null) {
                        "Ch. ${secondaryTarget.chapterKey()}"
                    } else {
                        "Latest"
                    }

                    OutlinedButton(
                        onClick = { secondaryTarget?.let(onRead) },
                        modifier = Modifier.weight(1f),
                        enabled = secondaryTarget != null,
                        shape = RoundedCornerShape(8.dp),
                    ) {
                        Text(secondaryLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                Spacer(Modifier.height(8.dp))

                // Follow + Download menu row
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onToggleFollow,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        colors = if (series.followed) {
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = AsuraPurple.copy(alpha = 0.2f),
                                contentColor = Color.White,
                            )
                        } else {
                            ButtonDefaults.outlinedButtonColors()
                        },
                    ) {
                        Icon(
                            imageVector = if (series.followed) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (series.followed) AsuraPurple else AsuraTextMuted,
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (series.followed) "In Library" else "Add to Library", maxLines = 1)
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { downloadMenuOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download", maxLines = 1)
                        }
                        DropdownMenu(
                            expanded = downloadMenuOpen,
                            onDismissRequest = { downloadMenuOpen = false },
                            containerColor = AsuraSurface,
                        ) {
                            DropdownMenuItem(
                                text = { Text("Next 5 unread chapters") },
                                onClick = {
                                    downloadMenuOpen = false
                                    onDownloadNext(5)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Next 10 unread chapters") },
                                onClick = {
                                    downloadMenuOpen = false
                                    onDownloadNext(10)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("All unread chapters") },
                                onClick = {
                                    downloadMenuOpen = false
                                    onDownloadUnread()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("All available chapters") },
                                onClick = {
                                    downloadMenuOpen = false
                                    onDownloadAll()
                                },
                            )
                            if (downloadedCount > 0) {
                                HorizontalDivider(color = AsuraOutline)
                                DropdownMenuItem(
                                    text = { Text("Delete all downloads", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        downloadMenuOpen = false
                                        onDeleteDownloads()
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Clickable Genres + Synopsis Card
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            if (series.genres.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    series.genres.forEach { genre ->
                        Tag(
                            text = genre,
                            containerColor = AsuraSurface,
                            contentColor = AsuraTextMuted,
                            onClick = { onGenreClick(genre) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            if (description.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AsuraSurface)
                        .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                ) {
                    Text(
                        text = "Synopsis",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodySmall,
                        color = AsuraTextMuted,
                        lineHeight = 19.sp,
                        maxLines = if (descriptionExpanded) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (description.length > 180) {
                        TextButton(
                            onClick = { descriptionExpanded = !descriptionExpanded },
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            Text(
                                text = if (descriptionExpanded) "Show less" else "Show more",
                                color = AsuraAccent,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaLine(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.labelSmall,
            color = AsuraTextSubtle,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = AsuraTextMuted,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun StatCell(
    icon: ImageVector,
    iconTint: Color,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(text = label, fontSize = 11.sp, color = AsuraTextSubtle)
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .background(AsuraOutline),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterRowItem(
    chapter: ChapterRow,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
    onMarkRead: (Boolean) -> Unit,
    onMarkReadUpTo: () -> Unit,
) {
    var contextMenu by remember { mutableStateOf(false) }

    val relative = formatRelativeTime(chapter.publishedAt).ifBlank { formatDate(chapter.publishedAt) }
    val countdown = if (chapter.isPremium) formatCountdown(chapter.earlyAccessUntil) else null
    val subtitle = when (chapter.state) {
        ChapterState.DOWNLOADING -> "Downloading ${chapter.progress} / ${chapter.pageCount}"
        ChapterState.QUEUED -> "Queued for download"
        ChapterState.DOWNLOADED -> listOfNotNull("Downloaded", relative.takeIf { it.isNotBlank() }).joinToString(" · ")
        ChapterState.FAILED -> "Download failed — tap retry"
        else -> relative
    }

    val titleColor = when {
        isCurrent -> AsuraAccent
        chapter.isRead -> AsuraTextSubtle
        else -> Color.White
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .background(if (isCurrent) AsuraPurple.copy(alpha = 0.14f) else AsuraSurface),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClick = { contextMenu = true },
                )
                .padding(start = if (isCurrent) 0.dp else 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(34.dp)
                        .background(AsuraPurple, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
                )
                Spacer(Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (chapter.isRead) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Read",
                            tint = AsuraPurple.copy(alpha = 0.75f),
                            modifier = Modifier.size(15.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = chapter.number.chapterLabel(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (chapter.isRead) FontWeight.Normal else FontWeight.SemiBold,
                        color = titleColor,
                    )
                    if (chapter.isPremium) {
                        Spacer(Modifier.width(6.dp))
                        Row(
                            modifier = Modifier
                                .background(AsuraHiatus.copy(alpha = 0.18f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = AsuraHiatus,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = countdown ?: "Early Access",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AsuraHiatus,
                            )
                        }
                    }
                }
                if (!chapter.title.isNullOrBlank()) {
                    Text(
                        text = chapter.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (chapter.isRead) AsuraTextSubtle.copy(alpha = 0.75f) else AsuraTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (chapter.state == ChapterState.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            AsuraTextSubtle
                        },
                    )
                }
            }

            if (!chapter.isPremium) {
                ChapterControl(
                    chapter = chapter,
                    onDownload = onDownload,
                    onRemove = onRemove,
                    onCancel = onCancel,
                )
            }
        }

        DropdownMenu(
            expanded = contextMenu,
            onDismissRequest = { contextMenu = false },
            containerColor = AsuraSurface,
        ) {
            DropdownMenuItem(
                text = { Text(if (chapter.isRead) "Mark as unread" else "Mark as read") },
                onClick = {
                    contextMenu = false
                    onMarkRead(!chapter.isRead)
                },
            )
            DropdownMenuItem(
                text = { Text("Mark this & all previous as read") },
                onClick = {
                    contextMenu = false
                    onMarkReadUpTo()
                },
            )
            if (!chapter.isPremium) {
                HorizontalDivider(color = AsuraOutline)
                if (chapter.downloaded) {
                    DropdownMenuItem(
                        text = { Text("Delete download", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            contextMenu = false
                            onRemove()
                        },
                    )
                } else if (chapter.state == ChapterState.NONE || chapter.state == ChapterState.FAILED) {
                    DropdownMenuItem(
                        text = { Text("Download chapter") },
                        onClick = {
                            contextMenu = false
                            onDownload()
                        },
                    )
                }
            }
        }

        HorizontalDivider(
            color = AsuraOutline.copy(alpha = 0.5f),
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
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
            Icon(Icons.Default.Download, contentDescription = "Download chapter", tint = AsuraTextSubtle)
        }

        ChapterState.QUEUED -> IconButton(onClick = onCancel) {
            Icon(
                Icons.Default.Schedule,
                contentDescription = "Queued — tap to cancel",
                tint = AsuraTextSubtle,
            )
        }

        ChapterState.DOWNLOADING -> {
            val fraction = if (chapter.pageCount > 0) {
                (chapter.progress.toFloat() / chapter.pageCount).coerceIn(0f, 1f)
            } else {
                0f
            }
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .combinedClickable(onClick = onCancel),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 3.dp,
                    color = AsuraPurple,
                )
                Text(
                    text = "${(fraction * 100).toInt()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                )
            }
        }

        ChapterState.DOWNLOADED -> IconButton(onClick = onRemove) {
            Icon(
                Icons.Default.DeleteOutline,
                contentDescription = "Delete download",
                tint = AsuraPurple,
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
