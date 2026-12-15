package com.vynify.app.playback

import android.os.SystemClock
import androidx.media3.common.util.UnstableApi
import com.vynify.app.diag.DiagLog
import com.vynify.app.diag.LogRedactor
import com.vynify.app.engine.MusicEngine
import com.vynify.app.engine.ResolvedTrack
import com.vynify.app.engine.YoutubeDataSource

/**
 * The stream URL of one media item, renewed when YouTube refuses it (its URLs expire, and some
 * are cut off after about a minute of playback): the video is resolved again and the same
 * stream's fresh URL is used from then on, so the player goes on from its buffer without an
 * error. If the fresh URL is refused too within [MIN_RENEW_INTERVAL_MS], it gives up and the
 * error reaches [PlaybackService], which retries the track.
 */
@UnstableApi
class RenewableStream(private var resolved: ResolvedTrack) : YoutubeDataSource.StreamUrls {

    @Volatile
    private var latest: String? = null
    private var renewedAt = 0L

    override fun current(): String? = latest

    @Synchronized
    override fun renew(refusedUrl: String): String? {
        // Already renewed after the refused request was made
        latest?.let { if (it != refusedUrl) return it }
        val now = SystemClock.elapsedRealtime()
        if (renewedAt != 0L && now - renewedAt < MIN_RENEW_INTERVAL_MS) return null
        renewedAt = now
        val label = LogRedactor.trackLabel(resolved.track)
        val fresh = try {
            MusicEngine.renew(resolved)
        } catch (e: Exception) {
            DiagLog.w(TAG, "YouTube refused the stream of $label and it could not be resolved again", e)
            return null
        }
        if (fresh == null) {
            DiagLog.w(TAG, "YouTube refused the stream of $label and no longer offers it")
            return null
        }
        DiagLog.i(TAG, "YouTube refused the stream of $label: continuing with a fresh URL")
        resolved = fresh
        ResolvedCache.put(fresh)
        return fresh.audio.content.also { latest = it }
    }

    private companion object {
        const val TAG = "RenewableStream"
        const val MIN_RENEW_INTERVAL_MS = 15_000L
    }
}
