package com.vynify.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import com.vynify.app.engine.Album
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Favorite Discogs albums (masters), newest first, kept in app-private SharedPreferences. */
object FavoritesStore {
    private const val KEY = "favorite_albums"

    private lateinit var prefs: SharedPreferences

    private val _albums = MutableStateFlow<List<Album>>(emptyList())
    val albums: StateFlow<List<Album>> = _albums.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)
        _albums.value = runCatching { decodeAlbums(prefs.getString(KEY, null) ?: "[]") }.getOrDefault(emptyList())
    }

    fun toggle(album: Album) = synchronized(this) {
        val current = _albums.value
        val updated = if (current.any { it.id == album.id }) current.filterNot { it.id == album.id }
        else listOf(album) + current
        prefs.edit { putString(KEY, encodeAlbums(updated)) }
        _albums.value = updated
    }
}

internal fun encodeAlbums(albums: List<Album>): String {
    val writer = JsonWriter.string().array()
    albums.forEach { a ->
        writer.`object`()
            .value("id", a.id)
            .value("title", a.title)
            .value("artist", a.artist)
            .apply { a.year?.let { value("year", it) } }
            .array("genres").apply { a.genres.forEach { value(it) } }.end()
            .apply { a.thumbnailUrl?.let { value("thumb", it) } }
            .apply { a.coverUrl?.let { value("cover", it) } }
            .end()
    }
    return writer.end().done()
}

internal fun decodeAlbums(json: String): List<Album> =
    JsonParser.array().from(json).filterIsInstance<JsonObject>().mapNotNull { o ->
        Album(
            id = o.getString("id", null) ?: return@mapNotNull null,
            title = o.getString("title", ""),
            artist = o.getString("artist", ""),
            year = if (o.has("year")) o.getInt("year") else null,
            genres = o.getArray("genres", JsonArray()).filterIsInstance<String>(),
            thumbnailUrl = o.getString("thumb", null),
            coverUrl = o.getString("cover", null),
        )
    }
