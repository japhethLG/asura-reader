package app.asura.reader.ui.account

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.Graph
import app.asura.reader.data.local.AccountSession
import app.asura.reader.data.work.DailyTokenClaimer
import app.asura.reader.data.work.DailyTokenPolicy
import app.asura.reader.data.work.DailyTokenTrigger
import app.asura.reader.ui.common.AsuraSiteLogo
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

private val MythicRed = Color(0xFFE11D48)
private val MythicBgStart = Color(0xFF2B121B)
private val MythicBgEnd = Color(0xFF1A141C)

/**
 * Top-right account avatar/menu trigger for main tab purple headers.
 * Shows the signed-in user's avatar (with unread dot if any) or a clean account icon.
 */
@Composable
fun AccountHeaderButton(
    onClick: () -> Unit,
    hasUpdate: Boolean = false,
) {
    val account by Graph.accountPrefs.session.collectAsStateWithLifecycle()
    val unreadNotifs by remember { Graph.repo.unreadLocalNotificationCount() }
        .collectAsStateWithLifecycle(initialValue = 0)
    val showDot = hasUpdate || unreadNotifs > 0
    IconButton(onClick = onClick) {
        Box(contentAlignment = Alignment.Center) {
            if (account != null && account!!.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = account!!.avatarUrl,
                    contentDescription = "Account menu",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                )
            } else if (account != null) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.22f))
                        .border(1.5.dp, Color.White.copy(alpha = 0.85f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = account!!.username.take(1).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Outlined.AccountCircle,
                    contentDescription = "Account & Settings",
                    tint = if (hasUpdate) AsuraGold else Color.White.copy(alpha = 0.95f),
                    modifier = Modifier.size(26.dp),
                )
            }
            if (showDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (hasUpdate) AsuraGold else AsuraAccent),
                )
            }
        }
    }
}

/**
 * Full-screen Asura Account Menu overlay matching the mobile website's UserMenu drawer:
 * Logo + Asura+ Crown + Close, User Banner, Asura+ Gradient Card, Profile / Messages /
 * For You (MYTHIC) / History / Settings, and bottom Sign Out button.
 */
@Composable
fun AsuraAccountMenuDialog(
    onDismiss: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenProfile: (String) -> Unit,
    onOpenNotifications: () -> Unit = {},
    onOpenMessages: () -> Unit,
    onOpenForYou: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenFeatureShowcase: () -> Unit = {},
    hasUnseenFeatures: Boolean = false,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
) {
    val account by Graph.accountPrefs.session.collectAsStateWithLifecycle()
    val appSettings by Graph.appPrefs.settings.collectAsStateWithLifecycle()
    val unreadLocalNotifs by remember { Graph.repo.unreadLocalNotificationCount() }
        .collectAsStateWithLifecycle(initialValue = 0)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var unreadMessages by remember { mutableIntStateOf(0) }
    var claimingToken by remember { mutableStateOf(false) }

    LaunchedEffect(account?.username) {
        unreadMessages = if (account != null) {
            runCatching { Graph.repo.unreadMessageCount() }.getOrDefault(0)
        } else {
            0
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = AsuraBg,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                // Top Bar: Hooded Logo (left) | Crown + Close (right)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsuraSiteLogo()
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "Asura Scans",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp,
                        modifier = Modifier.weight(1f),
                    )
                    // Purple Crown button (Asura+)
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AsuraPurple)
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://asurascans.com/asura-plus")),
                                    )
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = "Asura+",
                            tint = AsuraGold,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close account menu",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                ) {
                    // User Identity Banner (purple-tinted band matching website)
                    UserIdentityBanner(
                        account = account,
                        onSignIn = {
                            onDismiss()
                            onOpenLogin()
                        },
                        onClickProfile = {
                            val u = account?.username ?: return@UserIdentityBanner
                            onDismiss()
                            onOpenProfile(u)
                        },
                    )

                    HorizontalDivider(color = AsuraOutline.copy(alpha = 0.6f))

                    // Daily Free Token strip (hidden for active Premium/Mythic/Staff like website)
                    if (account != null && !account!!.hasPremium) {
                        val acc = account!!
                        val claimedToday = appSettings.lastTokenClaimUtcDay == DailyTokenPolicy.utcDayKey()
                        val balance = appSettings.lastKnownTokenBalance.coerceAtLeast(0)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(AsuraSurface)
                                .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.MonetizationOn,
                                contentDescription = null,
                                tint = AsuraGold,
                                modifier = Modifier.size(20.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$balance / 5 Free Tokens",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                )
                                Text(
                                    text = when {
                                        claimedToday -> "Claimed today · Auto-claim ${if (appSettings.autoClaimDailyToken) "ON" else "OFF"}"
                                        !acc.emailVerified -> "Verify your email to claim daily tokens"
                                        acc.tokenFeaturesDisabled ->
                                            "Auto-claim registers a chapter read before claiming"
                                        appSettings.autoClaimDailyToken && appSettings.dailyTokenOnlyOnRead ->
                                            "Auto-claims after reading a chapter"
                                        else -> "Daily free token ready to claim"
                                    },
                                    color = when {
                                        claimedToday -> Color(0xFF4ADE80)
                                        !acc.emailVerified -> AsuraTextSubtle
                                        else -> AsuraTextMuted
                                    },
                                    fontSize = 11.sp,
                                )
                            }
                            if (claimedToday) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Claimed today",
                                    tint = Color(0xFF4ADE80),
                                    modifier = Modifier.size(20.dp),
                                )
                            } else if (acc.emailVerified) {
                                Button(
                                    enabled = !claimingToken,
                                    onClick = {
                                        claimingToken = true
                                        scope.launch {
                                            DailyTokenClaimer.claimIfEligible(
                                                context = context,
                                                trigger = DailyTokenTrigger.MANUAL,
                                            )
                                            claimingToken = false
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AsuraPurple,
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(32.dp),
                                ) {
                                    if (claimingToken) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                                    } else {
                                        Text(
                                            text = "Claim",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Asura+ Premium Card (purple-to-gold gradient border)
                    Spacer(Modifier.height(10.dp))
                    AsuraPlusPromoCard(
                        account = account,
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse("https://asurascans.com/asura-plus")),
                                )
                            }
                        },
                    )
                    Spacer(Modifier.height(10.dp))

                    HorizontalDivider(color = AsuraOutline.copy(alpha = 0.6f))
                    Spacer(Modifier.height(4.dp))

                    // Menu rows matching website order & styling
                    AccountMenuItemRow(
                        icon = Icons.Default.Person,
                        title = "Profile",
                        subtitle = if (account != null) "View your public profile" else "Sign in to view your profile",
                        onClick = {
                            onDismiss()
                            val username = account?.username
                            if (!username.isNullOrBlank()) onOpenProfile(username) else onOpenLogin()
                        },
                    )

                    AccountMenuItemRow(
                        icon = Icons.Default.Notifications,
                        title = "Notifications",
                        subtitle = "Chapters, downloads, replies & alerts",
                        badgeCount = unreadLocalNotifs,
                        onClick = {
                            onDismiss()
                            onOpenNotifications()
                        },
                    )

                    AccountMenuItemRow(
                        icon = Icons.Outlined.ChatBubbleOutline,
                        title = "Messages",
                        subtitle = "Friends and direct messages",
                        badgeCount = unreadMessages,
                        onClick = {
                            onDismiss()
                            if (account != null) onOpenMessages() else onOpenLogin()
                        },
                    )

                    // For You (MYTHIC) highlighted crimson-tinted row
                    ForYouMenuItemRow(
                        onClick = {
                            onDismiss()
                            onOpenForYou()
                        },
                    )

                    AccountMenuItemRow(
                        icon = Icons.Default.History,
                        title = "History",
                        subtitle = "Your reading history",
                        onClick = {
                            onDismiss()
                            onOpenHistory()
                        },
                    )

                    AccountMenuItemRow(
                        icon = Icons.Default.VisibilityOff,
                        title = if (appSettings.incognitoMode) "Incognito Reading: ON" else "Incognito Reading",
                        subtitle = if (appSettings.incognitoMode) "History saving is paused" else "Pause saving reading history",
                        onClick = {
                            Graph.appPrefs.update { it.copy(incognitoMode = !it.incognitoMode) }
                        },
                    )

                    AccountMenuItemRow(
                        icon = Icons.Default.AutoAwesome,
                        title = if (hasUnseenFeatures) "Features & Guide · NEW" else "Features & Guide",
                        subtitle = "Smart Auto-Scroll, Eye-Pacing, Ambilight & Sync tour",
                        onClick = {
                            onDismiss()
                            onOpenFeatureShowcase()
                        },
                    )

                    AccountMenuItemRow(
                        icon = Icons.Default.Settings,
                        title = "Settings",
                        subtitle = "Manage your account & app",
                        onClick = {
                            onDismiss()
                            onOpenSettings()
                        },
                    )

                    Spacer(Modifier.height(12.dp))
                }

                // Bottom Pinned Sign out / Sign in button
                HorizontalDivider(color = AsuraOutline.copy(alpha = 0.6f))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    if (account != null) {
                        OutlinedButton(
                            onClick = {
                                onSignOut()
                                onDismiss()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, AsuraOutline),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = AsuraSurface,
                                contentColor = Color.White,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Sign out", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        }
                    } else {
                        Button(
                            onClick = {
                                onDismiss()
                                onOpenLogin()
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Login,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Sign in to Asura Scans", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UserIdentityBanner(
    account: AccountSession?,
    onSignIn: () -> Unit,
    onClickProfile: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        AsuraPurple.copy(alpha = 0.20f),
                        AsuraSurface.copy(alpha = 0.6f),
                    ),
                ),
            )
            .clickable { if (account != null) onClickProfile() else onSignIn() }
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (account != null) {
            if (account.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = account.avatarUrl,
                    contentDescription = account.username,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .border(2.dp, AsuraPurple.copy(alpha = 0.7f), CircleShape),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(AsuraPurple.copy(alpha = 0.35f))
                        .border(2.dp, AsuraPurple, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = account.username.take(1).uppercase(),
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 22.sp,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = account.username,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (account.hasPremium) {
                        Text(
                            text = account.role.uppercase().ifBlank { "PREMIUM" },
                            color = AsuraGold,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(AsuraGold.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
                if (account.email.isNotBlank()) {
                    Text(
                        text = account.email,
                        color = AsuraTextMuted,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(AsuraPurple.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = AsuraAccent,
                    modifier = Modifier.size(28.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Guest Reader",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                )
                Text(
                    text = "Sign in to sync bookmarks, history & comments",
                    color = AsuraTextMuted,
                    fontSize = 12.sp,
                )
            }
        }
    }
}

@Composable
private fun AsuraPlusPromoCard(
    account: AccountSession?,
    onClick: () -> Unit,
) {
    val gradientBorder = Brush.linearGradient(
        listOf(AsuraPurple, Color(0xFF7E57C2), AsuraGold),
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF231832),
                        Color(0xFF1C1722),
                        Color(0xFF282016),
                    ),
                ),
            )
            .border(1.5.dp, gradientBorder, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = null,
                    tint = AsuraGold,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = if (account?.hasPremium == true) "ACTIVE MEMBERSHIP" else "PREMIUM",
                    color = AsuraGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                )
            }
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)) {
                        append("Asura")
                    }
                    withStyle(SpanStyle(color = AsuraGold, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp)) {
                        append("+")
                    }
                },
            )
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = AsuraGold, fontWeight = FontWeight.SemiBold)) {
                        append("Early Access")
                    }
                    withStyle(SpanStyle(color = AsuraTextMuted)) {
                        append("  •  Ad-free  •  HD")
                    }
                },
                fontSize = 14.sp,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (account?.hasPremium == true) "Manage Subscription" else "Get Started",
                    color = AsuraAccent,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = AsuraAccent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun AccountMenuItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(AsuraPurple.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = AsuraAccent,
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
                if (badgeCount > 0) {
                    Text(
                        text = badgeCount.coerceAtMost(99).toString(),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(AsuraPurple)
                            .padding(horizontal = 7.dp, vertical = 1.dp),
                    )
                }
            }
            Text(
                text = subtitle,
                color = AsuraTextSubtle,
                fontSize = 13.sp,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = AsuraTextSubtle,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun ForYouMenuItemRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.horizontalGradient(listOf(MythicBgStart, MythicBgEnd)))
            .border(1.dp, MythicRed.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MythicRed.copy(alpha = 0.20f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.FavoriteBorder,
                contentDescription = null,
                tint = Color(0xFFFB7185),
                modifier = Modifier.size(20.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "For You",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                )
                Text(
                    text = "MYTHIC",
                    color = Color(0xFFFDA4AF),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(MythicRed.copy(alpha = 0.25f))
                        .border(1.dp, MythicRed.copy(alpha = 0.4f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
            }
            Text(
                text = "Series picked for your taste",
                color = AsuraTextMuted,
                fontSize = 13.sp,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = Color(0xFFFB7185).copy(alpha = 0.8f),
            modifier = Modifier.size(20.dp),
        )
    }
}
