package app.asura.reader.data.update

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdatesTest {
    private val sha = "a".repeat(64)

    private fun info(
        code: Int = 20,
        sha256: String = sha,
        apk: String = "AsuraReader.apk",
        size: Long = 21_000_000,
    ) = """{"versionCode":$code,"versionName":"0.$code","size":$size,"sha256":"$sha256","apk":"$apk","notes":["Fix a thing"],"extra":1}"""

    @Test
    fun `parses the release workflow version json`() {
        val parsed = Updates.parse(info())
        assertNotNull(parsed)
        val r = parsed!!
        assertEquals(20, r.versionCode)
        assertEquals("0.20", r.versionName)
        assertEquals(21_000_000L, r.size)
        assertEquals(sha, r.sha256)
        assertEquals("AsuraReader.apk", r.apk)
        assertEquals(listOf("Fix a thing"), r.notes)
    }

    @Test
    fun `rejects malformed or unsafe release payloads`() {
        assertNull(Updates.parse(null))
        assertNull(Updates.parse(""))
        assertNull(Updates.parse("<html>Not Found</html>"))
        assertNull(Updates.parse(info(code = 0)))
        assertNull(Updates.parse(info(sha256 = "xyz")))
        assertNull(Updates.parse(info(sha256 = "A".repeat(64))))
        assertNull(Updates.parse(info(apk = "../evil.apk")))
        assertNull(Updates.parse(info(apk = "dir\\evil.apk")))
        assertNull(Updates.parse(info(size = 0)))
    }

    @Test
    fun `offers only a newer release that was not skipped`() {
        val r = Updates.parse(info(code = 20))
        assertTrue(Updates.shouldOffer(r, currentCode = 16, skippedCode = 0))
        assertFalse(Updates.shouldOffer(r, currentCode = 20, skippedCode = 0))
        assertFalse(Updates.shouldOffer(r, currentCode = 21, skippedCode = 0))
        assertFalse(Updates.shouldOffer(r, currentCode = 16, skippedCode = 20))
        assertTrue(Updates.shouldOffer(r, currentCode = 16, skippedCode = 18))
        assertFalse(Updates.shouldOffer(null, currentCode = 16, skippedCode = 0))
    }

    @Test
    fun `builds apk url pinned to the exact release tag`() {
        assertEquals(
            "https://github.com/japhethLG/asura-reader/releases/download/v0.20/AsuraReader.apk",
            Updates.apkUrl(Updates.parse(info(code = 20))!!),
        )
    }

    @Test
    fun `debounces foreground checks to once a minute`() {
        val s = 1000L
        assertTrue(Updates.dueForCheck(now = 600 * s, checkedAt = 0))
        assertFalse(Updates.dueForCheck(now = 600 * s, checkedAt = 590 * s))
        assertTrue(Updates.dueForCheck(now = 650 * s, checkedAt = 590 * s))
        assertTrue(Updates.dueForCheck(now = 100 * s, checkedAt = 590 * s)) // clock moved back
        assertTrue(Updates.dueForCheck(now = 600 * s, checkedAt = 599 * s, gapMs = 0)) // background check
    }

    @Test
    fun `notifies at most once per release`() {
        val r = Updates.parse(info(code = 20))!!
        assertTrue(Updates.shouldNotify(r, notifiedCode = 0))
        assertTrue(Updates.shouldNotify(r, notifiedCode = 19))
        assertFalse(Updates.shouldNotify(r, notifiedCode = 20))
    }

    @Test
    fun `computes sha256 of a file`() {
        val f = File.createTempFile("update", ".apk").apply {
            writeText("abc")
            deleteOnExit()
        }
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Updates.sha256Hex(f),
        )
    }

    @Test
    fun `encode round-trips ReleaseInfo and cachedApk verifies size and sha256`() {
        val cacheDir = kotlin.io.path.createTempDirectory("updates-cache").toFile()
        try {
            val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
            val apk = File(updatesDir, "AsuraReader-25.apk").apply { writeText("abc") }
            val release = ReleaseInfo(
                versionCode = 25,
                versionName = "0.25",
                size = 3L,
                sha256 = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                apk = "AsuraReader.apk",
                notes = listOf("Background OTA download"),
            )

            assertEquals(release, Updates.parse(Updates.encode(release)))
            assertEquals(apk, Updates.cachedApk(cacheDir, release))

            // Tampering invalidates the cache
            apk.writeText("xyz")
            assertNull(Updates.cachedApk(cacheDir, release))
        } finally {
            cacheDir.deleteRecursively()
        }
    }
}
