package com.github.kusl.seal

import android.app.Application
import android.os.StrictMode

class SealApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        // First, so a crash during start-up is reported too.
        CrashReporting.init(this)
        if (BuildConfig.DEBUG) {
            // Logs disk and network access on the main thread, the cause of the old app's freezes.
            StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.Builder().detectAll().penaltyLog().build())
            StrictMode.setVmPolicy(StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().penaltyLog().build())
        }
        container = AppContainer(this)
        container.start()
    }
}
