package com.vynify.app.engine.discogs

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.vynify.app.engine.Album
import com.vynify.app.engine.Candidate
import com.vynify.app.engine.MatchSource
import com.vynify.app.engine.Origin
import com.vynify.app.engine.Page
import com.vynify.app.engine.Track
import com.vynify.app.engine.TrackMatcher

/** Turns Discogs API JSON into [Album]s and [Track]s. Pure, so it is unit-tested. */
internal object DiscogsParser {
    private val NAME_NUMBER = Regex("""\s*\(\d+\)$""")

    fun parseSearch(json: String): Page<Album> {
        val root = JsonParser.`object`().from(json)
        val pagination = root.getObject("pagination", JsonObject())
        val albums = root.getArray("results", JsonArray()).objects().mapNotNull { r ->
            val id = r.get("id")?.toString() ?: return@mapNotNull null
            // Search results only carry "Artist - Title"
            val full = r.getString("title", "")
            val split = full.indexOf(" - ")
            Album(
                id = id,
                title = if (split >= 0) full.substring(split + 3) else full,
                artist = if (split >= 0) cleanName(full.substring(0, split)) else "",
                year = r.get("year")?.toString()?.toIntOrNull()?.takeIf { it > 0 },
                genres = r.getArray("genre", JsonArray()).strings(),
                thumbnailUrl = image(r.getString("thumb", null)),
                coverUrl = image(r.getString("cover_image", null)),
            )
        }
        val page = pagination.getInt("page", 1)
        val pages = pagination.getInt("pages", 1)
        return Page(albums, page < pages)
    }

    /**
     * Tracks of a master release, in order. Index tracks (a medley or suite) are expanded into
     * their sub-tracks and headings are skipped. Each track gets the YouTube video that the
     * Discogs community linked to the master, when one clearly matches it.
     */
    fun parseTracklist(json: String, album: Album): List<Track> {
        val root = JsonParser.`object`().from(json)
        val albumArtist = joinArtists(root.getArray("artists", JsonArray())).ifEmpty { album.artist }
        val cover = root.getArray("images", JsonArray()).objects().let { images ->
            (images.firstOrNull { it.getString("type", "") == "primary" } ?: images.firstOrNull())
                ?.let { image(it.getString("uri", null)) }
        } ?: album.coverUrl ?: album.thumbnailUrl
        val albumTitle = root.getString("title", album.title)

        val rows = root.getArray("tracklist", JsonArray()).objects().flatMap { row ->
            when (row.getString("type_", "track")) {
                "track" -> listOf(row)
                "index" -> row.getArray("sub_tracks", JsonArray()).objects()
                    .filter { it.getString("type_", "track") == "track" }
                else -> emptyList()
            }
        }
        val tracks = rows.mapIndexedNotNull { i, row ->
            val title = row.getString("title", "").trim().ifEmpty { return@mapIndexedNotNull null }
            val position = row.getString("position", "").trim().ifEmpty { "#${i + 1}" }
            Track(
                id = "discogs:${album.id}:$position",
                title = title,
                artist = joinArtists(row.getArray("artists", JsonArray())).ifEmpty { albumArtist },
                durationSec = parseDuration(row.getString("duration", "")),
                thumbnailUrl = cover,
                origin = Origin.DISCOGS,
                album = albumTitle,
                albumId = album.id,
            )
        }.distinctBy { it.id }

        val videos = root.getArray("videos", JsonArray()).objects().mapNotNull { v ->
            val uri = v.getString("uri", null)?.takeIf { "youtube.com" in it || "youtu.be" in it }
                ?: return@mapNotNull null
            Candidate(uri, v.getString("title", ""), "", v.getLong("duration", 0))
        }.toMutableList()
        return tracks.map { track ->
            val video = TrackMatcher.best(track, videos, requireArtist = false) ?: return@map track
            videos.remove(video)
            track.copy(youtubeUrl = video.url, matchSource = MatchSource.DISCOGS_VIDEO)
        }
    }

    fun parseUsername(json: String): String = JsonParser.`object`().from(json).getString("username", "")

    /** "4:12" or "1:02:03" in seconds; 0 when missing. */
    fun parseDuration(text: String): Long {
        val parts = text.trim().split(":").map { it.toLongOrNull() ?: return 0 }
        if (parts.isEmpty() || parts.size > 3) return 0
        return parts.fold(0L) { acc, p -> acc * 60 + p }
    }

    /** Drops Discogs' disambiguation suffixes: "Chicago (2)" -> "Chicago", "Kylie*" -> "Kylie". */
    fun cleanName(name: String): String = name.trim().replace(NAME_NUMBER, "").trimEnd('*').trim()

    private fun joinArtists(artists: JsonArray): String = buildString {
        artists.objects().forEach { a ->
            val name = cleanName(a.getString("anv", "").ifBlank { a.getString("name", "") })
            if (name.isEmpty()) return@forEach
            append(name)
            when (val join = a.getString("join", "").trim()) {
                "" -> append(" ")
                "," -> append(", ")
                else -> append(" $join ")
            }
        }
    }.trim().trimEnd(',', '&').trim()

    /** Discogs serves a spacer image when there's no artwork. */
    private fun image(url: String?): String? = url?.takeIf { it.isNotBlank() && !it.endsWith("spacer.gif") }

    private fun JsonArray.objects(): List<JsonObject> = filterIsInstance<JsonObject>()
    private fun JsonArray.strings(): List<String> = filterIsInstance<String>()
}
