package com.github.kusl.seal

import android.content.Context
import io.sentry.android.core.SentryAndroid

/**
 * Sentry crash and freeze (ANR) reports for release builds. The "Send crash reports" setting is
 * applied in [io.sentry.SentryOptions.BeforeSendCallback], so turning it off drops events on the
 * device and nothing is sent. Debug builds never start Sentry.
 */
object CrashReporting {

    @Volatile
    var enabled: Boolean = true

    fun init(context: Context) {
        if (BuildConfig.DEBUG || BuildConfig.SENTRY_DSN.isBlank()) return
        SentryAndroid.init(context) { options ->
            options.dsn = BuildConfig.SENTRY_DSN
            options.isAnrEnabled = true
            options.isAttachThreads = true
            options.setBeforeSend { event, _ -> if (enabled) event else null }
        }
    }
}
