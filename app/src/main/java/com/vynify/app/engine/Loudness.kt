package com.vynify.app.engine

import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import kotlin.math.pow

/**
 * YouTube's loudness measurement for each video, taken from the player responses the extractor
 * fetches (the extractor itself drops it). `loudnessDb` is how far the audio sits above
 * YouTube's reference level, about -14 LUFS: YouTube's own players turn loud videos down by it.
 * The audio streams themselves are not normalized, and both YouTube Music songs and YouTube
 * videos range from about -9 to +9 dB, so tracks played one after another can jump in volume.
 */
object Loudness {
    private val map = object : LinkedHashMap<String, Float>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Float>?) = size > 32
    }

    /** Remembers the loudness in a player API response, if it has one. */
    fun record(url: String, requestBody: ByteArray?, responseBody: String) {
        if (!url.contains(PLAYER_PATH) || requestBody == null) return
        val videoId = videoId(requestBody.decodeToString()) ?: return
        val loudness = parseLoudnessDb(responseBody) ?: return
        synchronized(map) { map[videoId] = loudness }
    }

    /** The loudness recorded for a video, null if YouTube gave none. */
    operator fun get(videoId: String): Float? = synchronized(map) { map[videoId] }

    internal fun videoId(requestJson: String): String? = try {
        JsonParser.`object`().from(requestJson).getString("videoId")?.takeIf { it.isNotBlank() }
    } catch (e: Exception) {
        null
    }

    /**
     * Responses differ by client: some give `audioConfig.loudnessDb`, some only the audio
     * formats' `loudnessDb`, some only the absolute level in LKFS (= LUFS).
     */
    internal fun parseLoudnessDb(responseJson: String): Float? = try {
        val root = JsonParser.`object`().from(responseJson)
        val config = root.getObject("playerConfig").getObject("audioConfig")
        val formats = root.getObject("streamingData").getArray("adaptiveFormats")
            .filterIsInstance<JsonObject>()
            .filter { it.getString("mimeType").orEmpty().startsWith("audio/") }
        when {
            config.isNumber("loudnessDb") -> config.getFloat("loudnessDb")
            formats.any { it.isNumber("loudnessDb") } ->
                formats.first { it.isNumber("loudnessDb") }.getFloat("loudnessDb")
            config.isNumber("trackAbsoluteLoudnessLkfs") ->
                config.getFloat("trackAbsoluteLoudnessLkfs") - REFERENCE_LUFS
            config.isNumber("perceptualLoudnessDb") -> config.getFloat("perceptualLoudnessDb") - REFERENCE_LUFS
            else -> null
        }
    } catch (e: Exception) {
        null
    }

    /**
     * The gain that brings a video to [TARGET_DB], where YouTube Music songs typically sit: loud
     * videos are turned down fully, quiet ones up by at most [MAX_BOOST_DB] (boosting needs
     * headroom), and implausible values are ignored.
     */
    fun gainDb(loudnessDb: Float?): Float {
        if (loudnessDb == null || loudnessDb.isNaN() || loudnessDb !in PLAUSIBLE) return 0f
        return (TARGET_DB - loudnessDb).coerceAtMost(MAX_BOOST_DB)
    }

    /** Linear player volume for the cut part of [gainDb] (1 when boosting). */
    fun volume(gainDb: Float): Float = if (gainDb >= 0f) 1f else 10f.pow(gainDb / 20f)

    /** Boost for the loudness enhancer, in millibels (0 when cutting). */
    fun boostMillibels(gainDb: Float): Int = if (gainDb <= 0f) 0 else (gainDb * 100).toInt()

    const val MAX_BOOST_DB = 6f

    /**
     * Level to bring videos to: the median `loudnessDb` of YouTube Music songs (+4.3 dB in 120
     * songs from 40 mainstream searches, middle half +1.7 to +6.4; videos +3.7), about -10 LUFS.
     * YouTube's own -14 LUFS reference would leave videos clearly quieter than the songs.
     */
    const val TARGET_DB = 4f

    /** YouTube's reference level: `loudnessDb` 0. */
    private const val REFERENCE_LUFS = -14f
    private val PLAUSIBLE = -30f..30f
    private const val PLAYER_PATH = "/youtubei/v1/player"
}
