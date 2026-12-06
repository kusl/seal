package com.github.kusl.seal.ui.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.github.kusl.seal.R
import com.github.kusl.seal.data.AudioFormat
import com.github.kusl.seal.data.AudioQuality
import com.github.kusl.seal.data.Settings
import com.github.kusl.seal.data.ThemeMode
import com.github.kusl.seal.data.VideoCodec
import com.github.kusl.seal.data.VideoContainer
import com.github.kusl.seal.data.VideoResolution
import com.github.kusl.seal.data.YtDlpChannel
import com.github.kusl.seal.ui.components.ChoiceRow
import com.github.kusl.seal.ui.components.ClickableRow
import com.github.kusl.seal.ui.components.MultiChoiceRow
import com.github.kusl.seal.ui.components.SectionHeader
import com.github.kusl.seal.ui.components.SwitchRow
import com.github.kusl.seal.ui.components.TextRow
import com.github.kusl.seal.ytdlp.ArgumentTokenizer
import com.github.kusl.seal.ytdlp.YtDlpRuntime

data class YtDlpStatus(
    val state: YtDlpRuntime.State = YtDlpRuntime.State.Initializing,
    val updating: Boolean = false,
    val lastResult: YtDlpRuntime.UpdateResult? = null,
)

data class SettingsActions(
    val onChange: ((Settings) -> Settings) -> Unit = {},
    val onPickFolder: () -> Unit = {},
    val onUseDefaultFolder: () -> Unit = {},
    val onImportCookies: () -> Unit = {},
    val onDeleteCookies: () -> Unit = {},
    val onUpdateYtDlp: () -> Unit = {},
    val onOpenSource: () -> Unit = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    ytDlp: YtDlpStatus,
    cookiesAvailable: Boolean,
    saveLocation: String,
    appVersion: String,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val change = actions.onChange
    Column(modifier.fillMaxSize()) {
        TopAppBar(title = { Text(stringResource(R.string.tab_settings)) })
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item(key = "settings") {
                Column(
                    Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth(),
                ) {
                    val tokenizerError = stringResource(R.string.settings_extra_arguments_error)
                    val templateError = stringResource(R.string.settings_template_empty)

                    SectionHeader(stringResource(R.string.settings_storage))
                    ChoiceRow(
                        title = stringResource(R.string.settings_save_to),
                        options = listOf(false, true),
                        selected = settings.customFolderUri != null,
                        label = { custom -> if (custom) saveLocation else stringResource(R.string.settings_save_default) },
                        onSelect = { custom -> if (custom) actions.onPickFolder() else actions.onUseDefaultFolder() },
                    )
                    SwitchRow(
                        title = stringResource(R.string.settings_audio_subfolder),
                        summary = stringResource(R.string.settings_audio_subfolder_summary),
                        checked = settings.audioSubfolder,
                    ) { value -> change { it.copy(audioSubfolder = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_playlist_subfolder),
                        summary = stringResource(R.string.settings_playlist_subfolder_summary),
                        checked = settings.playlistSubfolder,
                    ) { value -> change { it.copy(playlistSubfolder = value) } }

                    SectionHeader(stringResource(R.string.settings_downloads))
                    ChoiceRow(
                        title = stringResource(R.string.settings_concurrent),
                        options = Settings.CONCURRENT_DOWNLOAD_CHOICES,
                        selected = settings.maxConcurrentDownloads,
                        label = { it.toString() },
                    ) { value -> change { it.copy(maxConcurrentDownloads = value) } }
                    TextRow(
                        title = stringResource(R.string.settings_template),
                        value = settings.outputTemplate,
                        summary = settings.outputTemplate,
                        monospace = true,
                        resetValue = Settings.DEFAULT_OUTPUT_TEMPLATE,
                        validate = { if (it.isBlank()) templateError else null },
                    ) { value -> change { it.copy(outputTemplate = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_restrict_filenames),
                        summary = stringResource(R.string.settings_restrict_filenames_summary),
                        checked = settings.restrictFilenames,
                    ) { value -> change { it.copy(restrictFilenames = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_prefer_playlist),
                        summary = stringResource(R.string.settings_prefer_playlist_summary),
                        checked = settings.preferPlaylist,
                    ) { value -> change { it.copy(preferPlaylist = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_aria2c),
                        summary = stringResource(R.string.settings_aria2c_summary),
                        checked = settings.useAria2c,
                    ) { value -> change { it.copy(useAria2c = value) } }
                    ChoiceRow(
                        title = stringResource(R.string.settings_fragments),
                        options = Settings.FRAGMENT_CHOICES,
                        selected = settings.concurrentFragments,
                        label = { it.toString() },
                        enabled = !settings.useAria2c,
                    ) { value -> change { it.copy(concurrentFragments = value) } }

                    SectionHeader(stringResource(R.string.settings_video))
                    ChoiceRow(
                        title = stringResource(R.string.settings_resolution),
                        options = VideoResolution.entries,
                        selected = settings.videoResolution,
                        label = { resolutionLabel(it) },
                    ) { value -> change { it.copy(videoResolution = value) } }
                    ChoiceRow(
                        title = stringResource(R.string.settings_codec),
                        options = VideoCodec.entries,
                        selected = settings.videoCodec,
                        label = { codecLabel(it) },
                    ) { value -> change { it.copy(videoCodec = value) } }
                    ChoiceRow(
                        title = stringResource(R.string.settings_container),
                        options = VideoContainer.entries,
                        selected = settings.videoContainer,
                        label = { containerLabel(it) },
                    ) { value -> change { it.copy(videoContainer = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_embed_thumbnail),
                        summary = stringResource(R.string.settings_embed_thumbnail_summary),
                        checked = settings.embedThumbnail,
                    ) { value -> change { it.copy(embedThumbnail = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_embed_chapters),
                        summary = null,
                        checked = settings.embedChapters,
                    ) { value -> change { it.copy(embedChapters = value) } }

                    SectionHeader(stringResource(R.string.settings_audio))
                    ChoiceRow(
                        title = stringResource(R.string.settings_audio_format),
                        options = AudioFormat.entries,
                        selected = settings.audioFormat,
                        label = { audioFormatLabel(it) },
                    ) { value -> change { it.copy(audioFormat = value) } }
                    ChoiceRow(
                        title = stringResource(R.string.settings_audio_quality),
                        options = AudioQuality.entries,
                        selected = settings.audioQuality,
                        label = { quality -> quality.kbps?.let { stringResource(R.string.settings_kbps, it) } ?: stringResource(R.string.settings_best) },
                    ) { value -> change { it.copy(audioQuality = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_audio_metadata),
                        summary = stringResource(R.string.settings_audio_metadata_summary),
                        checked = settings.embedAudioMetadata,
                    ) { value -> change { it.copy(embedAudioMetadata = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_crop_artwork),
                        summary = null,
                        checked = settings.cropArtwork,
                        enabled = settings.embedAudioMetadata,
                    ) { value -> change { it.copy(cropArtwork = value) } }

                    SectionHeader(stringResource(R.string.settings_subtitles))
                    SwitchRow(
                        title = stringResource(R.string.settings_download_subtitles),
                        summary = null,
                        checked = settings.downloadSubtitles,
                    ) { value -> change { it.copy(downloadSubtitles = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_embed_subtitles),
                        summary = stringResource(R.string.settings_embed_subtitles_summary),
                        checked = settings.embedSubtitles,
                        enabled = settings.downloadSubtitles,
                    ) { value -> change { it.copy(embedSubtitles = value) } }
                    TextRow(
                        title = stringResource(R.string.settings_subtitle_languages),
                        value = settings.subtitleLanguages,
                        summary = settings.subtitleLanguages.ifBlank { stringResource(R.string.settings_subtitle_languages_all) },
                        placeholder = "en.*,de",
                    ) { value -> change { it.copy(subtitleLanguages = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_auto_subtitles),
                        summary = null,
                        checked = settings.autoSubtitles,
                        enabled = settings.downloadSubtitles,
                    ) { value -> change { it.copy(autoSubtitles = value) } }

                    SectionHeader(stringResource(R.string.settings_sponsorblock))
                    SwitchRow(
                        title = stringResource(R.string.settings_sponsorblock_remove),
                        summary = stringResource(R.string.settings_sponsorblock_summary),
                        checked = settings.sponsorBlock,
                    ) { value -> change { it.copy(sponsorBlock = value) } }
                    MultiChoiceRow(
                        title = stringResource(R.string.settings_sponsorblock_categories),
                        options = Settings.SPONSORBLOCK_CATEGORIES,
                        selected = settings.sponsorBlockCategories,
                        summary = settings.sponsorBlockCategories.sorted().joinToString(", "),
                        enabled = settings.sponsorBlock,
                    ) { value -> change { it.copy(sponsorBlockCategories = value) } }

                    SectionHeader(stringResource(R.string.settings_network))
                    TextRow(
                        title = stringResource(R.string.settings_proxy),
                        value = settings.proxy,
                        summary = settings.proxy.ifBlank { stringResource(R.string.settings_off) },
                        placeholder = "socks5://127.0.0.1:1080",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    ) { value -> change { it.copy(proxy = value) } }
                    ChoiceRow(
                        title = stringResource(R.string.settings_rate_limit),
                        options = Settings.RATE_LIMIT_CHOICES,
                        selected = settings.rateLimitKib,
                        label = { kib ->
                            if (kib == 0) stringResource(R.string.settings_off)
                            else if (kib >= 1024) stringResource(R.string.settings_mib_per_second, kib / 1024)
                            else stringResource(R.string.settings_kib_per_second, kib)
                        },
                    ) { value -> change { it.copy(rateLimitKib = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_ipv4),
                        summary = null,
                        checked = settings.forceIpv4,
                    ) { value -> change { it.copy(forceIpv4 = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_use_cookies),
                        summary = stringResource(
                            if (cookiesAvailable) R.string.settings_cookies_present else R.string.settings_cookies_missing,
                        ),
                        checked = settings.useCookies && cookiesAvailable,
                        enabled = cookiesAvailable,
                    ) { value -> change { it.copy(useCookies = value) } }
                    ClickableRow(
                        title = stringResource(R.string.settings_import_cookies),
                        summary = stringResource(R.string.settings_import_cookies_summary),
                        onClick = actions.onImportCookies,
                    )
                    if (cookiesAvailable) {
                        ClickableRow(
                            title = stringResource(R.string.settings_delete_cookies),
                            summary = null,
                            onClick = actions.onDeleteCookies,
                        )
                    }

                    SectionHeader(stringResource(R.string.settings_advanced))
                    TextRow(
                        title = stringResource(R.string.settings_extra_arguments),
                        value = settings.extraArguments,
                        summary = settings.extraArguments.ifBlank { stringResource(R.string.settings_extra_arguments_summary) },
                        placeholder = "--extractor-args \"youtube:player_client=web\"",
                        singleLine = false,
                        monospace = true,
                        validate = { text ->
                            try {
                                ArgumentTokenizer.tokenize(text)
                                null
                            } catch (e: ArgumentTokenizer.UnclosedQuoteException) {
                                tokenizerError
                            }
                        },
                    ) { value -> change { it.copy(extraArguments = value) } }

                    SectionHeader(stringResource(R.string.settings_ytdlp))
                    ClickableRow(
                        title = stringResource(R.string.settings_ytdlp_update),
                        summary = ytDlpSummary(ytDlp),
                        enabled = ytDlp.state is YtDlpRuntime.State.Ready && !ytDlp.updating,
                        onClick = actions.onUpdateYtDlp,
                    )
                    ChoiceRow(
                        title = stringResource(R.string.settings_ytdlp_channel),
                        options = YtDlpChannel.entries,
                        selected = settings.ytDlpChannel,
                        label = { channelLabel(it) },
                    ) { value -> change { it.copy(ytDlpChannel = value) } }
                    SwitchRow(
                        title = stringResource(R.string.settings_ytdlp_auto),
                        summary = stringResource(R.string.settings_ytdlp_auto_summary),
                        checked = settings.autoUpdateYtDlp,
                    ) { value -> change { it.copy(autoUpdateYtDlp = value) } }

                    SectionHeader(stringResource(R.string.settings_appearance))
                    ChoiceRow(
                        title = stringResource(R.string.settings_theme),
                        options = ThemeMode.entries,
                        selected = settings.themeMode,
                        label = { themeLabel(it) },
                    ) { value -> change { it.copy(themeMode = value) } }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SwitchRow(
                            title = stringResource(R.string.settings_dynamic_color),
                            summary = stringResource(R.string.settings_dynamic_color_summary),
                            checked = settings.dynamicColor,
                        ) { value -> change { it.copy(dynamicColor = value) } }
                    }

                    SectionHeader(stringResource(R.string.settings_about))
                    SwitchRow(
                        title = stringResource(R.string.settings_crash_reports),
                        summary = stringResource(R.string.settings_crash_reports_summary),
                        checked = settings.crashReports,
                    ) { value -> change { it.copy(crashReports = value) } }
                    ClickableRow(
                        title = stringResource(R.string.settings_source),
                        summary = stringResource(R.string.settings_source_summary),
                        onClick = actions.onOpenSource,
                    )
                    ClickableRow(
                        title = stringResource(R.string.settings_version),
                        summary = appVersion,
                        enabled = true,
                        onClick = {},
                    )
                    Text(
                        text = stringResource(R.string.settings_credits),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ytDlpSummary(status: YtDlpStatus): String {
    val version = (status.state as? YtDlpRuntime.State.Ready)?.version
    return when {
        status.updating -> stringResource(R.string.settings_ytdlp_updating)
        status.state is YtDlpRuntime.State.Initializing -> stringResource(R.string.runtime_preparing)
        status.state is YtDlpRuntime.State.Failed -> stringResource(R.string.runtime_failed, status.state.message)
        else -> when (val result = status.lastResult) {
            is YtDlpRuntime.UpdateResult.Updated -> stringResource(R.string.settings_ytdlp_updated, result.version.orEmpty())
            is YtDlpRuntime.UpdateResult.UpToDate -> stringResource(R.string.settings_ytdlp_up_to_date, result.version.orEmpty())
            YtDlpRuntime.UpdateResult.Busy -> stringResource(R.string.settings_ytdlp_busy)
            is YtDlpRuntime.UpdateResult.Failed -> stringResource(R.string.settings_ytdlp_failed, result.message)
            null -> stringResource(R.string.settings_ytdlp_version, version.orEmpty())
        }
    }
}

@Composable
private fun resolutionLabel(value: VideoResolution): String = when (value) {
    VideoResolution.BEST -> stringResource(R.string.settings_best)
    VideoResolution.LOWEST -> stringResource(R.string.settings_lowest)
    else -> stringResource(R.string.settings_up_to, "${value.height}p")
}

@Composable
private fun codecLabel(value: VideoCodec): String = when (value) {
    VideoCodec.ANY -> stringResource(R.string.settings_codec_any)
    VideoCodec.H264 -> stringResource(R.string.settings_codec_h264)
    VideoCodec.VP9 -> "VP9"
    VideoCodec.AV1 -> stringResource(R.string.settings_codec_av1)
}

@Composable
private fun containerLabel(value: VideoContainer): String = when (value) {
    VideoContainer.AUTO -> stringResource(R.string.settings_container_auto)
    VideoContainer.MP4 -> "MP4"
    VideoContainer.MKV -> "MKV"
}

@Composable
private fun audioFormatLabel(value: AudioFormat): String = when (value) {
    AudioFormat.BEST -> stringResource(R.string.settings_audio_format_best)
    AudioFormat.MP3 -> "MP3"
    AudioFormat.M4A -> "M4A (AAC)"
    AudioFormat.OPUS -> "Opus"
}

@Composable
private fun channelLabel(value: YtDlpChannel): String = when (value) {
    YtDlpChannel.STABLE -> stringResource(R.string.settings_channel_stable)
    YtDlpChannel.NIGHTLY -> stringResource(R.string.settings_channel_nightly)
    YtDlpChannel.MASTER -> stringResource(R.string.settings_channel_master)
}

@Composable
private fun themeLabel(value: ThemeMode): String = when (value) {
    ThemeMode.SYSTEM -> stringResource(R.string.settings_theme_system)
    ThemeMode.LIGHT -> stringResource(R.string.settings_theme_light)
    ThemeMode.DARK -> stringResource(R.string.settings_theme_dark)
}
