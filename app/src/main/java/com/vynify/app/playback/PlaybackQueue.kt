package com.vynify.app.playback

import com.vynify.app.engine.RandomPicker
import com.vynify.app.engine.Track
import com.vynify.app.engine.TrackSequence
import com.vynify.app.engine.next
import com.vynify.app.settings.SettingsStore
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * What plays after the current track: the search results it was started from. Set by the UI
 * when a result is tapped, read by [PlaybackService] to queue up the next track.
 */
object PlaybackQueue {
    /** Unplayable results skipped in a row before moving on gives up. */
    const val MAX_SKIPS = 5

    @Volatile
    private var sequence: TrackSequence? = null

    /** Shuffle mode's memory of recent picks, fresh for every new sequence. */
    @Volatile
    private var picker = RandomPicker()

    private val _requeue = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when the sequence changed under the playing track, so its next track is stale. */
    val requeue: SharedFlow<Unit> = _requeue.asSharedFlow()

    fun start(sequence: TrackSequence?) {
        this.sequence = sequence
        picker = RandomPicker()
    }

    /** Switches to [sequence] while its track keeps playing: the queued next track is replaced. */
    fun switchTo(sequence: TrackSequence?) {
        start(sequence)
        _requeue.tryEmit(Unit)
    }

    /**
     * The track after [track]: a random result in shuffle mode, else the following one,
     * restarting from the first result when looping is on.
     */
    suspend fun next(track: Track): Track? = sequence?.next(
        track,
        loop = SettingsStore.loop.value,
        shuffle = picker.takeIf { SettingsStore.shuffle.value },
    )
}
