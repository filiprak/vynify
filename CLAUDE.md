# Vynify: rules for working in this repo

Minimal Android music player: search YouTube Music / YouTube and play **one track** in the
background. Kotlin + Jetpack Compose + Media3.

## Build & test

The toolchain lives in the home dir (no system Java):

```bash
export JAVA_HOME=$(ls -d ~/.jdks/jdk-21*) ANDROID_HOME=~/Android/Sdk
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM unit tests
./gradlew assembleRelease        # R8-minified; signed with the debug key for now
```

Always run `testDebugUnitTest` and `assembleDebug` after changes, and `assembleRelease` after
touching dependencies or anything the extractor/PoToken code relies on (R8 rules).
Keep the build **warning-free** (no deprecated APIs).

## Scope (do not expand without the user asking)

- Providers: **YouTube and YouTube Music only** (`ServiceList.YouTube`). No other services.
- Features: search + play a single track. No queue, playlists, library, downloads, accounts.
- minSdk 29 (Android 10), target/compile SDK 37.

## Architecture

```
engine/      extractor facade (MusicEngine), DownloaderImpl, YoutubeDataSource, potoken/
playback/    PlaybackService (MediaSessionService + ExoPlayer), YoutubeMediaSourceFactory, ResolvedCache
ui/theme     design-system tokens          ui/components  reusable composables
ui/screens   screens + AppRoot             ui/state       ViewModels
```

Play flow: `PlayerViewModel.play()` resolves the stream (IO) → `ResolvedCache` → `MediaController`
→ `PlaybackService` → `YoutubeMediaSourceFactory` builds a DASH source from a generated
manifest (fallback: progressive).

## Engine rules

- YouTube changes often. When playback or search breaks, first check for a newer extractor
  release before writing workarounds; bump `extractor` in `gradle/libs.versions.toml`
  (keeping a compatible `nanojson` commit) and rerun the tests.
- `engine/potoken/*` + `assets/po_token.html` generate YouTube's proof-of-origin tokens in a
  WebView. Change them only for a concrete YouTube-side reason.
- Network and extraction run off the main thread (`Dispatchers.IO`); never block the UI.

## UI / design system rules

Read `DESIGN.md`. In short:
- Raw colors / dp / sp values are allowed **only** in `ui/theme`. Everywhere else use
  `VynifyTheme.colors|type|spacing|shapes|sizes`.
- Screens are built from `ui/components`; add a component when a pattern repeats.
- Dark only. Amber accent marks selected/current state only.
- Composables are stateless; state lives in `ui/state` ViewModels.

## Tests

Unit-test pure logic where a bug would be costly or subtle (request rewriting, stream selection,
formatting). Don't write tests that only exercise Android framework or library glue, and keep
network-dependent tests out of the suite.

## Licensing

This project is **GPL-3.0** (`LICENSE`). Keep it that way.
