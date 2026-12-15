package com.vynify.app.diag

import org.junit.Assert.assertEquals
import org.junit.Test

class LogEntriesTest {

    private val log = """
        12-01 10:00:00.000 I/App: Vynify 1.5.0 started
        12-01 10:00:01.250 W/Playback: Retrying dQw4w9WgXcQ at 0:42
          java.io.IOException: timeout
            at a.B.c(B.kt:1)
        12-01 10:00:02.500 E/Playback: Skipping dQw4w9WgXcQ
          caused by java.net.SocketException: reset
        12-01 10:00:03.000 F/Crash: Uncaught exception on main
    """.trimIndent()

    @Test
    fun `entries keep their indented exception lines`() {
        val entries = LogEntries.parse(log)
        assertEquals(4, entries.size)
        assertEquals(LogEntry("12-01 10:00:00.000", 'I', "App", "Vynify 1.5.0 started"), entries[0])
        assertEquals('W', entries[1].level)
        assertEquals("Playback", entries[1].tag)
        assertEquals("  java.io.IOException: timeout\n    at a.B.c(B.kt:1)", entries[1].details)
        assertEquals("  caused by java.net.SocketException: reset", entries[2].details)
        assertEquals("", entries[3].details)
    }

    @Test
    fun `a head cut off by trimming becomes its own entry`() {
        val entries = LogEntries.parse("    at x.Y.z(Y.kt:3)\n12-01 10:00:00.000 I/App: started")
        assertEquals(listOf("at x.Y.z(Y.kt:3)", "started"), entries.map { it.message })
    }

    @Test
    fun `filter is newest first, by level and text anywhere in the entry`() {
        val entries = LogEntries.parse(log)
        assertEquals(listOf('F', 'E', 'W', 'I'), LogEntries.filter(entries, "", LogLevelFilter.ALL).map { it.level })
        assertEquals(listOf('F', 'E'), LogEntries.filter(entries, "", LogLevelFilter.ERRORS).map { it.level })
        assertEquals(listOf('W'), LogEntries.filter(entries, " ioexception ", LogLevelFilter.ALL).map { it.level })
        assertEquals(listOf('E', 'W'), LogEntries.filter(entries, "playback", LogLevelFilter.ALL).map { it.level })
        assertEquals(emptyList<LogEntry>(), LogEntries.filter(entries, "timeout", LogLevelFilter.ERRORS))
    }

    @Test
    fun `empty log has no entries`() {
        assertEquals(emptyList<LogEntry>(), LogEntries.parse(""))
    }

    @Test
    fun `text turns filtered entries back into the log, oldest first`() {
        val entries = LogEntries.parse(log)
        assertEquals(log, LogEntries.text(LogEntries.filter(entries, "", LogLevelFilter.ALL)))
        assertEquals(
            "12-01 10:00:02.500 E/Playback: Skipping dQw4w9WgXcQ\n  caused by java.net.SocketException: reset\n" +
                "12-01 10:00:03.000 F/Crash: Uncaught exception on main",
            LogEntries.text(LogEntries.filter(entries, "", LogLevelFilter.ERRORS)),
        )
        assertEquals("", LogEntries.text(emptyList()))
    }
}
