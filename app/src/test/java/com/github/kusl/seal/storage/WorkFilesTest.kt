package com.github.kusl.seal.storage

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkFilesTest {

    private fun tempDir(): File = Files.createTempDirectory("seal-test").toFile().apply { deleteOnExit() }

    @Test
    fun `collects finished files with media first and relative folders`() {
        val dir = tempDir()
        File(dir, "Song.en.vtt").writeText("WEBVTT")
        File(dir, "Song.mp4").writeText("video")
        File(dir, "Song.mp4.part").writeText("partial")
        File(dir, "Song.f137.mp4.part-Frag3").writeText("partial")
        File(dir, "Song.temp.mp4").writeText("partial")
        File(dir, ".hidden").writeText("x")
        File(dir, "empty.mp3").createNewFile()
        File(dir, "List/Sub").mkdirs()
        File(dir, "List/Sub/Track.m4a").writeText("audio")

        val outputs = WorkFiles.collectOutputs(dir)
        assertEquals(listOf("Song.mp4", "Track.m4a", "Song.en.vtt"), outputs.map { it.name })
        assertEquals(listOf("", "List/Sub", ""), outputs.map { it.relativeDir })
        dir.deleteRecursively()
    }

    @Test
    fun `missing folder means no outputs`() {
        assertTrue(WorkFiles.collectOutputs(File("/definitely/not/here")).isEmpty())
    }

    @Test
    fun `recognises partial files`() {
        assertTrue(WorkFiles.isPartial("a.mp4.part"))
        assertTrue(WorkFiles.isPartial("a.f251.webm.part-Frag12.part"))
        assertTrue(WorkFiles.isPartial("a.mp4.ytdl"))
        assertFalse(WorkFiles.isPartial("party.mp4"))
    }

    @Test
    fun `mime types cover what yt-dlp produces`() {
        assertEquals("video/x-matroska", WorkFiles.mimeTypeFor("a.MKV"))
        assertEquals("audio/ogg", WorkFiles.mimeTypeFor("a.opus"))
        assertEquals("audio/mp4", WorkFiles.mimeTypeFor("a.m4a"))
        assertEquals("application/x-subrip", WorkFiles.mimeTypeFor("a.en.srt"))
        assertEquals("application/octet-stream", WorkFiles.mimeTypeFor("a.unknown"))
        assertTrue(WorkFiles.isMedia("a.webm"))
        assertFalse(WorkFiles.isMedia("a.jpg"))
    }

    @Test
    fun `folder names are made safe`() {
        assertEquals("AC_DC_ Best of _2024_", WorkFiles.sanitizeFolderName("AC/DC: Best of \"2024\""))
        assertEquals("Playlist", WorkFiles.sanitizeFolderName("  ..  "))
        assertEquals("Playlist", WorkFiles.sanitizeFolderName(null))
        assertEquals(100, WorkFiles.sanitizeFolderName("x".repeat(300)).length)
    }

    @Test
    fun `unique names count up`() {
        val taken = setOf("a.mp4", "a (1).mp4", "noext")
        assertEquals("a (2).mp4", WorkFiles.uniqueName("a.mp4") { it in taken })
        assertEquals("b.mp4", WorkFiles.uniqueName("b.mp4") { it in taken })
        assertEquals("noext (1)", WorkFiles.uniqueName("noext") { it in taken })
    }
}
