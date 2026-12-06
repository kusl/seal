package com.github.kusl.seal.ytdlp

import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.util.Formatting

/** What yt-dlp reported about a link: one video, or a playlist when [entries] is not null. */
data class MediaInfo(
    val id: String,
    val title: String,
    val uploader: String?,
    val durationSeconds: Double?,
    val thumbnailUrl: String?,
    val url: String,
    val formats: List<FormatInfo>,
    val entries: List<PlaylistEntry>?,
) {
    val isPlaylist: Boolean get() = entries != null
}

data class PlaylistEntry(
    val id: String,
    val title: String,
    /** A link yt-dlp can download on its own, or null when the site only lists ids. */
    val url: String?,
    val durationSeconds: Double?,
    val thumbnailUrl: String?,
    val uploader: String?,
)

data class FormatInfo(
    val id: String,
    val ext: String?,
    val vcodec: String?,
    val acodec: String?,
    val width: Int?,
    val height: Int?,
    val fps: Double?,
    val tbr: Double?,
    val abr: Double?,
    val sizeBytes: Long?,
    val note: String?,
    val language: String? = null,
) {
    /** yt-dlp writes "none" for a missing stream; a missing field means unknown, so assume present. */
    val hasVideo: Boolean get() = vcodec != "none"
    val hasAudio: Boolean get() = acodec != "none"
}

/** One row on the format sheet. [selector] is what goes after `-f`. */
data class FormatOption(
    val id: String,
    val selector: String,
    val group: FormatGroup,
    val title: String,
    val detail: String,
)

enum class FormatGroup { VIDEO_AND_AUDIO, VIDEO_ONLY, AUDIO_ONLY }

object FormatOptions {

    /**
     * The formats worth offering for [kind], best first. Video-only formats get `+bestaudio` so the
     * result still has sound; storyboards and other formats with neither stream are dropped.
     */
    fun forKind(formats: List<FormatInfo>, kind: MediaKind): List<FormatOption> {
        val usable = formats.filter { it.hasVideo || it.hasAudio }
        return when (kind) {
            MediaKind.AUDIO -> usable.filter { !it.hasVideo }
                .sortedWith(compareByDescending<FormatInfo> { it.abr ?: it.tbr ?: 0.0 })
                .map { it.toOption(FormatGroup.AUDIO_ONLY) }
            MediaKind.VIDEO -> {
                val video = usable.filter { it.hasVideo }
                    .sortedWith(
                        compareByDescending<FormatInfo> { it.height ?: 0 }
                            .thenByDescending { it.fps ?: 0.0 }
                            .thenByDescending { it.tbr ?: 0.0 },
                    )
                video.filter { it.hasAudio }.map { it.toOption(FormatGroup.VIDEO_AND_AUDIO) } +
                    video.filter { !it.hasAudio }.map { it.toOption(FormatGroup.VIDEO_ONLY) }
            }
        }
    }

    private fun FormatInfo.toOption(group: FormatGroup): FormatOption {
        val size = Formatting.bytes(sizeBytes)
        return when (group) {
            FormatGroup.AUDIO_ONLY -> FormatOption(
                id = id,
                selector = id,
                group = group,
                title = listOfNotNull(abr?.let { "${it.toInt()} kbps" }, language).joinToString(" · ")
                    .ifEmpty { note ?: id },
                detail = listOfNotNull(ext, codecName(acodec), note, size, "id $id").joinToString(" · "),
            )
            else -> FormatOption(
                id = id,
                selector = if (group == FormatGroup.VIDEO_ONLY) "$id+bestaudio/$id" else id,
                group = group,
                title = resolutionLabel() ?: note ?: id,
                detail = listOfNotNull(ext, codecName(vcodec), size, "id $id").joinToString(" · "),
            )
        }
    }

    private fun FormatInfo.resolutionLabel(): String? {
        val h = height ?: return width?.let { "${it}w" }
        val frames = fps?.takeIf { it > 30.5 }?.let { it.toInt().toString() }.orEmpty()
        return "${h}p$frames"
    }

    /** "avc1.640028" → "H.264", "opus" → "Opus"; unknown codecs are shown as reported. */
    fun codecName(codec: String?): String? {
        if (codec == null || codec == "none") return null
        val c = codec.lowercase()
        return when {
            c.startsWith("avc") || c.startsWith("h264") -> "H.264"
            c.startsWith("hev") || c.startsWith("hvc") || c.startsWith("h265") -> "HEVC"
            c.startsWith("vp09") || c.startsWith("vp9") -> "VP9"
            c.startsWith("vp8") -> "VP8"
            c.startsWith("av01") -> "AV1"
            c.startsWith("mp4a") || c == "aac" -> "AAC"
            c.startsWith("opus") -> "Opus"
            c.startsWith("vorbis") -> "Vorbis"
            c.startsWith("mp3") -> "MP3"
            c.startsWith("flac") -> "FLAC"
            else -> codec
        }
    }
}
