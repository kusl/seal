package com.github.kusl.seal.storage

import java.io.File

/** A finished file in a task's output folder, with its folder path relative to that folder. */
data class OutputFile(val file: File, val relativeDir: String) {
    val name: String get() = file.name
}

/** File helpers that don't need Android, so they're unit-tested on the JVM. */
object WorkFiles {

    private val partialPatterns = listOf(
        Regex("""\.part$"""),
        Regex("""\.part-Frag\d+(\.part)?$"""),
        Regex("""\.ytdl$"""),
        Regex("""\.temp(\.\w+)?$"""),
        Regex("""\.tmp$"""),
    )

    /** Every finished file under [dir], sorted with audio and video first. Partial files are skipped. */
    fun collectOutputs(dir: File): List<OutputFile> {
        if (!dir.isDirectory) return emptyList()
        return dir.walkTopDown()
            .filter { it.isFile && it.length() > 0 && !isPartial(it.name) && !it.name.startsWith(".") }
            .map { file ->
                val relative = file.parentFile?.relativeTo(dir)?.invariantSeparatorsPath.orEmpty()
                OutputFile(file, if (relative == ".") "" else relative)
            }
            .sortedWith(compareBy<OutputFile> { !isMedia(it.name) }.thenBy { it.relativeDir }.thenBy { it.name })
            .toList()
    }

    fun isPartial(name: String): Boolean = partialPatterns.any { it.containsMatchIn(name) }

    fun isMedia(name: String): Boolean = mimeTypeFor(name).let { it.startsWith("video/") || it.startsWith("audio/") }

    fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "flv" -> "video/x-flv"
        "avi" -> "video/x-msvideo"
        "ts" -> "video/mp2t"
        "mp3" -> "audio/mpeg"
        "m4a", "aac" -> "audio/mp4"
        "opus", "ogg", "oga" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "mka" -> "audio/x-matroska"
        "weba" -> "audio/webm"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "vtt" -> "text/vtt"
        "srt" -> "application/x-subrip"
        "ass", "ssa" -> "text/x-ssa"
        "lrc", "txt" -> "text/plain"
        "json" -> "application/json"
        else -> "application/octet-stream"
    }

    /** A folder name that every Android file system accepts. */
    fun sanitizeFolderName(name: String?, fallback: String = "Playlist"): String {
        val cleaned = name.orEmpty()
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .trim()
            .trim('.')
            .trim()
        return cleaned.take(100).ifBlank { fallback }
    }

    /** `name.ext`, then `name (1).ext`, `name (2).ext`, … until [exists] says the name is free. */
    fun uniqueName(name: String, exists: (String) -> Boolean): String {
        if (!exists(name)) return name
        val base = if ('.' in name) name.substringBeforeLast('.') else name
        val extension = if ('.' in name) "." + name.substringAfterLast('.') else ""
        var counter = 1
        while (exists("$base ($counter)$extension")) counter++
        return "$base ($counter)$extension"
    }
}
