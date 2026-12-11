package com.vynify.app.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RetryPolicyTest {

    @Test
    fun `delay doubles from one second and caps at five`() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 5_000L, 5_000L), (0..4).map(RetryPolicy::delayMs))
        assertEquals(5_000L, RetryPolicy.delayMs(1_000))
    }

    @Test
    fun `stream errors refresh right away, others after a couple of plain retries`() {
        assertTrue(RetryPolicy.shouldRefresh(attempt = 0, streamError = true, sinceLastRefreshMs = null))
        assertFalse(RetryPolicy.shouldRefresh(attempt = 0, streamError = false, sinceLastRefreshMs = null))
        assertFalse(RetryPolicy.shouldRefresh(attempt = 1, streamError = false, sinceLastRefreshMs = null))
        assertTrue(RetryPolicy.shouldRefresh(attempt = 2, streamError = false, sinceLastRefreshMs = null))
    }

    @Test
    fun `refreshes are spaced out`() {
        assertFalse(RetryPolicy.shouldRefresh(attempt = 3, streamError = true, sinceLastRefreshMs = 9_999))
        assertTrue(RetryPolicy.shouldRefresh(attempt = 3, streamError = true, sinceLastRefreshMs = 10_000))
    }

    @Test
    fun `skips only after thirty seconds of failing`() {
        assertFalse(RetryPolicy.shouldSkip(29_999))
        assertTrue(RetryPolicy.shouldSkip(30_000))
    }
}
