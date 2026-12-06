package com.github.kusl.seal.ytdlp

import com.github.kusl.seal.data.AudioFormat
import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.data.Settings
import com.github.kusl.seal.data.VideoCodec
import com.github.kusl.seal.data.VideoContainer
import com.github.kusl.seal.data.VideoResolution
import com.github.kusl.seal.download.DownloadRequest

/** Paths and capabilities that come from the device rather than from settings. */
data class CommandEnvironment(
    /** Where yt-dlp writes finished files. Seal copies everything in here to the save location. */
    val outputDir: String,
    /** Where yt-dlp keeps `.part` files and intermediate streams. */
    val tempDir: String,
    /** A Netscape cookies file, or null when cookies are off or no file was imported. */
    val cookiesFile: String? = null,
    val aria2cAvailable: Boolean = false,
)

/**
 * Turns a [DownloadRequest] plus [Settings] into yt-dlp arguments. Pure Kotlin, so every option
 * Seal passes to yt-dlp is covered by JVM unit tests. The URL is not included: youtubedl-android
 * appends it after these arguments.
 *
 * The user's extra arguments always come last, so they override anything Seal adds.
 */
object CommandBuilder {

    /** Square-crops embedded cover art; the filter expression is the one from the yt-dlp README. */
    const val CROP_ARTWORK_ARGS =
        "ThumbnailsConvertor+ffmpeg_o:-c:v mjpeg -qmin 1 -qscale:v 1 " +
            "-vf crop=\"'if(gt(ih,iw),iw,ih)':'if(gt(iw,ih),ih,iw)'\""

    /** @throws ArgumentTokenizer.UnclosedQuoteException when the extra arguments are malformed. */
    fun download(request: DownloadRequest, settings: Settings, env: CommandEnvironment): List<String> =
        buildList {
            add("--newline")
            add("--no-mtime")
            if (!request.wholePlaylist) add("--no-playlist")
            add("-P"); add(env.outputDir)
            add("-P"); add("temp:${env.tempDir}")
            add("-o"); add(settings.outputTemplate.ifBlank { Settings.DEFAULT_OUTPUT_TEMPLATE })
            if (settings.restrictFilenames) add("--restrict-filenames")
            addNetworkOptions(settings, env)
            if (settings.useAria2c && env.aria2cAvailable) {
                add("--downloader"); add("libaria2c.so")
            } else if (settings.concurrentFragments > 1) {
                add("--concurrent-fragments"); add(settings.concurrentFragments.toString())
            }
            when (request.kind) {
                MediaKind.AUDIO -> addAudioOptions(request, settings)
                MediaKind.VIDEO -> addVideoOptions(request, settings)
            }
            if (settings.sponsorBlock && settings.sponsorBlockCategories.isNotEmpty()) {
                add("--sponsorblock-remove")
                add(Settings.SPONSORBLOCK_CATEGORIES.filter { it in settings.sponsorBlockCategories }
                    .ifEmpty { settings.sponsorBlockCategories.sorted() }
                    .joinToString(","))
            }
            addAll(ArgumentTokenizer.tokenize(settings.extraArguments))
        }

    /** Arguments for reading a link's metadata (one JSON document on stdout). */
    fun info(settings: Settings, env: CommandEnvironment): List<String> = buildList {
        add("--dump-single-json")
        add("--flat-playlist")
        if (!settings.preferPlaylist) add("--no-playlist")
        add("--socket-timeout"); add("20")
        addNetworkOptions(settings, env)
        addAll(ArgumentTokenizer.tokenize(settings.extraArguments))
    }

    private fun MutableList<String>.addNetworkOptions(settings: Settings, env: CommandEnvironment) {
        if (settings.proxy.isNotBlank()) {
            add("--proxy"); add(settings.proxy.trim())
        }
        if (settings.forceIpv4) add("--force-ipv4")
        if (settings.rateLimitKib > 0) {
            add("--limit-rate"); add("${settings.rateLimitKib}K")
        }
        env.cookiesFile?.let {
            add("--cookies"); add(it)
        }
    }

    private fun MutableList<String>.addAudioOptions(request: DownloadRequest, settings: Settings) {
        add("--extract-audio")
        if (request.formatSelector != null) {
            add("-f"); add(request.formatSelector)
        } else {
            audioSorter(settings)?.let { add("-S"); add(it) }
        }
        val convertTo = when (settings.audioFormat) {
            AudioFormat.BEST -> null
            AudioFormat.MP3 -> "mp3"
            AudioFormat.M4A -> "m4a"
            AudioFormat.OPUS -> "opus"
        }
        if (convertTo != null) {
            add("--audio-format"); add(convertTo)
            add("--audio-quality"); add(settings.audioQuality.kbps?.let { "${it}K" } ?: "0")
        }
        if (settings.embedAudioMetadata) {
            add("--embed-metadata")
            add("--embed-thumbnail")
            add("--convert-thumbnails"); add("jpg")
            if (settings.cropArtwork) {
                add("--postprocessor-args"); add(CROP_ARTWORK_ARGS)
            }
            add("--parse-metadata"); add("%(release_year,upload_date)s:%(meta_date)s")
            add("--parse-metadata"); add("%(album,title)s:%(meta_album)s")
        }
        if (settings.downloadSubtitles) {
            addSubtitleSelection(settings)
            add("--write-subs")
        }
    }

    private fun MutableList<String>.addVideoOptions(request: DownloadRequest, settings: Settings) {
        if (request.formatSelector != null) {
            add("-f"); add(request.formatSelector)
        } else {
            videoSorter(settings)?.let { add("-S"); add(it) }
        }
        val embedSubs = settings.downloadSubtitles && settings.embedSubtitles
        // Subtitles of every format fit in MKV; with AUTO that is the safe choice.
        val container = if (embedSubs && settings.videoContainer == VideoContainer.AUTO) {
            VideoContainer.MKV
        } else {
            settings.videoContainer
        }
        when (container) {
            VideoContainer.AUTO -> if (settings.embedThumbnail) {
                // WebM can't carry a cover image, so let embedding pick MP4 or MKV instead.
                add("--merge-output-format"); add("mp4/mkv")
                add("--remux-video"); add("webm>mkv")
            }
            VideoContainer.MP4 -> {
                add("--merge-output-format"); add("mp4")
            }
            VideoContainer.MKV -> {
                add("--merge-output-format"); add("mkv")
                add("--remux-video"); add("mkv")
            }
        }
        add("--embed-metadata")
        add("--no-embed-info-json")
        if (settings.embedChapters) add("--embed-chapters")
        if (settings.embedThumbnail) add("--embed-thumbnail")
        if (settings.downloadSubtitles) {
            addSubtitleSelection(settings)
            if (settings.embedSubtitles) add("--embed-subs") else add("--write-subs")
        }
    }

    private fun MutableList<String>.addSubtitleSelection(settings: Settings) {
        if (settings.autoSubtitles) add("--write-auto-subs")
        if (settings.subtitleLanguages.isNotBlank()) {
            add("--sub-langs"); add(settings.subtitleLanguages.trim())
        }
    }

    /** yt-dlp `-S` sort order for video, or null to keep yt-dlp's default. */
    fun videoSorter(settings: Settings): String? {
        val resolution = when (settings.videoResolution) {
            VideoResolution.BEST -> null
            VideoResolution.LOWEST -> "+res"
            else -> "res:${settings.videoResolution.height}"
        }
        val codec = when (settings.videoCodec) {
            VideoCodec.ANY -> null
            VideoCodec.H264 -> "vcodec:h264"
            VideoCodec.VP9 -> "vcodec:vp9"
            VideoCodec.AV1 -> "vcodec:av01"
        }
        val extension = if (settings.videoContainer == VideoContainer.MP4) "ext:mp4:m4a" else null
        return listOfNotNull(resolution, codec, extension).joinToString(",").ifEmpty { null }
    }

    /** yt-dlp `-S` sort order for audio, or null to keep yt-dlp's default. */
    fun audioSorter(settings: Settings): String? {
        val codec = when (settings.audioFormat) {
            AudioFormat.M4A -> "acodec:aac"
            AudioFormat.OPUS -> "acodec:opus"
            AudioFormat.BEST, AudioFormat.MP3 -> null
        }
        val bitrate = settings.audioQuality.kbps?.let { "abr~$it" }
        return listOfNotNull(codec, bitrate).joinToString(",").ifEmpty { null }
    }
}
