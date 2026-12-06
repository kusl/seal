package com.github.kusl.seal.ytdlp

/** Reads the human-readable lines yt-dlp prints while it works. */
object YtDlpOutput {

    data class Progress(val percent: Float?, val total: String?, val speed: String?, val eta: String?)

    private val percentRegex = Regex("""^\[download]\s+([\d.]+)%""")
    private val totalRegex = Regex("""\sof\s+~?\s*([\d.]+\s*[KMGTP]?i?B)""")
    private val speedRegex = Regex("""\sat\s+([\d.]+\s*[KMGTP]?i?B/s)""")
    private val etaRegex = Regex("""\sETA\s+(\d[\d:]*)""")
    private val destinationRegexes = listOf(
        Regex("""^\[(?:download|ExtractAudio|VideoConvertor|VideoRemuxer)] Destination: (.+)$"""),
        Regex("""^\[Merger] Merging formats into "(.+)"$"""),
        Regex("""^\[download] (.+) has already been downloaded$"""),
    )
    private val formatSuffix = Regex("""\.f[\w-]+$""")

    /** Parses a `[download]  42.0% of 10.00MiB at 1.00MiB/s ETA 00:10` line, or returns null. */
    fun parseProgress(line: String): Progress? {
        val trimmed = line.trim()
        val percent = percentRegex.find(trimmed)?.groupValues?.get(1)?.toFloatOrNull() ?: return null
        return Progress(
            percent = percent,
            total = totalRegex.find(trimmed)?.groupValues?.get(1)?.replace(" ", ""),
            speed = speedRegex.find(trimmed)?.groupValues?.get(1)?.replace(" ", ""),
            eta = etaRegex.find(trimmed)?.groupValues?.get(1),
        )
    }

    /** The output path yt-dlp announces in a destination or merge line, or null. */
    fun parseDestination(line: String): String? {
        val trimmed = line.trim()
        return destinationRegexes.firstNotNullOfOrNull { it.find(trimmed)?.groupValues?.get(1) }
    }

    /** A readable title from a path such as `/x/My video.f137.mp4` → `My video`. */
    fun titleFromPath(path: String): String {
        val name = path.substringAfterLast('/')
        val withoutExtension = if ('.' in name) name.substringBeforeLast('.') else name
        return withoutExtension.replace(formatSuffix, "").ifBlank { name }
    }

    /**
     * Shortens yt-dlp's stderr to what a person needs: the `ERROR:` lines if there are any,
     * otherwise the last non-blank line.
     */
    fun errorSummary(raw: String?, maxLength: Int = 600): String {
        val lines = raw.orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
        val errors = lines.filter { it.startsWith("ERROR:") }.map { it.removePrefix("ERROR:").trim() }
        val summary = when {
            errors.isNotEmpty() -> errors.distinct().takeLast(3).joinToString("\n")
            lines.isNotEmpty() -> lines.last()
            else -> ""
        }
        return if (summary.length > maxLength) summary.take(maxLength - 1) + "…" else summary
    }

    /** yt-dlp fails a download when SponsorBlock is unreachable even though the file is complete. */
    fun isSponsorBlockOutage(raw: String?): Boolean =
        raw?.contains("Unable to communicate with SponsorBlock API") == true
}
