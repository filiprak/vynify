package com.vynify.app.ui.state

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vynify.app.diag.DiagLog
import com.vynify.app.diag.LogEntries
import com.vynify.app.diag.LogEntry
import com.vynify.app.diag.LogLevelFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LogsUiState(
    val loading: Boolean = true,
    /** Entries matching the filters, newest first. */
    val entries: List<LogEntry> = emptyList(),
    /** Entries in the whole log. */
    val total: Int = 0,
    val level: LogLevelFilter = LogLevelFilter.ALL,
)

/** The diagnostic log viewer: the log's entries, filtered by text and level. */
class LogsViewModel : ViewModel() {
    val query = TextFieldState()

    private val all = MutableStateFlow<List<LogEntry>?>(null)
    private val level = MutableStateFlow(LogLevelFilter.ALL)

    val state: StateFlow<LogsUiState> =
        combine(all, level, snapshotFlow { query.text.toString() }) { entries, level, query ->
            LogsUiState(
                loading = entries == null,
                entries = entries?.let { LogEntries.filter(it, query, level) }.orEmpty(),
                total = entries?.size ?: 0,
                level = level,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogsUiState())

    /** Reads the log again (the screen opens on the log as it was). */
    fun refresh() {
        viewModelScope.launch {
            val text = DiagLog.read()
            all.value = withContext(Dispatchers.Default) { LogEntries.parse(text) }
        }
    }

    fun onLevelChange(value: LogLevelFilter) = level.update { value }
}
