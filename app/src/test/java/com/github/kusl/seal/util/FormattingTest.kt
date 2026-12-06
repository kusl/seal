package com.github.kusl.seal.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormattingTest {

    @Test
    fun `bytes use binary steps`() {
        assertNull(Formatting.bytes(null))
        assertNull(Formatting.bytes(0))
        assertEquals("512 B", Formatting.bytes(512))
        assertEquals("1.5 KB", Formatting.bytes(1536))
        assertEquals("3.2 MB", Formatting.bytes(3_400_000))
        assertEquals("1.0 GB", Formatting.bytes(1L shl 30))
    }

    @Test
    fun `durations read like a player`() {
        assertNull(Formatting.duration(null))
        assertNull(Formatting.duration(0.0))
        assertEquals("1:05", Formatting.duration(65.0))
        assertEquals("1:02:05", Formatting.duration(3725.4))
    }

    @Test
    fun `finds the link in shared text`() {
        assertEquals("https://youtu.be/abc", UrlExtractor.firstUrl("Watch this! https://youtu.be/abc (via app)"))
        assertEquals("https://example.com/a?b=c", UrlExtractor.firstUrl("https://example.com/a?b=c."))
        assertEquals("http://x.org/p", UrlExtractor.firstUrl("HTTP: http://x.org/p, thanks"))
        assertNull(UrlExtractor.firstUrl("no link here"))
        assertNull(UrlExtractor.firstUrl(null))
    }
}
