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
import com.vynify.app.engine.MusicEngine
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
)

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
            _state.update { it.copy(error = "Playback failed. Try again.", loading = false) }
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
    }

    /** Plays [track]; when it ends, playback continues through [sequence] (the search results). */
    fun play(track: Track, sequence: TrackSequence?) {
        playJob?.cancel()
        controller?.pause()
        resolving = true
        PlaybackQueue.start(sequence)
        _state.update { PlayerUiState(track = track, loading = true, loop = it.loop) }
        playJob = viewModelScope.launch {
            try {
                // A tap right after launch may arrive before the service connection is up
                val c = connected.await()
                val resolved = withContext(Dispatchers.IO) { MusicEngine.resolve(track) }
                ResolvedCache.put(resolved)
                c.setMediaItem(
                    MediaItem.Builder()
                        .setMediaId(track.id)
                        .setMediaMetadata(resolved.track.toMetadata())
                        .build()
                )
                c.prepare()
                c.play()
                _state.update { it.copy(track = resolved.track) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = e.userMessage()) }
            } finally {
                resolving = false
            }
        }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        when {
            c.isPlaying -> c.pause()
            c.playbackState == Player.STATE_ENDED -> { c.seekTo(0); c.play() }
            c.playbackState == Player.STATE_IDLE && c.mediaItemCount > 0 -> { c.prepare(); c.play() }
            else -> c.play()
        }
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

    private fun syncFromPlayer() {
        val c = controller ?: return
        _state.update {
            it.copy(
                // Follows auto-next; while a tapped track resolves, keep showing that one
                track = if (resolving) it.track else c.currentMediaItem?.toTrack() ?: it.track,
                error = if (!resolving && c.currentMediaItem?.mediaId != it.track?.id) null else it.error,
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

    override fun onCleared() {
        controller?.removeListener(listener)
        controller?.release()
        controller = null
    }
}
