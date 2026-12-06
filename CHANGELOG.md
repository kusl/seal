# Changelog

## Rewrite (December 2026)

Seal was rewritten from scratch. Nothing of the old code base remains except the launcher icon and
the licence.

### Changed

- New application ID `com.github.kusl.seal`, so it installs next to the original Seal. History and
  settings are not carried over.
- Bottom navigation bar on phones and a navigation rail on wide screens replace the side drawer.
- Download progress is throttled and kept off the main thread, which removes the freezes that
  built up after a few downloads.
- yt-dlp works in app-private storage and finished files are copied to `Download/Seal` through
  MediaStore. The "All files access" permission is no longer requested.
- One APK per CPU type (arm64-v8a, armeabi-v7a, x86_64, x86) plus a universal APK; 32-bit devices
  are supported again.
- Minimum Android version 8.0 (API 26); targets Android 17 (API 37).
- Settings and history are stored as JSON with Jetpack DataStore; MMKV, Room, Koin and the
  Accompanist libraries are gone.
- Sentry runs without its Gradle plugin; reports can be turned off in Settings.

### Added

- Playlist entry selection with select all/none, and a whole-playlist option for sites that only
  list ids.
- Per-download log with copy, and readable error messages taken from yt-dlp's `ERROR:` lines.
- Automatic daily yt-dlp update (on by default) with stable, nightly and master channels.
- Unit tests for the yt-dlp command builder and all parsing, plus Robolectric screen tests.

### Removed for now

- Command templates (use Extra yt-dlp arguments), the built-in browser cookie login (import a
  cookies.txt file instead), custom colour themes, video clips and chapter splitting, and the 60+
  translations.
