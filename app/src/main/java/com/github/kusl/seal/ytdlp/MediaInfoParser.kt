package com.github.kusl.seal.ytdlp

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Reads the JSON that `yt-dlp --dump-single-json --flat-playlist` prints. */
object MediaInfoParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    /** @throws kotlinx.serialization.SerializationException or IllegalArgumentException on bad input. */
    fun parse(output: String): MediaInfo {
        // stdout should be pure JSON; cut at the outer braces in case anything else slipped in.
        val start = output.indexOf('{')
        val end = output.lastIndexOf('}')
        require(start >= 0 && end > start) { "yt-dlp printed no JSON" }
        val raw = json.decodeFromString(RawInfo.serializer(), output.substring(start, end + 1))
        return raw.toMediaInfo()
    }

    private fun RawInfo.toMediaInfo(): MediaInfo {
        val link = listOfNotNull(webpageUrl, originalUrl, url).firstOrNull { it.startsWith("http") }.orEmpty()
        val isPlaylist = type == "playlist" || (entries != null && formats.isNullOrEmpty())
        return MediaInfo(
            id = id.orEmpty(),
            title = title ?: id ?: link,
            uploader = uploader ?: channel,
            durationSeconds = duration,
            thumbnailUrl = bestThumbnail(),
            url = link,
            formats = formats.orEmpty().mapNotNull { it.toFormatInfo() },
            entries = if (isPlaylist) entries.orEmpty().mapNotNull { it?.toEntry() } else null,
        )
    }

    private fun RawInfo.toEntry(): PlaylistEntry? {
        val entryId = id ?: url ?: return null
        return PlaylistEntry(
            id = entryId,
            title = title ?: entryId,
            url = listOfNotNull(url, webpageUrl, originalUrl).firstOrNull { it.startsWith("http") },
            durationSeconds = duration,
            thumbnailUrl = bestThumbnail(),
            uploader = uploader ?: channel,
        )
    }

    private fun RawInfo.bestThumbnail(): String? =
        thumbnail ?: thumbnails?.lastOrNull { !it.url.isNullOrBlank() }?.url

    private fun RawFormat.toFormatInfo(): FormatInfo? = formatId?.let {
        FormatInfo(
            id = it,
            ext = ext,
            vcodec = vcodec,
            acodec = acodec,
            width = width?.toInt(),
            height = height?.toInt(),
            fps = fps,
            tbr = tbr,
            abr = abr,
            sizeBytes = (filesize ?: filesizeApprox)?.toLong(),
            note = formatNote,
            language = language,
        )
    }
}

// Numbers are Double on purpose: some extractors print 1080.0 where others print 1080.
@Serializable
private data class RawInfo(
    val id: String? = null,
    val title: String? = null,
    @SerialName("_type") val type: String? = null,
    val uploader: String? = null,
    val channel: String? = null,
    val duration: Double? = null,
    val thumbnail: String? = null,
    val thumbnails: List<RawThumbnail>? = null,
    @SerialName("webpage_url") val webpageUrl: String? = null,
    @SerialName("original_url") val originalUrl: String? = null,
    val url: String? = null,
    val entries: List<RawInfo?>? = null,
    val formats: List<RawFormat>? = null,
)

@Serializable
private data class RawThumbnail(val url: String? = null)

@Serializable
private data class RawFormat(
    @SerialName("format_id") val formatId: String? = null,
    val ext: String? = null,
    val vcodec: String? = null,
    val acodec: String? = null,
    val width: Double? = null,
    val height: Double? = null,
    val fps: Double? = null,
    val tbr: Double? = null,
    val abr: Double? = null,
    val filesize: Double? = null,
    @SerialName("filesize_approx") val filesizeApprox: Double? = null,
    @SerialName("format_note") val formatNote: String? = null,
    val language: String? = null,
)
