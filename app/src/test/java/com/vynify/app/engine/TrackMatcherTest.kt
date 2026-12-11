package com.vynify.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackMatcherTest {
    private fun track(title: String, artist: String, durationSec: Long = 0) =
        Track("discogs:1:A1", title, artist, durationSec, null, Origin.DISCOGS)

    private fun c(url: String, title: String, artist: String = "", durationSec: Long = 0) =
        Candidate(url, title, artist, durationSec)

    @Test
    fun stripsExtrasFromTitles() {
        assertEquals("Get Lucky", TrackMatcher.coreTitle("Get Lucky (feat. Pharrell Williams)"))
        assertEquals("Heroes", TrackMatcher.coreTitle("Heroes - 2017 Remaster"))
        assertEquals("Heroes", TrackMatcher.coreTitle("Heroes [Single Version]"))
        assertEquals("Song", TrackMatcher.coreTitle("Song feat. Someone"))
        // Nothing left after stripping: keep the original
        assertEquals("(Intro)", TrackMatcher.coreTitle("(Intro)"))
    }

    @Test
    fun usesTheFirstCreditedArtist() {
        assertEquals("Daft Punk", TrackMatcher.primaryArtist("Daft Punk, Pharrell Williams & Nile Rodgers"))
        assertEquals("Neil Young", TrackMatcher.primaryArtist("Neil Young With Crazy Horse"))
        assertEquals("Daft Punk Get Lucky", TrackMatcher.searchQuery(track("Get Lucky (Radio Edit)", "Daft Punk Featuring Pharrell")))
    }

    @Test
    fun prefersTheStudioVersionOverLiveAndCovers() {
        val target = track("Rhiannon", "Fleetwood Mac", 252)
        val best = TrackMatcher.best(
            target,
            listOf(
                c("live", "Rhiannon (Live)", "Fleetwood Mac", 420),
                c("cover", "Rhiannon - Cover", "Some Singer", 250),
                c("studio", "Rhiannon", "Fleetwood Mac", 251),
            ),
        )
        assertEquals("studio", best?.url)
    }

    @Test
    fun findsTheArtistInAVideoTitle() {
        val target = track("Zuma", "Neil Young", 0)
        val best = TrackMatcher.best(target, listOf(c("v", "Neil Young - Zuma (full)", "Random Uploads")))
        assertEquals("v", best?.url)
    }

    @Test
    fun rejectsOtherArtistsAndOtherSongs() {
        val target = track("Warm Ways", "Fleetwood Mac", 230)
        assertNull(TrackMatcher.best(target, listOf(c("a", "Warm Ways", "Another Band", 230))))
        assertNull(TrackMatcher.best(target, listOf(c("b", "Monday Morning", "Fleetwood Mac", 230))))
    }

    @Test
    fun rejectsAVeryDifferentLengthWhenTheTitleIsShort() {
        val target = track("Crystal", "Fleetwood Mac", 312)
        // An hour-long mix with the same words is not the track
        assertNull(TrackMatcher.best(target, listOf(c("mix", "Crystal - Fleetwood Mac remix", "DJ", 3600))))
    }

    @Test
    fun albumVideosMatchWithoutTheArtist() {
        val target = track("Over My Head", "Fleetwood Mac", 214)
        val videos = listOf(c("x", "Say You Love Me", durationSec = 250), c("y", "Over My Head", durationSec = 215))
        assertNull(TrackMatcher.best(target, videos))
        assertEquals("y", TrackMatcher.best(target, videos, requireArtist = false)?.url)
    }

    @Test
    fun ignoresAccentsAndCase() {
        val target = track("Déjà Vu", "Beyoncé")
        assertEquals("v", TrackMatcher.best(target, listOf(c("v", "DEJA VU", "Beyonce")))?.url)
    }
}
