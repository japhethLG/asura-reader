package app.asura.reader.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Whatshot
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.remote.LatestChapterEntry
import app.asura.reader.data.remote.LatestSeriesUpdate
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.ErrorState
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.RatingPill
import app.asura.reader.ui.common.RatingStars
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.SeriesCard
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
import app.asura.reader.util.formatCountdown
import app.asura.reader.util.formatRelativeTime
import app.asura.reader.util.stripHtml
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSeries: (String) -> Unit,
    onOpenChapter: (Long, Double) -> Unit,
    onSearch: () -> Unit,
    onBrowsePopular: () -> Unit,
    onCheckUpdates: () -> Unit,
    hasUpdate: Boolean,
) {
    val viewModel: HomeViewModel = appViewModel { HomeViewModel() }
    val readBySlug by viewModel.readChaptersBySlug.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel.notice) {
        val message = viewModel.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearNotice()
    }

    ScreenScaffold(
        title = "Asura Scans",
        titleContent = {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold)) {
                        append("ASURA ")
                    }
                    withStyle(SpanStyle(color = AsuraPurple, fontWeight = FontWeight.ExtraBold)) {
                        append("SCANS")
                    }
                },
                fontSize = 18.sp,
                letterSpacing = 0.8.sp,
            )
        },
        actions = {
            IconButton(onClick = onSearch) {
                Icon(Icons.Default.Search, contentDescription = "Search catalog")
            }
            IconButton(onClick = onCheckUpdates) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = "Check for updates",
                    tint = if (hasUpdate) AsuraPurple else AsuraTextSubtle,
                )
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            val feed = viewModel.feed
            when {
                feed == null && viewModel.loading -> LoadingState()
                feed == null -> ErrorState(
                    message = viewModel.error ?: "Could not load Asura Scans.",
                    onRetry = viewModel::refresh,
                )
                else -> PullToRefreshBox(
                    isRefreshing = viewModel.refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val visibleUpdates = remember(feed.latestUpdates, viewModel.latestVisibleCount) {
                        feed.latestUpdates.take(viewModel.latestVisibleCount)
                    }
                    val popularItems = viewModel.popularItems

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 28.dp),
                    ) {
                        // 1. Featured Hero Carousel
                        if (feed.hero.isNotEmpty()) {
                            item(key = "hero") {
                                HeroCarousel(
                                    items = feed.hero.take(10),
                                    onOpenSeries = onOpenSeries,
                                )
                            }
                        }

                        // 2. Trending Comics horizontal rail
                        if (feed.trending.isNotEmpty()) {
                            item(key = "trending-header") {
                                SectionHeader(
                                    title = "Trending Comics",
                                    icon = Icons.Default.LocalFireDepartment,
                                    actionLabel = "All Comics",
                                    onAction = onBrowsePopular,
                                )
                            }
                            item(key = "trending-rail") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 14.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    itemsIndexed(feed.trending, key = { _, it -> "tr-${it.id}" }) { index, item ->
                                        SeriesCard(
                                            summary = item,
                                            rank = index + 1,
                                            onClick = { onOpenSeries(item.slug) },
                                            modifier = Modifier.width(126.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // 3. Popular Rankings (Weekly / Monthly / All Time) + Editor's Pick
                        if (popularItems.isNotEmpty() || feed.editorsPick != null) {
                            item(key = "popular-section") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 14.dp, vertical = 12.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AsuraSurface)
                                        .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                                        .padding(12.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Whatshot,
                                            contentDescription = null,
                                            tint = AsuraPurple,
                                            modifier = Modifier.size(20.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "Popular",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))

                                    AsuraSegmentedTabs(
                                        options = HomeViewModel.PopularPeriod.entries.map { it to it.label },
                                        selected = viewModel.popularPeriod,
                                        onSelect = viewModel::selectPopularPeriod,
                                    )

                                    if (viewModel.popularLoading) {
                                        Spacer(Modifier.height(12.dp))
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth().height(2.dp),
                                            color = AsuraPurple,
                                        )
                                    }

                                    Spacer(Modifier.height(8.dp))
                                    popularItems.take(10).forEachIndexed { idx, item ->
                                        PopularRankRow(
                                            rank = idx + 1,
                                            item = item,
                                            onClick = { onOpenSeries(item.slug) },
                                        )
                                        if (idx < popularItems.take(10).lastIndex) {
                                            HorizontalDivider(color = AsuraOutline.copy(alpha = 0.55f))
                                        }
                                    }

                                    feed.editorsPick?.let { pick ->
                                        Spacer(Modifier.height(12.dp))
                                        EditorsPickCard(
                                            item = pick,
                                            onClick = { onOpenSeries(pick.slug) },
                                        )
                                    }
                                }
                            }
                        }

                        // 4. Latest Updates
                        if (visibleUpdates.isNotEmpty()) {
                            item(key = "latest-header") {
                                SectionHeader(
                                    title = "Latest Updates",
                                    icon = Icons.Default.Star,
                                    actionLabel = "Browse",
                                    onAction = onSearch,
                                )
                            }
                            items(visibleUpdates, key = { "lu-${it.slug}" }) { update ->
                                LatestUpdateCard(
                                    item = update,
                                    readChapters = readBySlug[update.slug].orEmpty(),
                                    onOpenSeries = { onOpenSeries(update.slug) },
                                    onOpenChapter = { chapter ->
                                        if (chapter.isPremium) {
                                            onOpenSeries(update.slug)
                                        } else {
                                            viewModel.openChapterDirect(
                                                slug = update.slug,
                                                chapterNumber = chapter.number,
                                                onReady = onOpenChapter,
                                            )
                                        }
                                    },
                                )
                            }
                            if (viewModel.latestVisibleCount < feed.latestUpdates.size) {
                                item(key = "latest-more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        OutlinedButton(
                                            onClick = viewModel::showMoreLatest,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(8.dp),
                                        ) {
                                            Text("Load more updates")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (viewModel.openingChapter) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(color = AsuraPurple)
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
private fun HeroCarousel(
    items: List<SeriesSummary>,
    onOpenSeries: (String) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { items.size })

    LaunchedEffect(pagerState.pageCount) {
        if (pagerState.pageCount <= 1) return@LaunchedEffect
        while (true) {
            delay(6_000)
            if (!pagerState.isScrollInProgress) {
                val next = (pagerState.currentPage + 1) % pagerState.pageCount
                pagerState.animateScrollToPage(next)
            }
        }
    }

    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp)) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 14.dp),
            pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val item = items[page]
            val synopsis = remember(item.description) { stripHtml(item.description) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(212.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
                    .clickable { onOpenSeries(item.slug) },
            ) {
                // Blurred cover backdrop
                Cover(
                    url = item.cover,
                    modifier = Modifier
                        .fillMaxSize()
                        .blur(18.dp)
                        .alpha(0.38f),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    AsuraSurface.copy(alpha = 0.94f),
                                    AsuraBg.copy(alpha = 0.78f),
                                    AsuraBg.copy(alpha = 0.92f),
                                ),
                            ),
                        ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TypeBadge(item.type)
                            StatusBadge(item.status)
                            if (item.rating > 0.0) RatingPill(item.rating)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (synopsis.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = synopsis,
                                style = MaterialTheme.typography.bodySmall,
                                color = AsuraTextMuted,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 16.sp,
                            )
                        }
                        if (item.genres.isNotEmpty()) {
                            Spacer(Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                item.genres.take(3).forEach { genre ->
                                    Tag(
                                        text = genre,
                                        containerColor = AsuraPurple.copy(alpha = 0.22f),
                                        contentColor = AsuraAccent,
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Cover(
                        url = item.cover,
                        contentDescription = item.title,
                        modifier = Modifier
                            .height(176.dp)
                            .aspectRatio(2f / 3f)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(8.dp)),
                    )
                }
            }
        }

        if (items.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(items.size) { index ->
                    val selected = pagerState.currentPage == index
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(if (selected) 18.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (selected) AsuraPurple else Color.White.copy(alpha = 0.25f)),
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    icon: ImageVector,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 14.dp, end = 8.dp, top = 14.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AsuraPurple,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel, color = AsuraAccent, fontSize = 12.sp)
                Spacer(Modifier.width(2.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = AsuraAccent,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun PopularRankRow(
    rank: Int,
    item: SeriesSummary,
    onClick: () -> Unit,
) {
    val rankBg = when (rank) {
        1 -> AsuraGold
        2 -> Color(0xFFD4D4D8)
        3 -> Color(0xFFD97706)
        else -> AsuraSurfaceHigh
    }
    val rankText = if (rank <= 3) Color(0xFF13111A) else AsuraTextMuted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(rankBg)
                .border(
                    width = 1.dp,
                    color = if (rank <= 3) Color.Transparent else AsuraOutline,
                    shape = RoundedCornerShape(6.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = rank.toString(),
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                color = rankText,
            )
        }
        Spacer(Modifier.width(10.dp))
        Cover(
            url = item.cover,
            contentDescription = item.title,
            modifier = Modifier
                .size(width = 46.dp, height = 64.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.genres.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.genres.take(3).joinToString(", "),
                    style = MaterialTheme.typography.labelSmall,
                    color = AsuraTextSubtle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (item.rating > 0.0) {
                Spacer(Modifier.height(3.dp))
                RatingStars(item.rating)
            }
        }
    }
}

@Composable
private fun EditorsPickCard(
    item: SeriesSummary,
    onClick: () -> Unit,
) {
    val synopsis = remember(item.description) { stripHtml(item.description) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(AsuraPurple.copy(alpha = 0.14f))
            .border(1.dp, AsuraPurple.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        Text(
            text = "EDITOR'S PICK",
            fontSize = 10.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
            color = AsuraAccent,
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Cover(
                url = item.cover,
                contentDescription = item.title,
                modifier = Modifier
                    .size(width = 56.dp, height = 80.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (synopsis.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = synopsis,
                        style = MaterialTheme.typography.bodySmall,
                        color = AsuraTextMuted,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun LatestUpdateCard(
    item: LatestSeriesUpdate,
    readChapters: Set<Double>,
    onOpenSeries: () -> Unit,
    onOpenChapter: (LatestChapterEntry) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline.copy(alpha = 0.8f), RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenSeries)
            .padding(10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(width = 76.dp, height = 110.dp)
                .clip(RoundedCornerShape(6.dp)),
        ) {
            Cover(
                url = item.cover,
                contentDescription = item.title,
                modifier = Modifier.fillMaxSize(),
            )
            TypeBadge(
                type = item.type,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp),
            )
            if (item.isPinned) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .background(AsuraPurple, CircleShape)
                        .padding(3.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.PushPin,
                        contentDescription = "Pinned",
                        tint = Color.White,
                        modifier = Modifier.size(10.dp),
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))

            item.chapters.forEach { chapter ->
                val isRead = chapter.number in readChapters
                val relative = formatRelativeTime(chapter.publishedAt).ifBlank { chapter.timeAgo.orEmpty() }
                val countdown = if (chapter.isPremium) formatCountdown(chapter.earlyAccessUntil) else null

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (isRead) Color.White.copy(alpha = 0.02f) else AsuraSurfaceHigh.copy(alpha = 0.65f),
                        )
                        .clickable { onOpenChapter(chapter) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isRead) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Read",
                            tint = AsuraPurple.copy(alpha = 0.7f),
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    } else if (chapter.isPremium) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Early access",
                            tint = AsuraHiatus,
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    }

                    Text(
                        text = chapter.number.chapterLabel(),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isRead) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (isRead) AsuraTextSubtle else Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )

                    Text(
                        text = countdown ?: relative,
                        fontSize = 11.sp,
                        color = if (countdown != null) AsuraHiatus else AsuraTextSubtle,
                        maxLines = 1,
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
