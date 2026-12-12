package com.vynify.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vynify.app.diag.LogEntry
import com.vynify.app.ui.theme.VynifyTheme

/** One diagnostic log entry: time, level and tag, the message, then its exception lines. */
@Composable
fun LogEntryRow(entry: LogEntry, modifier: Modifier = Modifier) {
    val colors = VynifyTheme.colors
    val isError = entry.level == 'E' || entry.level == 'F'
    Column(
        modifier.fillMaxWidth().padding(horizontal = VynifyTheme.spacing.screen, vertical = VynifyTheme.spacing.sm),
        verticalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.xxs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.sm)) {
            Text(entry.time, style = VynifyTheme.type.caption, color = colors.textTertiary)
            Text(
                "${levelName(entry.level)} · ${entry.tag}",
                style = VynifyTheme.type.caption,
                color = if (isError) colors.error else colors.textSecondary,
            )
        }
        Text(entry.message, style = VynifyTheme.type.bodySmall, color = colors.textPrimary)
        if (entry.details.isNotEmpty()) {
            Text(entry.details.trimIndent(), style = VynifyTheme.type.mono, color = colors.textSecondary)
        }
    }
}

private fun levelName(level: Char) = when (level) {
    'I' -> "Info"
    'W' -> "Warning"
    'E' -> "Error"
    'F' -> "Crash"
    else -> level.toString()
}
