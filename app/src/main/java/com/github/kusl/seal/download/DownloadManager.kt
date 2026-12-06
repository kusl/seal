package com.github.kusl.seal.download

import android.content.Context
import android.util.Log
import com.github.kusl.seal.R
import com.github.kusl.seal.data.CookieStore
import com.github.kusl.seal.data.HistoryItem
import com.github.kusl.seal.data.HistoryRepository
import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.data.Settings
import com.github.kusl.seal.data.SettingsRepository
import com.github.kusl.seal.storage.OutputStore
import com.github.kusl.seal.storage.WorkFiles
import com.github.kusl.seal.ytdlp.CommandBuilder
import com.github.kusl.seal.ytdlp.CommandEnvironment
import com.github.kusl.seal.ytdlp.YtDlpOutput
import com.github.kusl.seal.ytdlp.YtDlpRuntime
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/**
 * The download queue. All state lives in one [StateFlow] of immutable [DownloadTask]s that any
 * thread may update atomically; the UI only reads it. yt-dlp runs on [Dispatchers.IO], its
 * progress callback is throttled, and nothing here touches the main thread.
 */
class DownloadManager(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
    private val history: HistoryRepository,
    private val cookies: CookieStore,
    private val runtime: YtDlpRuntime,
    private val store: OutputStore,
) {
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private val jobs = ConcurrentHashMap<String, Job>()
    private val scheduleLock = Any()
    private val workRoot: File
        get() = File(context.getExternalFilesDir(null) ?: context.filesDir, "work")

    fun enqueue(requests: List<DownloadRequest>) {
        if (requests.isEmpty()) return
        val now = System.currentTimeMillis()
        val created = requests.map { request ->
            DownloadTask(
                id = UUID.randomUUID().toString(),
                request = request,
                title = request.title ?: request.url,
                state = TaskState.QUEUED,
                createdAt = now,
            )
        }
        _tasks.update { it + created }
        schedule()
    }

    fun cancel(id: String) {
        val task = find(id) ?: return
        when (task.state) {
            TaskState.QUEUED -> updateTask(id) { it.copy(state = TaskState.CANCELED) }
            TaskState.STARTING, TaskState.RUNNING -> {
                runtime.cancelProcess(id)
                jobs[id]?.cancel()
            }
            // Copying out is quick and stopping halfway would leave a broken file behind.
            TaskState.SAVING, TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELED -> Unit
        }
    }

    fun retry(id: String) {
        val task = find(id) ?: return
        if (task.state != TaskState.FAILED && task.state != TaskState.CANCELED) return
        updateTask(id) {
            it.copy(state = TaskState.QUEUED, progress = null, speed = null, eta = null, error = null, lastLine = "", log = emptyList())
        }
        schedule()
    }

    fun remove(id: String) {
        _tasks.update { list -> list.filterNot { it.id == id && !it.state.isActive } }
    }

    fun clearFinished() {
        _tasks.update { list -> list.filterNot { it.state.isFinished } }
    }

    /** Deletes work folders left by a previous process that was killed mid-download. */
    fun cleanUpLeftovers() {
        scope.launch(Dispatchers.IO) {
            if (_tasks.value.isEmpty()) workRoot.deleteRecursively()
        }
    }

    private fun find(id: String) = _tasks.value.firstOrNull { it.id == id }

    private fun updateTask(id: String, transform: (DownloadTask) -> DownloadTask) {
        _tasks.update { list -> list.map { if (it.id == id) transform(it) else it } }
    }

    /** Starts queued tasks until the concurrency limit is reached. */
    private fun schedule() {
        var anyActive = false
        synchronized(scheduleLock) {
            val limit = settings.state.value.maxConcurrentDownloads.coerceIn(1, 5)
            var active = _tasks.value.count { it.state.isActive }
            for (task in _tasks.value) {
                if (active >= limit) break
                if (task.state != TaskState.QUEUED) continue
                updateTask(task.id) { it.copy(state = TaskState.STARTING) }
                active++
                jobs[task.id] = scope.launch(Dispatchers.IO) {
                    try {
                        run(task.id)
                    } finally {
                        // remove(key, value): a retry may already have registered a newer job.
                        jobs.remove(task.id, coroutineContext.job)
                        schedule()
                    }
                }
            }
            anyActive = active > 0
        }
        if (anyActive) DownloadService.start(context)
    }

    private suspend fun run(id: String) {
        val task = find(id) ?: return
        val request = task.request
        // A fresh folder per attempt, so a retry never shares files with a run still cleaning up.
        val workDir = File(workRoot, UUID.randomUUID().toString())
        val outputDir = File(workDir, "out")
        val tempDir = File(workDir, "tmp")
        val log = LogBuffer(LOG_LINES)
        try {
            outputDir.mkdirs()
            tempDir.mkdirs()
            val current = settings.current()
            val env = CommandEnvironment(
                outputDir = outputDir.absolutePath,
                tempDir = tempDir.absolutePath,
                cookiesFile = cookies.file.takeIf { current.useCookies && it.isFile }?.absolutePath,
                aria2cAvailable = runtime.aria2cAvailable,
            )
            val arguments = CommandBuilder.download(request, current, env)
            runtime.withYtDlp {
                updateTask(id) { it.copy(state = TaskState.RUNNING, lastLine = context.getString(R.string.status_starting)) }
                execute(id, request, arguments, log, current)
            }

            updateTask(id) { it.copy(state = TaskState.SAVING, progress = null, speed = null, eta = null, log = log.snapshot()) }
            val outputs = WorkFiles.collectOutputs(outputDir)
            if (outputs.isEmpty()) throw IllegalStateException(context.getString(R.string.error_no_output))
            val target = OutputStore.Target(
                customFolderUri = current.customFolderUri,
                subfolders = listOfNotNull(
                    "Audio".takeIf { request.kind == MediaKind.AUDIO && current.audioSubfolder },
                    request.subfolder?.takeIf { current.playlistSubfolder }?.let { WorkFiles.sanitizeFolderName(it) },
                ),
            )
            val saved = store.publish(outputs, target, log::add)
            val title = find(id)?.title ?: task.title
            updateTask(id) { it.copy(state = TaskState.COMPLETED, progress = 1f, files = saved, log = log.snapshot()) }
            // The files are saved at this point; history and the notification must not undo that.
            runCatching {
                history.add(
                    HistoryItem(
                        id = id,
                        title = title,
                        uploader = request.uploader,
                        sourceUrl = request.url,
                        thumbnailUrl = request.thumbnailUrl,
                        kind = request.kind,
                        files = saved,
                        completedAt = System.currentTimeMillis(),
                    ),
                )
            }.onFailure { Log.w(TAG, "Could not record $id in history", it) }
            runCatching { find(id)?.let { Notifications.completed(context, it, saved) } }
                .onFailure { Log.w(TAG, "Could not post the completion notification", it) }
        } catch (e: YoutubeDL.CanceledException) {
            updateTask(id) { it.copy(state = TaskState.CANCELED, log = log.snapshot()) }
        } catch (e: CancellationException) {
            updateTask(id) { it.copy(state = TaskState.CANCELED, log = log.snapshot()) }
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Download $id failed", e)
            log.addAll(e.message)
            val message = YtDlpOutput.errorSummary(e.message).ifBlank { e.javaClass.simpleName }
            updateTask(id) { it.copy(state = TaskState.FAILED, error = message, log = log.snapshot()) }
            find(id)?.let { Notifications.failed(context, it, message) }
        } finally {
            workDir.deleteRecursively()
        }
    }

    private fun execute(id: String, request: DownloadRequest, arguments: List<String>, log: LogBuffer, settings: Settings) {
        val throttle = ProgressThrottle(PROGRESS_INTERVAL_MS)
        val ytRequest = YoutubeDLRequest(request.url).addCommands(arguments)
        log.add("yt-dlp " + arguments.joinToString(" ") + " " + request.url)
        try {
            val response = YoutubeDL.execute(ytRequest, id) { percent, _, line ->
                // Runs on youtubedl-android's reader thread for every line yt-dlp prints.
                log.add(line)
                val destination = YtDlpOutput.parseDestination(line)
                if (destination != null && request.title == null) {
                    updateTask(id) { it.copy(title = YtDlpOutput.titleFromPath(destination)) }
                }
                if (throttle.tryAcquire()) {
                    val parsed = YtDlpOutput.parseProgress(line)
                    val value = (parsed?.percent ?: percent).takeIf { it in 0f..100f }?.div(100f)
                    updateTask(id) {
                        it.copy(
                            progress = value ?: it.progress,
                            speed = parsed?.speed ?: it.speed,
                            eta = parsed?.eta ?: it.eta,
                            lastLine = line,
                            log = log.snapshot(),
                        )
                    }
                }
            }
            log.addAll(response.err)
        } catch (e: YoutubeDLException) {
            // A dead SponsorBlock API fails the run after the file is complete; keep the file.
            if (settings.sponsorBlock && YtDlpOutput.isSponsorBlockOutage(e.message)) {
                log.addAll(e.message)
                return
            }
            throw e
        }
    }

    private companion object {
        const val TAG = "DownloadManager"
        const val LOG_LINES = 300
        const val PROGRESS_INTERVAL_MS = 300L
    }
}
