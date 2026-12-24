package com.vynify.app.engine

import java.text.Normalizer
import kotlin.math.abs

/** A YouTube search result that might be the wanted track. */
data class Candidate(val url: String, val title: String, val artist: String)

/**
 * Picks the YouTube result that is the same song as a catalog track. Pure logic: compares title
 * and artist words and prefers the cleanest title, i.e. the one with the fewest words the catalog
 * doesn't have; other versions (live, remix, cover, karaoke, soundalikes, ...) are ruled out.
 * Track lengths are deliberately not compared: releases list different edits of a song, so a
 * close length often belonged to the wrong version.
 */
object TrackMatcher {
    private const val MIN_SCORE = 0.65
    private const val MIN_TITLE = 0.6
    private const val MIN_ARTIST = 0.5
    private const val TITLE_WEIGHT = 0.6
    private const val ARTIST_WEIGHT = 0.4

    /** Words that mark a different recording unless the catalog has them too. */
    private val VERSION_MARKERS = setOf(
        "live", "remix", "cover", "karaoke", "instrumental", "acoustic", "slow", "slowed", "sped",
        "nightcore", "reverb", "8d", "mashup", "bootleg", "tutorial", "lesson", "tribute",
        "reaction", "demo", "loop", "hour", "hours",
    )

    /** Words that mark another cut of the song: fine only when there is no plain one. */
    private val EDIT_MARKERS = setOf("edit", "mix", "extended", "club", "dub")

    /** Phrases of soundalike and karaoke uploads ("in the style of ...") and whole albums. */
    private val REJECTED_PHRASES = listOf(
        "in the style of", "originally performed", "made famous", "as performed by",
        "full album",
    )

    /** Words that often decorate the real track's title and say nothing about the version. */
    private val NEUTRAL_WORDS = setOf(
        "official", "video", "audio", "music", "musicvideo", "lyrics", "lyric", "hq", "hd", "4k",
        "remaster", "remastered", "version", "original", "stereo", "mono", "single", "album",
        "visualizer", "visualiser", "clip", "mv", "full", "song", "the", "a", "an", "and", "of",
        "by", "from", "feat", "ft", "featuring", "with", "x", "vs",
    )

    /** Penalty per [VERSION_MARKERS] word or rejected phrase; one is enough to rule a result out. */
    private const val VERSION_PENALTY = 0.4

    /** Penalty per [EDIT_MARKERS] word. */
    private const val EDIT_PENALTY = 0.15

    /** Penalty per unrelated extra title word, and its cap. */
    private const val EXTRA_WORD_PENALTY = 0.05
    private const val MAX_EXTRA_PENALTY = 0.3

    /** Penalty per decoration ("Remastered 1996"), and its cap: only decides between equals. */
    private const val DECORATION_PENALTY = 0.01
    private const val MAX_DECORATION_PENALTY = 0.05

    /** Penalty per word of the catalog's version ("Extended Version") that the result lacks. */
    private const val MISSING_WORD_PENALTY = 0.05
    private const val MAX_MISSING_PENALTY = 0.1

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

    /** Match score, 1 for the same clean title and artist; null when either clearly differs. */
    internal fun score(target: Track, c: Candidate): Double? {
        val wanted = words(coreTitle(target.title))
        val fullTarget = words(target.title + " " + target.artist + " " + target.album.orEmpty())
        val titleWords = words(c.title)
        val uploaderWords = words(c.artist)
        if (wanted.isEmpty()) return null
        val title = wanted.count { it in titleWords }.toDouble() / wanted.size
        if (title < MIN_TITLE) return null
        val artist = artistScore(target, c, uploaderWords) ?: return null

        val versions = VERSION_MARKERS.count { (it in titleWords || it in uploaderWords) && it !in fullTarget }
        val phraseText = " " + (wordList(c.title) + wordList(c.artist)).joinToString(" ") + " "
        val rejectedPhrases = REJECTED_PHRASES.count { " $it " in phraseText }

        // Guest credits are not extras; anything else the catalog doesn't have makes the title
        // less clean, and unrelated words hint at a fan edit or compilation
        val added = creditless(c.title) - fullTarget - VERSION_MARKERS
        val edits = added.count { it in EDIT_MARKERS }
        val decorations = added.count { it in NEUTRAL_WORDS || it.all(Char::isDigit) }
        val extras = added.size - edits - decorations
        val missing = (creditless(target.title) - wanted - NEUTRAL_WORDS).count { it !in titleWords }

        val penalty = (versions + rejectedPhrases) * VERSION_PENALTY +
            edits * EDIT_PENALTY +
            minOf(extras * EXTRA_WORD_PENALTY, MAX_EXTRA_PENALTY) +
            minOf(decorations * DECORATION_PENALTY, MAX_DECORATION_PENALTY) +
            minOf(missing * MISSING_WORD_PENALTY, MAX_MISSING_PENALTY)
        return TITLE_WEIGHT * title + ARTIST_WEIGHT * artist - penalty
    }

    /**
     * How well the result's artist fits, 0..1, or null if it clearly differs. The artist's own
     * upload beats a title that merely names them, and other words in the uploader's name lower
     * the score ("Tom Savage" is not "Savage"). An artist named only in brackets
     * ("Song (Artist)") is how covers credit the original, so that doesn't count.
     */
    private fun artistScore(target: Track, c: Candidate, uploaderWords: Set<String>): Double? {
        val wanted = words(primaryArtist(target.artist))
        if (wanted.isEmpty()) return 1.0
        val titleWords = words(c.title.replace(BRACKETS, " "))
        val anywhere = wanted.count { it in uploaderWords || it in titleWords }.toDouble() / wanted.size
        if (anywhere < MIN_ARTIST) return null

        val credited = words(target.artist)
        val own = uploaderWords.count { it in credited }
        val foreign = uploaderWords.count { it !in credited && it !in NEUTRAL_WORDS }
        val purity = if (own == 0) 0.0 else own.toDouble() / (own + foreign)
        val byUploader = purity * wanted.count { it in uploaderWords } / wanted.size
        val inTitle = wanted.count { it in titleWords }.toDouble() / wanted.size
        return maxOf(byUploader, ARTIST_IN_TITLE_ONLY * inTitle)
    }

    /** Title words without guest credits. */
    private fun creditless(title: String): Set<String> =
        words(title.replace(FEATURING_BRACKET, " ").replace(FEATURING, ""))

    private fun words(s: String): Set<String> = wordList(s).toSet()

    private fun wordList(s: String): List<String> =
        WORD.findAll(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(DIACRITICS, ""))
            .map { it.value }.toList()

    private fun String.collapse() = replace(Regex("""\s+"""), " ").trim()
}
