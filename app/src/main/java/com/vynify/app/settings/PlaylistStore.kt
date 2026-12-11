package com.vynify.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import com.vynify.app.engine.MatchSource
import com.vynify.app.engine.Origin
import com.vynify.app.engine.Track
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A user-built list of tracks; a track appears in it at most once. */
data class Playlist(val id: String, val name: String, val tracks: List<Track>)

/** The user's playlists, newest first, kept in app-private SharedPreferences. */
object PlaylistStore {
    private const val KEY = "playlists"

    private lateinit var prefs: SharedPreferences

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("playlists", Context.MODE_PRIVATE)
        _playlists.value = runCatching { decodePlaylists(prefs.getString(KEY, null) ?: "[]") }.getOrDefault(emptyList())
    }

    fun get(id: String): Playlist? = _playlists.value.firstOrNull { it.id == id }

    fun create(name: String): Playlist {
        val playlist = Playlist(UUID.randomUUID().toString(), name.trim(), emptyList())
        update { listOf(playlist) + it }
        return playlist
    }

    fun rename(id: String, name: String) = update { list ->
        list.map { if (it.id == id) it.copy(name = name.trim()) else it }
    }

    fun delete(id: String) = update { list -> list.filterNot { it.id == id } }

    /** Appends the [tracks] not already in the playlist; returns how many were added. */
    fun add(id: String, tracks: List<Track>): Int {
        var added = 0
        update { list ->
            list.map { p ->
                if (p.id != id) return@map p
                p.withTracks(tracks).also { added = it.tracks.size - p.tracks.size }
            }
        }
        return added
    }

    fun remove(id: String, trackId: String) = update { list ->
        list.map { p -> if (p.id == id) p.copy(tracks = p.tracks.filterNot { it.id == trackId }) else p }
    }

    private fun update(change: (List<Playlist>) -> List<Playlist>) = synchronized(this) {
        val updated = change(_playlists.value)
        prefs.edit { putString(KEY, encodePlaylists(updated)) }
        _playlists.value = updated
    }
}

/** This playlist with [tracks] appended, skipping ones it already has (and repeats among them). */
internal fun Playlist.withTracks(tracks: List<Track>): Playlist {
    val seen = this.tracks.mapTo(HashSet()) { it.id }
    return copy(tracks = this.tracks + tracks.filter { seen.add(it.id) })
}

internal fun encodePlaylists(playlists: List<Playlist>): String {
    val writer = JsonWriter.string().array()
    playlists.forEach { p ->
        writer.`object`().value("id", p.id).value("name", p.name).array("tracks")
        p.tracks.forEach { t ->
            writer.`object`()
                .value("id", t.id)
                .value("title", t.title)
                .value("artist", t.artist)
                .value("duration", t.durationSec)
                .value("origin", t.origin.name)
                .apply { t.thumbnailUrl?.let { value("thumb", it) } }
                .apply { t.youtubeUrl?.let { value("url", it) } }
                .apply { t.album?.let { value("album", it) } }
                .apply { t.albumId?.let { value("albumId", it) } }
                // A catalog track added while playing keeps its YouTube match, so it plays the same
                .apply { t.matchSource?.let { value("match", it.name) } }
                .apply { t.matchTitle?.let { value("matchTitle", it) } }
                .end()
        }
        writer.end().end()
    }
    return writer.end().done()
}

internal fun decodePlaylists(json: String): List<Playlist> =
    JsonParser.array().from(json).filterIsInstance<JsonObject>().mapNotNull { o ->
        Playlist(
            id = o.getString("id", null) ?: return@mapNotNull null,
            name = o.getString("name", ""),
            tracks = o.getArray("tracks", JsonArray()).filterIsInstance<JsonObject>().mapNotNull(::decodeTrack),
        )
    }

private fun decodeTrack(o: JsonObject): Track? = Track(
    id = o.getString("id", null) ?: return null,
    title = o.getString("title", ""),
    artist = o.getString("artist", ""),
    durationSec = o.getLong("duration", 0),
    thumbnailUrl = o.getString("thumb", null),
    origin = Origin.entries.firstOrNull { it.name == o.getString("origin", "") } ?: return null,
    youtubeUrl = o.getString("url", null),
    album = o.getString("album", null),
    albumId = o.getString("albumId", null),
    matchSource = MatchSource.entries.firstOrNull { it.name == o.getString("match", "") },
    matchTitle = o.getString("matchTitle", null),
)
