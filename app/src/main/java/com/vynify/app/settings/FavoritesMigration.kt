package com.vynify.app.settings

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import com.vynify.app.engine.Album
import com.vynify.app.engine.discogs.DiscogsApi
import kotlinx.coroutines.CancellationException

/**
 * Earlier versions kept favorite albums instead of playlists. Their tracks move into a
 * "Favorites" playlist, an album at a time (each needs its Discogs tracklist), so an
 * interrupted run carries on at the next start.
 */
object FavoritesMigration {
    private const val KEY_ALBUMS = "favorite_albums"
    private const val KEY_PLAYLIST = "migrated_playlist"
    private const val PLAYLIST_NAME = "Favorites"

    private lateinit var prefs: SharedPreferences

    fun init(context: Context) {
        prefs = context.getSharedPreferences("favorites", Context.MODE_PRIVATE)
    }

    /** Moves what's left of the old favorites; call after [PlaylistStore] and the token are loaded. */
    suspend fun run() {
        var albums = runCatching { decodeAlbums(prefs.getString(KEY_ALBUMS, null) ?: "[]") }.getOrDefault(emptyList())
        if (albums.isEmpty()) return finish()
        if (SettingsStore.discogsToken.value.isBlank()) return
        val playlist = prefs.getString(KEY_PLAYLIST, null)?.let(PlaylistStore::get)
            ?: PlaylistStore.create(PLAYLIST_NAME).also { prefs.edit { putString(KEY_PLAYLIST, it.id) } }
        // Oldest favorite first, so the newest ones end up at the bottom as they were added last
        for (album in albums.reversed()) {
            try {
                PlaylistStore.add(playlist.id, DiscogsApi.tracklist(album))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("FavoritesMigration", "Will retry ${album.title}: ${e.message}")
                return
            }
            albums = albums.filterNot { it.id == album.id }
            prefs.edit { putString(KEY_ALBUMS, encodeAlbums(albums)) }
        }
        finish()
    }

    private fun finish() = prefs.edit { clear() }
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
