package app.asura.reader.ui.account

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.Graph
import app.asura.reader.data.local.LocalNotification
import app.asura.reader.data.remote.SiteNotification
import app.asura.reader.data.work.DynamicUpdatePlanner
import app.asura.reader.ui.common.EmptyState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraCompleted
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.util.formatRelativeTime
import kotlinx.coroutines.launch

private enum class NotificationFilter(val label: String) {
    All("All"),
    Unread("Unread"),
    Chapters("Chapters"),
    Social("Social"),
}

private data class UnifiedNotification(
    val key: String,
    val localId: Long? = null,
    val remoteId: String? = null,
    val kind: String,
    val title: String,
    val body: String,
    val seriesId: Long = 0L,
    val seriesSlug: String = "",
    val chapterNumber: Double? = null,
    val username: String = "",
    val isRead: Boolean,
    val timeLabel: String,
    val sortMillis: Long,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onOpenSeriesId: (Long) -> Unit,
    onOpenSeriesSlug: (String) -> Unit,
    onOpenChapter: (Long, Double) -> Unit,
    onOpenMessages: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val localItems by remember { Graph.repo.localNotifications() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    val remoteReadIds by Graph.repo.remoteNotificationReadIds.collectAsStateWithLifecycle()
    val remoteUnreadIds by Graph.repo.remoteNotificationUnreadIds.collectAsStateWithLifecycle()
    val remoteDismissedIds by Graph.repo.remoteNotificationDismissedIds.collectAsStateWithLifecycle()
    val session by Graph.accountPrefs.session.collectAsStateWithLifecycle()

    var remoteItems by remember { mutableStateOf<List<SiteNotification>>(emptyList()) }
    var refreshing by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(NotificationFilter.All) }

    fun refreshRemote() {
        scope.launch {
            refreshing = true
            remoteItems = if (session != null) Graph.repo.siteNotifications() else emptyList()
            refreshing = false
        }
    }

    LaunchedEffect(session?.username) { refreshRemote() }

    val visibleRemote = remember(remoteItems, remoteReadIds, remoteUnreadIds, remoteDismissedIds) {
        remoteItems
            .filter { it.id !in remoteDismissedIds }
            .map { r ->
                val effectiveRead = when {
                    r.id in remoteReadIds -> true
                    r.id in remoteUnreadIds -> false
                    else -> r.isRead
                }
                if (effectiveRead == r.isRead) r else r.copy(isRead = effectiveRead)
            }
    }

    val hasAny = localItems.isNotEmpty() || visibleRemote.isNotEmpty()
    val hasUnread = localItems.any { !it.isRead } || visibleRemote.any { !it.isRead }

    val unified = remember(localItems, visibleRemote, filter) {
        val list = mutableListOf<UnifiedNotification>()
        localItems.forEach { n ->
            list += UnifiedNotification(
                key = "local-${n.id}",
                localId = n.id,
                kind = n.kind,
                title = n.title,
                body = n.body,
                seriesId = n.seriesId,
                seriesSlug = n.seriesSlug,
                chapterNumber = n.chapterNumber,
                username = n.username,
                isRead = n.isRead,
                timeLabel = formatRelativeMillis(n.createdAt),
                sortMillis = n.createdAt,
            )
        }
        visibleRemote.forEach { r ->
            val parsedMillis = DynamicUpdatePlanner.parseInstant(r.createdAt)?.toEpochMilli() ?: 0L
            list += UnifiedNotification(
                key = "remote-${r.id}",
                remoteId = r.id,
                kind = r.kind,
                title = r.title,
                body = r.body,
                seriesSlug = r.seriesSlug,
                chapterNumber = r.chapterNumber,
                username = r.username,
                isRead = r.isRead,
                timeLabel = formatRelativeTime(r.createdAt),
                sortMillis = parsedMillis,
            )
        }
        list.sortByDescending { it.sortMillis }
        list.filter { item ->
            when (filter) {
                NotificationFilter.All -> true
                NotificationFilter.Unread -> !item.isRead
                NotificationFilter.Chapters -> item.kind in setOf("new_chapter", "download", "chapter", "series")
                NotificationFilter.Social -> item.kind in setOf("dm", "friend_request", "friend", "reply", "like")
            }
        }
    }

    ScreenScaffold(
        title = "Notifications",
        purpleHeader = true,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        },
        actions = {
            if (hasUnread) {
                IconButton(onClick = {
                    val ids = visibleRemote.map { it.id }
                    scope.launch { Graph.repo.markAllNotificationsRead(ids) }
                }) {
                    Icon(Icons.Default.DoneAll, contentDescription = "Mark all read", tint = Color.White)
                }
            }
            if (hasAny) {
                IconButton(onClick = {
                    val ids = visibleRemote.map { it.id }
                    scope.launch { Graph.repo.clearAllNotifications(ids) }
                }) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear notifications", tint = Color.White)
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NotificationFilter.entries.forEach { option ->
                    val selected = filter == option
                    FilterChip(
                        selected = selected,
                        onClick = { filter = option },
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
            }

            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = ::refreshRemote,
                modifier = Modifier.fillMaxSize(),
            ) {
                if (unified.isEmpty()) {
                    EmptyState(
                        title = "All caught up",
                        message = "New chapter releases, completed downloads, comment replies, DMs, and friend requests appear here.",
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(unified, key = { it.key }) { item ->
                            NotificationCard(
                                item = item,
                                onToggleRead = {
                                    val nextRead = !item.isRead
                                    scope.launch {
                                        when {
                                            item.localId != null -> Graph.repo.setLocalNotificationRead(item.localId, nextRead)
                                            item.remoteId != null -> Graph.repo.setRemoteNotificationRead(item.remoteId, nextRead)
                                        }
                                    }
                                },
                                onDelete = {
                                    scope.launch {
                                        when {
                                            item.localId != null -> Graph.repo.deleteLocalNotification(item.localId)
                                            item.remoteId != null -> Graph.repo.deleteRemoteNotification(item.remoteId)
                                        }
                                    }
                                },
                                onClick = {
                                    if (!item.isRead) {
                                        scope.launch {
                                            when {
                                                item.localId != null -> Graph.repo.setLocalNotificationRead(item.localId, true)
                                                item.remoteId != null -> Graph.repo.setRemoteNotificationRead(item.remoteId, true)
                                            }
                                        }
                                    }
                                    when {
                                        item.kind == "dm" || item.kind == "friend_request" -> onOpenMessages()
                                        item.seriesId > 0L && item.chapterNumber != null ->
                                            onOpenChapter(item.seriesId, item.chapterNumber)
                                        item.seriesId > 0L -> onOpenSeriesId(item.seriesId)
                                        item.seriesSlug.isNotBlank() -> onOpenSeriesSlug(item.seriesSlug)
                                        item.username.isNotBlank() -> onOpenProfile(item.username)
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
private fun NotificationCard(
    item: UnifiedNotification,
    onToggleRead: () -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
) {
    val icon = when (item.kind) {
        "new_chapter", "chapter", "series" -> Icons.AutoMirrored.Filled.MenuBook
        "download" -> Icons.Default.DownloadDone
        "dm", "reply" -> Icons.Outlined.ChatBubbleOutline
        "friend_request", "friend" -> Icons.Default.PersonAdd
        else -> Icons.Default.Notifications
    }
    val tint = when (item.kind) {
        "new_chapter", "chapter", "series" -> AsuraAccent
        "download" -> AsuraPurple
        "dm", "reply" -> AsuraGold
        else -> AsuraTextMuted
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (item.isRead) AsuraSurface else AsuraPurple.copy(alpha = 0.12f))
            .border(
                1.dp,
                if (item.isRead) AsuraOutline.copy(alpha = 0.7f) else AsuraPurple.copy(alpha = 0.55f),
                RoundedCornerShape(10.dp),
            )
            .clickable(onClick = onClick)
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = item.title,
                    fontSize = 13.5.sp,
                    fontWeight = if (item.isRead) FontWeight.Medium else FontWeight.Bold,
                    color = if (item.isRead) Color.White.copy(alpha = 0.78f) else Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (!item.isRead) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(AsuraPurple),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = item.body,
                fontSize = 12.sp,
                color = AsuraTextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.timeLabel.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(item.timeLabel, fontSize = 10.5.sp, color = AsuraTextSubtle)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onToggleRead, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = if (item.isRead) Icons.Default.MarkEmailUnread else Icons.Default.Done,
                    contentDescription = if (item.isRead) "Mark unread" else "Mark read",
                    tint = if (item.isRead) AsuraTextSubtle else AsuraCompleted,
                    modifier = Modifier.size(17.dp),
                )
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete notification",
                    tint = AsuraTextMuted,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

private fun formatRelativeMillis(millis: Long): String {
    if (millis <= 0L) return ""
    val diffSec = ((System.currentTimeMillis() - millis) / 1000L).coerceAtLeast(0L)
    return when {
        diffSec < 60 -> "Just now"
        diffSec < 3600 -> "${diffSec / 60}m ago"
        diffSec < 86400 -> "${diffSec / 3600}h ago"
        else -> "${diffSec / 86400}d ago"
    }
}
