package com.vynify.app.diag

/** One [DiagLog] entry: its first line split up, plus any indented lines (exception chain). */
data class LogEntry(
    val time: String,
    /** `I`, `W`, `E` or `F` (crash). */
    val level: Char,
    val tag: String,
    val message: String,
    /** Causes and stack frames, as written; empty when there are none. */
    val details: String = "",
)

/** Which entries the log viewer shows, by level. */
enum class LogLevelFilter(val label: String, private val levels: Set<Char>?) {
    ALL("All", null),
    WARNINGS("Warnings", setOf('W')),
    ERRORS("Errors", setOf('E', 'F'));

    fun matches(level: Char) = levels == null || level in levels
}

object LogEntries {
    // "MM-dd HH:mm:ss.SSS L/Tag: message" (see DiagLog.format)
    private val head = Regex("""^(\d\d-\d\d \d\d:\d\d:\d\d\.\d{3}) ([A-Z])/([^:]*): ?(.*)$""")

    /** Parses the log text, oldest first. A line that is no entry's head joins the one before. */
    fun parse(text: String): List<LogEntry> {
        val entries = mutableListOf<LogEntry>()
        val details = StringBuilder()
        fun flushDetails() {
            if (details.isEmpty() || entries.isEmpty()) return
            entries[entries.lastIndex] = entries.last().copy(details = details.toString().trimEnd('\n'))
            details.clear()
        }
        text.lineSequence().forEach { line ->
            val match = head.matchEntire(line)
            if (match != null) {
                flushDetails()
                val (time, level, tag, message) = match.destructured
                entries += LogEntry(time, level.single(), tag, message)
            } else if (line.isNotBlank()) {
                if (entries.isEmpty()) entries += LogEntry("", 'I', "", line.trim()) // trimmed head
                else details.append(line).append('\n')
            }
        }
        flushDetails()
        return entries
    }

    /** The entries of [level] that contain [query] (case ignored) anywhere, newest first. */
    fun filter(entries: List<LogEntry>, query: String, level: LogLevelFilter): List<LogEntry> {
        val q = query.trim()
        return entries.asReversed().filter { entry ->
            level.matches(entry.level) && (
                q.isEmpty() || listOf(entry.tag, entry.message, entry.details).any { it.contains(q, ignoreCase = true) }
                )
        }
    }

    /** [entries] (newest first, as [filter] gives them) back as log text, oldest first. */
    fun text(entries: List<LogEntry>): String = entries.asReversed().joinToString("\n") { entry ->
        buildString {
            if (entry.time.isNotEmpty()) append(entry.time).append(' ').append(entry.level).append('/').append(entry.tag).append(": ")
            append(entry.message)
            if (entry.details.isNotEmpty()) append('\n').append(entry.details)
        }
    }
}
