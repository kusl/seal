package com.github.kusl.seal

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.github.kusl.seal.ui.SealAppUi
import com.github.kusl.seal.ui.theme.SealTheme
import com.github.kusl.seal.ui.theme.isDarkTheme
import com.github.kusl.seal.util.UrlExtractor

class MainActivity : ComponentActivity() {

    private val container: AppContainer
        get() = (application as SealApp).container

    /** Bumped whenever a notification asks to show the queue. */
    private val openQueueRequests = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // After a rotation the intent is the same old share; handle it only once.
        if (savedInstanceState == null) handleIntent(intent)

        setContent {
            val settings by container.settings.state.collectAsStateWithLifecycle()
            val dark = isDarkTheme(settings.themeMode)
            LaunchedEffect(dark) {
                // Status and navigation bar icons follow the app theme, not only the system theme.
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            SealTheme(themeMode = settings.themeMode, dynamicColor = settings.dynamicColor) {
                SealAppUi(container = container, openQueueRequests = openQueueRequests.intValue)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra(EXTRA_OPEN_QUEUE, false)) {
            openQueueRequests.intValue++
            return
        }
        if (intent.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: intent.getStringExtra(Intent.EXTRA_SUBJECT)
            val link = UrlExtractor.firstUrl(text) ?: text?.trim()
            if (!link.isNullOrBlank()) container.sharedLinks.trySend(link)
        }
    }

    companion object {
        const val EXTRA_OPEN_QUEUE = "com.github.kusl.seal.OPEN_QUEUE"
    }
}
