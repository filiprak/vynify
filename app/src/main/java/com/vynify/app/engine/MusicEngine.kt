package com.vynify.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

/** Where to search: YouTube Music songs or regular YouTube videos. */
enum class Source(val label: String, val contentFilter: String) {
    MUSIC("Songs", YoutubeSearchQueryHandlerFactory.MUSIC_SONGS),
    VIDEOS("Videos", YoutubeSearchQueryHandlerFactory.VIDEOS),
}

data class Track(
    val url: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnailUrl: String?,
)

/** A track whose playable audio stream has been extracted. */
data class ResolvedTrack(
    val track: Track,
    val info: StreamInfo,
    val audio: AudioStream,
)

/**
 * Thin facade over the extractor library, restricted to the YouTube service (which covers both
 * youtube.com and music.youtube.com).
 */
object MusicEngine {
    private val youtube get() = ServiceList.YouTube

    suspend fun search(query: String, source: Source): List<Track> = withContext(Dispatchers.IO) {
        val handler = youtube.searchQHFactory.fromQuery(query, listOf(source.contentFilter), "")
        SearchInfo.getInfo(youtube, handler).relatedItems
            .filterIsInstance<StreamInfoItem>()
            .map { item ->
                Track(
                    url = item.url,
                    title = item.name,
                    artist = item.uploaderName.orEmpty().removeSuffix(" - Topic"),
                    durationSec = item.duration,
                    thumbnailUrl = item.thumbnails.bestUrl(),
                )
            }
    }

    /** Blocking; call off the main thread. */
    fun resolve(url: String): ResolvedTrack {
        val info = StreamInfo.getInfo(youtube, url)
        val audio = pickAudioStream(info.audioStreams)
            ?: throw IllegalStateException("No playable audio stream for ${info.name}")
        val track = Track(
            url = url,
            title = info.name,
            artist = info.uploaderName.orEmpty().removeSuffix(" - Topic"),
            durationSec = info.duration,
            thumbnailUrl = info.thumbnails.bestUrl(),
        )
        return ResolvedTrack(track, info, audio)
    }

    /**
     * Picks the highest-bitrate audio of the original track (no dubbed/descriptive variants),
     * preferring formats every device can decode (Opus/WebM and M4A/AAC are both fine).
     */
    internal fun pickAudioStream(streams: List<AudioStream>): AudioStream? {
        val playable = streams.filter {
            it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP || it.deliveryMethod == DeliveryMethod.DASH
        }.ifEmpty { streams }
        val original = playable.filter {
            it.audioTrackType == null ||
                it.audioTrackType == org.schabi.newpipe.extractor.stream.AudioTrackType.ORIGINAL
        }.ifEmpty { playable }
        return original.maxByOrNull { it.averageBitrate }
    }

    private fun List<Image>.bestUrl(): String? = maxByOrNull { it.height * it.width }?.url
}
