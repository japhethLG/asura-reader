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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.ConversationSummary
import app.asura.reader.data.remote.DirectMessage
import app.asura.reader.data.remote.FriendItem
import app.asura.reader.ui.common.LoadingState
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.util.formatRelativeTime
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import coil.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun MessagesScreen(
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Chats, 1 = Friends
    var loading by remember { mutableStateOf(true) }
    var conversations by remember { mutableStateOf<List<ConversationSummary>>(emptyList()) }
    var friends by remember { mutableStateOf<List<FriendItem>>(emptyList()) }
    var requests by remember { mutableStateOf<List<FriendItem>>(emptyList()) }
    var activeChat by remember { mutableStateOf<ConversationSummary?>(null) }
    var addUsername by remember { mutableStateOf("") }

    fun loadAll() {
        scope.launch {
            loading = true
            conversations = runCatching { Graph.repo.conversations() }.getOrDefault(emptyList())
            friends = runCatching { Graph.repo.friends() }.getOrDefault(emptyList())
            requests = runCatching { Graph.repo.friendRequests() }.getOrDefault(emptyList())
            loading = false
        }
    }

    LaunchedEffect(Unit) { loadAll() }

    val openChat = activeChat
    if (openChat != null) {
        ConversationThreadScreen(
            conversation = openChat,
            onBack = {
                activeChat = null
                loadAll()
            },
            onOpenProfile = onOpenProfile,
        )
        return
    }

    ScreenScaffold(
        title = "Messages & Friends",
        purpleHeader = true,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        },
        actions = {
            IconButton(onClick = ::loadAll) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            // Segmented Tabs: Chats | Friends
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AsuraSurface)
                    .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val reqCount = requests.count { it.direction == "incoming" }
                val friendsLabel = if (reqCount > 0) "Friends (${friends.size}) · $reqCount req" else "Friends (${friends.size})"
                listOf("Chats (${conversations.size})", friendsLabel).forEachIndexed { idx, label ->
                    val active = activeTab == idx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) AsuraPurple else Color.Transparent)
                            .clickable { activeTab = idx }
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

            if (loading) {
                LoadingState(Modifier.weight(1f))
            } else if (activeTab == 0) {
                if (conversations.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "No conversations yet. Switch to Friends to start a direct message.",
                            color = AsuraTextSubtle,
                            fontSize = 13.sp,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(conversations, key = { it.id }) { convo ->
                            ConversationRow(
                                convo = convo,
                                onClick = { activeChat = convo },
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Add friend box
                    item(key = "add_friend") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = addUsername,
                                onValueChange = { addUsername = it },
                                placeholder = { Text("Add friend by username…", fontSize = 13.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AsuraPurple,
                                    unfocusedBorderColor = AsuraOutline,
                                    focusedContainerColor = AsuraSurface,
                                    unfocusedContainerColor = AsuraSurface,
                                ),
                            )
                            Button(
                                onClick = {
                                    val target = addUsername.trim().removePrefix("@")
                                    if (target.isBlank()) return@Button
                                    scope.launch {
                                        runCatching { Graph.repo.sendFriendRequest(target) }
                                            .onSuccess {
                                                addUsername = ""
                                                snackbarHostState.showSnackbar("Friend request sent to $target")
                                                loadAll()
                                            }
                                            .onFailure {
                                                snackbarHostState.showSnackbar(it.message ?: "Could not add friend")
                                            }
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                            ) {
                                Icon(Icons.Default.PersonAdd, contentDescription = "Add", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Incoming requests
                    val incoming = requests.filter { it.direction == "incoming" }
                    if (incoming.isNotEmpty()) {
                        item {
                            Text("Incoming Requests", color = AsuraAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                        items(incoming, key = { "in-${it.friendshipId}" }) { req ->
                            FriendRow(
                                item = req,
                                onOpenProfile = { onOpenProfile(req.username) },
                                trailing = {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        IconButton(onClick = {
                                            scope.launch {
                                                runCatching { Graph.repo.respondFriendRequest(req.friendshipId, accept = true) }
                                                loadAll()
                                            }
                                        }) {
                                            Icon(Icons.Default.Check, contentDescription = "Accept", tint = Color(0xFF4ADE80))
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                runCatching { Graph.repo.respondFriendRequest(req.friendshipId, accept = false) }
                                                loadAll()
                                            }
                                        }) {
                                            Icon(Icons.Default.Close, contentDescription = "Decline", tint = Color(0xFFF87171))
                                        }
                                    }
                                },
                            )
                        }
                    }

                    // Friends list
                    item {
                        Text("Friends (${friends.size})", color = AsuraAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    if (friends.isEmpty()) {
                        item {
                            Text("No friends yet.", color = AsuraTextSubtle, fontSize = 13.sp)
                        }
                    } else {
                        items(friends, key = { "fr-${it.friendshipId}-${it.username}" }) { friend ->
                            FriendRow(
                                item = friend,
                                onOpenProfile = { onOpenProfile(friend.username) },
                                trailing = {
                                    Row {
                                        IconButton(onClick = {
                                            scope.launch {
                                                runCatching { Graph.repo.startDmConversation(friend.username) }
                                                    .onSuccess { cid ->
                                                        activeChat = ConversationSummary(
                                                            id = cid,
                                                            title = friend.username,
                                                            otherUsername = friend.username,
                                                            otherAvatar = friend.avatarUrl,
                                                            lastMessage = "",
                                                            lastMessageAt = null,
                                                            unread = 0,
                                                        )
                                                    }
                                                    .onFailure {
                                                        snackbarHostState.showSnackbar(it.message ?: "Could not open DM")
                                                    }
                                            }
                                        }) {
                                            Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = "Message", tint = AsuraAccent)
                                        }
                                        IconButton(onClick = {
                                            scope.launch {
                                                runCatching { Graph.repo.removeFriend(friend.friendshipId) }
                                                loadAll()
                                            }
                                        }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remove", tint = AsuraTextSubtle)
                                        }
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
private fun ConversationRow(convo: ConversationSummary, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserMiniAvatar(convo.otherAvatar, convo.title)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = convo.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val ts = formatRelativeTime(convo.lastMessageAt)
                if (ts.isNotBlank()) {
                    Text(ts, color = AsuraTextSubtle, fontSize = 11.sp)
                }
            }
            Text(
                text = convo.lastMessage.ifBlank { "Tap to open conversation" },
                color = AsuraTextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (convo.unread > 0) {
            Text(
                text = convo.unread.toString(),
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(AsuraPurple)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun FriendRow(
    item: FriendItem,
    onOpenProfile: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
            .clickable(onClick = onOpenProfile)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        UserMiniAvatar(item.avatarUrl, item.username)
        Column(modifier = Modifier.weight(1f)) {
            Text(item.username, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            if (item.role.isNotBlank() && !item.role.equals("user", ignoreCase = true)) {
                Text(item.role.uppercase(), color = AsuraAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        trailing()
    }
}

@Composable
private fun ConversationThreadScreen(
    conversation: ConversationSummary,
    onBack: () -> Unit,
    onOpenProfile: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    var messages by remember(conversation.id) { mutableStateOf<List<DirectMessage>>(emptyList()) }
    var loading by remember(conversation.id) { mutableStateOf(true) }
    var draft by remember(conversation.id) { mutableStateOf("") }
    var sending by remember(conversation.id) { mutableStateOf(false) }

    fun load() {
        scope.launch {
            loading = true
            messages = runCatching { Graph.repo.conversationMessages(conversation.id) }.getOrDefault(emptyList())
            Graph.repo.markConversationRead(conversation.id)
            loading = false
            if (messages.isNotEmpty()) {
                listState.scrollToItem(messages.lastIndex)
            }
        }
    }

    LaunchedEffect(conversation.id) { load() }

    ScreenScaffold(
        title = conversation.title,
        purpleHeader = true,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        },
        actions = {
            IconButton(onClick = ::load) {
                Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = Color.White)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            if (loading) {
                LoadingState(Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(messages, key = { it.id }) { msg ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = if (msg.mine) Arrangement.End else Arrangement.Start,
                        ) {
                            Column(
                                modifier = Modifier
                                    .widthIn(max = 280.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (msg.mine) AsuraPurple else AsuraSurface)
                                    .border(
                                        1.dp,
                                        if (msg.mine) AsuraPurple else AsuraOutline,
                                        RoundedCornerShape(14.dp),
                                    )
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                if (!msg.mine) {
                                    Text(
                                        text = msg.senderUsername,
                                        color = AsuraAccent,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { onOpenProfile(msg.senderUsername) },
                                    )
                                }
                                Text(msg.body, color = Color.White, fontSize = 14.sp, lineHeight = 19.sp)
                                val ts = formatRelativeTime(msg.createdAt)
                                if (ts.isNotBlank()) {
                                    Text(
                                        text = ts,
                                        color = Color.White.copy(alpha = 0.65f),
                                        fontSize = 10.sp,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Composer bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AsuraSurface)
                    .border(1.dp, AsuraOutline)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Message ${conversation.title}…", fontSize = 13.sp) },
                    modifier = Modifier.weight(1f),
                    maxLines = 3,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AsuraPurple,
                        unfocusedBorderColor = AsuraOutline,
                        focusedContainerColor = AsuraSurfaceHigh,
                        unfocusedContainerColor = AsuraSurfaceHigh,
                    ),
                )
                IconButton(
                    enabled = draft.isNotBlank() && !sending,
                    onClick = {
                        val text = draft.trim()
                        if (text.isBlank()) return@IconButton
                        sending = true
                        scope.launch {
                            runCatching { Graph.repo.sendConversationMessage(conversation.id, text) }
                                .onSuccess { sent ->
                                    draft = ""
                                    messages = messages + sent
                                    listState.animateScrollToItem(messages.lastIndex)
                                }
                                .onFailure {
                                    snackbarHostState.showSnackbar(it.message ?: "Failed to send message")
                                }
                            sending = false
                        }
                    },
                ) {
                    if (sending) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AsuraPurple)
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send",
                            tint = if (draft.isNotBlank()) AsuraPurple else AsuraTextSubtle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UserMiniAvatar(url: String, name: String) {
    if (url.isNotBlank()) {
        AsyncImage(
            model = url,
            contentDescription = name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(AsuraPurple.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = name.take(1).uppercase().ifBlank { "?" },
                color = AsuraAccent,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
            )
        }
    }
}
