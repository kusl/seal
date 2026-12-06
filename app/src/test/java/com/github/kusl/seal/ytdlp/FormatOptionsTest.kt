package com.github.kusl.seal.ytdlp

import com.github.kusl.seal.data.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatOptionsTest {

    private fun format(id: String, v: String?, a: String?, height: Int? = null, fps: Double? = null, abr: Double? = null, size: Long? = null, ext: String = "mp4") =
        FormatInfo(id, ext, v, a, null, height, fps, null, abr, size, null)

    private val formats = listOf(
        format("sb0", "none", "none", ext = "mhtml"),
        format("140", "none", "mp4a.40.2", abr = 129.5, size = 3_400_000, ext = "m4a"),
        format("251", "none", "opus", abr = 160.0, ext = "webm"),
        format("18", "avc1.42001E", "mp4a.40.2", height = 360),
        format("137", "avc1.640028", "none", height = 1080, fps = 30.0),
        format("299", "avc1.64002a", "none", height = 1080, fps = 60.0),
        format("22", "avc1.64001F", "mp4a.40.2", height = 720),
    )

    @Test
    fun `video lists formats with sound first, best first, and drops storyboards`() {
        val options = FormatOptions.forKind(formats, MediaKind.VIDEO)
        assertEquals(listOf("22", "18", "299", "137"), options.map { it.id })
        assertEquals(FormatGroup.VIDEO_AND_AUDIO, options[0].group)
        assertEquals(FormatGroup.VIDEO_ONLY, options[2].group)
    }

    @Test
    fun `video-only formats get the best audio added`() {
        val option = FormatOptions.forKind(formats, MediaKind.VIDEO).first { it.id == "299" }
        assertEquals("299+bestaudio/299", option.selector)
        assertEquals("1080p60", option.title)
        assertTrue(option.detail.contains("H.264"))
    }

    @Test
    fun `audio lists only audio formats by bitrate`() {
        val options = FormatOptions.forKind(formats, MediaKind.AUDIO)
        assertEquals(listOf("251", "140"), options.map { it.id })
        assertEquals("140", options[1].selector)
        assertEquals("129 kbps", options[1].title)
        assertTrue(options[1].detail.contains("3.2 MB"))
    }

    @Test
    fun `missing codec fields count as present`() {
        val unknown = FormatInfo("0", "mp4", null, null, null, 480, null, null, null, null, null)
        assertEquals(FormatGroup.VIDEO_AND_AUDIO, FormatOptions.forKind(listOf(unknown), MediaKind.VIDEO).single().group)
    }

    @Test
    fun `codec names are friendly`() {
        assertEquals("AV1", FormatOptions.codecName("av01.0.08M.08"))
        assertEquals("VP9", FormatOptions.codecName("vp09.00.40.08"))
        assertEquals("Opus", FormatOptions.codecName("opus"))
        assertEquals(null, FormatOptions.codecName("none"))
        assertEquals("theora", FormatOptions.codecName("theora"))
    }
}
