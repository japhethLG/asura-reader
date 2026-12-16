package app.asura.reader

import app.asura.reader.data.local.ReadingStatus
import app.asura.reader.ui.AsuraUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class V12FeaturesTest {

    @Test
    fun parsesAsuraSeriesAndChapterUrls() {
        assertEquals(
            "surviving-the-apocalypse" to null,
            AsuraUrlParser.parse("https://asurascans.com/comics/surviving-the-apocalypse"),
        )
        assertEquals(
            "surviving-the-apocalypse" to 122.0,
            AsuraUrlParser.parse("https://asurascans.com/comics/surviving-the-apocalypse/chapter/122"),
        )
        assertEquals(
            "nano-machine-a2cee785" to 230.5,
            AsuraUrlParser.parse("https://www.asurascans.com/series/nano-machine-a2cee785/chapter/230.5?ref=share"),
        )
        assertNull(AsuraUrlParser.parse("https://asurascans.com/"))
        assertNull(AsuraUrlParser.parse("https://example.com/comics/foo"))
        assertNull(AsuraUrlParser.parse(null))
    }

    @Test
    fun readingStatusRoundTrips() {
        ReadingStatus.entries.forEach { st ->
            assertEquals(st, ReadingStatus.fromKey(st.key))
        }
        assertEquals(ReadingStatus.Reading, ReadingStatus.fromKey("unknown"))
        assertEquals(ReadingStatus.Reading, ReadingStatus.fromKey(null))
    }
}
