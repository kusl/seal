package com.github.kusl.seal.ytdlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpOutputTest {

    @Test
    fun `parses a normal progress line`() {
        val p = YtDlpOutput.parseProgress("[download]  42.3% of   45.67MiB at    1.23MiB/s ETA 00:34")!!
        assertEquals(42.3f, p.percent!!, 0.001f)
        assertEquals("45.67MiB", p.total)
        assertEquals("1.23MiB/s", p.speed)
        assertEquals("00:34", p.eta)
    }

    @Test
    fun `parses estimated sizes and fragment counters`() {
        val p = YtDlpOutput.parseProgress("[download]   7.0% of ~  1.20GiB at  3.50MiB/s ETA 05:12 (frag 3/120)")!!
        assertEquals("1.20GiB", p.total)
        assertEquals("3.50MiB/s", p.speed)
        assertEquals("05:12", p.eta)
    }

    @Test
    fun `unknown speed and eta are left empty`() {
        val p = YtDlpOutput.parseProgress("[download]   0.0% of   10.00MiB at  Unknown B/s ETA Unknown")!!
        assertEquals(0f, p.percent!!, 0f)
        assertNull(p.speed)
        assertNull(p.eta)
    }

    @Test
    fun `other lines are not progress`() {
        assertNull(YtDlpOutput.parseProgress("[youtube] abc: Downloading webpage"))
        assertNull(YtDlpOutput.parseProgress("[download] Destination: /x/a.mp4"))
    }

    @Test
    fun `finds announced destinations`() {
        assertEquals("/out/My video.f137.mp4", YtDlpOutput.parseDestination("[download] Destination: /out/My video.f137.mp4"))
        assertEquals("/out/My video.mkv", YtDlpOutput.parseDestination("[Merger] Merging formats into \"/out/My video.mkv\""))
        assertEquals("/out/Song.mp3", YtDlpOutput.parseDestination("[ExtractAudio] Destination: /out/Song.mp3"))
        assertNull(YtDlpOutput.parseDestination("[download]  10.0% of 1.00MiB"))
    }

    @Test
    fun `titles drop folders, extensions and format suffixes`() {
        assertEquals("My video", YtDlpOutput.titleFromPath("/out/My video.f137.mp4"))
        assertEquals("My.dotted.title", YtDlpOutput.titleFromPath("/out/My.dotted.title.mkv"))
        assertEquals("noext", YtDlpOutput.titleFromPath("noext"))
    }

    @Test
    fun `error summary prefers ERROR lines`() {
        val stderr = """
            WARNING: [youtube] Falling back to generic n function search
            ERROR: [youtube] abc: Sign in to confirm you're not a bot.
        """.trimIndent()
        assertEquals("[youtube] abc: Sign in to confirm you're not a bot.", YtDlpOutput.errorSummary(stderr))
    }

    @Test
    fun `error summary falls back to the last line and truncates`() {
        assertEquals("last", YtDlpOutput.errorSummary("first\n\nlast\n"))
        assertEquals("", YtDlpOutput.errorSummary(null))
        val long = YtDlpOutput.errorSummary("ERROR: " + "x".repeat(1000), maxLength = 50)
        assertEquals(50, long.length)
        assertTrue(long.endsWith("…"))
    }

    @Test
    fun `recognises a sponsorblock outage`() {
        assertTrue(YtDlpOutput.isSponsorBlockOutage("ERROR: Unable to communicate with SponsorBlock API: timeout"))
        assertFalse(YtDlpOutput.isSponsorBlockOutage("ERROR: HTTP Error 403"))
    }
}
