package com.vynify.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.vynify.app.MainActivity
import com.vynify.app.engine.MusicEngine
import com.vynify.app.engine.ResolvedTrack
import com.vynify.app.engine.Track
import com.vynify.app.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Hosts the player so audio keeps going with the app in the background, and provides the
 * media notification, lock-screen and Bluetooth controls through its MediaSession.
 *
 * Plays through search results: while a track plays, the next result from [PlaybackQueue] is
 * resolved and appended to the player's playlist, so it follows without a gap. A track that
 * fails is retried from where it stopped for a few seconds, then skipped. An expired stream
 * (HTTP error) is resolved again once. Pausing stops the retries; the track stays failed until
 * the user presses play.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: MediaSession? = null
    private var prefetchJob: Job? = null
    private var retryJob: Job? = null

    /** When the current track started failing (elapsed realtime), 0 if it is not failing. */
    private var failingSince = 0L

    /** The track whose stream was already resolved again after an HTTP error. */
    private var refreshedId: String? = null

    /** A failed track is being skipped, but the next one is still being resolved. */
    private var skipPending = false

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(YoutubeMediaSourceFactory())
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.addListener(QueueListener(player))

        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .setCallback(Callback())
            .build()

        // Toggling loop or shuffle, or the UI switching to other results under the playing track, changes
        // what comes next: drop and re-queue the next track
        scope.launch {
            merge(SettingsStore.loop.drop(1), SettingsStore.shuffle.drop(1), PlaybackQueue.requeue).collect {
                player.removeUpcoming()
                prefetchNext(player)
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private inner class QueueListener(private val player: Player) : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            clearFailure()
            if (mediaItem?.mediaId != refreshedId) refreshedId = null
            // Keep one previous track (for "previous") and drop older ones
            val index = player.currentMediaItemIndex
            if (index > 1) player.removeMediaItems(0, index - 1)
            prefetchNext(player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // The track recovered: a later error starts a fresh retry window
            if (isPlaying) {
                failingSince = 0L
                refreshedId = null
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Paused (by the user, or a newly tapped track is resolving): stop retrying and
            // skipping; pressing play prepares the track again
            if (!playWhenReady) clearFailure()
        }

        override fun onPlayerError(error: PlaybackException) {
            Log.w(TAG, "Playback error: ${error.errorCodeName}", error)
            retryJob?.cancel()
            if (!player.playWhenReady) return
            val now = SystemClock.elapsedRealtime()
            if (failingSince == 0L) failingSince = now
            if (now - failingSince >= RETRY_WINDOW_MS) {
                skipFailed(player)
                return
            }
            val item = player.currentMediaItem
            retryJob = scope.launch {
                if (error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS &&
                    item != null && item.mediaId != refreshedId
                ) {
                    // Most likely the stream URL expired (e.g. resumed hours later): the same
                    // source would fail forever, so resolve the track again
                    refreshedId = item.mediaId
                    refresh(player, item)
                } else {
                    delay(RETRY_DELAY_MS)
                }
                // prepare() after an error resumes from the current position
                player.prepare()
            }
        }
    }

    private fun clearFailure() {
        failingSince = 0L
        skipPending = false
        retryJob?.cancel()
    }

    /** Resolves [item] again and swaps it in for the current item, keeping the position. */
    private suspend fun refresh(player: Player, item: MediaItem) {
        val resolved = try {
            withContext(Dispatchers.IO) { MusicEngine.resolve(item.toTrack()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not resolve ${item.mediaId} again: ${e.message}")
            return
        }
        ResolvedCache.put(resolved)
        if (player.currentMediaItem?.mediaId != item.mediaId) return
        // A new item, so the media source is built again from the fresh stream
        val index = player.currentMediaItemIndex
        player.addMediaItem(index + 1, resolved.toMediaItem())
        player.seekTo(index + 1, player.currentPosition)
        player.removeMediaItem(index)
    }

    /** Gives up on the current track: plays the next one, now or once it is resolved. */
    private fun skipFailed(player: Player) {
        failingSince = 0L
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
            player.prepare()
        } else {
            skipPending = true
            if (prefetchJob?.isActive != true) prefetchNext(player)
        }
    }

    /** Resolves the result after the current track and appends it, unless one is already queued. */
    private fun prefetchNext(player: Player) {
        prefetchJob?.cancel()
        val current = player.currentMediaItem ?: return
        if (player.currentMediaItemIndex < player.mediaItemCount - 1) return
        prefetchJob = scope.launch {
            val next = try {
                resolveNext(current.toTrack())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "No next track: ${e.message}")
                null
            }
            if (player.currentMediaItem?.mediaId != current.mediaId) return@launch
            if (next == null) {
                // Nothing more to play after a failed track: stop retrying it (the UI shows it failed)
                if (skipPending) {
                    skipPending = false
                    player.pause()
                }
                return@launch
            }
            player.addMediaItem(next.toMediaItem())
            // The current track may have ended or failed while the next one was resolved
            if (skipPending || player.playbackState == Player.STATE_ENDED) {
                player.seekTo(player.mediaItemCount - 1, 0)
                player.prepare()
                player.play()
            }
        }
    }

    /** The first playable result after [track], skipping a few that can't be played. */
    private suspend fun resolveNext(track: Track): ResolvedTrack? {
        var candidate = PlaybackQueue.next(track)
        var attempts = 0
        while (candidate != null && attempts++ < PlaybackQueue.MAX_SKIPS) {
            try {
                return withContext(Dispatchers.IO) { MusicEngine.resolve(candidate) }
                    .also(ResolvedCache::put)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not on YouTube or not playable: skip to the following result
                Log.w(TAG, "Skipping ${candidate.title}: ${e.message}")
                candidate = PlaybackQueue.next(candidate)
            }
        }
        return null
    }

    private fun Player.removeUpcoming() {
        val from = currentMediaItemIndex + 1
        if (from < mediaItemCount) removeMediaItems(from, mediaItemCount)
    }

    /**
     * Media items arriving from controllers carry only an id and metadata. Attach the stream
     * URI here, resolving the track if the UI has not already done so.
     */
    private inner class Callback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = scope.future(Dispatchers.IO) {
            mediaItems.map { item ->
                val resolved = ResolvedCache[item.mediaId]
                    ?: MusicEngine.resolve(item.toTrack()).also(ResolvedCache::put)
                resolved.toMediaItem()
            }.toMutableList()
        }
    }

    private companion object {
        const val TAG = "PlaybackService"

        /** How long a failing track is retried before it is skipped. */
        const val RETRY_WINDOW_MS = 5_000L

        /** Pause between retries of a failing track. */
        const val RETRY_DELAY_MS = 1_000L
    }
}
