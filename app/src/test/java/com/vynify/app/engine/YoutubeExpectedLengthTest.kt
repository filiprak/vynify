package com.vynify.app.engine

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.vynify.app.engine.YoutubeDataSource.Companion.expectedLength
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A response shorter than this is a cut-off stream, not the end of the media (treating it as
 * the end cuts the track and jumps to the next one).
 */
@UnstableApi
class YoutubeExpectedLengthTest {
    private val unset = C.LENGTH_UNSET.toLong()

    @Test
    fun boundedRequest_expectsTheRequestedLength() {
        assertEquals(500L, expectedLength(1000, 500, contentRange = null))
        assertEquals(500L, expectedLength(1000, 500, contentRange = "bytes 1000-1199/9000"))
    }

    @Test
    fun openEndedRequest_expectsTheRestOfTheFile() {
        assertEquals(9000L, expectedLength(0, unset, "bytes 0-1048575/9000"))
        assertEquals(5000L, expectedLength(4000, unset, "bytes 4000-8999/9000"))
    }

    @Test
    fun openEndedRequest_withoutTotal_isUnknown() {
        assertEquals(unset, expectedLength(0, unset, contentRange = null))
        assertEquals(unset, expectedLength(0, unset, "bytes 0-99/*"))
        assertEquals(unset, expectedLength(0, unset, "garbage"))
    }
}
