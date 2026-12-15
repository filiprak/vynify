package com.vynify.app.ui.state

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.vynify.app.diag.DiagLog
import com.vynify.app.diag.LogEntries
import com.vynify.app.diag.LogEntry
import com.vynify.app.diag.LogLevelFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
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
    /** How many entries were just copied to the clipboard; null when there's nothing to confirm. */
    val copied: Int? = null,
)

/** The diagnostic log viewer: the log's entries, filtered by text and level. */
class LogsViewModel(application: Application) : AndroidViewModel(application) {
    val query = TextFieldState()

    private val all = MutableStateFlow<List<LogEntry>?>(null)
    private val level = MutableStateFlow(LogLevelFilter.ALL)
    private val copied = MutableStateFlow<Int?>(null)
    private var copiedJob: Job? = null

    val state: StateFlow<LogsUiState> =
        combine(all, level, snapshotFlow { query.text.toString() }, copied) { entries, level, query, copied ->
            LogsUiState(
                loading = entries == null,
                entries = entries?.let { LogEntries.filter(it, query, level) }.orEmpty(),
                total = entries?.size ?: 0,
                level = level,
                copied = copied,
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

    /** Copies the entries shown (filters applied) to the clipboard as log text, oldest first. */
    fun copy() {
        val entries = state.value.entries
        if (entries.isEmpty()) return
        getApplication<Application>().getSystemService(ClipboardManager::class.java)
            .setPrimaryClip(ClipData.newPlainText("Vynify log", LogEntries.text(entries)))
        copiedJob?.cancel()
        copiedJob = viewModelScope.launch {
            copied.value = entries.size
            delay(COPIED_MS)
            copied.value = null
        }
    }

    private companion object {
        const val COPIED_MS = 2_500L
    }
}
