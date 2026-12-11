package com.vynify.app.playback

import android.app.PendingIntent
import android.content.Intent
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.vynify.app.MainActivity
import com.vynify.app.engine.MusicEngine
import com.vynify.app.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Hosts the player so audio keeps going with the app in the background, and provides the
 * media notification, lock-screen and Bluetooth controls through its MediaSession.
 *
 * Plays through search results: while a track plays, the next result from [PlaybackQueue] is
 * resolved and appended to the player's playlist, so it follows without a gap.
 */
@UnstableApi
class PlaybackService : MediaSessionService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var session: MediaSession? = null
    private var prefetchJob: Job? = null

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

        // Toggling loop changes what comes after the last result: drop and re-queue the next track
        scope.launch {
            SettingsStore.loop.drop(1).collect {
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
            // Keep one previous track (for "previous") and drop older ones
            val index = player.currentMediaItemIndex
            if (index > 1) player.removeMediaItems(0, index - 1)
            prefetchNext(player)
        }
    }

    /** Resolves the result after the current track and appends it, unless one is already queued. */
    private fun prefetchNext(player: Player) {
        prefetchJob?.cancel()
        val current = player.currentMediaItem ?: return
        if (player.currentMediaItemIndex < player.mediaItemCount - 1) return
        prefetchJob = scope.launch {
            var candidate = PlaybackQueue.next(current.toTrack())
            var attempts = 0
            while (candidate != null && attempts++ < MAX_SKIPS) {
                try {
                    val resolved = withContext(Dispatchers.IO) { MusicEngine.resolve(candidate) }
                    ResolvedCache.put(resolved)
                    if (player.currentMediaItem?.mediaId != current.mediaId) return@launch
                    player.addMediaItem(resolved.toMediaItem())
                    // The current track may have ended while the next one was being resolved
                    if (player.playbackState == Player.STATE_ENDED) {
                        player.seekTo(player.mediaItemCount - 1, 0)
                        player.prepare()
                        player.play()
                    }
                    return@launch
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Not on YouTube or not playable: skip to the following result
                    Log.w(TAG, "Skipping ${candidate.title}: ${e.message}")
                    candidate = PlaybackQueue.next(candidate)
                }
            }
        }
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

        /** Unplayable results skipped in a row before auto-next gives up. */
        const val MAX_SKIPS = 5
    }
}
