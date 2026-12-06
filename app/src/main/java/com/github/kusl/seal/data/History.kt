package com.github.kusl.seal.data

import kotlinx.serialization.Serializable

/** One finished download, as shown on the History tab. */
@Serializable
data class HistoryItem(
    val id: String,
    val title: String,
    val uploader: String? = null,
    val sourceUrl: String,
    val thumbnailUrl: String? = null,
    val kind: MediaKind = MediaKind.VIDEO,
    val files: List<SavedFile> = emptyList(),
    val completedAt: Long = 0,
) {
    /** The file to open when the entry is tapped: the first audio or video file, else the first file. */
    val primaryFile: SavedFile?
        get() = files.firstOrNull { it.isMedia } ?: files.firstOrNull()

    val totalBytes: Long
        get() = files.sumOf { it.sizeBytes }
}

/**
 * A file Seal has saved. [uri] is a `content://` URI (MediaStore or a folder you picked) or, on
 * Android 8 and 9, a `file://` URI under Download/Seal.
 */
@Serializable
data class SavedFile(
    val uri: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
) {
    val isMedia: Boolean
        get() = mimeType.startsWith("video/") || mimeType.startsWith("audio/")
}

@Serializable
data class HistoryData(val items: List<HistoryItem> = emptyList())
