package app.asura.reader.ui.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.local.LibraryItem
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.common.EmptyState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.appViewModel

@Composable
fun LibraryScreen(
    onOpenSeries: (Long) -> Unit,
    onBrowse: () -> Unit,
    onCheckUpdates: () -> Unit = {},
    hasUpdate: Boolean = false,
) {
    val viewModel: LibraryViewModel = appViewModel { LibraryViewModel() }
    val items by viewModel.items.collectAsStateWithLifecycle()

    ScreenScaffold(
        title = "Library",
        actions = {
            IconButton(onClick = onCheckUpdates) {
                Icon(
                    imageVector = Icons.Default.SystemUpdate,
                    contentDescription = "Check for updates",
                    tint = if (hasUpdate) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        },
    ) { padding ->
        if (items.isEmpty()) {
            EmptyState(
                title = "Nothing followed yet",
                message = "Follow a series and it will live here, ready to read online or download for later.",
                modifier = Modifier.padding(padding),
            ) {
                Button(onClick = onBrowse) { Text("Browse series") }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 128.dp),
                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.padding(padding),
            ) {
                items(items, key = { it.series.id }) { item ->
                    LibraryCard(item = item, onClick = { onOpenSeries(item.series.id) })
                }
            }
        }
    }
}

@Composable
private fun LibraryCard(item: LibraryItem, onClick: () -> Unit) {
    val readChapter = item.readChapter
    val subtitle = when {
        item.downloadedChapters > 0 -> "${item.downloadedChapters} downloaded"
        readChapter != null -> "Ch. ${readChapter.chapterKey()} · ${item.series.chapterCount} total"
        else -> "${item.series.chapterCount} chapters"
    }

    Column(modifier = Modifier.clickable(onClick = onClick)) {
        Cover(
            url = item.series.cover,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(8.dp)),
            contentDescription = item.series.title,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = item.series.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
