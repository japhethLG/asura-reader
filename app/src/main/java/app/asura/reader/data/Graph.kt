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
    val api: AsuraClient by lazy {
        AsuraClient(
            tokenProvider = { accountPrefs.current?.accessToken?.takeIf { it.isNotBlank() } },
            tokenRefresher = {
                val refresh = accountPrefs.current?.refreshToken?.takeIf { it.isNotBlank() }
                    ?: return@AsuraClient null
                runCatching {
                    val fresh = api.refreshSession(refresh)
                    accountPrefs.save(fresh)
                    fresh.accessToken
                }.getOrNull()
            },
        )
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
