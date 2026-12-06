package com.github.kusl.seal.ui

import android.app.Application
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.download.DownloadRequest
import com.github.kusl.seal.download.DownloadTask
import com.github.kusl.seal.download.TaskState
import com.github.kusl.seal.ui.download.DownloadActions
import com.github.kusl.seal.ui.download.DownloadScreen
import com.github.kusl.seal.ui.download.DownloadUiState
import com.github.kusl.seal.ui.queue.QueueActions
import com.github.kusl.seal.ui.queue.QueueScreen
import com.github.kusl.seal.ui.theme.SealTheme
import com.github.kusl.seal.ytdlp.YtDlpRuntime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// A plain Application keeps SealApp (Sentry, yt-dlp unpacking) out of these screen tests.
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class ScreensTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `download buttons follow the link field`() {
        var fetched = 0
        var url by mutableStateOf("")
        compose.setContent {
            SealTheme(dynamicColor = false) {
                DownloadScreen(
                    state = DownloadUiState(url = url),
                    runtimeState = YtDlpRuntime.State.Ready("2026.12.01"),
                    ytDlpUpdating = false,
                    actions = DownloadActions(onFetch = { fetched++ }),
                )
            }
        }
        compose.onNodeWithText("Get info").assertIsNotEnabled()

        url = "https://example.com/v"
        compose.waitForIdle()
        compose.onNodeWithText("Get info").assertIsEnabled().performClick()
        assertEquals(1, fetched)
    }

    @Test
    fun `the queue shows progress and cancels`() {
        var canceled: String? = null
        val task = DownloadTask(
            id = "t1",
            request = DownloadRequest(url = "https://example.com/v", kind = MediaKind.VIDEO),
            title = "Test video",
            state = TaskState.RUNNING,
            createdAt = 0,
            progress = 0.42f,
            speed = "1.0MiB/s",
            eta = "00:10",
        )
        compose.setContent {
            SealTheme(dynamicColor = false) {
                QueueScreen(tasks = listOf(task), actions = QueueActions(onCancel = { canceled = it }))
            }
        }
        compose.onNodeWithText("Test video").assertIsDisplayed()
        compose.onNodeWithText("42% · 1.0MiB/s · 00:10 left").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cancel").performClick()
        assertEquals("t1", canceled)
    }

    @Test
    fun `navigation shows every tab`() {
        compose.setContent {
            SealTheme(dynamicColor = false) {
                AdaptiveNavigation(
                    selected = Tab.DOWNLOAD,
                    onSelect = {},
                    activeDownloads = 2,
                    snackbarHostState = SnackbarHostState(),
                ) { Text("content") }
            }
        }
        listOf("Download", "Queue", "History", "Settings").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }
}
