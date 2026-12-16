package app.asura.reader.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.CommentUser
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraDropped
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import coil.compose.AsyncImage
import coil.request.ImageRequest

/** Pure markdown/mention/spoiler tokenizer for Asura comments (JVM-testable). */
object CommentRichText {
    sealed interface Segment {
        data class Plain(val text: String) : Segment
        data class Bold(val text: String) : Segment
        data class Italic(val text: String) : Segment
        data class Strike(val text: String) : Segment
        data class Spoiler(val text: String) : Segment
        data class Mention(val username: String) : Segment
    }

    private val TOKEN_REGEX = Regex(
        """(\|\|(.+?)\|\|)|(\*\*(.+?)\*\*)|(~~(.+?)~~)|(\*([^*\n]+?)\*)|(@([a-zA-Z0-9_-]{2,32}))""",
    )

    fun parse(input: String): List<Segment> {
        if (input.isEmpty()) return emptyList()
        val out = mutableListOf<Segment>()
        var cursor = 0
        for (match in TOKEN_REGEX.findAll(input)) {
            if (match.range.first > cursor) {
                out += Segment.Plain(input.substring(cursor, match.range.first))
            }
            when {
                match.groups[2] != null -> out += Segment.Spoiler(match.groups[2]!!.value)
                match.groups[4] != null -> out += Segment.Bold(match.groups[4]!!.value)
                match.groups[6] != null -> out += Segment.Strike(match.groups[6]!!.value)
                match.groups[8] != null -> out += Segment.Italic(match.groups[8]!!.value)
                match.groups[10] != null -> out += Segment.Mention(match.groups[10]!!.value)
            }
            cursor = match.range.last + 1
        }
        if (cursor < input.length) {
            out += Segment.Plain(input.substring(cursor))
        }
        return out
    }
}

@Composable
fun FormattedCommentText(
    content: String,
    modifier: Modifier = Modifier,
) {
    val segments = remember(content) { CommentRichText.parse(content) }
    val hasSpoiler = remember(segments) { segments.any { it is CommentRichText.Segment.Spoiler } }
    var spoilersRevealed by remember(content) { mutableStateOf(false) }

    val annotated: AnnotatedString = remember(segments, spoilersRevealed) {
        buildAnnotatedString {
            for (seg in segments) {
                when (seg) {
                    is CommentRichText.Segment.Plain -> append(seg.text)
                    is CommentRichText.Segment.Bold -> withStyle(
                        SpanStyle(fontWeight = FontWeight.Bold, color = Color.White),
                    ) { append(seg.text) }
                    is CommentRichText.Segment.Italic -> withStyle(
                        SpanStyle(fontStyle = FontStyle.Italic),
                    ) { append(seg.text) }
                    is CommentRichText.Segment.Strike -> withStyle(
                        SpanStyle(textDecoration = TextDecoration.LineThrough, color = AsuraTextSubtle),
                    ) { append(seg.text) }
                    is CommentRichText.Segment.Mention -> withStyle(
                        SpanStyle(
                            color = AsuraAccent,
                            fontWeight = FontWeight.SemiBold,
                            background = AsuraPurple.copy(alpha = 0.22f),
                        ),
                    ) { append("@${seg.username}") }
                    is CommentRichText.Segment.Spoiler -> {
                        if (spoilersRevealed) {
                            withStyle(
                                SpanStyle(
                                    color = Color(0xFFE4E4E7),
                                    background = Color(0xFF3F3F46),
                                ),
                            ) { append(" ${seg.text} ") }
                        } else {
                            withStyle(
                                SpanStyle(
                                    color = Color(0xFF52525B),
                                    background = Color(0xFF52525B),
                                ),
                            ) { append(" ${seg.text} ") }
                        }
                    }
                }
            }
        }
    }

    Column(modifier = modifier) {
        Text(
            text = annotated,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            color = AsuraTextMuted,
            modifier = if (hasSpoiler) Modifier.clickable { spoilersRevealed = !spoilersRevealed } else Modifier,
        )
        if (hasSpoiler && !spoilersRevealed) {
            Text(
                text = "Tap to reveal spoiler",
                fontSize = 10.sp,
                color = AsuraTextSubtle,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

@Composable
fun ReportCommentDialog(
    onDismiss: () -> Unit,
    onSubmit: (reason: String, explanation: String) -> Unit,
) {
    val reasons = listOf(
        "spam" to "Spam / Advertising",
        "harassment" to "Harassment / Bullying",
        "hate_speech" to "Hate Speech",
        "inappropriate" to "Inappropriate Content",
        "spoiler" to "Unmarked Spoiler",
        "vote_manipulation" to "Vote Manipulation / Alt Accounts",
        "other" to "Other",
    )
    var selected by remember { mutableStateOf(reasons.first().first) }
    var note by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AsuraSurface,
        title = { Text("Report Comment", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                reasons.forEach { (id, label) ->
                    val active = selected == id
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) AsuraPurple.copy(alpha = 0.22f) else AsuraSurfaceHigh)
                            .border(1.dp, if (active) AsuraPurple else AsuraOutline, RoundedCornerShape(8.dp))
                            .clickable { selected = id }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = label,
                            color = if (active) Color.White else AsuraTextMuted,
                            fontSize = 13.sp,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    placeholder = { Text("Optional explanation…", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    shape = RoundedCornerShape(8.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(selected, note) },
                colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
            ) { Text("Report") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun DeleteCommentConfirmDialog(
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AsuraSurface,
        title = { Text("Delete Comment?", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Text(
                text = "This permanently removes your comment from Asura Scans.",
                color = AsuraTextMuted,
                fontSize = 13.sp,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = AsuraDropped),
            ) { Text("Delete") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
fun CommentVotersDialog(
    commentId: Long,
    canSeeDislikes: Boolean,
    onOpenProfile: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by remember { mutableIntStateOf(0) } // 0 = Upvotes, 1 = Downvotes
    var voters by remember { mutableStateOf<List<CommentUser>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(commentId, tab) {
        loading = true
        val type = if (tab == 1 && canSeeDislikes) "down" else "up"
        voters = runCatching { Graph.repo.commentVoters(commentId, type) }.getOrDefault(emptyList())
        loading = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = AsuraSurface,
        title = { Text("Comment Reactions", color = Color.White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (canSeeDislikes) {
                    AsuraSegmentedTabs(
                        options = listOf(0 to "Likes", 1 to "Dislikes"),
                        selected = tab,
                        onSelect = { tab = it },
                    )
                }
                when {
                    loading -> Box(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator(color = AsuraPurple) }

                    voters.isEmpty() -> Text(
                        text = if (tab == 1) "No dislikes." else "No likes yet (or requires Asura+).",
                        color = AsuraTextSubtle,
                        fontSize = 13.sp,
                    )

                    else -> LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(voters, key = { "${it.id}-${it.username}" }) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AsuraSurfaceHigh)
                                    .clickable {
                                        onDismiss()
                                        onOpenProfile(user.username)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (user.avatarUrl.isNotBlank()) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current).data(user.avatarUrl).crossfade(true).build(),
                                        contentDescription = user.username,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(26.dp).clip(CircleShape),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.size(26.dp).clip(CircleShape).background(AsuraSurface),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = AsuraTextSubtle, modifier = Modifier.size(14.dp))
                                    }
                                }
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = user.username,
                                    color = if (user.isPremium) AsuraGold else Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
