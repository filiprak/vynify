package com.vynify.app.ui.state

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vynify.app.engine.discogs.DiscogsApi
import com.vynify.app.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Result of checking the saved Discogs token. */
sealed interface TokenStatus {
    data object None : TokenStatus
    data object Checking : TokenStatus
    data class Valid(val username: String) : TokenStatus
    data class Invalid(val message: String) : TokenStatus
}

data class SettingsUiState(val tokenStatus: TokenStatus = TokenStatus.None, val saved: Boolean = false)

class SettingsViewModel : ViewModel() {
    /** The token being edited; starts with the saved one. */
    val token = TextFieldState(SettingsStore.discogsToken.value)

    private val _state = MutableStateFlow(SettingsUiState(saved = SettingsStore.discogsToken.value.isNotBlank()))
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    private var checkJob: Job? = null

    init {
        if (SettingsStore.discogsToken.value.isNotBlank()) check(SettingsStore.discogsToken.value)
    }

    /** Saves the entered token and checks it against Discogs. */
    fun save() {
        val value = token.text.toString().trim()
        SettingsStore.setDiscogsToken(value)
        _state.update { it.copy(saved = value.isNotEmpty()) }
        if (value.isEmpty()) {
            checkJob?.cancel()
            _state.update { it.copy(tokenStatus = TokenStatus.None) }
        } else {
            check(value)
        }
    }

    fun remove() {
        token.clearText()
        save()
    }

    private fun check(value: String) {
        checkJob?.cancel()
        _state.update { it.copy(tokenStatus = TokenStatus.Checking) }
        checkJob = viewModelScope.launch {
            val status = try {
                TokenStatus.Valid(DiscogsApi.identity(value))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TokenStatus.Invalid(e.userMessage())
            }
            _state.update { it.copy(tokenStatus = status) }
        }
    }
}
