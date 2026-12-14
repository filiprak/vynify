package com.vynify.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LoudnessTest {

    @Test
    fun `reads loudness from the player response audio config`() {
        val response = """{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":
            [{"itag":251,"loudnessDb":6.92}]},"playerConfig":{"audioConfig":
            {"loudnessDb":6.92,"perceptualLoudnessDb":-7.08,"enablePerFormatLoudness":true}}}"""
        assertEquals(6.92f, Loudness.parseLoudnessDb(response)!!, 0.001f)
    }

    @Test
    fun `falls back to the audio formats' loudness`() {
        val response = """{"streamingData":{"adaptiveFormats":[{"itag":137,"mimeType":"video/mp4"},
            {"itag":251,"mimeType":"audio/webm; codecs=\"opus\"","loudnessDb":-3.41}]},
            "playerConfig":{"audioConfig":{"enablePerFormatLoudness":true}}}"""
        assertEquals(-3.41f, Loudness.parseLoudnessDb(response)!!, 0.001f)
    }

    @Test
    fun `falls back to the absolute level against the -14 LUFS reference`() {
        val response = """{"playerConfig":{"audioConfig":{"perceptualLoudnessDb":-7.08,
            "trackAbsoluteLoudnessLkfs":-7.08,"loudnessTargetLkfs":-14}}}"""
        assertEquals(6.92f, Loudness.parseLoudnessDb(response)!!, 0.001f)
        val perceptualOnly = """{"playerConfig":{"audioConfig":{"perceptualLoudnessDb":-22.83}}}"""
        assertEquals(-8.83f, Loudness.parseLoudnessDb(perceptualOnly)!!, 0.001f)
    }

    @Test
    fun `no loudness when the response has none or is not json`() {
        assertNull(Loudness.parseLoudnessDb("""{"playerConfig":{"audioConfig":{}}}"""))
        assertNull(Loudness.parseLoudnessDb("""{"playabilityStatus":{"status":"OK"}}"""))
        assertNull(Loudness.parseLoudnessDb("<html>"))
    }

    @Test
    fun `reads the video id from the player request`() {
        val request = """{"context":{"client":{"clientName":"ANDROID_VR"}},"videoId":"YQHsXMglC9A",
            "contentCheckOk":true}"""
        assertEquals("YQHsXMglC9A", Loudness.videoId(request))
        assertNull(Loudness.videoId("""{"context":{}}"""))
    }

    @Test
    fun `records only player responses, by video id`() {
        val response = """{"playerConfig":{"audioConfig":{"loudnessDb":-8.83}}}"""
        Loudness.record("https://www.youtube.com/youtubei/v1/next", """{"videoId":"a1"}""".toByteArray(), response)
        Loudness.record("https://www.youtube.com/youtubei/v1/player?prettyPrint=false", """{"videoId":"b2"}""".toByteArray(), response)
        // A later client's response without loudness keeps the known value
        Loudness.record("https://www.youtube.com/youtubei/v1/player", """{"videoId":"b2"}""".toByteArray(), "{}")
        assertNull(Loudness["a1"])
        assertEquals(-8.83f, Loudness["b2"]!!, 0.001f)
    }

    @Test
    fun `loud videos are turned down to the typical youtube music level`() {
        assertEquals(-4.76f, Loudness.gainDb(8.76f), 0.001f)
        assertEquals(0.578f, Loudness.volume(Loudness.gainDb(8.76f)), 0.001f)
        assertEquals(0, Loudness.boostMillibels(-4.76f))
        assertEquals(0f, Loudness.gainDb(Loudness.TARGET_DB), 0.001f)
    }

    @Test
    fun `quiet videos are boosted up to the limit`() {
        assertEquals(7.41f.coerceAtMost(Loudness.MAX_BOOST_DB), Loudness.gainDb(-3.41f), 0.001f)
        assertEquals(2.3f, Loudness.gainDb(1.7f), 0.001f)
        assertEquals(Loudness.MAX_BOOST_DB, Loudness.gainDb(-8.83f), 0.001f)
        assertEquals(1f, Loudness.volume(6f), 0f)
        assertEquals(600, Loudness.boostMillibels(6f))
    }

    @Test
    fun `unknown or implausible loudness leaves the track as it is`() {
        assertEquals(0f, Loudness.gainDb(null), 0f)
        assertEquals(0f, Loudness.gainDb(Float.NaN), 0f)
        assertEquals(0f, Loudness.gainDb(-70f), 0f)
        assertEquals(1f, Loudness.volume(0f), 0f)
    }
}
