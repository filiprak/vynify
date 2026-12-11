package com.vynify.app.settings

import com.vynify.app.engine.Album
import org.junit.Assert.assertEquals
import org.junit.Test

class FavoritesCodecTest {
    @Test
    fun roundTripsAlbums() {
        val albums = listOf(
            Album("38776", "Fleetwood Mac", "Fleetwood Mac", 1975, listOf("Rock", "Pop"), "t.jpg", "c.jpg"),
            Album("1", "Untitled \"Live\"", "", null, emptyList(), null, null),
        )
        assertEquals(albums, decodeAlbums(encodeAlbums(albums)))
    }

    @Test
    fun skipsEntriesWithoutId() {
        assertEquals(listOf("2"), decodeAlbums("""[{"title": "x"}, {"id": "2", "title": "y"}]""").map { it.id })
    }
}
