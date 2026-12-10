package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.vynify.app.ui.theme.VynifyTheme

/** Pill filter chip. Selected = accent fill; unselected = outlined. */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = VynifyTheme.colors
    val shape = VynifyTheme.shapes.pill
    Box(
        modifier
            .height(VynifyTheme.sizes.chipHeight)
            .clip(shape)
            .then(
                if (selected) Modifier.background(colors.accent)
                else Modifier.background(colors.surfaceHigh).border(1.dp, colors.outline, shape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = VynifyTheme.spacing.lg),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = VynifyTheme.type.label, color = if (selected) colors.onAccent else colors.textPrimary)
    }
}
