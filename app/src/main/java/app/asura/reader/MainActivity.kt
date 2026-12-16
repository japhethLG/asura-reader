package app.asura.reader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import app.asura.reader.data.update.UpdatePrefs
import app.asura.reader.data.work.AppNotifications
import app.asura.reader.ui.AppNav
import app.asura.reader.ui.AsuraUrlParser
import app.asura.reader.ui.DeepLink
import app.asura.reader.ui.DeepLinkBus
import app.asura.reader.ui.reader.ReaderKeyHandler
import app.asura.reader.ui.theme.AsuraTheme

class MainActivity : ComponentActivity() {

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* banner/settings handle denied state */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        askNotificationPermissionOnce()
        handleIntent(intent)
        setContent {
            AsuraTheme {
                AppNav()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return

        val route = intent.getStringExtra(AppNotifications.EXTRA_OPEN_ROUTE)
        if (!route.isNullOrBlank()) {
            intent.removeExtra(AppNotifications.EXTRA_OPEN_ROUTE)
            DeepLinkBus.emit(DeepLink(openRoute = route))
            return
        }

        val seriesId = intent.getLongExtra(AppNotifications.EXTRA_SERIES_ID, -1L)
        if (seriesId > 0L) {
            val chapter = if (intent.hasExtra(AppNotifications.EXTRA_CHAPTER_NUMBER)) {
                intent.getDoubleExtra(AppNotifications.EXTRA_CHAPTER_NUMBER, Double.NaN)
                    .takeIf { !it.isNaN() }
            } else {
                null
            }
            intent.removeExtra(AppNotifications.EXTRA_SERIES_ID)
            intent.removeExtra(AppNotifications.EXTRA_CHAPTER_NUMBER)
            DeepLinkBus.emit(DeepLink(seriesId = seriesId, chapterNumber = chapter))
            return
        }

        if (intent.action == Intent.ACTION_VIEW) {
            val url = intent.data?.toString()
            val parsed = AsuraUrlParser.parse(url)
            if (parsed != null) {
                intent.data = null
                DeepLinkBus.emit(DeepLink(seriesSlug = parsed.first, chapterNumber = parsed.second))
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP) &&
            ReaderKeyHandler.dispatch(keyCode)
        ) {
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    /** Ask for notification permission once on Android 13+ so chapter/download/update alerts work. */
    private fun askNotificationPermissionOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val prefs = UpdatePrefs(this)
        if (prefs.notificationsAsked) return
        prefs.notificationsAsked = true
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
