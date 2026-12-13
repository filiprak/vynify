package com.vynify.app.engine

import java.text.Normalizer
import kotlin.math.abs

/** A YouTube search result that might be the wanted track. */
data class Candidate(val url: String, val title: String, val artist: String, val durationSec: Long)

/**
 * Picks the YouTube result that is the same recording as a catalog track. Pure logic: compares
 * title words, artist words and duration, and penalises versions the catalog track isn't
 * (live, remix, cover, karaoke, soundalikes, ...) and titles with unrelated extra words.
 */
object TrackMatcher {
    private const val MIN_SCORE = 0.6
    private const val MIN_TITLE = 0.6
    private const val MIN_ARTIST = 0.5

    /** Words that mark a different version of a song unless the catalog title has them too. */
    private val VERSION_MARKERS = setOf(
        "live", "remix", "cover", "karaoke", "instrumental", "acoustic", "slowed", "sped",
        "nightcore", "reverb", "8d", "edit", "mashup", "bootleg", "tutorial", "lesson", "tribute",
        "reaction",
    )

    /** Phrases of soundalike and karaoke uploads ("in the style of ..."). */
    private val SOUNDALIKE_PHRASES = listOf(
        "in the style of", "originally performed", "made famous", "as performed by",
    )

    /** Words that often decorate the real track's title and say nothing about the version. */
    private val NEUTRAL_WORDS = setOf(
        "official", "video", "audio", "music", "musicvideo", "lyrics", "lyric", "hq", "hd", "4k",
        "remaster", "remastered", "version", "original", "stereo", "mono", "single", "album",
        "visualizer", "visualiser", "clip", "mv", "full", "song", "the", "a", "an", "and", "of",
        "by", "from", "feat", "ft", "featuring", "with", "x", "vs",
    )

    /** Penalty per unrelated extra title word, and its cap. */
    private const val EXTRA_WORD_PENALTY = 0.05
    private const val MAX_EXTRA_PENALTY = 0.3

    /** Weight of an artist found only in the result's title, not in its uploader name. */
    private const val ARTIST_IN_TITLE_ONLY = 0.7

    private val BRACKETS = Regex("""\([^)]*\)|\[[^]]*]""")
    private val VERSION_SUFFIX = Regex("""\s+-\s+.*\b(remaster\w*|version|edit|mono|stereo|mix|single)\b.*$""", RegexOption.IGNORE_CASE)
    private val FEATURING = Regex("""\s+(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
    private val FEATURING_BRACKET = Regex("""[(\[]\s*(feat\.?|ft\.?|featuring|with)\s[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
    private val ARTIST_SEPARATORS = Regex("""\s*(,|&|\+|/|\s(feat\.?|ft\.?|featuring|with|x|and|vs\.?)\s)\s*""", RegexOption.IGNORE_CASE)
    private val WORD = Regex("""[\p{L}\p{N}]+""")
    private val DIACRITICS = Regex("""\p{Mn}+""")

    /** YouTube query for a catalog track: main artist and the title without extras. */
    fun searchQuery(track: Track): String =
        listOf(primaryArtist(track.artist), coreTitle(track.title)).filter { it.isNotBlank() }.joinToString(" ")

    /** Title without bracketed parts, "feat." credits or " - Remastered 2011"-style suffixes. */
    fun coreTitle(title: String): String =
        title.replace(BRACKETS, " ").replace(VERSION_SUFFIX, "").replace(FEATURING, "").collapse()
            .ifEmpty { title.trim() }

    /** First credited artist ("Daft Punk, Pharrell Williams & Nile Rodgers" -> "Daft Punk"). */
    fun primaryArtist(artist: String): String = artist.split(ARTIST_SEPARATORS).first().trim()

    /** Best candidate, or null if none is convincing. */
    fun best(target: Track, candidates: List<Candidate>): Candidate? =
        candidates.withIndex()
            .mapNotNull { (i, c) -> score(target, c)?.let { c to it - i * 0.005 } }
            .filter { it.second >= MIN_SCORE }
            .maxByOrNull { it.second }
            ?.first

    /** Match score in about [-1, 1], or null when the title or artist clearly differ. */
    internal fun score(target: Track, c: Candidate): Double? {
        val wanted = words(coreTitle(target.title))
        val fullTarget = words(target.title + " " + target.artist + " " + target.album.orEmpty())
        val titleWords = words(c.title)
        val uploaderWords = words(c.artist)
        if (wanted.isEmpty()) return null
        val title = wanted.count { it in titleWords }.toDouble() / wanted.size
        if (title < MIN_TITLE) return null

        // The artist's own upload beats a title that merely names them; an artist named only in
        // brackets ("Song (Artist)") is how covers credit the original, so that doesn't count
        val artistWanted = words(primaryArtist(target.artist))
        val artist = if (artistWanted.isEmpty()) 1.0 else {
            val titleOutsideBrackets = words(c.title.replace(BRACKETS, " "))
            val byUploader = artistWanted.count { it in uploaderWords }.toDouble() / artistWanted.size
            val anywhere = artistWanted.count { it in uploaderWords || it in titleOutsideBrackets }
                .toDouble() / artistWanted.size
            if (anywhere < MIN_ARTIST) return null
            maxOf(byUploader, ARTIST_IN_TITLE_ONLY * anywhere)
        }

        // Releases list different edits of a song (LP vs CD vs single), so a length far off
        // only counts against a result; it rules out nothing but hour-long mixes
        val duration = when {
            target.durationSec <= 0 || c.durationSec <= 0 -> 0.5
            else -> when (abs(target.durationSec - c.durationSec)) {
                in 0..3 -> 1.0
                in 4..8 -> 0.8
                in 9..20 -> 0.4
                in 21..60 -> 0.0
                in 61..300 -> -0.3
                else -> -1.0
            }
        }

        val markers = VERSION_MARKERS.count { (it in titleWords || it in uploaderWords) && it !in fullTarget }
        val phraseText = " " + (wordList(c.title) + wordList(c.artist)).joinToString(" ") + " "
        val soundalikes = SOUNDALIKE_PHRASES.count { " $it " in phraseText }
        // Guest credits are not extras; anything else unrelated hints at a fan edit or compilation
        val creditless = words(c.title.replace(FEATURING_BRACKET, " ").replace(FEATURING, ""))
        val extras = creditless.count {
            it !in fullTarget && it !in NEUTRAL_WORDS && it !in VERSION_MARKERS && !it.all(Char::isDigit)
        }
        val penalty = (markers + soundalikes) * 0.3 + minOf(extras * EXTRA_WORD_PENALTY, MAX_EXTRA_PENALTY)
        return 0.45 * title + 0.3 * artist + 0.25 * duration - penalty
    }

    private fun words(s: String): Set<String> = wordList(s).toSet()

    private fun wordList(s: String): List<String> =
        WORD.findAll(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(DIACRITICS, ""))
            .map { it.value }.toList()

    private fun String.collapse() = replace(Regex("""\s+"""), " ").trim()
}
