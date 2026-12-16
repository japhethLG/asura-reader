package app.asura.reader.ui.reader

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.remote.AsuraClient
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.remote.chapterLabel
import app.asura.reader.ui.common.Cover
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import java.time.Instant
import java.time.OffsetDateTime
import java.util.Locale
import kotlinx.coroutines.delay

/**
 * Website-matched Early Access / Premium lock screen (`LockedChapter.js`) with live countdown
 * timer and 5-token chapter unlock flow (`POST /api/tokens/spend`).
 */
@Composable
fun LockedChapterScreen(
    seriesTitle: String,
    seriesCover: String,
    chapterNumber: Double,
    chapterTitle: String?,
    unlockTimeIso: String?,
    signedIn: Boolean,
    tokenBalance: Int?,
    loadingBalance: Boolean,
    unlocking: Boolean,
    claimingDailyToken: Boolean,
    canClaimDailyToken: Boolean,
    unlockError: String?,
    previousChapter: ChapterRow?,
    onUnlockWithTokens: () -> Unit,
    onClaimDailyToken: () -> Unit,
    onRefreshBalance: () -> Unit,
    onRetryAccess: () -> Unit,
    onSignIn: () -> Unit,
    onPrevChapter: () -> Unit,
    onBack: () -> Unit,
) {
    val cost = AsuraClient.CHAPTER_UNLOCK_TOKEN_COST
    val targetEpochMs = remember(unlockTimeIso) { parseUnlockEpochMs(unlockTimeIso) }
    var nowMs by remember(targetEpochMs) { mutableLongStateOf(System.currentTimeMillis()) }
    var expiredTriggered by remember(targetEpochMs) { mutableStateOf(false) }
    var showConfirmDialog by remember { mutableStateOf(false) }

    val remainingMs = if (targetEpochMs != null) (targetEpochMs - nowMs).coerceAtLeast(0L) else 0L
    val hasActiveCountdown = targetEpochMs != null && remainingMs > 0L

    LaunchedEffect(targetEpochMs) {
        if (targetEpochMs == null) return@LaunchedEffect
        while (true) {
            nowMs = System.currentTimeMillis()
            if (targetEpochMs <= nowMs) {
                if (!expiredTriggered) {
                    expiredTriggered = true
                    onRetryAccess()
                }
                break
            }
            delay(1_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0D0B12)),
    ) {
        // Blurred series cover backdrop matching website LockedChapter
        if (seriesCover.isNotBlank()) {
            Cover(
                url = seriesCover,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .blur(18.dp)
                    .alpha(0.32f),
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color(0xFF0D0B12).copy(alpha = 0.72f),
                                Color(0xFF0D0B12),
                            ),
                        ),
                    ),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Main Lock Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF1A1625), Color(0xFF13111A)),
                        ),
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp)),
            ) {
                // Top violet glow hairline
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.68f)
                        .height(1.5.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(Color.Transparent, AsuraPurple.copy(alpha = 0.75f), Color.Transparent),
                            ),
                        ),
                )

                // Close button top-right
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(1.dp, Color.White.copy(alpha = 0.1f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp),
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    // Header: Cover + Early Access pill + Series Title + Chapter label
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 36.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        if (seriesCover.isNotBlank()) {
                            Cover(
                                url = seriesCover,
                                contentDescription = seriesTitle,
                                modifier = Modifier
                                    .size(width = 76.dp, height = 104.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(8.dp)),
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(AsuraPurple.copy(alpha = 0.24f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Lock,
                                    contentDescription = null,
                                    tint = AsuraAccent,
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = if (hasActiveCountdown) "EARLY ACCESS" else "PREMIUM ONLY",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AsuraAccent,
                                    letterSpacing = 0.6.sp,
                                )
                            }
                            Text(
                                text = seriesTitle.ifBlank { "Locked Chapter" },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val chSubtitle = buildString {
                                append(chapterNumber.chapterLabel())
                                if (!chapterTitle.isNullOrBlank()) append(" · $chapterTitle")
                            }
                            Text(
                                text = chSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = AsuraAccent,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Text(
                        text = if (hasActiveCountdown) {
                            "This chapter is in Early Access for Asura+ members and will become free for everyone soon, or unlock it immediately with tokens."
                        } else {
                            "This chapter is locked behind Early Access. Unlock it right away using your Asura tokens."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.65f),
                        lineHeight = 19.sp,
                    )

                    // Live Countdown Timer Box (matching website HH : MM : SS)
                    if (hasActiveCountdown) {
                        val totalSec = remainingMs / 1_000L
                        val hours = totalSec / 3_600L
                        val minutes = (totalSec % 3_600L) / 60L
                        val seconds = totalSec % 60L
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black.copy(alpha = 0.34f))
                                .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(10.dp))
                                .padding(vertical = 14.dp, horizontal = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "Becomes free for everyone in",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.55f),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CountdownUnit(value = hours, label = "HOURS")
                                Text(":", fontSize = 28.sp, fontWeight = FontWeight.Light, color = AsuraPurple.copy(alpha = 0.5f))
                                CountdownUnit(value = minutes, label = "MIN")
                                Text(":", fontSize = 28.sp, fontWeight = FontWeight.Light, color = AsuraPurple.copy(alpha = 0.5f))
                                CountdownUnit(value = seconds, label = "SEC")
                            }
                        }
                    }

                    // Unlock with Tokens Panel (matching website LockedChapter.js)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.035f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(10.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = AsuraGold,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "Unlock with Tokens",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White,
                                )
                            }
                            if (signedIn && tokenBalance != null) {
                                val label = if (tokenBalance == 1) "1 token" else "$tokenBalance tokens"
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AsuraAccent,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(AsuraPurple.copy(alpha = 0.22f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }

                        when {
                            !signedIn -> {
                                Text(
                                    text = "Sign in to your Asura Scans account to spend tokens and unlock early-access chapters.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AsuraTextMuted,
                                )
                                Button(
                                    onClick = onSignIn,
                                    modifier = Modifier.fillMaxWidth().height(46.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                                ) {
                                    Text("Sign in to Unlock", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                }
                            }

                            loadingBalance && tokenBalance == null -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = AsuraAccent,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Checking token balance…",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = AsuraTextMuted,
                                    )
                                }
                            }

                            tokenBalance != null && tokenBalance >= cost -> {
                                Button(
                                    onClick = { showConfirmDialog = true },
                                    enabled = !unlocking,
                                    modifier = Modifier.fillMaxWidth().height(48.dp),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                                ) {
                                    if (unlocking) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White,
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text("Unlocking…", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    } else {
                                        Text("Unlock with $cost Tokens", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
                                    }
                                }
                            }

                            tokenBalance != null -> {
                                val needed = (cost - tokenBalance).coerceAtLeast(1)
                                Text(
                                    text = "You need $needed more ${if (needed == 1) "token" else "tokens"}. Claim 1 free token daily.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AsuraTextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                LinearProgressIndicator(
                                    progress = { (tokenBalance.toFloat() / cost.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp)),
                                    color = AsuraPurple,
                                    trackColor = Color.White.copy(alpha = 0.08f),
                                )
                                if (canClaimDailyToken) {
                                    OutlinedButton(
                                        onClick = onClaimDailyToken,
                                        enabled = !claimingDailyToken,
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(vertical = 10.dp),
                                    ) {
                                        if (claimingDailyToken) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(15.dp),
                                                strokeWidth = 2.dp,
                                                color = AsuraAccent,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("Claiming free token…", color = AsuraAccent, fontSize = 13.sp)
                                        } else {
                                            Text("Claim Daily Free Token (+1)", color = AsuraAccent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }

                            else -> {
                                Text(
                                    text = "Token balance is unavailable right now. You can still try unlocking or refresh your balance.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AsuraTextMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = onRefreshBalance,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Refresh", fontSize = 13.sp)
                                    }
                                    Button(
                                        onClick = { showConfirmDialog = true },
                                        enabled = !unlocking,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                                    ) {
                                        Text("Unlock ($cost)", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        if (!unlockError.isNullOrBlank()) {
                            Text(
                                text = unlockError,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFF87171),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    // Bottom chapter navigation row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (previousChapter != null) {
                            OutlinedButton(
                                onClick = onPrevChapter,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.NavigateBefore,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text("Ch. ${previousChapter.number.chapterKey()}", fontSize = 13.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = onBack,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Back to Series", fontSize = 13.sp)
                        }
                    }

                    Text(
                        text = "Already unlocked on web? Tap to re-check access",
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraTextSubtle,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .clickable(onClick = onRetryAccess)
                            .padding(vertical = 4.dp),
                    )
                }
            }
        }
    }

    if (showConfirmDialog) {
        val remaining = tokenBalance?.let { (it - cost).coerceAtLeast(0) }
        AlertDialog(
            onDismissRequest = { showConfirmDialog = false },
            containerColor = AsuraSurface,
            title = { Text("Unlock ${chapterNumber.chapterLabel()}?", color = Color.White) },
            text = {
                Text(
                    text = buildString {
                        append("Spend $cost tokens to permanently unlock ${chapterNumber.chapterLabel()} of $seriesTitle.")
                        if (remaining != null) {
                            append("\n\nRemaining balance: $remaining ${if (remaining == 1) "token" else "tokens"}.")
                        }
                    },
                    color = AsuraTextMuted,
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmDialog = false
                        onUnlockWithTokens()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                ) {
                    Text("Spend $cost Tokens", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDialog = false }) {
                    Text("Cancel", color = AsuraTextSubtle)
                }
            },
        )
    }
}

@Composable
private fun CountdownUnit(value: Long, label: String) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(56.dp),
    ) {
        Text(
            text = String.format(Locale.US, "%02d", value.coerceAtLeast(0L)),
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = Color.White.copy(alpha = 0.45f),
            letterSpacing = 0.8.sp,
        )
    }
}

private fun parseUnlockEpochMs(iso: String?): Long? {
    if (iso.isNullOrBlank()) return null
    return runCatching { OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrNull()
        ?: runCatching { Instant.parse(iso).toEpochMilli() }.getOrNull()
}
