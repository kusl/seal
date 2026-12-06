package com.github.kusl.seal.download

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.github.kusl.seal.SealApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps the process alive while downloads run, with one ongoing notification. It holds no download
 * logic: it only watches [DownloadManager.tasks] and stops itself when nothing is active.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastStartId = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val manager = (application as SealApp).container.downloads
        enterForeground(manager.tasks.value)
        wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Seal:downloads")
            .apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        scope.launch {
            // A once-a-second check is simpler than reacting to every change and can't miss one.
            while (true) {
                val tasks = manager.tasks.value
                if (tasks.none { it.state.isActive || it.state == TaskState.QUEUED }) {
                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    // Does nothing if a newer start request arrived; the next pass re-enters the foreground.
                    stopSelf(lastStartId)
                } else {
                    enterForeground(tasks)
                }
                delay(CHECK_INTERVAL_MS)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        // Every startForegroundService() call must be answered with startForeground().
        enterForeground((application as SealApp).container.downloads.tasks.value)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    private fun enterForeground(tasks: List<DownloadTask>) {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, Notifications.SERVICE_NOTIFICATION_ID, Notifications.progress(this, tasks), type)
    }

    companion object {
        private const val TAG = "DownloadService"
        private const val CHECK_INTERVAL_MS = 1_000L
        private const val WAKE_LOCK_TIMEOUT_MS = 6L * 60 * 60 * 1000

        /** Safe to call often; Android may refuse when the app is in the background, which is logged. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java))
            } catch (e: Exception) {
                Log.w(TAG, "Could not start the download service", e)
            }
        }
    }
}
