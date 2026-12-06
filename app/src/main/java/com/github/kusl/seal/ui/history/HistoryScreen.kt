package com.github.kusl.seal.ui.history

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.github.kusl.seal.R
import com.github.kusl.seal.data.HistoryItem
import com.github.kusl.seal.data.MediaKind
import com.github.kusl.seal.ui.components.ConfirmDialog
import com.github.kusl.seal.ui.components.EmptyState
import com.github.kusl.seal.ui.components.Thumbnail
import com.github.kusl.seal.util.Formatting

data class HistoryActions(
    val onOpen: (HistoryItem) -> Unit = {},
    val onShare: (HistoryItem) -> Unit = {},
    val onCopyLink: (HistoryItem) -> Unit = {},
    val onRemove: (HistoryItem) -> Unit = {},
    val onDeleteFiles: (HistoryItem) -> Unit = {},
    val onClearAll: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(items: List<HistoryItem>, actions: HistoryActions, modifier: Modifier = Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    val shown = remember(items, query) {
        if (query.isBlank()) items
        else items.filter { it.title.contains(query, ignoreCase = true) || it.uploader?.contains(query, ignoreCase = true) == true }
    }

    Column(modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.tab_history)) },
            actions = {
                Box {
                    IconButton(onClick = { menuOpen = true }, enabled = items.isNotEmpty()) {
                        Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.action_more))
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.history_clear)) },
                            onClick = {
                                menuOpen = false
                                confirmClear = true
                            },
                        )
                    }
                }
            },
        )
        if (items.isEmpty()) {
            EmptyState(
                icon = R.drawable.ic_history,
                title = stringResource(R.string.history_empty_title),
                body = stringResource(R.string.history_empty_body),
            )
            return@Column
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text(stringResource(R.string.history_search)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_clear))
                    }
                }
            } else {
                null
            },
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            items(shown, key = { it.id }) { item ->
                HistoryRow(
                    item = item,
                    actions = actions,
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth(),
                )
            }
        }
    }

    if (confirmClear) {
        ConfirmDialog(
            title = stringResource(R.string.history_clear),
            text = stringResource(R.string.history_clear_confirm),
            confirmLabel = stringResource(R.string.history_clear),
            onConfirm = actions.onClearAll,
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun HistoryRow(item: HistoryItem, actions: HistoryActions, modifier: Modifier = Modifier) {
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    val date = DateUtils.getRelativeTimeSpanString(item.completedAt).toString()
    ListItem(
        headlineContent = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(
                listOfNotNull(item.uploader, date, Formatting.bytes(item.totalBytes)).joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        leadingContent = {
            Thumbnail(
                url = item.thumbnailUrl,
                placeholder = if (item.kind == MediaKind.AUDIO) R.drawable.ic_music_note else R.drawable.ic_movie,
                modifier = Modifier
                    .width(80.dp)
                    .height(45.dp),
            )
        },
        trailingContent = {
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(painterResource(R.drawable.ic_more_vert), stringResource(R.string.action_more))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    MenuItem(R.string.action_share, R.drawable.ic_share) {
                        menuOpen = false
                        actions.onShare(item)
                    }
                    MenuItem(R.string.action_copy_link, R.drawable.ic_link) {
                        menuOpen = false
                        actions.onCopyLink(item)
                    }
                    MenuItem(R.string.history_remove, R.drawable.ic_close) {
                        menuOpen = false
                        actions.onRemove(item)
                    }
                    MenuItem(R.string.history_delete_file, R.drawable.ic_delete) {
                        menuOpen = false
                        confirmDelete = true
                    }
                }
            }
        },
        modifier = modifier.clickable { actions.onOpen(item) },
    )
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.history_delete_file),
            text = stringResource(R.string.history_delete_confirm, item.title),
            confirmLabel = stringResource(R.string.action_delete),
            onConfirm = { actions.onDeleteFiles(item) },
            onDismiss = { confirmDelete = false },
        )
    }
}

@Composable
private fun MenuItem(label: Int, icon: Int, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(painterResource(icon), contentDescription = null) },
        onClick = onClick,
    )
}
