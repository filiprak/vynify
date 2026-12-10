package com.vynify.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatDurationTest {
    @Test
    fun formatsMinutesAndSeconds() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:07", formatDuration(7))
        assertEquals("3:45", formatDuration(225))
        assertEquals("59:59", formatDuration(3599))
    }

    @Test
    fun addsHoursWhenNeeded() {
        assertEquals("1:00:00", formatDuration(3600))
        assertEquals("2:03:04", formatDuration(7384))
    }

    @Test
    fun clampsNegativeToZero() {
        assertEquals("0:00", formatDuration(-5))
    }
}
