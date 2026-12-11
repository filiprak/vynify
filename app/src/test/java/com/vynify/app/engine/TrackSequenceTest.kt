package com.vynify.app.engine

import java.io.IOException
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSequenceTest {
    private fun track(id: String, albumId: String? = null) =
        Track(id, id, "Artist", 0, null, if (albumId == null) Origin.YOUTUBE else Origin.DISCOGS, albumId = albumId)

    private fun album(id: String) = Album(id, id, "Artist", null, emptyList(), null, null)

    /** Pages of [pageSize] tracks out of [total], counting fetches. */
    private class FakeTracks(total: Int, pageSize: Int) {
        var fetches = 0
        val all = (1..total).map { Track("t$it", "t$it", "", 0, null, Origin.YOUTUBE) }
        val list = PagedList(Track::id) { page ->
            fetches++
            val items = all.drop((page - 1) * pageSize).take(pageSize)
            Page(items, page * pageSize < all.size)
        }
    }

    @Test
    fun playsInOrderAndLoadsMorePagesAtTheEnd() = runBlocking {
        val fake = FakeTracks(total = 5, pageSize = 2)
        fake.list.loadMore()
        val sequence = ListSequence(fake.list)
        assertEquals("t2", sequence.after(track("t1"))?.id)
        assertEquals(1, fake.fetches)
        // t2 is the last loaded result: the next page is fetched
        assertEquals("t3", sequence.after(track("t2"))?.id)
        assertEquals(2, fake.fetches)
        assertEquals("t5", sequence.after(track("t4"))?.id)
        assertNull(sequence.after(track("t5")))
    }

    @Test
    fun loopsBackToTheFirstResultOnlyWhenLoopIsOn() = runBlocking {
        val fake = FakeTracks(total = 2, pageSize = 10)
        fake.list.loadMore()
        val sequence = ListSequence(fake.list)
        assertNull(sequence.next(track("t2"), loop = false))
        assertEquals("t1", sequence.next(track("t2"), loop = true)?.id)
        assertEquals("t2", sequence.next(track("t1"), loop = true)?.id)
    }

    @Test
    fun unknownTrackHasNoNext() = runBlocking {
        val fake = FakeTracks(total = 2, pageSize = 10)
        fake.list.loadMore()
        assertNull(ListSequence(fake.list).after(track("elsewhere")))
    }

    @Test
    fun failedPageLoadEndsTheSequence() = runBlocking {
        var calls = 0
        val list = PagedList(Track::id) { page ->
            calls++
            if (page > 1) throw IOException("offline")
            Page(listOf(track("a")), hasMore = true)
        }
        list.loadMore()
        assertNull(ListSequence(list).after(track("a")))
        assertEquals(2, calls)
    }

    @Test
    fun albumsPlayTheirTracklistThenTheNextAlbumSkippingEmptyOnes() = runBlocking {
        val tracklists = mapOf(
            "m1" to listOf(track("m1:A1", "m1"), track("m1:A2", "m1")),
            "m2" to emptyList(),
            "m3" to listOf(track("m3:A1", "m3")),
        )
        val albums = PagedList(Album::id) { page ->
            if (page == 1) Page(listOf(album("m1"), album("m2")), hasMore = true)
            else Page(listOf(album("m3")), hasMore = false)
        }
        albums.loadMore()
        val sequence = AlbumSequence(albums) { tracklists.getValue(it.id) }

        assertEquals("m1:A1", sequence.first()?.id)
        assertEquals("m1:A2", sequence.after(track("m1:A1", "m1"))?.id)
        // m2 has no tracks; m3 is on the next page
        assertEquals("m3:A1", sequence.after(track("m1:A2", "m1"))?.id)
        assertNull(sequence.after(track("m3:A1", "m3")))
        assertEquals("m1:A1", sequence.next(track("m3:A1", "m3"), loop = true)?.id)
    }

    @Test
    fun pagedListDropsDuplicatesAcrossPages() = runBlocking {
        val list = PagedList(Track::id) { page ->
            if (page == 1) Page(listOf(track("a"), track("b")), hasMore = true)
            else Page(listOf(track("b"), track("c")), hasMore = false)
        }
        list.loadMore()
        list.loadMore()
        assertEquals(listOf("a", "b", "c"), list.items.map { it.id })
    }

    @Test
    fun shuffleCyclesThroughThePlaylistBeforeRepeating() = runBlocking {
        val tracks = (1..20).map { track("t$it") }
        val sequence = ShuffleSequence({ tracks }, Random(42))
        var current = sequence.first()!!
        val played = mutableListOf(current.id)
        repeat(19) {
            current = sequence.after(current)!!
            played += current.id
        }
        assertEquals(tracks.map { it.id }.toSet(), played.toSet())
        // ...and then goes on without ending or repeating the current track
        repeat(30) {
            val next = sequence.after(current)!!
            assertTrue(next.id != current.id)
            current = next
        }
    }

    @Test
    fun shuffleWithASingleTrackEnds() = runBlocking {
        val only = track("a")
        val sequence = ShuffleSequence({ listOf(only) }, Random(1))
        assertEquals("a", sequence.first()?.id)
        // Nothing else to pick: the shuffle ends (loop restarts it from first())
        assertNull(sequence.after(only))
    }

    @Test
    fun shuffleFollowsPlaylistEdits() = runBlocking {
        var tracks = listOf(track("a"), track("b"))
        val sequence = ShuffleSequence({ tracks }, Random(7))
        val first = sequence.first()!!
        tracks = listOf(first, track("c"))
        assertEquals("c", sequence.after(first)?.id)
        tracks = emptyList()
        assertNull(sequence.after(track("c")))
    }

    @Test
    fun shuffleModePlaysRandomLoadedResultsWithoutEnding() = runBlocking {
        val fake = FakeTracks(total = 30, pageSize = 10)
        fake.list.loadMore()
        val sequence = ListSequence(fake.list)
        val picker = RandomPicker(Random(3))
        var current = fake.all.first()
        val played = mutableSetOf(current.id)
        repeat(9) {
            val next = sequence.next(current, loop = false, shuffle = picker)!!
            assertTrue(next.id != current.id)
            current = next
            played += current.id
        }
        // Every loaded result once before any repeats; no further pages are fetched
        assertEquals(fake.all.take(10).map { it.id }.toSet(), played)
        assertEquals(1, fake.fetches)
        // The last result doesn't end a shuffle, even with loop off
        assertTrue(sequence.next(fake.all[9], loop = false, shuffle = picker) != null)
    }

    @Test
    fun shuffleModeOverAlbumsPicksTracksOfRandomAlbums() = runBlocking {
        val tracklists = mapOf(
            "m1" to listOf(track("m1:A1", "m1"), track("m1:A2", "m1")),
            "m2" to emptyList(),
            "m3" to listOf(track("m3:A1", "m3")),
        )
        val fetched = mutableSetOf<String>()
        val albums = PagedList(Album::id) { Page(listOf(album("m1"), album("m2"), album("m3")), hasMore = false) }
        albums.loadMore()
        val sequence = AlbumSequence(albums) { fetched += it.id; tracklists.getValue(it.id) }
        val picker = RandomPicker(Random(5))
        var current = track("m1:A1", "m1")
        val played = mutableSetOf(current.id)
        repeat(6) {
            val next = sequence.random(current, picker)!!
            assertTrue(next.id != current.id)
            current = next
            played += current.id
        }
        assertEquals(setOf("m1:A1", "m1:A2", "m3:A1"), played)
    }

    @Test
    fun playlistPlaysInOrderAndFollowsRemovals() = runBlocking {
        var tracks = listOf(track("a"), track("b"), track("c"))
        val sequence = PlaylistSequence { tracks }
        assertEquals("a", sequence.first()?.id)
        assertEquals("b", sequence.after(track("a"))?.id)
        tracks = listOf(track("a"), track("c"))
        assertEquals("c", sequence.after(track("a"))?.id)
        assertNull(sequence.after(track("c")))
        assertEquals("a", sequence.next(track("c"), loop = true)?.id)
        // The playing track was removed: nothing to continue from
        assertNull(sequence.after(track("b")))
    }
}
