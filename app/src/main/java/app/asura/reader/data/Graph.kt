package app.asura.reader.data

import android.app.Application
import app.asura.reader.data.local.AccountPrefs
import app.asura.reader.data.local.AppPrefs
import app.asura.reader.data.local.LibraryStore
import app.asura.reader.data.local.ReaderPrefs
import app.asura.reader.data.remote.AsuraClient
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/**
 * Manual dependency graph. The app is small enough that a container is more ceremony
 * than value; workers reach the same singletons through here.
 */
object Graph {
    lateinit var app: Application
        private set

    val store: LibraryStore by lazy { LibraryStore(app) }
    val appPrefs: AppPrefs by lazy { AppPrefs(app) }
    val accountPrefs: AccountPrefs by lazy { AccountPrefs(app) }
    val readerPrefs: ReaderPrefs by lazy { ReaderPrefs(app) }
    private val tokenRefreshLock = Any()
    @Volatile private var lastTokenRefreshAt = 0L

    val api: AsuraClient by lazy {
        AsuraClient(
            tokenProvider = { accountPrefs.current?.accessToken?.takeIf { it.isNotBlank() } },
            tokenRefresher = {
                synchronized(tokenRefreshLock) {
                    val cur = accountPrefs.current ?: return@synchronized null
                    val now = System.currentTimeMillis()
                    // Deduplicate concurrent refresh races (e.g., rotating refresh tokens on resume/chapter open).
                    if (now - lastTokenRefreshAt < 5_000L &&
                        !AsuraClient.isJwtExpiringSoon(cur.accessToken, bufferMs = 60_000L, nowMs = now)
                    ) {
                        return@synchronized cur.accessToken
                    }
                    val refresh = cur.refreshToken.takeIf { it.isNotBlank() }
                        ?: return@synchronized null
                    runCatching {
                        val fresh = api.refreshSession(refresh)
                        accountPrefs.save(fresh)
                        lastTokenRefreshAt = System.currentTimeMillis()
                        fresh.accessToken
                    }.getOrNull()
                }
            },
        )
    }

    /** Proactively refreshes the access token when expired or within 2 minutes of expiry. */
    fun ensureFreshAccessToken(): String? {
        val cur = accountPrefs.current ?: return null
        if (!AsuraClient.isJwtExpiringSoon(cur.accessToken)) return cur.accessToken
        return synchronized(tokenRefreshLock) {
            val latest = accountPrefs.current ?: return@synchronized null
            if (!AsuraClient.isJwtExpiringSoon(latest.accessToken)) return@synchronized latest.accessToken
            val refresh = latest.refreshToken.takeIf { it.isNotBlank() } ?: return@synchronized latest.accessToken
            runCatching {
                val fresh = api.refreshSession(refresh)
                accountPrefs.save(fresh)
                lastTokenRefreshAt = System.currentTimeMillis()
                fresh.accessToken
            }.getOrNull() ?: latest.accessToken
        }
    }
    val repo: LibraryRepository by lazy { LibraryRepository(api, store, accountPrefs, appPrefs, app) }

    /** Plain HTTP client for GitHub OTA checks and APK downloads. */
    val updateHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    fun init(application: Application) {
        app = application
    }
}
