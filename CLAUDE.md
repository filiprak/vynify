# Vynify: rules for working in this repo

Minimal Android music player: search YouTube Music / YouTube (or browse Discogs) and play in the
background, continuing through the search results. Kotlin + Jetpack Compose + Media3.

## Build & test

The toolchain lives in the home dir (no system Java):

```bash
export JAVA_HOME=$(ls -d ~/.jdks/jdk-21*) ANDROID_HOME=~/Android/Sdk
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM unit tests
./gradlew assembleRelease        # R8-minified, signed with the release key if available
```

### Signing & CI

- Release key lives **outside the repo** in `~/.android-keys/vynify/` (`vynify-release.jks` +
  `keystore.properties`). Never commit keystores or passwords; never print the passwords.
  Losing the key means users can't update installed apps, so it must stay backed up.
- `app/build.gradle.kts` signs releases from CI env vars (`VYNIFY_KEYSTORE_FILE`,
  `VYNIFY_KEYSTORE_PASSWORD`, `VYNIFY_KEY_ALIAS`, `VYNIFY_KEY_PASSWORD`), else the local
  properties file, else falls back to the debug key.
- `.github/workflows/android.yml` runs the unit tests on every push/PR. It builds the signed
  release APK (unzipped artifact `vynify-<version>.apk`, kept 30 days) only for `v*` tags or
  when `VERSION` is higher than the version of the published "latest" release; otherwise
  it stops after the tests. The version comes from the `VERSION` file (see **Versioning**).
- Every push to `master` moves the `latest` tag and replaces `vynify.apk` in the rolling
  **"latest"** pre-release. Public download URL (linked in README, keep it stable):
  `https://github.com/filiprak/vynify/releases/download/latest/vynify.apk`.
  A push whose `VERSION` isn't higher than the published one only runs the tests.
  Pushing a `v*` tag creates a permanent versioned release; the tag must be `v` + `VERSION`.
- Settings → Updates (`update/AppUpdater`) reads that release through the GitHub API: the
  version is in its title `Latest build (1.2.3)` (versionCode derived by `AppVersion`), and
  it downloads the `vynify.apk` asset, then hands it to the system installer (FileProvider,
  `REQUEST_INSTALL_PACKAGES`). Keep the title format and asset name stable. Off in debug
  builds (their `.debug` package id can't be updated by the release APK).
- `.github/workflows/extractor-update.yml` runs daily (and on demand): if NewPipeExtractor has a
  newer release, it bumps `extractor` + that release's `nanojson` commit, runs the tests and
  debug/release builds, commits `build(deps): bump extractor to vX (<patch bump>)` to `master`
  and dispatches `android.yml` (which publishes on dispatched `master` runs too, since pushes
  made with `GITHUB_TOKEN` start no workflow). If the upgrade fails, it opens an issue.
- Nothing is published unless the release keystore secret is present (debug-signed builds
  would not update over release-signed installs).
- Required repo secrets: `VYNIFY_KEYSTORE_BASE64`, `VYNIFY_KEYSTORE_PASSWORD`,
  `VYNIFY_KEY_ALIAS`, `VYNIFY_KEY_PASSWORD`.

Always run `testDebugUnitTest` and `assembleDebug` after changes, and `assembleRelease` after
touching dependencies or anything the extractor/PoToken code relies on (R8 rules).
Keep the build **warning-free** (no deprecated APIs).

## Scope (do not expand without the user asking)

- Playback: **YouTube and YouTube Music only** (`ServiceList.YouTube`). No other stream sources.
- Catalog: **Discogs** for the Discogs tab only (genre / year search, album tracklists), using a
  personal access token the user enters in Settings. Nothing is ever played from Discogs: its
  tracks are matched to YouTube (`TrackMatcher`). No other catalog APIs.
- Features: search (Discogs / YT Music / YT Videos tabs in a bottom navigation bar, Discogs
  first), play a result, auto-play the next result (infinite scroll pages are loaded as needed), loop the results, shuffle mode (auto-next
  picks a random loaded result instead), Discogs search filters on
  their own Filters screen (kept across restarts), and playlists: create, rename, delete, add a
  song or a whole album, remove songs, play in order or shuffled. Report a problem (Settings):
  opens a pre-filled GitHub issue with device info and the diagnostic log (`diag/`), which View
  log shows on a screen filterable by text and level; the app never posts to GitHub itself (no tokens in the APK). No user-built queue, library of tracks,
  downloads, accounts.
- minSdk 29 (Android 10), target/compile SDK 37.

## Architecture

```
engine/      extractor facade (MusicEngine), DownloaderImpl, YoutubeDataSource, potoken/,
             PagedList (shared paged results), TrackMatcher, TrackSequence, discogs/,
             Loudness (YouTube's per-video loudness, read from player responses)
playback/    PlaybackService (MediaSessionService + ExoPlayer), YoutubeMediaSourceFactory,
             RenewableStream, ResolvedCache, PlaybackQueue, VolumeNormalizer (per-track gain)
diag/        DiagLog (redacted, size-capped playback log), LogRedactor, IssueReport (GitHub link)
update/      AppUpdater (self-update from the GitHub "latest" release), AppVersion (semver → versionCode)
settings/    SettingsStore (Discogs token, loop flag), FiltersStore (Discogs filters),
             PlaylistStore (playlists as JSON), FavoritesMigration (old favorite albums ->
             "Favorites" playlist); all in SharedPreferences
ui/theme     design-system tokens          ui/components  reusable composables
ui/screens   screens + AppRoot             ui/state       ViewModels
```

Play flow: `PlayerViewModel.play()` sets `PlaybackQueue` (a `TrackSequence` over the search
results) and resolves the stream (IO; Discogs tracks are matched to YouTube first: YouTube Music
song → YouTube video; Discogs' community-linked videos are not used) → `ResolvedCache` → `MediaController` →
`PlaybackService` → `YoutubeMediaSourceFactory` builds a DASH source from a generated manifest
(fallback: progressive). On each track transition the service resolves the next result and
appends it to the player's playlist, so the next track starts without a gap. On each transition
`VolumeNormalizer` brings every track, YouTube Music song or YouTube video (Settings switch, on
by default), to one standard level (`Loudness.TARGET_DB`, about -10 LUFS, where YouTube Music
songs typically sit),
using YouTube's `loudnessDb`, which `DownloaderImpl` records since the extractor drops it:
player volume to cut, a `LoudnessEnhancer` to boost (max +6 dB). A stream URL YouTube refuses (HTTP 403: expired, or cut off after about a minute)
is renewed inside the data source (`RenewableStream`: same itag and length, fresh URL), so
playback goes on from the buffer without an error. A playback error is
retried (resume from the same position, re-resolving the stream now and then) for up to 30 s,
then the track is skipped; while offline it waits for the connection instead (`RetryPolicy`).

Discogs: 60 requests/min per IP, so the Discogs tab debounces typing longer, tracklists are
fetched only when an album is opened or reached by auto-next, and they are cached.

## Engine rules

- YouTube changes often. When playback or search breaks, first check for a newer extractor
  release before writing workarounds; bump `extractor` in `gradle/libs.versions.toml`
  (keeping a compatible `nanojson` commit) and rerun the tests.
- `engine/potoken/*` + `assets/po_token.html` generate YouTube's proof-of-origin tokens in a
  WebView. Change them only for a concrete YouTube-side reason.
- Network and extraction run off the main thread (`Dispatchers.IO`); never block the UI.

## Diagnostic log rules

- Log playback-relevant events through `DiagLog` (it also writes to logcat). Users post it in
  public GitHub issues, so never log titles, artists, search queries, URLs, tokens, the Discogs
  token or account names: name a track only by `LogRedactor.trackLabel` (its video id).
  `LogRedactor` is a safety net, not a licence to log personal data.
- The log file is capped (`DiagLog.MAX_CHARS`, then the older half is dropped); don't log per
  buffer/progress tick.

## UI / design system rules

Read `DESIGN.md`. In short:
- Raw colors / dp / sp values are allowed **only** in `ui/theme`. Everywhere else use
  `VynifyTheme.colors|type|spacing|shapes|sizes`.
- Screens are built from `ui/components`; add a component when a pattern repeats.
- Dark only. Amber accent marks selected/current state only.
- Composables are stateless; state lives in `ui/state` ViewModels.

## Tests

Unit-test pure logic where a bug would be costly or subtle (request rewriting, stream selection,
formatting, YouTube matching, Discogs parsing, play-next order). Don't write tests that only exercise Android framework or library glue, and keep
network-dependent tests out of the suite.

## Versioning

[Semantic Versioning](https://semver.org): the version lives in `VERSION` at the repo root
(`MAJOR.MINOR.PATCH`, nothing else: no `-<run>` or other suffix). Gradle derives
`versionCode = major * 1_000_000 + minor * 1_000 + patch` from it (`app/build.gradle.kts`, kept
in step with `update/AppVersion.kt`), so minor and patch stay ≤ 999.

A higher `VERSION` is what makes CI build and publish a new APK (see Signing & CI), so
**bump `VERSION` only when a commit changes the shipped app**: its code, resources, manifest,
dependencies or anything else in the build that ends up in the APK. Then bump it in that same
commit, by its Conventional Commit type:
- breaking change (`!` / `BREAKING CHANGE:`): **major** (`1.4.2` → `2.0.0`)
- `feat`: **minor** (`1.4.2` → `1.5.0`)
- any other type (`fix`, `perf`, `refactor`, `build`, ...): **patch** (`1.4.2` → `1.4.3`)

**Don't bump** for changes that leave the APK as it is: `docs` (README, `docs/` website,
`CLAUDE.md`, `DESIGN.md`), `ci` (workflows), `test` (unit tests only), `chore` (tooling) or
`style`. Such commits only run the unit tests in CI.

When several bumping commits are made in a row, bump from the previous commit's version, once
per commit. A bumping commit's summary ends with the new version in parentheses; a commit that
doesn't bump has no version suffix (see Commits).

## Commits

Use [Conventional Commits](https://www.conventionalcommits.org/en/v1.0.0/):

```
<type>(<optional scope>): <summary> [(<new version>)]

<optional body: what and why, wrapped at 72 chars>

<optional footer: BREAKING CHANGE: ..., Refs #123>
```

- **Types:** `feat` (user-visible feature), `fix` (bug fix), `perf`, `refactor` (no behaviour
  change), `test`, `docs`, `style` (formatting only), `build` (Gradle, dependencies),
  `ci`, `chore` (anything else, e.g. tooling).
- **Scopes** (optional, match the architecture): `engine`, `potoken`, `discogs`, `playback`,
  `ui`, `design`, `search`, `player`, `settings`, `deps`, `icon`.
- **Summary:** imperative mood, lowercase, no trailing period, ≤ 72 chars including the
  version, which ends it when the commit bumps `VERSION` (see Versioning)
  (`fix(playback): resume after audio focus loss (1.4.3)`, not `Fixed playback.`); without
  a bump there is no version (`docs: add faq to readme`).
- Breaking changes: `!` after the type/scope and a `BREAKING CHANGE:` footer.
- One logical change per commit; build and unit tests must pass at every commit.
- Dependency bumps: `build(deps): bump media3 to 1.12.0 (1.4.4)`.
- Never commit build outputs, `local.properties`, keystores or secrets (see `.gitignore`).

## README & website

The project has two public faces that must describe the app the same way:
- `README.md` (GitHub repo page)
- `docs/` — the static landing page served by **GitHub Pages** (branch `master`, folder
  `/docs`) at `https://filiprak.github.io/vynify/`, for SEO: `index.html` (meta description,
  Open Graph, JSON-LD `SoftwareApplication` + `FAQPage`), `sitemap.xml`, `robots.txt`,
  `og-image.png` (1200×630 social preview), `apple-touch-icon.png`, `.nojekyll`. Plain
  HTML/CSS, no build step, no external scripts, fonts or trackers.

**Whenever a change affects what the README or the page says** (features, scope, screenshots,
requirements such as minSdk, install/update steps, download URL, license, credits), update
**both** in the same commit:
- keep the feature list, FAQ answers and the JSON-LD (`description`, FAQ text, `screenshot`
  list) in `docs/index.html` consistent with each other and with the README;
- new or changed screenshots go in `docs/screenshots/` (used by both); regenerate
  `og-image.png` if the ones it shows change;
- bump `<lastmod>` in `docs/sitemap.xml` to the commit date when `index.html` changes.
- Only claim what the app actually does (see Scope); keep the "Not affiliated with YouTube,
  Google or Discogs" footer.
- The page follows `DESIGN.md` colors (dark, amber accent); check it renders on desktop and
  mobile widths (e.g. headless Chrome `--screenshot`).

## Licensing

This project is **GPL-3.0** (`LICENSE`). Keep it that way.
