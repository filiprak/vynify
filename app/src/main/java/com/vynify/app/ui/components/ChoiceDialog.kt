package com.vynify.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import com.vynify.app.ui.theme.VynifyTheme

/**
 * [AppDialog] that picks one of [options], narrowed by typing into [query]. The first row is
 * [anyLabel] (`null`: no choice); the [selected] option is accent.
 */
@Composable
fun ChoiceDialog(
    title: String,
    query: TextFieldState,
    options: List<String>,
    selected: String?,
    anyLabel: String,
    onSelect: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    AppDialog(
        title,
        onDismiss,
        buttons = { PillButton("Cancel", onDismiss, primary = false) },
    ) {
        TextInput(
            state = query,
            placeholder = "Search",
            imeAction = ImeAction.Done,
            modifier = Modifier.padding(horizontal = VynifyTheme.spacing.lg),
        )
        LazyColumn(Modifier.heightIn(max = VynifyTheme.sizes.dialogList)) {
            if (query.text.isBlank()) {
                item(key = "any") { ChoiceRow(anyLabel, selected == null) { onSelect(null) } }
            }
            items(options, key = { it }) { option ->
                ChoiceRow(option, option == selected) { onSelect(option) }
            }
            if (options.isEmpty()) {
                item(key = "none") {
                    Text(
                        "No matches",
                        style = VynifyTheme.type.bodySmall,
                        color = VynifyTheme.colors.textTertiary,
                        modifier = Modifier.padding(horizontal = VynifyTheme.spacing.lg, vertical = VynifyTheme.spacing.md),
                    )
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = VynifyTheme.type.body,
        color = if (selected) VynifyTheme.colors.accent else VynifyTheme.colors.textPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = VynifyTheme.spacing.lg, vertical = VynifyTheme.spacing.md),
    )
}
