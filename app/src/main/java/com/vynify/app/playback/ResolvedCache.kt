package com.vynify.app.playback

import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import com.vynify.app.engine.ResolvedTrack
import java.util.concurrent.ConcurrentHashMap

/**
 * Resolved streams, keyed by track URL (which is also the MediaItem's mediaId). The UI resolves a
 * track before asking the service to play it; the service and its media source factory read it
 * from here. Everything runs in one process, so a plain in-memory map is enough.
 */
object ResolvedCache {
    private val map = ConcurrentHashMap<String, ResolvedTrack>()

    fun put(resolved: ResolvedTrack) {
        // Only the current track matters for a single-track player; keep the map tiny.
        if (map.size > 8) map.clear()
        map[resolved.track.url] = resolved
    }

    operator fun get(url: String): ResolvedTrack? = map[url]
}

fun ResolvedTrack.toMediaItem(): MediaItem = MediaItem.Builder()
    .setMediaId(track.url)
    .setUri(audio.content)
    .setMediaMetadata(track.toMetadata())
    .build()

fun com.vynify.app.engine.Track.toMetadata(): MediaMetadata = MediaMetadata.Builder()
    .setTitle(title)
    .setArtist(artist)
    .setArtworkUri(thumbnailUrl?.toUri())
    .setDurationMs(if (durationSec > 0) durationSec * 1000 else null)
    .setIsPlayable(true)
    .setIsBrowsable(false)
    .build()
