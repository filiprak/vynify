package com.vynify.app.engine.discogs

import com.vynify.app.engine.Album
import com.vynify.app.engine.MatchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiscogsParserTest {
    @Test
    fun parsesSearchResults() {
        val page = DiscogsParser.parseSearch(
            """
            {"pagination": {"page": 1, "pages": 3, "items": 70},
             "results": [
               {"id": 83144, "title": "Chicago (2) - Chicago IX", "year": "1975", "genre": ["Rock"],
                "thumb": "https://i.discogs.com/t.jpg", "cover_image": "https://i.discogs.com/c.jpg"},
               {"id": 5, "title": "Soundbluntz* - Get Lucky", "year": "", "genre": [],
                "thumb": "", "cover_image": "https://st.discogs.com/images/spacer.gif"}
             ]}
            """
        )
        assertTrue(page.hasMore)
        val (chicago, other) = page.items
        assertEquals(Album("83144", "Chicago IX", "Chicago", 1975, listOf("Rock"), "https://i.discogs.com/t.jpg", "https://i.discogs.com/c.jpg"), chicago)
        assertEquals("Soundbluntz", other.artist)
        assertNull(other.year)
        assertNull(other.thumbnailUrl)
        assertNull(other.coverUrl)
    }

    @Test
    fun lastPageHasNoMore() {
        val page = DiscogsParser.parseSearch("""{"pagination": {"page": 3, "pages": 3}, "results": []}""")
        assertFalse(page.hasMore)
    }

    @Test
    fun parsesTracklistWithIndexTracksHeadingsAndVideos() {
        val album = Album("38776", "Fleetwood Mac", "Fleetwood Mac", 1975, emptyList(), "thumb", null)
        val tracks = DiscogsParser.parseTracklist(
            """
            {"title": "Fleetwood Mac",
             "artists": [{"name": "Fleetwood Mac", "anv": "", "join": ""}],
             "images": [{"type": "secondary", "uri": "back.jpg"}, {"type": "primary", "uri": "front.jpg"}],
             "tracklist": [
               {"type_": "heading", "position": "", "title": "Side A", "duration": ""},
               {"type_": "track", "position": "A1", "title": "Monday Morning", "duration": "2:48"},
               {"type_": "index", "position": "", "title": "Suite", "sub_tracks": [
                 {"type_": "track", "position": "A2a", "title": "Part One", "duration": "1:02:03"},
                 {"type_": "track", "position": "A2b", "title": "Part Two", "duration": ""}
               ]},
               {"type_": "track", "position": "B1", "title": "Guest Song", "duration": "3:00",
                "artists": [{"name": "Bob (3)", "anv": "", "join": "&"}, {"name": "Alice", "anv": "Ally", "join": ""}]}
             ],
             "videos": [
               {"uri": "https://www.youtube.com/watch?v=mm", "title": "Monday Morning", "duration": 168},
               {"uri": "https://vimeo.com/1", "title": "Part One", "duration": 3723}
             ]}
            """,
            album,
        )
        assertEquals(listOf("A1", "A2a", "A2b", "B1"), tracks.map { it.id.substringAfterLast(':') })
        assertEquals(listOf(168L, 3723L, 0L, 180L), tracks.map { it.durationSec })
        assertEquals("Fleetwood Mac", tracks[0].artist)
        assertEquals("Bob & Ally", tracks[3].artist)
        assertTrue(tracks.all { it.thumbnailUrl == "front.jpg" && it.albumId == "38776" && it.album == "Fleetwood Mac" })
        // Only YouTube links are used, and only for the track they match
        assertEquals("https://www.youtube.com/watch?v=mm", tracks[0].youtubeUrl)
        assertEquals(MatchSource.DISCOGS_VIDEO, tracks[0].matchSource)
        assertNull(tracks[1].matchSource)
        assertNull(tracks[1].youtubeUrl)
    }

    @Test
    fun parsesDurations() {
        assertEquals(252L, DiscogsParser.parseDuration("4:12"))
        assertEquals(0L, DiscogsParser.parseDuration(""))
        assertEquals(0L, DiscogsParser.parseDuration("4.12"))
    }
}
