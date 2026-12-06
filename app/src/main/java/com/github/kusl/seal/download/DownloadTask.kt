package com.github.kusl.seal.download

import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.data.SavedFile

/** What to download. Everything except [url] and [kind] is optional. */
data class DownloadRequest(
    val url: String,
    val kind: MediaKind,
    /** A yt-dlp `-f` selector picked on the format sheet; null means "use my settings". */
    val formatSelector: String? = null,
    /** Download every entry when [url] points at a playlist, instead of passing `--no-playlist`. */
    val wholePlaylist: Boolean = false,
    val title: String? = null,
    val uploader: String? = null,
    val thumbnailUrl: String? = null,
    /** Folder inside the save location, used for entries picked from a playlist. */
    val subfolder: String? = null,
)

enum class TaskState {
    QUEUED, STARTING, RUNNING, SAVING, COMPLETED, FAILED, CANCELED;

    val isActive: Boolean
        get() = this == STARTING || this == RUNNING || this == SAVING

    val isFinished: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELED
}

/**
 * One entry in the queue. Instances are immutable; [DownloadManager] replaces them in a single
 * StateFlow, at most a few times per second per task, so the UI never sees a flood of updates.
 */
data class DownloadTask(
    val id: String,
    val request: DownloadRequest,
    val title: String,
    val state: TaskState,
    val createdAt: Long,
    /** 0..1, or null while the size is unknown. */
    val progress: Float? = null,
    val speed: String? = null,
    val eta: String? = null,
    val lastLine: String = "",
    val log: List<String> = emptyList(),
    val error: String? = null,
    val files: List<SavedFile> = emptyList(),
)
