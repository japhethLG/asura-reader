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
        readPercent = readPercent,
    )

    @Test
    fun openedOrPartiallyReadChaptersAreNeverAutoDeleted() {
        val chapters = listOf(
            dlChapter(10.0, isRead = true, readPercent = 0),   // Just opened!
            dlChapter(11.0, isRead = true, readPercent = 45),  // Mid-read
            dlChapter(12.0, isRead = true, readPercent = 91),  // Almost done, still < 92%
            dlChapter(13.0, isRead = false, readPercent = 0),  // Unread
        )

        val victims = LibraryRepository.selectFinishedDownloadsToDelete(
            downloaded = chapters,
            keepLast = 0,
        )
        assertEquals(emptyList<Double>(), victims.map { it.number })
    }

    @Test
    fun finishedChaptersAreDeletedWhileRespectingKeepLastAndExcludedChapter() {
        val chapters = listOf(
            dlChapter(10.0, isRead = true, readPercent = 100), // Finished -> delete
            dlChapter(11.0, isRead = true, readPercent = 94),  // Finished -> delete
            dlChapter(12.0, isRead = true, readPercent = 95),  // Excluded (currently open) -> keep
            dlChapter(13.0, isRead = true, readPercent = 100), // In keepLast=1 -> keep
        )

        val victims = LibraryRepository.selectFinishedDownloadsToDelete(
            downloaded = chapters,
            keepLast = 1,
            excludeChapter = 12.0,
        )
        assertEquals(listOf(11.0, 10.0), victims.map { it.number })
    }
}
