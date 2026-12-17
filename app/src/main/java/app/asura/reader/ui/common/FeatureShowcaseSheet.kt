package app.asura.reader.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.LensBlur
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.data.Graph
import app.asura.reader.data.local.AppSettings
import app.asura.reader.data.local.ReaderSettings
import app.asura.reader.data.reader.AmbilightIntensity
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraBg
import app.asura.reader.ui.theme.AsuraCompleted
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import kotlinx.coroutines.launch

/**
 * Pure-JVM policy determining when to auto-open the Feature Showcase vs. show the
 * non-blocking Home discovery banner or Settings badge.
 */
object FeatureShowcasePolicy {
    /** Bump this integer when major new features are added to resurface the What's New banner. */
    const val CURRENT_VERSION = 1

    /** Only brand-new installs auto-open the visual tour on launch; existing upgraders are never interrupted. */
    fun shouldAutoOpenTour(
        lastSeenVersion: Int,
        hasExistingUserData: Boolean,
    ): Boolean = lastSeenVersion <= 0 && !hasExistingUserData

    /** Existing users who haven't seen or dismissed the latest showcase version see a sleek Home banner. */
    fun shouldShowHomeBanner(
        lastSeenVersion: Int,
        dismissedBannerVersion: Int,
        hasExistingUserData: Boolean,
    ): Boolean = hasExistingUserData &&
        lastSeenVersion < CURRENT_VERSION &&
        dismissedBannerVersion < CURRENT_VERSION

    /** Shows a subtle "NEW" indicator on the Feature Guide entry in Settings / Account Menu until viewed. */
    fun hasUnseenFeatures(lastSeenVersion: Int): Boolean = lastSeenVersion < CURRENT_VERSION

    /** Counts how many of the 8 signature power features are currently enabled. */
    fun activeFeatureCount(
        reader: ReaderSettings,
        app: AppSettings,
        signedIn: Boolean,
    ): Pair<Int, Int> {
        val active = listOf(
            reader.smartAutoScroll,
            reader.smartScroll.gazePauseEnabled,
            reader.smartScroll.eyeHeightPacingEnabled,
            reader.smartScroll.sleepDriftEnabled,
            reader.panelAmbilight != AmbilightIntensity.Off,
            app.checkNewChapters && app.autoDownloadEnabled,
            app.autoDeleteAfterRead,
            signedIn,
        ).count { it }
        return active to 8
    }
}

enum class ShowcaseTab(val label: String) {
    Tour("Interactive Tour"),
    Guide("All Features"),
}

/**
 * Non-blocking Home screen discovery banner shown to existing users who haven't explored
 * the latest showcase features yet.
 */
@Composable
fun HomeFeatureDiscoveryBanner(
    onExplore: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(shape)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        AsuraPurple.copy(alpha = 0.24f),
                        AsuraSurface,
                    ),
                ),
            )
            .border(1.dp, AsuraPurple.copy(alpha = 0.55f), shape)
            .clickable(onClick = onExplore)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AsuraPurple.copy(alpha = 0.26f))
                    .border(1.dp, AsuraAccent.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = AsuraGold,
                    modifier = Modifier.size(19.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "NEW FEATURES",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = AsuraGold,
                        modifier = Modifier
                            .background(AsuraGold.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    )
                    Text(
                        text = "Feature Guide",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Smart Auto-Scroll, Eye-Height Pacing, OLED Ambilight & Auto-Downloads",
                    style = MaterialTheme.typography.labelSmall,
                    color = AsuraTextMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AsuraPurple)
                    .clickable(onClick = onExplore)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = "Explore",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss feature banner",
                    tint = AsuraTextSubtle,
                    modifier = Modifier.size(15.dp),
                )
            }
        }
    }
}

/**
 * Interactive Feature Showcase & Feature Guide modal.
 * - **Interactive Tour**: 4 swipeable visual cards with live animated Compose mini-demos and 1-tap toggles.
 * - **All Features**: Complete checklist showing live ON/OFF status for every power feature.
 */
@Composable
fun FeatureShowcaseDialog(
    initialTab: ShowcaseTab = ShowcaseTab.Tour,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val readerSettings by Graph.readerPrefs.settings.collectAsStateWithLifecycle()
    val appSettings by Graph.appPrefs.settings.collectAsStateWithLifecycle()
    val session by Graph.accountPrefs.session.collectAsStateWithLifecycle()

    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val (activeCount, totalCount) = FeatureShowcasePolicy.activeFeatureCount(
        reader = readerSettings,
        app = appSettings,
        signedIn = session != null,
    )

    fun closeAndMarkSeen() {
        Graph.appPrefs.update {
            it.copy(
                lastSeenShowcaseVersion = FeatureShowcasePolicy.CURRENT_VERSION,
                dismissedShowcaseBannerVersion = FeatureShowcasePolicy.CURRENT_VERSION,
            )
        }
        onDismiss()
    }

    Dialog(
        onDismissRequest = ::closeAndMarkSeen,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val dialogShape = RoundedCornerShape(22.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.91f)
                .clip(dialogShape)
                .background(AsuraBg)
                .border(1.dp, AsuraPurple.copy(alpha = 0.45f), dialogShape)
                .padding(horizontal = 15.dp, vertical = 12.dp),
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AsuraSiteLogo(modifier = Modifier.size(30.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Discover Asura Reader",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                    )
                    Text(
                        text = "$activeCount of $totalCount power features active",
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraTextSubtle,
                    )
                }
                TextButton(
                    onClick = ::closeAndMarkSeen,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = if (activeTab == ShowcaseTab.Tour && pagerState.currentPage < 3) "Skip" else "Done",
                        color = AsuraTextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // Mode switcher: Interactive Tour vs. All Features Hub
            AsuraSegmentedTabs(
                options = listOf(
                    ShowcaseTab.Tour to "Interactive Tour",
                    ShowcaseTab.Guide to "All Features ($activeCount/$totalCount)",
                ),
                selected = activeTab,
                onSelect = { activeTab = it },
            )

            Spacer(Modifier.height(12.dp))

            if (activeTab == ShowcaseTab.Tour) {
                HorizontalPager(
                    state = pagerState,
                    pageSpacing = 12.dp,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) { page ->
                    when (page) {
                        0 -> SmartScrollTourSlide(
                            smartEnabled = readerSettings.smartAutoScroll,
                            onToggleSmart = { v -> Graph.readerPrefs.update { it.copy(smartAutoScroll = v) } },
                        )
                        1 -> GazeLabsTourSlide(
                            gazeEnabled = readerSettings.smartScroll.gazePauseEnabled,
                            eyePacingEnabled = readerSettings.smartScroll.eyeHeightPacingEnabled,
                            sleepDriftEnabled = readerSettings.smartScroll.sleepDriftEnabled,
                        )
                        2 -> AmbilightTourSlide(
                            intensity = readerSettings.panelAmbilight,
                            onSelectIntensity = { intensity ->
                                Graph.readerPrefs.update { it.copy(panelAmbilight = intensity) }
                            },
                        )
                        else -> OfflineAndSyncTourSlide(
                            autoDownloadEnabled = appSettings.autoDownloadEnabled,
                            signedInUsername = session?.username,
                            onToggleAutoDownload = { v ->
                                Graph.appPrefs.update {
                                    it.copy(
                                        autoDownloadEnabled = v,
                                        checkNewChapters = if (v) true else it.checkNewChapters,
                                    )
                                }
                            },
                            onSignIn = {
                                closeAndMarkSeen()
                                onOpenLogin()
                            },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Page dots + Back / Next controls
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    if (pagerState.currentPage > 0) {
                        OutlinedButton(
                            onClick = {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) }
                            },
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, AsuraOutline),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text("Back", color = Color.White, fontSize = 13.sp)
                        }
                    } else {
                        Spacer(Modifier.width(68.dp))
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        repeat(4) { idx ->
                            val selected = pagerState.currentPage == idx
                            Box(
                                modifier = Modifier
                                    .height(6.dp)
                                    .width(if (selected) 20.dp else 6.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) AsuraPurple else Color.White.copy(alpha = 0.25f)),
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (pagerState.currentPage < 3) {
                                scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                            } else {
                                closeAndMarkSeen()
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = if (pagerState.currentPage < 3) "Next" else "Start Reading",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                        )
                        if (pagerState.currentPage < 3) {
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
            } else {
                // Tab 2: Complete Feature Guide with live ON/OFF status & quick toggles
                FeatureGuideList(
                    readerSettings = readerSettings,
                    appSettings = appSettings,
                    signedInUsername = session?.username,
                    onOpenLogin = {
                        closeAndMarkSeen()
                        onOpenLogin()
                    },
                    onOpenSettings = {
                        closeAndMarkSeen()
                        onOpenSettings()
                    },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Slide 1: Smart Text-Aware Auto-Scroll
// ---------------------------------------------------------------------------

@Composable
private fun SmartScrollTourSlide(
    smartEnabled: Boolean,
    onToggleSmart: (Boolean) -> Unit,
) {
    TourSlideContainer(
        badge = "SMART READER",
        title = "Text-Aware Auto-Scroll",
        description = "Reads the panels ahead using on-device OCR so scroll speed glides fast over blank gutters, cruises over artwork, and slows smoothly on dialogue bubbles.",
        preview = { SmartScrollMiniDemo() },
        bullets = listOf(
            Icons.Default.AutoAwesome to "Four tunable pace zones: Skip, Art, Light & Read",
            Icons.Default.TouchApp to "Press & hold anywhere to pause immediately",
            Icons.Default.Tune to "Customize your Reading Focus Zone & speed curve",
        ),
        footer = {
            QuickToggleCard(
                title = "Smart Auto-Scroll",
                subtitle = "Automatically adapt scroll speed to dialogue density",
                checked = smartEnabled,
                onCheckedChange = onToggleSmart,
            )
        },
    )
}

@Composable
private fun SmartScrollMiniDemo() {
    val transition = rememberInfiniteTransition(label = "smart-scroll-demo")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4_800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "smart-phase",
    )
    val (zoneLabel, multLabel, zoneColor) = when {
        phase < 1f -> Triple("Skip", "2.8x", AsuraAccent)
        phase < 2f -> Triple("Art", "1.4x", Color.White)
        else -> Triple("Read", "0.4x", AsuraGold)
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF100E17))
            .border(1.dp, AsuraOutline, RoundedCornerShape(14.dp)),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val scrollY = (phase / 3f) * h * 1.15f
            val cardW = w * 0.56f
            val cardX = (w - cardW) * 0.5f

            // Simulated scrolling panels (gutter, art block, dialogue panel)
            fun panelY(base: Float): Float {
                val span = h * 1.45f
                return ((base - scrollY) % span + span) % span - h * 0.25f
            }

            // Art panel
            val artY = panelY(h * 0.35f)
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color(0xFF3B1D6E), Color(0xFF1E3A8A)),
                    start = Offset(cardX, artY),
                    end = Offset(cardX + cardW, artY + 56.dp.toPx()),
                ),
                topLeft = Offset(cardX, artY),
                size = Size(cardW, 56.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx()),
            )
            // Dialogue panel with speech bubbles
            val readY = panelY(h * 0.90f)
            drawRoundRect(
                color = Color(0xFF231F31),
                topLeft = Offset(cardX, readY),
                size = Size(cardW, 54.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx()),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.88f),
                topLeft = Offset(cardX + 10.dp.toPx(), readY + 9.dp.toPx()),
                size = Size(cardW * 0.48f, 16.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx()),
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.88f),
                topLeft = Offset(cardX + cardW * 0.36f, readY + 30.dp.toPx()),
                size = Size(cardW * 0.54f, 16.dp.toPx()),
                cornerRadius = CornerRadius(8.dp.toPx()),
            )

            // Focus zone guide lines
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
            drawLine(
                color = AsuraAccent.copy(alpha = 0.65f),
                start = Offset(12.dp.toPx(), h * 0.24f),
                end = Offset(w - 12.dp.toPx(), h * 0.24f),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = dash,
            )
            drawLine(
                color = AsuraAccent.copy(alpha = 0.65f),
                start = Offset(12.dp.toPx(), h * 0.72f),
                end = Offset(w - 12.dp.toPx(), h * 0.72f),
                strokeWidth = 1.2.dp.toPx(),
                pathEffect = dash,
            )
        }

        // Live floating Smart Scroll pill mockup
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 10.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AsuraSurface.copy(alpha = 0.94f))
                .border(1.dp, zoneColor.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = zoneColor,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = zoneLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = zoneColor,
            )
            Text(
                text = "· $multLabel",
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Slide 2: Hands-Free Gaze & Eye-Height Labs
// ---------------------------------------------------------------------------

@Composable
private fun GazeLabsTourSlide(
    gazeEnabled: Boolean,
    eyePacingEnabled: Boolean,
    sleepDriftEnabled: Boolean,
) {
    TourSlideContainer(
        badge = "HANDS-FREE LABS",
        title = "Gaze Pause & Eye-Height Pacing",
        description = "Optional on-device front-camera tracking pauses scrolling when you look away or close your eyes — and adjusts scroll speed based on where you're reading.",
        preview = { GazeHeightMiniDemo() },
        bullets = listOf(
            Icons.Default.Visibility to "Look near the top to slow down, or lower third to speed up",
            Icons.Default.Bedtime to "Sleep-Drift stops scrolling & bookmarks your spot if you doze off",
            Icons.Default.Lock to "100% offline on-device — camera only runs during Auto-Scroll",
        ),
        footer = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AsuraSurface)
                    .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = AsuraAccent,
                    modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (gazeEnabled) "Gaze Pause is active" else "Try it inside any chapter",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = if (gazeEnabled) {
                            buildString {
                                append("Eye-Pacing: ")
                                append(if (eyePacingEnabled) "ON" else "OFF")
                                append(" · Sleep-Drift: ")
                                append(if (sleepDriftEnabled) "ON" else "OFF")
                            }
                        } else {
                            "Start Auto-Scroll → tap the Tune icon to enable Gaze & Eye-Height Pacing"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraTextSubtle,
                    )
                }
            }
        },
    )
}

@Composable
private fun GazeHeightMiniDemo() {
    val transition = rememberInfiniteTransition(label = "gaze-demo")
    val gazeY by transition.animateFloat(
        initialValue = 0.20f,
        targetValue = 0.80f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "gaze-y",
    )
    val (statusText, statusColor) = when {
        gazeY < 0.38f -> "Looking high · Braking (0.55x)" to AsuraGold
        gazeY > 0.62f -> "Looking low · Speeding up (1.5x)" to AsuraAccent
        else -> "Center reading · Steady (1.0x)" to AsuraCompleted
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF100E17))
            .border(1.dp, AsuraOutline, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Mini phone screen height bar with moving gaze dot
        Box(
            modifier = Modifier
                .width(66.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(10.dp))
                .background(AsuraSurface)
                .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp)),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                drawRect(
                    color = AsuraGold.copy(alpha = 0.14f),
                    topLeft = Offset.Zero,
                    size = Size(w, h * 0.34f),
                )
                drawRect(
                    color = AsuraPurple.copy(alpha = 0.16f),
                    topLeft = Offset(0f, h * 0.66f),
                    size = Size(w, h * 0.34f),
                )
                val dotY = h * gazeY
                drawCircle(
                    color = statusColor.copy(alpha = 0.28f),
                    radius = 12.dp.toPx(),
                    center = Offset(w * 0.5f, dotY),
                )
                drawCircle(
                    color = statusColor,
                    radius = 5.dp.toPx(),
                    center = Offset(w * 0.5f, dotY),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Visibility,
                    contentDescription = null,
                    tint = statusColor,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "MediaPipe Iris + Blendshapes",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = AsuraTextMuted,
                )
            }
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = statusColor,
            )
            Text(
                text = "Includes automatic Micro-Rewind (~12%) if you look away for 2.5s+ so you never lose your line.",
                style = MaterialTheme.typography.labelSmall,
                color = AsuraTextSubtle,
                lineHeight = 15.sp,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Slide 3: Panel Ambilight & Reader Comfort
// ---------------------------------------------------------------------------

@Composable
private fun AmbilightTourSlide(
    intensity: AmbilightIntensity,
    onSelectIntensity: (AmbilightIntensity) -> Unit,
) {
    TourSlideContainer(
        badge = "IMMERSIVE OLED",
        title = "Panel Ambilight & Comfort",
        description = "Projects a soft edge-glow sampled live from the active comic panel's dominant aura color — plus night tints, brightness dimming, and custom layouts.",
        preview = { AmbilightMiniDemo(intensity = intensity) },
        bullets = listOf(
            Icons.Default.LensBlur to "Dynamic OLED edge-glow ignores white speech bubbles & gutters",
            Icons.Default.AutoAwesome to "Seamless Webtoon, Paged LTR, Manga RTL & Warm/Sepia/Night filters",
            Icons.Default.TouchApp to "Hardware volume-key scroll, tap zones & 90/120Hz smooth lock",
        ),
        footer = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AsuraSurface)
                    .border(1.dp, AsuraOutline, RoundedCornerShape(12.dp))
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Try Panel Ambilight live",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                    Text(
                        text = intensity.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = AsuraAccent,
                    )
                }
                AsuraSegmentedTabs(
                    options = AmbilightIntensity.entries.map { it to it.label },
                    selected = intensity,
                    onSelect = onSelectIntensity,
                )
            }
        },
    )
}

@Composable
private fun AmbilightMiniDemo(intensity: AmbilightIntensity) {
    val transition = rememberInfiniteTransition(label = "ambilight-demo")
    val step by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ambilight-step",
    )
    val rawAccent = when {
        step < 1f -> Color(0xFF913FE2) // Royal violet aura
        step < 2f -> Color(0xFF2563EB) // System window blue
        else -> Color(0xFFDC2626)      // Crimson combat aura
    }
    val previewAlpha = if (intensity == AmbilightIntensity.Off) 0f else (intensity.edgeAlpha * 1.45f).coerceAtMost(0.55f)
    val animatedGlow by animateColorAsState(
        targetValue = rawAccent.copy(alpha = previewAlpha),
        animationSpec = tween(durationMillis = 600),
        label = "demo-glow",
    )
    val animatedCore by animateColorAsState(
        targetValue = rawAccent,
        animationSpec = tween(durationMillis = 600),
        label = "demo-core",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF0A090F))
            .border(1.dp, AsuraOutline, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        // Edge glow preview
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            if (animatedGlow.alpha > 0.01f) {
                drawRect(
                    brush = Brush.verticalGradient(listOf(animatedGlow, Color.Transparent), 0f, h * 0.34f),
                    size = Size(w, h * 0.34f),
                )
                drawRect(
                    brush = Brush.verticalGradient(listOf(Color.Transparent, animatedGlow), h * 0.66f, h),
                    topLeft = Offset(0f, h * 0.66f),
                    size = Size(w, h * 0.34f),
                )
                drawRect(
                    brush = Brush.horizontalGradient(listOf(animatedGlow, Color.Transparent), 0f, w * 0.24f),
                    size = Size(w * 0.24f, h),
                )
                drawRect(
                    brush = Brush.horizontalGradient(listOf(Color.Transparent, animatedGlow), w * 0.76f, w),
                    topLeft = Offset(w * 0.76f, 0f),
                    size = Size(w * 0.24f, h),
                )
            }
        }

        // Center mock panel card
        Box(
            modifier = Modifier
                .width(142.dp)
                .height(74.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(animatedCore.copy(alpha = 0.55f), Color(0xFF171521)),
                    ),
                )
                .border(1.dp, animatedCore.copy(alpha = 0.65f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.LensBlur,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (intensity == AmbilightIntensity.Off) "Ambilight Off" else "Ambilight · ${intensity.label}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Slide 4: Offline Auto-Downloads & Cloud Sync
// ---------------------------------------------------------------------------

@Composable
private fun OfflineAndSyncTourSlide(
    autoDownloadEnabled: Boolean,
    signedInUsername: String?,
    onToggleAutoDownload: (Boolean) -> Unit,
    onSignIn: () -> Unit,
) {
    TourSlideContainer(
        badge = "LIBRARY & SYNC",
        title = "Auto-Downloads & Cloud Sync",
        description = "Stay caught up offline and across devices. Mark favorites for automatic background downloads, cleanup after reading, and two-way Asura account sync.",
        preview = { OfflineSyncMiniVisual(signedInUsername = signedInUsername) },
        bullets = listOf(
            Icons.Default.NotificationsActive to "Adaptive chapter checks with instant new-release alerts",
            Icons.Default.Autorenew to "Per-series Auto-Download & Auto-Delete after finishing chapters",
            Icons.Default.CloudSync to "Sync bookmarks, reading history & auto-claim daily free tokens",
        ),
        footer = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickToggleCard(
                    title = "Auto-download new chapters",
                    subtitle = "Queue new releases automatically on Wi-Fi for marked series",
                    checked = autoDownloadEnabled,
                    onCheckedChange = onToggleAutoDownload,
                )
                if (signedInUsername.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = onSignIn,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, AsuraPurple.copy(alpha = 0.7f)),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = AsuraAccent,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Sign in to Asura Account",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(AsuraCompleted.copy(alpha = 0.14f))
                            .border(1.dp, AsuraCompleted.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = AsuraCompleted,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Signed in as @$signedInUsername · Cloud sync ready",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                        )
                    }
                }
            }
        },
    )
}

@Composable
private fun OfflineSyncMiniVisual(signedInUsername: String?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(116.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF100E17))
            .border(1.dp, AsuraOutline, RoundedCornerShape(14.dp))
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MiniFeatureTile(
            icon = Icons.Default.Autorenew,
            tint = AsuraGold,
            title = "Auto-DL",
            caption = "Wi-Fi queue",
            modifier = Modifier.weight(1f),
        )
        MiniFeatureTile(
            icon = Icons.Default.DeleteSweep,
            tint = AsuraAccent,
            title = "Auto-Clean",
            caption = "After read",
            modifier = Modifier.weight(1f),
        )
        MiniFeatureTile(
            icon = Icons.Default.CloudSync,
            tint = if (signedInUsername != null) AsuraCompleted else AsuraPurple,
            title = "Cloud Sync",
            caption = if (signedInUsername != null) "Connected" else "Bookmarks",
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MiniFeatureTile(
    icon: ImageVector,
    tint: Color,
    title: String,
    caption: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(AsuraSurface)
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = title,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            maxLines = 1,
        )
        Text(
            text = caption,
            fontSize = 10.sp,
            color = AsuraTextSubtle,
            maxLines = 1,
        )
    }
}

// ---------------------------------------------------------------------------
// Shared Slide Shell
// ---------------------------------------------------------------------------

@Composable
private fun TourSlideContainer(
    badge: String,
    title: String,
    description: String,
    preview: @Composable () -> Unit,
    bullets: List<Pair<ImageVector, String>>,
    footer: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        preview()

        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = badge,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                color = AsuraAccent,
            )
            Text(
                text = title,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = AsuraTextMuted,
                lineHeight = 16.sp,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            bullets.forEach { (icon, text) ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = AsuraGold,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = text,
                        fontSize = 12.sp,
                        lineHeight = 15.sp,
                        color = Color.White.copy(alpha = 0.9f),
                    )
                }
            }
        }

        footer()
    }
}

@Composable
private fun QuickToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(AsuraSurface)
            .border(1.dp, if (checked) AsuraPurple.copy(alpha = 0.6f) else AsuraOutline, RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = AsuraTextSubtle,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AsuraPurple,
            ),
        )
    }
}

// ---------------------------------------------------------------------------
// Tab 2: Complete Feature Guide Hub (live ON/OFF status + direct toggles)
// ---------------------------------------------------------------------------

@Composable
private fun FeatureGuideList(
    readerSettings: ReaderSettings,
    appSettings: AppSettings,
    signedInUsername: String?,
    onOpenLogin: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 8.dp),
    ) {
        item(key = "guide-smart-scroll") {
            FeatureStatusRow(
                icon = Icons.Default.AutoAwesome,
                title = "Smart Text-Aware Auto-Scroll",
                subtitle = "Slows on dialogue, glides over art, skips blank gutters",
                enabled = readerSettings.smartAutoScroll,
                onToggle = { v -> Graph.readerPrefs.update { it.copy(smartAutoScroll = v) } },
            )
        }
        item(key = "guide-gaze") {
            FeatureStatusRow(
                icon = Icons.Default.Visibility,
                title = "Gaze & Eye-Height Pacing",
                subtitle = "On-device MediaPipe tracking pauses when away & paces by eye height",
                enabled = readerSettings.smartScroll.gazePauseEnabled,
                actionLabel = "Reader → Tune",
            )
        }
        item(key = "guide-sleep-drift") {
            FeatureStatusRow(
                icon = Icons.Default.Bedtime,
                title = "Sleep-Drift Protection",
                subtitle = "Stops scrolling & drops a rewind bookmark if you doze off",
                enabled = readerSettings.smartScroll.sleepDriftEnabled,
                actionLabel = if (readerSettings.smartScroll.sleepDriftEnabled) "Armed · ${readerSettings.smartScroll.sleepDriftSeconds}s" else "Reader → Tune",
            )
        }
        item(key = "guide-ambilight") {
            val ambilightOn = readerSettings.panelAmbilight != AmbilightIntensity.Off
            FeatureStatusRow(
                icon = Icons.Default.LensBlur,
                title = "OLED Panel Ambilight",
                subtitle = "Soft edge glow matching the active panel (${readerSettings.panelAmbilight.label})",
                enabled = ambilightOn,
                onToggle = { v ->
                    Graph.readerPrefs.update {
                        it.copy(panelAmbilight = if (v) AmbilightIntensity.Medium else AmbilightIntensity.Off)
                    }
                },
            )
        }
        item(key = "guide-auto-dl") {
            FeatureStatusRow(
                icon = Icons.Default.Autorenew,
                title = "Auto-Download New Chapters",
                subtitle = "Automatically queue new releases on Wi-Fi for marked series",
                enabled = appSettings.autoDownloadEnabled,
                onToggle = { v ->
                    Graph.appPrefs.update {
                        it.copy(
                            autoDownloadEnabled = v,
                            checkNewChapters = if (v) true else it.checkNewChapters,
                        )
                    }
                },
            )
        }
        item(key = "guide-auto-delete") {
            FeatureStatusRow(
                icon = Icons.Default.DeleteSweep,
                title = "Auto-Delete Read Downloads",
                subtitle = "Reclaim storage once you finish and exit a downloaded chapter",
                enabled = appSettings.autoDeleteAfterRead,
                onToggle = { v -> Graph.appPrefs.update { it.copy(autoDeleteAfterRead = v) } },
            )
        }
        item(key = "guide-alerts") {
            FeatureStatusRow(
                icon = Icons.Default.NotificationsActive,
                title = "Adaptive Chapter Checks",
                subtitle = "Background checks & notifications when followed series update",
                enabled = appSettings.checkNewChapters,
                onToggle = { v -> Graph.appPrefs.update { it.copy(checkNewChapters = v) } },
            )
        }
        item(key = "guide-sync") {
            FeatureStatusRow(
                icon = Icons.Default.CloudSync,
                title = "Asura Account Sync & Daily Tokens",
                subtitle = if (signedInUsername != null) {
                    "Signed in as @$signedInUsername · Two-way bookmarks & auto daily token"
                } else {
                    "Sign in to sync bookmarks, history, comments & daily free tokens"
                },
                enabled = signedInUsername != null,
                actionLabel = if (signedInUsername != null) "Connected" else "Sign in",
                onActionClick = if (signedInUsername == null) onOpenLogin else null,
            )
        }
        item(key = "guide-settings-link") {
            Spacer(Modifier.height(2.dp))
            HorizontalDivider(color = AsuraOutline.copy(alpha = 0.6f))
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onOpenSettings,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, AsuraOutline),
            ) {
                Text("Open Full Settings", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun FeatureStatusRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean,
    onToggle: ((Boolean) -> Unit)? = null,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(AsuraSurface)
            .border(1.dp, if (enabled) AsuraPurple.copy(alpha = 0.45f) else AsuraOutline, shape)
            .clickable(enabled = onToggle != null || onActionClick != null) {
                if (onToggle != null) onToggle(!enabled) else onActionClick?.invoke()
            }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (enabled) AsuraPurple.copy(alpha = 0.22f) else AsuraSurfaceHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) AsuraAccent else AsuraTextSubtle,
                modifier = Modifier.size(18.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = if (enabled) "ON" else "OFF",
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (enabled) AsuraCompleted else AsuraTextSubtle,
                    modifier = Modifier
                        .background(
                            if (enabled) AsuraCompleted.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f),
                            RoundedCornerShape(4.dp),
                        )
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = AsuraTextSubtle,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (onToggle != null) {
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = AsuraPurple,
                ),
            )
        } else if (actionLabel != null) {
            Text(
                text = actionLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (onActionClick != null) AsuraAccent else AsuraTextMuted,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (onActionClick != null) AsuraPurple.copy(alpha = 0.2f) else AsuraSurfaceHigh)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
            )
        }
    }
}
