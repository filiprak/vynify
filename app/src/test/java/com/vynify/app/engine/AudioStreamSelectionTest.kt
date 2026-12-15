package com.vynify.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.services.youtube.ItagItem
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

    private fun itagStream(
        id: String,
        itag: Int,
        contentLength: Long,
        drc: Boolean = false,
        delivery: DeliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP,
    ): AudioStream = AudioStream.Builder()
        .setId(id)
        .setContent("https://example.com/videoplayback?id=$id", true)
        .setMediaFormat(MediaFormat.WEBMA_OPUS)
        .setDeliveryMethod(delivery)
        .setAverageBitrate(160)
        .setItagItem(ItagItem.getItag(itag).apply { setContentLength(contentLength); setIsDrc(drc) })
        .build()

    @Test
    fun sameStream_matchesFormatLengthAndDrc() {
        val old = itagStream("old", 251, 4_155_493)
        val fresh = listOf(
            itagStream("other format", 140, 4_155_493),
            itagStream("drc", 251, 4_155_493, drc = true),
            itagStream("other length", 251, 4_000_000),
            itagStream("same", 251, 4_155_493),
        )
        assertEquals("same", MusicEngine.sameStream(fresh, old)?.id)
    }

    @Test
    fun sameStream_noneWhenFormatGoneOrDeliveryDiffers() {
        val old = itagStream("old", 251, 4_155_493)
        assertNull(MusicEngine.sameStream(listOf(itagStream("dash", 251, 4_155_493, delivery = DeliveryMethod.DASH)), old))
        assertNull(MusicEngine.sameStream(emptyList(), old))
        assertNull(MusicEngine.sameStream(listOf(itagStream("same", 251, 4_155_493)), stream("no itag", 160)))
    }
}
