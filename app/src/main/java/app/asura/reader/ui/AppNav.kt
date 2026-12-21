package app.asura.reader.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.asura.reader.BuildConfig
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.chapterKey
import app.asura.reader.data.update.ReleaseInfo
import app.asura.reader.data.update.UpdateDownloadState
import app.asura.reader.data.update.Updates
import app.asura.reader.data.work.ChapterChecker
import app.asura.reader.data.work.DailyTokenClaimer
import app.asura.reader.data.work.DailyTokenTrigger
import app.asura.reader.ui.account.AsuraAccountMenuDialog
import app.asura.reader.ui.account.ForYouScreen
import app.asura.reader.ui.account.HistoryScreen
import app.asura.reader.ui.account.MessagesScreen
import app.asura.reader.ui.account.NotificationsScreen
import app.asura.reader.ui.account.ProfileScreen
import app.asura.reader.ui.browse.BrowsePreset
import app.asura.reader.ui.browse.BrowseScreen
import app.asura.reader.ui.common.FeatureShowcaseDialog
import app.asura.reader.ui.common.FeatureShowcasePolicy
import app.asura.reader.ui.common.ShowcaseTab
import app.asura.reader.ui.common.UpdateBanner
import app.asura.reader.ui.common.UpdatesDialog
import app.asura.reader.ui.downloads.DownloadsScreen
import app.asura.reader.ui.home.HomeScreen
import app.asura.reader.ui.library.LibraryScreen
import app.asura.reader.ui.reader.ReaderScreen
import app.asura.reader.ui.series.SeriesScreen
import app.asura.reader.ui.settings.LoginScreen
import app.asura.reader.ui.settings.SettingsScreen
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraTextSubtle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

data class DeepLink(
    val seriesId: Long = 0L,
    val seriesSlug: String? = null,
    val chapterNumber: Double? = null,
    val openRoute: String? = null,
)

/** Pure JVM-testable parser for asurascans.com series & chapter deep link URLs. */
object AsuraUrlParser {
    private val pattern = Regex(
        """https?://(?:www\.)?asurascans\.com/(?:comics|series)/([^/?#]+)(?:/chapter/([0-9]+(?:\.[0-9]+)?))?""",
        RegexOption.IGNORE_CASE,
    )

    fun parse(url: String?): Pair<String, Double?>? {
        if (url.isNullOrBlank()) return null
        val match = pattern.find(url.trim()) ?: return null
        val slug = match.groupValues[1].trim().takeIf { it.isNotBlank() } ?: return null
        val chapter = match.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }?.toDoubleOrNull()
        return slug to chapter
    }
}

object DeepLinkBus {
    val pending = MutableStateFlow<DeepLink?>(null)

    fun emit(link: DeepLink) {
        pending.value = link
    }

    fun consume() {
        pending.value = null
    }
}

private object Routes {
    const val HOME = "home"
    const val BROWSE = "browse"
    const val LIBRARY = "library"
    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val LOGIN = "login"
    const val PROFILE = "profile/{username}"
    const val NOTIFICATIONS = "notifications"
    const val MESSAGES = "messages"
    const val FOR_YOU = "for_you"
    const val HISTORY = "history"
    const val SERIES = "series/{seriesId}?slug={slug}"
    const val READER = "reader/{seriesId}/{number}"

    fun profile(username: String): String = "profile/${Uri.encode(username)}"

    fun series(id: Long, slug: String? = null): String =
        "series/$id?slug=${Uri.encode(slug.orEmpty())}"

    fun reader(seriesId: Long, number: Double): String =
        "reader/$seriesId/${number.chapterKey()}"
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab(Routes.HOME, "Home", Icons.Default.Home),
    Tab(Routes.BROWSE, "Browse", Icons.Default.Explore),
    Tab(Routes.LIBRARY, "Library", Icons.AutoMirrored.Filled.MenuBook),
    Tab(Routes.DOWNLOADS, "Downloads", Icons.Default.Download),
)

@Composable
fun AppNav() {
    val nav = rememberNavController()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val showTabs = tabs.any { it.route == currentRoute }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val activeDownloads by remember { Graph.repo.activeDownloads() }
        .collectAsState(initial = emptyList())
    val pendingDeepLink by DeepLinkBus.pending.collectAsState()
    val appSettings by Graph.appPrefs.settings.collectAsState()
    val accountSession by Graph.accountPrefs.session.collectAsState()

    var updateOffer by remember { mutableStateOf<ReleaseInfo?>(null) }
    val updateDownloadState by Updates.downloadState.collectAsState()
    val downloadProgress: Float? = (updateDownloadState as? UpdateDownloadState.Downloading)?.progress
    val readyToInstall: Boolean = (updateDownloadState as? UpdateDownloadState.ReadyToInstall)?.let {
        it.info.versionCode == updateOffer?.versionCode && it.apk.isFile
    } == true
    var autoLaunchedCode by remember { mutableStateOf(0) }
    var showUpdatesDialog by remember { mutableStateOf(false) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showcaseTab by remember { mutableStateOf<ShowcaseTab?>(null) }
    var hasExistingUserData by remember { mutableStateOf<Boolean?>(null) }
    var autoTourEvaluated by remember { mutableStateOf(false) }
    var pendingBrowsePreset by remember { mutableStateOf<BrowsePreset?>(null) }
    val appSnackbarHost = remember { androidx.compose.material3.SnackbarHostState() }

    // Detect brand-new install vs. existing upgrader once at startup:
    // new users see the interactive tour automatically; existing users get a non-blocking Home banner.
    LaunchedEffect(Unit) {
        val existing = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Graph.store.hasAnyStoredSeries() || accountSession != null
        }
        hasExistingUserData = existing
        if (!autoTourEvaluated) {
            autoTourEvaluated = true
            if (FeatureShowcasePolicy.shouldAutoOpenTour(appSettings.lastSeenShowcaseVersion, existing)) {
                showcaseTab = ShowcaseTab.Tour
            }
        }
    }

    LaunchedEffect(updateDownloadState) {
        when (val st = updateDownloadState) {
            is UpdateDownloadState.ReadyToInstall -> {
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    autoLaunchedCode != st.info.versionCode
                ) {
                    autoLaunchedCode = st.info.versionCode
                    context.findActivity()?.let { activity ->
                        Updates.launchInstallerOrFallback(activity, st.apk)
                    }
                }
            }
            is UpdateDownloadState.Failed -> {
                appSnackbarHost.showSnackbar("Update download failed: ${st.message}")
                Updates.clearDownloadError()
            }
            else -> Unit
        }
    }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        DeepLinkBus.consume()
        when {
            link.openRoute == "downloads" -> nav.switchTab(Routes.DOWNLOADS)
            link.openRoute == "messages" -> nav.navigate(Routes.MESSAGES)
            link.openRoute == "notifications" -> nav.navigate(Routes.NOTIFICATIONS)
            link.seriesId > 0L && link.chapterNumber != null ->
                nav.navigate(Routes.reader(link.seriesId, link.chapterNumber))
            link.seriesId > 0L -> nav.navigate(Routes.series(link.seriesId))
            !link.seriesSlug.isNullOrBlank() && link.chapterNumber != null -> {
                scope.launch {
                    val resolved = Graph.repo.resolveSeriesBySlug(link.seriesSlug)
                    if (resolved != null) {
                        nav.navigate(Routes.reader(resolved.id, link.chapterNumber))
                    } else {
                        nav.navigate(Routes.series(0L, link.seriesSlug))
                    }
                }
            }
            !link.seriesSlug.isNullOrBlank() -> nav.navigate(Routes.series(0L, link.seriesSlug))
        }
    }

    // Check GitHub on every app open (debounced to once a minute inside Updates.check).
    // Debug builds skip automatic checks because a release APK installs beside them.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    Graph.ensureFreshAccessToken()
                }
                scope.launch {
                    ChapterChecker.checkOnResumeIfStale(context)
                }
                scope.launch {
                    DailyTokenClaimer.syncSchedule(context)
                    val claimed = DailyTokenClaimer.claimIfEligible(
                        context = context,
                        trigger = DailyTokenTrigger.APP_RESUME,
                        notifyIfClaimed = false,
                    )
                    if (claimed?.justClaimed == true) {
                        appSnackbarHost.showSnackbar("Daily token claimed! (+1 · Balance: ${claimed.balance} tokens)")
                    }
                }
                if (!BuildConfig.DEBUG) {
                    scope.launch {
                        val offer = Updates.check(context, Graph.updateHttp)
                        if (offer != null) {
                            Updates.cancelNotification(context)
                            Updates.syncCachedReadyState(context, offer)
                        }
                        updateOffer = offer
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun startInstall(info: ReleaseInfo) {
        Updates.startBackgroundDownload(context, info)
    }

    fun openBrowseWith(preset: BrowsePreset? = null) {
        if (preset != null) pendingBrowsePreset = preset
        nav.switchTab(Routes.BROWSE)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { androidx.compose.material3.SnackbarHost(appSnackbarHost) },
        bottomBar = {
            if (showTabs) {
                Column {
                    updateOffer?.let { info ->
                        UpdateBanner(
                            info = info,
                            downloadProgress = downloadProgress,
                            readyToInstall = readyToInstall,
                            onUpdate = { startInstall(info) },
                            onDismiss = {
                                Updates.skip(context, info.versionCode)
                                updateOffer = null
                            },
                        )
                    }
                    NavigationBar(containerColor = AsuraSurface) {
                        tabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { nav.switchTab(tab.route) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.White,
                                    selectedTextColor = Color.White,
                                    indicatorColor = AsuraPurple,
                                    unselectedIconColor = AsuraTextSubtle,
                                    unselectedTextColor = AsuraTextSubtle,
                                ),
                                icon = {
                                    if (tab.route == Routes.DOWNLOADS && activeDownloads.isNotEmpty()) {
                                        BadgedBox(
                                            badge = {
                                                Badge(containerColor = AsuraPurple, contentColor = Color.White) {
                                                    Text(activeDownloads.size.coerceAtMost(99).toString())
                                                }
                                            },
                                        ) {
                                            Icon(tab.icon, contentDescription = null)
                                        }
                                    } else {
                                        Icon(tab.icon, contentDescription = null)
                                    }
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(padding),
        ) {
            composable(Routes.HOME) {
                val showFeatureBanner = hasExistingUserData?.let { existing ->
                    FeatureShowcasePolicy.shouldShowHomeBanner(
                        lastSeenVersion = appSettings.lastSeenShowcaseVersion,
                        dismissedBannerVersion = appSettings.dismissedShowcaseBannerVersion,
                        hasExistingUserData = existing,
                    )
                } == true
                HomeScreen(
                    onOpenSeries = { slug -> nav.navigate(Routes.series(0L, slug)) },
                    onOpenChapter = { seriesId, number ->
                        nav.navigate(Routes.reader(seriesId, number))
                    },
                    onSearch = { openBrowseWith(BrowsePreset(focusSearch = true)) },
                    onBrowsePopular = { openBrowseWith(BrowsePreset(sort = "popular")) },
                    onOpenSettings = { showAccountMenu = true },
                    hasUpdate = updateOffer != null,
                    showFeatureBanner = showFeatureBanner,
                    onOpenFeatureShowcase = { showcaseTab = ShowcaseTab.Tour },
                    onDismissFeatureBanner = {
                        Graph.appPrefs.update {
                            it.copy(dismissedShowcaseBannerVersion = FeatureShowcasePolicy.CURRENT_VERSION)
                        }
                    },
                )
            }

            composable(Routes.BROWSE) {
                BrowseScreen(
                    preset = pendingBrowsePreset,
                    onConsumePreset = { pendingBrowsePreset = null },
                    onOpen = { slug -> nav.navigate(Routes.series(0L, slug)) },
                    onOpenSettings = { showAccountMenu = true },
                )
            }

            composable(Routes.LIBRARY) {
                LibraryScreen(
                    onOpenSeries = { id -> nav.navigate(Routes.series(id)) },
                    onResumeChapter = { id, number -> nav.navigate(Routes.reader(id, number)) },
                    onBrowse = { nav.switchTab(Routes.BROWSE) },
                    onOpenSettings = { showAccountMenu = true },
                    hasUpdate = updateOffer != null,
                )
            }

            composable(Routes.DOWNLOADS) {
                DownloadsScreen(
                    onOpenSeries = { id -> nav.navigate(Routes.series(id)) },
                    onBrowse = { nav.switchTab(Routes.BROWSE) },
                    onOpenSettings = { showAccountMenu = true },
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    onBack = { nav.popBackStack() },
                    onOpenLogin = { nav.navigate(Routes.LOGIN) },
                    onOpenProfile = { username -> nav.navigate(Routes.profile(username)) },
                    onCheckAppUpdates = { showUpdatesDialog = true },
                    hasAppUpdate = updateOffer != null,
                    onOpenFeatureShowcase = { tab -> showcaseTab = tab },
                )
            }

            composable(Routes.LOGIN) {
                LoginScreen(
                    onBack = { nav.popBackStack() },
                    onSignedIn = {
                        nav.popBackStack()
                        scope.launch {
                            DailyTokenClaimer.syncSchedule(context)
                            val claimed = DailyTokenClaimer.claimIfEligible(
                                context = context,
                                trigger = DailyTokenTrigger.APP_RESUME,
                            )
                            if (claimed?.justClaimed == true) {
                                appSnackbarHost.showSnackbar("Daily token claimed! (+1 · Balance: ${claimed.balance} tokens)")
                            }
                        }
                    },
                )
            }

            composable(
                route = Routes.PROFILE,
                arguments = listOf(navArgument("username") { type = NavType.StringType }),
            ) { entry ->
                val username = entry.arguments?.getString("username").orEmpty()
                ProfileScreen(
                    username = username,
                    onBack = { nav.popBackStack() },
                    onOpenSeries = { slug -> nav.navigate(Routes.series(0L, slug)) },
                    onOpenSettings = { nav.navigate(Routes.SETTINGS) },
                    onOpenMessages = { nav.navigate(Routes.MESSAGES) },
                    onOpenLogin = { nav.navigate(Routes.LOGIN) },
                )
            }

            composable(Routes.NOTIFICATIONS) {
                NotificationsScreen(
                    onBack = { nav.popBackStack() },
                    onOpenSeriesId = { id -> nav.navigate(Routes.series(id)) },
                    onOpenSeriesSlug = { slug -> nav.navigate(Routes.series(0L, slug)) },
                    onOpenChapter = { id, number -> nav.navigate(Routes.reader(id, number)) },
                    onOpenMessages = { nav.navigate(Routes.MESSAGES) },
                    onOpenProfile = { u -> nav.navigate(Routes.profile(u)) },
                )
            }

            composable(Routes.MESSAGES) {
                MessagesScreen(
                    onBack = { nav.popBackStack() },
                    onOpenProfile = { u -> nav.navigate(Routes.profile(u)) },
                )
            }

            composable(Routes.FOR_YOU) {
                ForYouScreen(
                    onBack = { nav.popBackStack() },
                    onOpenSeries = { slug -> nav.navigate(Routes.series(0L, slug)) },
                )
            }

            composable(Routes.HISTORY) {
                HistoryScreen(
                    onBack = { nav.popBackStack() },
                    onOpenSeries = { slug -> nav.navigate(Routes.series(0L, slug)) },
                    onResumeChapter = { id, number -> nav.navigate(Routes.reader(id, number)) },
                )
            }

            composable(
                route = Routes.SERIES,
                arguments = listOf(
                    navArgument("seriesId") { type = NavType.LongType },
                    navArgument("slug") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val id = entry.arguments?.getLong("seriesId") ?: 0L
                val slug = entry.arguments?.getString("slug")?.takeIf { it.isNotBlank() }
                SeriesScreen(
                    routeId = id,
                    slug = slug,
                    onBack = { nav.popBackStack() },
                    onRead = { seriesId, number ->
                        nav.navigate(Routes.reader(seriesId, number))
                    },
                    onGenreClick = { genreName ->
                        openBrowseWith(BrowsePreset(genreName = genreName))
                    },
                    onAuthorClick = { author ->
                        openBrowseWith(BrowsePreset(author = author))
                    },
                    onArtistClick = { artist ->
                        openBrowseWith(BrowsePreset(artist = artist))
                    },
                    onOpenLogin = { nav.navigate(Routes.LOGIN) },
                    onOpenProfile = { u -> nav.navigate(Routes.profile(u)) },
                )
            }

            composable(
                route = Routes.READER,
                arguments = listOf(
                    navArgument("seriesId") { type = NavType.LongType },
                    navArgument("number") { type = NavType.StringType },
                ),
            ) { entry ->
                val seriesId = entry.arguments?.getLong("seriesId") ?: 0L
                val number = entry.arguments?.getString("number")?.toDoubleOrNull() ?: 1.0
                ReaderScreen(
                    seriesId = seriesId,
                    number = number,
                    onBack = { nav.popBackStack() },
                    onHome = {
                        nav.navigate(Routes.HOME) {
                            popUpTo(nav.graph.findStartDestination().id) { inclusive = false }
                            launchSingleTop = true
                        }
                    },
                    onOpenCurrentSeries = {
                        val prev = nav.previousBackStackEntry
                        val prevIsSameSeries = prev?.destination?.route == Routes.SERIES &&
                            prev.arguments?.getLong("seriesId") == seriesId
                        if (prevIsSameSeries) {
                            nav.popBackStack()
                        } else {
                            nav.navigate(Routes.series(seriesId, "")) {
                                popUpTo(Routes.READER) { inclusive = true }
                            }
                        }
                    },
                    onNavigate = { next ->
                        // Replace the current reader entry so chapter hopping doesn't
                        // grow the back stack.
                        nav.navigate(Routes.reader(seriesId, next)) {
                            popUpTo(Routes.READER) { inclusive = true }
                        }
                    },
                    onOpenSeries = { recSlug ->
                        nav.navigate(Routes.series(0L, recSlug))
                    },
                    onOpenLogin = { nav.navigate(Routes.LOGIN) },
                    onOpenProfile = { u -> nav.navigate(Routes.profile(u)) },
                )
            }
        }
    }

    if (showAccountMenu) {
        AsuraAccountMenuDialog(
            onDismiss = { showAccountMenu = false },
            onOpenLogin = { nav.navigate(Routes.LOGIN) },
            onOpenProfile = { username -> nav.navigate(Routes.profile(username)) },
            onOpenNotifications = { nav.navigate(Routes.NOTIFICATIONS) },
            onOpenMessages = { nav.navigate(Routes.MESSAGES) },
            onOpenForYou = { nav.navigate(Routes.FOR_YOU) },
            onOpenHistory = { nav.navigate(Routes.HISTORY) },
            onOpenFeatureShowcase = { showcaseTab = ShowcaseTab.Tour },
            hasUnseenFeatures = FeatureShowcasePolicy.hasUnseenFeatures(appSettings.lastSeenShowcaseVersion),
            onOpenSettings = { nav.navigate(Routes.SETTINGS) },
            onSignOut = {
                scope.launch {
                    Graph.repo.signOut()
                    DailyTokenClaimer.clearLocalClaimState()
                    DailyTokenClaimer.syncSchedule(context)
                }
            },
        )
    }

    showcaseTab?.let { initialTab ->
        FeatureShowcaseDialog(
            initialTab = initialTab,
            onOpenLogin = { nav.navigate(Routes.LOGIN) },
            onOpenSettings = { nav.navigate(Routes.SETTINGS) },
            onDismiss = { showcaseTab = null },
        )
    }

    if (showUpdatesDialog) {
        UpdatesDialog(
            currentOffer = updateOffer,
            downloadProgress = downloadProgress,
            readyToInstall = readyToInstall,
            onOfferFound = {
                updateOffer = it
                Updates.syncCachedReadyState(context, it)
            },
            onInstall = { startInstall(it) },
            onDismiss = { showUpdatesDialog = false },
        )
    }
}

private fun NavHostController.switchTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
