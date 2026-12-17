package app.asura.reader.data.remote

import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.SeriesRow
import app.asura.reader.data.work.DailyTokenPolicy
import app.asura.reader.data.work.DailyTokenTrigger
import app.asura.reader.data.work.DynamicUpdatePlanner
import app.asura.reader.ui.common.CommentRichText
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
            <astro-island component-url="/_astro/LatestUpdates.abc.js" props="{&quot;chapters&quot;:[1,[[0,{&quot;id&quot;:[0,1],&quot;number&quot;:[0,12],&quot;comic_name&quot;:[0,&quot;Alpha&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/alpha-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/a.webp&quot;],&quot;comic_rating&quot;:[0,9.2],&quot;type&quot;:[0,&quot;manhwa&quot;],&quot;is_pinned&quot;:[0,true],&quot;is_premium&quot;:[0,true],&quot;time_ago&quot;:[0,&quot;1h ago&quot;]}],[0,{&quot;id&quot;:[0,2],&quot;number&quot;:[0,11],&quot;comic_name&quot;:[0,&quot;Alpha&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/alpha-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/a.webp&quot;],&quot;type&quot;:[0,&quot;manhwa&quot;],&quot;is_premium&quot;:[0,false],&quot;time_ago&quot;:[0,&quot;2d ago&quot;]}],[0,{&quot;id&quot;:[0,3],&quot;number&quot;:[0,10],&quot;comic_name&quot;:[0,&quot;Alpha&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/alpha-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/a.webp&quot;]}],[0,{&quot;id&quot;:[0,4],&quot;number&quot;:[0,9],&quot;comic_name&quot;:[0,&quot;Alpha&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/alpha-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/a.webp&quot;]}],[0,{&quot;id&quot;:[0,5],&quot;number&quot;:[0,20],&quot;comic_name&quot;:[0,&quot;Trend Comic&quot;],&quot;comic_public_url&quot;:[0,&quot;/comics/trend-comic-a2cee785&quot;],&quot;comic_cover&quot;:[0,&quot;https://cdn/t1.webp&quot;]}]]]}"></astro-island>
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

        assertEquals(2, feed.latestUpdates.size)
        val alpha = feed.latestUpdates[0]
        assertEquals("alpha-a2cee785", alpha.slug)
        assertEquals(9.2, alpha.rating, 0.001)
        assertTrue(alpha.isPinned)
        assertEquals(3, alpha.chapters.size) // capped to top 3 per card
        assertEquals(12.0, alpha.chapters[0].number, 0.0)
        assertTrue(alpha.chapters[0].isPremium)
        assertFalse(alpha.chapters[1].isPremium)
        // Cross-referenced rating from TrendingSection when LatestUpdates omits comic_rating
        assertEquals(9.7, feed.latestUpdates[1].rating, 0.001)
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

    @Test
    fun parsesCommentsAndNestedReplies() {
        val json = """
            {
              "data": [
                {
                  "id": 100,
                  "content": "Peak chapter!",
                  "created_at": "2026-12-15T10:00:00Z",
                  "is_edited": true,
                  "is_pinned": true,
                  "upvotes": 42,
                  "downvotes": 2,
                  "user_vote": 1,
                  "reply_count": 3,
                  "user": {"id": 7, "username": "ReaderOne", "profile_picture_url": "https://cdn/u7.webp", "role": "user", "is_premium": true},
                  "replies": [
                    {
                      "id": 101,
                      "content": "Agreed!",
                      "created_at": "2026-12-15T10:05:00Z",
                      "is_edited": false,
                      "is_pinned": false,
                      "upvotes": 5,
                      "downvotes": 0,
                      "user_vote": null,
                      "reply_count": 0,
                      "user": {"id": 8, "username": "ReaderTwo", "profile_picture_url": "", "role": "user", "is_premium": false}
                    }
                  ]
                }
              ],
              "meta": {"total": 25, "has_more": true}
            }
        """.trimIndent()

        val page = AsuraClient.parseCommentsPage(json)
        assertEquals(25, page.total)
        assertTrue(page.hasMore)
        assertEquals(1, page.items.size)
        val top = page.items[0]
        assertEquals(100L, top.id)
        assertEquals("Peak chapter!", top.content)
        assertTrue(top.isEdited)
        assertTrue(top.isPinned)
        assertEquals(1, top.userVote)
        assertEquals(42, top.upvotes)
        assertEquals(3, top.replyCount)
        assertEquals("ReaderOne", top.user.username)
        assertTrue(top.user.isPremium)
        assertEquals(1, top.replies.size)
        assertEquals("Agreed!", top.replies[0].content)
        assertNull(top.replies[0].userVote)
    }

    @Test
    fun dynamicUpdatePlannerSelectsCandidatesAndAdaptsCadence() {
        val now = Instant.parse("2026-12-16T12:00:00Z")
        val freshTime = now.minusSeconds(600).toEpochMilli()
        val staleTime = now.minusSeconds(30 * 3600).toEpochMilli()

        val unchanged = SeriesRow(1L, "unchanged", "Unchanged", "", "", "ongoing", "manhwa", "", "", emptyList(), 9.0, 10, true, 0L, freshTime)
        val updated = SeriesRow(2L, "updated", "Updated", "", "", "ongoing", "manhwa", "", "", emptyList(), 9.0, 10, true, 0L, freshTime)
        val unlocked = SeriesRow(3L, "unlocked", "Unlocked", "", "", "ongoing", "manhwa", "", "", emptyList(), 9.0, 10, true, 0L, freshTime)
        val stale = SeriesRow(4L, "stale", "Stale", "", "", "completed", "manhwa", "", "", emptyList(), 9.0, 10, true, 0L, staleTime)

        val chapters = mapOf(
            1L to listOf(
                ChapterRow(1L, 10.0, 10L, null, "2026-12-14T12:00:00Z", 10, false, 0, 0, null, null, null),
                ChapterRow(1L, 9.0, 9L, null, "2026-12-07T12:00:00Z", 10, false, 0, 0, null, null, null),
            ),
            2L to listOf(
                ChapterRow(2L, 10.0, 20L, null, "2026-12-09T12:00:00Z", 10, false, 0, 0, null, null, null),
                ChapterRow(2L, 9.0, 19L, null, "2026-12-02T12:00:00Z", 10, false, 0, 0, null, null, null),
            ),
            3L to listOf(
                ChapterRow(3L, 11.0, 31L, null, "2026-12-15T12:00:00Z", 10, true, 0, 0, null, null, null, earlyAccessUntil = "2026-12-16T11:00:00Z"),
                ChapterRow(3L, 12.0, 32L, null, "2026-12-16T10:00:00Z", 10, true, 0, 0, null, null, null, earlyAccessUntil = "2026-12-16T16:00:00Z"),
            ),
        )
        val feed = listOf(
            SeriesSummary(1L, "unchanged", "Unchanged", "", "ongoing", "manhwa", 10, 9.0, lastChapterAt = "2026-12-14T12:00:00Z"),
            SeriesSummary(2L, "updated", "Updated", "", "ongoing", "manhwa", 11, 9.0, lastChapterAt = "2026-12-16T11:55:00Z"),
        )

        val selectedIds = DynamicUpdatePlanner.selectCandidates(
            followed = listOf(unchanged, updated, unlocked, stale),
            chaptersBySeries = chapters,
            latestFeed = feed,
            now = now,
        ).map { it.id }

        // Unchanged is skipped; updated (count/time), unlocked (expired early-access), stale (>24h) are selected!
        assertEquals(listOf(2L, 3L, 4L), selectedIds)

        // Earliest future unlock is chapter 12 at 16:00Z (past 11:00Z is ignored)
        assertEquals(
            Instant.parse("2026-12-16T16:00:00Z"),
            DynamicUpdatePlanner.nextUnlockInstant(chapters, now),
        )

        // Series 2 is on a 7-day cadence (Dec 2 -> Dec 9 -> due Dec 16 12:00Z = due right now -> 30m!)
        assertEquals(30, DynamicUpdatePlanner.recommendedIntervalMinutes(listOf(updated), chapters, now))
        // Series 1 was released Dec 14 on a 7-day cadence (next due Dec 21 -> not due yet -> 90m)
        assertEquals(90, DynamicUpdatePlanner.recommendedIntervalMinutes(listOf(unchanged), chapters, now))
        // Completed-only library -> 360m (6h)
        assertEquals(360, DynamicUpdatePlanner.recommendedIntervalMinutes(listOf(stale), emptyMap(), now))
    }

    @Test
    fun parsesPublicProfileHistoryAndConversations() {
        val profileJson = """
            {
              "data": {
                "id": 68336,
                "username": "M_E_D",
                "profile_picture_url": "https://cdn.asurascans.com/p.webp",
                "banner_url": "https://cdn.asurascans.com/b.jpg",
                "description": "Peak reader",
                "role": "admin",
                "has_premium": true,
                "chapters_read": 10281,
                "karma": 27581,
                "season_karma": 10494,
                "comment_count": 17,
                "total_bookmarks": 42,
                "created_at": "2024-07-22T15:22:22Z",
                "achievements": ["chapters_10k", "veteran"],
                "comments_visibility": "everyone",
                "bookmarks_visibility": "friends_guild",
                "activity_visibility": "only_me",
                "can_see_comments": true,
                "guild": {"name": "Asura Guild", "color": "#E5E7EB"}
              }
            }
        """.trimIndent()
        val profile = AsuraClient.parsePublicProfile(profileJson)
        assertEquals("M_E_D", profile.username)
        assertEquals(10281, profile.chaptersRead)
        assertEquals("Asura Guild", profile.guildName)
        assertEquals(listOf("chapters_10k", "veteran"), profile.achievements)
        assertEquals("friends_guild", profile.bookmarksVisibility)

        val historyJson = """
            {
              "data": [
                {
                  "id": 901,
                  "series_id": 55,
                  "series_slug": "myst-might-mayhem",
                  "series_title": "Myst, Might, Mayhem",
                  "series_cover": "https://cdn.asurascans.com/c.webp",
                  "chapter_number": 128,
                  "updated_at": "2026-12-16T04:00:00Z"
                }
              ]
            }
        """.trimIndent()
        val history = AsuraClient.parseHistoryEntries(historyJson)
        assertEquals(1, history.size)
        assertEquals("myst-might-mayhem", history[0].slug)
        assertEquals(128.0, history[0].chapterNumber, 0.001)

        val convosJson = """
            {
              "conversations": [
                {
                  "id": 77,
                  "other": {"username": "iconiq", "profile_picture_url": "https://cdn.asurascans.com/a.webp"},
                  "last_message": "Did you read ch 128?",
                  "unread": 2
                }
              ]
            }
        """.trimIndent()
        val convos = AsuraClient.parseConversations(convosJson)
        assertEquals(1, convos.size)
        assertEquals("iconiq", convos[0].otherUsername)
        assertEquals(2, convos[0].unread)
    }

    @Test
    fun parsesDailyTokenEndpointsAndEnforcesUtcDayPolicy() {
        assertEquals(3 to 14, AsuraClient.parseTokenBalance("""{"data":{"balance":3,"total_earned":14}}"""))
        assertTrue(AsuraClient.parseDailyTokenClaimStatus("""{"data":{"claimed_today":true}}"""))
        assertFalse(AsuraClient.parseDailyTokenClaimStatus("""{"data":{"claimed_today":false}}"""))

        val (claimed, newBalance) = AsuraClient.parseDailyTokenClaimResult(
            """{"data":{"claimed":true,"new_balance":4}}""",
        )
        assertTrue(claimed)
        assertEquals(4, newBalance)

        val today = DailyTokenPolicy.utcDayKey(Instant.parse("2026-12-16T05:00:00Z"))
        val tomorrow = DailyTokenPolicy.utcDayKey(Instant.parse("2026-12-17T00:01:00Z"))
        assertEquals("2026-12-16", today)
        assertEquals("2026-12-17", tomorrow)

        // Signed out -> never claim
        assertFalse(DailyTokenPolicy.shouldAttemptClaim(signedIn = false, autoClaimEnabled = true, lastClaimUtcDay = "", todayUtcDay = today))
        // Default onlyOnRead=true -> skips APP_RESUME & BACKGROUND, runs on CHAPTER_READ
        assertFalse(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, onlyOnRead = true, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.APP_RESUME))
        assertFalse(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, onlyOnRead = true, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.BACKGROUND))
        assertTrue(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, onlyOnRead = true, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.CHAPTER_READ))
        // Disabled -> skip unless manual
        assertFalse(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = false, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.CHAPTER_READ))
        assertTrue(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = false, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.MANUAL))
        // token_features_disabled no longer blocks: the claim endpoint still accepts claims
        assertTrue(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, onlyOnRead = false, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.BACKGROUND))
        assertTrue(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, onlyOnRead = false, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.APP_RESUME))
        assertTrue(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, onlyOnRead = true, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.CHAPTER_READ))
        // Failed auto attempts share a 30 min cooldown; manual taps ignore it
        val now = Instant.parse("2026-12-16T05:00:00Z").toEpochMilli()
        assertFalse(
            DailyTokenPolicy.shouldAttemptClaim(
                signedIn = true,
                autoClaimEnabled = true,
                onlyOnRead = true,
                lastClaimUtcDay = "",
                lastAttemptAt = now - 5 * 60 * 1000L,
                todayUtcDay = today,
                trigger = DailyTokenTrigger.CHAPTER_READ,
                nowMillis = now,
            ),
        )
        assertTrue(
            DailyTokenPolicy.shouldAttemptClaim(
                signedIn = true,
                autoClaimEnabled = true,
                onlyOnRead = true,
                lastClaimUtcDay = "",
                lastAttemptAt = now - DailyTokenPolicy.AUTO_RETRY_COOLDOWN_MS,
                todayUtcDay = today,
                trigger = DailyTokenTrigger.CHAPTER_READ,
                nowMillis = now,
            ),
        )
        assertTrue(
            DailyTokenPolicy.shouldAttemptClaim(
                signedIn = true,
                autoClaimEnabled = true,
                onlyOnRead = true,
                lastClaimUtcDay = "",
                lastAttemptAt = now,
                todayUtcDay = today,
                trigger = DailyTokenTrigger.MANUAL,
                nowMillis = now,
            ),
        )
        // Premium or unverified email -> skip automatic claims
        assertFalse(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, hasPremium = true, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.CHAPTER_READ))
        assertFalse(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, emailVerified = false, lastClaimUtcDay = "", todayUtcDay = today, trigger = DailyTokenTrigger.CHAPTER_READ))
        // Already claimed today -> skip unless manual; next UTC day -> eligible again
        assertFalse(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, lastClaimUtcDay = today, todayUtcDay = today, trigger = DailyTokenTrigger.CHAPTER_READ))
        assertTrue(DailyTokenPolicy.shouldAttemptClaim(signedIn = true, autoClaimEnabled = true, lastClaimUtcDay = today, todayUtcDay = tomorrow, trigger = DailyTokenTrigger.CHAPTER_READ))
        assertTrue(DailyTokenPolicy.isDisabledError("Token features are unavailable for this account"))

        // Parses token_features_disabled and email_verified_at from /api/auth/refresh
        val disabledSession = AsuraClient.parseAuthRefresh(
            """{"data":{"access_token":"tok","refresh_token":"ref","user":{"id":9,"username":"reader","email":"r@e.com","role":"user","token_features_disabled":true,"email_verified_at":null}}}""",
        )
        assertTrue(disabledSession.tokenFeaturesDisabled)
        assertFalse(disabledSession.emailVerified)
    }

    @Test
    fun parsesCommentMediaUrlsAndGifSearchResults() {
        val commentsJson = """
            {
              "data": [
                {
                  "id": 14827459,
                  "content": "Peak chapter!",
                  "gif_url": "https://cdn.asurascans.com/asura-images/comments/2129304-e8e8b0.webp",
                  "image_url": "https://cdn.asurascans.com/asura-images/comments/extra.png",
                  "media_urls": ["https://cdn.asurascans.com/asura-images/comments/2129304-e8e8b0.webp"],
                  "upvotes": 12,
                  "downvotes": 0,
                  "reply_count": 0,
                  "user": {"id": 1, "username": "Reader", "role": "user"}
                }
              ],
              "meta": {"total": 1, "has_more": false}
            }
        """.trimIndent()
        val page = AsuraClient.parseCommentsPage(commentsJson)
        assertEquals(1, page.items.size)
        // Deduplicates gif_url already present in media_urls while keeping image_url
        assertEquals(
            listOf(
                "https://cdn.asurascans.com/asura-images/comments/2129304-e8e8b0.webp",
                "https://cdn.asurascans.com/asura-images/comments/extra.png",
            ),
            page.items[0].mediaUrls,
        )

        val gifsJson = """
            {
              "data": {
                "results": [
                  {
                    "id": 12925,
                    "url": "https://cdn.asurascans.com/asura-images/gifs/abf7aa.webp",
                    "thumbnail_url": "https://cdn.asurascans.com/asura-images/gifs/abf7aa.webp",
                    "title": "Yo Satoru"
                  }
                ]
              }
            }
        """.trimIndent()
        val gifs = AsuraClient.parseGifList(gifsJson)
        assertEquals(1, gifs.size)
        assertEquals("Yo Satoru", gifs[0].title)
        assertEquals("https://cdn.asurascans.com/asura-images/gifs/abf7aa.webp", gifs[0].url)
    }

    @Test
    fun parsesRichCommentFormattingMentionsAndSpoilers() {
        val segs = CommentRichText.parse("Hey @M_E_D **peak** *chapter* ~~old~~ ||secret ending||!")
        assertEquals(
            listOf(
                CommentRichText.Segment.Plain("Hey "),
                CommentRichText.Segment.Mention("M_E_D"),
                CommentRichText.Segment.Plain(" "),
                CommentRichText.Segment.Bold("peak"),
                CommentRichText.Segment.Plain(" "),
                CommentRichText.Segment.Italic("chapter"),
                CommentRichText.Segment.Plain(" "),
                CommentRichText.Segment.Strike("old"),
                CommentRichText.Segment.Plain(" "),
                CommentRichText.Segment.Spoiler("secret ending"),
                CommentRichText.Segment.Plain("!"),
            ),
            segs,
        )
    }

    @Test
    fun parsesChapterAccessJsonAndTokenSpendResponses() {
        val unlockedJson = """
            {
              "data": {
                "is_locked": false,
                "chapter": {
                  "id": 98765,
                  "number": 123,
                  "title": "The Awakening",
                  "pages": [
                    {"url": "https://cdn.asurascans.com/p1.webp", "width": 800, "height": 1800},
                    {"url": "https://cdn.asurascans.com/p2.webp", "width": 800, "height": 1600}
                  ]
                }
              }
            }
        """.trimIndent()
        val unlocked = AsuraClient.parseChapterAccessJson(unlockedJson, fallbackNumber = 123.0)
        assertFalse(unlocked.locked)
        assertEquals(98765L, unlocked.id)
        assertEquals(123.0, unlocked.number, 0.001)
        assertEquals("The Awakening", unlocked.chapterTitle)
        assertEquals(2, unlocked.pages.size)
        assertEquals("https://cdn.asurascans.com/p1.webp", unlocked.pages[0].url)

        val lockedJson = """
            {
              "data": {
                "is_locked": true,
                "unlock_time": "2026-12-17T06:00:00Z",
                "chapter": {"id": 98766, "number": 124, "pages": []}
              }
            }
        """.trimIndent()
        val locked = AsuraClient.parseChapterAccessJson(lockedJson, fallbackNumber = 124.0)
        assertTrue(locked.locked)
        assertEquals(98766L, locked.id)
        assertEquals("2026-12-17T06:00:00Z", locked.unlockTime)
        assertTrue(locked.pages.isEmpty())

        assertEquals(7, AsuraClient.parseTokenSpendResult("""{"data":{"new_balance":7}}"""))
        assertNull(AsuraClient.parseTokenSpendResult("""{"success":true}"""))
        val err = runCatching {
            AsuraClient.parseTokenSpendResult("""{"error":"Insufficient tokens"}""")
        }.exceptionOrNull()
        assertEquals("Insufficient tokens", err?.message)
    }

    @Test
    fun detectsExpiredAndSoonExpiringJwtTokens() {
        fun makeJwt(expSec: Long): String {
            val header = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
            val payload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("""{"sub":42,"exp":$expSec}""".toByteArray())
            return "$header.$payload.sig"
        }

        val nowMs = 1_800_000_000_000L // 1_800_000_000 sec
        val nowSec = nowMs / 1_000L

        // 10 minutes remaining -> fresh (not expiring soon)
        assertFalse(AsuraClient.isJwtExpiringSoon(makeJwt(nowSec + 600), nowMs = nowMs))
        // 60 seconds remaining (within 120s buffer) -> expiring soon -> proactively refresh!
        assertTrue(AsuraClient.isJwtExpiringSoon(makeJwt(nowSec + 60), nowMs = nowMs))
        // Already expired 5 minutes ago -> expired!
        assertTrue(AsuraClient.isJwtExpiringSoon(makeJwt(nowSec - 300), nowMs = nowMs))
        // Null / malformed tokens don't crash
        assertFalse(AsuraClient.isJwtExpiringSoon(null, nowMs = nowMs))
        assertFalse(AsuraClient.isJwtExpiringSoon("not-a-jwt", nowMs = nowMs))
    }
}
