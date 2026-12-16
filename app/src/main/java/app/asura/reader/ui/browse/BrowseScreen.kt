package app.asura.reader.ui.browse

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.remote.BrowseFilter
import app.asura.reader.data.remote.GenreRef
import app.asura.reader.ui.common.EmptyState
import app.asura.reader.ui.common.ErrorState
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.SeriesCard
import app.asura.reader.ui.common.appViewModel
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraBg
import app.asura.reader.ui.theme.AsuraBrowseGradEnd
import app.asura.reader.ui.theme.AsuraBrowseGradStart
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    preset: BrowsePreset? = null,
    onConsumePreset: () -> Unit = {},
    onOpen: (String) -> Unit,
    onOpenSettings: () -> Unit = {},
) {
    val viewModel: BrowseViewModel = appViewModel { BrowseViewModel() }
    val gridState = rememberLazyGridState()
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val searchFocus = remember { FocusRequester() }
    var showGenresSheet by remember { mutableStateOf(false) }
    var filtersExpanded by remember { mutableStateOf(false) }
    var pendingSearchFocus by remember { mutableStateOf(false) }
    var statusMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }

    val filter = viewModel.filter
    val visible = viewModel.items
    val errorMessage = viewModel.error
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val showScrollTop by remember { derivedStateOf { gridState.firstVisibleItemIndex >= 6 } }

    LaunchedEffect(preset) {
        if (preset != null) {
            if (preset.sort != null || preset.genreName != null || preset.author != null || preset.artist != null) {
                viewModel.applyPreset(preset)
                gridState.scrollToItem(0)
            }
            if (preset.focusSearch) {
                filtersExpanded = true
                pendingSearchFocus = true
            }
            onConsumePreset()
        }
    }

    LaunchedEffect(filtersExpanded, pendingSearchFocus) {
        if (filtersExpanded && pendingSearchFocus) {
            pendingSearchFocus = false
            runCatching { searchFocus.requestFocus() }
        }
    }

    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (last >= viewModel.items.size - 6 && viewModel.items.isNotEmpty()) {
                    viewModel.loadMore()
                }
            }
    }

    ScreenScaffold(
        title = "Browse",
        purpleHeader = true,
        showLogo = true,
        actions = {
            app.asura.reader.ui.account.AccountHeaderButton(onClick = onOpenSettings)
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Collapsible purple gradient filter banner (`from-[#1a0e28] to-[#2a1046]`)
                val totalActiveFilters = filter.activeFilterCount + (if (filter.query.isNotBlank()) 1 else 0)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(AsuraBrowseGradStart, AsuraBrowseGradEnd),
                            ),
                        )
                        .border(1.dp, AsuraPurple.copy(alpha = 0.25f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { filtersExpanded = !filtersExpanded },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Browse Comics",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        if (viewModel.totalCount > 0 && !viewModel.loading) {
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${viewModel.totalCount}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                                modifier = Modifier
                                    .background(AsuraPurple.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (totalActiveFilters > 0) {
                            Text(
                                text = "Reset",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AsuraAccent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable {
                                        viewModel.onQueryChange("")
                                        viewModel.clearAllFilters()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (filtersExpanded || totalActiveFilters > 0) {
                                        AsuraPurple.copy(alpha = 0.28f)
                                    } else {
                                        AsuraBg.copy(alpha = 0.65f)
                                    },
                                )
                                .border(
                                    1.dp,
                                    if (filtersExpanded || totalActiveFilters > 0) AsuraPurple.copy(alpha = 0.6f) else AsuraOutline,
                                    RoundedCornerShape(6.dp),
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = AsuraAccent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (totalActiveFilters > 0 && !filtersExpanded) {
                                    "Filters ($totalActiveFilters)"
                                } else {
                                    "Filters"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                            Icon(
                                imageVector = if (filtersExpanded) {
                                    Icons.Default.KeyboardArrowUp
                                } else {
                                    Icons.Default.KeyboardArrowDown
                                },
                                contentDescription = if (filtersExpanded) "Collapse filters" else "Expand filters",
                                tint = AsuraAccent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = filtersExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut(),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = filter.query,
                                onValueChange = viewModel::onQueryChange,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(searchFocus),
                                placeholder = { Text("Search comics…", fontSize = 13.sp, color = AsuraTextSubtle) },
                                leadingIcon = {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = AsuraTextSubtle, modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    if (filter.query.isNotEmpty()) {
                                        IconButton(onClick = { viewModel.onQueryChange("") }) {
                                            Icon(Icons.Default.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(8.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = AsuraBg.copy(alpha = 0.85f),
                                    unfocusedContainerColor = AsuraBg.copy(alpha = 0.85f),
                                    focusedBorderColor = AsuraPurple,
                                    unfocusedBorderColor = AsuraOutline,
                                ),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    viewModel.submitSearch()
                                    keyboard?.hide()
                                }),
                            )

                            if (filter.query.isBlank() && recentSearches.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    recentSearches.forEach { q ->
                                        Row(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(AsuraBg.copy(alpha = 0.72f))
                                                .border(1.dp, AsuraOutline.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                                                .clickable {
                                                    viewModel.onQueryChange(q)
                                                    keyboard?.hide()
                                                }
                                                .padding(start = 8.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            Icon(Icons.Default.History, contentDescription = null, tint = AsuraTextSubtle, modifier = Modifier.size(13.dp))
                                            Text(q, fontSize = 11.5.sp, color = AsuraTextMuted, maxLines = 1)
                                            Icon(
                                                Icons.Default.Close,
                                                contentDescription = "Remove $q",
                                                tint = AsuraTextSubtle,
                                                modifier = Modifier
                                                    .size(13.dp)
                                                    .clickable { viewModel.deleteRecentSearch(q) },
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Clear",
                                        fontSize = 11.sp,
                                        color = AsuraAccent,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable { viewModel.clearRecentSearches() }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                    )
                                }
                            }

                            // Inline 2x2 dropdown filter grid matching BrowseFilters on mobile
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                InlineDropdownTrigger(
                                    label = "Genre",
                                    value = when {
                                        filter.genres.isEmpty() -> "All"
                                        filter.genres.size == 1 -> viewModel.genreName(filter.genres.first())
                                        else -> "${filter.genres.size} selected"
                                    },
                                    active = filter.genres.isNotEmpty() || filter.minChapters != null,
                                    onClick = { showGenresSheet = true },
                                    modifier = Modifier.weight(1f),
                                )

                                Box(modifier = Modifier.weight(1f)) {
                                    val currentStatus = BrowseViewModel.StatusOption.entries
                                        .firstOrNull { it.value == filter.status }?.label ?: "All"
                                    InlineDropdownTrigger(
                                        label = "Status",
                                        value = currentStatus,
                                        active = filter.status != "all",
                                        onClick = { statusMenu = true },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    DropdownMenu(
                                        expanded = statusMenu,
                                        onDismissRequest = { statusMenu = false },
                                        containerColor = AsuraSurface,
                                    ) {
                                        BrowseViewModel.StatusOption.entries.forEach { opt ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        opt.label,
                                                        color = if (filter.status == opt.value) AsuraAccent else Color.White,
                                                        fontWeight = if (filter.status == opt.value) FontWeight.Bold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    statusMenu = false
                                                    viewModel.selectStatus(opt.value)
                                                },
                                            )
                                        }
                                    }
                                }
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Box(modifier = Modifier.weight(1f)) {
                                    val currentType = BrowseViewModel.TypeOption.entries
                                        .firstOrNull { it.value == filter.type }?.label ?: "All"
                                    InlineDropdownTrigger(
                                        label = "Type",
                                        value = currentType,
                                        active = filter.type != "all",
                                        onClick = { typeMenu = true },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                    DropdownMenu(
                                        expanded = typeMenu,
                                        onDismissRequest = { typeMenu = false },
                                        containerColor = AsuraSurface,
                                    ) {
                                        BrowseViewModel.TypeOption.entries.forEach { opt ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        opt.label,
                                                        color = if (filter.type == opt.value) AsuraAccent else Color.White,
                                                        fontWeight = if (filter.type == opt.value) FontWeight.Bold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    typeMenu = false
                                                    viewModel.selectType(opt.value)
                                                },
                                            )
                                        }
                                    }
                                }

                                Box(modifier = Modifier.weight(1f)) {
                                    val currentSort = BrowseViewModel.Sort.entries
                                        .firstOrNull { it.param == filter.sort }?.label ?: "Latest Update"
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        InlineDropdownTrigger(
                                            label = "Order",
                                            value = currentSort,
                                            active = filter.sort != "latest",
                                            onClick = { sortMenu = true },
                                            modifier = Modifier.weight(1f),
                                        )
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(AsuraBg.copy(alpha = 0.78f))
                                                .border(1.dp, AsuraOutline, RoundedCornerShape(6.dp))
                                                .clickable { viewModel.toggleOrder() },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                imageVector = if (filter.order == "desc") {
                                                    Icons.Default.ArrowDownward
                                                } else {
                                                    Icons.Default.ArrowUpward
                                                },
                                                contentDescription = "Toggle sort direction",
                                                tint = AsuraAccent,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = sortMenu,
                                        onDismissRequest = { sortMenu = false },
                                        containerColor = AsuraSurface,
                                    ) {
                                        BrowseViewModel.Sort.entries.forEach { opt ->
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        opt.label,
                                                        color = if (filter.sort == opt.param) AsuraAccent else Color.White,
                                                        fontWeight = if (filter.sort == opt.param) FontWeight.Bold else FontWeight.Normal,
                                                    )
                                                },
                                                onClick = {
                                                    sortMenu = false
                                                    viewModel.selectSort(opt)
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Active filter chips remain visible even when collapsed so users can see & clear them in 1 tap
                    val hasActivePills = filter.query.isNotBlank() ||
                        filter.status != "all" ||
                        filter.type != "all" ||
                        filter.genres.isNotEmpty() ||
                        filter.author.isNotBlank() ||
                        filter.artist.isNotBlank() ||
                        filter.minChapters != null
                    if (hasActivePills) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (!filtersExpanded && filter.query.isNotBlank()) {
                                ActiveFilterChip(label = "\"${filter.query}\"", onRemove = { viewModel.onQueryChange("") })
                            }
                            if (!filtersExpanded && filter.status != "all") {
                                val stLabel = BrowseViewModel.StatusOption.entries
                                    .firstOrNull { it.value == filter.status }?.label ?: filter.status
                                ActiveFilterChip(label = "Status: $stLabel", onRemove = { viewModel.selectStatus("all") })
                            }
                            if (!filtersExpanded && filter.type != "all") {
                                val typeLabel = BrowseViewModel.TypeOption.entries
                                    .firstOrNull { it.value == filter.type }?.label ?: filter.type
                                ActiveFilterChip(label = "Type: $typeLabel", onRemove = { viewModel.selectType("all") })
                            }
                            if (filter.author.isNotBlank()) {
                                ActiveFilterChip(label = "Author: ${filter.author}", onRemove = viewModel::clearAuthor)
                            }
                            if (filter.artist.isNotBlank()) {
                                ActiveFilterChip(label = "Artist: ${filter.artist}", onRemove = viewModel::clearArtist)
                            }
                            filter.minChapters?.let { min ->
                                ActiveFilterChip(label = "$min+ ch.", onRemove = viewModel::clearMinChapters)
                            }
                            filter.genres.forEach { slug ->
                                ActiveFilterChip(
                                    label = viewModel.genreName(slug),
                                    onRemove = { viewModel.removeGenre(slug) },
                                )
                            }
                        }
                    }
                }

                when {
                    viewModel.loading && visible.isEmpty() -> LoadingState()
                    errorMessage != null && visible.isEmpty() -> ErrorState(errorMessage) { viewModel.reload() }
                    visible.isEmpty() -> EmptyState(
                        title = "No matching series",
                        message = if (filter.query.isNotBlank() || filter.activeFilterCount > 0) {
                            "Try adjusting your search or clearing some filters."
                        } else {
                            "The catalog came back empty. Pull to refresh."
                        },
                    ) {
                        if (filter.activeFilterCount > 0 || filter.query.isNotBlank()) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.onQueryChange("")
                                    viewModel.clearAllFilters()
                                },
                            ) {
                                Text("Clear all filters")
                            }
                        }
                    }

                    else -> PullToRefreshBox(
                        isRefreshing = viewModel.refreshing,
                        onRefresh = viewModel::refresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        LazyVerticalGrid(
                            state = gridState,
                            columns = GridCells.Adaptive(minSize = 118.dp),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            items(visible, key = { it.id }) { summary ->
                                SeriesCard(summary = summary, onClick = { onOpen(summary.slug) })
                            }
                            if (viewModel.loadingMore) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    Box(
                                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.dp,
                                            color = AsuraPurple,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showScrollTop) {
                SmallFloatingActionButton(
                    onClick = { scope.launch { gridState.animateScrollToItem(0) } },
                    containerColor = AsuraPurple,
                    contentColor = Color.White,
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Scroll to top")
                }
            }
        }
    }

    if (showGenresSheet) {
        GenreAndChaptersSheet(
            current = filter,
            availableGenres = viewModel.availableGenres,
            onDismiss = { showGenresSheet = false },
            onApply = { genres, minChapters ->
                showGenresSheet = false
                viewModel.applyFilters(filter.status, filter.type, genres, minChapters)
                scope.launch { gridState.scrollToItem(0) }
            },
        )
    }
}

@Composable
private fun InlineDropdownTrigger(
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (active) AsuraPurple.copy(alpha = 0.22f) else AsuraBg.copy(alpha = 0.78f))
            .border(
                1.dp,
                if (active) AsuraPurple else AsuraOutline,
                RoundedCornerShape(6.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "$label ",
            fontSize = 11.sp,
            color = AsuraTextSubtle,
            maxLines = 1,
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (active) Color.White else AsuraTextMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.Default.ArrowDropDown,
            contentDescription = null,
            tint = AsuraTextSubtle,
            modifier = Modifier.size(16.dp),
        )
    }
}

@Composable
private fun ActiveFilterChip(label: String, onRemove: () -> Unit) {
    InputChip(
        selected = true,
        onClick = onRemove,
        label = { Text(label, fontSize = 11.sp) },
        trailingIcon = {
            Icon(Icons.Default.Close, contentDescription = "Remove filter", modifier = Modifier.size(14.dp))
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun GenreAndChaptersSheet(
    current: BrowseFilter,
    availableGenres: List<GenreRef>,
    onDismiss: () -> Unit,
    onApply: (genres: Set<String>, minChapters: Int?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var genres by remember(current) { mutableStateOf(current.genres) }
    var minChapters by remember(current) { mutableStateOf(current.minChapters) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AsuraSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Genres & Length",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        genres = emptySet()
                        minChapters = null
                    },
                ) {
                    Text("Reset", color = AsuraAccent)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = "Minimum Chapters",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BrowseViewModel.MIN_CHAPTER_OPTIONS.forEach { (value, label) ->
                        val selected = minChapters == value
                        FilterChip(
                            selected = selected,
                            onClick = { minChapters = value },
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
                            label = { Text(label, fontSize = 12.sp) },
                        )
                    }
                }

                if (availableGenres.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = if (genres.isEmpty()) "Genres" else "Genres (${genres.size} selected)",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        availableGenres.forEach { genre ->
                            val selected = genre.slug in genres
                            Box(
                                modifier = Modifier
                                    .background(
                                        if (selected) AsuraPurple else AsuraSurfaceHigh,
                                        RoundedCornerShape(6.dp),
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) AsuraPurple else AsuraOutline,
                                        RoundedCornerShape(6.dp),
                                    )
                                    .clickable {
                                        genres = if (selected) genres - genre.slug else genres + genre.slug
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = genre.name,
                                    fontSize = 12.sp,
                                    color = if (selected) Color.White else AsuraTextMuted,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            HorizontalDivider(color = AsuraOutline)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = { onApply(genres, minChapters) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Apply")
                }
            }
        }
    }
}
