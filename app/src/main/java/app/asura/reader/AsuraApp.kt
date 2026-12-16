package app.asura.reader

import android.app.Application
import app.asura.reader.data.Graph
import app.asura.reader.data.remote.imageHttpClient
import app.asura.reader.data.update.Updates
import app.asura.reader.data.work.AppNotifications
import app.asura.reader.data.work.ChapterChecker
import app.asura.reader.data.work.DailyTokenClaimer
import coil.ImageLoader
import coil.ImageLoaderFactory

class AsuraApp : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        AppNotifications.ensureChannels(this)
        ChapterChecker.syncSchedule(this)
        DailyTokenClaimer.syncSchedule(this)
        if (!BuildConfig.DEBUG) {
            Updates.schedule(this)
        }
    }

    /**
     * Covers come from the CDN, which rejects non-browser user agents, so Coil uses the
     * shared client in [imageHttpClient]. Reader pages are decoded straight off disk by
     * `Tiles`, so this loader only ever sees covers.
     */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(imageHttpClient())
        .crossfade(true)
        .build()
}
