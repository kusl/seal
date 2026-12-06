package com.github.kusl.seal.ytdlp

import android.content.Context
import android.util.Log
import com.github.kusl.seal.data.Settings
import com.github.kusl.seal.data.SettingsRepository
import com.github.kusl.seal.data.YtDlpChannel
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Owns the bundled yt-dlp: unpacking it on first launch, updating it, and making sure nothing
 * runs yt-dlp while its script is being replaced. Every call into youtubedl-android that touches
 * disk or the network happens on [Dispatchers.IO], never on the main thread.
 */
class YtDlpRuntime(private val context: Context, private val scope: CoroutineScope) {

    sealed interface State {
        data object Initializing : State
        data class Ready(val version: String?) : State
        data class Failed(val message: String) : State
    }

    sealed interface UpdateResult {
        data class Updated(val version: String?) : UpdateResult
        data class UpToDate(val version: String?) : UpdateResult
        data object Busy : UpdateResult
        data class Failed(val message: String) : UpdateResult
    }

    private val _state = MutableStateFlow<State>(State.Initializing)
    val state: StateFlow<State> = _state.asStateFlow()

    private val _updating = MutableStateFlow(false)
    val updating: StateFlow<Boolean> = _updating.asStateFlow()

    private val _lastUpdateResult = MutableStateFlow<UpdateResult?>(null)
    val lastUpdateResult: StateFlow<UpdateResult?> = _lastUpdateResult.asStateFlow()

    @Volatile
    var aria2cAvailable: Boolean = false
        private set

    private val updateLock = Mutex()
    private val runningCommands = AtomicInteger(0)

    fun initialize() {
        scope.launch(Dispatchers.IO) {
            _state.value = try {
                // First launch unpacks Python (tens of MB); later launches return almost at once.
                YoutubeDL.init(context)
                FFmpeg.init(context)
                aria2cAvailable = runCatching { Aria2c.init(context) }
                    .onFailure { Log.w(TAG, "aria2c is unavailable", it) }
                    .isSuccess
                State.Ready(YoutubeDL.version(context))
            } catch (e: Exception) {
                Log.e(TAG, "yt-dlp failed to initialize", e)
                State.Failed(e.message ?: e.javaClass.simpleName)
            }
        }
    }

    /** Suspends until yt-dlp is unpacked. Throws if that failed. */
    suspend fun awaitReady() {
        val ready = state.first { it !is State.Initializing }
        if (ready is State.Failed) throw IllegalStateException(ready.message)
    }

    /** Runs [block] (which calls yt-dlp) once no update is replacing the yt-dlp script. */
    suspend fun <T> withYtDlp(block: suspend () -> T): T {
        awaitReady()
        updateLock.withLock { runningCommands.incrementAndGet() }
        try {
            return block()
        } finally {
            runningCommands.decrementAndGet()
        }
    }

    /** Reads a link's metadata. Cancel it from another coroutine with [cancelProcess]. */
    suspend fun fetchInfo(url: String, settings: Settings, env: CommandEnvironment, processId: String = UUID.randomUUID().toString()): MediaInfo =
        withContext(Dispatchers.IO) {
            withYtDlp {
                val request = YoutubeDLRequest(url).addCommands(CommandBuilder.info(settings, env))
                val response = YoutubeDL.execute(request, processId, null)
                MediaInfoParser.parse(response.out)
            }
        }

    fun cancelProcess(processId: String) {
        scope.launch(Dispatchers.IO) { runCatching { YoutubeDL.destroyProcessById(processId) } }
    }

    suspend fun update(channel: YtDlpChannel): UpdateResult = withContext(Dispatchers.IO) {
        val result = try {
            awaitReady()
            updateLock.withLock {
                // Replacing the script under a running download would break that download.
                if (runningCommands.get() > 0) return@withLock UpdateResult.Busy
                _updating.value = true
                try {
                    val libraryChannel = when (channel) {
                        YtDlpChannel.STABLE -> YoutubeDL.UpdateChannel.STABLE
                        YtDlpChannel.NIGHTLY -> YoutubeDL.UpdateChannel.NIGHTLY
                        YtDlpChannel.MASTER -> YoutubeDL.UpdateChannel.MASTER
                    }
                    val status = YoutubeDL.updateYoutubeDL(context, libraryChannel)
                    val version = YoutubeDL.version(context)
                    _state.value = State.Ready(version)
                    if (status == YoutubeDL.UpdateStatus.DONE) UpdateResult.Updated(version)
                    else UpdateResult.UpToDate(version)
                } finally {
                    _updating.value = false
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "yt-dlp update failed", e)
            UpdateResult.Failed(e.message ?: e.javaClass.simpleName)
        }
        _lastUpdateResult.value = result
        result
    }

    /** Updates yt-dlp at most once a day when the setting is on. The bundled copy ages fast. */
    suspend fun autoUpdateIfDue(settings: SettingsRepository) {
        val current = settings.current()
        if (!current.autoUpdateYtDlp) return
        val now = System.currentTimeMillis()
        if (now - current.lastYtDlpUpdateCheck < AUTO_UPDATE_INTERVAL_MS) return
        val result = update(current.ytDlpChannel)
        if (result is UpdateResult.Updated || result is UpdateResult.UpToDate) {
            settings.update { it.copy(lastYtDlpUpdateCheck = now) }
        }
    }

    private companion object {
        const val TAG = "YtDlpRuntime"
        const val AUTO_UPDATE_INTERVAL_MS = 24L * 60 * 60 * 1000
    }
}
