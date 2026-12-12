package com.vynify.app.diag

import com.vynify.app.engine.NoMatchException
import com.vynify.app.engine.Origin
import com.vynify.app.engine.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactorTest {

    @Test
    fun `stream urls keep only their site`() {
        val url = "https://rr3---sn-abc123.googlevideo.com/videoplayback?expire=1&ip=83.21.4.5&pot=MnQxYz&sig=AOq0QJ8w"
        assertEquals("Failed to load <url:googlevideo.com> (403)", LogRedactor.redact("Failed to load $url (403)"))
    }

    @Test
    fun `ip addresses are removed, times and versions stay`() {
        assertEquals("from <ip> and <ip>", LogRedactor.redact("from 192.168.1.20 and 2a02:a311:c13f:9e00::1"))
        assertEquals("at 12:34:56.789, v0.27.1", LogRedactor.redact("at 12:34:56.789, v0.27.1"))
    }

    @Test
    fun `secrets and e-mail addresses are removed`() {
        assertEquals("token=<redacted>&a=1", LogRedactor.redact("token=abc&a=1"))
        assertEquals("visitorData: <redacted>", LogRedactor.redact("visitorData: Cgt4aFZz"))
        assertEquals("mail <email>", LogRedactor.redact("mail someone@example.org"))
        assertEquals("got <redacted> back", LogRedactor.redact("got CgtpR3lOY2U2R0pSOCiQ8Ka7Bj back"))
    }

    @Test
    fun `class names and video ids are kept`() {
        val text = "org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException on video dQw4w9WgXcQ"
        assertEquals(text, LogRedactor.redact(text))
    }

    @Test
    fun `video id comes from any youtube url form`() {
        assertEquals("dQw4w9WgXcQ", LogRedactor.videoId("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", LogRedactor.videoId("https://music.youtube.com/watch?list=x&v=dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", LogRedactor.videoId("https://youtu.be/dQw4w9WgXcQ"))
        assertNull(LogRedactor.videoId("discogs:123:A1"))
        assertNull(LogRedactor.videoId(null))
    }

    @Test
    fun `tracks are labelled by video id, never by title`() {
        val track = Track("discogs:1:A1", "Secret Song", "Artist", 0, null, Origin.DISCOGS)
        assertEquals("unmatched Discogs track", LogRedactor.trackLabel(track))
        assertEquals(
            "video dQw4w9WgXcQ",
            LogRedactor.trackLabel(track.copy(youtubeUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ")),
        )
    }

    @Test
    fun `logged exceptions are redacted and omit track titles`() {
        val error = RuntimeException("wrapped", IllegalStateException("GET https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        val entry = DiagLog.format("12-12 10:00:00.000", 'W', "Tag", "from 10.0.0.1", error)
        assertTrue(entry.startsWith("12-12 10:00:00.000 W/Tag: from <ip>\n  java.lang.RuntimeException: wrapped"))
        assertTrue(entry.contains("caused by java.lang.IllegalStateException: GET <url:youtube.com>"))

        val track = Track("discogs:1:A1", "Secret Song", "Artist", 0, null, Origin.DISCOGS)
        assertFalse(DiagLog.describe(NoMatchException(track)).contains("Secret Song"))
    }

    @Test
    fun `trimming keeps the newest whole lines`() {
        val text = (1..10).joinToString("") { "line $it\n" }
        assertEquals(text, DiagLog.keepTail(text, text.length))
        assertEquals("line 9\nline 10\n", DiagLog.keepTail(text, 16))
    }
}
