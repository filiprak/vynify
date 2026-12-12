package com.vynify.app.diag

import java.net.URLDecoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IssueReportTest {
    private val device = listOf("Vynify 1.4.0", "Android 15 (API 35), Google Pixel 8")

    private fun body(url: String) = URLDecoder.decode(url.substringAfter("&body="), Charsets.UTF_8)

    @Test
    fun `a short log goes into the issue whole`() {
        val link = IssueReport.link("Problem report", device, "a\nb\n")
        assertFalse(link.truncated)
        assertTrue(link.url.startsWith("${IssueReport.NEW_ISSUE_URL}?title=Problem%20report&body="))
        val body = body(link.url)
        assertTrue(body.contains("- Android 15 (API 35), Google Pixel 8\n"))
        assertTrue(body.contains("The full log (2 lines)"))
        assertTrue(body.contains("```text\na\nb\n```"))
    }

    @Test
    fun `a long log keeps its newest lines within the url limit`() {
        val log = (1..2_000).joinToString("\n") { "12-12 10:00:00.000 W/PlaybackService: Playback error #$it" }
        val link = IssueReport.link("Problem report", device, log)
        assertTrue(link.url.length <= IssueReport.MAX_URL_LENGTH)
        assertTrue(link.truncated)
        assertEquals(2_000, link.totalLines)
        val body = body(link.url)
        assertTrue(body.contains("Playback error #2000\n```"))
        assertFalse(body.contains("Playback error #1\n"))
        assertTrue(body.contains("The newest ${link.includedLines} of 2000 lines"))
        // Most of the room is used
        assertTrue(link.url.length > IssueReport.MAX_URL_LENGTH - 200)
    }

    @Test
    fun `code fences in the log can't break the issue`() {
        val body = body(IssueReport.link("t", device, "x ``` y").url)
        assertTrue(body.contains("x ''' y"))
    }

    @Test
    fun `an empty log says so`() {
        val link = IssueReport.link("t", device, "")
        assertEquals(0, link.totalLines)
        assertTrue(body(link.url).contains("The log is empty."))
        assertFalse(body(link.url).contains("<details>"))
    }
}
