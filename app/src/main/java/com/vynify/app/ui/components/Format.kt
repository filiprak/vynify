package com.vynify.app.ui.components

/** Formats a duration as `m:ss`, or `h:mm:ss` when an hour or longer. Negative values are "0:00". */
fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/**
 * "YouTube Music · Rhiannon (2004 Remaster)": where the playing audio was found and, when it differs
 * from the shown title, what the media is called there. "Loading…" while a catalog track is still
 * being matched ([matching]), else null until the track is resolved.
 */
fun formatMatch(source: String?, matchTitle: String?, title: String, matching: Boolean = false): String? {
    if (source == null) return if (matching) "Loading…" else null
    val media = matchTitle?.trim()?.takeIf { it.isNotEmpty() && !it.equals(title.trim(), ignoreCase = true) }
    return listOfNotNull(source, media).joinToString(" · ")
}
