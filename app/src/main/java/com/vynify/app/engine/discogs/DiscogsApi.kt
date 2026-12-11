package com.vynify.app.engine.discogs

import com.vynify.app.BuildConfig
import com.vynify.app.engine.Album
import com.vynify.app.engine.DownloaderImpl
import com.vynify.app.engine.Page
import com.vynify.app.engine.Track
import com.vynify.app.settings.SettingsStore
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request

/** The Discogs token is missing or was rejected. */
class DiscogsAuthException(message: String) : IOException(message)

/** Discogs allows 60 requests a minute per IP. */
class DiscogsRateLimitException : IOException("Discogs rate limit reached")

/** Search filters of the Advanced tab. */
data class DiscogsQuery(val text: String, val genre: String?, val years: IntRange?)

/**
 * Discogs database search, authenticated with the user's personal access token
 * (Settings). Searches master releases, so each album appears once, most collected first.
 */
object DiscogsApi {
    private const val BASE = "https://api.discogs.com"
    private const val PAGE_SIZE = 30
    private const val MAX_RESULTS = 10_000

    /** Discogs' top-level genres, as its `genre` filter expects them. */
    val GENRES = listOf(
        "Rock", "Electronic", "Pop", "Hip Hop", "Funk / Soul", "Jazz", "Blues", "Reggae", "Latin",
        "Folk, World, & Country", "Classical", "Stage & Screen", "Brass & Military", "Children's",
    )

    private val tracklists = object : LinkedHashMap<String, List<Track>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Track>>?) = size > 32
    }

    suspend fun search(query: DiscogsQuery, page: Int): Page<Album> {
        val url = "$BASE/database/search".toHttpUrl().newBuilder().apply {
            if (query.text.isNotBlank()) addQueryParameter("q", query.text)
            query.genre?.let { addQueryParameter("genre", it) }
            query.years?.let {
                addQueryParameter("year", if (it.first == it.last) "${it.first}" else "${it.first}-${it.last}")
            }
            addQueryParameter("type", "master")
            addQueryParameter("sort", "have")
            addQueryParameter("sort_order", "desc")
            addQueryParameter("per_page", PAGE_SIZE.toString())
            addQueryParameter("page", page.toString())
        }.build().toString()
        val result = DiscogsParser.parseSearch(get(url))
        // Discogs serves at most 10,000 results per search
        return result.copy(hasMore = result.hasMore && page * PAGE_SIZE < MAX_RESULTS)
    }

    /** The album's tracks; cached, as auto-next walks the same albums again when looping. */
    suspend fun tracklist(album: Album): List<Track> {
        synchronized(tracklists) { tracklists[album.id] }?.let { return it }
        val tracks = DiscogsParser.parseTracklist(get("$BASE/masters/${album.id}"), album)
        synchronized(tracklists) { tracklists[album.id] = tracks }
        return tracks
    }

    /** Checks a token; returns the Discogs username it belongs to. */
    suspend fun identity(token: String): String =
        DiscogsParser.parseUsername(get("$BASE/oauth/identity", token))

    private suspend fun get(url: String, token: String = SettingsStore.discogsToken.value): String =
        withContext(Dispatchers.IO) {
            if (token.isBlank()) throw DiscogsAuthException("Add your Discogs token in Settings.")
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Vynify/${BuildConfig.VERSION_NAME} +https://github.com/filiprak/vynify")
                .header("Authorization", "Discogs token=$token")
                .header("Accept", "application/json")
                .build()
            DownloaderImpl.getInstance().client.newCall(request).execute().use { response ->
                when {
                    response.code == 401 || response.code == 403 ->
                        throw DiscogsAuthException("Discogs rejected your token. Check it in Settings.")
                    response.code == 429 -> throw DiscogsRateLimitException()
                    !response.isSuccessful -> throw IOException("Discogs request failed (HTTP ${response.code})")
                }
                response.body.string()
            }
        }
}
