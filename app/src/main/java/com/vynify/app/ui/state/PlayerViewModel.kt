package com.vynify.app.ui.state

import android.app.Application
import android.content.ComponentName
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.vynify.app.diag.DiagLog
import com.vynify.app.diag.LogRedactor
import com.vynify.app.engine.MusicEngine
import com.vynify.app.engine.ResolvedTrack
import com.vynify.app.engine.Track
import com.vynify.app.engine.TrackSequence
import com.vynify.app.playback.PlaybackQueue
import com.vynify.app.playback.PlaybackService
import com.vynify.app.playback.ResolvedCache
import com.vynify.app.playback.toMetadata
import com.vynify.app.playback.toTrack
import com.vynify.app.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class PlayerUiState(
    val track: Track? = null,
    val isPlaying: Boolean = false,
    /** Extracting the stream, or the player is buffering. */
    val loading: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val error: String? = null,
    /** Start over from the first search result after the last one. */
    val loop: Boolean = false,
    /** Auto-play a random result instead of the next one. */
    val shuffle: Boolean = false,
)

/** Starting a track took too long (a hung request, or the player service didn't connect). */
class PlaybackTimeoutException : Exception("Loading the track took too long. Try again.")

/** Connects to [PlaybackService] via a MediaController and exposes its state to the UI. */
class PlayerViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private var controller: MediaController? = null
    private val connected = CompletableDeferred<MediaController>()
    private var playJob: Job? = null
    private var resolving = false

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = syncFromPlayer()
        override fun onPlayerError(error: PlaybackException) {
            // The service retries only while playback is wanted (see PlaybackService)
            val message = if (controller?.playWhenReady == true) RETRYING else FAILED
            _state.update { it.copy(error = message, loading = false) }
        }
    }

    init {
        viewModelScope.launch {
            val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
            val c = MediaController.Builder(app, token).buildAsync().await()
            controller = c
            connected.complete(c)
            c.addListener(listener)
            syncFromPlayer()
            // Restore the track if the service was already playing (e.g. app reopened)
            c.currentMediaItem?.let { item -> _state.update { it.copy(track = item.toTrack()) } }
            tickPosition()
        }
        viewModelScope.launch {
            SettingsStore.loop.collect { loop -> _state.update { it.copy(loop = loop) } }
        }
        viewModelScope.launch {
            SettingsStore.shuffle.collect { shuffle -> _state.update { it.copy(shuffle = shuffle) } }
        }
    }

    /**
     * Plays [track]; when it ends, playback continues through [sequence] (the search results).
     * Tapping the track that is already playing (or loading) doesn't restart it, but what plays
     * after it still follows [sequence].
     */
    fun play(track: Track, sequence: TrackSequence?) {
        if (isCurrent(track)) {
            if (resolving) PlaybackQueue.start(sequence) else PlaybackQueue.switchTo(sequence)
            return
        }
        PlaybackQueue.start(sequence)
        startPlayback(track)
    }

    private fun isCurrent(track: Track): Boolean {
        if (track.id != _state.value.track?.id) return false
        if (resolving) return true
        val c = controller ?: return false
        return c.currentMediaItem?.mediaId == track.id &&
            c.playerError == null && c.playbackState != Player.STATE_ENDED
    }

    /**
     * Resolves and plays [track]. With [skipUnplayable] (Next), results that can't be played are
     * skipped like auto-next does; a tapped track that can't be played shows an error instead.
     */
    private fun startPlayback(track: Track, skipUnplayable: Boolean = false) {
        playJob?.cancel()
        controller?.pause()
        resolving = true
        _state.update { PlayerUiState(track = track, loading = true, loop = it.loop, shuffle = it.shuffle) }
        playJob = viewModelScope.launch {
            try {
                // A tap right after launch may arrive before the service connection is up
                val c = withTimeoutOrNull(STEP_TIMEOUT_MS) { connected.await() }
                    ?: throw PlaybackTimeoutException()
                val resolved = resolvePlayable(track, skipUnplayable)
                ResolvedCache.put(resolved)
                c.setMediaItem(
                    MediaItem.Builder()
                        .setMediaId(resolved.track.id)
                        .setMediaMetadata(resolved.track.toMetadata())
                        .build()
                )
                c.prepare()
                c.play()
                _state.update { it.copy(track = resolved.track) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DiagLog.w("Player", "Could not play ${LogRedactor.trackLabel(track)}", e)
                // Drop the previous track's items, so Next / Previous / Play act on the track
                // shown (Play tries it again) instead of the old queue
                controller?.run {
                    stop()
                    clearMediaItems()
                }
                _state.update { it.copy(loading = false, error = e.userMessage()) }
            } finally {
                // A newer tap may have taken over while this one was being cancelled
                if (playJob === coroutineContext.job) finishResolving()
            }
        }
    }

    private suspend fun resolvePlayable(track: Track, skipUnplayable: Boolean): ResolvedTrack {
        var candidate = track
        var skipped = 0
        while (true) {
            try {
                return bounded { MusicEngine.resolve(candidate) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!skipUnplayable || ++skipped >= PlaybackQueue.MAX_SKIPS) throw e
                candidate = bounded { PlaybackQueue.next(candidate) } ?: throw e
                _state.update { it.copy(track = candidate) }
            }
        }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        when {
            // The shown track could not be resolved: try it again
            c.mediaItemCount == 0 -> _state.value.track?.let { startPlayback(it) }
            c.isPlaying -> c.pause()
            c.playbackState == Player.STATE_ENDED -> { c.seekTo(0); c.play() }
            c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0 -> { c.prepare(); c.play() }
            else -> c.play()
        }
    }

    /** Next result: the one already queued by the service, else resolved now. */
    fun skipNext() {
        val c = controller ?: return
        if (!resolving && c.currentMediaItem != null && c.hasNextMediaItem()) {
            c.seekToNextMediaItem()
            c.resume()
            return
        }
        // The controller knows about a skip right away, the UI state only once its events
        // arrive: after a quick double tap, go on from the track actually loaded
        val current = (if (resolving) null else c.currentMediaItem?.toTrack()) ?: _state.value.track ?: return
        playJob?.cancel()
        resolving = true
        _state.update { it.copy(track = current, loading = true, error = null) }
        playJob = viewModelScope.launch {
            var handedOver = false
            try {
                val next = bounded { PlaybackQueue.next(current) }
                if (next != null) {
                    playJob = null // this job is done; don't let startPlayback cancel it
                    handedOver = true
                    startPlayback(next, skipUnplayable = true)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                DiagLog.w("Player", "No next track after ${LogRedactor.trackLabel(current)}", e)
            } finally {
                if (!handedOver && playJob === coroutineContext.job) finishResolving()
            }
        }
    }

    /** The current resolution ended (played, failed or found nothing): loading follows the player again. */
    private fun finishResolving() {
        resolving = false
        if (controller == null) _state.update { it.copy(loading = false) } else syncFromPlayer()
    }

    /**
     * Runs [block] (blocking network work) in the background and waits for it at most
     * [STEP_TIMEOUT_MS]. Cancelling or timing out returns at once instead of waiting for the
     * blocking call to finish, so neither a hung request nor a pile-up of quick taps can keep
     * the track loading forever.
     */
    private suspend fun <T> bounded(block: suspend () -> T): T {
        val work = viewModelScope.async(Dispatchers.IO) { block() }
        try {
            withTimeoutOrNull(STEP_TIMEOUT_MS) { work.join() } ?: throw PlaybackTimeoutException()
            return work.await()
        } finally {
            work.cancel()
        }
    }

    /**
     * Back to the start of the track, or to the previous one when near its start. While a track
     * is loading, cancels it and goes back to the start of the one that was playing.
     */
    fun skipPrevious() {
        val c = controller ?: return
        if (resolving) {
            // Give up on the track being loaded and go back to the one the player still holds
            playJob?.cancel()
            playJob = null
            finishResolving()
            if (c.currentMediaItem == null) return
            c.seekTo(0)
            c.resume()
            return
        }
        c.seekToPrevious()
        c.resume()
    }

    private fun MediaController.resume() {
        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) prepare()
        play()
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun seekBy(deltaMs: Long) {
        val c = controller ?: return
        seekTo((c.currentPosition + deltaMs).coerceIn(0, c.duration.coerceAtLeast(0)))
    }

    fun dismissError() = _state.update { it.copy(error = null) }

    fun toggleLoop() = SettingsStore.setLoop(!SettingsStore.loop.value)

    fun toggleShuffle() = SettingsStore.setShuffle(!SettingsStore.shuffle.value)

    private fun syncFromPlayer() {
        val c = controller ?: return
        _state.update {
            it.copy(
                // Follows auto-next; while a tapped track resolves, keep showing that one
                track = if (resolving) it.track else c.currentMediaItem?.toTrack() ?: it.track,
                error = when {
                    // Nothing loaded (the shown track could not be resolved): keep its error
                    resolving || c.currentMediaItem == null -> it.error
                    // Cleared by moving to another track, or once a retried track plays again
                    c.isPlaying || c.currentMediaItem?.mediaId != it.track?.id -> null
                    // Paused, or the service gave up on the track: no longer retrying
                    it.error == RETRYING && !c.playWhenReady -> FAILED
                    else -> it.error
                },
                isPlaying = c.isPlaying,
                loading = resolving || (c.playWhenReady && c.playbackState == Player.STATE_BUFFERING),
                positionMs = c.currentPosition,
                durationMs = c.duration.takeIf { d -> d > 0 } ?: it.track?.durationSec?.times(1000) ?: 0,
            )
        }
    }

    private suspend fun tickPosition() {
        while (viewModelScope.isActive) {
            if (controller?.isPlaying == true) syncFromPlayer()
            delay(500)
        }
    }

    private companion object {
        /** Longest wait for one step of starting a track (finding it, resolving its stream). */
        const val STEP_TIMEOUT_MS = 40_000L
        const val RETRYING = "Playback failed. Retrying…"
        const val FAILED = "Playback failed"
    }

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }
}
