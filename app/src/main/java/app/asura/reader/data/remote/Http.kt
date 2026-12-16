package app.asura.reader.data.remote

import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient

/**
 * The CDN rejects requests without a browser user agent (403), so both the page client and
 * Coil send one. Kept here so the two never drift apart.
 */
const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

const val SITE_REFERER = "https://asurascans.com/"

/**
 * Shared high-throughput OkHttp tuning: keeps 12 warm HTTP/2 connections alive to the CDN/site
 * and raises per-host concurrency from OkHttp's default 5 to 12 so covers + panels never queue.
 */
fun tunedDispatcher(): Dispatcher = Dispatcher().apply {
    maxRequests = 64
    maxRequestsPerHost = 12
}

fun tunedConnectionPool(): ConnectionPool = ConnectionPool(12, 5, TimeUnit.MINUTES)

fun imageHttpClient(): OkHttpClient = OkHttpClient.Builder()
    .dispatcher(tunedDispatcher())
    .connectionPool(tunedConnectionPool())
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(45, TimeUnit.SECONDS)
    .callTimeout(45, TimeUnit.SECONDS)
    .retryOnConnectionFailure(true)
    .addInterceptor { chain ->
        val request = chain.request().newBuilder()
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept", "image/avif,image/webp,image/*,*/*;q=0.8")
            .header("Referer", SITE_REFERER)
            .build()
        chain.proceed(request)
    }
    .build()
