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
     * Covers and comment GIFs/images come from the CDN, which rejects non-browser user agents,
     * so Coil uses [imageHttpClient] plus animated GIF/WebP decoders.
     */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(imageHttpClient())
        .components {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                add(ImageDecoderDecoder.Factory())
            } else {
                add(GifDecoder.Factory())
            }
        }
        .crossfade(true)
        .build()
}
