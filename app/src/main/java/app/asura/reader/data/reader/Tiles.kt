package app.asura.reader.data.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.Build
import android.util.LruCache
import java.io.File

/** A horizontal slice of one page, at the page's native pixel scale. */
data class Tile(val index: Int, val top: Int, val height: Int)

/**
 * Asura serves whole chapters as tall webtoon strips (typically 900x16000). Drawing one
 * of those as a single bitmap asks the GPU for a texture taller than most devices allow,
 * which renders as nothing, and costs ~57 MB of ARGB. Instead each page is cut into
 * screen-sized slices with [BitmapRegionDecoder] and the slices are stacked by the reader.
 *
 * Performance: [RegionDecoderPool] keeps the 6 most recently decoded files open and indexed
 * so decoding adjacent 2048px tiles of a strip doesn't re-parse the container header on every
 * scroll frame, while per-entry locking lets different pages decode in parallel.
 */
object Tiles {

    /** Comfortably under the 4096 texture limit of older GPUs. */
    const val MAX_TILE_HEIGHT = 2048

    private class PooledDecoder(val decoder: BitmapRegionDecoder) {
        val lock = Any()
        var evicted = false
        var active = 0

        fun recycleIfSafe() {
            if (evicted && active == 0 && !decoder.isRecycled) {
                runCatching { decoder.recycle() }
            }
        }
    }

    private val decoderPool = object : LruCache<String, PooledDecoder>(6) {
        override fun entryRemoved(
            evicted: Boolean,
            key: String,
            oldValue: PooledDecoder,
            newValue: PooledDecoder?,
        ) {
            synchronized(oldValue.lock) {
                oldValue.evicted = true
                oldValue.recycleIfSafe()
            }
        }
    }

    private fun acquireDecoder(file: File): PooledDecoder? {
        val path = file.absolutePath
        synchronized(decoderPool) {
            val cached = decoderPool.get(path)
            if (cached != null) {
                synchronized(cached.lock) {
                    if (!cached.evicted && !cached.decoder.isRecycled) {
                        cached.active++
                        return cached
                    }
                }
            }
        }

        val fresh = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                BitmapRegionDecoder.newInstance(path)
            } else {
                @Suppress("DEPRECATION")
                BitmapRegionDecoder.newInstance(path, false)
            }
        } catch (_: Exception) {
            null
        } ?: return null

        val entry = PooledDecoder(fresh)
        synchronized(entry.lock) { entry.active = 1 }
        synchronized(decoderPool) {
            decoderPool.put(path, entry)
        }
        return entry
    }

    fun clearDecoders() {
        synchronized(decoderPool) {
            decoderPool.evictAll()
        }
    }

    fun split(height: Int): List<Tile> {
        if (height <= 0) return listOf(Tile(0, 0, 0))
        val out = ArrayList<Tile>(height / MAX_TILE_HEIGHT + 2)
        var top = 0
        var index = 0
        while (top < height) {
            val slice = minOf(MAX_TILE_HEIGHT, height - top)
            out += Tile(index++, top, slice)
            top += slice
        }
        return out
    }

    /** Reads only the header; used when the site omits page dimensions. */
    fun dimensions(file: File): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        return if (options.outWidth > 0 && options.outHeight > 0) {
            options.outWidth to options.outHeight
        } else {
            null
        }
    }

    /** Power-of-two downsample that keeps at least [targetWidth] pixels of detail. */
    fun sampleFor(width: Int, targetWidth: Int): Int {
        if (width <= 0 || targetWidth <= 0) return 1
        var sample = 1
        while (width / (sample * 2) >= targetWidth) sample *= 2
        return sample
    }

    fun decode(file: File, tile: Tile, sampleSize: Int): Bitmap? {
        if (tile.height <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize.coerceAtLeast(1)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        // Fast path for short single-tile images (avoids BitmapRegionDecoder setup completely)
        if (tile.index == 0 && tile.top == 0 && tile.height < MAX_TILE_HEIGHT) {
            val fast = runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }.getOrNull()
            if (fast != null) return fast
        }

        val entry = acquireDecoder(file) ?: return null
        return try {
            synchronized(entry.lock) {
                val dec = entry.decoder
                if (dec.isRecycled) return null
                val top = tile.top.coerceIn(0, maxOf(0, dec.height - 1))
                val bottom = (top + tile.height).coerceAtMost(dec.height)
                if (bottom <= top) null else dec.decodeRegion(Rect(0, top, dec.width, bottom), options)
            }
        } catch (_: RuntimeException) {
            // Truncated or corrupt file: let the reader fall back to a page placeholder.
            null
        } finally {
            synchronized(entry.lock) {
                entry.active = (entry.active - 1).coerceAtLeast(0)
                entry.recycleIfSafe()
            }
        }
    }
}

/**
 * RAM-scaled in-memory LRU of decoded tiles (up to 96 MB or 1/6th of app heap).
 * Tiles are intentionally not recycled on eviction so the render thread never sees a recycled bitmap.
 */
object TileCache {
    private val maxBytes: Int = run {
        val heapShare = (Runtime.getRuntime().maxMemory() / 6L).toInt()
        heapShare.coerceIn(48 * 1024 * 1024, 96 * 1024 * 1024)
    }

    private val cache = object : LruCache<String, Bitmap>(maxBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    fun clear() {
        cache.evictAll()
        Tiles.clearDecoders()
    }
}
