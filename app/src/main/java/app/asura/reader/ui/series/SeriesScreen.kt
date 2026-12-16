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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.Graph
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.ChapterState
import app.asura.reader.data.local.ReadingStatus
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.remote.CommentTarget
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.common.CommentCallbacks
import app.asura.reader.ui.common.CommentCard
import app.asura.reader.ui.common.CommentComposerBar
import app.asura.reader.ui.common.CommentSort
import app.asura.reader.ui.common.CommentsController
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
import app.asura.reader.ui.theme.AsuraCompleted
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraHiatus
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.ui.theme.StatBlueEnd
import app.asura.reader.ui.theme.StatBlueStart
import app.asura.reader.ui.theme.StatGoldEnd
import app.asura.reader.ui.theme.StatGoldStart
import app.asura.reader.ui.theme.StatGreenEnd
import app.asura.reader.ui.theme.StatGreenStart
import app.asura.reader.util.formatCompactCount
import app.asura.reader.util.formatCountdown
import app.asura.reader.util.formatDate
import app.asura.reader.util.formatRating
import app.asura.reader.util.formatRelativeTime
import app.asura.reader.util.stripHtml
import kotlinx.coroutines.launch

private enum class SeriesTab(val label: String) {
    Chapters("Chapters"),
    Comments("Comments"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesScreen(
    routeId: Long,
    slug: String?,
    onBack: () -> Unit,
    onRead: (Long, Double) -> Unit,
    onGenreClick: (String) -> Unit = {},
    onAuthorClick: (String) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onOpenLogin: () -> Unit = {},
    onOpenProfile: (String) -> Unit = {},
) {
    val viewModel: SeriesViewModel = appViewModel(key = "series-$routeId-$slug") {
        SeriesViewModel(routeId, slug)
    }
    val series = viewModel.series
    val allChapters = viewModel.chapters
    val visibleChapters = viewModel.filteredChapters
    val snackbarHostState = remember { SnackbarHostState() }
    val session by Graph.accountPrefs.session.collectAsStateWithLifecycle()
    var showCoverViewer by remember { mutableStateOf(false) }
    var showRateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(viewModel.notice) {
        val message = viewModel.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearNotice()
    }

    ScreenScaffold(
        title = series?.title ?: "Series",
        purpleHeader = true,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        },
        actions = {
            if (series != null) {
                IconButton(onClick = viewModel::toggleFollow) {
                    Icon(
                        imageVector = if (series.followed) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        contentDescription = if (series.followed) "Unfollow" else "Follow",
                        tint = if (series.followed) AsuraGold else Color.White,
                    )
                }
            }
            IconButton(onClick = viewModel::refresh, enabled = !viewModel.refreshing) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh series", tint = Color.White)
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
                        activeDownloads = allChapters.filter {
                            it.state == ChapterState.DOWNLOADING ||
                                it.state == ChapterState.QUEUED ||
                                it.state == ChapterState.FAILED
                        },
                        chapters = visibleChapters,
                        continueChapter = viewModel.continueChapter,
                        continuePercent = viewModel.continuePercent,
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
                        onToggleAutoDownload = viewModel::toggleAutoDownload,
                        onSetStatus = viewModel::setReadingStatus,
                        onCoverClick = { showCoverViewer = true },
                        onRateClick = {
                            if (session == null) onOpenLogin() else showRateDialog = true
                        },
                        onOpenLogin = onOpenLogin,
                        onOpenProfile = onOpenProfile,
                        onGenreClick = onGenreClick,
                        onAuthorClick = onAuthorClick,
                        onArtistClick = onArtistClick,
                        onDownloadAll = viewModel::downloadAll,
                        onDownloadUnread = viewModel::downloadUnread,
                        onDownloadNext = viewModel::downloadNext,
                        onDeleteDownloads = viewModel::deleteAllDownloads,
                        onCancelActiveDownloads = viewModel::cancelActiveDownloads,
                        onRetryFailedDownloads = viewModel::retryFailedDownloads,
                        onDownload = viewModel::download,
                        onRemove = viewModel::removeDownload,
                        onCancel = viewModel::cancelDownload,
                        onMarkRead = viewModel::markRead,
                        onMarkReadUpTo = viewModel::markReadUpTo,
                        onBatchMarkRead = viewModel::markBatchRead,
                        onBatchDeleteDownloads = viewModel::deleteBatchDownloads,
                    )
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }

    if (showCoverViewer && series != null) {
        FullscreenCoverViewer(
            url = series.cover,
            title = series.title,
            onDismiss = { showCoverViewer = false },
        )
    }

    if (showRateDialog && series != null) {
        RateSeriesDialog(
            title = series.title,
            onDismiss = { showRateDialog = false },
            onRate = { rating ->
                showRateDialog = false
                viewModel.rateSeries(rating)
            },
        )
    }
}

@Composable
private fun SeriesBody(
    series: SeriesRow,
    totalChapterCount: Int,
    downloadedCount: Int,
    activeDownloads: List<ChapterRow>,
    chapters: List<ChapterRow>,
    continueChapter: Double?,
    continuePercent: Int,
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
    onToggleAutoDownload: () -> Unit,
    onSetStatus: (ReadingStatus) -> Unit,
    onCoverClick: () -> Unit,
    onRateClick: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onGenreClick: (String) -> Unit,
    onAuthorClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadUnread: () -> Unit,
    onDownloadNext: (Int) -> Unit,
    onDeleteDownloads: () -> Unit,
    onCancelActiveDownloads: () -> Unit,
    onRetryFailedDownloads: () -> Unit,
    onDownload: (List<Double>) -> Unit,
    onRemove: (Double) -> Unit,
    onCancel: (Double) -> Unit,
    onMarkRead: (Double, Boolean) -> Unit,
    onMarkReadUpTo: (Double) -> Unit,
    onBatchMarkRead: (Collection<Double>, Boolean) -> Unit,
    onBatchDeleteDownloads: (Collection<Double>) -> Unit,
) {
    var activeTab by remember(series.id) { mutableStateOf(SeriesTab.Chapters) }
    var selectionMode by remember(series.id) { mutableStateOf(false) }
    var selectedNumbers by remember(series.id) { mutableStateOf<Set<Double>>(emptySet()) }
    val commentsController = remember(series.id) { CommentsController(CommentTarget.Series(series.id)) }
    val session by Graph.accountPrefs.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var commentText by remember { mutableStateOf("") }

    LaunchedEffect(activeTab, series.id) {
        if (activeTab == SeriesTab.Comments && commentsController.items.isEmpty() && commentsController.loading) {
            commentsController.load()
        }
        if (activeTab != SeriesTab.Chapters && selectionMode) {
            selectionMode = false
            selectedNumbers = emptySet()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = if (selectionMode) 96.dp else 28.dp),
    ) {
        item(key = "header") {
            SeriesHeader(
                series = series,
                chapterCount = totalChapterCount,
                downloadedCount = downloadedCount,
                activeDownloadCount = activeDownloads.count {
                    it.state == ChapterState.DOWNLOADING || it.state == ChapterState.QUEUED
                },
                continueChapter = continueChapter,
                continuePercent = continuePercent,
                hasProgress = hasProgress,
                firstChapter = firstChapter,
                latestChapter = latestChapter,
                onRead = onRead,
                onToggleFollow = onToggleFollow,
                onToggleAutoDownload = onToggleAutoDownload,
                onSetStatus = onSetStatus,
                onCoverClick = onCoverClick,
                onRateClick = onRateClick,
                onGenreClick = onGenreClick,
                onAuthorClick = onAuthorClick,
                onArtistClick = onArtistClick,
                onDownloadAll = onDownloadAll,
                onDownloadUnread = onDownloadUnread,
                onDownloadNext = onDownloadNext,
                onDeleteDownloads = onDeleteDownloads,
            )
        }

        if (activeDownloads.isNotEmpty()) {
            item(key = "series-downloading-banner") {
                SeriesDownloadingBanner(
                    activeDownloads = activeDownloads,
                    onCancelAll = onCancelActiveDownloads,
                    onRetryFailed = onRetryFailedDownloads,
                )
            }
        }

        // Chapters / Comments switcher
        item(key = "section-tabs") {
            Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                AsuraSegmentedTabs(
                    options = listOf(
                        SeriesTab.Chapters to "Chapters ($totalChapterCount)",
                        SeriesTab.Comments to if (commentsController.total > 0) {
                            "Comments (${commentsController.total})"
                        } else {
                            "Comments"
                        },
                    ),
                    selected = activeTab,
                    onSelect = { activeTab = it },
                )
            }
        }

        if (activeTab == SeriesTab.Chapters) {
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
                        onClick = {
                            selectionMode = !selectionMode
                            selectedNumbers = emptySet()
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    ) {
                        Icon(
                            imageVector = if (selectionMode) Icons.Default.Close else Icons.Default.Checklist,
                            contentDescription = null,
                            tint = if (selectionMode) AsuraPurple else AsuraTextMuted,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (selectionMode) "Done" else "Select",
                            fontSize = 12.sp,
                            color = if (selectionMode) AsuraAccent else AsuraTextMuted,
                        )
                    }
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
                val isSelected = chapter.number in selectedNumbers
                ChapterRowItem(
                    chapter = chapter,
                    isCurrent = continueChapter == chapter.number && hasProgress,
                    selectionMode = selectionMode,
                    selected = isSelected,
                    onToggleSelect = {
                        selectedNumbers = if (isSelected) selectedNumbers - chapter.number else selectedNumbers + chapter.number
                    },
                    onClick = { onRead(chapter.number) },
                    onDownload = { onDownload(listOf(chapter.number)) },
                    onRemove = { onRemove(chapter.number) },
                    onCancel = { onCancel(chapter.number) },
                    onMarkRead = { read -> onMarkRead(chapter.number, read) },
                    onMarkReadUpTo = { onMarkReadUpTo(chapter.number) },
                )
            }
        }
        } else {
            // Native Series Comments panel (Top / Newest / Oldest + Composer + Votes + Replies)
            item(key = "comments-header") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AsuraSurface)
                        .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AsuraSegmentedTabs(
                        options = CommentSort.entries.map { it to it.label },
                        selected = commentsController.sort,
                        onSelect = { sort -> scope.launch { commentsController.load(sort) } },
                    )
                    val seriesMentionUsers = remember(commentsController.items, commentsController.expandedReplies) {
                        buildSet {
                            commentsController.items.forEach { c ->
                                if (c.user.username.isNotBlank()) add(c.user.username)
                                c.replies.forEach { r -> if (r.user.username.isNotBlank()) add(r.user.username) }
                            }
                            commentsController.expandedReplies.values.forEach { list ->
                                list.forEach { r -> if (r.user.username.isNotBlank()) add(r.user.username) }
                            }
                        }.toList()
                    }
                    CommentComposerBar(
                        signedIn = session != null,
                        text = commentText,
                        onTextChange = { commentText = it },
                        posting = commentsController.posting,
                        placeholder = "Discuss this series…",
                        mentionCandidates = seriesMentionUsers,
                        onSubmit = { gifUrl, imageUrl ->
                            scope.launch {
                                if (commentsController.post(commentText, parentId = null, gifUrl = gifUrl, imageUrl = imageUrl)) {
                                    commentText = ""
                                }
                            }
                        },
                        onSignIn = onOpenLogin,
                    )
                    commentsController.notice?.let { msg ->
                        Text(
                            text = msg,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.clickable { commentsController.clearNotice() },
                        )
                    }
                }
            }

            when {
                commentsController.loading -> item(key = "comments-loading") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(color = AsuraPurple) }
                }

                commentsController.error != null -> item(key = "comments-error") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = commentsController.error ?: "Could not load comments.",
                            style = MaterialTheme.typography.bodySmall,
                            color = AsuraTextSubtle,
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = { scope.launch { commentsController.load() } }) {
                            Text("Try again")
                        }
                    }
                }

                commentsController.items.isEmpty() -> item(key = "comments-empty") {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("No comments yet.", style = MaterialTheme.typography.bodySmall, color = AsuraTextSubtle)
                    }
                }

                else -> {
                    val commentCallbacks = CommentCallbacks(
                        onVote = { id, v -> scope.launch { commentsController.vote(id, v) } },
                        onToggleReplies = { c -> scope.launch { commentsController.toggleReplies(c) } },
                        onReply = { parentId, text, gifUrl, imageUrl ->
                            scope.launch { commentsController.post(text, parentId, gifUrl, imageUrl) }
                        },
                        onEdit = { id, text -> scope.launch { commentsController.edit(id, text) } },
                        onDelete = { id -> scope.launch { commentsController.delete(id) } },
                        onReport = { id, reason, note -> scope.launch { commentsController.report(id, reason, note) } },
                        onBlock = { uid, uname -> scope.launch { commentsController.blockUser(uid, uname) } },
                        onAddFriend = { uname -> scope.launch { commentsController.addFriend(uname) } },
                        onOpenProfile = onOpenProfile,
                        onSignInPrompt = onOpenLogin,
                    )
                    items(commentsController.items, key = { "c-${it.id}" }) { comment ->
                        Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                            CommentCard(
                                comment = comment,
                                replies = commentsController.expandedReplies[comment.id] ?: comment.replies,
                                repliesExpanded = comment.id in commentsController.shownReplyThreads,
                                repliesLoading = comment.id in commentsController.loadingReplies,
                                currentUserId = session?.userId,
                                signedIn = session != null,
                                callbacks = commentCallbacks,
                            )
                        }
                    }
                    if (commentsController.hasMore) {
                        item(key = "comments-more") {
                            Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                                OutlinedButton(
                                    onClick = { scope.launch { commentsController.loadMore() } },
                                    enabled = !commentsController.loadingMore,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Text(if (commentsController.loadingMore) "Loading…" else "Load more comments")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Sticky bottom batch-action bar when multi-selecting chapters
    if (selectionMode) {
        val selectable = chapters.filter { !it.isPremium }.map { it.number }
        val allPicked = selectable.isNotEmpty() && selectedNumbers.size >= selectable.size
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(AsuraSurface)
                .border(1.dp, AsuraPurple.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            TextButton(
                onClick = {
                    selectedNumbers = if (allPicked) emptySet() else selectable.toSet()
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text(
                    text = if (allPicked) "Clear (${selectedNumbers.size})" else "All (${selectedNumbers.size})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AsuraAccent,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                val hasSelection = selectedNumbers.isNotEmpty()
                IconButton(
                    enabled = hasSelection,
                    onClick = {
                        onDownload(selectedNumbers.sorted())
                        selectionMode = false
                        selectedNumbers = emptySet()
                    },
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Download selected", tint = if (hasSelection) AsuraAccent else AsuraTextSubtle)
                }
                IconButton(
                    enabled = hasSelection,
                    onClick = {
                        onBatchMarkRead(selectedNumbers, true)
                        selectionMode = false
                        selectedNumbers = emptySet()
                    },
                ) {
                    Icon(Icons.Default.DoneAll, contentDescription = "Mark selected read", tint = if (hasSelection) Color.White else AsuraTextSubtle)
                }
                IconButton(
                    enabled = hasSelection,
                    onClick = {
                        onBatchMarkRead(selectedNumbers, false)
                        selectionMode = false
                        selectedNumbers = emptySet()
                    },
                ) {
                    Icon(Icons.Default.MarkEmailUnread, contentDescription = "Mark selected unread", tint = if (hasSelection) AsuraTextMuted else AsuraTextSubtle)
                }
                IconButton(
                    enabled = hasSelection,
                    onClick = {
                        onBatchDeleteDownloads(selectedNumbers)
                        selectionMode = false
                        selectedNumbers = emptySet()
                    },
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete selected downloads", tint = if (hasSelection) MaterialTheme.colorScheme.error else AsuraTextSubtle)
                }
            }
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
    activeDownloadCount: Int,
    continueChapter: Double?,
    continuePercent: Int,
    hasProgress: Boolean,
    firstChapter: Double?,
    latestChapter: Double?,
    onRead: (Double) -> Unit,
    onToggleFollow: () -> Unit,
    onToggleAutoDownload: () -> Unit,
    onSetStatus: (ReadingStatus) -> Unit,
    onCoverClick: () -> Unit,
    onRateClick: () -> Unit,
    onGenreClick: (String) -> Unit,
    onAuthorClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    onDownloadAll: () -> Unit,
    onDownloadUnread: () -> Unit,
    onDownloadNext: (Int) -> Unit,
    onDeleteDownloads: () -> Unit,
) {
    var descriptionExpanded by remember { mutableStateOf(false) }
    var altTitlesExpanded by remember { mutableStateOf(false) }
    var downloadMenuOpen by remember { mutableStateOf(false) }
    val description = remember(series.description) { stripHtml(series.description) }
    val backdropUrl = series.banner.ifBlank { series.cover }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Website-exact centered mobile hero over blurred banner fading into #13111A
        Box(modifier = Modifier.fillMaxWidth()) {
            Cover(
                url = backdropUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .blur(12.dp)
                    .alpha(0.5f),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(Color.Black.copy(alpha = 0.45f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.42f to Color.Transparent,
                            1f to AsuraBg,
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 20.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Large centered 176dp cover (tap opens Fullscreen Cover Viewer like asurascans.com)
                Box(
                    modifier = Modifier
                        .width(176.dp)
                        .aspectRatio(2f / 3f)
                        .shadow(20.dp, RoundedCornerShape(8.dp))
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                        .clickable(onClick = onCoverClick),
                ) {
                    Cover(
                        url = series.cover,
                        modifier = Modifier.fillMaxSize(),
                        contentDescription = series.title,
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
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = series.title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )

                if (series.altTitles.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = series.altTitles,
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraTextSubtle,
                        textAlign = TextAlign.Center,
                        maxLines = if (altTitlesExpanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { altTitlesExpanded = !altTitlesExpanded }
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))

                // Exact 3-column colored gradient stats bar (`bg-white/5`)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White.copy(alpha = 0.05f))
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GradientStatCell(
                        icon = Icons.Default.Star,
                        iconTint = StatGoldEnd,
                        value = formatRating(series.rating),
                        label = "Rate ★",
                        gradient = listOf(StatGoldStart, StatGoldEnd),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRateClick),
                    )
                    StatDivider()
                    GradientStatCell(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        iconTint = StatGreenStart,
                        value = chapterCount.toString(),
                        label = "Chapters",
                        gradient = listOf(StatGreenStart, StatGreenEnd),
                        modifier = Modifier.weight(1f),
                    )
                    StatDivider()
                    GradientStatCell(
                        icon = Icons.Default.Bookmark,
                        iconTint = StatBlueEnd,
                        value = if (series.bookmarkCount > 0) formatCompactCount(series.bookmarkCount) else "—",
                        label = "Bookmarks",
                        gradient = listOf(StatBlueStart, StatBlueEnd),
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(Modifier.height(12.dp))

                // Primary CTA row: First Chapter / Continue + Latest Chapter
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
                                hasProgress && continuePercent in 1..99 -> "Ch. ${primaryTarget.chapterKey()} · $continuePercent%"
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

                // Follow + Download row (always 2 equal-width buttons — never cramped)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onToggleFollow,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = if (series.followed) {
                            ButtonDefaults.outlinedButtonColors(
                                containerColor = AsuraPurple.copy(alpha = 0.22f),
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
                        Text(
                            text = if (series.followed) "In Library" else "Add to Library",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        OutlinedButton(
                            onClick = { downloadMenuOpen = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            colors = if (activeDownloadCount > 0) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = AsuraPurple.copy(alpha = 0.16f),
                                    contentColor = Color.White,
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            },
                        ) {
                            if (activeDownloadCount > 0) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = AsuraAccent,
                                )
                            } else {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    activeDownloadCount > 0 -> "Downloading ($activeDownloadCount)"
                                    downloadedCount > 0 -> "Offline ($downloadedCount)"
                                    else -> "Download"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        DropdownMenu(
                            expanded = downloadMenuOpen,
                            onDismissRequest = { downloadMenuOpen = false },
                            containerColor = AsuraSurface,
                        ) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Autorenew,
                                        contentDescription = null,
                                        tint = if (series.autoDownload) AsuraGold else AsuraTextSubtle,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                text = {
                                    Text(
                                        text = if (series.autoDownload) {
                                            "Auto-download new: ON"
                                        } else {
                                            "Auto-download new chapters"
                                        },
                                        color = if (series.autoDownload) AsuraGold else Color.White,
                                        fontWeight = if (series.autoDownload) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = {
                                    downloadMenuOpen = false
                                    onToggleAutoDownload()
                                },
                            )
                            HorizontalDivider(color = AsuraOutline)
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

                // Balanced 2-column library controls row when bookmarked (Reading Status + Auto-Download)
                if (series.followed || series.autoDownload) {
                    Spacer(Modifier.height(8.dp))
                    var statusMenuOpen by remember { mutableStateOf(false) }
                    val curStatus = ReadingStatus.fromKey(series.readingStatus)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.05f))
                                    .border(1.dp, AsuraOutline, RoundedCornerShape(8.dp))
                                    .clickable { statusMenuOpen = true }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .background(AsuraAccent, CircleShape),
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    text = curStatus.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = "Change reading status",
                                    tint = AsuraTextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = statusMenuOpen,
                                onDismissRequest = { statusMenuOpen = false },
                                containerColor = AsuraSurface,
                            ) {
                                ReadingStatus.entries.forEach { st ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = st.label,
                                                color = if (st == curStatus) AsuraAccent else Color.White,
                                                fontWeight = if (st == curStatus) FontWeight.Bold else FontWeight.Normal,
                                            )
                                        },
                                        onClick = {
                                            statusMenuOpen = false
                                            onSetStatus(st)
                                        },
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (series.autoDownload) AsuraPurple.copy(alpha = 0.2f) else Color.White.copy(alpha = 0.05f),
                                )
                                .border(
                                    1.dp,
                                    if (series.autoDownload) AsuraPurple.copy(alpha = 0.6f) else AsuraOutline,
                                    RoundedCornerShape(8.dp),
                                )
                                .clickable(onClick = onToggleAutoDownload)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Autorenew,
                                contentDescription = null,
                                tint = if (series.autoDownload) AsuraGold else AsuraTextSubtle,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Auto-DL",
                                fontSize = 12.sp,
                                fontWeight = if (series.autoDownload) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (series.autoDownload) Color.White else AsuraTextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = if (series.autoDownload) "ON" else "OFF",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (series.autoDownload) AsuraGold else AsuraTextSubtle,
                            )
                        }
                    }
                }
            }
        }

        // Website-exact Status/Type 2-column boxes, Clickable Creators, Genres & Synopsis
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (series.status.isNotBlank() || series.type.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoPillCard(
                        label = "Status",
                        value = series.status.replaceFirstChar { it.uppercase() }.ifBlank { "—" },
                        dotColor = Color(0xFFA78BFA),
                        valueColor = Color(0xFFA78BFA),
                        modifier = Modifier.weight(1f),
                    )
                    InfoPillCard(
                        label = "Type",
                        value = series.type.uppercase().ifBlank { "—" },
                        dotColor = AsuraPurple,
                        valueColor = AsuraPurple,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            if (series.author.isNotBlank() || series.artist.isNotBlank()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (series.author.isNotBlank()) {
                        CreatorRow(
                            label = "Author",
                            value = series.author,
                            onClick = { onAuthorClick(series.author) },
                        )
                    }
                    if (series.artist.isNotBlank()) {
                        CreatorRow(
                            label = "Artist",
                            value = series.artist,
                            onClick = { onArtistClick(series.artist) },
                        )
                    }
                }
            }

            if (series.genres.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    series.genres.forEach { genre ->
                        Tag(
                            text = genre,
                            containerColor = Color.White.copy(alpha = 0.05f),
                            contentColor = AsuraTextMuted,
                            onClick = { onGenreClick(genre) },
                        )
                    }
                }
            }

            if (description.isNotBlank()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(AsuraSurface)
                        .border(1.dp, AsuraOutline, RoundedCornerShape(8.dp))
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
private fun SeriesDownloadingBanner(
    activeDownloads: List<ChapterRow>,
    onCancelAll: () -> Unit,
    onRetryFailed: () -> Unit,
) {
    val downloading = activeDownloads.filter { it.state == ChapterState.DOWNLOADING }
    val queued = activeDownloads.count { it.state == ChapterState.QUEUED }
    val failed = activeDownloads.count { it.state == ChapterState.FAILED }
    val isBusy = downloading.isNotEmpty() || queued > 0
    val current = downloading.firstOrNull()

    val subtitle = buildString {
        when {
            current != null && current.pageCount > 0 ->
                append("${current.number.chapterLabel()} · ${current.progress}/${current.pageCount} pages")
            current != null ->
                append("${current.number.chapterLabel()} · Fetching pages…")
            queued > 0 ->
                append("$queued chapter${if (queued == 1) "" else "s"} queued")
        }
        if (current != null && queued > 0) append(" · $queued queued")
        if (failed > 0) {
            if (isNotEmpty()) append(" · ")
            append("$failed failed")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (isBusy) AsuraPurple.copy(alpha = 0.16f) else AsuraSurface)
            .border(
                1.dp,
                if (isBusy) AsuraPurple.copy(alpha = 0.55f) else MaterialTheme.colorScheme.error.copy(alpha = 0.5f),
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
                    imageVector = Icons.Default.Refresh,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isBusy) "Downloading (${downloading.size + queued})" else "Download failed ($failed)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isBusy) AsuraAccent else MaterialTheme.colorScheme.error,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (failed > 0) {
                TextButton(
                    onClick = onRetryFailed,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                ) {
                    Text("Retry", fontSize = 12.sp, color = AsuraAccent)
                }
            }
            TextButton(
                onClick = onCancelAll,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
            ) {
                Text("Cancel", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
            }
        }
        if (isBusy) {
            val knownTotal = downloading.sumOf { it.pageCount }
            val knownDone = downloading.sumOf { it.progress }
            Spacer(Modifier.height(7.dp))
            if (knownTotal > 0) {
                LinearProgressIndicator(
                    progress = { (knownDone.toFloat() / knownTotal).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(2.dp)),
                    color = AsuraPurple,
                    trackColor = AsuraOutline,
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(3.5.dp).clip(RoundedCornerShape(2.dp)),
                    color = AsuraPurple,
                    trackColor = AsuraOutline,
                )
            }
        }
    }
}

@Composable
private fun InfoPillCard(
    label: String,
    value: String,
    dotColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(AsuraSurface)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(text = label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.5f))
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(modifier = Modifier.size(8.dp).background(dotColor, CircleShape))
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = valueColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CreatorRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(AsuraSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, fontSize = 12.sp, color = Color.White.copy(alpha = 0.5f))
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun GradientStatCell(
    icon: ImageVector,
    iconTint: Color,
    value: String,
    label: String,
    gradient: List<Color>,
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
                style = TextStyle(
                    brush = Brush.verticalGradient(gradient),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
            )
        }
        Spacer(Modifier.height(3.dp))
        Text(text = label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.6f))
    }
}

@Composable
private fun StatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(32.dp)
            .background(Color.White.copy(alpha = 0.1f)),
    )
}

/** Website-style fullscreen cover lightbox (`#cover-viewer bg-black/95`). */
@Composable
private fun FullscreenCoverViewer(url: String, title: String, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.95f))
                .clickable(onClick = onDismiss)
                .padding(20.dp),
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .background(Color.White.copy(alpha = 0.12f), CircleShape),
            ) {
                Icon(Icons.Default.Close, contentDescription = "Close cover", tint = Color.White)
            }
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(8.dp)),
            )
        }
    }
}

@Composable
private fun RateSeriesDialog(
    title: String,
    onDismiss: () -> Unit,
    onRate: (Int) -> Unit,
) {
    var selected by remember { mutableIntStateOf(10) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AsuraSurface,
        title = {
            Text(
                text = "Rate Series",
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    color = AsuraTextMuted,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = "★ $selected / 10",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = AsuraGold,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    (1..5).forEach { n ->
                        RateChip(n, selected == n, Modifier.weight(1f)) { selected = n }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    (6..10).forEach { n ->
                        RateChip(n, selected == n, Modifier.weight(1f)) { selected = n }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onRate(selected) },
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
private fun RateChip(value: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (selected) AsuraPurple else AsuraSurfaceHigh)
            .border(1.dp, if (selected) AsuraPurple else AsuraOutline, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = value.toString(),
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
            color = Color.White,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterRowItem(
    chapter: ChapterRow,
    isCurrent: Boolean,
    selectionMode: Boolean,
    selected: Boolean,
    onToggleSelect: () -> Unit,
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
        ChapterState.DOWNLOADING -> if (chapter.pageCount > 0) {
            "Downloading ${chapter.progress} / ${chapter.pageCount}"
        } else {
            "Fetching pages…"
        }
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
            .background(
                when {
                    selected -> AsuraPurple.copy(alpha = 0.24f)
                    isCurrent -> AsuraPurple.copy(alpha = 0.14f)
                    else -> AsuraSurface
                },
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = {
                        if (selectionMode) {
                            if (!chapter.isPremium) onToggleSelect()
                        } else {
                            onClick()
                        }
                    },
                    onLongClick = {
                        if (selectionMode) {
                            if (!chapter.isPremium) onToggleSelect()
                        } else {
                            contextMenu = true
                        }
                    },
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

            if (selectionMode && !chapter.isPremium) {
                Icon(
                    imageVector = if (selected) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                    contentDescription = if (selected) "Selected" else "Not selected",
                    tint = if (selected) AsuraPurple else AsuraTextSubtle,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (chapter.isRead) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Read",
                            tint = AsuraCompleted,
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
                    if (chapter.readPercent in 1..99) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${chapter.readPercent}% read",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AsuraAccent,
                            modifier = Modifier
                                .background(AsuraPurple.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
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
                if (chapter.state == ChapterState.DOWNLOADING) {
                    Spacer(Modifier.height(5.dp))
                    if (chapter.pageCount > 0) {
                        LinearProgressIndicator(
                            progress = { (chapter.progress.toFloat() / chapter.pageCount).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth(0.75f).height(3.dp).clip(RoundedCornerShape(2.dp)),
                            color = AsuraPurple,
                            trackColor = AsuraOutline,
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(0.75f).height(3.dp).clip(RoundedCornerShape(2.dp)),
                            color = AsuraPurple,
                            trackColor = AsuraOutline,
                        )
                    }
                } else if (chapter.readPercent in 1..99) {
                    Spacer(Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { (chapter.readPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(0.7f).height(3.dp).clip(RoundedCornerShape(2.dp)),
                        color = AsuraPurple,
                        trackColor = AsuraOutline,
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
            val hasPages = chapter.pageCount > 0
            val fraction = if (hasPages) {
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
                if (hasPages) {
                    CircularProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.size(30.dp),
                        strokeWidth = 3.dp,
                        color = AsuraPurple,
                        trackColor = AsuraOutline,
                    )
                    Text(
                        text = "${(fraction * 100).toInt()}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                        color = AsuraPurple,
                    )
                }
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
