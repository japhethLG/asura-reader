package app.asura.reader.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.CommentItem
import app.asura.reader.data.remote.CommentTarget
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraBg
import app.asura.reader.ui.theme.AsuraDropped
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.util.formatRelativeTime
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.launch

enum class CommentSort(val label: String, val param: String) {
    Top("Top", "top"),
    Newest("Newest", "newest"),
    Oldest("Oldest", "oldest"),
}

/** State holder for comments on a Series or Chapter. */
class CommentsController(private val target: CommentTarget) {
    var items by mutableStateOf<List<CommentItem>>(emptyList())
        private set
    var total by mutableIntStateOf(0)
        private set
    var hasMore by mutableStateOf(false)
        private set
    var sort by mutableStateOf(CommentSort.Top)
        private set
    var loading by mutableStateOf(true)
        private set
    var loadingMore by mutableStateOf(false)
        private set
    var posting by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var notice by mutableStateOf<String?>(null)
        private set
    var expandedReplies by mutableStateOf<Map<Long, List<CommentItem>>>(emptyMap())
        private set
    var loadingReplies by mutableStateOf<Set<Long>>(emptySet())
        private set

    private var offset = 0

    suspend fun load(newSort: CommentSort = sort) {
        sort = newSort
        loading = true
        error = null
        offset = 0
        runCatching { Graph.repo.comments(target, sort.param, 0, PAGE_SIZE) }
            .onSuccess { page ->
                items = page.items
                total = page.total
                hasMore = page.hasMore
                offset = page.items.size
            }
            .onFailure { error = it.message ?: "Could not load comments." }
        loading = false
    }

    suspend fun loadMore() {
        if (loading || loadingMore || !hasMore) return
        loadingMore = true
        runCatching { Graph.repo.comments(target, sort.param, offset, PAGE_SIZE) }
            .onSuccess { page ->
                val seen = items.mapTo(HashSet()) { it.id }
                val fresh = page.items.filter { seen.add(it.id) }
                items = items + fresh
                offset += page.items.size
                hasMore = page.hasMore && fresh.isNotEmpty()
            }
            .onFailure { notice = it.message ?: "Could not load more comments." }
        loadingMore = false
    }

    suspend fun loadReplies(commentId: Long) {
        if (commentId in loadingReplies) return
        loadingReplies = loadingReplies + commentId
        runCatching { Graph.repo.commentReplies(commentId) }
            .onSuccess { list ->
                expandedReplies = expandedReplies + (commentId to list)
            }
            .onFailure { notice = it.message ?: "Could not load replies." }
        loadingReplies = loadingReplies - commentId
    }

    suspend fun post(content: String, parentId: Long? = null): Boolean {
        val text = content.trim()
        if (text.isBlank() || posting) return false
        posting = true
        val result = runCatching { Graph.repo.postComment(target, text, parentId) }
        posting = false
        return result.fold(
            onSuccess = { created ->
                if (parentId == null) {
                    items = listOf(created) + items
                    total += 1
                } else {
                    val existing = expandedReplies[parentId]
                        ?: items.firstOrNull { it.id == parentId }?.replies.orEmpty()
                    expandedReplies = expandedReplies + (parentId to (existing + created))
                    items = items.map {
                        if (it.id == parentId) it.copy(replyCount = it.replyCount + 1) else it
                    }
                }
                true
            },
            onFailure = {
                notice = it.message ?: "Could not post comment."
                false
            },
        )
    }

    suspend fun edit(commentId: Long, newContent: String): Boolean {
        val text = newContent.trim()
        if (text.isBlank()) return false
        return runCatching { Graph.repo.editComment(commentId, text) }.fold(
            onSuccess = {
                items = updateTree(items, commentId) { it.copy(content = text, isEdited = true) }
                expandedReplies = expandedReplies.mapValues { (_, list) ->
                    updateTree(list, commentId) { it.copy(content = text, isEdited = true) }
                }
                true
            },
            onFailure = {
                notice = it.message ?: "Could not edit comment."
                false
            },
        )
    }

    suspend fun delete(commentId: Long) {
        runCatching { Graph.repo.deleteComment(commentId) }
            .onSuccess {
                val removedTop = items.any { it.id == commentId }
                items = removeFromTree(items, commentId)
                expandedReplies = expandedReplies.mapValues { (_, list) -> removeFromTree(list, commentId) }
                if (removedTop) total = (total - 1).coerceAtLeast(0)
            }
            .onFailure { notice = it.message ?: "Could not delete comment." }
    }

    suspend fun vote(commentId: Long, vote: Int) {
        // Optimistic update matching CommentsSection.js
        val prevItems = items
        val prevReplies = expandedReplies
        items = updateTree(items, commentId) { applyOptimisticVote(it, vote) }
        expandedReplies = expandedReplies.mapValues { (_, list) ->
            updateTree(list, commentId) { applyOptimisticVote(it, vote) }
        }
        runCatching { Graph.repo.voteComment(commentId, vote) }
            .onFailure {
                items = prevItems
                expandedReplies = prevReplies
                notice = it.message ?: "Could not save your vote."
            }
    }

    fun clearNotice() {
        notice = null
    }

    private fun applyOptimisticVote(c: CommentItem, vote: Int): CommentItem {
        val wasUp = c.userVote == 1
        val wasDown = c.userVote == -1
        var up = c.upvotes
        var down = c.downvotes
        if (vote == 1) {
            up = if (wasUp) (up - 1).coerceAtLeast(0) else up + 1
            if (wasDown) down = (down - 1).coerceAtLeast(0)
        } else if (vote == -1) {
            down = if (wasDown) (down - 1).coerceAtLeast(0) else down + 1
            if (wasUp) up = (up - 1).coerceAtLeast(0)
        }
        val nextVote = if (c.userVote == vote) null else vote
        return c.copy(upvotes = up, downvotes = down, userVote = nextVote)
    }

    private fun updateTree(
        list: List<CommentItem>,
        id: Long,
        transform: (CommentItem) -> CommentItem,
    ): List<CommentItem> = list.map { item ->
        val updated = if (item.id == id) transform(item) else item
        if (updated.replies.isEmpty()) updated else updated.copy(replies = updateTree(updated.replies, id, transform))
    }

    private fun removeFromTree(list: List<CommentItem>, id: Long): List<CommentItem> = list
        .filterNot { it.id == id }
        .map { item ->
            if (item.replies.isEmpty()) item else item.copy(replies = removeFromTree(item.replies, id))
        }

    companion object {
        private const val PAGE_SIZE = 20
    }
}

/** Modal bottom sheet displaying Chapter (or Series) comments inside the Reader. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsBottomSheet(
    title: String,
    target: CommentTarget,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val controller = remember(target) { CommentsController(target) }
    val session by Graph.accountPrefs.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var composerText by remember { mutableStateOf("") }

    LaunchedEffect(target) { controller.load() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AsuraSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 320.dp, max = 600.dp)
                .padding(horizontal = 14.dp)
                .padding(bottom = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                if (controller.total > 0) {
                    Text(
                        text = "${controller.total}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AsuraAccent,
                        modifier = Modifier
                            .background(AsuraPurple.copy(alpha = 0.22f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            AsuraSegmentedTabs(
                options = CommentSort.entries.map { it to it.label },
                selected = controller.sort,
                onSelect = { sort -> scope.launch { controller.load(sort) } },
            )

            Spacer(Modifier.height(10.dp))

            CommentComposerBar(
                signedIn = session != null,
                text = composerText,
                onTextChange = { composerText = it },
                posting = controller.posting,
                placeholder = "Add a comment…",
                onSubmit = {
                    scope.launch {
                        if (controller.post(composerText)) composerText = ""
                    }
                },
                onSignIn = {
                    onDismiss()
                    onSignIn()
                },
            )

            controller.notice?.let { msg ->
                Spacer(Modifier.height(6.dp))
                Text(
                    text = msg,
                    fontSize = 12.sp,
                    color = AsuraDropped,
                    modifier = Modifier.clickable { controller.clearNotice() },
                )
            }

            Spacer(Modifier.height(10.dp))

            when {
                controller.loading -> Box(
                    modifier = Modifier.fillMaxWidth().height(160.dp),
                    contentAlignment = Alignment.Center,
                ) { CircularProgressIndicator(color = AsuraPurple) }

                controller.error != null -> ErrorState(controller.error ?: "Error") {
                    scope.launch { controller.load() }
                }

                controller.items.isEmpty() -> Box(
                    modifier = Modifier.fillMaxWidth().height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("No comments yet. Be the first to share your thoughts!", fontSize = 13.sp, color = AsuraTextSubtle)
                }

                else -> LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(controller.items, key = { it.id }) { comment ->
                        CommentCard(
                            comment = comment,
                            replies = controller.expandedReplies[comment.id] ?: comment.replies,
                            repliesLoading = comment.id in controller.loadingReplies,
                            currentUserId = session?.userId,
                            signedIn = session != null,
                            onVote = { id, v -> scope.launch { controller.vote(id, v) } },
                            onLoadReplies = { scope.launch { controller.loadReplies(comment.id) } },
                            onReply = { parentId, text -> scope.launch { controller.post(text, parentId) } },
                            onEdit = { id, text -> scope.launch { controller.edit(id, text) } },
                            onDelete = { id -> scope.launch { controller.delete(id) } },
                            onSignInPrompt = {
                                onDismiss()
                                onSignIn()
                            },
                        )
                    }
                    if (controller.hasMore) {
                        item(key = "more-comments") {
                            OutlinedButton(
                                onClick = { scope.launch { controller.loadMore() } },
                                enabled = !controller.loadingMore,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text(if (controller.loadingMore) "Loading…" else "Load more comments")
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Inline composer bar shared between Series Comments panel and Reader Comments sheet. */
@Composable
fun CommentComposerBar(
    signedIn: Boolean,
    text: String,
    onTextChange: (String) -> Unit,
    posting: Boolean,
    placeholder: String,
    onSubmit: () -> Unit,
    onSignIn: () -> Unit,
) {
    if (!signedIn) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(AsuraBg)
                .border(1.dp, AsuraOutline, RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sign in to post comments, reply, and vote.",
                style = MaterialTheme.typography.bodySmall,
                color = AsuraTextMuted,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onSignIn,
                shape = RoundedCornerShape(6.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
            ) {
                Text("Sign in", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
        return
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f),
            placeholder = { Text(placeholder, fontSize = 13.sp, color = AsuraTextSubtle) },
            maxLines = 4,
            shape = RoundedCornerShape(8.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = AsuraBg,
                unfocusedContainerColor = AsuraBg,
                focusedBorderColor = AsuraPurple,
                unfocusedBorderColor = AsuraOutline,
            ),
        )
        IconButton(
            onClick = onSubmit,
            enabled = text.isNotBlank() && !posting,
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (text.isNotBlank() && !posting) AsuraPurple else AsuraSurfaceHigh),
        ) {
            if (posting) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Post comment",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
fun CommentCard(
    comment: CommentItem,
    replies: List<CommentItem>,
    repliesLoading: Boolean,
    currentUserId: Long?,
    signedIn: Boolean,
    onVote: (Long, Int) -> Unit,
    onLoadReplies: () -> Unit,
    onReply: (Long, String) -> Unit,
    onEdit: (Long, String) -> Unit,
    onDelete: (Long) -> Unit,
    onSignInPrompt: () -> Unit,
    isReply: Boolean = false,
) {
    var replyOpen by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf(false) }
    var editText by remember(comment.content) { mutableStateOf(comment.content) }

    val isOwner = currentUserId != null && currentUserId > 0L && comment.user.id == currentUserId

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isReply) AsuraBg.copy(alpha = 0.7f) else AsuraBg.copy(alpha = 0.55f))
            .border(1.dp, AsuraOutline.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .padding(10.dp),
    ) {
        // Author header
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (comment.user.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(comment.user.avatarUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = comment.user.username,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(if (isReply) 24.dp else 28.dp).clip(CircleShape),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(if (isReply) 24.dp else 28.dp)
                        .clip(CircleShape)
                        .background(AsuraSurfaceHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = AsuraTextSubtle, modifier = Modifier.size(15.dp))
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = comment.user.username,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = if (comment.user.isPremium) AsuraGold else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (comment.user.role.isNotBlank() && comment.user.role != "user") {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = comment.user.role.uppercase(),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    modifier = Modifier
                        .background(AsuraPurple, RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            if (comment.isPinned) {
                Spacer(Modifier.width(6.dp))
                Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = AsuraAccent, modifier = Modifier.size(13.dp))
            }
            Spacer(Modifier.width(6.dp))
            val time = formatRelativeTime(comment.createdAt)
            Text(
                text = buildString {
                    append(time)
                    if (comment.isEdited) append(" · edited")
                },
                fontSize = 11.sp,
                color = AsuraTextSubtle,
                maxLines = 1,
            )
        }

        Spacer(Modifier.height(6.dp))

        if (editing) {
            OutlinedTextField(
                value = editText,
                onValueChange = { editText = it },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 5,
                shape = RoundedCornerShape(6.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AsuraSurface,
                    unfocusedContainerColor = AsuraSurface,
                    focusedBorderColor = AsuraPurple,
                    unfocusedBorderColor = AsuraOutline,
                ),
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = { editing = false; editText = comment.content }) {
                    Text("Cancel", fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        onEdit(comment.id, editText)
                        editing = false
                    },
                    enabled = editText.isNotBlank(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                ) {
                    Text("Save", fontSize = 12.sp)
                }
            }
        } else {
            Text(
                text = comment.content,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = AsuraTextMuted,
            )
        }

        Spacer(Modifier.height(6.dp))

        // Action row: Upvote / Downvote / Reply / Edit / Delete
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            VoteButton(
                count = comment.upvotes,
                active = comment.userVote == 1,
                isUp = true,
                onClick = { if (signedIn) onVote(comment.id, 1) else onSignInPrompt() },
            )
            VoteButton(
                count = comment.downvotes,
                active = comment.userVote == -1,
                isUp = false,
                onClick = { if (signedIn) onVote(comment.id, -1) else onSignInPrompt() },
            )

            if (!isReply) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { if (signedIn) replyOpen = !replyOpen else onSignInPrompt() }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.Reply,
                        contentDescription = "Reply",
                        tint = AsuraTextSubtle,
                        modifier = Modifier.size(14.dp),
                    )
                    Text("Reply", fontSize = 11.sp, color = AsuraTextSubtle)
                }
            }

            if (isOwner && !editing) {
                Spacer(Modifier.weight(1f))
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit comment",
                    tint = AsuraTextSubtle,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { editing = true },
                )
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete comment",
                    tint = AsuraDropped.copy(alpha = 0.85f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onDelete(comment.id) },
                )
            }
        }

        // Inline reply composer
        if (replyOpen) {
            Spacer(Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Reply to ${comment.user.username}…", fontSize = 12.sp, color = AsuraTextSubtle) },
                    maxLines = 3,
                    shape = RoundedCornerShape(6.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AsuraSurface,
                        unfocusedContainerColor = AsuraSurface,
                        focusedBorderColor = AsuraPurple,
                        unfocusedBorderColor = AsuraOutline,
                    ),
                )
                IconButton(
                    onClick = {
                        onReply(comment.id, replyText)
                        replyText = ""
                        replyOpen = false
                    },
                    enabled = replyText.isNotBlank(),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (replyText.isNotBlank()) AsuraPurple else AsuraSurfaceHigh),
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send reply", tint = Color.White, modifier = Modifier.size(16.dp))
                }
            }
        }

        // Nested replies
        if (!isReply && (replies.isNotEmpty() || comment.replyCount > 0)) {
            if (replies.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.padding(start = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    replies.forEach { reply ->
                        CommentCard(
                            comment = reply,
                            replies = emptyList(),
                            repliesLoading = false,
                            currentUserId = currentUserId,
                            signedIn = signedIn,
                            onVote = onVote,
                            onLoadReplies = {},
                            onReply = { _, _ -> },
                            onEdit = onEdit,
                            onDelete = onDelete,
                            onSignInPrompt = onSignInPrompt,
                            isReply = true,
                        )
                    }
                }
            }

            if (comment.replyCount > replies.size) {
                TextButton(
                    onClick = onLoadReplies,
                    enabled = !repliesLoading,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.padding(start = 8.dp, top = 2.dp),
                ) {
                    Text(
                        text = if (repliesLoading) {
                            "Loading replies…"
                        } else {
                            "View all ${comment.replyCount} replies"
                        },
                        fontSize = 12.sp,
                        color = AsuraAccent,
                    )
                }
            }
        }
    }
}

@Composable
private fun VoteButton(
    count: Int,
    active: Boolean,
    isUp: Boolean,
    onClick: () -> Unit,
) {
    val activeColor = if (isUp) AsuraAccent else AsuraDropped
    val icon = when {
        isUp && active -> Icons.Default.ThumbUp
        isUp -> Icons.Outlined.ThumbUp
        active -> Icons.Default.ThumbDown
        else -> Icons.Outlined.ThumbDown
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (active) activeColor.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = if (isUp) "Upvote" else "Downvote",
            tint = if (active) activeColor else AsuraTextSubtle,
            modifier = Modifier.size(14.dp),
        )
        if (count > 0 || active) {
            Text(
                text = count.toString(),
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                color = if (active) activeColor else AsuraTextSubtle,
            )
        }
    }
}
