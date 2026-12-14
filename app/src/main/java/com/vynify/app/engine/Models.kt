package com.vynify.app.engine

import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfo

/** Where a track's metadata came from. Only [YOUTUBE] tracks start out with a stream page. */
enum class Origin { YOUTUBE, DISCOGS }

/** Where the audio that plays for a track was found. */
enum class MatchSource(val label: String) {
    YOUTUBE_MUSIC("YouTube Music"),
    YOUTUBE("YouTube"),
}

/**
 * A playable song. Discogs tracks carry catalog metadata only and are matched to a
 * YouTube Music song or YouTube video when played; [youtubeUrl] is then filled in.
 */
data class Track(
    /** Stable key: the YouTube URL or `discogs:<master>:<position>`. */
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Long,
    val thumbnailUrl: String?,
    val origin: Origin,
    val youtubeUrl: String? = null,
    val album: String? = null,
    /** Discogs master id, for tracks that come from an album's tracklist. */
    val albumId: String? = null,
    /** Where [youtubeUrl] came from. */
    val matchSource: MatchSource? = null,
    /** Title of the YouTube media that plays; set once the track is resolved. */
    val matchTitle: String? = null,
)

/** A Discogs master release: one entry per album, whatever the number of pressings. */
data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int?,
    val genres: List<String>,
    val thumbnailUrl: String?,
    val coverUrl: String?,
)

/** A track whose playable audio stream has been extracted. */
data class ResolvedTrack(
    val track: Track,
    val info: StreamInfo,
    val audio: AudioStream,
    /** YouTube's loudness of the audio relative to its reference level, if known ([Loudness]). */
    val loudnessDb: Float? = null,
)

/** No YouTube Music song or YouTube video was close enough to the catalog track. */
class NoMatchException(track: Track) : Exception("“${track.title}” isn't on YouTube.")
