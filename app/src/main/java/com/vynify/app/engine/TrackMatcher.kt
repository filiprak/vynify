package com.vynify.app.engine

import java.text.Normalizer
import kotlin.math.abs

/** A YouTube search result (or a Discogs-linked video) that might be the wanted track. */
data class Candidate(val url: String, val title: String, val artist: String, val durationSec: Long)

/**
 * Picks the YouTube result that is the same recording as a catalog track. Pure logic: compares
 * title words, artist words and duration, and penalises versions the catalog track isn't
 * (live, remix, cover, ...).
 */
object TrackMatcher {
    private const val MIN_SCORE = 0.6
    private const val MIN_TITLE = 0.6
    private const val MIN_ARTIST = 0.5

    /** Words that mark a different version of a song unless the catalog title has them too. */
    private val VERSION_MARKERS = setOf(
        "live", "remix", "cover", "karaoke", "instrumental", "acoustic", "slowed", "sped",
        "nightcore", "reverb", "8d", "edit", "mashup", "bootleg", "tutorial", "lesson",
    )

    private val BRACKETS = Regex("""\([^)]*\)|\[[^]]*]""")
    private val VERSION_SUFFIX = Regex("""\s+-\s+.*\b(remaster\w*|version|edit|mono|stereo|mix|single)\b.*$""", RegexOption.IGNORE_CASE)
    private val FEATURING = Regex("""\s+(feat\.?|ft\.?|featuring)\s+.*$""", RegexOption.IGNORE_CASE)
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

    /**
     * Best candidate, or null if none is convincing. [requireArtist] is off for videos that are
     * already known to belong to the track's album, whose titles often omit the artist.
     */
    fun best(target: Track, candidates: List<Candidate>, requireArtist: Boolean = true): Candidate? =
        candidates.withIndex()
            .mapNotNull { (i, c) -> score(target, c, requireArtist)?.let { c to it - i * 0.005 } }
            .filter { it.second >= MIN_SCORE }
            .maxByOrNull { it.second }
            ?.first

    /** Match score in about [-1, 1], or null when the title or artist clearly differ. */
    internal fun score(target: Track, c: Candidate, requireArtist: Boolean = true): Double? {
        val wanted = words(coreTitle(target.title))
        val fullTarget = words(target.title + " " + target.artist)
        val titleWords = words(c.title)
        if (wanted.isEmpty()) return null
        val title = wanted.count { it in titleWords }.toDouble() / wanted.size
        if (title < MIN_TITLE) return null

        val artistWanted = words(primaryArtist(target.artist))
        val artist = if (artistWanted.isEmpty()) 1.0 else {
            val pool = words(c.artist) + titleWords
            artistWanted.count { it in pool }.toDouble() / artistWanted.size
        }
        if (requireArtist && artist < MIN_ARTIST) return null

        val duration = when {
            target.durationSec <= 0 || c.durationSec <= 0 -> 0.5
            else -> when (abs(target.durationSec - c.durationSec)) {
                in 0..3 -> 1.0
                in 4..8 -> 0.8
                in 9..20 -> 0.4
                in 21..60 -> 0.0
                else -> -1.0
            }
        }
        val penalty = VERSION_MARKERS.count { it in titleWords && it !in fullTarget } * 0.3
        val artistWeight = if (requireArtist) 0.3 else 0.0
        return (0.45 + 0.3 - artistWeight) * title + artistWeight * artist + 0.25 * duration - penalty
    }

    private fun words(s: String): Set<String> =
        WORD.findAll(Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(DIACRITICS, ""))
            .map { it.value }.toSet()

    private fun String.collapse() = replace(Regex("""\s+"""), " ").trim()
}
