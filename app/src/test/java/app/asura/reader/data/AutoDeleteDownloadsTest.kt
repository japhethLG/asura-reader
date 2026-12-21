package app.asura.reader.data

import app.asura.reader.data.local.ChapterRow
import app.asura.reader.data.local.ChapterState
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoDeleteDownloadsTest {

    private fun dlChapter(
        number: Double,
        isRead: Boolean,
        readPercent: Int,
        readAt: Long? = null,
    ) = ChapterRow(
        seriesId = 1L,
        number = number,
        chapterId = number.toLong(),
        title = "Chapter $number",
        publishedAt = null,
        pageCount = 20,
        isPremium = false,
        state = ChapterState.DOWNLOADED,
        progress = 20,
        localDir = "/tmp/ch/$number",
        pagesJson = null,
        downloadedAt = 1_000L,
        isRead = isRead,
        readAt = readAt,
        readPercent = readPercent,
    )

    @Test
    fun openedOrPartiallyReadChaptersAreNeverAutoDeleted() {
        val chapters = listOf(
            dlChapter(10.0, isRead = true, readPercent = 0, readAt = 100L),   // Just opened!
            dlChapter(11.0, isRead = true, readPercent = 45, readAt = 200L),  // Mid-read
            dlChapter(12.0, isRead = true, readPercent = 91, readAt = 300L),  // Almost done, still < 92%
            dlChapter(13.0, isRead = false, readPercent = 0),                 // Unread
        )

        val victims = LibraryRepository.selectFinishedDownloadsToDelete(
            downloaded = chapters,
            keepLast = 0,
        )
        assertEquals(emptyList<Double>(), victims.map { it.number })
    }

    @Test
    fun unreadFutureDownloadsDoNotConsumeTheReadBuffer() {
        // User downloaded Ch. 1..10 with keepLast=3, and just finished Ch. 1, 2, 3.
        // All 3 finished chapters must stay buffered; unread Ch. 4..10 must not steal the buffer.
        val after3 = (1..10).map { n ->
            dlChapter(
                number = n.toDouble(),
                isRead = n <= 3,
                readPercent = if (n <= 3) 100 else 0,
                readAt = if (n <= 3) n * 1_000L else null,
            )
        }
        assertEquals(
            emptyList<Double>(),
            LibraryRepository.selectFinishedDownloadsToDelete(after3, keepLast = 3).map { it.number },
        )

        // Once user finishes Ch. 4, the 3-chapter buffer keeps [4, 3, 2] and deletes only Ch. 1.
        val after4 = (1..10).map { n ->
            dlChapter(
                number = n.toDouble(),
                isRead = n <= 4,
                readPercent = if (n <= 4) 100 else 0,
                readAt = if (n <= 4) n * 1_000L else null,
            )
        }
        assertEquals(
            listOf(1.0),
            LibraryRepository.selectFinishedDownloadsToDelete(after4, keepLast = 3).map { it.number },
        )
    }

    @Test
    fun finishedChaptersAreDeletedWhileRespectingKeepLastRecencyAndExcludedChapter() {
        val chapters = listOf(
            dlChapter(10.0, isRead = true, readPercent = 100, readAt = 100L), // Oldest finished -> delete
            dlChapter(11.0, isRead = true, readPercent = 94, readAt = 200L),  // Older finished -> delete
            dlChapter(12.0, isRead = true, readPercent = 95, readAt = 300L),  // Excluded (currently open) -> keep
            dlChapter(13.0, isRead = true, readPercent = 100, readAt = 400L), // Most recent finished (keepLast=1) -> keep
        )

        val victims = LibraryRepository.selectFinishedDownloadsToDelete(
            downloaded = chapters,
            keepLast = 1,
            excludeChapter = 12.0,
        )
        assertEquals(listOf(11.0, 10.0), victims.map { it.number })
    }
}
