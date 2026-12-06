package com.github.kusl.seal.download

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.github.kusl.seal.MainActivity
import com.github.kusl.seal.R
import com.github.kusl.seal.data.SavedFile
import com.github.kusl.seal.storage.FileActions
import kotlin.math.roundToInt

object Notifications {
    private const val CHANNEL_PROGRESS = "downloads"
    private const val CHANNEL_RESULTS = "results"
    const val SERVICE_NOTIFICATION_ID = 1

    fun createChannels(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_PROGRESS, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(context.getString(R.string.channel_progress))
                .setShowBadge(false)
                .build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_RESULTS, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.channel_results))
                .build(),
        )
    }

    /** The ongoing notification of [DownloadService]. */
    fun progress(context: Context, tasks: List<DownloadTask>): Notification {
        val active = tasks.filter { it.state.isActive }
        val queued = tasks.count { it.state == TaskState.QUEUED }
        val known = active.mapNotNull { it.progress }
        val title = when (active.size) {
            0 -> context.getString(R.string.notification_preparing)
            1 -> active.first().title
            else -> context.resources.getQuantityString(R.plurals.notification_downloading, active.size, active.size)
        }
        val text = if (queued > 0) context.resources.getQuantityString(R.plurals.notification_waiting, queued, queued) else null
        return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openApp(context))
            .apply {
                if (known.isEmpty() || known.size < active.size) setProgress(0, 0, true)
                else setProgress(100, (known.average() * 100).roundToInt(), false)
            }
            .build()
    }

    fun completed(context: Context, task: DownloadTask, files: List<SavedFile>) {
        val primary = files.firstOrNull { it.isMedia } ?: files.firstOrNull() ?: return
        val open = PendingIntent.getActivity(
            context,
            task.id.hashCode(),
            FileActions.viewIntent(context, primary),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        post(
            context,
            task.id.hashCode(),
            NotificationCompat.Builder(context, CHANNEL_RESULTS)
                .setSmallIcon(R.drawable.ic_check_circle)
                .setContentTitle(context.getString(R.string.notification_done))
                .setContentText(task.title)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    fun failed(context: Context, task: DownloadTask, message: String) {
        post(
            context,
            task.id.hashCode(),
            NotificationCompat.Builder(context, CHANNEL_RESULTS)
                .setSmallIcon(R.drawable.ic_error)
                .setContentTitle(context.getString(R.string.notification_failed, task.title))
                .setContentText(message)
                .setStyle(NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build(),
        )
    }

    @SuppressLint("MissingPermission") // Checked right here.
    private fun post(context: Context, id: Int, notification: Notification) {
        val allowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        if (allowed) NotificationManagerCompat.from(context).notify(id, notification)
    }

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_QUEUE, true)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
