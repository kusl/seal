package com.github.kusl.seal.data

import kotlinx.serialization.Serializable

/**
 * Everything the user can change, stored as one JSON file (see [SettingsRepository]).
 *
 * Every property has a default so that settings files written by older versions still load, and
 * unknown enum values fall back to the default instead of wiping the file.
 */
@Serializable
data class Settings(
    val defaultKind: MediaKind = MediaKind.VIDEO,

    // Where finished files go.
    val customFolderUri: String? = null,
    val audioSubfolder: Boolean = true,
    val playlistSubfolder: Boolean = true,

    // Downloading.
    val maxConcurrentDownloads: Int = 2,
    val outputTemplate: String = DEFAULT_OUTPUT_TEMPLATE,
    val restrictFilenames: Boolean = false,
    val preferPlaylist: Boolean = false,
    val useAria2c: Boolean = false,
    val concurrentFragments: Int = 1,

    // Video.
    val videoResolution: VideoResolution = VideoResolution.BEST,
    val videoCodec: VideoCodec = VideoCodec.ANY,
    val videoContainer: VideoContainer = VideoContainer.AUTO,
    val embedThumbnail: Boolean = false,
    val embedChapters: Boolean = true,

    // Subtitles.
    val downloadSubtitles: Boolean = false,
    val embedSubtitles: Boolean = true,
    val subtitleLanguages: String = "en.*",
    val autoSubtitles: Boolean = false,

    // Audio.
    val audioFormat: AudioFormat = AudioFormat.BEST,
    val audioQuality: AudioQuality = AudioQuality.BEST,
    val embedAudioMetadata: Boolean = true,
    val cropArtwork: Boolean = true,

    // SponsorBlock.
    val sponsorBlock: Boolean = false,
    val sponsorBlockCategories: Set<String> = setOf("sponsor"),

    // Network.
    val proxy: String = "",
    val rateLimitKib: Int = 0,
    val forceIpv4: Boolean = false,
    val useCookies: Boolean = false,

    // Arguments appended after everything Seal adds, so they win.
    val extraArguments: String = "",

    // yt-dlp itself.
    val ytDlpChannel: YtDlpChannel = YtDlpChannel.STABLE,
    val autoUpdateYtDlp: Boolean = true,
    val lastYtDlpUpdateCheck: Long = 0,

    // App.
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val crashReports: Boolean = true,
) {
    companion object {
        const val DEFAULT_OUTPUT_TEMPLATE = "%(title).200B.%(ext)s"
        val SPONSORBLOCK_CATEGORIES = listOf(
            "sponsor", "intro", "outro", "selfpromo", "preview", "filler", "interaction", "music_offtopic",
        )
        val CONCURRENT_DOWNLOAD_CHOICES = listOf(1, 2, 3, 4, 5)
        val FRAGMENT_CHOICES = listOf(1, 2, 4, 8, 16)
        val RATE_LIMIT_CHOICES = listOf(0, 256, 512, 1024, 2048, 5120, 10240)
    }
}

@Serializable
enum class MediaKind { VIDEO, AUDIO }

@Serializable
enum class VideoResolution(val height: Int?) {
    BEST(null), P2160(2160), P1440(1440), P1080(1080), P720(720), P480(480), P360(360), LOWEST(null),
}

@Serializable
enum class VideoCodec { ANY, H264, VP9, AV1 }

@Serializable
enum class VideoContainer { AUTO, MP4, MKV }

@Serializable
enum class AudioFormat { BEST, MP3, M4A, OPUS }

@Serializable
enum class AudioQuality(val kbps: Int?) { BEST(null), HIGH(192), MEDIUM(128), LOW(64) }

@Serializable
enum class YtDlpChannel { STABLE, NIGHTLY, MASTER }

@Serializable
enum class ThemeMode { SYSTEM, LIGHT, DARK }
