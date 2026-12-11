package com.vynify.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdaterTest {
    private fun release(name: String, asset: String = "vynify.apk") = """
        {"tag_name": "latest", "name": "$name",
         "assets": [
           {"name": "other.txt", "size": 1, "browser_download_url": "https://example.com/other.txt"},
           {"name": "$asset", "size": 6206461,
            "browser_download_url": "https://github.com/filiprak/vynify/releases/download/latest/$asset"}
         ]}
    """

    @Test
    fun readsVersionFromTheReleaseTitle() {
        assertEquals(
            AppUpdate("1.0.0-42", 42, "https://github.com/filiprak/vynify/releases/download/latest/vynify.apk", 6206461),
            AppUpdater.parseRelease(release("Latest build (1.0.0-42)")),
        )
    }

    @Test
    fun noUpdateWithoutAVersionOrApk() {
        assertNull(AppUpdater.parseRelease(release("Latest build")))
        assertNull(AppUpdater.parseRelease(release("Latest build (v1.2)")))
        assertNull(AppUpdater.parseRelease(release("Latest build (1.0.0-42)", asset = "vynify-1.0.0-42.apk")))
    }
}
