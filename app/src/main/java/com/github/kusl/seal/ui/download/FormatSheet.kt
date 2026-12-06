package com.github.kusl.seal.ui.download

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.github.kusl.seal.R
import com.github.kusl.seal.ui.components.SectionHeader
import com.github.kusl.seal.ytdlp.FormatGroup
import com.github.kusl.seal.ytdlp.FormatOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatSheet(
    options: List<FormatOption>,
    selected: FormatOption?,
    onSelect: (FormatOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        LazyColumn(Modifier.navigationBarsPadding()) {
            item(key = "auto") {
                FormatRow(
                    title = stringResource(R.string.format_auto),
                    detail = stringResource(R.string.format_auto_detail),
                    selected = selected == null,
                    onClick = { onSelect(null) },
                )
            }
            FormatGroup.entries.forEach { group ->
                val inGroup = options.filter { it.group == group }
                if (inGroup.isNotEmpty()) {
                    item(key = "header-$group") {
                        SectionHeader(
                            stringResource(
                                when (group) {
                                    FormatGroup.VIDEO_AND_AUDIO -> R.string.format_group_video_audio
                                    FormatGroup.VIDEO_ONLY -> R.string.format_group_video_only
                                    FormatGroup.AUDIO_ONLY -> R.string.format_group_audio
                                },
                            ),
                        )
                    }
                    items(inGroup, key = { "format-${group}-${it.id}" }) { option ->
                        FormatRow(
                            title = option.title,
                            detail = option.detail,
                            selected = selected?.selector == option.selector,
                            onClick = { onSelect(option) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FormatRow(title: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(title) },
        supportingContent = { Text(detail) },
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    )
}
