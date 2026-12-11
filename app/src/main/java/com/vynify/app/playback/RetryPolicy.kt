package com.vynify.app.playback

/**
 * How [PlaybackService] retries a track that fails to play: from where it stopped, with growing
 * pauses, resolving the stream again now and then (its URL may have expired or been throttled),
 * and skipping it only after [WINDOW_MS] of failing while online.
 */
object RetryPolicy {
    /** How long a failing track is retried (while online) before it is skipped. */
    const val WINDOW_MS = 30_000L

    /** First pause between retries; doubles each retry up to [MAX_DELAY_MS]. */
    const val FIRST_DELAY_MS = 1_000L
    const val MAX_DELAY_MS = 5_000L

    /** At least this long between two re-resolutions of the same failing track. */
    const val REFRESH_INTERVAL_MS = 10_000L

    /** Retries after which the stream is resolved again whatever the error. */
    const val REFRESH_AFTER_RETRIES = 2

    /** The pause before retry number [attempt] (0-based). */
    fun delayMs(attempt: Int): Long =
        (FIRST_DELAY_MS shl attempt.coerceIn(0, 16)).coerceAtMost(MAX_DELAY_MS)

    /**
     * Whether to resolve the stream again before retry number [attempt]: right away for an error
     * that points at the stream itself (HTTP status, unreadable data), otherwise once plain
     * retries haven't helped; never more often than every [REFRESH_INTERVAL_MS].
     */
    fun shouldRefresh(attempt: Int, streamError: Boolean, sinceLastRefreshMs: Long?): Boolean {
        if (sinceLastRefreshMs != null && sinceLastRefreshMs < REFRESH_INTERVAL_MS) return false
        return streamError || attempt >= REFRESH_AFTER_RETRIES
    }

    /** Whether to give up on the track, after failing for [failingMs] while online. */
    fun shouldSkip(failingMs: Long): Boolean = failingMs >= WINDOW_MS
}
