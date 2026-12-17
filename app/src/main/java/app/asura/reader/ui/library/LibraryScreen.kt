package app.asura.reader.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.local.LibraryItem
import app.asura.reader.data.local.ReadingStatus
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.EmptyState
import app.asura.reader.ui.common.RatingPill
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.TypeBadge
import app.asura.reader.ui.common.appViewModel
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.util.formatRating

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenSeries: (Long) -> Unit,
    onResumeChapter: (Long, Double) -> Unit = { id, _ -> onOpenSeries(id) },
    onBrowse: () -> Unit,
    onOpenSettings: () -> Unit = {},
    hasUpdate: Boolean = false,
) {
    val viewModel: LibraryViewModel = appViewModel { LibraryViewModel() }
    val rawItems by viewModel.items.collectAsStateWithLifecycle()
    val recent by viewModel.recentReading.collectAsStateWithLifecycle()
    val visible = remember(rawItems, viewModel.query, viewModel.sort, viewModel.filter, viewModel.statusFilter) {
        viewModel.applyFilterAndSort(rawItems)
    }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel.notice) {
        val message = viewModel.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearNotice()
    }

    ScreenScaffold(
        title = "Library",
        purpleHeader = true,
        showLogo = true,
        actions = {
            if (rawItems.isNotEmpty()) {
                IconButton(onClick = viewModel::refreshAll, enabled = !viewModel.refreshing) {
                    Icon(Icons.Default.Refresh, contentDescription = "Check for new chapters", tint = Color.White)
                }
            }
            app.asura.reader.ui.account.AccountHeaderButton(
                onClick = onOpenSettings,
                hasUpdate = hasUpdate,
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            if (rawItems.isEmpty() && recent.isEmpty()) {
                EmptyState(
                    title = "Nothing in your library yet",
                    message = "Add series to your Library or start reading a chapter — your progress and offline downloads will show up here.",
                ) {
                    Button(onClick = onBrowse) { Text("Browse comics") }
                }
            } else {
                PullToRefreshBox(
                    isRefreshing = viewModel.refreshing,
                    onRefresh = viewModel::refreshAll,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 122.dp),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 28.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        // Continue Reading horizontal strip
                        if (recent.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "continue-section") {
                                Column {
                                    Text(
                                        text = "Continue Reading",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(bottom = 8.dp),
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        items(recent, key = { "rec-${it.series.id}" }) { item ->
                                            ContinueReadingCard(
                                                item = item,
                                                onOpenSeries = { onOpenSeries(item.series.id) },
                                                onResume = {
                                                    val ch = item.readChapter
                                                    if (ch != null) {
                                                        onResumeChapter(item.series.id, ch)
                                                    } else {
                                                        onOpenSeries(item.series.id)
                                                    }
                                                },
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                }
                            }
                        }

                        if (rawItems.isNotEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }, key = "library-controls") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Followed (${rawItems.size})",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }

                                    if (rawItems.size >= 4) {
                                        OutlinedTextField(
                                            value = viewModel.query,
                                            onValueChange = viewModel::onQueryChange,
                                            modifier = Modifier.fillMaxWidth(),
                                            placeholder = { Text("Filter library…", fontSize = 13.sp, color = AsuraTextSubtle) },
                                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AsuraTextSubtle) },
                                            trailingIcon = {
                                                if (viewModel.query.isNotEmpty()) {
                                                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                                                        Icon(Icons.Default.Close, contentDescription = "Clear")
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(10.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedContainerColor = AsuraSurface,
                                                unfocusedContainerColor = AsuraSurface,
                                                focusedBorderColor = AsuraPurple,
                                                unfocusedBorderColor = AsuraOutline,
                                            ),
                                        )
                                    }

                                    // Reading status filter bar (All / Reading / Plan to Read / On Hold / Completed / Dropped)
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        val allStatusSelected = viewModel.statusFilter == null
                                        FilterChip(
                                            selected = allStatusSelected,
                                            onClick = { viewModel.selectStatusFilter(null) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = AsuraPurple,
                                                selectedLabelColor = Color.White,
                                                containerColor = AsuraSurface,
                                                labelColor = AsuraTextMuted,
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = allStatusSelected,
                                                borderColor = AsuraOutline,
                                            ),
                                            label = { Text("All Statuses", fontSize = 11.5.sp) },
                                        )
                                        ReadingStatus.entries.forEach { st ->
                                            val selected = viewModel.statusFilter == st
                                            val count = rawItems.count { it.series.readingStatus == st.key }
                                            FilterChip(
                                                selected = selected,
                                                onClick = { viewModel.selectStatusFilter(if (selected) null else st) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = AsuraPurple,
                                                    selectedLabelColor = Color.White,
                                                    containerColor = AsuraSurface,
                                                    labelColor = AsuraTextMuted,
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = selected,
                                                    borderColor = AsuraOutline,
                                                ),
                                                label = {
                                                    Text(
                                                        text = if (count > 0) "${st.label} ($count)" else st.label,
                                                        fontSize = 11.5.sp,
                                                    )
                                                },
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        LibraryViewModel.Filter.entries.forEach { option ->
                                            val selected = viewModel.filter == option
                                            FilterChip(
                                                selected = selected,
                                                onClick = { viewModel.selectFilter(option) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = AsuraPurple,
                                                    selectedLabelColor = Color.White,
                                                    containerColor = AsuraSurface,
                                                    labelColor = AsuraTextMuted,
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = selected,
                                                    borderColor = AsuraOutline,
                                                ),
                                                label = { Text(option.label, fontSize = 12.sp) },
                                            )
                                        }
                                        Spacer(Modifier.width(4.dp))
                                        LibraryViewModel.Sort.entries.forEach { option ->
                                            val selected = viewModel.sort == option
                                            FilterChip(
                                                selected = selected,
                                                onClick = { viewModel.selectSort(option) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = AsuraPurple.copy(alpha = 0.25f),
                                                    selectedLabelColor = AsuraAccent,
                                                    containerColor = AsuraSurface,
                                                    labelColor = AsuraTextSubtle,
                                                ),
                                                border = FilterChipDefaults.filterChipBorder(
                                                    enabled = true,
                                                    selected = selected,
                                                    borderColor = if (selected) AsuraPurple else AsuraOutline,
                                                ),
                                                label = { Text(option.label, fontSize = 12.sp) },
                                            )
                                        }
                                    }
                                }
                            }

                            if (visible.isEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }, key = "lib-empty-filter") {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(28.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "No series match the current filter.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AsuraTextSubtle,
                                        )
                                    }
                                }
                            } else {
                                items(visible, key = { it.series.id }) { item ->
                                    LibraryCard(item = item, onClick = { onOpenSeries(item.series.id) })
                                }
                            }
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
private fun ContinueReadingCard(
    item: LibraryItem,
    onOpenSeries: () -> Unit,
    onResume: () -> Unit,
) {
    Row(
        modifier = Modifier
            .width(256.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
            .clickable(onClick = onOpenSeries)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Cover(
            url = item.series.cover,
            contentDescription = item.series.title,
            modifier = Modifier
                .size(width = 48.dp, height = 68.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.series.title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            val pctSuffix = if (item.readPercent in 1..99) " · ${item.readPercent}%" else ""
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = item.readChapter?.let { "Ch. ${it.chapterKey()} / ${item.series.chapterCount}$pctSuffix" }
                        ?: "${item.series.chapterCount} chapters",
                    style = MaterialTheme.typography.labelSmall,
                    color = AsuraAccent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (item.series.rating > 0.0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = AsuraGold,
                            modifier = Modifier.size(11.dp),
                        )
                        Text(
                            text = formatRating(item.series.rating),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (item.readPercent in 1..100) {
                Spacer(Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { (item.readPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)),
                    color = AsuraPurple,
                    trackColor = AsuraOutline,
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(AsuraPurple)
                .clickable(onClick = onResume),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "Resume reading",
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun LibraryCard(item: LibraryItem, onClick: () -> Unit) {
    val readChapter = item.readChapter
    val pctText = if (item.readPercent in 1..99) " · ${item.readPercent}%" else ""
    val subtitle = when {
        readChapter != null -> "Ch. ${readChapter.chapterKey()}$pctText / ${item.series.chapterCount}"
        else -> "${item.series.chapterCount} chapters"
    }
    val statusEnum = ReadingStatus.fromKey(item.series.readingStatus)

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp))
                .border(1.dp, AsuraOutline.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
        ) {
            Cover(
                url = item.series.cover,
                modifier = Modifier.fillMaxSize(),
                contentDescription = item.series.title,
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                        ),
                    ),
            )

            TypeBadge(
                type = item.series.type,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
            )

            if (item.unreadChapters > 0) {
                Text(
                    text = item.unreadChapters.toString(),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(AsuraPurple, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }

            val bottomBadgePad = if (item.readPercent in 1..99) 8.dp else 6.dp

            if (item.downloadedChapters > 0 || item.series.autoDownload) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 6.dp, bottom = bottomBadgePad),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (item.downloadedChapters > 0) {
                        Icon(
                            imageVector = Icons.Default.DownloadDone,
                            contentDescription = null,
                            tint = AsuraAccent,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "${item.downloadedChapters}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    if (item.series.autoDownload) {
                        Icon(
                            imageVector = Icons.Default.Autorenew,
                            contentDescription = "Auto-download enabled",
                            tint = AsuraGold,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }

            if (item.series.rating > 0.0) {
                RatingPill(
                    rating = item.series.rating,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 6.dp, bottom = bottomBadgePad),
                )
            }

            if (item.readPercent in 1..99) {
                LinearProgressIndicator(
                    progress = { (item.readPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .align(Alignment.BottomCenter),
                    color = AsuraPurple,
                    trackColor = Color.Black.copy(alpha = 0.45f),
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Text(
            text = item.series.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (statusEnum != ReadingStatus.Reading) "${statusEnum.label} · $subtitle" else subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = AsuraTextSubtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
