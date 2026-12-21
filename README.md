<p align="center">
  <img src="docs/icon.svg" width="128" height="128" alt="Vynify app icon">
</p>
<h1 align="center">Vynify</h1>
<p align="center"><a href="https://filiprak.github.io/vynify/">filiprak.github.io/vynify</a></p>

A minimal Android music player: search **YouTube Music** or **YouTube** and play a track, with
playback continuing in the background (notification, lock-screen and headset controls).
Playback continues through the search results, optionally in a loop. Every track, YouTube
Music song or YouTube video, is played at the same standard volume, so the level doesn't jump
from one track to the next (uses YouTube's loudness data; can be turned off in Settings).

<p align="center">
  <img src="docs/screenshots/discogs.jpg" width="200" alt="Discogs tab: 1980s electronic vinyl albums">
  <img src="docs/screenshots/album.jpg" width="200" alt="Discogs album tracklist: Songs From The Big Chair">
  <img src="docs/screenshots/yt-music.jpg" width="200" alt="YT Music search for a-ha with the mini player">
  <img src="docs/screenshots/now-playing.jpg" width="200" alt="Now Playing: Take on Me">
</p>

- **Discogs** tab browses the [Discogs](https://www.discogs.com) catalog with every filter its
  search offers (genre, style, format, years, country, label, artist, credits, catalog number,
  barcode, ...) and a choice of order, set on a Filters screen and remembered between launches;
  tracks are matched to YouTube Music (or a YouTube video) when played. It needs a free Discogs
  personal access token, entered in the app's Settings
  ([generate one here](https://www.discogs.com/settings/developers)).
- **Playlists**: add songs, or whole albums from Discogs, and play them in order or
  shuffled.
- **Report a problem** (Settings) opens a pre-filled GitHub issue with an anonymous playback
  log: errors and video ids only, never titles, searches, links, IP addresses or tokens. You
  review it before submitting (needs a GitHub account). **View log** shows the log in the app,
  filterable by text and level, and copies the entries shown to the clipboard.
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

## Credits

YouTube search and stream extraction are powered by
[NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) by
[Team NewPipe](https://newpipe.net), licensed under GPL-3.0. Thank you!

License: GPL-3.0.
