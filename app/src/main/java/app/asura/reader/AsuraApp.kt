package app.asura.reader

import android.app.Application
import android.os.Build
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.imageHttpClient
import app.asura.reader.data.update.Updates
import app.asura.reader.data.work.AppNotifications
import app.asura.reader.data.work.ChapterChecker
import app.asura.reader.data.work.DailyTokenClaimer
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AsuraApp : Application(), ImageLoaderFactory {

    private val appInitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        AppNotifications.ensureChannels(this)
        // Offload WorkManager + prefs sync off the main thread so cold launch renders immediately.
        appInitScope.launch {
            ChapterChecker.syncSchedule(this@AsuraApp)
            DailyTokenClaimer.syncSchedule(this@AsuraApp)
            if (!BuildConfig.DEBUG) {
                Updates.schedule(this@AsuraApp)
            }
        }
    }

    /**
     * Covers and comment GIFs/images come from the CDN, which rejects non-browser user agents,
     * so Coil uses a tuned [imageHttpClient], 25% RAM cache, 100 MB disk cache, and
     * `respectCacheHeaders(false)` so covers stay instant across sessions.
     */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(imageHttpClient())
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.25)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(cacheDir, "coil_images"))
                .maxSizeBytes(100L * 1024L * 1024L)
                .build()
        }
        .respectCacheHeaders(false)
        .components {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(ImageDecoderDecoder.Factory())
            } else {
                add(GifDecoder.Factory())
            }
        }
        .crossfade(160)
        .build()
}
