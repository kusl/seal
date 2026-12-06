# Seal

A video and audio downloader for Android, built on [yt-dlp](https://github.com/yt-dlp/yt-dlp).
Paste or share a link, pick video or audio, and Seal saves the file to `Download/Seal`.

This is a ground-up rewrite of [JunkFood02/Seal](https://github.com/JunkFood02/Seal) for
[kusl/seal](https://github.com/kusl/seal). yt-dlp does the real work; the app's job is to call it
reliably, keep the screen responsive while it runs, and put the files where you can find them.

- Application ID: `com.github.kusl.seal` (installs next to the original Seal)
- Android 8.0 (API 26) and newer; targets Android 17 (API 37)
- Distributed as signed APKs on GitHub Releases, for [Obtainium](https://github.com/ImranR98/Obtainium)

## Features

- **Download tab.** Paste a link or share one from any app. *Get info* shows the title, thumbnail
  and duration, lets you choose video or audio and a specific format, and for playlists lets you
  tick the entries you want. *Video now* and *Audio now* start immediately with your settings.
- **Queue tab.** Every download with its progress, speed and time left, the full yt-dlp log, and
  Cancel, Try again, Open and Share. Several downloads run at once (1–5, your choice).
- **History tab.** Finished downloads, searchable, with Open, Share, Copy link, Remove from history
  and Delete file.
- **Settings.** Save location (Download/Seal or any folder you pick), video quality, codec and
  file format, audio format and quality, embedded tags and square cover art, subtitles,
  SponsorBlock, proxy, speed limit, IPv4, a cookies.txt file for sites you sign in to, extra yt-dlp
  arguments, yt-dlp updates (stable, nightly or master channel, automatic daily check), theme and
  Material You colours, and crash reports.

Navigation is a bottom bar on phones and a side rail on tablets, foldables and landscape screens.

## Download

Releases are published on every push to `main`:
<https://github.com/kusl/seal/releases>

Each release has one APK per CPU type plus a universal one:

| APK | For |
|---|---|
| `Seal-<version>-arm64-v8a.apk` | Almost every phone from the last ten years |
| `Seal-<version>-armeabi-v7a.apk` | Older 32-bit phones |
| `Seal-<version>-x86_64.apk` | Emulators, Chromebooks, Android PCs |
| `Seal-<version>-x86.apk` | Old 32-bit emulators |
| `Seal-<version>-universal.apk` | Any device, about four times larger |

`SHA256SUMS.txt` lists the checksum of every APK.

### Obtainium

1. Add an app with the source URL `https://github.com/kusl/seal`.
2. Set **Filter APKs by regular expression** to your CPU type, usually `arm64-v8a`.
3. Optionally pin the signing certificate: every release's notes show its SHA-256 fingerprint.
   Compare it with the value Obtainium or Android shows before the first install. Every later
   release must have the same fingerprint.

Because the application ID changed from `com.junkfood.seal`, this is a new app for Android and
Obtainium. The original Seal can stay installed next to it; history and settings are not copied.

## How it works

yt-dlp runs inside the app's private storage, so it never needs storage permissions. When a download
finishes, Seal copies the result to your save location through MediaStore (Android 10+) or the folder
you picked through the system file picker. Downloads continue in the background under a foreground
notification. The bundled yt-dlp is updated automatically once a day by default, because sites
change often and an old yt-dlp stops working.

See [docs/architecture.md](docs/architecture.md) for the code layout and the reasoning behind it.

## Build

You need JDK 21 or newer (CI uses Temurin 25) and the Android SDK with platform 37.1. Gradle and
AGP download everything else.

```bash
./gradlew testDebugUnitTest   # JVM unit tests and Robolectric screen tests
./gradlew assembleDebug       # debug APKs in app/build/outputs/apk/debug/
./gradlew assembleRelease     # release APKs, signed with the debug key unless KEYSTORE_FILE is set
```

Debug builds install as `com.github.kusl.seal.debug` ("Seal Debug") next to the release build.

### Release signing

`.github/workflows/release.yml` signs releases with these repository secrets:

| Secret | Purpose |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | The keystore, base64-encoded (`base64 -w 0 android.keystore`) |
| `ANDROID_SIGNING_PASSWORD` | Keystore password (also used as the key password) |
| `KEY_ALIAS` | Optional; defaults to `myalias` |
| `KEY_PASSWORD` | Optional; defaults to `ANDROID_SIGNING_PASSWORD` |

To sign locally, set `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` in the
environment before `./gradlew assembleRelease`.

### Versions

The version code is the number of whole minutes since the Unix epoch at build time, times ten, plus
one digit for the CPU type (universal 0, armeabi-v7a 1, arm64-v8a 2, x86 3, x86_64 4). The version
name is the UTC build time, for example `2026.12.06.1430`. Local builds are version 1, "dev".

## CI

- `release.yml`: on every push to `main`, runs the unit tests, builds signed release APKs and
  publishes a full GitHub release with the APKs and `SHA256SUMS.txt`.
- `pr-check.yml`: on pull requests to `main`, runs the tests and a release build without publishing.
- Dependabot proposes Gradle and GitHub Actions updates every week.

## Crash reports

Release builds send crash and freeze (ANR) reports to Sentry. Nothing about your downloads or links
is included. Turn it off under **Settings → About → Send crash reports**; debug builds never send
anything.

## Credits and licence

Based on [Seal](https://github.com/JunkFood02/Seal) by JunkFood02, including its launcher icon.
Downloads are done by [yt-dlp](https://github.com/yt-dlp/yt-dlp), FFmpeg and aria2c through
[youtubedl-android](https://github.com/yausername/youtubedl-android). Icons are
[Material Symbols](https://fonts.google.com/icons) (Apache 2.0).

Licensed under the GNU General Public License v3.0, see [LICENSE](LICENSE).
