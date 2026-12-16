package app.asura.reader.data.remote

import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.work.NewChapterDetector
import app.asura.reader.ui.reader.ChapterNeighbors
import app.asura.reader.util.formatCompactCount
import app.asura.reader.util.formatCountdown
import app.asura.reader.util.formatRelativeTime
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeAndReaderFeaturesTest {

    @Test
    fun parsesHomeIslandsAndGroupsLatestUpdates() {
        val html = """
            <astro-island component-url="/_astro/HeroCarouselEmbla.abc.js" props="{&quot;items&quot;:[1,[[0,{&quot;id&quot;:[0,10],&quot;slug&quot;:[0,&quot;hero-one&quot;],&quot;public_url&quot;:[0,&quot;/comics/hero-one-a2cee785&quot;],&quot;title&quot;:[0,&quot;Hero One&quot;],&quot;cover_url&quot;:[0,&quot;https://cdn/h1.webp&quot;],&quot;status&quot;:[0,&quot;ongoing&quot;],&quot;type&quot;:[0,&quot;manhwa&quot;],&quot;rating&quot;:[0,9.4]}]]]}"></astro-island>
            <astro-island component-url="/_astro/TrendingSection.abc.js" props="{&quot;title&quot;:[0,&quot;Trending Comics&quot;],&quot;items&quot;:[1,[[0,{&quot;id&quot;:[0,20],&quot;slug&quot;:[0,&quot;trend-comic&quot;],&quot;public_url&quot;:[0,&quot;/comics/trend-comic-a2cee785&quot;],&quot;title&quot;:[0,&quot;Trend Comic&quot;],&quot;cover_url&quot;:[0,&quot;https://cdn/t1.webp&quot;],&quot;rating&quot;:[0,9.7]}]]]}"></astro-island>
            <astro-island component-url="/_astro/TrendingSection.abc.js" props="{&quot;title&quot;:[0,&quot;Trending Novels&quot;],&quot;novelBeta&quot;:[0,true],&quot;items&quot;:[1,[[0,{&quot;id&quot;:[0,99],&quot;title&quot;:[0,&quot;Should Ignore Novel&quot;]}]]]}"></astro-island>
            <astro-island component-url="/_astro/PopularSidebar.abc.js" props="{&quot;items&quot;:[1,[[0,{&quot;id&quot;:[0,30],&quot;slug&quot;:[0,&quot;pop-one&quot;],&quot;public_url&quot;:[0,&quot;/comics/pop-one-a2cee785&quot;],&quot;title&quot;:[0,&quot;Pop One&quot;],&quot;cover_url&quot;:[0,&quot;https://cdn/p1.webp&quot;],&quot;rating&quot;:[0,9.8]}]]],&quot;editorsPick&quot;:[0,{&quot;id&quot;:[0,40],&quot;slug&quot;:[0,&quot;pick&quot;],&quot;public_url&quot;:[0,&quot;/comics/pick-a2cee785&quot;],&quot;title&quot;:[0,&quot;Editor Pick&quot;],&quot;cover_url&quot;:[0,&quot;https://cdn/e1.webp&quot;]}]}"></astro-island>
            <astro-island component-url="/_astro/LatestUpdates.abc.js" props="{&quot;chapters&quot;:[1,[[0,{&quot;id&quot;:[0,1],&quot;number&quot;:[0,12],&quot;comic_name&quot;:[0,&quot;Alpha&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/alpha-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/a.webp&quot;],&quot;type&quot;:[0,&quot;manhwa&quot;],&quot;is_pinned&quot;:[0,true],&quot;is_premium&quot;:[0,true],&quot;time_ago&quot;:[0,&quot;1h ago&quot;]}],[0,{&quot;id&quot;:[0,2],&quot;number&quot;:[0,11],&quot;comic_name&quot;:[0,&quot;Alpha&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/alpha-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/a.webp&quot;],&quot;type&quot;:[0,&quot;manhwa&quot;],&quot;is_premium&quot;:[0,false],&quot;time_ago&quot;:[0,&quot;2d ago&quot;]}],[0,{&quot;id&quot;:[0,3],&quot;number&quot;:[0,10],&quot;comic_name&quot;:[0,&quot;Alpha&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/alpha-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/a.webp&quot;]}],[0,{&quot;id&quot;:[0,4],&quot;number&quot;:[0,9],&quot;comic_name&quot;:[0,&quot;Alpha&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/alpha-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/a.webp&quot;]}]]]}"></astro-island>
        """.trimIndent()

        val feed = AsuraClient.parseHomeHtml(html)

        assertEquals(1, feed.hero.size)
        assertEquals("hero-one-a2cee785", feed.hero[0].slug)
        assertEquals(1, feed.trending.size)
        assertEquals("Trend Comic", feed.trending[0].title)
        assertEquals(1, feed.popularWeekly.size)
        assertEquals("Pop One", feed.popularWeekly[0].title)
        assertNotNull(feed.editorsPick)
        assertEquals("Editor Pick", feed.editorsPick?.title)

        assertEquals(1, feed.latestUpdates.size)
        val alpha = feed.latestUpdates[0]
        assertEquals("alpha-a2cee785", alpha.slug)
        assertTrue(alpha.isPinned)
        assertEquals(3, alpha.chapters.size) // capped to top 3 per card
        assertEquals(12.0, alpha.chapters[0].number, 0.0)
        assertTrue(alpha.chapters[0].isPremium)
        assertFalse(alpha.chapters[1].isPremium)
    }

    @Test
    fun chapterNeighborsHandleDescendingListsAndDecimals() {
        val chapters = listOf(10.0, 9.0, 5.5, 5.0, 4.0, 1.0).map { n ->
            ChapterRow(
                seriesId = 1L,
                number = n,
                chapterId = n.toLong(),
                title = null,
                publishedAt = null,
                pageCount = 10,
                isPremium = false,
                state = 0,
                progress = 0,
                localDir = null,
                pagesJson = null,
                downloadedAt = null,
            )
        }

        // At chapter 5.0: previous must be 4.0 and next must be 5.5 (NOT 10.0!)
        assertEquals(4.0, ChapterNeighbors.previous(chapters, 5.0)?.number ?: -1.0, 0.0)
        assertEquals(5.5, ChapterNeighbors.next(chapters, 5.0)?.number ?: -1.0, 0.0)

        // Boundaries
        assertNull(ChapterNeighbors.previous(chapters, 1.0))
        assertEquals(4.0, ChapterNeighbors.next(chapters, 1.0)?.number ?: -1.0, 0.0)
        assertEquals(9.0, ChapterNeighbors.previous(chapters, 10.0)?.number ?: -1.0, 0.0)
        assertNull(ChapterNeighbors.next(chapters, 10.0))
    }

    @Test
    fun formatsRelativeTimesCountdownsAndCounts() {
        val now = Instant.parse("2026-12-16T08:00:00Z")
        assertEquals("Just now", formatRelativeTime("2026-12-16T07:59:30Z", now))
        assertEquals("15m ago", formatRelativeTime("2026-12-16T07:45:00Z", now))
        assertEquals("3h ago", formatRelativeTime("2026-12-16T05:00:00Z", now))
        assertEquals("2d ago", formatRelativeTime("2026-12-14T08:00:00Z", now))
        assertEquals("2mo ago", formatRelativeTime("2026-10-10T08:00:00Z", now))

        assertEquals("1d 2h", formatCountdown("2026-12-17T10:00:00Z", now))
        assertEquals("3h 30m", formatCountdown("2026-12-16T11:30:00Z", now))
        assertEquals("25m", formatCountdown("2026-12-16T08:25:00Z", now))
        assertNull(formatCountdown("2026-12-16T07:00:00Z", now))

        assertEquals("842", formatCompactCount(842))
        assertEquals("130.4K", formatCompactCount(130_420))
        assertEquals("1.2M", formatCompactCount(1_240_000))
    }

    @Test
    fun detectsNewAndNewlyUnlockedChapters() {
        val prev = listOf(
            ChapterRow(1L, 10.0, 10L, null, null, 10, isPremium = false, 0, 0, null, null, null),
            ChapterRow(1L, 11.0, 11L, null, null, 10, isPremium = true, 0, 0, null, null, null),
        )
        val latest = listOf(
            ChapterRef(10L, 10.0, null, null, 10, isPremium = false),
            ChapterRef(11L, 11.0, null, null, 10, isPremium = false), // unlocked!
            ChapterRef(12.toLong(), 12.0, null, null, 10, isPremium = false), // brand new free!
            ChapterRef(13L, 13.0, null, null, 10, isPremium = true), // still locked
        )

        val freeNew = NewChapterDetector.findNewlyAvailable(prev, latest, includePremium = false)
        assertEquals(listOf(11.0, 12.0), freeNew.map { it.number })

        val premNew = NewChapterDetector.findNewlyAvailable(prev, latest, includePremium = true)
        assertEquals(listOf(12.0, 13.0), premNew.map { it.number })

        // First fetch (empty previous) must not flood notifications
        assertTrue(NewChapterDetector.findNewlyAvailable(emptyList(), latest, includePremium = false).isEmpty())
    }

    @Test
    fun parsesAuthRefreshResponse() {
        val json = """
            {
              "data": {
                "access_token": "acc-123",
                "refresh_token": "ref-456",
                "user": {
                  "id": 42,
                  "username": "asura_fan",
                  "email": "fan@example.com",
                  "profile_picture_url": "https://cdn/avatar.webp",
                  "role": "premium",
                  "has_active_subscription": true
                }
              }
            }
        """.trimIndent()
        val session = AsuraClient.parseAuthRefresh(json)
        assertEquals("acc-123", session.accessToken)
        assertEquals("ref-456", session.refreshToken)
        assertEquals(42L, session.userId)
        assertEquals("asura_fan", session.username)
        assertEquals("fan@example.com", session.email)
        assertEquals("https://cdn/avatar.webp", session.avatarUrl)
        assertTrue(session.hasPremium)
    }
}
