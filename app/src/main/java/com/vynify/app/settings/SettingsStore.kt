package com.vynify.app.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * User settings, kept in app-private SharedPreferences. The Discogs token is entered by the user
 * at runtime and never ships with the app.
 */
object SettingsStore {
    private const val KEY_DISCOGS_TOKEN = "discogs_token"
    private const val KEY_LOOP = "loop_results"
    private const val KEY_SHUFFLE = "shuffle_results"
    private const val KEY_NORMALIZE_VOLUME = "normalize_volume"

    private lateinit var prefs: SharedPreferences

    private val _discogsToken = MutableStateFlow("")
    val discogsToken: StateFlow<String> = _discogsToken.asStateFlow()

    private val _loop = MutableStateFlow(false)
    /** Start over from the first search result after the last one has played. */
    val loop: StateFlow<Boolean> = _loop.asStateFlow()

    private val _shuffle = MutableStateFlow(false)
    /** Auto-play a random track of the current results instead of the next one. */
    val shuffle: StateFlow<Boolean> = _shuffle.asStateFlow()

    private val _normalizeVolume = MutableStateFlow(true)
    /** Play YouTube videos at about the loudness of YouTube Music songs (see `VolumeNormalizer`). */
    val normalizeVolume: StateFlow<Boolean> = _normalizeVolume.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        _discogsToken.value = prefs.getString(KEY_DISCOGS_TOKEN, "").orEmpty()
        _loop.value = prefs.getBoolean(KEY_LOOP, false)
        _shuffle.value = prefs.getBoolean(KEY_SHUFFLE, false)
        _normalizeVolume.value = prefs.getBoolean(KEY_NORMALIZE_VOLUME, true)
    }

    fun setDiscogsToken(token: String) {
        val clean = token.trim()
        prefs.edit { putString(KEY_DISCOGS_TOKEN, clean) }
        _discogsToken.value = clean
    }

    fun setLoop(loop: Boolean) {
        prefs.edit { putBoolean(KEY_LOOP, loop) }
        _loop.value = loop
    }

    fun setShuffle(shuffle: Boolean) {
        prefs.edit { putBoolean(KEY_SHUFFLE, shuffle) }
        _shuffle.value = shuffle
    }

    fun setNormalizeVolume(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_NORMALIZE_VOLUME, enabled) }
        _normalizeVolume.value = enabled
    }
}
