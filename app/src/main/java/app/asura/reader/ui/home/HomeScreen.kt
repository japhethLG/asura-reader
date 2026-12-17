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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.remote.LatestChapterEntry
import app.asura.reader.data.remote.LatestSeriesUpdate
import app.asura.reader.data.remote.SeriesSummary
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.common.AsuraSiteLogo
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.ErrorState
import app.asura.reader.ui.common.HomeFeatureDiscoveryBanner
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.RatingPill
import app.asura.reader.ui.common.RatingStars
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.TrendingSeriesCard
import app.asura.reader.ui.common.TypeBadge
import app.asura.reader.ui.common.appViewModel
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraBg
import app.asura.reader.ui.theme.AsuraCompleted
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraHiatus
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSection
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.util.formatCountdown
import app.asura.reader.util.formatRating
import app.asura.reader.util.formatRelativeTime
import app.asura.reader.util.stripHtml
import kotlin.math.absoluteValue
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    onOpenSeries: (String) -> Unit,
    onOpenChapter: (Long, Double) -> Unit,
    onSearch: () -> Unit,
    onBrowsePopular: () -> Unit,
    onOpenSettings: () -> Unit = {},
    hasUpdate: Boolean = false,
    showFeatureBanner: Boolean = false,
    onOpenFeatureShowcase: () -> Unit = {},
    onDismissFeatureBanner: () -> Unit = {},
) {
    val viewModel: HomeViewModel = appViewModel { HomeViewModel() }
    val readBySlug by viewModel.readChaptersBySlug.collectAsStateWithLifecycle()
    val unlockedBySlug by viewModel.unlockedChaptersBySlug.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel.notice) {
        val message = viewModel.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearNotice()
    }

    ScreenScaffold(
        title = "Asura Scans",
        purpleHeader = true,
        titleContent = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsuraSiteLogo()
                Text(
                    text = "Asura Scans",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 18.sp,
                    color = Color.White,
                )
            }
        },
        actions = {
            IconButton(onClick = onSearch) {
                Icon(Icons.Default.Search, contentDescription = "Search catalog", tint = Color.White)
            }
            app.asura.reader.ui.account.AccountHeaderButton(
                onClick = onOpenSettings,
                hasUpdate = hasUpdate,
            )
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
                        contentPadding = PaddingValues(bottom = 24.dp),
                    ) {
                        // 1. Hero Coverflow Carousel (matching HeroCarouselEmbla)
                        if (feed.hero.isNotEmpty()) {
                            item(key = "hero") {
                                HeroCoverflowCarousel(
                                    items = feed.hero.take(12),
                                    onOpenSeries = onOpenSeries,
                                )
                            }
                        }

                        // Non-blocking What's New / Feature Discovery banner for existing users
                        if (showFeatureBanner) {
                            item(key = "feature-discovery-banner") {
                                HomeFeatureDiscoveryBanner(
                                    onExplore = onOpenFeatureShowcase,
                                    onDismiss = onDismissFeatureBanner,
                                )
                            }
                        }

                        // 2. Trending Comics band (matching TrendingSection bg-[#1D1B22])
                        if (feed.trending.isNotEmpty()) {
                            item(key = "trending-band") {
                                Spacer(Modifier.height(10.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(AsuraSection)
                                        .background(
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    AsuraPurple.copy(alpha = 0.09f),
                                                    Color.Transparent,
                                                ),
                                            ),
                                        )
                                        .padding(vertical = 14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(AsuraPurple.copy(alpha = 0.18f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Star,
                                                contentDescription = null,
                                                tint = AsuraPurple,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Trending Comics",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = onBrowsePopular,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Text("All Comics", color = AsuraAccent, fontSize = 12.sp)
                                            Spacer(Modifier.width(2.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = null,
                                                tint = AsuraAccent,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }

                                    Spacer(Modifier.height(10.dp))

                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 14.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(feed.trending, key = { "tr-${it.id}" }) { item ->
                                            TrendingSeriesCard(
                                                summary = item,
                                                onClick = { onOpenSeries(item.slug) },
                                                modifier = Modifier.width(118.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 3. Latest Updates band (ABOVE Popular on mobile, matching asurascans.com!)
                        if (visibleUpdates.isNotEmpty()) {
                            item(key = "latest-header") {
                                Spacer(Modifier.height(12.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(AsuraSection)
                                        .padding(top = 14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Latest Updates",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.weight(1f),
                                        )
                                        TextButton(
                                            onClick = onSearch,
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        ) {
                                            Text("View All", color = AsuraAccent, fontSize = 12.sp)
                                            Spacer(Modifier.width(2.dp))
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                                contentDescription = null,
                                                tint = AsuraAccent,
                                                modifier = Modifier.size(14.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.dp)
                                            .background(
                                                Brush.horizontalGradient(
                                                    colors = listOf(Color.Transparent, AsuraOutline, Color.Transparent),
                                                ),
                                            ),
                                    )
                                }
                            }

                            items(visibleUpdates, key = { "lu-${it.slug}" }) { update ->
                                LatestUpdateRow(
                                    item = update,
                                    readChapters = readBySlug[update.slug].orEmpty(),
                                    unlockedChapters = unlockedBySlug[update.slug].orEmpty(),
                                    onOpenSeries = { onOpenSeries(update.slug) },
                                    onOpenChapter = { chapter ->
                                        viewModel.openChapterDirect(
                                            slug = update.slug,
                                            chapterNumber = chapter.number,
                                            onReady = onOpenChapter,
                                        )
                                    },
                                )
                            }

                            if (viewModel.latestVisibleCount < feed.latestUpdates.size) {
                                item(key = "latest-more") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(AsuraSection)
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        OutlinedButton(
                                            onClick = viewModel::showMoreLatest,
                                            modifier = Modifier.fillMaxWidth(),
                                            shape = RoundedCornerShape(6.dp),
                                        ) {
                                            Text("Load more updates", color = Color.White)
                                        }
                                    }
                                }
                            }
                        }

                        // 4. Popular Rankings (Weekly / Monthly / All Time) + Editor's Pick
                        if (popularItems.isNotEmpty() || feed.editorsPick != null) {
                            item(key = "popular-section") {
                                Spacer(Modifier.height(12.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(AsuraSection)
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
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
                                        Spacer(Modifier.height(10.dp))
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
                                            HorizontalDivider(color = AsuraOutline.copy(alpha = 0.6f))
                                        }
                                    }

                                    feed.editorsPick?.let { pick ->
                                        Spacer(Modifier.height(14.dp))
                                        EditorsPickCard(
                                            item = pick,
                                            onClick = { onOpenSeries(pick.slug) },
                                        )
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

/**
 * Multi-card coverflow carousel matching HeroCarouselEmbla on asurascans.com:
 * full-bleed blurred backdrop of the active comic with centered vertical poster + peeking neighbors.
 */
@Composable
private fun HeroCoverflowCarousel(
    items: List<SeriesSummary>,
    onOpenSeries: (String) -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { items.size })
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    val posterWidth = 172.dp
    val sidePadding = ((screenWidthDp - 172) / 2).coerceAtLeast(36).dp

    LaunchedEffect(pagerState.pageCount) {
        if (pagerState.pageCount <= 1) return@LaunchedEffect
        while (true) {
            delay(5_500)
            if (!pagerState.isScrollInProgress) {
                val next = (pagerState.currentPage + 1) % pagerState.pageCount
                pagerState.animateScrollToPage(next)
            }
        }
    }

    val activeItem = items.getOrNull(pagerState.currentPage) ?: items.first()

    Box(modifier = Modifier.fillMaxWidth().height(292.dp)) {
        // Blurred active cover backdrop + dark scrim + fade into page bg
        Cover(
            url = activeItem.cover,
            modifier = Modifier
                .fillMaxSize()
                .blur(20.dp)
                .alpha(0.65f),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f)),
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, AsuraBg),
                    ),
                ),
        )

        Column(
            modifier = Modifier.fillMaxSize().padding(top = 16.dp, bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalPager(
                state = pagerState,
                contentPadding = PaddingValues(horizontal = sidePadding),
                pageSpacing = 12.dp,
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) { page ->
                val item = items[page]
                val pageOffset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction)
                    .absoluteValue
                    .coerceIn(0f, 1f)
                val scale = lerp(0.86f, 1f, 1f - pageOffset)
                val alpha = lerp(0.65f, 1f, 1f - pageOffset)

                Box(
                    modifier = Modifier
                        .width(posterWidth)
                        .aspectRatio(2f / 3f)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .border(
                            width = if (pageOffset < 0.25f) 1.5.dp else 1.dp,
                            color = if (pageOffset < 0.25f) AsuraPurple.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                        )
                        .clickable { onOpenSeries(item.slug) },
                ) {
                    Cover(
                        url = item.cover,
                        contentDescription = item.title,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Top-left gold star rating pill (exact match to HeroCarouselEmbla)
                    if (item.rating > 0.0) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(7.dp)
                                .background(Color.Black.copy(alpha = 0.8f), RoundedCornerShape(5.dp))
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = AsuraGold,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = formatRating(item.rating),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }

                    // Bottom gradient + bold white title
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.55f),
                                        Color.Black.copy(alpha = 0.9f),
                                    ),
                                ),
                            )
                            .padding(start = 8.dp, end = 8.dp, top = 28.dp, bottom = 9.dp),
                    ) {
                        Text(
                            text = item.title,
                            color = Color.White,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            // Compact dots
            if (items.size > 1) {
                Spacer(Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    repeat(items.size) { index ->
                        val selected = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 2.5.dp)
                                .height(5.dp)
                                .width(if (selected) 16.dp else 5.dp)
                                .clip(CircleShape)
                                .background(if (selected) AsuraPurple else Color.White.copy(alpha = 0.3f)),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Latest Updates row matching LatestUpdates.js (`grid-cols-12 py-4 border-b border-[#312f40]`):
 * 3:4 cover on left, single-line bold title, and 3 clean compact chapter rows without heavy pill boxes.
 */
@Composable
private fun LatestUpdateRow(
    item: LatestSeriesUpdate,
    readChapters: Set<Double>,
    unlockedChapters: Set<Double>,
    onOpenSeries: () -> Unit,
    onOpenChapter: (LatestChapterEntry) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AsuraSection),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenSeries)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier
                    .width(82.dp)
                    .aspectRatio(3f / 4f)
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
                if (item.rating > 0.0) {
                    RatingPill(
                        rating = item.rating,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp),
                    )
                }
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
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(6.dp))

                item.chapters.forEach { chapter ->
                    val isRead = chapter.number in readChapters
                    val effectivelyLocked = chapter.isPremium && chapter.number !in unlockedChapters
                    val relative = formatRelativeTime(chapter.publishedAt).ifBlank { chapter.timeAgo.orEmpty() }
                    val countdown = if (effectivelyLocked) formatCountdown(chapter.earlyAccessUntil) else null

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .clickable { onOpenChapter(chapter) }
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Uniform 18dp status badge for all chapter states with distinct semantic colors:
                        // Green = Read, Amber = Locked/Early Access, Purple = New/Unread.
                        val (badgeBg, badgeIcon, badgeTint, badgeDesc) = when {
                            isRead -> Quad(
                                AsuraCompleted.copy(alpha = 0.16f),
                                Icons.Default.CheckCircle,
                                AsuraCompleted,
                                "Read",
                            )
                            effectivelyLocked -> Quad(
                                AsuraHiatus.copy(alpha = 0.16f),
                                Icons.Default.Lock,
                                AsuraHiatus,
                                "Early access",
                            )
                            else -> Quad(
                                AsuraPurple.copy(alpha = 0.24f),
                                Icons.Default.NewReleases,
                                AsuraAccent,
                                "New chapter",
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .background(badgeBg, RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = badgeIcon,
                                contentDescription = badgeDesc,
                                tint = badgeTint,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                        Spacer(Modifier.width(7.dp))

                        Text(
                            text = chapter.number.chapterLabel(),
                            fontSize = 13.sp,
                            fontWeight = if (isRead) FontWeight.Normal else FontWeight.Medium,
                            color = if (isRead) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.92f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )

                        Text(
                            text = countdown ?: relative,
                            fontSize = 11.sp,
                            color = if (countdown != null) AsuraHiatus else Color.White.copy(alpha = 0.55f),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        HorizontalDivider(
            color = AsuraOutline,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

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
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "EDITOR'S PICK",
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = AsuraAccent,
            )
            if (item.rating > 0.0) {
                RatingPill(rating = item.rating)
            }
        }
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
