package app.asura.reader.ui.settings

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.asura.reader.BuildConfig
import app.asura.reader.data.Graph
import app.asura.reader.data.local.AccountSession
import app.asura.reader.data.local.AppPrefs
import app.asura.reader.data.local.BackupManager
import app.asura.reader.data.local.ReadingMode
import app.asura.reader.data.local.ReadingWidth
import app.asura.reader.data.work.AppNotifications
import app.asura.reader.data.work.BackgroundHealth
import app.asura.reader.data.work.ChapterChecker
import app.asura.reader.data.work.DailyTokenClaimer
import app.asura.reader.data.work.DailyTokenPolicy
import app.asura.reader.data.work.DailyTokenTrigger
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.common.FeatureShowcasePolicy
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.common.ShowcaseTab
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraCompleted
import app.asura.reader.ui.theme.AsuraGold
import app.asura.reader.ui.theme.AsuraHiatus
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraSurfaceHigh
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import app.asura.reader.util.formatBytes
import coil.compose.AsyncImage
import coil.request.ImageRequest
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenLogin: () -> Unit,
    onOpenProfile: (String) -> Unit = {},
    onCheckAppUpdates: () -> Unit,
    hasAppUpdate: Boolean,
    onOpenFeatureShowcase: (ShowcaseTab) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val appSettings by Graph.appPrefs.settings.collectAsStateWithLifecycle()
    val readerSettings by Graph.readerPrefs.settings.collectAsStateWithLifecycle()
    val session by Graph.accountPrefs.session.collectAsStateWithLifecycle()

    var checkingNow by remember { mutableStateOf(false) }
    var syncingAccount by remember { mutableStateOf(false) }
    var claimingTokenNow by remember { mutableStateOf(false) }
    var downloadBytes by remember { mutableLongStateOf(0L) }
    var cacheBytes by remember { mutableLongStateOf(0L) }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val payload = BackupManager.exportJson(Graph.store, Graph.appPrefs, Graph.readerPrefs)
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("Could not write backup file")
                }
            }
            snackbarHostState.showSnackbar(
                if (result.isSuccess) "Backup exported successfully." else "Backup failed: ${result.exceptionOrNull()?.message}",
            )
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Could not read backup file")
                    BackupManager.importJson(raw, Graph.store, Graph.appPrefs, Graph.readerPrefs)
                }
            }
            result.onSuccess { sum ->
                snackbarHostState.showSnackbar(
                    "Restored ${sum.seriesRestored} series, ${sum.chaptersRestored} chapter states, ${sum.progressRestored} progress entries.",
                )
            }.onFailure { err ->
                snackbarHostState.showSnackbar("Restore failed: ${err.message ?: "invalid backup"}")
            }
        }
    }
    var notifPermissionGranted by remember { mutableStateOf(AppNotifications.hasPermission(context)) }
    var bgHealth by remember { mutableStateOf(BackgroundHealth.check(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                bgHealth = BackgroundHealth.check(context)
                notifPermissionGranted = bgHealth.notificationsAllowed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        bgHealth = BackgroundHealth.check(context)
        notifPermissionGranted = granted || bgHealth.notificationsAllowed
        if (!notifPermissionGranted) {
            scope.launch {
                snackbarHostState.showSnackbar("Enable notifications in Android system settings to receive alerts.")
            }
        }
    }

    fun reloadStorage() {
        scope.launch {
            val (dl, cache) = withContext(Dispatchers.IO) {
                val downloaded = Graph.store.downloadedSeries()
                val dlTotal = downloaded.sumOf { Graph.repo.seriesStorageBytes(it.seriesId) }
                dlTotal to Graph.repo.onlineCacheBytes()
            }
            downloadBytes = dl
            cacheBytes = cache
        }
    }

    LaunchedEffect(Unit) { reloadStorage() }

    ScreenScaffold(
        title = "Settings",
        purpleHeader = true,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().navigationBarsPadding(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                // 0. Feature Guide & Interactive Tour hub
                item(key = "feature-guide") {
                    val (activeFeat, totalFeat) = FeatureShowcasePolicy.activeFeatureCount(
                        reader = readerSettings,
                        app = appSettings,
                        signedIn = session != null,
                    )
                    val hasNew = FeatureShowcasePolicy.hasUnseenFeatures(appSettings.lastSeenShowcaseVersion)
                    SettingsCard(title = "Feature Guide & Tour") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AsuraPurple.copy(alpha = 0.2f)),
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
                                        text = "$activeFeat of $totalFeat power features active",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                    )
                                    if (hasNew) {
                                        Text(
                                            text = "NEW",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = AsuraGold,
                                            modifier = Modifier
                                                .background(AsuraGold.copy(alpha = 0.16f), RoundedCornerShape(4.dp))
                                                .padding(horizontal = 5.dp, vertical = 1.dp),
                                        )
                                    }
                                }
                                Text(
                                    text = "Smart Auto-Scroll, Eye-Height Pacing, Panel Ambilight, Auto-Downloads & Sync",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AsuraTextSubtle,
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { onOpenFeatureShowcase(ShowcaseTab.Tour) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                                contentPadding = PaddingValues(vertical = 8.dp),
                            ) {
                                Text("Interactive Tour", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onOpenFeatureShowcase(ShowcaseTab.Guide) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(vertical = 8.dp),
                            ) {
                                Text("All Features", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                // 1. Account Section
                item(key = "account") {
                    SettingsCard(title = "Asura Account") {
                        AccountSectionContent(
                            session = session,
                            syncing = syncingAccount,
                            onSignIn = onOpenLogin,
                            onSync = {
                                if (syncingAccount) return@AccountSectionContent
                                scope.launch {
                                    syncingAccount = true
                                    runCatching { Graph.repo.syncAccount() }
                                        .onSuccess { report ->
                                            snackbarHostState.showSnackbar(
                                                "Two-way sync done: ${report.bookmarksImported} pulled, ${report.bookmarksPushed} pushed, ${report.historyUpdated} read synced.",
                                            )
                                        }
                                        .onFailure {
                                            snackbarHostState.showSnackbar(
                                                "Sync failed: ${it.message ?: "check your session"}",
                                            )
                                        }
                                    syncingAccount = false
                                }
                            },
                            onSignOut = {
                                scope.launch {
                                    Graph.repo.signOut()
                                    DailyTokenClaimer.clearLocalClaimState()
                                    DailyTokenClaimer.syncSchedule(context)
                                    snackbarHostState.showSnackbar("Signed out.")
                                }
                            },
                        )

                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = AsuraOutline)
                        Spacer(Modifier.height(6.dp))

                        val claimedToday = appSettings.lastTokenClaimUtcDay == DailyTokenPolicy.utcDayKey()
                        val tokenSubtitle = when {
                            session == null ->
                                "Sign in to automatically claim 1 free token daily (5 unlocks an early-access chapter)"
                            session!!.hasPremium ->
                                "Your Asura+ membership already includes early access"
                            session!!.tokenFeaturesDisabled ->
                                "Account flag is set — auto-claim still tries the daily token API"
                            !session!!.emailVerified ->
                                "Verify your email on asurascans.com to claim daily tokens"
                            claimedToday -> buildString {
                                append("Claimed today")
                                if (appSettings.lastKnownTokenBalance >= 0) {
                                    append(" · Balance: ${appSettings.lastKnownTokenBalance} tokens")
                                }
                            }
                            appSettings.dailyTokenOnlyOnRead ->
                                "Claims automatically after you read a chapter (recommended to avoid account flagging)"
                            else ->
                                "Claims on app open, chapter read, and in the background"
                        }
                        SwitchSetting(
                            title = "Auto-claim daily token",
                            subtitle = tokenSubtitle,
                            checked = appSettings.autoClaimDailyToken,
                            onCheckedChange = { enabled ->
                                Graph.appPrefs.update { it.copy(autoClaimDailyToken = enabled) }
                                DailyTokenClaimer.syncSchedule(context)
                            },
                        )

                        if (appSettings.autoClaimDailyToken && session?.hasPremium != true) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Claim trigger",
                                style = MaterialTheme.typography.labelMedium,
                                color = AsuraTextMuted,
                            )
                            Spacer(Modifier.height(6.dp))
                            AsuraSegmentedTabs(
                                options = listOf(
                                    true to "When reading",
                                    false to "Background",
                                ),
                                selected = appSettings.dailyTokenOnlyOnRead,
                                onSelect = { onlyOnRead ->
                                    Graph.appPrefs.update { it.copy(dailyTokenOnlyOnRead = onlyOnRead) }
                                    DailyTokenClaimer.syncSchedule(context)
                                },
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (appSettings.dailyTokenOnlyOnRead) {
                                    "Waits until you open a chapter, then registers the read exactly like the website (fingerprint session + view) and claims."
                                } else {
                                    "Claims on app open and every 6h in the background. Simulates a chapter read first, then claims."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = AsuraTextSubtle,
                            )
                        }

                        if (session != null && !session!!.hasPremium) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                enabled = !claimingTokenNow,
                                onClick = {
                                    scope.launch {
                                        claimingTokenNow = true
                                        val res = DailyTokenClaimer.claimIfEligible(
                                            context = context,
                                            trigger = DailyTokenTrigger.MANUAL,
                                        )
                                        val msg = when {
                                            res == null -> "Sign in to claim your daily token."
                                            res.justClaimed -> "Daily token claimed! (+1 · Balance: ${res.balance} tokens)"
                                            res.claimedToday -> "Already claimed today · Balance: ${res.balance} tokens"
                                            else -> res.error ?: "Could not claim daily token right now."
                                        }
                                        snackbarHostState.showSnackbar(msg)
                                        claimingTokenNow = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                if (claimingTokenNow) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AsuraPurple)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Checking daily token…")
                                } else {
                                    Text(
                                        when {
                                            claimedToday -> "Refresh daily token status"
                                            else -> "Claim daily token now"
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                // 1b. Full Asura Profile, Privacy, Preferences & Security (when signed in)
                session?.let { activeSession ->
                    item(key = "asura-account-management") {
                        AsuraAccountManagementSection(
                            session = activeSession,
                            onOpenProfile = onOpenProfile,
                            onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        )
                    }
                }

                // 2. Auto-Download & Library Checks
                item(key = "auto-download") {
                    SettingsCard(title = "New Chapters & Auto-Download") {
                        SwitchSetting(
                            title = "Check followed titles in background",
                            subtitle = if (appSettings.lastChapterCheckAt > 0L) {
                                "Last checked: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(appSettings.lastChapterCheckAt))}"
                            } else {
                                "Periodically checks your followed library for new chapters"
                            },
                            checked = appSettings.checkNewChapters,
                            onCheckedChange = { enabled ->
                                Graph.appPrefs.update { it.copy(checkNewChapters = enabled) }
                                ChapterChecker.syncSchedule(context)
                            },
                        )

                        if (appSettings.checkNewChapters) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Update strategy",
                                style = MaterialTheme.typography.labelMedium,
                                color = AsuraTextMuted,
                            )
                            Spacer(Modifier.height(6.dp))
                            AsuraSegmentedTabs(
                                options = listOf(
                                    true to "Smart (Dynamic)",
                                    false to "Fixed Interval",
                                ),
                                selected = appSettings.smartSchedule,
                                onSelect = { smart ->
                                    Graph.appPrefs.update { it.copy(smartSchedule = smart) }
                                    if (smart) {
                                        scope.launch(Dispatchers.IO) { ChapterChecker.recomputeSmartSchedule(context) }
                                    } else {
                                        ChapterChecker.syncSchedule(context)
                                    }
                                },
                            )
                            Spacer(Modifier.height(6.dp))
                            if (appSettings.smartSchedule) {
                                val unlockHint = remember(appSettings.nextUnlockCheckAt) {
                                    val remainingMin = (appSettings.nextUnlockCheckAt - System.currentTimeMillis()) / 60_000L
                                    when {
                                        remainingMin <= 0L -> null
                                        remainingMin >= 60L -> "Next unlock wakeup in ${remainingMin / 60}h ${remainingMin % 60}m"
                                        else -> "Next unlock wakeup in ${remainingMin}m"
                                    }
                                }
                                Text(
                                    text = buildString {
                                        append("Uses a 1-request feed check on app open, adapts cadence (${appSettings.nextAdaptiveMinutes}m right now) to release schedules, and wakes up right when early-access chapters unlock.")
                                        if (unlockHint != null) append("\n").append(unlockHint).append(".")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AsuraTextSubtle,
                                    lineHeight = 16.sp,
                                )
                            } else {
                                AsuraSegmentedTabs(
                                    options = AppPrefs.CHECK_INTERVALS.map { it to "${it}h" },
                                    selected = appSettings.checkIntervalHours,
                                    onSelect = { hours ->
                                        Graph.appPrefs.update { it.copy(checkIntervalHours = hours) }
                                        ChapterChecker.syncSchedule(context)
                                    },
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            SwitchSetting(
                                title = "Check on Wi-Fi only",
                                subtitle = "Wait for an unmetered network before checking",
                                checked = appSettings.checkWifiOnly,
                                onCheckedChange = { wifi ->
                                    Graph.appPrefs.update { it.copy(checkWifiOnly = wifi) }
                                    ChapterChecker.syncSchedule(context)
                                },
                            )
                        }

                        HorizontalDivider(color = AsuraOutline, modifier = Modifier.padding(vertical = 8.dp))

                        SwitchSetting(
                            title = "Auto-download new chapters",
                            subtitle = "Automatically queue newly released chapters for offline reading",
                            checked = appSettings.autoDownloadEnabled,
                            onCheckedChange = { enabled ->
                                Graph.appPrefs.update { it.copy(autoDownloadEnabled = enabled) }
                                if (enabled && !appSettings.checkNewChapters) {
                                    Graph.appPrefs.update { it.copy(checkNewChapters = true) }
                                    ChapterChecker.syncSchedule(context)
                                }
                            },
                        )

                        if (appSettings.autoDownloadEnabled) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Auto-download scope",
                                style = MaterialTheme.typography.labelMedium,
                                color = AsuraTextMuted,
                            )
                            Spacer(Modifier.height(6.dp))
                            AsuraSegmentedTabs(
                                options = listOf(
                                    false to "Marked titles only",
                                    true to "All followed titles",
                                ),
                                selected = appSettings.autoDownloadAllFollowed,
                                onSelect = { all ->
                                    Graph.appPrefs.update { it.copy(autoDownloadAllFollowed = all) }
                                },
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = if (appSettings.autoDownloadAllFollowed) {
                                    "Every followed series will auto-download new chapters."
                                } else {
                                    "Toggle \"Auto-download\" on any series page to mark it."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = AsuraTextSubtle,
                            )
                        }

                        Spacer(Modifier.height(6.dp))
                        SwitchSetting(
                            title = "Auto-download on Wi-Fi only",
                            subtitle = "Only download queued chapters automatically on Wi-Fi",
                            checked = appSettings.autoDownloadWifiOnly,
                            onCheckedChange = { wifi ->
                                Graph.appPrefs.update { it.copy(autoDownloadWifiOnly = wifi) }
                            },
                        )

                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                if (checkingNow) return@OutlinedButton
                                scope.launch {
                                    checkingNow = true
                                    val report = ChapterChecker.runCheck(context)
                                    val msg = when {
                                        report.seriesChecked == 0 -> "Follow at least one series to check for updates."
                                        report.newChaptersFound == 0 -> "Checked ${report.seriesChecked} series — no new chapters yet."
                                        report.chaptersAutoQueued > 0 ->
                                            "Found ${report.newChaptersFound} new chapter(s); auto-queued ${report.chaptersAutoQueued}."
                                        else -> "Found ${report.newChaptersFound} new chapter(s) across ${report.seriesChecked} series."
                                    }
                                    snackbarHostState.showSnackbar(msg)
                                    checkingNow = false
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                        ) {
                            if (checkingNow) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = AsuraPurple,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Checking library…")
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check for new chapters now")
                            }
                        }
                    }
                }

                // 2b. Background Activity & Permissions
                item(key = "background-permissions") {
                    SettingsCard(title = "Background Activity & Permissions") {
                        Text(
                            text = if (bgHealth.allHealthy) {
                                "All background permissions are active. Updates, downloads, chapter checks, and daily token claims can run reliably in the background."
                            } else {
                                "Grant these permissions so Android doesn't pause OTA updates, chapter downloads, or background checks when you leave the app."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AsuraTextSubtle,
                        )
                        Spacer(Modifier.height(10.dp))
                        BackgroundPermissionRow(
                            title = "Unrestricted battery",
                            subtitle = "Keeps chapter & OTA downloads, update checks, and daily token claims running in background",
                            granted = bgHealth.batteryUnrestricted,
                            grantedLabel = "Unrestricted",
                            actionLabel = "Allow",
                            onAction = {
                                if (!BackgroundHealth.requestUnrestrictedBattery(context)) {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Open Android App Info → Battery → Unrestricted.")
                                    }
                                }
                            },
                        )
                        HorizontalDivider(color = AsuraOutline, modifier = Modifier.padding(vertical = 8.dp))
                        BackgroundPermissionRow(
                            title = "Notifications & download progress",
                            subtitle = "Required for active foreground download bars, new chapter alerts, and ready-to-install updates",
                            granted = bgHealth.notificationsAllowed,
                            grantedLabel = "Allowed",
                            actionLabel = "Allow",
                            onAction = {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    BackgroundHealth.openAppNotificationSettings(context)
                                }
                            },
                        )
                        HorizontalDivider(color = AsuraOutline, modifier = Modifier.padding(vertical = 8.dp))
                        BackgroundPermissionRow(
                            title = "Install app updates",
                            subtitle = "Lets the in-app OTA updater launch the Android package installer after downloading",
                            granted = bgHealth.canInstallPackages,
                            grantedLabel = "Allowed",
                            actionLabel = "Allow",
                            onAction = { BackgroundHealth.openInstallUnknownAppsSettings(context) },
                        )
                    }
                }

                // 3. Notifications
                item(key = "notifications") {
                    SettingsCard(title = "Notifications") {
                        if (!notifPermissionGranted) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(AsuraHiatus.copy(alpha = 0.14f))
                                    .border(1.dp, AsuraHiatus.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    tint = AsuraHiatus,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Notification permission is off.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(
                                                        Settings.EXTRA_APP_PACKAGE,
                                                        context.packageName,
                                                    ),
                                                )
                                            }
                                        }
                                    },
                                ) {
                                    Text("Allow", color = AsuraGold, fontWeight = FontWeight.Bold)
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                        }

                        SwitchSetting(
                            title = "New chapter alerts",
                            subtitle = "Notify when followed or marked titles release new chapters",
                            checked = appSettings.notifyNewChapters,
                            onCheckedChange = { v ->
                                Graph.appPrefs.update { it.copy(notifyNewChapters = v) }
                            },
                        )
                        SwitchSetting(
                            title = "Download completed alerts",
                            subtitle = "Notify when a chapter finishes downloading for offline reading",
                            checked = appSettings.notifyDownloads,
                            onCheckedChange = { v ->
                                Graph.appPrefs.update { it.copy(notifyDownloads = v) }
                            },
                        )
                        SwitchSetting(
                            title = "Daily token claimed alerts",
                            subtitle = "Notify when your free daily token is automatically claimed in the background",
                            checked = appSettings.notifyDailyToken,
                            onCheckedChange = { v ->
                                Graph.appPrefs.update { it.copy(notifyDailyToken = v) }
                            },
                        )
                        SwitchSetting(
                            title = "Direct messages & friend requests",
                            subtitle = "Notify when new Asura DMs or incoming friend requests arrive",
                            checked = appSettings.notifySocialAlerts,
                            onCheckedChange = { v ->
                                Graph.appPrefs.update { it.copy(notifySocialAlerts = v) }
                            },
                        )
                    }
                }

                // 4. Reader Defaults & Privacy
                item(key = "reader-defaults") {
                    SettingsCard(title = "Reader & Privacy") {
                        SwitchSetting(
                            title = "Incognito reading mode",
                            subtitle = "Pause saving local and cloud reading history while enabled",
                            checked = appSettings.incognitoMode,
                            onCheckedChange = { v ->
                                Graph.appPrefs.update { it.copy(incognitoMode = v) }
                            },
                        )
                        HorizontalDivider(color = AsuraOutline, modifier = Modifier.padding(vertical = 6.dp))
                        Text("Reading Mode", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                        Spacer(Modifier.height(6.dp))
                        AsuraSegmentedTabs(
                            options = ReadingMode.entries.map { it to it.label },
                            selected = readerSettings.readingMode,
                            onSelect = { m -> Graph.readerPrefs.update { it.copy(readingMode = m) } },
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Reading Width", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                        Spacer(Modifier.height(6.dp))
                        AsuraSegmentedTabs(
                            options = ReadingWidth.entries.map { it to it.label },
                            selected = readerSettings.width,
                            onSelect = { w -> Graph.readerPrefs.update { it.copy(width = w) } },
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Page Spacing", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                        Spacer(Modifier.height(6.dp))
                        AsuraSegmentedTabs(
                            options = listOf(0 to "Seamless", 4 to "Small", 8 to "Wide"),
                            selected = readerSettings.pageGapDp,
                            onSelect = { g -> Graph.readerPrefs.update { it.copy(pageGapDp = g) } },
                        )
                        Spacer(Modifier.height(8.dp))
                        SwitchSetting(
                            title = "Show chapter % read badge",
                            subtitle = "Display live read percentage pill while reading",
                            checked = readerSettings.showPercentBadge,
                            onCheckedChange = { v -> Graph.readerPrefs.update { it.copy(showPercentBadge = v) } },
                        )
                        SwitchSetting(
                            title = "Preload next chapter panels",
                            subtitle = "Silently warm the first 5 panels of the next chapter past 70%",
                            checked = readerSettings.preloadNextChapter,
                            onCheckedChange = { v -> Graph.readerPrefs.update { it.copy(preloadNextChapter = v) } },
                        )
                        SwitchSetting(
                            title = "Volume-key scrolling",
                            subtitle = "Scroll pages using hardware volume buttons",
                            checked = readerSettings.volumeKeyScroll,
                            onCheckedChange = { v -> Graph.readerPrefs.update { it.copy(volumeKeyScroll = v) } },
                        )
                        SwitchSetting(
                            title = "Tap-zone scrolling",
                            subtitle = "Tap top/bottom edges to scroll, center for controls",
                            checked = readerSettings.tapZones,
                            onCheckedChange = { v -> Graph.readerPrefs.update { it.copy(tapZones = v) } },
                        )
                        SwitchSetting(
                            title = "Keep screen awake",
                            subtitle = "Prevent sleep while reading chapters",
                            checked = readerSettings.keepScreenOn,
                            onCheckedChange = { v -> Graph.readerPrefs.update { it.copy(keepScreenOn = v) } },
                        )
                    }
                }

                // 5. Smart Storage, Auto-Cleanup & Backup
                item(key = "storage-about") {
                    SettingsCard(title = "Storage, Cleanup & Backup") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Offline downloads", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                Text(
                                    text = "${formatBytes(downloadBytes)} downloaded · ${formatBytes(cacheBytes)} reader cache",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AsuraTextSubtle,
                                )
                            }
                            if (cacheBytes > 0L) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            Graph.repo.clearOnlineCache()
                                            reloadStorage()
                                            snackbarHostState.showSnackbar("Online reader cache cleared.")
                                        }
                                    },
                                ) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp), tint = AsuraAccent)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Clear cache", fontSize = 12.sp, color = AsuraAccent)
                                }
                            }
                        }

                        Spacer(Modifier.height(6.dp))
                        SwitchSetting(
                            title = "Auto-delete read downloads",
                            subtitle = "Automatically remove downloaded chapters after finishing them",
                            checked = appSettings.autoDeleteAfterRead,
                            onCheckedChange = { v ->
                                Graph.appPrefs.update { it.copy(autoDeleteAfterRead = v) }
                            },
                        )

                        if (appSettings.autoDeleteAfterRead) {
                            Spacer(Modifier.height(4.dp))
                            Text("Keep recently read chapters (buffer)", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                            Spacer(Modifier.height(6.dp))
                            AsuraSegmentedTabs(
                                options = AppPrefs.KEEP_LAST_OPTIONS.map { n -> n to if (n == 0) "None" else "$n" },
                                selected = appSettings.keepLastDownloaded,
                                onSelect = { n -> Graph.appPrefs.update { it.copy(keepLastDownloaded = n) } },
                            )
                        }

                        Spacer(Modifier.height(8.dp))
                        Text("Reader cache limit", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                        Spacer(Modifier.height(6.dp))
                        AsuraSegmentedTabs(
                            options = AppPrefs.CACHE_CAP_OPTIONS_MB.map { mb ->
                                mb to if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"
                            },
                            selected = appSettings.onlineCacheCapMb,
                            onSelect = { mb ->
                                Graph.appPrefs.update { it.copy(onlineCacheCapMb = mb) }
                                scope.launch(Dispatchers.IO) {
                                    Graph.repo.enforceOnlineCacheCap()
                                    withContext(Dispatchers.Main) { reloadStorage() }
                                }
                            },
                        )

                        HorizontalDivider(color = AsuraOutline, modifier = Modifier.padding(vertical = 10.dp))

                        Text("Offline Backup & Restore", style = MaterialTheme.typography.labelMedium, color = AsuraTextMuted)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Save or restore your library, reading statuses, chapter progress, and settings as a JSON file.",
                            style = MaterialTheme.typography.labelSmall,
                            color = AsuraTextSubtle,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(Date())
                                    exportBackupLauncher.launch("asura-reader-backup-$stamp.json")
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text("Export JSON", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { importBackupLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(8.dp),
                            ) {
                                Text("Restore JSON", fontSize = 12.sp)
                            }
                        }

                        HorizontalDivider(color = AsuraOutline, modifier = Modifier.padding(vertical = 10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onCheckAppUpdates)
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.SystemUpdate,
                                contentDescription = null,
                                tint = if (hasAppUpdate) AsuraGold else AsuraAccent,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("App updates", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                                Text(
                                    text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})" +
                                        if (hasAppUpdate) " · Update available" else "",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (hasAppUpdate) AsuraGold else AsuraTextSubtle,
                                )
                            }
                            Text("Check", fontSize = 12.sp, color = AsuraAccent, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun AccountSectionContent(
    session: AccountSession?,
    syncing: Boolean,
    onSignIn: () -> Unit,
    onSync: () -> Unit,
    onSignOut: () -> Unit,
) {
    if (session == null) {
        Text(
            text = "Sign in to sync your Asura Scans bookmarks, reading history, and unlock early-access chapters if your account has a subscription.",
            style = MaterialTheme.typography.bodySmall,
            color = AsuraTextMuted,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onSignIn,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(8.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
        ) {
            Icon(Icons.AutoMirrored.Filled.Login, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text("Sign in to Asura Scans", fontWeight = FontWeight.Bold)
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (session.avatarUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(session.avatarUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = session.username,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(44.dp).clip(CircleShape),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(AsuraPurple.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Person, contentDescription = null, tint = AsuraAccent)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = session.username.ifBlank { "Asura Member" },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (session.hasPremium) {
                        Text(
                            text = "PREMIUM",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color(0xFF13111A),
                            modifier = Modifier
                                .background(AsuraGold, RoundedCornerShape(4.dp))
                                .padding(horizontal = 5.dp, vertical = 2.dp),
                        )
                    }
                }
                if (session.email.isNotBlank()) {
                    Text(
                        text = session.email,
                        style = MaterialTheme.typography.labelSmall,
                        color = AsuraTextSubtle,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onSync,
                enabled = !syncing,
                modifier = Modifier.weight(1.3f),
                shape = RoundedCornerShape(8.dp),
            ) {
                if (syncing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AsuraPurple)
                    Spacer(Modifier.width(6.dp))
                    Text("Syncing…")
                } else {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync now")
                }
            }
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(8.dp),
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Sign out")
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AsuraSurface)
            .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
            .padding(14.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = AsuraAccent,
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}

@Composable
private fun SwitchSetting(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = AsuraTextSubtle)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun BackgroundPermissionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    grantedLabel: String,
    actionLabel: String,
    onAction: () -> Unit,
) {
    val badgeColor = if (granted) AsuraCompleted else AsuraHiatus
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (!granted) Modifier.clickable(onClick = onAction) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Default.CheckCircle else Icons.Default.WarningAmber,
            contentDescription = null,
            tint = badgeColor,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = Color.White)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = AsuraTextSubtle)
        }
        Spacer(Modifier.width(8.dp))
        if (granted) {
            Text(
                text = grantedLabel,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = AsuraCompleted,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AsuraCompleted.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
            )
        } else {
            Text(
                text = actionLabel,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = AsuraGold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AsuraHiatus.copy(alpha = 0.16f))
                    .border(1.dp, AsuraHiatus.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable(onClick = onAction)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
    }
}
