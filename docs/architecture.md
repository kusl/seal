# Architecture

Seal is one Gradle module, `:app`, in the package `com.github.kusl.seal`. This page explains how it
is put together and why, starting with the problems the rewrite set out to fix.

## What the rewrite fixes

The previous code base (JunkFood02/Seal plus several rounds of fixes in this fork) had two
problems that couldn't be patched away:

1. **Freezes after a few downloads.** Every yt-dlp progress line was written into Compose snapshot
   state and also triggered scheduling and a full JSON backup of the task list. With several
   downloads running, the main thread was flooded. Throttling helped, but the design kept inviting
   the same mistake.
2. **A side drawer that didn't work on phones.** The drawer competed with the system back gesture
   and was easy to miss entirely.

The rewrite makes both impossible by design:

- Download state is one `StateFlow<List<DownloadTask>>` of immutable objects in
  `DownloadManager`. yt-dlp's callback runs on youtubedl-android's reader thread, appends to a
  bounded log buffer, and publishes at most one update every 300 ms per task (`ProgressThrottle`).
  Compose only *reads* the flow, with `collectAsStateWithLifecycle`, so a background screen costs
  nothing.
- Nothing touches disk or the network on the main thread. Debug builds turn on `StrictMode` with
  logging so a regression shows up in logcat immediately.
- Navigation is four tabs: a `NavigationBar` on phones and a `NavigationRail` from 600 dp wide. Back
  from any tab returns to Download, and back from Download leaves the app.

## Layers

```
MainActivity ── SealAppUi (tabs) ── DownloadScreen / QueueScreen / HistoryScreen / SettingsScreen
                     │                       (stateless; take state + an actions object)
                     ▼
               AppContainer  (created once in SealApp; plain constructor wiring)
   ┌─────────────┬──────────────┬───────────────┬──────────────┬──────────────┐
SettingsRepository HistoryRepository CookieStore  YtDlpRuntime  DownloadManager ── DownloadService
   (DataStore JSON)  (DataStore JSON)  (files/)    (yt-dlp init,   (queue, runs      (foreground
                                                    updates, info)  yt-dlp, saves)    notification)
                                                          │                │
                                                    CommandBuilder    OutputStore
                                                    (pure: args)      (MediaStore / SAF / legacy)
```

| Package | Contents |
|---|---|
| `data` | `Settings` (one serializable data class), history models, DataStore-backed repositories, the cookies file |
| `ytdlp` | `YtDlpRuntime` (init, update, info), `CommandBuilder` (settings → arguments), `ArgumentTokenizer`, `YtDlpOutput` (progress and error parsing), `MediaInfo` and `MediaInfoParser`, `FormatOptions` |
| `download` | `DownloadManager`, `DownloadService`, `Notifications`, the task model, `ProgressThrottle` and `LogBuffer` |
| `storage` | `OutputStore` (copies finished files out), `WorkFiles` (pure file helpers), `FileActions` (open, share, delete) |
| `ui` | Compose screens, small shared components, the theme |
| `util` | Formatting and link extraction |

Everything that decides *what* yt-dlp is asked to do (`CommandBuilder`, `ArgumentTokenizer`,
`YtDlpOutput`, `FormatOptions`, `WorkFiles`, `Formatting`) is plain Kotlin with no Android types,
so it is covered by fast JVM unit tests.

## A download, step by step

1. **Enqueue.** The Download tab calls `DownloadManager.enqueue` with one `DownloadRequest` per
   video (a playlist selection becomes one request per entry, so each has its own progress, retry
   and cancel).
2. **Schedule.** Queued tasks start until `maxConcurrentDownloads` are active. Starting any task
   also starts `DownloadService`, which holds a partial wake lock and shows one ongoing
   notification. The service checks the queue once a second and stops itself when nothing is left.
3. **Run.** On `Dispatchers.IO`, the task waits for `YtDlpRuntime` to be ready (first launch
   unpacks Python) and for any yt-dlp update to finish, builds its arguments with
   `CommandBuilder`, and calls `YoutubeDL.execute` with the task id as the process id, so Cancel
   can kill exactly that process.
4. **Work folder.** yt-dlp writes to a fresh folder under the app's external files directory:
   `out/` for finished files, `tmp/` for `.part` files and intermediate streams. No storage
   permission is needed and scoped storage never gets in the way.
5. **Save.** Everything in `out/` (minus partial files) is copied to the save location by
   `OutputStore`:
   - Android 10+: MediaStore `Downloads` under `Download/Seal/…` (no permission).
   - Android 8–9: `Download/Seal/…` as plain files (asks for `WRITE_EXTERNAL_STORAGE` once).
   - A folder you picked: through the Storage Access Framework, using the persisted permission. If
     that permission was revoked, the files go to the default folder and the log says so.
6. **Record.** The saved files are added to history, the task becomes *Completed*, a notification
   opens the file, and the work folder is deleted. On failure, the `ERROR:` lines from yt-dlp's
   output become the message on the card and in the notification, and the full log stays available.

A SponsorBlock outage makes yt-dlp fail after the video is complete; Seal treats that case as
success, as the original app did.

## yt-dlp

`YtDlpRuntime` initialises youtubedl-android, FFmpeg and aria2c in a background coroutine at start
up. The bundled yt-dlp is months old by the time anyone installs the APK, so with **Update
automatically** on (the default) the app updates it once a day. Updates take a lock that new
commands wait for, and are skipped while a download is running, so the script is never replaced
under a running process.

Extra arguments from Settings are split like a shell would (quotes and backslashes, `#` comment
lines) and appended after Seal's own options, so they override them. They apply to both the info
request and downloads.

## Storage of settings and history

Both are single JSON files written by Jetpack DataStore (`files/datastore/settings.json` and
`history.json`). DataStore gives atomic writes and a `Flow` of changes. Reading is lenient: missing
fields take their defaults, unknown fields and enum values are ignored, and a damaged file is
replaced with defaults instead of crashing. History keeps the newest 2000 entries.

Room was considered and left out: one table of a few hundred rows doesn't justify an annotation
processor (KSP) in the build, and every extra build plugin is one more thing that must keep up with
each AGP release.

## Build and AGP 10 readiness

- Gradle 9.9.3 wrapper, AGP 9.5.3 with built-in Kotlin, Kotlin 2.4.21, configuration cache and build
  cache on.
- No `org.jetbrains.kotlin.android`, no kapt or KSP, no legacy variant API, and none of the AGP 9
  opt-out flags (`android.newDsl`, `android.builtInKotlin`, …) that AGP 10 removes.
- `compileSdk` uses the new DSL with the 37.1 minor level (Compose 1.13 requires it);
  `targetSdk` is 37 and `minSdk` 26.
- Version code and name are set per output through `androidComponents.onVariants`, the API AGP 10
  keeps. The CPU-type digit comes from the output's ABI filter.
- `useLegacyPackaging` keeps native libraries extracted on install, which youtubedl-android needs
  for its Python, FFmpeg and aria2c payloads; `keepDebugSymbols` skips stripping those zip files.
- Release builds use R8 with resource shrinking. Obfuscation is off (`-dontobfuscate`) so crash
  reports are readable without uploading mapping files.
- Icons are vector drawables generated from Material Symbols, not the discontinued
  `material-icons-extended` library.

## Tests

| Test | Covers |
|---|---|
| `CommandBuilderTest` | Every option Seal passes to yt-dlp for audio, video, subtitles, containers, network, SponsorBlock, aria2c and extra arguments |
| `ArgumentTokenizerTest` | Quoting, escapes, comments, unclosed quotes |
| `YtDlpOutputTest` | Progress lines, destinations, titles, error summaries |
| `FormatOptionsTest` | Format grouping, ordering and selectors |
| `MediaInfoParserTest` | Single videos, flat playlists, odd number formats, junk around the JSON |
| `ProgressThrottleTest` | Throttling, log buffer, task states |
| `WorkFilesTest` | Output collection, partial files, MIME types, folder names, unique names |
| `FormattingTest` | Sizes, durations, links in shared text |
| `SettingsSerializationTest` | Defaults, tolerance of unknown values, round trips |
| `ScreensTest` (Robolectric) | Download button state, queue progress and cancel, navigation tabs |

Run them with `./gradlew testDebugUnitTest`. Both workflows run them before building.

## Known limits

- The queue lives in memory. If Android kills the process mid-download (rare while the foreground
  service runs), unfinished tasks are gone and their work folders are cleaned up on the next start.
- English only for now; all text is in `res/values/strings.xml`, ready for translations.
- Cookies come from an imported cookies.txt file; there is no built-in browser login.
- No command templates; use **Extra yt-dlp arguments** instead.
