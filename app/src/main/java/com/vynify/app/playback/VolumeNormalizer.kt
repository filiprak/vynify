package com.vynify.app.playback

import android.media.audiofx.LoudnessEnhancer
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.vynify.app.diag.DiagLog
import com.vynify.app.diag.LogRedactor
import com.vynify.app.engine.Loudness
import com.vynify.app.engine.MatchSource
import java.util.Locale

/**
 * Plays YouTube videos at about the loudness of YouTube Music songs ([Loudness.TARGET_DB]),
 * using YouTube's measurement of each one ([Loudness]); YouTube Music songs play as they are. Loud videos are turned down with the player's volume, quiet ones turned up with
 * a [LoudnessEnhancer] on the player's audio session (its limiter keeps peaks from clipping).
 * The gain changes on each track transition. When [enabled] is off, tracks play as they are.
 */
class VolumeNormalizer(private val player: ExoPlayer) : Player.Listener {
    private var enhancer: LoudnessEnhancer? = null
    private var boostMillibels = 0

    var enabled = true
        set(value) {
            if (field == value) return
            field = value
            apply(player.currentMediaItem)
        }

    init {
        player.addListener(this)
        attach(player.audioSessionId)
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = apply(mediaItem)

    override fun onAudioSessionIdChanged(audioSessionId: Int) {
        attach(audioSessionId)
        setBoost(boostMillibels)
    }

    fun release() {
        player.removeListener(this)
        enhancer?.release()
        enhancer = null
    }

    private fun apply(item: MediaItem?) {
        val resolved = item?.let { ResolvedCache[it.mediaId] }
        val loudness = resolved?.loudnessDb
        // YouTube Music songs come mastered for an album and play as they are, like on YouTube
        // Music; only YouTube videos, uploaded at any level, are corrected
        val music = resolved?.track?.matchSource == MatchSource.YOUTUBE_MUSIC
        val gain = if (enabled && !music) Loudness.gainDb(loudness) else 0f
        player.volume = Loudness.volume(gain)
        setBoost(Loudness.boostMillibels(gain))
        if (item != null) {
            DiagLog.i(
                TAG,
                "${LogRedactor.trackLabel(item.toTrack())}: loudness ${loudness?.let { "${it.oneDecimal()} dB" } ?: "unknown"}, " +
                    "gain ${gain.oneDecimal()} dB" + when {
                        !enabled -> " (normalization off)"
                        music -> " (YouTube Music: not corrected)"
                        else -> ""
                    },
            )
        }
    }

    private fun attach(sessionId: Int) {
        enhancer?.release()
        enhancer = null
        if (sessionId == C.AUDIO_SESSION_ID_UNSET) return
        enhancer = try {
            LoudnessEnhancer(sessionId)
        } catch (e: RuntimeException) {
            // Some devices lack the effect: quiet tracks then just stay quieter
            DiagLog.w(TAG, "Loudness enhancer unavailable", e)
            null
        }
    }

    private fun setBoost(millibels: Int) {
        boostMillibels = millibels
        val enhancer = enhancer ?: return
        try {
            enhancer.setTargetGain(millibels)
            enhancer.enabled = millibels > 0
        } catch (e: RuntimeException) {
            DiagLog.w(TAG, "Could not set the loudness boost", e)
        }
    }

    private companion object {
        const val TAG = "VolumeNormalizer"

        fun Float.oneDecimal() = String.format(Locale.ROOT, "%.1f", this)
    }
}
