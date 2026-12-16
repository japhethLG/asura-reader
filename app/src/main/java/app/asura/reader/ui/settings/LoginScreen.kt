package app.asura.reader.ui.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import app.asura.reader.data.Graph
import app.asura.reader.ui.common.AsuraSegmentedTabs
import app.asura.reader.ui.common.ScreenScaffold
import app.asura.reader.ui.theme.AsuraAccent
import app.asura.reader.ui.theme.AsuraBg
import app.asura.reader.ui.theme.AsuraOutline
import app.asura.reader.ui.theme.AsuraPurple
import app.asura.reader.ui.theme.AsuraSurface
import app.asura.reader.ui.theme.AsuraTextMuted
import app.asura.reader.ui.theme.AsuraTextSubtle
import kotlinx.coroutines.launch

private enum class LoginTab(val label: String) {
    InApp("Email & Password"),
    GoogleOrToken("Google SSO / Token"),
}

@Composable
fun LoginScreen(
    onBack: () -> Unit,
    onSignedIn: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var tab by remember { mutableStateOf(LoginTab.InApp) }
    var busy by remember { mutableStateOf(false) }
    var tokenInput by remember { mutableStateOf("") }
    var captured by remember { mutableStateOf(false) }

    fun finishBrowserLogin(access: String, refresh: String) {
        if (captured || busy) return
        captured = true
        busy = true
        scope.launch {
            runCatching { Graph.repo.signInFromBrowser(access, refresh) }
                .onSuccess { onSignedIn() }
                .onFailure { err ->
                    captured = false
                    busy = false
                    snackbarHostState.showSnackbar(err.message ?: "Could not complete sign-in.")
                }
        }
    }

    ScreenScaffold(
        title = "Sign In",
        purpleHeader = true,
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    AsuraSegmentedTabs(
                        options = LoginTab.entries.map { it to it.label },
                        selected = tab,
                        onSelect = { tab = it },
                    )
                }

                when (tab) {
                    LoginTab.InApp -> {
                        InAppLoginWebView(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            onTokensFound = ::finishBrowserLogin,
                        )
                    }

                    LoginTab.GoogleOrToken -> {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AsuraSurface)
                                    .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "About Google SSO",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                )
                                Text(
                                    text = "Google blocks OAuth inside embedded Android WebViews, and asurascans.com redirects back to the website rather than a native app URI.\n\n" +
                                        "Two ways to sign in with a Google-linked account:\n" +
                                        "1. Easiest: Open asurascans.com/settings in your browser, set an account password, then sign in on the Email & Password tab.\n" +
                                        "2. Or sign in with Google in your browser and paste your refresh_token (or access_token) below.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AsuraTextMuted,
                                    lineHeight = 19.sp,
                                )
                                Spacer(Modifier.height(4.dp))
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse("https://asurascans.com/settings")),
                                            )
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Open asurascans.com in Browser")
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AsuraSurface)
                                    .border(1.dp, AsuraOutline, RoundedCornerShape(10.dp))
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = AsuraAccent, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Connect with Session Token",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                    )
                                }
                                OutlinedTextField(
                                    value = tokenInput,
                                    onValueChange = { tokenInput = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("Paste refresh_token or access_token…", fontSize = 13.sp, color = AsuraTextSubtle) },
                                    minLines = 3,
                                    maxLines = 5,
                                    shape = RoundedCornerShape(8.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedContainerColor = AsuraBg,
                                        unfocusedContainerColor = AsuraBg,
                                        focusedBorderColor = AsuraPurple,
                                        unfocusedBorderColor = AsuraOutline,
                                    ),
                                )
                                Button(
                                    onClick = {
                                        if (busy) return@Button
                                        busy = true
                                        scope.launch {
                                            runCatching { Graph.repo.signInWithToken(tokenInput) }
                                                .onSuccess { onSignedIn() }
                                                .onFailure { err ->
                                                    busy = false
                                                    snackbarHostState.showSnackbar(
                                                        err.message ?: "Token could not be verified.",
                                                    )
                                                }
                                        }
                                    },
                                    enabled = tokenInput.isNotBlank() && !busy,
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AsuraPurple),
                                ) {
                                    Text("Verify & Connect Account", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            if (busy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = AsuraPurple)
                        Spacer(Modifier.height(10.dp))
                        Text("Syncing your Asura account…", color = Color.White, style = MaterialTheme.typography.bodySmall)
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun InAppLoginWebView(
    modifier: Modifier = Modifier,
    onTokensFound: (accessToken: String, refreshToken: String) -> Unit,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        return false
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        super.onPageFinished(view, url)
                        if (url.isNullOrBlank() || !url.startsWith("https://asurascans.com")) return
                        checkTokens(view, onTokensFound)
                    }

                    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
                        super.doUpdateVisitedHistory(view, url, isReload)
                        if (url != null && url.startsWith("https://asurascans.com") && !url.contains("/login")) {
                            checkTokens(view, onTokensFound)
                        }
                    }
                }
                loadUrl("https://asurascans.com/login")
            }
        },
    )
}

private fun checkTokens(
    view: WebView,
    onTokensFound: (accessToken: String, refreshToken: String) -> Unit,
) {
    view.evaluateJavascript(
        "(function(){return JSON.stringify({a:localStorage.getItem('access_token')||'',r:localStorage.getItem('refresh_token')||''});})()",
    ) { raw ->
        if (raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
        runCatching {
            // evaluateJavascript returns a JSON-encoded string literal, so unwrap outer quotes/escapes.
            val unescaped = raw.trim().removeSurrounding("\"")
                .replace("\\\"", "\"")
                .replace("\\\\", "\\")
            val access = Regex("\"a\":\"([^\"]*)\"").find(unescaped)?.groupValues?.get(1).orEmpty()
            val refresh = Regex("\"r\":\"([^\"]*)\"").find(unescaped)?.groupValues?.get(1).orEmpty()
            if (access.isNotBlank() || refresh.isNotBlank()) {
                onTokensFound(access, refresh)
            }
        }
    }
}
