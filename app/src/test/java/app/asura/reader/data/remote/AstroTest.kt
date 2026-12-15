package app.asura.reader.data.remote

import app.asura.reader.data.remote.Astro.array
import app.asura.reader.data.remote.Astro.bool
import app.asura.reader.data.remote.Astro.number
import app.asura.reader.data.remote.Astro.string
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AstroTest {

    private val html = """
        <astro-island uid="Z1" component-url="/_astro/DescriptionModal.astro_2f3a.js" props="{&quot;title&quot;:[0,&quot;Solo Leveling&quot;],&quot;seriesId&quot;:[0,12103],&quot;genres&quot;:[1,[[0,{&quot;name&quot;:[0,&quot;Action&quot;]}],[0,{&quot;name&quot;:[0,&quot;Fantasy&quot;]}]]],&quot;description&quot;:[0],&quot;rating&quot;:[0,9.1]}"></astro-island>
    """.trimIndent()

    @Test
    fun extractsAndDecodesIslandProps() {
        val props = Astro.props(html, "DescriptionModal")!!
        assertEquals("Solo Leveling", props.string("title"))
        assertEquals(12103L, props.number("seriesId").toLong())
        assertEquals(9.1, props.number("rating"), 0.0001)
        assertEquals("", props.string("description"))
    }

    @Test
    fun decodesNestedListsOfObjects() {
        val props = Astro.props(html, "DescriptionModal")!!
        val genres = props.array("genres")!!
        assertEquals(2, genres.size)
        assertEquals("Action", (genres[0] as JsonObject).string("name"))
        assertEquals("Fantasy", (genres[1] as JsonObject).string("name"))
    }

    @Test
    fun decodesChapterListShape() {
        val raw = """
            {"chapters":[1,[[0,{"id":[0,77],"number":[0,12.5],"title":[0,""],"is_premium":[0,true],"page_count":[0,34]}]]],"seriesSlug":[0,"solo-leveling"],"totalChapters":[0,201]}
        """.trimIndent()

        val props = Astro.decode(Json.parseToJsonElement(raw) as JsonObject)
        val chapter = props.array("chapters")!![0] as JsonObject
        assertEquals(77L, chapter.number("id").toLong())
        assertEquals(12.5, chapter.number("number"), 0.0)
        assertEquals(34, chapter.number("page_count").toInt())
        assertTrue(chapter.bool("is_premium"))
        assertEquals("solo-leveling", props.string("seriesSlug"))
        assertEquals(201, props.number("totalChapters").toInt())
    }

    @Test
    fun missingComponentReturnsNull() {
        assertNull(Astro.props(html, "ChapterReader"))
    }

    @Test
    fun unescapesEntities() {
        assertEquals(
            "a & b < c > d \"e\" 'f'",
            Astro.unescape("a &amp; b &lt; c &gt; d &quot;e&quot; &#39;f&#39;"),
        )
        assertEquals("ÿ", Astro.unescape("&#255;"))
        assertEquals("A", Astro.unescape("&#x41;"))
        assertEquals("left & alone", Astro.unescape("left & alone"))
    }

    @Test
    fun pageCodecRoundTrips() {
        val pages = listOf(
            PageRef("https://cdn.asurascans.com/a/1.webp?v=3", 900, 16000),
            PageRef("https://cdn.asurascans.com/a/2.webp", 0, 0),
        )
        assertEquals(pages, PageCodec.decode(PageCodec.encode(pages)))
        assertTrue(PageCodec.decode(null).isEmpty())
        assertTrue(PageCodec.decode("not json").isEmpty())
    }

    @Test
    fun chapterKeyDropsTrailingZero() {
        assertEquals("12", 12.0.chapterKey())
        assertEquals("12.5", 12.5.chapterKey())
        assertEquals("12.25", 12.25.chapterKey())
    }
}
