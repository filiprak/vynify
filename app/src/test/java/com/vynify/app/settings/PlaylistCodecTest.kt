package com.vynify.app.settings

import com.vynify.app.engine.Album
import com.vynify.app.engine.MatchSource
import com.vynify.app.engine.Origin
import com.vynify.app.engine.Track
import com.vynify.app.engine.discogs.DiscogsFilters
import com.vynify.app.engine.discogs.DiscogsSort
import com.vynify.app.engine.discogs.DiscogsTextFilter
import com.vynify.app.engine.discogs.YearMode
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistCodecTest {
    private val youtube = Track("https://youtu.be/a", "Song \"A\"", "Artist", 215, "t.jpg", Origin.YOUTUBE, youtubeUrl = "https://youtu.be/a", matchSource = MatchSource.YOUTUBE_MUSIC)
    private val discogs = Track(
        "discogs:38776:A1", "Monday Morning", "Fleetwood Mac", 0, null, Origin.DISCOGS,
        youtubeUrl = "https://youtu.be/b", album = "Fleetwood Mac", albumId = "38776",
        matchSource = MatchSource.YOUTUBE, matchTitle = "Fleetwood Mac - Monday Morning",
    )

    @Test
    fun roundTripsPlaylists() {
        val playlists = listOf(Playlist("p1", "Road trip", listOf(youtube, discogs)), Playlist("p2", "", emptyList()))
        assertEquals(playlists, decodePlaylists(encodePlaylists(playlists)))
    }

    @Test
    fun skipsBrokenEntries() {
        val json = """[{"name": "no id"}, {"id": "p", "name": "ok", "tracks": [{"title": "no id"}, {"id": "x", "origin": "ELSEWHERE"}]}]"""
        assertEquals(listOf(Playlist("p", "ok", emptyList())), decodePlaylists(json))
    }

    @Test
    fun addingSkipsTracksAlreadyInThePlaylist() {
        val other = youtube.copy(id = "https://youtu.be/c")
        val playlist = Playlist("p", "x", listOf(youtube)).withTracks(listOf(discogs, youtube, other, discogs))
        assertEquals(listOf(youtube.id, discogs.id, other.id), playlist.tracks.map { it.id })
    }

    @Test
    fun roundTripsOldFavoriteAlbums() {
        val albums = listOf(
            Album("38776", "Fleetwood Mac", "Fleetwood Mac", 1975, listOf("Rock", "Pop"), "t.jpg", "c.jpg"),
            Album("1", "Untitled \"Live\"", "", null, emptyList(), null, null),
        )
        assertEquals(albums, decodeAlbums(encodeAlbums(albums)))
    }

    @Test
    fun roundTripsFilters() {
        val filters = DiscogsFilters(
            genre = "Folk, World, & Country", format = "Vinyl", yearFrom = "1970", yearTo = "",
            text = mapOf(DiscogsTextFilter.STYLE to "Psych \"Folk\"", DiscogsTextFilter.COUNTRY to "UK"),
            sort = DiscogsSort.OLDEST, yearMode = YearMode.SINGLE,
        )
        assertEquals(filters, decodeFilters(encodeFilters(filters)))
        assertEquals(DiscogsFilters(), decodeFilters(encodeFilters(DiscogsFilters())))
    }

    @Test
    fun unknownFilterValuesFallBackToDefaults() {
        val decoded = decodeFilters("""{"sort": "GONE", "yearMode": "GONE", "text": {"GONE": "x", "LABEL": "  "}}""")
        assertEquals(DiscogsFilters(), decoded)
    }
}
