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

    @Test
    fun formatsMatchLine() {
        assertEquals("YouTube Music · Rhiannon (2004 Remaster)", formatMatch("YouTube Music", "Rhiannon (2004 Remaster)", "Rhiannon"))
        // Same title as shown above it: only the source
        assertEquals("YouTube", formatMatch("YouTube", " rhiannon ", "Rhiannon"))
        assertEquals("YouTube", formatMatch("YouTube", null, "Rhiannon"))
        assertEquals(null, formatMatch(null, "Anything", "Rhiannon"))
        assertEquals("Loading…", formatMatch(null, null, "Rhiannon", matching = true))
        assertEquals("YouTube", formatMatch("YouTube", null, "Rhiannon", matching = true))
    }
}
