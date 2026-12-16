package app.asura.reader

import android.Manifest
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
import app.asura.reader.ui.AppNav
import app.asura.reader.ui.reader.ReaderKeyHandler
import app.asura.reader.ui.theme.AsuraTheme

class MainActivity : ComponentActivity() {

    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* banner still works if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        askNotificationPermissionOnce()
        setContent {
            AsuraTheme {
                AppNav()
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

    /** Ask for notification permission once on Android 13+ so background update checks can notify. */
    private fun askNotificationPermissionOnce() {
        if (BuildConfig.DEBUG || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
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
