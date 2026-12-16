package app.asura.reader.ui.browse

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
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.remote.BrowseFilter
import app.asura.reader.data.remote.GenreRef
import app.asura.reader.ui.common.EmptyState
import app.asura.reader.ui.common.ErrorState
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.SeriesCard
import app.asura.reader.ui.common.appViewModel
import app.asura.reader.ui.theme.AsuraAccent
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
) {
    val viewModel: BrowseViewModel = appViewModel { BrowseViewModel() }
    val gridState = rememberLazyGridState()
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val searchFocus = remember { FocusRequester() }
    var showFilters by remember { mutableStateOf(false) }

    val filter = viewModel.filter
    val visible = viewModel.items
    val errorMessage = viewModel.error
    val showScrollTop by remember { derivedStateOf { gridState.firstVisibleItemIndex >= 6 } }

    LaunchedEffect(preset) {
        if (preset != null) {
            if (preset.sort != null || preset.genreName != null) {
                viewModel.applyPreset(preset)
                gridState.scrollToItem(0)
            }
            if (preset.focusSearch) {
                runCatching { searchFocus.requestFocus() }
            }
            onConsumePreset()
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
        actions = {
            IconButton(onClick = { showFilters = true }) {
                if (filter.activeFilterCount > 0) {
                    BadgedBox(
                        badge = {
                            Badge(containerColor = AsuraPurple, contentColor = Color.White) {
                                Text(filter.activeFilterCount.toString())
                            }
                        },
                    ) {
                        Icon(Icons.Default.FilterList, contentDescription = "Filters")
                    }
                } else {
                    Icon(Icons.Default.FilterList, contentDescription = "Filters")
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Search field matching website styling
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = viewModel::onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .focusRequester(searchFocus),
                    placeholder = { Text("Search comics…", color = AsuraTextSubtle) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AsuraTextSubtle) },
                    trailingIcon = {
                        if (filter.query.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear search")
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
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                )

                // Sort options row + Asc/Desc direction toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BrowseViewModel.Sort.entries.forEach { option ->
                        val selected = filter.sort == option.param
                        FilterChip(
                            selected = selected,
                            onClick = { viewModel.selectSort(option) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AsuraPurple,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White,
                                containerColor = AsuraSurface,
                                labelColor = AsuraTextMuted,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = AsuraOutline,
                            ),
                            label = { Text(option.label, fontSize = 12.sp) },
                            trailingIcon = if (selected) {
                                {
                                    Icon(
                                        imageVector = if (filter.order == "desc") {
                                            Icons.Default.ArrowDownward
                                        } else {
                                            Icons.Default.ArrowUpward
                                        },
                                        contentDescription = if (filter.order == "desc") "Descending" else "Ascending",
                                        modifier = Modifier.size(15.dp),
                                        tint = Color.White,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                }

                // Active filters bar + result count
                if (filter.activeFilterCount > 0 || viewModel.totalCount > 0) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (viewModel.totalCount > 0 && !viewModel.loading) {
                            Text(
                                text = "${viewModel.totalCount} series",
                                style = MaterialTheme.typography.labelSmall,
                                color = AsuraTextSubtle,
                                modifier = Modifier.padding(end = 4.dp),
                            )
                        }
                        if (filter.status != "all") {
                            ActiveFilterChip(
                                label = "Status: ${filter.status.replaceFirstChar { it.uppercase() }}",
                                onRemove = viewModel::clearStatus,
                            )
                        }
                        if (filter.type != "all") {
                            ActiveFilterChip(
                                label = "Type: ${filter.type.replaceFirstChar { it.uppercase() }}",
                                onRemove = viewModel::clearType,
                            )
                        }
                        filter.minChapters?.let { min ->
                            ActiveFilterChip(
                                label = "$min+ ch.",
                                onRemove = viewModel::clearMinChapters,
                            )
                        }
                        filter.genres.forEach { slug ->
                            ActiveFilterChip(
                                label = viewModel.genreName(slug),
                                onRemove = { viewModel.removeGenre(slug) },
                            )
                        }
                        if (filter.activeFilterCount > 1) {
                            TextButton(
                                onClick = viewModel::clearAllFilters,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            ) {
                                Text("Reset", fontSize = 12.sp, color = AsuraAccent)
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
                            columns = GridCells.Adaptive(minSize = 122.dp),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 28.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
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

    if (showFilters) {
        BrowseFilterSheet(
            current = filter,
            availableGenres = viewModel.availableGenres,
            onDismiss = { showFilters = false },
            onApply = { status, type, genres, minChapters ->
                showFilters = false
                viewModel.applyFilters(status, type, genres, minChapters)
                scope.launch { gridState.scrollToItem(0) }
            },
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
private fun BrowseFilterSheet(
    current: BrowseFilter,
    availableGenres: List<GenreRef>,
    onDismiss: () -> Unit,
    onApply: (status: String, type: String, genres: Set<String>, minChapters: Int?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var status by remember(current) { mutableStateOf(current.status) }
    var type by remember(current) { mutableStateOf(current.type) }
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
                    text = "Filter Series",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {
                        status = "all"
                        type = "all"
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
                FilterSectionLabel("Status")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BrowseViewModel.StatusOption.entries.forEach { option ->
                        SheetChoiceChip(
                            label = option.label,
                            selected = status == option.value,
                            onClick = { status = option.value },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                FilterSectionLabel("Type")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BrowseViewModel.TypeOption.entries.forEach { option ->
                        SheetChoiceChip(
                            label = option.label,
                            selected = type == option.value,
                            onClick = { type = option.value },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                FilterSectionLabel("Minimum Chapters")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    BrowseViewModel.MIN_CHAPTER_OPTIONS.forEach { (value, label) ->
                        SheetChoiceChip(
                            label = label,
                            selected = minChapters == value,
                            onClick = { minChapters = value },
                        )
                    }
                }

                if (availableGenres.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    FilterSectionLabel(
                        if (genres.isEmpty()) "Genres" else "Genres (${genres.size} selected)",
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
                    onClick = { onApply(status, type, genres, minChapters) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(8.dp),
                ) {
                    Text("Apply Filters")
                }
            }
        }
    }
}

@Composable
private fun FilterSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

@Composable
private fun SheetChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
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
