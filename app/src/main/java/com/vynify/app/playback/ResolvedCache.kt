package com.vynify.app.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.vynify.app.engine.MatchSource
import com.vynify.app.engine.Origin
import com.vynify.app.engine.ResolvedTrack
import com.vynify.app.engine.Track

/**
 * Resolved streams, keyed by track id (which is also the MediaItem's mediaId). Tracks are resolved
 * before they reach the player (by the UI on tap, by the service when queueing the next one);
 * the media source factory reads them from here. One process, so an in-memory map is enough.
 */
object ResolvedCache {
    // Only the current, previous and next tracks matter; keep the most recent few.
    private val map = object : LinkedHashMap<String, ResolvedTrack>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ResolvedTrack>?) = size > 8
    }

    fun put(resolved: ResolvedTrack) = synchronized(map) { map[resolved.track.id] = resolved }

    operator fun get(id: String): ResolvedTrack? = synchronized(map) { map[id] }
}

fun ResolvedTrack.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(track.id)
    .setUri(audio.content)
    .setMediaMetadata(track.toMetadata())
    .build()

private const val EXTRA_ORIGIN = "vynify.origin"
private const val EXTRA_YOUTUBE_URL = "vynify.youtubeUrl"
private const val EXTRA_ALBUM_ID = "vynify.albumId"
private const val EXTRA_MATCH_SOURCE = "vynify.matchSource"
private const val EXTRA_MATCH_TITLE = "vynify.matchTitle"

fun Track.toMetadata(): MediaMetadata = MediaMetadata.Builder()
    .setTitle(title)
    .setArtist(artist)
    .setAlbumTitle(album)
    .setArtworkUri(thumbnailUrl?.toUri())
    .setDurationMs(if (durationSec > 0) durationSec * 1000 else null)
    .setIsPlayable(true)
    .setIsBrowsable(false)
    .setExtras(
        Bundle().apply {
            putString(EXTRA_ORIGIN, origin.name)
            putString(EXTRA_YOUTUBE_URL, youtubeUrl)
            putString(EXTRA_ALBUM_ID, albumId)
            putString(EXTRA_MATCH_SOURCE, matchSource?.name)
            putString(EXTRA_MATCH_TITLE, matchTitle)
        }
    )
    .build()

/** Rebuilds the [Track] a media item was made from. */
fun MediaItem.toTrack(): Track {
    val extras = mediaMetadata.extras
    val origin = extras?.getString(EXTRA_ORIGIN)?.let { runCatching { Origin.valueOf(it) }.getOrNull() }
        ?: Origin.YOUTUBE
    return Track(
        id = mediaId,
        title = mediaMetadata.title?.toString().orEmpty(),
        artist = mediaMetadata.artist?.toString().orEmpty(),
        durationSec = (mediaMetadata.durationMs ?: 0) / 1000,
        thumbnailUrl = mediaMetadata.artworkUri?.toString(),
        origin = origin,
        youtubeUrl = extras?.getString(EXTRA_YOUTUBE_URL) ?: mediaId.takeIf { origin == Origin.YOUTUBE },
        album = mediaMetadata.albumTitle?.toString(),
        albumId = extras?.getString(EXTRA_ALBUM_ID),
        matchSource = extras?.getString(EXTRA_MATCH_SOURCE)
            ?.let { runCatching { MatchSource.valueOf(it) }.getOrNull() },
        matchTitle = extras?.getString(EXTRA_MATCH_TITLE),
    )
}
