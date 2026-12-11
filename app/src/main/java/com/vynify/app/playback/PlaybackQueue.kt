package com.vynify.app.playback

import com.vynify.app.engine.Track
import com.vynify.app.engine.TrackSequence
import com.vynify.app.engine.next
import com.vynify.app.settings.SettingsStore

/**
 * What plays after the current track: the search results it was started from. Set by the UI
 * when a result is tapped, read by [PlaybackService] to queue up the next track.
 */
object PlaybackQueue {
    @Volatile
    private var sequence: TrackSequence? = null

    fun start(sequence: TrackSequence?) {
        this.sequence = sequence
    }

    /** The track after [track], restarting from the first result when looping is on. */
    suspend fun next(track: Track): Track? = sequence?.next(track, SettingsStore.loop.value)
}
