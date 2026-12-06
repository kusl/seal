package com.github.kusl.seal.ui.download

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.kusl.seal.AppContainer
import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.download.DownloadRequest
import com.github.kusl.seal.storage.WorkFiles
import com.github.kusl.seal.util.UrlExtractor
import com.github.kusl.seal.ytdlp.CommandEnvironment
import com.github.kusl.seal.ytdlp.FormatOption
import com.github.kusl.seal.ytdlp.MediaInfo
import com.github.kusl.seal.ytdlp.YtDlpOutput
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface FetchState {
    data object Idle : FetchState
    data object Loading : FetchState
    data class Loaded(val info: MediaInfo) : FetchState
    data class Failed(val message: String) : FetchState
}

data class DownloadUiState(
    val url: String = "",
    val fetch: FetchState = FetchState.Idle,
    val kind: MediaKind = MediaKind.VIDEO,
    /** Null means "best match for my settings". */
    val format: FormatOption? = null,
    /** Ids of the playlist entries that are ticked. */
    val selectedEntries: Set<String> = emptySet(),
)

sealed interface DownloadEvent {
    data class Queued(val count: Int) : DownloadEvent
}

class DownloadViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(DownloadUiState(kind = container.settings.state.value.defaultKind))
    val state: StateFlow<DownloadUiState> = _state.asStateFlow()

    private val _events = Channel<DownloadEvent>(Channel.BUFFERED)
    val events: Flow<DownloadEvent> = _events.receiveAsFlow()

    private var fetchJob: Job? = null
    private var fetchProcessId: String? = null

    init {
        viewModelScope.launch {
            // The stored choice arrives a moment after start-up; adopt it if the user hasn't picked yet.
            val stored = container.settings.current().defaultKind
            _state.update { if (it.fetch == FetchState.Idle) it.copy(kind = stored) else it }
        }
    }

    fun onUrlChange(text: String) {
        _state.update { it.copy(url = text) }
    }

    /** A link shared from another app: fill it in and read its details right away. */
    fun onShared(text: String) {
        _state.update { it.copy(url = UrlExtractor.firstUrl(text) ?: text.trim()) }
        fetch()
    }

    fun fetch() {
        val url = currentUrl() ?: return
        cancelFetch()
        val processId = UUID.randomUUID().toString()
        fetchProcessId = processId
        _state.update { it.copy(url = url, fetch = FetchState.Loading, format = null, selectedEntries = emptySet()) }
        fetchJob = viewModelScope.launch {
            val result = try {
                val settings = container.settings.current()
                val env = CommandEnvironment(
                    outputDir = "",
                    tempDir = "",
                    cookiesFile = container.cookies.file.takeIf { settings.useCookies && container.cookies.available.value }?.absolutePath,
                )
                val info = container.runtime.fetchInfo(url, settings, env, processId)
                FetchState.Loaded(info)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                FetchState.Failed(YtDlpOutput.errorSummary(e.message).ifBlank { e.javaClass.simpleName })
            }
            _state.update {
                it.copy(
                    fetch = result,
                    selectedEntries = (result as? FetchState.Loaded)?.info?.entries
                        ?.filter { entry -> entry.url != null }?.map { entry -> entry.id }?.toSet()
                        .orEmpty(),
                )
            }
        }
    }

    fun cancelFetch() {
        fetchProcessId?.let(container.runtime::cancelProcess)
        fetchProcessId = null
        fetchJob?.cancel()
        fetchJob = null
        _state.update { if (it.fetch == FetchState.Loading) it.copy(fetch = FetchState.Idle) else it }
    }

    fun clear() {
        cancelFetch()
        _state.update { it.copy(url = "", fetch = FetchState.Idle, format = null, selectedEntries = emptySet()) }
    }

    fun selectKind(kind: MediaKind) {
        _state.update { it.copy(kind = kind, format = null) }
        container.settings.edit { it.copy(defaultKind = kind) }
    }

    fun selectFormat(option: FormatOption?) {
        _state.update { it.copy(format = option) }
    }

    fun toggleEntry(id: String) {
        _state.update { it.copy(selectedEntries = if (id in it.selectedEntries) it.selectedEntries - id else it.selectedEntries + id) }
    }

    fun selectAll(select: Boolean) {
        val entries = (state.value.fetch as? FetchState.Loaded)?.info?.entries ?: return
        _state.update { state ->
            state.copy(selectedEntries = if (select) entries.filter { it.url != null }.map { it.id }.toSet() else emptySet())
        }
    }

    /** Downloads straight from the link with the settings' defaults, without reading details first. */
    fun quickDownload(kind: MediaKind) {
        val url = currentUrl() ?: return
        val wholePlaylist = container.settings.state.value.preferPlaylist
        enqueue(listOf(DownloadRequest(url = url, kind = kind, wholePlaylist = wholePlaylist)))
    }

    /** Downloads what the details card shows: the video, or the ticked playlist entries. */
    fun download() {
        val current = state.value
        val info = (current.fetch as? FetchState.Loaded)?.info ?: return
        val entries = info.entries
        val requests = if (entries == null) {
            listOf(
                DownloadRequest(
                    url = info.url.ifBlank { current.url },
                    kind = current.kind,
                    formatSelector = current.format?.selector,
                    title = info.title,
                    uploader = info.uploader,
                    thumbnailUrl = info.thumbnailUrl,
                ),
            )
        } else {
            val folder = WorkFiles.sanitizeFolderName(info.title)
            entries.filter { it.id in current.selectedEntries && it.url != null }.map { entry ->
                DownloadRequest(
                    url = entry.url!!,
                    kind = current.kind,
                    title = entry.title,
                    uploader = entry.uploader ?: info.uploader,
                    thumbnailUrl = entry.thumbnailUrl,
                    subfolder = folder,
                )
            }
        }
        enqueue(requests)
    }

    /** One task for the whole playlist, for sites whose entries can't be downloaded one by one. */
    fun downloadWholePlaylist() {
        val current = state.value
        val info = (current.fetch as? FetchState.Loaded)?.info ?: return
        enqueue(
            listOf(
                DownloadRequest(
                    url = info.url.ifBlank { current.url },
                    kind = current.kind,
                    wholePlaylist = true,
                    title = info.title,
                    uploader = info.uploader,
                    thumbnailUrl = info.thumbnailUrl,
                ),
            ),
        )
    }

    private fun enqueue(requests: List<DownloadRequest>) {
        if (requests.isEmpty()) return
        container.downloads.enqueue(requests)
        _events.trySend(DownloadEvent.Queued(requests.size))
    }

    private fun currentUrl(): String? {
        val text = state.value.url
        return (UrlExtractor.firstUrl(text) ?: text.trim()).takeIf { it.isNotBlank() }
    }

    override fun onCleared() {
        fetchProcessId?.let(container.runtime::cancelProcess)
    }
}
