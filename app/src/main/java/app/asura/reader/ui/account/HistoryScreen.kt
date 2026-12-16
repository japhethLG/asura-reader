package app.asura.reader.ui.account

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.HistoryEntry
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.util.formatRelativeTime
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onBack: () -> Unit,
    onOpenSeries: (String) -> Unit,
    onResumeChapter: (Long, Double) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var items by remember { mutableStateOf<List<HistoryEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var refreshing by remember { mutableStateOf(false) }

    fun load(isRefresh: Boolean = false) {
        scope.launch {
            if (isRefresh) refreshing = true else loading = true
            items = runCatching { Graph.repo.readingHistory() }.getOrDefault(emptyList())
            loading = false
            refreshing = false
        }
    }

    LaunchedEffect(Unit) { load() }

    ScreenScaffold(
        title = "Reading History",
        purpleHeader = true,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            loading && items.isEmpty() -> LoadingState(Modifier.padding(padding))
            items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = null,
                            tint = AsuraTextSubtle,
                            modifier = Modifier.size(44.dp),
                        )
                        Text("No reading history yet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(
                            "Chapters you read here or on asurascans.com will appear in this list.",
                            color = AsuraTextMuted,
                            fontSize = 13.sp,
                        )
                    }
                }
            }
            else -> {
                PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = { load(isRefresh = true) },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(items, key = { "${it.slug}-${it.id}" }) { entry ->
                            HistoryCard(
                                entry = entry,
                                onOpenSeries = { if (entry.slug.isNotBlank()) onOpenSeries(entry.slug) },
                                onResume = {
                                    scope.launch {
                                        val local = if (entry.seriesId > 0L) {
                                            Graph.store.series(entry.seriesId)
                                        } else {
                                            Graph.store.seriesBySlug(entry.slug)
                                        }
                                        if (local != null && entry.chapterNumber > 0.0) {
                                            onResumeChapter(local.id, entry.chapterNumber)
                                        } else if (entry.slug.isNotBlank()) {
                                            val fetched = runCatching { Graph.repo.fetchAndStore(entry.slug) }.getOrNull()
                                            if (fetched != null && entry.chapterNumber > 0.0) {
                                                onResumeChapter(fetched.id, entry.chapterNumber)
                                            } else {
                                                onOpenSeries(entry.slug)
                                            }
                                        }
                                    }
                                },
                                onDelete = {
                                    scope.launch {
                                        items = items.filterNot { it.slug == entry.slug && it.id == entry.id }
                                        runCatching { Graph.repo.deleteHistoryItem(entry) }
                                        snackbarHostState.showSnackbar("Removed from history")
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    entry: HistoryEntry,
    onOpenSeries: () -> Unit,
    onResume: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenSeries)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = entry.cover,
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(58.dp)
                .aspectRatio(0.72f)
                .clip(RoundedCornerShape(8.dp)),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = entry.title,
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (entry.chapterNumber > 0.0) {
                Text(
                    text = buildString {
                        append(entry.chapterNumber.chapterLabel())
                        entry.chapterTitle?.takeIf { it.isNotBlank() }?.let { append(" — $it") }
                    },
                    color = AsuraAccent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val whenText = entry.readAt?.let { formatRelativeTime(it) }?.takeIf { it.isNotBlank() }
                ?: if (entry.readAtMillis > 0L) formatMillisAgo(entry.readAtMillis) else ""
            if (whenText.isNotBlank()) {
                Text(whenText, color = AsuraTextSubtle, fontSize = 11.sp)
            }
            Spacer(Modifier.height(2.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Button(
                    onClick = onResume,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp),
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Resume", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Default.DeleteOutline,
                contentDescription = "Remove from history",
                tint = AsuraTextSubtle,
            )
        }
    }
}

private fun formatMillisAgo(millis: Long): String {
    val diff = (System.currentTimeMillis() - millis).coerceAtLeast(0L) / 1000L
    return when {
        diff < 60 -> "Just now"
        diff < 3600 -> "${diff / 60}m ago"
        diff < 86400 -> "${diff / 3600}h ago"
        else -> "${diff / 86400}d ago"
    }
}
