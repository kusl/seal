package com.github.kusl.seal.util

import java.util.Locale
import kotlin.math.roundToLong

object Formatting {

    /** 1536 → "1.5 KB", using 1024 steps like yt-dlp and file managers. */
    fun bytes(size: Long?): String? {
        if (size == null || size <= 0) return null
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var value = size.toDouble()
        var unit = 0
        while (value >= 1024 && unit < units.lastIndex) {
            value /= 1024
            unit++
        }
        return if (unit == 0) "$size B" else String.format(Locale.US, "%.1f %s", value, units[unit])
    }

    /** 3725.4 → "1:02:05", 65 → "1:05". */
    fun duration(seconds: Double?): String? {
        if (seconds == null || seconds <= 0 || seconds.isNaN()) return null
        val total = seconds.roundToLong()
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }
}

object UrlExtractor {
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    /** The first web link in shared text such as "Look at this! https://youtu.be/abc (via app)". */
    fun firstUrl(text: String?): String? =
        text?.let { urlRegex.find(it)?.value?.trimEnd('.', ',', ')', ']', '!', '?', ';', ':') }
}
