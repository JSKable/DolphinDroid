# DolphinDroid 🐬

A KDE Dolphin-inspired file manager for Android, built with Kotlin and Jetpack Compose in the Breeze dark theme.

## Features

- **Breeze dark theme** — KDE's default color palette
- **Breadcrumb path bar** — clickable path segments for fast jumping
- **Back / Up navigation** with session history
- **Quick-access drawer** — bookmarks for Downloads, Pictures, Movies, Documents
- **Built-in text editor** — monospace, dirty-tracking, unsaved-changes guard (40+ extensions, 1 MB cap)
- **Image viewer** — pinch-to-zoom (1×–10×), pan, auto-downsampling of huge images
- **ZIP support** — preview archives, extract, compress selections preserving folder structure (zip-slip safe)
- **Open with** — delegate any file type to external apps via FileProvider + chooser (incl. Share)
- **Undo** — delete (staged to trash), move, copy, and rename all get an undo action in the snackbar
- **Sorting** — name / size / date, ascending or descending
- **Multi-select** — long-press to select, toolbar for copy / move / rename / delete / compress / extract
- **Status bar** — folder & file counts plus total size

## Building

Push to `main` and GitHub Actions builds the debug APK automatically (download it from the run's **Artifacts** section), or build locally:

```bash
gradle assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
```

Requires JDK 17+ and the Android SDK (or Android Studio).

## Releases

Cutting a release is fully automated — just tag and push:

```bash
# 1. Bump versionName/versionCode in app/build.gradle.kts and commit
# 2. Tag and push:
git tag v1.0.1 && git push origin v1.0.1
```

The [Release APK workflow](.github/workflows/release-apk.yml) then builds the APK and publishes a GitHub Release (`DolphinDroid-<tag>-debug.apk`) with auto-generated notes. Pre-release tags (e.g. `v1.1.0-rc1`) can be marked as prereleases in the workflow if needed.

## Permissions

The app requests "All files access" (`MANAGE_EXTERNAL_STORAGE`) on Android 11+, which is required for a full-featured file manager. Everything else uses standard storage APIs.

## License

MIT
