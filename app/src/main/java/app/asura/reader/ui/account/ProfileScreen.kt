package app.asura.reader.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.PublicProfile
import app.asura.reader.data.remote.UserCommentActivity
import app.asura.reader.ui.common.ErrorState
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.util.formatRelativeTime
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraBg
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    username: String,
    onBack: () -> Unit,
    onOpenSeries: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenLogin: () -> Unit,
) {
    val account by Graph.accountPrefs.session.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var profile by remember(username) { mutableStateOf<PublicProfile?>(null) }
    var comments by remember(username) { mutableStateOf<List<UserCommentActivity>>(emptyList()) }
    var loading by remember(username) { mutableStateOf(true) }
    var error by remember(username) { mutableStateOf<String?>(null) }
    var selectedTab by remember(username) { mutableIntStateOf(0) } // 0 = Comments, 1 = Bookmarks

    fun load() {
        scope.launch {
            loading = true
            error = null
            runCatching { Graph.repo.publicProfile(username) }
                .onSuccess { p ->
                    profile = p
                    loading = false
                    if (p.canSeeComments || p.isOwnProfile) {
                        comments = runCatching { Graph.repo.userComments(username) }.getOrDefault(emptyList())
                    }
                }
                .onFailure {
                    error = it.message ?: "Could not load profile."
                    loading = false
                }
        }
    }

    LaunchedEffect(username) { load() }

    val isOwn = profile?.isOwnProfile == true ||
        (account != null && account!!.username.equals(username, ignoreCase = true))

    ScreenScaffold(
        title = profile?.username ?: username,
        purpleHeader = true,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            loading && profile == null -> LoadingState(Modifier.padding(padding))
            profile == null -> ErrorState(
                message = error ?: "Profile not found.",
                onRetry = ::load,
                modifier = Modifier.padding(padding),
            )
            else -> {
                val p = profile!!
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentPadding = PaddingValues(bottom = 28.dp),
                ) {
                    // Banner + Avatar Hero
                    item(key = "hero") {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(140.dp)
                                    .background(
                                        Brush.linearGradient(
                                            listOf(AsuraPurple.copy(alpha = 0.55f), Color(0xFF1A1525)),
                                        ),
                                    ),
                            ) {
                                if (p.bannerUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = p.bannerUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.verticalGradient(
                                                    listOf(Color.Transparent, AsuraBg.copy(alpha = 0.92f)),
                                                ),
                                            ),
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    if (p.avatarUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = p.avatarUrl,
                                            contentDescription = p.username,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(CircleShape)
                                                .border(2.5.dp, AsuraPurple, CircleShape),
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(72.dp)
                                                .clip(CircleShape)
                                                .background(AsuraSurfaceHigh)
                                                .border(2.5.dp, AsuraPurple, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = p.username.take(1).uppercase(),
                                                color = Color.White,
                                                fontSize = 28.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = p.username,
                                                color = Color.White,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 20.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            val badge = p.role.uppercase().takeIf {
                                                it.isNotBlank() && it != "USER" && it != "MEMBER"
                                            } ?: if (p.hasPremium) "PREMIUM" else null
                                            if (badge != null) {
                                                Text(
                                                    text = badge,
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(4.dp))
                                                        .background(AsuraPurple)
                                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                                                )
                                            }
                                        }
                                        val joined = p.createdAt?.take(10)?.let { "Joined $it" }
                                        val meta = listOfNotNull(p.guildName, joined).joinToString(" · ")
                                        if (meta.isNotBlank()) {
                                            Text(meta, color = AsuraTextMuted, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (p.description.isNotBlank()) {
                                    Text(
                                        text = p.description,
                                        color = Color(0xFFE4E4E7),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                    )
                                }

                                // 4-Stat Grid
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ProfileStatBox("Chapters", formatCompact(p.chaptersRead), Modifier.weight(1f))
                                    ProfileStatBox("Karma", formatCompact(p.karma), Modifier.weight(1f))
                                    ProfileStatBox("Comments", formatCompact(p.commentCount), Modifier.weight(1f))
                                    ProfileStatBox("Bookmarks", formatCompact(p.totalBookmarks), Modifier.weight(1f))
                                }

                                // Achievements chips
                                if (p.achievements.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        p.achievements.take(8).forEach { badge ->
                                            Text(
                                                text = badge.replace('_', ' ').uppercase(),
                                                color = AsuraGold,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(AsuraGold.copy(alpha = 0.14f))
                                                    .border(1.dp, AsuraGold.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                            )
                                        }
                                    }
                                }

                                // Action buttons
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    if (isOwn) {
                                        Button(
                                            onClick = onOpenSettings,
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Edit Profile & Settings", fontWeight = FontWeight.SemiBold)
                                        }
                                    } else {
                                        Button(
                                            onClick = {
                                                if (account == null) {
                                                    onOpenLogin()
                                                    return@Button
                                                }
                                                scope.launch {
                                                    runCatching { Graph.repo.sendFriendRequest(p.username) }
                                                        .onSuccess { status ->
                                                            val msg = if (status == "accepted") {
                                                                "You and ${p.username} are now friends!"
                                                            } else {
                                                                "Friend request sent to ${p.username}."
                                                            }
                                                            snackbarHostState.showSnackbar(msg)
                                                        }
                                                        .onFailure {
                                                            snackbarHostState.showSnackbar(it.message ?: "Could not send request.")
                                                        }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Add Friend")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (account == null) {
                                                    onOpenLogin()
                                                    return@OutlinedButton
                                                }
                                                scope.launch {
                                                    runCatching { Graph.repo.startDmConversation(p.username) }
                                                        .onSuccess { onOpenMessages() }
                                                        .onFailure {
                                                            snackbarHostState.showSnackbar(it.message ?: "Could not start chat.")
                                                        }
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            shape = RoundedCornerShape(10.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, AsuraOutline),
                                        ) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Message", color = Color.White)
                                        }
                                    }
                                }

                                // Segmented Tab Switcher: Comments | Bookmarks
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AsuraSurface)
                                        .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                                        .padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    listOf("Comments (${p.commentCount})", "Bookmarks (${p.totalBookmarks})").forEachIndexed { idx, label ->
                                        val active = selectedTab == idx
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (active) AsuraPurple else Color.Transparent)
                                                .clickable { selectedTab = idx }
                                                .padding(vertical = 9.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                text = label,
                                                color = if (active) Color.White else AsuraTextMuted,
                                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                                fontSize = 13.sp,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (selectedTab == 0) {
                        if (!p.canSeeComments && !isOwn) {
                            item {
                                ProfileEmptyNotice("This user's comments are private.")
                            }
                        } else if (comments.isEmpty()) {
                            item {
                                ProfileEmptyNotice("No recent comments yet.")
                            }
                        } else {
                            items(comments, key = { it.id }) { item ->
                                UserCommentRow(
                                    item = item,
                                    onClick = { if (item.seriesSlug.isNotBlank()) onOpenSeries(item.seriesSlug) },
                                )
                            }
                        }
                    } else {
                        if (!p.canSeeBookmarks && !isOwn) {
                            item {
                                ProfileEmptyNotice("This user's bookmarks are private.")
                            }
                        } else if (p.bookmarks.isEmpty()) {
                            item {
                                ProfileEmptyNotice("No public bookmarks to show.")
                            }
                        } else {
                            items(p.bookmarks, key = { it.slug }) { series ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 5.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AsuraSurface)
                                        .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                                        .clickable { onOpenSeries(series.slug) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    AsyncImage(
                                        model = series.cover,
                                        contentDescription = series.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(48.dp)
                                            .aspectRatio(0.72f)
                                            .clip(RoundedCornerShape(6.dp)),
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = series.title,
                                            color = Color.White,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        val meta = listOfNotNull(
                                            series.status.takeIf { it.isNotBlank() },
                                            series.chapterCount.takeIf { it > 0 }?.let { "$it ch" },
                                        ).joinToString(" · ")
                                        if (meta.isNotBlank()) {
                                            Text(meta, color = AsuraTextSubtle, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
            .padding(vertical = 10.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
        Text(label, color = AsuraTextSubtle, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun UserCommentRow(item: UserCommentActivity, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 5.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (item.seriesCover.isNotBlank()) {
                AsyncImage(
                    model = item.seriesCover,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 32.dp, height = 42.dp)
                        .clip(RoundedCornerShape(5.dp)),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.seriesTitle.ifBlank { item.seriesSlug },
                    color = AsuraAccent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = buildString {
                    item.chapterNumber?.let { append("Chapter $it") }
                    val rel = formatRelativeTime(item.createdAt)
                    if (rel.isNotBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(rel)
                    }
                }
                if (sub.isNotBlank()) {
                    Text(sub, color = AsuraTextSubtle, fontSize = 11.sp)
                }
            }
        }
        Text(
            text = item.body,
            color = Color(0xFFE4E4E7),
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Default.ThumbUp, contentDescription = null, tint = AsuraTextSubtle, modifier = Modifier.size(13.dp))
                Text("${item.upvotes}", color = AsuraTextSubtle, fontSize = 12.sp)
            }
            if (item.replyCount > 0) {
                Text("${item.replyCount} replies", color = AsuraTextSubtle, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun ProfileEmptyNotice(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = AsuraTextSubtle, fontSize = 13.sp)
    }
}

private fun formatCompact(n: Int): String = when {
    n >= 10_000 -> String.format(java.util.Locale.US, "%.1fk", n / 1000.0)
    n >= 1_000 -> String.format(java.util.Locale.US, "%,d", n)
    else -> n.toString()
}
