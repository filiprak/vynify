package com.vynify.app.engine

import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import com.vynify.app.engine.YoutubeDataSource.Companion.rewriteRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The query rewriting must match what YouTube's clients send, otherwise
 * stream requests get throttled or rejected with 403.
 */
@UnstableApi
class YoutubeRequestRewriteTest {
    private val unset = C.LENGTH_UNSET.toLong()
    private val playback = "https://rr1---sn-abc.googlevideo.com/videoplayback?expire=1&itag=251"

    private fun rewrite(
        url: String = playback,
        position: Long = 0,
        length: Long = unset,
        rn: Long = 0,
        range: Boolean = true,
        rnEnabled: Boolean = true,
    ) = rewriteRequest(url, position, length, rn, range, rnEnabled)

    @Test
    fun boundedRange_becomesQueryParameter_andResetsSpec() {
        val r = rewrite(position = 1000, length = 500, rn = 3)
        assertEquals("$playback&rn=3&range=1000-1499", r.url)
        assertEquals(0L, r.position)
        assertEquals(unset, r.length)
        assertTrue(r.consumedRequestNumber)
    }

    @Test
    fun openEndedRange_hasNoUpperBound() {
        assertEquals("$playback&rn=0&range=4096-", rewrite(position = 4096).url)
    }

    @Test
    fun wholeResource_addsNoRangeParameter() {
        assertEquals("$playback&rn=0", rewrite().url)
    }

    @Test
    fun rangeDisabled_keepsPositionForRangeHeader() {
        val r = rewrite(position = 10, length = 20, range = false)
        assertEquals("$playback&rn=0", r.url)
        assertEquals(10L, r.position)
        assertEquals(20L, r.length)
    }

    @Test
    fun existingRn_isNotDuplicated_andCounterNotConsumed() {
        val r = rewrite(url = "$playback&rn=7")
        assertEquals("$playback&rn=7", r.url)
        assertFalse(r.consumedRequestNumber)
    }

    @Test
    fun nonPlaybackUrl_isUntouched() {
        val manifest = "https://manifest.googlevideo.com/api/manifest/dash/id/abc"
        val r = rewrite(url = manifest, position = 5, length = 10)
        assertEquals(manifest, r.url)
        assertEquals(5L, r.position)
        assertEquals(10L, r.length)
        assertFalse(r.consumedRequestNumber)
    }
}
