package com.vynify.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.os.SystemClock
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
import com.vynify.app.diag.DiagLog
import com.vynify.app.diag.LogRedactor
import com.vynify.app.engine.MusicEngine
import com.vynify.app.engine.NoMatchException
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Hosts the player so audio keeps going with the app in the background, and provides the
 * media notification, lock-screen and Bluetooth controls through its MediaSession.
 *
 * Plays through search results: while a track plays, the next result from [PlaybackQueue] is
 * resolved and appended to the player's playlist, so it follows without a gap. A track that
 * fails is retried from where it stopped, with growing pauses, its stream resolved again now and
 * then (see [RetryPolicy]); after 30 s of failing it is skipped. While the device is offline the
 * track is never skipped: retries wait for the connection. Pausing stops the retries; the track
 * stays failed until the user presses play.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: MediaSession? = null
    private var prefetchJob: Job? = null
    private var retryJob: Job? = null
    private lateinit var network: NetworkMonitor
    private lateinit var normalizer: VolumeNormalizer

    /** When the current track started failing (elapsed realtime), 0 if it is not failing. */
    private var failingSince = 0L

    /** Retries of the failing track so far. */
    private var retries = 0

    /** When the failing track's stream was last resolved again (elapsed realtime), 0 if not yet. */
    private var lastRefreshAt = 0L

    /** A failing track's item is being swapped for a freshly resolved one: not a new track. */
    private var swapping = false

    /** A failed track is being skipped, but the next one is still being resolved. */
    private var skipPending = false

    override fun onCreate() {
        super.onCreate()
        network = NetworkMonitor(this)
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
        normalizer = VolumeNormalizer(player)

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
        scope.launch {
            SettingsStore.normalizeVolume.collect { normalizer.enabled = it }
        }
        scope.launch {
            network.online.drop(1).collect { DiagLog.i(TAG, if (it) "Connection is back" else "Connection lost") }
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
        network.close()
        normalizer.release()
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    private inner class QueueListener(private val player: Player) : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (!swapping) clearFailure()
            // Keep one previous track (for "previous") and drop older ones
            val index = player.currentMediaItemIndex
            if (index > 1) player.removeMediaItems(0, index - 1)
            prefetchNext(player)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // The track recovered: a later error starts a fresh retry window
            if (isPlaying) resetFailure()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            // Paused (by the user, or a newly tapped track is resolving): stop retrying and
            // skipping; pressing play prepares the track again
            if (!playWhenReady) clearFailure()
        }

        override fun onPlayerError(error: PlaybackException) {
            retryJob?.cancel()
            val now = SystemClock.elapsedRealtime()
            DiagLog.w(
                TAG,
                "Playback error ${error.errorCodeName} on ${player.currentMediaItem.label()} at " +
                    "${player.currentPosition / 1000} s (retry $retries, failing for " +
                    "${if (failingSince == 0L) 0 else (now - failingSince) / 1000} s, " +
                    "online ${network.online.value})",
                error,
            )
            if (!player.playWhenReady) return
            if (failingSince == 0L) failingSince = now
            if (network.online.value && RetryPolicy.shouldSkip(now - failingSince)) {
                DiagLog.w(TAG, "Giving up on ${player.currentMediaItem.label()}: skipping it")
                skipFailed(player)
                return
            }
            val item = player.currentMediaItem
            val attempt = retries++
            retryJob = scope.launch {
                if (!network.online.value) {
                    DiagLog.i(TAG, "Offline: waiting for the connection before retrying")
                    // Offline: the next tracks would fail too, so don't skip; retry once the
                    // connection is back (or after a while, in case it is reported wrongly)
                    withTimeoutOrNull(RetryPolicy.MAX_DELAY_MS) { network.online.first { it } }
                    failingSince = SystemClock.elapsedRealtime()
                    retries = 0
                } else {
                    val sinceRefresh = lastRefreshAt.takeIf { it > 0 }?.let { now - it }
                    val refreshed = item != null &&
                        RetryPolicy.shouldRefresh(attempt, error.isStreamError(), sinceRefresh) &&
                        refresh(player, item)
                    if (refreshed) DiagLog.i(TAG, "Resolved ${item.label()} again")
                    else delay(RetryPolicy.delayMs(attempt))
                }
                // prepare() after an error resumes from the current position
                if (player.playWhenReady) player.prepare()
            }
        }
    }

    private fun resetFailure() {
        failingSince = 0L
        retries = 0
        lastRefreshAt = 0L
    }

    private fun clearFailure() {
        resetFailure()
        skipPending = false
        retryJob?.cancel()
    }

    /**
     * Resolves [item] again (its stream URL may have expired or been throttled) and swaps it in
     * for the current item, keeping the position. False if it could not be resolved.
     */
    private suspend fun refresh(player: Player, item: MediaItem): Boolean {
        lastRefreshAt = SystemClock.elapsedRealtime()
        val resolved = try {
            withContext(Dispatchers.IO) { MusicEngine.resolve(item.toTrack()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            DiagLog.w(TAG, "Could not resolve ${item.label()} again", e)
            return false
        }
        ResolvedCache.put(resolved)
        if (player.currentMediaItem?.mediaId != item.mediaId) return false
        // A new item, so the media source is built again from the fresh stream
        val index = player.currentMediaItemIndex
        swapping = true
        try {
            player.addMediaItem(index + 1, resolved.toMediaItem())
            player.seekTo(index + 1, player.currentPosition)
            player.removeMediaItem(index)
        } finally {
            swapping = false
        }
        return true
    }

    /** Gives up on the current track: plays the next one, now or once it is resolved. */
    private fun skipFailed(player: Player) {
        resetFailure()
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
                DiagLog.w(TAG, "No next track", e)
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
                if (e is NoMatchException) DiagLog.i(TAG, "Skipping ${LogRedactor.trackLabel(candidate)}: not on YouTube")
                else DiagLog.w(TAG, "Skipping unplayable ${LogRedactor.trackLabel(candidate)}", e)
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

        /** The item as it appears in the diagnostic log: its video id only. */
        fun MediaItem?.label() = this?.let { LogRedactor.trackLabel(it.toTrack()) } ?: "no track"

        /** Errors that point at the stream itself (expired or refused URL, unreadable data). */
        fun PlaybackException.isStreamError() = errorCode in setOf(
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
            PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        )
    }
}
