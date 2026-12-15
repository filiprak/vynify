package com.vynify.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import com.vynify.app.diag.LogLevelFilter
import com.vynify.app.ui.components.Chip
import com.vynify.app.ui.components.EmptyState
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.components.LogEntryRow
import com.vynify.app.ui.components.TextInput
import com.vynify.app.ui.components.TopBar
import com.vynify.app.ui.state.LogsUiState
import com.vynify.app.ui.theme.VynifyTheme

/** The diagnostic log, newest entry first, filtered by text and level. */
@Composable
fun LogsScreen(
    state: LogsUiState,
    query: TextFieldState,
    onLevelChange: (LogLevelFilter) -> Unit,
    onRefresh: () -> Unit,
    onCopy: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val keyboard = LocalSoftwareKeyboardController.current

    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .swallowTouches()
            .systemBarsPadding(),
    ) {
        TopBar("Diagnostic log", onBack) {
            IconAction(Icons.Rounded.ContentCopy, "Copy shown entries", onCopy, enabled = state.entries.isNotEmpty())
            IconAction(Icons.Rounded.Refresh, "Reload", onRefresh)
        }
        Column(
            Modifier.padding(horizontal = spacing.screen, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            TextInput(query, placeholder = "Filter by text", imeAction = ImeAction.Done, onDone = { keyboard?.hide() })
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                LogLevelFilter.entries.forEach { level ->
                    Chip(level.label, selected = level == state.level, onClick = { onLevelChange(level) })
                }
            }
            if (!state.loading && state.total > 0) {
                Text(
                    state.copied?.let { "Copied $it ${if (it == 1) "entry" else "entries"} to the clipboard" }
                        ?: "${state.entries.size} of ${state.total} entries, newest first",
                    style = VynifyTheme.type.caption,
                    color = colors.textSecondary,
                )
            }
        }
        when {
            state.loading -> Box(Modifier.fillMaxWidth().padding(spacing.xxl), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = colors.textSecondary, strokeWidth = VynifyTheme.sizes.progressStroke)
            }
            state.total == 0 -> EmptyState("The log is empty", "Playback errors, retries and skips show up here.")
            state.entries.isEmpty() -> EmptyState("No matching entries", "Try other words or another level.")
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(state.entries) { entry -> LogEntryRow(entry) }
            }
        }
    }
}
