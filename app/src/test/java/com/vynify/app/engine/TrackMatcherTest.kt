package com.vynify.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackMatcherTest {
    private fun track(title: String, artist: String, durationSec: Long = 0) =
        Track("discogs:1:A1", title, artist, durationSec, null, Origin.DISCOGS)

    private fun c(url: String, title: String, artist: String = "") =
        Candidate(url, title, artist)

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
                c("live", "Rhiannon (Live)", "Fleetwood Mac"),
                c("cover", "Rhiannon - Cover", "Some Singer"),
                c("studio", "Rhiannon", "Fleetwood Mac"),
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
        assertNull(TrackMatcher.best(target, listOf(c("a", "Warm Ways", "Another Band"))))
        assertNull(TrackMatcher.best(target, listOf(c("b", "Monday Morning", "Fleetwood Mac"))))
    }

    @Test
    fun rejectsLongMixesByTheirTitle() {
        val target = track("Crystal", "Fleetwood Mac", 312)
        // An hour-long mix with the same words is not the track
        assertNull(TrackMatcher.best(target, listOf(c("mix", "Crystal - Fleetwood Mac remix", "DJ"))))
        assertNull(TrackMatcher.best(target, listOf(c("hour", "Fleetwood Mac - Crystal (1 Hour)", "Fan"))))
        assertNull(TrackMatcher.best(target, listOf(c("album", "Fleetwood Mac - Crystal (Full Album)", "Fan"))))
    }

    @Test
    fun ignoresAccentsAndCase() {
        val target = track("Déjà Vu", "Beyoncé")
        assertEquals("v", TrackMatcher.best(target, listOf(c("v", "DEJA VU", "Beyonce")))?.url)
    }

    // Real YouTube results for "Dire Straits Money For Nothing" (title, uploader)
    private val moneyForNothingSongs = listOf(
        c("remaster", "Money For Nothing (Remastered 1996)", "Dire Straits"),
        c("album", "Money For Nothing", "Dire Straits"),
        c("edit", "Money For Nothing", "Dire Straits"),
        c("karaoke", "Money For Nothing - (Dire Straits)", "Karaoke - Various Artists"),
        c("soundalike", "Money for Nothing (in the style of Dire Straits)", "Pop Music Workshop"),
    )

    @Test
    fun prefersTheCleanTitleWhateverTheCatalogsLength() {
        for (length in listOf(0L, 248L, 424L, 506L)) {
            val target = track("Money For Nothing", "Dire Straits", length)
            assertEquals("album", TrackMatcher.best(target, moneyForNothingSongs)?.url)
        }
    }

    // Real YouTube Music results for "Savage Only You"
    private val onlyYouSongs = listOf(
        c("extended", "Only You (Extended Version)", "Savage"),
        c("song", "Only You", "Savage"),
        c("remix", "Only You (Remix)", "Savage"),
        c("tech", "Only You (Tech Mix)", "Savage"),
        c("slow", "Only You (Slow Version)", "Savage"),
        c("tom", "Only You (Extended Mix)", "Tom Savage"),
        c("namesakes", "Only You 2014 (30th Anniversary Club Mix)", "The Namesakes meet Savage feat. Asia Ash"),
        c("obscure", "Only You", "Savage"),
    )

    @Test
    fun prefersThePlainSongOverOtherVersionsAndSimilarArtists() {
        for (length in listOf(0L, 228L, 302L, 373L, 393L, 418L, 431L)) {
            val target = track("Only You", "Savage", length)
            assertEquals("song", TrackMatcher.best(target, onlyYouSongs)?.url)
            assertEquals("song", TrackMatcher.best(target.copy(title = "Only You (Radio Version)"), onlyYouSongs)?.url)
        }
    }

    @Test
    fun picksTheVersionTheCatalogNames() {
        val target = track("Only You (Extended Version)", "Savage")
        assertEquals("extended", TrackMatcher.best(target, onlyYouSongs.reversed())?.url)
    }

    @Test
    fun prefersAnotherCutByTheArtistOverASimilarlyNamedOne() {
        val target = track("Only You", "Savage")
        val results = listOf(c("tom", "Only You", "Tom Savage"), c("extended", "Only You (Extended Version)", "Savage"))
        assertEquals("extended", TrackMatcher.best(target, results)?.url)
    }

    @Test
    fun rejectsKaraokeAndSoundalikesEvenWithoutABetterResult() {
        val target = track("Money For Nothing", "Dire Straits", 248)
        val fakes = moneyForNothingSongs.filter { it.url == "karaoke" || it.url == "soundalike" }
        assertNull(TrackMatcher.best(target, fakes))
    }

    @Test
    fun rejectsFanEditsWithUnrelatedTitleWords() {
        val target = track("Money For Nothing", "Dire Straits", 424)
        val videos = listOf(
            c("official", "Dire Straits - Money For Nothing (Official Music Video)", "Dire Straits"),
            c("gta", "Dire Straits  - Money for Nothing  - GTA VI Robberies Sequence", "KokiNumberOne"),
            c("reaction", "Dire Straits - Money For Nothing - Reaction Compilation", "Mr Gosling"),
        )
        assertEquals("official", TrackMatcher.best(target, videos)?.url)
    }

    @Test
    fun ignoresGuestCreditsAndBarelyCountsDecorations() {
        val target = track("So What", "Miles Davis", 562)
        val song = c("s", "So What (feat. John Coltrane, Cannonball Adderley & Bill Evans)", "Miles Davis")
        assertEquals(1.0, TrackMatcher.score(target, song)!!, 1e-9)
        val video = c("v", "Miles Davis - So What (Official Audio) [HD]", "Miles Davis")
        assertEquals(1.0, TrackMatcher.score(target, video)!!, 0.05)
    }

    @Test
    fun prefersTheArtistsOwnUploadAndIgnoresBracketedCredits() {
        val target = track("Stairway To Heaven", "Led Zeppelin", 400)
        val best = TrackMatcher.best(
            target,
            listOf(
                // A cover crediting the original artist
                c("cover", "Stairway to Heaven (led zeppelin)", "Scott D. Davis"),
                c("song", "Stairway to Heaven (Remaster)", "Led Zeppelin"),
            ),
        )
        assertEquals("song", best?.url)
        val byUploader = TrackMatcher.score(target, c("a", "Stairway To Heaven", "Led Zeppelin"))!!
        val inTitle = TrackMatcher.score(target, c("b", "Led Zeppelin - Stairway To Heaven", "Fan"))!!
        assert(byUploader > inTitle)
    }

    @Test
    fun keepsVersionWordsThatAreThePerformersName() {
        // "Live" here is the band, not a live recording
        val target = track("Lightning Crashes", "Live", 325)
        assertEquals("s", TrackMatcher.best(target, listOf(c("s", "Lightning Crashes", "Live")))?.url)
    }
}
