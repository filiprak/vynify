package com.vynify.app.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.Page as ExtractorPage

/** Where to search on YouTube: YouTube Music songs or regular YouTube videos. */
enum class Source(val contentFilter: String, val match: MatchSource) {
    MUSIC(YoutubeSearchQueryHandlerFactory.MUSIC_SONGS, MatchSource.YOUTUBE_MUSIC),
    VIDEOS(YoutubeSearchQueryHandlerFactory.VIDEOS, MatchSource.YOUTUBE),
}

/**
 * Thin facade over the extractor library, restricted to the YouTube service (which covers both
 * youtube.com and music.youtube.com).
 */
object MusicEngine {
    private val youtube get() = ServiceList.YouTube

    /** Paged YouTube search; each [PagedList.loadMore] fetches the extractor's next page. */
    fun searchPaged(query: String, source: Source): PagedList<Track> {
        val handler = youtube.searchQHFactory.fromQuery(query, listOf(source.contentFilter), "")
        var next: ExtractorPage? = null
        return PagedList(key = Track::id) { page ->
            withContext(Dispatchers.IO) {
                val (items, nextPage) = if (page == 1) {
                    SearchInfo.getInfo(youtube, handler).let { it.relatedItems to it.nextPage }
                } else {
                    SearchInfo.getMoreItems(youtube, handler, next).let { it.items to it.nextPage }
                }
                next = nextPage
                Page(items.toTracks(source), ExtractorPage.isValid(nextPage))
            }
        }
    }

    /** First page of a YouTube search, as candidates for matching a catalog track. */
    private fun searchCandidates(query: String, source: Source): List<Candidate> {
        val handler = youtube.searchQHFactory.fromQuery(query, listOf(source.contentFilter), "")
        return SearchInfo.getInfo(youtube, handler).relatedItems.toTracks(source).map {
            Candidate(it.id, it.title, it.artist, it.durationSec)
        }
    }

    /**
     * Finds the track's audio stream. Blocking; call off the main thread. Discogs tracks are
     * matched to a YouTube Music song first, then to a YouTube video; a match found earlier
     * (e.g. stored in a playlist) is reused.
     */
    fun resolve(track: Track): ResolvedTrack {
        val known = track.youtubeUrl?.takeIf { track.origin == Origin.YOUTUBE || track.matchSource != null }
        known?.let { url ->
            try {
                return extract(track, url)
            } catch (e: Exception) {
                // A matched video may be gone; catalog tracks can still be searched for
                if (track.origin == Origin.YOUTUBE) throw e
            }
        }
        val query = TrackMatcher.searchQuery(track)
        val (source, match) = Source.entries.firstNotNullOfOrNull { source ->
            TrackMatcher.best(track, searchCandidates(query, source))?.let { source to it }
        } ?: throw NoMatchException(track)
        return extract(track.copy(youtubeUrl = match.url, matchSource = source.match), match.url)
    }

    private fun extract(track: Track, url: String): ResolvedTrack {
        val info = StreamInfo.getInfo(youtube, url)
        val audio = pickAudioStream(info.audioStreams)
            ?: throw ContentNotAvailableException("No playable audio stream.")
        // Keep the catalog's metadata (clean titles, album art); fill gaps from YouTube
        val resolvedTrack = track.copy(
            youtubeUrl = url,
            matchSource = track.matchSource ?: MatchSource.YOUTUBE,
            matchTitle = info.name,
            durationSec = info.duration.takeIf { it > 0 } ?: track.durationSec,
            thumbnailUrl = track.thumbnailUrl ?: info.thumbnails.bestUrl(),
        )
        return ResolvedTrack(resolvedTrack, info, audio, Loudness[info.id])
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
            it.audioTrackType == null || it.audioTrackType == AudioTrackType.ORIGINAL
        }.ifEmpty { playable }
        return original.maxByOrNull { it.averageBitrate }
    }

    private fun List<InfoItem>.toTracks(source: Source): List<Track> = filterIsInstance<StreamInfoItem>().map { item ->
        Track(
            id = item.url,
            title = item.name,
            artist = item.uploaderName.orEmpty().removeSuffix(" - Topic"),
            durationSec = item.duration,
            thumbnailUrl = item.thumbnails.bestUrl(),
            origin = Origin.YOUTUBE,
            youtubeUrl = item.url,
            matchSource = source.match,
        )
    }

    private fun List<Image>.bestUrl(): String? = maxByOrNull { it.height * it.width }?.url
}
