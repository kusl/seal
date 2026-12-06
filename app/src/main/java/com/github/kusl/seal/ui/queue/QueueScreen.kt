package com.github.kusl.seal.ui.queue

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.kusl.seal.R
import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.download.DownloadTask
import com.github.kusl.seal.download.TaskState
import com.github.kusl.seal.ui.components.EmptyState
import com.github.kusl.seal.ui.components.LogText
import com.github.kusl.seal.ui.components.Thumbnail
import com.github.kusl.seal.util.Formatting

data class QueueActions(
    val onCancel: (String) -> Unit = {},
    val onRetry: (String) -> Unit = {},
    val onRemove: (String) -> Unit = {},
    val onOpen: (DownloadTask) -> Unit = {},
    val onShare: (DownloadTask) -> Unit = {},
    val onClearFinished: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueScreen(tasks: List<DownloadTask>, actions: QueueActions, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.tab_queue)) },
            actions = {
                IconButton(onClick = actions.onClearFinished, enabled = tasks.any { it.state.isFinished }) {
                    Icon(painterResource(R.drawable.ic_clear_all), stringResource(R.string.queue_clear_finished))
                }
            },
        )
        if (tasks.isEmpty()) {
            EmptyState(
                icon = R.drawable.ic_downloading,
                title = stringResource(R.string.queue_empty_title),
                body = stringResource(R.string.queue_empty_body),
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Newest first; keys keep each card's expanded log state while others update.
                items(tasks.asReversed(), key = { it.id }) { task ->
                    TaskCard(
                        task = task,
                        actions = actions,
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun TaskCard(task: DownloadTask, actions: QueueActions, modifier: Modifier = Modifier) {
    var showLog by rememberSaveable(task.id) { mutableStateOf(false) }
    val context = LocalContext.current
    Card(modifier.animateContentSize()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Thumbnail(
                    url = task.request.thumbnailUrl,
                    placeholder = if (task.request.kind == MediaKind.AUDIO) R.drawable.ic_music_note else R.drawable.ic_movie,
                    modifier = Modifier
                        .width(96.dp)
                        .height(54.dp),
                )
                Column(
                    Modifier
                        .padding(start = 12.dp)
                        .weight(1f),
                ) {
                    Text(task.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        text = statusText(task),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (task.state == TaskState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (task.state == TaskState.FAILED) 6 else 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when (task.state) {
                TaskState.RUNNING -> {
                    val progress = task.progress
                    if (progress != null) {
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                TaskState.STARTING, TaskState.SAVING -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                else -> Unit
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (task.log.isNotEmpty()) {
                    TextButton(onClick = { showLog = !showLog }) {
                        Icon(
                            painterResource(if (showLog) R.drawable.ic_keyboard_arrow_up else R.drawable.ic_article),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(if (showLog) R.string.queue_hide_log else R.string.queue_show_log))
                    }
                }
                Spacer(Modifier.weight(1f))
                when (task.state) {
                    TaskState.QUEUED, TaskState.STARTING, TaskState.RUNNING -> ActionButton(R.drawable.ic_stop_circle, R.string.action_cancel) {
                        actions.onCancel(task.id)
                    }
                    TaskState.SAVING -> Unit
                    TaskState.COMPLETED -> {
                        ActionButton(R.drawable.ic_share, R.string.action_share) { actions.onShare(task) }
                        ActionButton(R.drawable.ic_open_in_new, R.string.action_open) { actions.onOpen(task) }
                        ActionButton(R.drawable.ic_close, R.string.action_remove) { actions.onRemove(task.id) }
                    }
                    TaskState.FAILED, TaskState.CANCELED -> {
                        ActionButton(R.drawable.ic_refresh, R.string.action_retry) { actions.onRetry(task.id) }
                        ActionButton(R.drawable.ic_close, R.string.action_remove) { actions.onRemove(task.id) }
                    }
                }
            }
            if (showLog) {
                LogText(task.log)
                TextButton(onClick = {
                    context.getSystemService(ClipboardManager::class.java)
                        ?.setPrimaryClip(ClipData.newPlainText("yt-dlp log", task.log.joinToString("\n")))
                }) {
                    Icon(painterResource(R.drawable.ic_content_copy), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.queue_copy_log))
                }
            }
        }
    }
}

@Composable
private fun ActionButton(icon: Int, label: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(painterResource(icon), contentDescription = stringResource(label))
    }
}

@Composable
private fun statusText(task: DownloadTask): String = when (task.state) {
    TaskState.QUEUED -> stringResource(R.string.status_queued)
    TaskState.STARTING -> stringResource(R.string.status_starting)
    TaskState.RUNNING -> {
        val parts = listOfNotNull(
            task.progress?.let { "${(it * 100).toInt()}%" },
            task.speed,
            task.eta?.let { stringResource(R.string.status_eta, it) },
        )
        if (parts.isNotEmpty()) parts.joinToString(" · ") else task.lastLine.ifBlank { stringResource(R.string.status_running) }
    }
    TaskState.SAVING -> stringResource(R.string.status_saving)
    TaskState.COMPLETED -> listOfNotNull(
        stringResource(R.string.status_completed),
        Formatting.bytes(task.files.sumOf { it.sizeBytes }),
    ).joinToString(" · ")
    TaskState.FAILED -> task.error ?: stringResource(R.string.status_failed)
    TaskState.CANCELED -> stringResource(R.string.status_canceled)
}
