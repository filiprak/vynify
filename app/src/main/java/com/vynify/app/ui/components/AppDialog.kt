package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.window.Dialog
import com.vynify.app.ui.theme.VynifyTheme

/** Centered dialog card: a title, [content] and right-aligned [buttons] (usually [PillButton]s). */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    buttons: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(VynifyTheme.shapes.card)
                .background(VynifyTheme.colors.surfaceHigh)
                .padding(vertical = VynifyTheme.spacing.lg),
            verticalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.md),
        ) {
            Text(
                title,
                style = VynifyTheme.type.title,
                color = VynifyTheme.colors.textPrimary,
                modifier = Modifier.padding(horizontal = VynifyTheme.spacing.lg),
            )
            content()
            Row(
                Modifier.fillMaxWidth().padding(horizontal = VynifyTheme.spacing.lg),
                horizontalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.sm, Alignment.End),
            ) { buttons() }
        }
    }
}
