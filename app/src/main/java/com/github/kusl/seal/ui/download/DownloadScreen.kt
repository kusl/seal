package com.github.kusl.seal.ui.download

import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.kusl.seal.R
import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.ui.components.Thumbnail
import com.github.kusl.seal.util.Formatting
import com.github.kusl.seal.ytdlp.FormatOption
import com.github.kusl.seal.ytdlp.FormatOptions
import com.github.kusl.seal.ytdlp.MediaInfo
import com.github.kusl.seal.ytdlp.PlaylistEntry
import com.github.kusl.seal.ytdlp.YtDlpRuntime

/** Everything the Download tab can do, so the screen itself holds no logic and is easy to test. */
data class DownloadActions(
    val onUrlChange: (String) -> Unit = {},
    val onClear: () -> Unit = {},
    val onFetch: () -> Unit = {},
    val onCancelFetch: () -> Unit = {},
    val onQuickDownload: (MediaKind) -> Unit = {},
    val onKindChange: (MediaKind) -> Unit = {},
    val onFormatChange: (FormatOption?) -> Unit = {},
    val onToggleEntry: (String) -> Unit = {},
    val onSelectAll: (Boolean) -> Unit = {},
    val onDownload: () -> Unit = {},
    val onDownloadWholePlaylist: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadScreen(
    state: DownloadUiState,
    runtimeState: YtDlpRuntime.State,
    ytDlpUpdating: Boolean,
    actions: DownloadActions,
    modifier: Modifier = Modifier,
) {
    var showFormats by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val loaded = (state.fetch as? FetchState.Loaded)?.info

    Column(modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.app_name)) })
        RuntimeBanner(runtimeState, ytDlpUpdating)
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "input") {
                UrlInput(
                    url = state.url,
                    busy = state.fetch == FetchState.Loading,
                    onUrlChange = actions.onUrlChange,
                    onPaste = { readClipboard(context)?.let(actions.onUrlChange) },
                    onClear = actions.onClear,
                    onFetch = actions.onFetch,
                    onQuickDownload = actions.onQuickDownload,
                    modifier = Modifier.contentWidth(),
                )
            }
            when (val fetch = state.fetch) {
                FetchState.Idle -> item(key = "hint") {
                    Text(
                        text = stringResource(R.string.download_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.contentWidth(),
                    )
                }
                FetchState.Loading -> item(key = "loading") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.contentWidth(),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                        Text(
                            text = stringResource(R.string.download_fetching),
                            modifier = Modifier
                                .padding(start = 16.dp)
                                .weight(1f),
                        )
                        TextButton(onClick = actions.onCancelFetch) { Text(stringResource(R.string.action_cancel)) }
                    }
                }
                is FetchState.Failed -> item(key = "error") {
                    ErrorCard(fetch.message, onRetry = actions.onFetch, modifier = Modifier.contentWidth())
                }
                is FetchState.Loaded -> {
                    item(key = "details") {
                        DetailsCard(
                            info = fetch.info,
                            state = state,
                            actions = actions,
                            onPickFormat = { showFormats = true },
                            modifier = Modifier.contentWidth(),
                        )
                    }
                    val entries = fetch.info.entries
                    if (entries != null) {
                        // Index in the key: some playlists list the same video twice.
                        itemsIndexed(entries, key = { index, entry -> "entry-$index-${entry.id}" }) { _, entry ->
                            EntryRow(
                                entry = entry,
                                checked = entry.id in state.selectedEntries,
                                onToggle = { actions.onToggleEntry(entry.id) },
                                modifier = Modifier.contentWidth(),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFormats && loaded != null && !loaded.isPlaylist) {
        FormatSheet(
            options = FormatOptions.forKind(loaded.formats, state.kind),
            selected = state.format,
            onSelect = {
                actions.onFormatChange(it)
                showFormats = false
            },
            onDismiss = { showFormats = false },
        )
    }
}

private fun Modifier.contentWidth(): Modifier = this
    .widthIn(max = 840.dp)
    .fillMaxWidth()

private fun readClipboard(context: Context): String? {
    val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return null
    return clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
}

@Composable
private fun RuntimeBanner(state: YtDlpRuntime.State, updating: Boolean) {
    val message = when {
        state is YtDlpRuntime.State.Initializing -> stringResource(R.string.runtime_preparing)
        state is YtDlpRuntime.State.Failed -> stringResource(R.string.runtime_failed, state.message)
        updating -> stringResource(R.string.runtime_updating)
        else -> return
    }
    Column(Modifier.fillMaxWidth()) {
        if (state !is YtDlpRuntime.State.Failed) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = if (state is YtDlpRuntime.State.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun UrlInput(
    url: String,
    busy: Boolean,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClear: () -> Unit,
    onFetch: () -> Unit,
    onQuickDownload: (MediaKind) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = url,
            onValueChange = onUrlChange,
            label = { Text(stringResource(R.string.download_url_label)) },
            placeholder = { Text("https://") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { onFetch() }),
            trailingIcon = {
                if (url.isEmpty()) {
                    IconButton(onClick = onPaste) {
                        Icon(painterResource(R.drawable.ic_content_paste), stringResource(R.string.action_paste))
                    }
                } else {
                    IconButton(onClick = onClear) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_clear))
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        )
        val canStart = url.isNotBlank() && !busy
        Button(onClick = onFetch, enabled = canStart, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_search), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.download_get_info))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { onQuickDownload(MediaKind.VIDEO) },
                enabled = canStart,
                modifier = Modifier.weight(1f),
            ) {
                Icon(painterResource(R.drawable.ic_movie), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.download_quick_video), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            FilledTonalButton(
                onClick = { onQuickDownload(MediaKind.AUDIO) },
                enabled = canStart,
                modifier = Modifier.weight(1f),
            ) {
                Icon(painterResource(R.drawable.ic_music_note), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.download_quick_audio), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = modifier,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.download_fetch_failed),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(text = message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
        }
    }
}

@Composable
private fun DetailsCard(
    info: MediaInfo,
    state: DownloadUiState,
    actions: DownloadActions,
    onPickFormat: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(modifier = modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!info.isPlaylist) {
                Thumbnail(
                    url = info.thumbnailUrl,
                    placeholder = R.drawable.ic_movie,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f),
                )
            }
            Text(info.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(
                info.uploader,
                Formatting.duration(info.durationSeconds),
                info.entries?.let { pluralStringResource(R.plurals.playlist_count, it.size, it.size) },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = state.kind == MediaKind.VIDEO,
                    onClick = { actions.onKindChange(MediaKind.VIDEO) },
                    label = { Text(stringResource(R.string.kind_video)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_movie), null, Modifier.size(18.dp)) },
                )
                FilterChip(
                    selected = state.kind == MediaKind.AUDIO,
                    onClick = { actions.onKindChange(MediaKind.AUDIO) },
                    label = { Text(stringResource(R.string.kind_audio)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_music_note), null, Modifier.size(18.dp)) },
                )
            }

            val entries = info.entries
            if (entries == null) {
                if (info.formats.isNotEmpty()) {
                    OutlinedButton(onClick = onPickFormat, modifier = Modifier.fillMaxWidth()) {
                        Icon(painterResource(R.drawable.ic_tune), contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = state.format?.let { stringResource(R.string.format_selected, it.title) }
                                ?: stringResource(R.string.format_auto),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Button(onClick = actions.onDownload, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.action_download))
                }
            } else {
                val downloadable = entries.count { it.url != null }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.playlist_selected, state.selectedEntries.size, downloadable),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { actions.onSelectAll(state.selectedEntries.size < downloadable) }) {
                        Text(
                            stringResource(
                                if (state.selectedEntries.size < downloadable) R.string.action_select_all else R.string.action_select_none,
                            ),
                        )
                    }
                }
                Button(
                    onClick = actions.onDownload,
                    enabled = state.selectedEntries.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(painterResource(R.drawable.ic_download), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(pluralStringResource(R.plurals.download_selected, state.selectedEntries.size, state.selectedEntries.size))
                }
                TextButton(onClick = actions.onDownloadWholePlaylist, modifier = Modifier.fillMaxWidth()) {
                    Icon(painterResource(R.drawable.ic_playlist_play), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.playlist_download_whole))
                }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: PlaylistEntry, checked: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val enabled = entry.url != null
    ListItem(
        headlineContent = { Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            val meta = if (enabled) {
                listOfNotNull(entry.uploader, Formatting.duration(entry.durationSeconds)).joinToString(" · ")
            } else {
                stringResource(R.string.playlist_entry_unavailable)
            }
            if (meta.isNotEmpty()) Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = checked, onCheckedChange = null, enabled = enabled)
                Thumbnail(
                    url = entry.thumbnailUrl,
                    placeholder = R.drawable.ic_movie,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .width(80.dp)
                        .height(45.dp),
                )
            }
        },
        modifier = modifier.toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() }),
    )
}
