<p align="center">
  <img src="docs/icon.svg" width="128" height="128" alt="Vynify app icon">
</p>
<h1 align="center">Vynify</h1>

A minimal Android music player: search **YouTube Music** or **YouTube** and play a track, with
playback continuing in the background (notification, lock-screen and headset controls).
Playback continues through the search results, optionally in a loop.

- **Advanced search** browses the [Discogs](https://www.discogs.com) catalog by genre and year;
  tracks are matched to YouTube Music (or a YouTube video) when played. It needs a free Discogs
  personal access token, entered in the app's Settings
  ([generate one here](https://www.discogs.com/settings/developers)).
- **Favorites**: keep Discogs albums and shuffle-play random tracks across all of them.
- Kotlin, Jetpack Compose, Media3 (ExoPlayer + MediaSession)
- On-device YouTube extraction: no YouTube API keys, no accounts
- Android 10+ (API 29)

## Download

**[⬇ Download the latest APK](https://github.com/filiprak/vynify/releases/download/latest/vynify.apk)**
(built automatically from the newest commit on `master`)

Open the link on your phone and allow installing from your browser when Android asks.
New builds install over the previous one; later you can update from the app itself
(**Settings → Updates → Check for updates**). Versioned builds are on the
[Releases](https://github.com/filiprak/vynify/releases) page.

Build: see `CLAUDE.md`. Design system: see `DESIGN.md`.

License: GPL-3.0.
