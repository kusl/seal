package com.github.kusl.seal.ytdlp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaInfoParserTest {

    @Test
    fun `reads a single video with formats`() {
        val json = """
            {"id":"abc","title":"A video","_type":"video","uploader":"Someone","duration":212.5,
             "thumbnail":"https://i.example/abc.jpg","webpage_url":"https://example.com/watch?v=abc",
             "unknown_field":{"nested":[1,2,3]},
             "formats":[
               {"format_id":"140","ext":"m4a","vcodec":"none","acodec":"mp4a.40.2","abr":129.5,"filesize":3400000},
               {"format_id":"137","ext":"mp4","vcodec":"avc1.640028","acodec":"none","height":1080.0,"width":1920,"fps":30,"filesize_approx":52428800.0},
               {"ext":"mhtml"}
             ]}
        """.trimIndent()
        val info = MediaInfoParser.parse(json)
        assertFalse(info.isPlaylist)
        assertEquals("A video", info.title)
        assertEquals("Someone", info.uploader)
        assertEquals(212.5, info.durationSeconds!!, 0.0)
        assertEquals("https://example.com/watch?v=abc", info.url)
        assertEquals(listOf("140", "137"), info.formats.map { it.id })
        assertEquals(1080, info.formats[1].height)
        assertEquals(52_428_800L, info.formats[1].sizeBytes)
    }

    @Test
    fun `reads a flat playlist and skips null entries`() {
        val json = """
            WARNING: something unrelated
            {"id":"PL1","title":"My list","_type":"playlist","channel":"Chan","webpage_url":"https://example.com/playlist?list=PL1",
             "entries":[
               {"_type":"url","id":"v1","title":"First","url":"https://example.com/watch?v=v1","duration":60,
                "thumbnails":[{"url":"https://i.example/v1-small.jpg"},{"url":"https://i.example/v1-big.jpg"}]},
               null,
               {"_type":"url","id":"v2","url":"v2"}
             ]}
        """.trimIndent()
        val info = MediaInfoParser.parse(json)
        assertTrue(info.isPlaylist)
        assertEquals("Chan", info.uploader)
        val entries = info.entries!!
        assertEquals(2, entries.size)
        assertEquals("https://i.example/v1-big.jpg", entries[0].thumbnailUrl)
        assertEquals("https://example.com/watch?v=v1", entries[0].url)
        assertEquals("v2", entries[1].title)
        assertNull(entries[1].url)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `rejects output without json`() {
        MediaInfoParser.parse("ERROR: nothing here")
    }
}
