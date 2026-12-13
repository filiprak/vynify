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
    fun ignoresAccentsAndCase() {
        val target = track("Déjà Vu", "Beyoncé")
        assertEquals("v", TrackMatcher.best(target, listOf(c("v", "DEJA VU", "Beyonce")))?.url)
    }

    // Real YouTube results for "Dire Straits Money For Nothing" (title, uploader, length)
    private val moneyForNothingSongs = listOf(
        c("remaster", "Money For Nothing (Remastered 1996)", "Dire Straits", 506),
        c("album", "Money For Nothing", "Dire Straits", 505),
        c("edit", "Money For Nothing", "Dire Straits", 248),
        c("karaoke", "Money For Nothing - (Dire Straits)", "Karaoke - Various Artists", 255),
        c("soundalike", "Money for Nothing (in the style of Dire Straits)", "Pop Music Workshop", 497),
    )

    @Test
    fun matchesTheSongWhenTheCatalogListsAnotherEditsLength() {
        // The Brothers In Arms LP has a 7:04 edit; YouTube Music only has 8:26 and 4:08
        val target = track("Money For Nothing", "Dire Straits", 424)
        assertEquals("remaster", TrackMatcher.best(target, moneyForNothingSongs)?.url)
    }

    @Test
    fun rejectsKaraokeAndSoundalikesEvenWithoutABetterResult() {
        val target = track("Money For Nothing", "Dire Straits", 248)
        val fakes = moneyForNothingSongs.filter { it.url == "karaoke" || it.url == "soundalike" }
        assertNull(TrackMatcher.best(target, fakes))
        assertNull(TrackMatcher.best(target.copy(durationSec = 506), fakes))
    }

    @Test
    fun rejectsFanEditsWithUnrelatedTitleWords() {
        val target = track("Money For Nothing", "Dire Straits", 424)
        val videos = listOf(
            c("official", "Dire Straits - Money For Nothing (Official Music Video)", "Dire Straits", 279),
            c("gta", "Dire Straits  - Money for Nothing  - GTA VI Robberies Sequence", "KokiNumberOne", 464),
            c("reaction", "Dire Straits - Money For Nothing - Reaction Compilation", "Mr Gosling", 794),
        )
        assertEquals("official", TrackMatcher.best(target, videos)?.url)
    }

    @Test
    fun doesNotPenaliseGuestCreditsOrDecorations() {
        val target = track("So What", "Miles Davis", 562)
        val song = c("s", "So What (feat. John Coltrane, Cannonball Adderley & Bill Evans)", "Miles Davis", 563)
        assertEquals(1.0, TrackMatcher.score(target, song)!!, 1e-9)
        val video = c("v", "Miles Davis - So What (Official Audio) [HD]", "Miles Davis", 562)
        assertEquals(1.0, TrackMatcher.score(target, video)!!, 1e-9)
    }

    @Test
    fun prefersTheArtistsOwnUploadAndIgnoresBracketedCredits() {
        val target = track("Stairway To Heaven", "Led Zeppelin", 400)
        val best = TrackMatcher.best(
            target,
            listOf(
                // A cover crediting the original artist, exactly the catalog's length
                c("cover", "Stairway to Heaven (led zeppelin)", "Scott D. Davis", 400),
                c("song", "Stairway to Heaven (Remaster)", "Led Zeppelin", 483),
            ),
        )
        assertEquals("song", best?.url)
        val byUploader = TrackMatcher.score(target, c("a", "Stairway To Heaven", "Led Zeppelin", 400))!!
        val inTitle = TrackMatcher.score(target, c("b", "Led Zeppelin - Stairway To Heaven", "Fan", 400))!!
        assert(byUploader > inTitle)
    }

    @Test
    fun keepsVersionWordsThatAreThePerformersName() {
        // "Live" here is the band, not a live recording
        val target = track("Lightning Crashes", "Live", 325)
        assertEquals("s", TrackMatcher.best(target, listOf(c("s", "Lightning Crashes", "Live", 326)))?.url)
    }
}
