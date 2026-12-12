package com.vynify.app.diag

import com.vynify.app.engine.Track

/**
 * Strips anything personal or secret from diagnostic log text before it is stored: URLs (stream
 * URLs carry the user's IP address and tokens) keep only their site, and IP addresses, e-mail
 * addresses, `key=value` secrets and long token-like strings are replaced. YouTube video ids
 * (11 characters) are kept: they identify the failing track.
 */
object LogRedactor {
    private val url = Regex("""\b(?:https?|wss?)://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val email = Regex("""[\w.+-]+@[\w-]+(?:\.[\w-]+)+""")
    private val keyValue = Regex(
        """\b(token|pot|potoken|visitor_?data|key|signature|sig|sid|cookie|auth\w*|password)(\s*[=:]\s*)[^\s&,;"']+""",
        RegexOption.IGNORE_CASE,
    )

    // At least 3 colons, so times like 12:34:56 stay
    private val ipv6 = Regex("""(?<![\w:])(?:[0-9a-f]{0,4}:){3,7}[0-9a-f]{1,4}(?![\w:])""", RegexOption.IGNORE_CASE)
    private val ipv4 = Regex("""(?<![\w.])(?:\d{1,3}\.){3}\d{1,3}(?![\w.])""")

    // Base64/hex-like runs mixing letters and digits; class names (no digits) and video ids (11) stay
    private val secret = Regex(
        """(?<![A-Za-z0-9_\-+/=%])(?=[A-Za-z0-9_\-+/=%]*\d)(?=[A-Za-z0-9_\-+/=%]*[A-Za-z])[A-Za-z0-9_\-+/=%]{24,}"""
    )

    private val videoIdPattern = Regex("""(?:[?&]v=|youtu\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])""")

    fun redact(text: String): String = text
        .replace(url) { "<url:${site(it.value)}>" }
        .replace(email, "<email>")
        .replace(keyValue) { "${it.groupValues[1]}${it.groupValues[2]}<redacted>" }
        .replace(ipv6, "<ip>")
        .replace(ipv4, "<ip>")
        .replace(secret, "<redacted>")

    /** The video id in a YouTube URL, or null. */
    fun videoId(url: String?): String? = url?.let { videoIdPattern.find(it)?.groupValues?.get(1) }

    /** How a track appears in the log: by its YouTube video id only, never by title. */
    fun trackLabel(track: Track): String =
        (videoId(track.youtubeUrl) ?: videoId(track.id))?.let { "video $it" } ?: "unmatched Discogs track"

    /** The site of a URL (its last two host labels), without anything that identifies the user. */
    private fun site(url: String): String {
        val host = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfterLast('@').substringBefore(':').lowercase()
        if (host.isEmpty() || host.all { it.isDigit() || it == '.' } || host.startsWith('[')) return "?"
        return host.split('.').takeLast(2).joinToString(".")
    }
}
