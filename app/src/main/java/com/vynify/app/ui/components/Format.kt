package com.vynify.app.ui.components

/** Formats a duration as `m:ss`, or `h:mm:ss` when an hour or longer. Negative values are "0:00". */
fun formatDuration(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}
