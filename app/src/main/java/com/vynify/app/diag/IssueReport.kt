package com.vynify.app.diag

import java.net.URLEncoder

/**
 * Builds the link to a pre-filled "new issue" page on GitHub: a template for the user's own
 * description, the app and device versions, and as much of the diagnostic log (newest lines)
 * as fits in a link browsers and GitHub accept.
 */
object IssueReport {
    const val NEW_ISSUE_URL = "https://github.com/filiprak/vynify/issues/new"

    /** GitHub rejects much longer links. */
    const val MAX_URL_LENGTH = 8_000

    data class Link(val url: String, val includedLines: Int, val totalLines: Int) {
        val truncated get() = includedLines < totalLines
    }

    fun link(title: String, device: List<String>, log: String, maxLength: Int = MAX_URL_LENGTH): Link {
        val lines = log.lines().filter { it.isNotBlank() }.map { it.replace("```", "'''") }
        val prefix = "$NEW_ISSUE_URL?title=${encode(title)}&body="
        // Room for the log: what is left with the longer of the two notes
        val overhead = prefix.length + maxOf(
            encode(body(device, note(lines.size, lines.size), "", lines.isNotEmpty())).length,
            encode(body(device, note(lines.size - 1, lines.size), "", lines.isNotEmpty())).length,
        )
        var budget = maxLength - overhead
        var count = 0
        for (line in lines.asReversed()) {
            val cost = encode(line + "\n").length
            if (cost > budget) break
            budget -= cost
            count++
        }
        val included = lines.takeLast(count).joinToString("\n")
        val body = body(device, note(count, lines.size), included, lines.isNotEmpty())
        return Link(prefix + encode(body), count, lines.size)
    }

    /** What goes on the clipboard when the log doesn't fit in the link. */
    fun fullText(device: List<String>, log: String): String =
        device.joinToString("\n", postfix = "\n\n") { "- $it" } + log.trimEnd()

    private fun note(included: Int, total: Int) = when {
        total == 0 -> "The log is empty."
        included >= total -> "The full log ($total lines), oldest first."
        else -> "The newest $included of $total lines. The full log was copied to the clipboard: " +
            "paste it below if it helps."
    }

    private fun body(device: List<String>, note: String, log: String, withLog: Boolean) = buildString {
        append("### What happened?\n")
        append("<!-- What did you do, what did you expect, and what happened instead? -->\n\n\n")
        append("### Device\n")
        device.forEach { append("- ").append(it).append('\n') }
        append("\n### Log\n").append(note).append('\n')
        if (withLog) {
            append("<details><summary>Log</summary>\n\n```text\n").append(log).append("\n```\n\n</details>\n")
        }
    }

    private fun encode(text: String): String = URLEncoder.encode(text, Charsets.UTF_8).replace("+", "%20")
}
