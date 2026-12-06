package com.github.kusl.seal.ytdlp

import com.github.kusl.seal.data.AudioFormat
import com.github.kusl.seal.data.AudioQuality
import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.data.Settings
import com.github.kusl.seal.data.VideoCodec
import com.github.kusl.seal.data.VideoContainer
import com.github.kusl.seal.data.VideoResolution
import com.github.kusl.seal.download.DownloadRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandBuilderTest {

    private val env = CommandEnvironment(outputDir = "/work/out", tempDir = "/work/tmp")
    private val video = DownloadRequest(url = "https://example.com/v", kind = MediaKind.VIDEO)
    private val audio = DownloadRequest(url = "https://example.com/v", kind = MediaKind.AUDIO)

    /** The value that follows [option], or null. */
    private fun List<String>.valueOf(option: String): String? = indexOf(option).takeIf { it >= 0 }?.let { getOrNull(it + 1) }

    private fun List<String>.valuesOf(option: String): List<String> =
        indices.filter { this[it] == option }.mapNotNull { getOrNull(it + 1) }

    @Test
    fun `every download writes into the work folders with the template`() {
        val args = CommandBuilder.download(video, Settings(), env)
        assertEquals(listOf("/work/out", "temp:/work/tmp"), args.valuesOf("-P"))
        assertEquals(Settings.DEFAULT_OUTPUT_TEMPLATE, args.valueOf("-o"))
        assertTrue("--newline" in args)
        assertTrue("--no-playlist" in args)
        assertFalse("https://example.com/v" in args)
    }

    @Test
    fun `a blank template falls back to the default`() {
        val args = CommandBuilder.download(video, Settings(outputTemplate = "  "), env)
        assertEquals(Settings.DEFAULT_OUTPUT_TEMPLATE, args.valueOf("-o"))
    }

    @Test
    fun `whole playlist downloads keep the playlist`() {
        assertFalse("--no-playlist" in CommandBuilder.download(video.copy(wholePlaylist = true), Settings(), env))
    }

    @Test
    fun `default video settings leave format choice to yt-dlp`() {
        val args = CommandBuilder.download(video, Settings(), env)
        assertNull(args.valueOf("-S"))
        assertNull(args.valueOf("-f"))
        assertNull(args.valueOf("--merge-output-format"))
        assertTrue("--embed-metadata" in args)
        assertTrue("--embed-chapters" in args)
        assertFalse("--extract-audio" in args)
    }

    @Test
    fun `resolution codec and mp4 container become a sort order`() {
        val settings = Settings(
            videoResolution = VideoResolution.P1080,
            videoCodec = VideoCodec.H264,
            videoContainer = VideoContainer.MP4,
        )
        val args = CommandBuilder.download(video, settings, env)
        assertEquals("res:1080,vcodec:h264,ext:mp4:m4a", args.valueOf("-S"))
        assertEquals("mp4", args.valueOf("--merge-output-format"))
    }

    @Test
    fun `lowest quality sorts ascending`() {
        assertEquals("+res", CommandBuilder.videoSorter(Settings(videoResolution = VideoResolution.LOWEST)))
    }

    @Test
    fun `an explicit format replaces the sort order`() {
        val args = CommandBuilder.download(video.copy(formatSelector = "137+bestaudio/137"), Settings(videoResolution = VideoResolution.P720), env)
        assertEquals("137+bestaudio/137", args.valueOf("-f"))
        assertNull(args.valueOf("-S"))
    }

    @Test
    fun `embedded subtitles switch automatic container to mkv`() {
        val args = CommandBuilder.download(video, Settings(downloadSubtitles = true, embedSubtitles = true, subtitleLanguages = "en,de"), env)
        assertEquals("mkv", args.valueOf("--merge-output-format"))
        assertEquals("mkv", args.valueOf("--remux-video"))
        assertTrue("--embed-subs" in args)
        assertEquals("en,de", args.valueOf("--sub-langs"))
        assertFalse("--write-subs" in args)
    }

    @Test
    fun `separate subtitles are written next to the video`() {
        val args = CommandBuilder.download(video, Settings(downloadSubtitles = true, embedSubtitles = false, autoSubtitles = true), env)
        assertTrue("--write-subs" in args)
        assertTrue("--write-auto-subs" in args)
        assertFalse("--embed-subs" in args)
        assertNull(args.valueOf("--merge-output-format"))
    }

    @Test
    fun `embedding a thumbnail avoids webm`() {
        val args = CommandBuilder.download(video, Settings(embedThumbnail = true), env)
        assertTrue("--embed-thumbnail" in args)
        assertEquals("mp4/mkv", args.valueOf("--merge-output-format"))
        assertEquals("webm>mkv", args.valueOf("--remux-video"))
    }

    @Test
    fun `audio keeps the original format by default and embeds tags`() {
        val args = CommandBuilder.download(audio, Settings(), env)
        assertTrue("--extract-audio" in args)
        assertNull(args.valueOf("--audio-format"))
        assertNull(args.valueOf("-S"))
        assertTrue("--embed-metadata" in args)
        assertTrue("--embed-thumbnail" in args)
        assertEquals(CommandBuilder.CROP_ARTWORK_ARGS, args.valueOf("--postprocessor-args"))
        assertEquals(
            listOf("%(release_year,upload_date)s:%(meta_date)s", "%(album,title)s:%(meta_album)s"),
            args.valuesOf("--parse-metadata"),
        )
        assertFalse("--embed-chapters" in args)
    }

    @Test
    fun `mp3 conversion uses the chosen bitrate`() {
        val args = CommandBuilder.download(audio, Settings(audioFormat = AudioFormat.MP3, audioQuality = AudioQuality.MEDIUM), env)
        assertEquals("mp3", args.valueOf("--audio-format"))
        assertEquals("128K", args.valueOf("--audio-quality"))
        assertEquals("abr~128", args.valueOf("-S"))
    }

    @Test
    fun `m4a prefers aac so nothing is re-encoded when possible`() {
        val args = CommandBuilder.download(audio, Settings(audioFormat = AudioFormat.M4A), env)
        assertEquals("acodec:aac", args.valueOf("-S"))
        assertEquals("m4a", args.valueOf("--audio-format"))
        assertEquals("0", args.valueOf("--audio-quality"))
    }

    @Test
    fun `no tags means no cover art and no crop`() {
        val args = CommandBuilder.download(audio, Settings(embedAudioMetadata = false), env)
        assertFalse("--embed-thumbnail" in args)
        assertNull(args.valueOf("--postprocessor-args"))
    }

    @Test
    fun `network options are passed through`() {
        val settings = Settings(proxy = " socks5://127.0.0.1:1080 ", forceIpv4 = true, rateLimitKib = 512)
        val args = CommandBuilder.download(video, settings, env.copy(cookiesFile = "/data/cookies.txt"))
        assertEquals("socks5://127.0.0.1:1080", args.valueOf("--proxy"))
        assertTrue("--force-ipv4" in args)
        assertEquals("512K", args.valueOf("--limit-rate"))
        assertEquals("/data/cookies.txt", args.valueOf("--cookies"))
    }

    @Test
    fun `aria2c only when it is available, fragments otherwise`() {
        val settings = Settings(useAria2c = true, concurrentFragments = 8)
        assertEquals("libaria2c.so", CommandBuilder.download(video, settings, env.copy(aria2cAvailable = true)).valueOf("--downloader"))
        val fallback = CommandBuilder.download(video, settings, env.copy(aria2cAvailable = false))
        assertNull(fallback.valueOf("--downloader"))
        assertEquals("8", fallback.valueOf("--concurrent-fragments"))
    }

    @Test
    fun `sponsorblock categories keep a stable order`() {
        val settings = Settings(sponsorBlock = true, sponsorBlockCategories = setOf("outro", "sponsor", "intro"))
        assertEquals("sponsor,intro,outro", CommandBuilder.download(video, settings, env).valueOf("--sponsorblock-remove"))
        assertNull(CommandBuilder.download(video, settings.copy(sponsorBlock = false), env).valueOf("--sponsorblock-remove"))
    }

    @Test
    fun `extra arguments come last so they win`() {
        val args = CommandBuilder.download(video, Settings(extraArguments = "-o \"%(id)s.%(ext)s\" -v"), env)
        assertEquals(listOf("-o", "%(id)s.%(ext)s", "-v"), args.takeLast(3))
    }

    @Test
    fun `info reads one json document and respects playlist preference`() {
        val single = CommandBuilder.info(Settings(), env)
        assertTrue("--dump-single-json" in single)
        assertTrue("--flat-playlist" in single)
        assertTrue("--no-playlist" in single)
        assertFalse("--no-playlist" in CommandBuilder.info(Settings(preferPlaylist = true), env))
    }
}
