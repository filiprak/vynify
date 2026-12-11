package com.vynify.app.engine

import kotlin.random.Random
import kotlinx.coroutines.CancellationException

/** The order in which search results play: what comes after a track, and where a loop restarts. */
interface TrackSequence {
    suspend fun first(): Track?

    /** The track after [track], loading further result pages if needed; null at the end. */
    suspend fun after(track: Track): Track?
}

/** Next track, wrapping around to the first one when [loop] is on. */
suspend fun TrackSequence.next(track: Track, loop: Boolean): Track? =
    after(track) ?: if (loop) first() else null

/** Songs / Videos results: plays the list in order. */
class ListSequence(private val list: PagedList<Track>) : TrackSequence {
    override suspend fun first(): Track? = if (list.loadUntil(0)) list.items.first() else null

    override suspend fun after(track: Track): Track? {
        val index = list.items.indexOfFirst { it.id == track.id }
        if (index < 0) return null
        return if (list.loadUntil(index + 1)) list.items[index + 1] else null
    }
}

/**
 * Advanced (Discogs) results: plays an album's tracklist, then the next album's, through all
 * result pages.
 */
class AlbumSequence(
    private val albums: PagedList<Album>,
    private val tracklist: suspend (Album) -> List<Track>,
) : TrackSequence {
    override suspend fun first(): Track? = firstTrackFrom(0)

    override suspend fun after(track: Track): Track? {
        val albumIndex = albums.items.indexOfFirst { it.id == track.albumId }
        if (albumIndex < 0) return null
        val tracks = tracksOf(albums.items[albumIndex])
        val index = tracks.indexOfFirst { it.id == track.id }
        if (index >= 0 && index + 1 < tracks.size) return tracks[index + 1]
        return firstTrackFrom(albumIndex + 1)
    }

    /** First track of the first album from [start] that has one, loading pages as needed. */
    private suspend fun firstTrackFrom(start: Int): Track? {
        var i = start
        var tried = 0
        while (tried < MAX_EMPTY_ALBUMS) {
            if (!albums.loadUntil(i)) return null
            tracksOf(albums.items[i]).firstOrNull()?.let { return it }
            i++
            tried++
        }
        return null
    }

    private suspend fun tracksOf(album: Album): List<Track> = try {
        tracklist(album)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        emptyList()
    }

    private companion object {
        /** Albums without a usable tracklist skipped in a row before giving up. */
        const val MAX_EMPTY_ALBUMS = 10
    }
}

/** A playlist in order. Reads the playlist on every step, so edits take effect right away. */
class PlaylistSequence(private val tracks: () -> List<Track>) : TrackSequence {
    override suspend fun first(): Track? = tracks().firstOrNull()

    override suspend fun after(track: Track): Track? {
        val list = tracks()
        val index = list.indexOfFirst { it.id == track.id }
        return if (index >= 0) list.getOrNull(index + 1) else null
    }
}

/**
 * Playlist shuffle: every track is a random one from the playlist, avoiding the recently played
 * ones. Never ends while there are other tracks, so looping doesn't apply.
 */
class ShuffleSequence(
    /** Read on every pick, so adding or removing a track takes effect right away. */
    private val tracks: () -> List<Track>,
    private val random: Random = Random.Default,
) : TrackSequence {
    private val recent = ArrayDeque<String>()

    override suspend fun first(): Track? = pick(current = null)

    override suspend fun after(track: Track): Track? = pick(current = track)

    private fun pick(current: Track?): Track? = synchronized(recent) {
        val others = tracks().filter { it.id != current?.id }
        // Few tracks to choose from: a recent one is fine, just not the same one again
        val pool = others.filter { it.id !in recent }.ifEmpty { others }
        val choice = pool.randomOrNull(random) ?: return null
        recent.remove(choice.id)
        recent.addLast(choice.id)
        // Remember most of the playlist, so a short one still cycles through all of its tracks
        val memory = minOf(RECENT_SIZE, others.size)
        while (recent.size > memory) recent.removeFirst()
        choice
    }

    private companion object {
        /** Tracks not repeated for this many picks, when there are enough to choose from. */
        const val RECENT_SIZE = 50
    }
}

/** Loads pages until [index] exists; false at the end of the results or after a failure. */
private suspend fun <T> PagedList<T>.loadUntil(index: Int): Boolean {
    var loads = 0
    while (index >= items.size) {
        if (loads++ >= MAX_PAGE_LOADS || !loadOrFalse()) return false
    }
    return true
}

/** Pages loaded in a row for one step before giving up (guards against pages of duplicates). */
private const val MAX_PAGE_LOADS = 5

private suspend fun <T> PagedList<T>.loadOrFalse(): Boolean = try {
    loadMore()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    false
}
