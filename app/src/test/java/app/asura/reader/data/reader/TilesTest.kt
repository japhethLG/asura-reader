package app.asura.reader.data.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TilesTest {

    @Test
    fun `split covers the whole page without gaps`() {
        val tiles = Tiles.split(16_043)

        assertEquals(0, tiles.first().top)
        assertEquals(16_043, tiles.sumOf { it.height })

        tiles.zipWithNext().forEach { (a, b) ->
            assertEquals(a.top + a.height, b.top)
        }
        assertTrue(tiles.all { it.height <= Tiles.MAX_TILE_HEIGHT })
        assertEquals(tiles.indices.toList(), tiles.map { it.index })
    }

    @Test
    fun `split keeps a short page in a single tile`() {
        val tiles = Tiles.split(1024)

        assertEquals(1, tiles.size)
        assertEquals(1024, tiles.single().height)
    }

    @Test
    fun `split handles exact multiples of the tile height`() {
        val tiles = Tiles.split(Tiles.MAX_TILE_HEIGHT * 2)

        assertEquals(2, tiles.size)
        assertEquals(Tiles.MAX_TILE_HEIGHT, tiles.last().height)
    }

    @Test
    fun `split never returns an empty list`() {
        assertEquals(1, Tiles.split(0).size)
    }

    @Test
    fun `sample keeps pages that are narrower than the screen at full resolution`() {
        assertEquals(1, Tiles.sampleFor(width = 900, targetWidth = 1080))
        assertEquals(1, Tiles.sampleFor(width = 1800, targetWidth = 1080))
    }

    @Test
    fun `sample halves only while half the width still covers the screen`() {
        // 2400 / 2 = 1200 >= 1080, so one step; 1200 / 2 = 600 < 1080, so stop.
        assertEquals(2, Tiles.sampleFor(width = 2400, targetWidth = 1080))
        assertEquals(4, Tiles.sampleFor(width = 4800, targetWidth = 1080))
    }
}
