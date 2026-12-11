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
    fun shuffleNeverRepeatsTheCurrentTrackAndAvoidsRecentOnes() = runBlocking {
        val albums = listOf(album("a"), album("b"), album("empty"))
        val tracklists = mapOf(
            "a" to (1..10).map { track("a:$it", "a") },
            "b" to (1..10).map { track("b:$it", "b") },
            "empty" to emptyList(),
        )
        val sequence = ShuffleSequence({ albums }, { tracklists.getValue(it.id) }, Random(42))
        var current = sequence.first()!!
        val played = mutableListOf(current.id)
        repeat(15) {
            current = sequence.after(current)!!
            played += current.id
        }
        // 20 tracks and a memory of 25: with this seed, the first 16 picks are all different
        assertEquals(played.size, played.toSet().size)
        assertTrue(played.all { it.startsWith("a:") || it.startsWith("b:") })
    }

    @Test
    fun shuffleWithASingleTrackRepeatsIt() = runBlocking {
        val only = track("a:1", "a")
        val sequence = ShuffleSequence({ listOf(album("a")) }, { listOf(only) }, Random(1))
        assertEquals("a:1", sequence.first()?.id)
        // Nothing else to pick: the shuffle ends (loop restarts it from first())
        assertNull(sequence.after(only))
    }

    @Test
    fun shuffleFollowsFavoriteChanges() = runBlocking {
        var albums = listOf(album("a"))
        val sequence = ShuffleSequence({ albums }, { a -> listOf(track("${a.id}:1", a.id), track("${a.id}:2", a.id)) }, Random(7))
        assertEquals("a", sequence.first()?.albumId)
        albums = listOf(album("b"))
        assertEquals("b", sequence.after(track("a:1", "a"))?.albumId)
        albums = emptyList()
        assertNull(sequence.after(track("b:1", "b")))
    }
}
