package com.vynify.app.ui.state

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vynify.app.engine.MusicEngine
import com.vynify.app.engine.Source
import com.vynify.app.engine.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val source: Source = Source.MUSIC,
    val results: List<Track> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** The query the current [results] belong to, or null before the first search. */
    val searchedQuery: String? = null,
)

class SearchViewModel : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()

    /** Text of the search field; owned here so it survives configuration changes. */
    val query = TextFieldState()

    private var searchJob: Job? = null

    init {
        // Live search as you type, debounced so we don't hit YouTube on every keystroke
        viewModelScope.launch {
            snapshotFlow { query.text.toString().trim() }
                .distinctUntilChanged()
                .drop(1)
                .collect { search(debounceMs = 450) }
        }
    }

    fun onSourceChange(source: Source) {
        if (source == _state.value.source) return
        _state.update { it.copy(source = source, results = emptyList()) }
        search(debounceMs = 0)
    }

    fun submit() = search(debounceMs = 0)

    private fun search(debounceMs: Long) {
        searchJob?.cancel()
        val text = query.text.toString().trim()
        if (text.isEmpty()) {
            _state.update { it.copy(results = emptyList(), loading = false, error = null, searchedQuery = null) }
            return
        }
        searchJob = viewModelScope.launch {
            delay(debounceMs)
            val source = _state.value.source
            _state.update { it.copy(loading = true, error = null) }
            try {
                val results = MusicEngine.search(text, source)
                _state.update { it.copy(results = results, loading = false, searchedQuery = text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, results = emptyList(), searchedQuery = text, error = e.userMessage())
                }
            }
        }
    }
}

internal fun Throwable.userMessage(): String = when (this) {
    is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException ->
        "Check your internet connection and try again."
    is org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException ->
        message?.takeIf { it.isNotBlank() } ?: "This track isn't available."
    is org.schabi.newpipe.extractor.exceptions.ReCaptchaException ->
        "YouTube is rate-limiting requests. Try again in a moment."
    else -> "Something went wrong. Try again."
}
