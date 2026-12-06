package com.github.kusl.seal

import android.app.Application
import com.github.kusl.seal.data.CookieStore
import com.github.kusl.seal.data.HistoryRepository
import com.github.kusl.seal.data.SettingsRepository
import com.github.kusl.seal.download.DownloadManager
import com.github.kusl.seal.download.Notifications
import com.github.kusl.seal.storage.OutputStore
import com.github.kusl.seal.ytdlp.YtDlpRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** The app's singletons, created once in [SealApp]. Plain constructor wiring, no DI framework. */
class AppContainer(private val app: Application) {

    /** Lives as long as the process. Work that must outlive a screen runs here. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings = SettingsRepository(app, scope)
    val history = HistoryRepository(app, scope)
    val cookies = CookieStore(app, scope)
    val runtime = YtDlpRuntime(app, scope)
    val outputStore = OutputStore(app)
    val downloads = DownloadManager(app, scope, settings, history, cookies, runtime, outputStore)

    /** Links shared to Seal from other apps, waiting for the UI to pick them up. */
    val sharedLinks = Channel<String>(Channel.CONFLATED)

    fun start() {
        Notifications.createChannels(app)
        runtime.initialize()
        downloads.cleanUpLeftovers()
        scope.launch { settings.state.collect { CrashReporting.enabled = it.crashReports } }
        scope.launch { runtime.autoUpdateIfDue(settings) }
    }
}
