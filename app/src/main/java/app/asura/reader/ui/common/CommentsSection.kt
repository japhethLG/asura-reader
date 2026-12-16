package app.asura.reader.ui.common

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GifBox
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.CommentItem
import app.asura.reader.data.remote.CommentTarget
import app.asura.reader.data.remote.GifItem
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    var shownReplyThreads by mutableStateOf<Set<Long>>(emptySet())
        private set
    var loadingReplies by mutableStateOf<Set<Long>>(emptySet())
        private set

    private var offset = 0

    suspend fun load(newSort: CommentSort = sort) {
        sort = newSort
        loading = true
        error = null
        offset = 0
        shownReplyThreads = emptySet()
        expandedReplies = emptyMap()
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

    suspend fun toggleReplies(comment: CommentItem) {
        val id = comment.id
        if (id in shownReplyThreads) {
            shownReplyThreads = shownReplyThreads - id
            return
        }
        shownReplyThreads = shownReplyThreads + id
        val loaded = expandedReplies[id] ?: comment.replies
        if (loaded.size < comment.replyCount) {
            loadReplies(id)
        }
    }

    suspend fun loadReplies(commentId: Long) {
        if (commentId in loadingReplies) return
        loadingReplies = loadingReplies + commentId
        runCatching { Graph.repo.commentReplies(commentId) }
            .onSuccess { list ->
                expandedReplies = expandedReplies + (commentId to list)
                shownReplyThreads = shownReplyThreads + commentId
            }
            .onFailure { notice = it.message ?: "Could not load replies." }
        loadingReplies = loadingReplies - commentId
    }

    suspend fun post(
        content: String,
        parentId: Long? = null,
        gifUrl: String? = null,
        imageUrl: String? = null,
    ): Boolean {
        val text = content.trim()
        val hasMedia = !gifUrl.isNullOrBlank() || !imageUrl.isNullOrBlank()
        if ((text.isBlank() && !hasMedia) || posting) return false
        posting = true
        val result = runCatching { Graph.repo.postComment(target, text, parentId, gifUrl, imageUrl) }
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
                    shownReplyThreads = shownReplyThreads + parentId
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

    suspend fun report(commentId: Long, reason: String, explanation: String) {
        runCatching { Graph.repo.reportComment(commentId, reason, explanation) }
            .onSuccess { notice = "Comment reported to moderators." }
            .onFailure { notice = it.message ?: "Could not report comment." }
    }

    suspend fun blockUser(userId: Long, username: String) {
        runCatching { Graph.repo.blockCommentUser(userId) }
            .onSuccess {
                items = removeUserFromTree(items, userId)
                expandedReplies = expandedReplies.mapValues { (_, list) -> removeUserFromTree(list, userId) }
                notice = "Blocked $username. Their comments are now hidden."
            }
            .onFailure { notice = it.message ?: "Could not block $username." }
    }

    suspend fun addFriend(username: String) {
        runCatching { Graph.repo.sendFriendRequest(username) }
            .onSuccess { status ->
                notice = if (status == "accepted") {
                    "You and $username are now friends!"
                } else {
                    "Friend request sent to $username."
                }
            }
            .onFailure { notice = it.message ?: "Could not send friend request." }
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

    private fun removeUserFromTree(list: List<CommentItem>, userId: Long): List<CommentItem> = list
        .filterNot { it.user.id == userId }
        .map { item ->
            if (item.replies.isEmpty()) item else item.copy(replies = removeUserFromTree(item.replies, userId))
        }

    companion object {
        private const val PAGE_SIZE = 20
    }
}

/** Grouped callbacks for [CommentCard] to keep its Compose signature compact and clean. */
data class CommentCallbacks(
    val onVote: (Long, Int) -> Unit,
    val onToggleReplies: (CommentItem) -> Unit,
    val onReply: (parentId: Long, text: String, gifUrl: String?, imageUrl: String?) -> Unit,
    val onEdit: (Long, String) -> Unit,
    val onDelete: (Long) -> Unit,
    val onReport: (commentId: Long, reason: String, explanation: String) -> Unit,
    val onBlock: (userId: Long, username: String) -> Unit,
    val onAddFriend: (username: String) -> Unit,
    val onOpenProfile: (username: String) -> Unit,
    val onSignInPrompt: () -> Unit,
)

/** Modal bottom sheet displaying Chapter (or Series) comments inside the Reader. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommentsBottomSheet(
    title: String,
    target: CommentTarget,
    onSignIn: () -> Unit,
    onOpenProfile: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val controller = remember(target) { CommentsController(target) }
    val session by Graph.accountPrefs.session.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var composerText by remember { mutableStateOf("") }

    val callbacks = remember(controller, onDismiss, onSignIn, onOpenProfile) {
        CommentCallbacks(
            onVote = { id, v -> scope.launch { controller.vote(id, v) } },
            onToggleReplies = { c -> scope.launch { controller.toggleReplies(c) } },
            onReply = { parentId, text, gifUrl, imageUrl ->
                scope.launch { controller.post(text, parentId, gifUrl, imageUrl) }
            },
            onEdit = { id, text -> scope.launch { controller.edit(id, text) } },
            onDelete = { id -> scope.launch { controller.delete(id) } },
            onReport = { id, reason, note -> scope.launch { controller.report(id, reason, note) } },
            onBlock = { uid, uname -> scope.launch { controller.blockUser(uid, uname) } },
            onAddFriend = { uname -> scope.launch { controller.addFriend(uname) } },
            onOpenProfile = { uname ->
                onDismiss()
                onOpenProfile(uname)
            },
            onSignInPrompt = {
                onDismiss()
                onSignIn()
            },
        )
    }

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

            val mentionUsers = remember(controller.items, controller.expandedReplies) {
                buildSet {
                    controller.items.forEach { c ->
                        if (c.user.username.isNotBlank()) add(c.user.username)
                        c.replies.forEach { r -> if (r.user.username.isNotBlank()) add(r.user.username) }
                    }
                    controller.expandedReplies.values.forEach { list ->
                        list.forEach { r -> if (r.user.username.isNotBlank()) add(r.user.username) }
                    }
                }.toList()
            }

            CommentComposerBar(
                signedIn = session != null,
                text = composerText,
                onTextChange = { composerText = it },
                posting = controller.posting,
                placeholder = "Add a comment…",
                mentionCandidates = mentionUsers,
                onSubmit = { gifUrl, imageUrl ->
                    scope.launch {
                        if (controller.post(composerText, parentId = null, gifUrl = gifUrl, imageUrl = imageUrl)) {
                            composerText = ""
                        }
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
                            repliesExpanded = comment.id in controller.shownReplyThreads,
                            repliesLoading = comment.id in controller.loadingReplies,
                            currentUserId = session?.userId,
                            signedIn = session != null,
                            callbacks = callbacks,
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
    mentionCandidates: List<String> = emptyList(),
    onSubmit: (gifUrl: String?, imageUrl: String?) -> Unit,
    onSignIn: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var attachedGif by remember { mutableStateOf<String?>(null) }
    var attachedImage by remember { mutableStateOf<String?>(null) }
    var uploadingImage by remember { mutableStateOf(false) }
    var mediaError by remember { mutableStateOf<String?>(null) }
    var showGifPicker by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        uploadingImage = true
        mediaError = null
        scope.launch {
            runCatching {
                val (bytes, name, mime) = readUriBytes(context, uri)
                Graph.repo.uploadCommentImage(bytes, name, mime)
            }.onSuccess { url ->
                attachedImage = url
                attachedGif = null
            }.onFailure { err ->
                mediaError = err.message ?: "Could not upload image."
            }
            uploadingImage = false
        }
    }

    if (!signedIn) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AsuraBg)
                .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(AsuraPurple.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    tint = AsuraAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Join the discussion",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Text(
                    text = "Sign in to comment, reply, and vote.",
                    fontSize = 11.5.sp,
                    color = AsuraTextSubtle,
                )
            }
            Button(
                onClick = onSignIn,
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
            ) {
                Text("Sign in", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        return
    }

    val previewUrl = attachedGif ?: attachedImage
    val canSend = (text.isNotBlank() || previewUrl != null) && !posting && !uploadingImage

    UnifiedCommentComposerCard(
        state = ComposerCardState(
            text = text,
            placeholder = placeholder,
            submitLabel = "Post",
            canSubmit = canSend,
            submitting = posting,
            uploadingImage = uploadingImage,
            gifSelected = attachedGif != null,
            imageSelected = attachedImage != null,
            previewUrl = previewUrl,
            previewBadge = if (attachedGif != null) "GIF" else "IMAGE",
            errorText = mediaError,
            showSpoilerButton = true,
            containerColor = AsuraBg,
            minLines = 2,
            mentionCandidates = mentionCandidates,
        ),
        callbacks = ComposerCardCallbacks(
            onTextChange = onTextChange,
            onOpenGif = { showGifPicker = true },
            onOpenImage = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onInsertSpoiler = {
                val sep = if (text.isNotEmpty() && !text.endsWith(" ") && !text.endsWith("\n")) " " else ""
                onTextChange("$text${sep}||spoiler||")
            },
            onRemoveMedia = {
                attachedGif = null
                attachedImage = null
            },
            onDismissError = { mediaError = null },
            onSubmit = {
                val gif = attachedGif
                val img = attachedImage
                attachedGif = null
                attachedImage = null
                onSubmit(gif, img)
            },
        ),
    )

    if (showGifPicker) {
        GifPickerDialog(
            signedIn = signedIn,
            onSelect = { gif ->
                attachedGif = gif.url
                attachedImage = null
                mediaError = null
                showGifPicker = false
            },
            onDismiss = { showGifPicker = false },
        )
    }
}

private data class ComposerCardState(
    val text: String,
    val placeholder: String,
    val submitLabel: String,
    val canSubmit: Boolean,
    val submitting: Boolean,
    val uploadingImage: Boolean,
    val gifSelected: Boolean,
    val imageSelected: Boolean,
    val previewUrl: String?,
    val previewBadge: String,
    val errorText: String?,
    val showSpoilerButton: Boolean,
    val containerColor: Color,
    val minLines: Int,
    val replyTargetUsername: String? = null,
    val mentionCandidates: List<String> = emptyList(),
)

private data class ComposerCardCallbacks(
    val onTextChange: (String) -> Unit,
    val onCancelReply: (() -> Unit)? = null,
    val onOpenGif: () -> Unit,
    val onOpenImage: () -> Unit,
    val onInsertSpoiler: (() -> Unit)? = null,
    val onRemoveMedia: () -> Unit,
    val onDismissError: () -> Unit,
    val onSubmit: () -> Unit,
)

/**
 * Clean, website-inspired unified composer card: full-width borderless input on top,
 * attached media preview inline, hairline divider, and compact pill toolbar + primary CTA below.
 */
@Composable
private fun UnifiedCommentComposerCard(
    state: ComposerCardState,
    callbacks: ComposerCardCallbacks,
) {
    var focused by remember { mutableStateOf(false) }
    var previewMode by remember { mutableStateOf(false) }
    val borderColor = if (focused) AsuraPurple else AsuraOutline
    val shape = RoundedCornerShape(12.dp)

    val activeMention = remember(state.text, state.mentionCandidates) {
        if (state.mentionCandidates.isEmpty()) return@remember emptyList()
        val match = Regex("(?:^|\\s)@([A-Za-z0-9_.-]{0,20})$").find(state.text) ?: return@remember emptyList()
        val partial = match.groupValues[1].lowercase()
        state.mentionCandidates
            .filter { partial.isEmpty() || it.lowercase().contains(partial) }
            .take(6)
    }

    fun appendToken(token: String) {
        val sep = if (state.text.isNotEmpty() && !state.text.endsWith(" ") && !state.text.endsWith("\n")) " " else ""
        callbacks.onTextChange("${state.text}$sep$token")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(state.containerColor)
            .border(1.dp, borderColor, shape),
    ) {
        if (state.replyTargetUsername != null && callbacks.onCancelReply != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AsuraPurple.copy(alpha = 0.09f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Replying to @${state.replyTargetUsername}",
                    fontSize = 11.5.sp,
                    color = AsuraAccent,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = callbacks.onCancelReply)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel reply",
                        tint = AsuraTextMuted,
                        modifier = Modifier.size(13.dp),
                    )
                    Text("Cancel", fontSize = 11.sp, color = AsuraTextMuted, fontWeight = FontWeight.Medium)
                }
            }
            HorizontalDivider(color = AsuraOutline.copy(alpha = 0.55f), thickness = 1.dp)
        }

        if (state.showSpoilerButton) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FormatQuickChip(label = "B", bold = true) { appendToken("**bold**") }
                FormatQuickChip(label = "I", italic = true) { appendToken("*italic*") }
                FormatQuickChip(label = "S", strike = true) { appendToken("~~strike~~") }
                FormatQuickChip(label = "||Spoiler||") { appendToken("||spoiler||") }
                Spacer(Modifier.weight(1f))
                if (state.text.isNotBlank()) {
                    Text(
                        text = if (previewMode) "Edit" else "Preview",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (previewMode) Color.White else AsuraAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (previewMode) AsuraPurple else AsuraPurple.copy(alpha = 0.16f))
                            .clickable { previewMode = !previewMode }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
            HorizontalDivider(color = AsuraOutline.copy(alpha = 0.35f), thickness = 1.dp)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = if (state.minLines >= 2) 56.dp else 42.dp)
                .padding(horizontal = 14.dp, vertical = 11.dp),
        ) {
            if (previewMode && state.text.isNotBlank()) {
                FormattedCommentText(content = state.text)
            } else {
                if (state.text.isEmpty()) {
                    Text(
                        text = state.placeholder,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = AsuraTextSubtle,
                    )
                }
                BasicTextField(
                    value = state.text,
                    onValueChange = callbacks.onTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                    ),
                    cursorBrush = SolidColor(AsuraPurple),
                    minLines = state.minLines,
                    maxLines = 5,
                )
            }
        }

        if (activeMention.isNotEmpty() && !previewMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(start = 10.dp, end = 10.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                activeMention.forEach { uname ->
                    Text(
                        text = "@$uname",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AsuraAccent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(AsuraPurple.copy(alpha = 0.18f))
                            .border(1.dp, AsuraPurple.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                            .clickable {
                                val updated = state.text.replace(
                                    Regex("(^|\\s)@[A-Za-z0-9_.-]{0,20}$"),
                                    "$1@$uname ",
                                )
                                callbacks.onTextChange(updated)
                            }
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }

        if (state.previewUrl != null) {
            Box(modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp)) {
                MediaAttachmentPreview(
                    url = state.previewUrl,
                    badge = state.previewBadge,
                    onRemove = callbacks.onRemoveMedia,
                )
            }
        }

        if (state.errorText != null) {
            Text(
                text = state.errorText,
                fontSize = 11.sp,
                color = AsuraDropped,
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 8.dp)
                    .clickable(onClick = callbacks.onDismissError),
            )
        }

        HorizontalDivider(color = AsuraOutline.copy(alpha = 0.55f), thickness = 1.dp)

        ComposerActionToolbar(state = state, callbacks = callbacks)
    }
}

@Composable
private fun FormatQuickChip(
    label: String,
    bold: Boolean = false,
    italic: Boolean = false,
    strike: Boolean = false,
    onClick: () -> Unit,
) {
    Text(
        text = label,
        fontSize = 11.sp,
        fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Medium,
        fontStyle = if (italic) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal,
        textDecoration = if (strike) androidx.compose.ui.text.style.TextDecoration.LineThrough else androidx.compose.ui.text.style.TextDecoration.None,
        color = AsuraTextMuted,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(AsuraSurfaceHigh.copy(alpha = 0.65f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun ComposerActionToolbar(
    state: ComposerCardState,
    callbacks: ComposerCardCallbacks,
) {
    val actionsEnabled = !state.submitting && !state.uploadingImage
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        ComposerToolChip(
            icon = Icons.Default.GifBox,
            label = "GIF",
            active = state.gifSelected,
            enabled = actionsEnabled,
            onClick = callbacks.onOpenGif,
        )
        ComposerToolChip(
            icon = Icons.Outlined.Image,
            label = "Image",
            active = state.imageSelected,
            loading = state.uploadingImage,
            enabled = actionsEnabled,
            onClick = callbacks.onOpenImage,
        )
        if (state.showSpoilerButton && callbacks.onInsertSpoiler != null) {
            ComposerToolChip(
                icon = Icons.Default.VisibilityOff,
                label = "Spoiler",
                active = false,
                enabled = actionsEnabled,
                onClick = callbacks.onInsertSpoiler,
            )
        }
        Spacer(Modifier.weight(1f))
        Button(
            onClick = callbacks.onSubmit,
            enabled = state.canSubmit,
            shape = RoundedCornerShape(8.dp),
            contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp),
            modifier = Modifier.height(32.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = AsuraPurple,
                contentColor = Color.White,
                disabledContainerColor = AsuraSurfaceHigh,
                disabledContentColor = AsuraTextSubtle,
            ),
        ) {
            if (state.submitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = Color.White,
                )
            } else {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = null,
                    modifier = Modifier.size(13.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = state.submitLabel,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun ComposerToolChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    val chipShape = RoundedCornerShape(8.dp)
    val bg = when {
        active -> AsuraPurple.copy(alpha = 0.22f)
        else -> AsuraSurfaceHigh.copy(alpha = 0.72f)
    }
    val fg = when {
        !enabled -> AsuraTextSubtle
        active -> AsuraAccent
        else -> AsuraTextMuted
    }
    val border = if (active) AsuraPurple.copy(alpha = 0.65f) else Color.Transparent

    Row(
        modifier = Modifier
            .height(32.dp)
            .clip(chipShape)
            .background(bg)
            .border(1.dp, border, chipShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(13.dp),
                strokeWidth = 1.8.dp,
                color = AsuraAccent,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(15.dp),
            )
        }
        Text(
            text = label,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
        )
    }
}

@Composable
fun CommentCard(
    comment: CommentItem,
    replies: List<CommentItem>,
    repliesExpanded: Boolean,
    repliesLoading: Boolean,
    currentUserId: Long?,
    signedIn: Boolean,
    callbacks: CommentCallbacks,
    isReply: Boolean = false,
    rootParentId: Long = comment.id,
) {
    var replyOpen by remember { mutableStateOf(false) }
    var showAllReplies by remember(comment.id, repliesExpanded) { mutableStateOf(false) }
    var lightboxUrl by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var editText by remember(comment.content) { mutableStateOf(comment.content) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showVotersDialog by remember { mutableStateOf(false) }

    val isOwner = currentUserId != null && currentUserId > 0L && comment.user.id == currentUserId
    val totalReplies = maxOf(comment.replyCount, replies.size)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (isReply) AsuraBg.copy(alpha = 0.7f) else AsuraBg.copy(alpha = 0.55f))
            .border(1.dp, AsuraOutline.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
            .padding(10.dp),
    ) {
        CommentAuthorHeader(
            comment = comment,
            isReply = isReply,
            onOpenProfile = { callbacks.onOpenProfile(comment.user.username) },
        )

        Spacer(Modifier.height(6.dp))

        CommentBodyContent(
            comment = comment,
            editing = editing,
            editText = editText,
            onEditTextChange = { editText = it },
            onCancelEdit = {
                editing = false
                editText = comment.content
            },
            onSaveEdit = {
                callbacks.onEdit(comment.id, editText)
                editing = false
            },
            onOpenMedia = { url -> lightboxUrl = url },
        )

        Spacer(Modifier.height(6.dp))

        CommentActionsRow(
            comment = comment,
            signedIn = signedIn,
            isOwner = isOwner,
            editing = editing,
            onVote = callbacks.onVote,
            onToggleReply = { if (signedIn) replyOpen = !replyOpen else callbacks.onSignInPrompt() },
            onStartEdit = { editing = true },
            onRequestDelete = { showDeleteConfirm = true },
            onRequestReport = { if (signedIn) showReportDialog = true else callbacks.onSignInPrompt() },
            onBlockUser = {
                if (signedIn) callbacks.onBlock(comment.user.id, comment.user.username)
                else callbacks.onSignInPrompt()
            },
            onAddFriend = {
                if (signedIn) callbacks.onAddFriend(comment.user.username)
                else callbacks.onSignInPrompt()
            },
            onViewLikes = { if (signedIn) showVotersDialog = true else callbacks.onSignInPrompt() },
            onViewProfile = { callbacks.onOpenProfile(comment.user.username) },
            onSignInPrompt = callbacks.onSignInPrompt,
        )

        // Website-exact Show/Hide replies toggle on top-level comments
        if (!isReply && totalReplies > 0) {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = !repliesLoading) { callbacks.onToggleReplies(comment) }
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (repliesLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = AsuraAccent)
                } else {
                    Icon(
                        imageVector = if (repliesExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = null,
                        tint = AsuraAccent,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.ChatBubbleOutline,
                    contentDescription = null,
                    tint = AsuraAccent,
                    modifier = Modifier.size(13.dp),
                )
                val unit = if (totalReplies == 1) "reply" else "replies"
                Text(
                    text = if (repliesExpanded) "Hide $totalReplies $unit" else "Show $totalReplies $unit",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = AsuraAccent,
                )
            }
        }

        // Inline reply composer — works on BOTH top-level comments AND nested replies!
        if (replyOpen) {
            InlineReplyComposer(
                targetUsername = comment.user.username,
                initialMention = if (isReply) "@${comment.user.username} " else "",
                signedIn = signedIn,
                onCancel = { replyOpen = false },
                onSubmit = { text, gif, img ->
                    callbacks.onReply(rootParentId, text, gif, img)
                    replyOpen = false
                },
            )
        }

        // Collapsible nested replies (website shows 3 first + "Show X more replies")
        if (!isReply && repliesExpanded && replies.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            val visibleReplies = if (showAllReplies || replies.size <= 3) replies else replies.take(3)
            Column(
                modifier = Modifier.padding(start = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                visibleReplies.forEach { reply ->
                    CommentCard(
                        comment = reply,
                        replies = emptyList(),
                        repliesExpanded = false,
                        repliesLoading = false,
                        currentUserId = currentUserId,
                        signedIn = signedIn,
                        callbacks = callbacks,
                        isReply = true,
                        rootParentId = comment.id,
                    )
                }
                if (!showAllReplies && replies.size > 3) {
                    val remaining = replies.size - 3
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { showAllReplies = true }
                            .padding(horizontal = 4.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = AsuraAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Show $remaining more ${if (remaining == 1) "reply" else "replies"}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = AsuraAccent,
                        )
                    }
                }
            }
        }
    }

    lightboxUrl?.let { url ->
        MediaLightboxDialog(
            url = url,
            signedIn = signedIn,
            onDismiss = { lightboxUrl = null },
        )
    }

    if (showReportDialog) {
        ReportCommentDialog(
            onDismiss = { showReportDialog = false },
            onSubmit = { reason, note ->
                showReportDialog = false
                callbacks.onReport(comment.id, reason, note)
            },
        )
    }

    if (showDeleteConfirm) {
        DeleteCommentConfirmDialog(
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                callbacks.onDelete(comment.id)
            },
        )
    }

    if (showVotersDialog) {
        CommentVotersDialog(
            commentId = comment.id,
            canSeeDislikes = isOwner,
            onOpenProfile = callbacks.onOpenProfile,
            onDismiss = { showVotersDialog = false },
        )
    }
}

@Composable
private fun CommentAuthorHeader(
    comment: CommentItem,
    isReply: Boolean,
    onOpenProfile: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            modifier = Modifier
                .weight(1f, fill = false)
                .clip(RoundedCornerShape(6.dp))
                .clickable(onClick = onOpenProfile),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
            )
        }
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
}

@Composable
private fun CommentBodyContent(
    comment: CommentItem,
    editing: Boolean,
    editText: String,
    onEditTextChange: (String) -> Unit,
    onCancelEdit: () -> Unit,
    onSaveEdit: () -> Unit,
    onOpenMedia: (String) -> Unit,
) {
    if (editing) {
        var focused by remember { mutableStateOf(false) }
        val editShape = RoundedCornerShape(10.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(editShape)
                .background(AsuraSurface)
                .border(1.dp, if (focused) AsuraPurple else AsuraOutline, editShape),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                BasicTextField(
                    value = editText,
                    onValueChange = onEditTextChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { focused = it.isFocused },
                    textStyle = TextStyle(color = Color.White, fontSize = 13.5.sp, lineHeight = 19.sp),
                    cursorBrush = SolidColor(AsuraPurple),
                    maxLines = 5,
                )
            }
            HorizontalDivider(color = AsuraOutline.copy(alpha = 0.55f), thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onCancelEdit,
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                ) {
                    Text("Cancel", fontSize = 12.sp, color = AsuraTextMuted)
                }
                Button(
                    onClick = onSaveEdit,
                    enabled = editText.isNotBlank(),
                    shape = RoundedCornerShape(7.dp),
                    modifier = Modifier.height(30.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AsuraPurple,
                        disabledContainerColor = AsuraSurfaceHigh,
                        disabledContentColor = AsuraTextSubtle,
                    ),
                ) {
                    Text("Save", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        return
    }

    if (comment.content.isNotBlank()) {
        FormattedCommentText(content = comment.content)
    }
    if (comment.mediaUrls.isNotEmpty()) {
        Spacer(Modifier.height(if (comment.content.isNotBlank()) 8.dp else 2.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            comment.mediaUrls.forEach { url ->
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(url)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Comment attachment",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 96.dp, max = 220.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(AsuraSurface)
                        .border(1.dp, AsuraOutline.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .clickable { onOpenMedia(url) },
                )
            }
        }
    }
}

@Composable
private fun CommentActionsRow(
    comment: CommentItem,
    signedIn: Boolean,
    isOwner: Boolean,
    editing: Boolean,
    onVote: (Long, Int) -> Unit,
    onToggleReply: () -> Unit,
    onStartEdit: () -> Unit,
    onRequestDelete: () -> Unit,
    onRequestReport: () -> Unit,
    onBlockUser: () -> Unit,
    onAddFriend: () -> Unit,
    onViewLikes: () -> Unit,
    onViewProfile: () -> Unit,
    onSignInPrompt: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier.fillMaxWidth(),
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

        // Reply button enabled on BOTH top-level comments AND nested replies (1:1 with website)
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .clickable(onClick = onToggleReply)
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

        Spacer(Modifier.weight(1f))

        // Website 3-dot more actions menu (Edit/Delete/View Likes for own; Profile/Add Friend/View Likes/Report/Block for others)
        Box {
            Icon(
                imageVector = Icons.Default.MoreVert,
                contentDescription = "Comment actions",
                tint = AsuraTextSubtle,
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable { menuExpanded = true }
                    .padding(2.dp),
            )
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = AsuraSurface,
            ) {
                if (isOwner && !editing) {
                    DropdownMenuItem(
                        text = { Text("Edit", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = AsuraTextMuted, modifier = Modifier.size(17.dp)) },
                        onClick = {
                            menuExpanded = false
                            onStartEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("View Likes", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Outlined.ThumbUp, contentDescription = null, tint = AsuraTextMuted, modifier = Modifier.size(17.dp)) },
                        onClick = {
                            menuExpanded = false
                            onViewLikes()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete", color = AsuraDropped, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = AsuraDropped, modifier = Modifier.size(17.dp)) },
                        onClick = {
                            menuExpanded = false
                            onRequestDelete()
                        },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text("View Profile", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = AsuraTextMuted, modifier = Modifier.size(17.dp)) },
                        onClick = {
                            menuExpanded = false
                            onViewProfile()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Add Friend", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.PersonAdd, contentDescription = null, tint = AsuraTextMuted, modifier = Modifier.size(17.dp)) },
                        onClick = {
                            menuExpanded = false
                            onAddFriend()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("View Likes", color = Color.White, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Outlined.ThumbUp, contentDescription = null, tint = AsuraTextMuted, modifier = Modifier.size(17.dp)) },
                        onClick = {
                            menuExpanded = false
                            onViewLikes()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Report Comment", color = AsuraGold, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Flag, contentDescription = null, tint = AsuraGold, modifier = Modifier.size(17.dp)) },
                        onClick = {
                            menuExpanded = false
                            onRequestReport()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Block User", color = AsuraDropped, fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Default.Block, contentDescription = null, tint = AsuraDropped, modifier = Modifier.size(17.dp)) },
                        onClick = {
                            menuExpanded = false
                            onBlockUser()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineReplyComposer(
    targetUsername: String,
    initialMention: String,
    signedIn: Boolean,
    onCancel: () -> Unit,
    onSubmit: (text: String, gifUrl: String?, imageUrl: String?) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var replyText by remember(initialMention) { mutableStateOf(initialMention) }
    var replyGif by remember { mutableStateOf<String?>(null) }
    var replyImage by remember { mutableStateOf<String?>(null) }
    var replyUploading by remember { mutableStateOf(false) }
    var replyError by remember { mutableStateOf<String?>(null) }
    var showGifPicker by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        replyUploading = true
        replyError = null
        scope.launch {
            runCatching {
                val (bytes, name, mime) = readUriBytes(context, uri)
                Graph.repo.uploadCommentImage(bytes, name, mime)
            }.onSuccess { url ->
                replyImage = url
                replyGif = null
            }.onFailure { err ->
                replyError = err.message ?: "Could not upload image."
            }
            replyUploading = false
        }
    }

    val preview = replyGif ?: replyImage
    val canReply = (replyText.isNotBlank() || preview != null) && !replyUploading

    Spacer(Modifier.height(8.dp))
    UnifiedCommentComposerCard(
        state = ComposerCardState(
            text = replyText,
            placeholder = "Write a reply to $targetUsername…",
            submitLabel = "Reply",
            canSubmit = canReply,
            submitting = false,
            uploadingImage = replyUploading,
            gifSelected = replyGif != null,
            imageSelected = replyImage != null,
            previewUrl = preview,
            previewBadge = if (replyGif != null) "GIF" else "IMAGE",
            errorText = replyError,
            showSpoilerButton = false,
            containerColor = AsuraSurface,
            minLines = 1,
            replyTargetUsername = targetUsername,
        ),
        callbacks = ComposerCardCallbacks(
            onTextChange = { replyText = it },
            onCancelReply = onCancel,
            onOpenGif = { showGifPicker = true },
            onOpenImage = {
                photoPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onRemoveMedia = {
                replyGif = null
                replyImage = null
            },
            onDismissError = { replyError = null },
            onSubmit = {
                onSubmit(replyText, replyGif, replyImage)
                replyText = ""
                replyGif = null
                replyImage = null
            },
        ),
    )

    if (showGifPicker) {
        GifPickerDialog(
            signedIn = signedIn,
            onSelect = { gif ->
                replyGif = gif.url
                replyImage = null
                showGifPicker = false
            },
            onDismiss = { showGifPicker = false },
        )
    }
}

@Composable
private fun MediaAttachmentPreview(
    url: String,
    badge: String,
    onRemove: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(AsuraBg)
            .border(1.dp, AsuraPurple.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .padding(4.dp),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(true).build(),
            contentDescription = "Attached media",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(width = 110.dp, height = 78.dp)
                .clip(RoundedCornerShape(6.dp)),
        )
        Text(
            text = badge,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color.White,
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color.Black.copy(alpha = 0.72f))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        )
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .size(22.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.78f))
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Close, contentDescription = "Remove attachment", tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun GifPickerDialog(
    signedIn: Boolean,
    onSelect: (GifItem) -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) } // 0 = Trending/Search, 1 = Favorites
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<GifItem>>(emptyList()) }
    var favorites by remember { mutableStateOf<List<GifItem>>(emptyList()) }
    var favoriteUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(signedIn) {
        if (signedIn) {
            val favs = runCatching { Graph.repo.favoriteGifs() }.getOrDefault(emptyList())
            favorites = favs
            favoriteUrls = favs.mapTo(HashSet()) { it.url }
        }
    }

    LaunchedEffect(tab, query) {
        if (tab == 0) {
            if (query.isNotBlank()) delay(250)
            loading = true
            results = runCatching { Graph.repo.searchGifs(query) }.getOrDefault(emptyList())
            loading = false
        } else {
            loading = true
            val favs = if (signedIn) runCatching { Graph.repo.favoriteGifs() }.getOrDefault(emptyList()) else emptyList()
            favorites = favs
            favoriteUrls = favs.mapTo(HashSet()) { it.url }
            loading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 32.dp)
                .heightIn(min = 380.dp, max = 560.dp),
            shape = RoundedCornerShape(16.dp),
            color = AsuraSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, AsuraOutline),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Choose a GIF",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = AsuraTextMuted)
                    }
                }

                AsuraSegmentedTabs(
                    options = listOf(0 to "Search & Trending", 1 to "Favorites (${favoriteUrls.size})"),
                    selected = tab,
                    onSelect = { tab = it },
                )

                if (tab == 0) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("Search Asura GIFs…", fontSize = 13.sp, color = AsuraTextSubtle) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AsuraTextSubtle) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = AsuraBg,
                            unfocusedContainerColor = AsuraBg,
                            focusedBorderColor = AsuraPurple,
                            unfocusedBorderColor = AsuraOutline,
                        ),
                    )
                }

                val list = if (tab == 0) results else favorites
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(color = AsuraPurple) }

                    list.isEmpty() -> Box(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (tab == 1) "No favorite GIFs yet." else "No GIFs found.",
                            color = AsuraTextSubtle,
                            fontSize = 13.sp,
                        )
                    }

                    else -> LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(list, key = { "${it.id}-${it.url}" }) { gif ->
                            val isFav = gif.url in favoriteUrls
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.25f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AsuraBg)
                                    .border(1.dp, AsuraOutline, RoundedCornerShape(8.dp))
                                    .clickable { onSelect(gif) },
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(LocalContext.current)
                                        .data(gif.thumbnailUrl)
                                        .crossfade(true)
                                        .build(),
                                    contentDescription = gif.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (signedIn) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(26.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.65f))
                                            .clickable {
                                                val next = !isFav
                                                favoriteUrls = if (next) favoriteUrls + gif.url else favoriteUrls - gif.url
                                                if (!next) favorites = favorites.filterNot { it.url == gif.url }
                                                scope.launch {
                                                    runCatching { Graph.repo.setFavoriteGif(gif.url, next) }
                                                }
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Default.Star else Icons.Default.StarBorder,
                                            contentDescription = "Favorite GIF",
                                            tint = if (isFav) AsuraGold else Color.White,
                                            modifier = Modifier.size(15.dp),
                                        )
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
private fun MediaLightboxDialog(
    url: String,
    signedIn: Boolean,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var favorited by remember(url) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.92f))
                .clickable(onClick = onDismiss),
        ) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(url)
                    .crossfade(true)
                    .build(),
                contentDescription = "Full media preview",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.Center)
                    .padding(16.dp),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 42.dp, end = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (signedIn) {
                    IconButton(
                        onClick = {
                            val next = !favorited
                            favorited = next
                            scope.launch { runCatching { Graph.repo.setFavoriteGif(url, next) } }
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.65f)),
                    ) {
                        Icon(
                            imageVector = if (favorited) Icons.Default.Star else Icons.Default.StarBorder,
                            contentDescription = "Favorite GIF",
                            tint = if (favorited) AsuraGold else Color.White,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.65f)),
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close preview", tint = Color.White)
                }
            }
        }
    }
}

private suspend fun readUriBytes(
    context: android.content.Context,
    uri: Uri,
): Triple<ByteArray, String, String> = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri) ?: "image/jpeg"
    val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
        if (c.moveToFirst()) c.getString(0) else null
    } ?: when {
        mime.contains("gif") -> "upload.gif"
        mime.contains("png") -> "upload.png"
        mime.contains("webp") -> "upload.webp"
        else -> "upload.jpg"
    }
    val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw java.io.IOException("Could not read selected image.")
    Triple(bytes, name, mime)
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
