package com.github.kusl.seal.ui

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.github.kusl.seal.AppContainer
import com.github.kusl.seal.R
import com.github.kusl.seal.data.SavedFile
import com.github.kusl.seal.download.TaskState
import com.github.kusl.seal.storage.FileActions
import com.github.kusl.seal.ui.download.DownloadActions
import com.github.kusl.seal.ui.download.DownloadEvent
import com.github.kusl.seal.ui.download.DownloadScreen
import com.github.kusl.seal.ui.download.DownloadViewModel
import com.github.kusl.seal.ui.history.HistoryActions
import com.github.kusl.seal.ui.history.HistoryScreen
import com.github.kusl.seal.ui.queue.QueueActions
import com.github.kusl.seal.ui.queue.QueueScreen
import com.github.kusl.seal.ui.settings.SettingsActions
import com.github.kusl.seal.ui.settings.SettingsScreen
import com.github.kusl.seal.ui.settings.YtDlpStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab(@StringRes val label: Int, @DrawableRes val icon: Int, @DrawableRes val selectedIcon: Int) {
    DOWNLOAD(R.string.tab_download, R.drawable.ic_download, R.drawable.ic_download_filled),
    QUEUE(R.string.tab_queue, R.drawable.ic_downloading, R.drawable.ic_downloading_filled),
    HISTORY(R.string.tab_history, R.drawable.ic_history, R.drawable.ic_history_filled),
    SETTINGS(R.string.tab_settings, R.drawable.ic_settings, R.drawable.ic_settings_filled),
}

/**
 * Bottom navigation bar on phones, navigation rail from 600 dp wide (tablets, foldables, landscape
 * phones, desktop windows). The old side drawer is gone: on phones it fought the system back
 * gesture and often didn't open at all.
 */
@Composable
fun AdaptiveNavigation(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    activeDownloads: Int,
    snackbarHostState: SnackbarHostState,
    content: @Composable (Modifier) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compact = maxWidth < 600.dp
        Scaffold(
            bottomBar = {
                if (compact) {
                    NavigationBar {
                        Tab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = tab == selected,
                                onClick = { onSelect(tab) },
                                icon = { TabIcon(tab, tab == selected, activeDownloads) },
                                label = { Text(stringResource(tab.label)) },
                            )
                        }
                    }
                }
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            // Each screen's top bar handles the status bar; the bars below handle the rest.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { padding ->
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding),
            ) {
                if (!compact) {
                    NavigationRail {
                        Tab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = tab == selected,
                                onClick = { onSelect(tab) },
                                icon = { TabIcon(tab, tab == selected, activeDownloads) },
                                label = { Text(stringResource(tab.label)) },
                            )
                        }
                    }
                }
                val sides = if (compact) WindowInsetsSides.Horizontal else WindowInsetsSides.End + WindowInsetsSides.Bottom
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(sides)),
                ) {
                    content(Modifier.fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun TabIcon(tab: Tab, selected: Boolean, activeDownloads: Int) {
    val icon = painterResource(if (selected) tab.selectedIcon else tab.icon)
    if (tab == Tab.QUEUE && activeDownloads > 0) {
        BadgedBox(badge = { Badge { Text(activeDownloads.toString()) } }) { Icon(icon, contentDescription = null) }
    } else {
        Icon(icon, contentDescription = null)
    }
}

/** The whole app: tabs wired to the container's state. */
@Composable
fun SealAppUi(container: AppContainer, openQueueRequests: Int) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableStateOf(Tab.DOWNLOAD) }
    val stateHolder = rememberSaveableStateHolder()

    val downloadViewModel: DownloadViewModel = viewModel { DownloadViewModel(container) }
    val downloadState by downloadViewModel.state.collectAsStateWithLifecycle()
    val tasks by container.downloads.tasks.collectAsStateWithLifecycle()
    val history by container.history.items.collectAsStateWithLifecycle()
    val settings by container.settings.state.collectAsStateWithLifecycle()
    val runtimeState by container.runtime.state.collectAsStateWithLifecycle()
    val updating by container.runtime.updating.collectAsStateWithLifecycle()
    val lastUpdate by container.runtime.lastUpdateResult.collectAsStateWithLifecycle()
    val cookiesAvailable by container.cookies.available.collectAsStateWithLifecycle()

    BackHandler(enabled = tab != Tab.DOWNLOAD) { tab = Tab.DOWNLOAD }

    LaunchedEffect(openQueueRequests) {
        if (openQueueRequests > 0) tab = Tab.QUEUE
    }
    LaunchedEffect(Unit) {
        container.sharedLinks.receiveAsFlow().collect { link ->
            tab = Tab.DOWNLOAD
            downloadViewModel.onShared(link)
        }
    }

    // Android 13+ asks before showing notifications; Android 8 and 9 need storage access to save.
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    val viewLabel = stringResource(R.string.action_view)
    LaunchedEffect(Unit) {
        downloadViewModel.events.collect { event ->
            when (event) {
                is DownloadEvent.Queued -> {
                    val missing = missingPermissions(context)
                    if (missing.isNotEmpty()) permissions.launch(missing.toTypedArray())
                    val message = context.resources.getQuantityString(R.plurals.queue_added, event.count, event.count)
                    scope.launch {
                        val result = snackbar.showSnackbar(message, actionLabel = viewLabel, duration = SnackbarDuration.Short)
                        if (result == SnackbarResult.ActionPerformed) tab = Tab.QUEUE
                    }
                }
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            container.settings.edit { it.copy(customFolderUri = uri.toString()) }
        }
    }
    val cookiesWarning = stringResource(R.string.settings_cookies_not_netscape)
    val cookiesImported = stringResource(R.string.settings_cookies_imported)
    val cookiePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val message = try {
                    val looksRight = container.cookies.import(uri)
                    container.settings.update { it.copy(useCookies = true) }
                    if (looksRight) cookiesImported else cookiesWarning
                } catch (e: Exception) {
                    e.message ?: e.javaClass.simpleName
                }
                snackbar.showSnackbar(message)
            }
        }
    }

    val version = remember { appVersion(context) }
    val noApp = stringResource(R.string.error_no_app)
    val deleteFailed = stringResource(R.string.error_delete_failed)
    fun startSafely(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            scope.launch { snackbar.showSnackbar(noApp) }
        } catch (e: SecurityException) {
            scope.launch { snackbar.showSnackbar(noApp) }
        }
    }
    fun open(files: List<SavedFile>) {
        val file = files.firstOrNull { it.isMedia } ?: files.firstOrNull() ?: return
        startSafely(FileActions.viewIntent(context, file))
    }

    AdaptiveNavigation(
        selected = tab,
        onSelect = { tab = it },
        activeDownloads = tasks.count { it.state.isActive || it.state == TaskState.QUEUED },
        snackbarHostState = snackbar,
    ) { modifier ->
        stateHolder.SaveableStateProvider(tab.name) {
            when (tab) {
                Tab.DOWNLOAD -> DownloadScreen(
                    state = downloadState,
                    runtimeState = runtimeState,
                    ytDlpUpdating = updating,
                    actions = DownloadActions(
                        onUrlChange = downloadViewModel::onUrlChange,
                        onClear = downloadViewModel::clear,
                        onFetch = downloadViewModel::fetch,
                        onCancelFetch = downloadViewModel::cancelFetch,
                        onQuickDownload = downloadViewModel::quickDownload,
                        onKindChange = downloadViewModel::selectKind,
                        onFormatChange = downloadViewModel::selectFormat,
                        onToggleEntry = downloadViewModel::toggleEntry,
                        onSelectAll = downloadViewModel::selectAll,
                        onDownload = downloadViewModel::download,
                        onDownloadWholePlaylist = downloadViewModel::downloadWholePlaylist,
                    ),
                    modifier = modifier,
                )
                Tab.QUEUE -> QueueScreen(
                    tasks = tasks,
                    actions = QueueActions(
                        onCancel = container.downloads::cancel,
                        onRetry = container.downloads::retry,
                        onRemove = container.downloads::remove,
                        onOpen = { open(it.files) },
                        onShare = { if (it.files.isNotEmpty()) startSafely(FileActions.shareIntent(context, it.files)) },
                        onClearFinished = container.downloads::clearFinished,
                    ),
                    modifier = modifier,
                )
                Tab.HISTORY -> HistoryScreen(
                    items = history,
                    actions = HistoryActions(
                        onOpen = { open(it.files) },
                        onShare = { if (it.files.isNotEmpty()) startSafely(FileActions.shareIntent(context, it.files)) },
                        onCopyLink = { copyText(context, it.sourceUrl) },
                        onRemove = { container.history.remove(setOf(it.id)) },
                        onDeleteFiles = { item ->
                            scope.launch {
                                val allDeleted = withContext(Dispatchers.IO) {
                                    item.files.map { FileActions.delete(context, it) }.all { it }
                                }
                                container.history.remove(setOf(item.id))
                                if (!allDeleted) snackbar.showSnackbar(deleteFailed)
                            }
                        },
                        onClearAll = container.history::clear,
                    ),
                    modifier = modifier,
                )
                Tab.SETTINGS -> SettingsScreen(
                    settings = settings,
                    ytDlp = YtDlpStatus(runtimeState, updating, lastUpdate),
                    cookiesAvailable = cookiesAvailable,
                    saveLocation = settings.customFolderUri?.let { folderLabel(it) } ?: container.outputStore.defaultLocationLabel,
                    appVersion = version,
                    actions = SettingsActions(
                        onChange = container.settings::edit,
                        onPickFolder = { runCatching { folderPicker.launch(null) } },
                        onUseDefaultFolder = {
                            settings.customFolderUri?.let { old ->
                                runCatching {
                                    context.contentResolver.releasePersistableUriPermission(
                                        Uri.parse(old),
                                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                                    )
                                }
                            }
                            container.settings.edit { it.copy(customFolderUri = null) }
                        },
                        onImportCookies = { runCatching { cookiePicker.launch(arrayOf("text/plain", "*/*")) } },
                        onDeleteCookies = {
                            scope.launch {
                                container.cookies.delete()
                                container.settings.update { it.copy(useCookies = false) }
                            }
                        },
                        onUpdateYtDlp = {
                            container.scope.launch { container.runtime.update(settings.ytDlpChannel) }
                        },
                        onOpenSource = { startSafely(Intent(Intent.ACTION_VIEW, Uri.parse(SOURCE_URL))) },
                    ),
                    modifier = modifier,
                )
            }
        }
    }
}

private const val SOURCE_URL = "https://github.com/kusl/seal"

private fun missingPermissions(context: Context): List<String> = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
}.filter { ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED }

private fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("link", text))
}

/** "primary:Movies/Seal" → "Movies/Seal" for display. */
private fun folderLabel(treeUri: String): String =
    Uri.decode(treeUri.substringAfterLast('/')).substringAfter(':').ifBlank { treeUri }

private fun appVersion(context: Context): String = try {
    val info = context.packageManager.getPackageInfo(context.packageName, 0)
    @Suppress("DEPRECATION")
    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    "${info.versionName} ($code)"
} catch (e: PackageManager.NameNotFoundException) {
    "?"
}
