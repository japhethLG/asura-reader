package app.asura.reader.data.reader

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import java.io.File

/** A horizontal slice of one page, at the page's native pixel scale. */
data class Tile(val index: Int, val top: Int, val height: Int)

/**
 * Asura serves whole chapters as single webtoon strips (typically 900x16000). Drawing one
 * of those as a single bitmap asks the GPU for a texture taller than most devices allow,
 * which renders as nothing, and costs ~57 MB of ARGB. Instead each page is cut into
 * screen-sized slices with [BitmapRegionDecoder] and the slices are stacked by the reader.
 */
object Tiles {

    /** Comfortably under the 4096 texture limit of older GPUs. */
    const val MAX_TILE_HEIGHT = 2048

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

        val decoder = try {
            BitmapRegionDecoder.newInstance(file.absolutePath, false)
        } catch (error: Exception) {
            null
        } ?: return null

        return try {
            val top = tile.top.coerceIn(0, maxOf(0, decoder.height - 1))
            val bottom = (top + tile.height).coerceAtMost(decoder.height)
            if (bottom <= top) null else decoder.decodeRegion(Rect(0, top, decoder.width, bottom), options)
        } catch (error: RuntimeException) {
            // Truncated or corrupt file: let the reader fall back to a page placeholder.
            null
        } finally {
            decoder.recycle()
        }
    }
}

/**
 * Small in-memory LRU of decoded tiles. Tiles are intentionally not recycled on eviction:
 * a tile can still be on screen when its entry is pushed out, and the GC is a better judge
 * than a recycle() that crashes the render thread.
 */
object TileCache {
    private const val MAX_BYTES = 48 * 1024 * 1024

    private val cache = object : android.util.LruCache<String, Bitmap>(MAX_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        cache.put(key, bitmap)
    }

    fun clear() = cache.evictAll()
}
