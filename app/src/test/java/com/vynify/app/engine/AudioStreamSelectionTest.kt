package com.vynify.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod

class AudioStreamSelectionTest {

    private fun stream(
        id: String,
        bitrate: Int,
        type: AudioTrackType? = null,
        delivery: DeliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
    ): AudioStream = AudioStream.Builder()
        .setId(id)
        .setContent("https://example.com/$id", true)
        .setMediaFormat(MediaFormat.WEBMA_OPUS)
        .setDeliveryMethod(delivery)
        .setAverageBitrate(bitrate)
        .apply { if (type != null) setAudioTrackType(type) }
        .build()

    @Test
    fun picksHighestBitrate() {
        val picked = MusicEngine.pickAudioStream(listOf(stream("low", 48), stream("high", 160), stream("mid", 128)))
        assertEquals("high", picked?.id)
    }

    @Test
    fun prefersOriginalTrack_overHigherBitrateDub() {
        val picked = MusicEngine.pickAudioStream(
            listOf(stream("orig", 128, AudioTrackType.ORIGINAL), stream("dub", 160, AudioTrackType.DUBBED))
        )
        assertEquals("orig", picked?.id)
    }

    @Test
    fun fallsBackToNonOriginal_whenNoOriginalExists() {
        val picked = MusicEngine.pickAudioStream(listOf(stream("dub", 160, AudioTrackType.DUBBED)))
        assertEquals("dub", picked?.id)
    }

    @Test
    fun prefersProgressiveOrDash_overOtherDeliveryMethods() {
        val picked = MusicEngine.pickAudioStream(
            listOf(stream("hls", 256, delivery = DeliveryMethod.HLS), stream("prog", 128))
        )
        assertEquals("prog", picked?.id)
    }

    @Test
    fun emptyList_returnsNull() {
        assertNull(MusicEngine.pickAudioStream(emptyList()))
    }
}
