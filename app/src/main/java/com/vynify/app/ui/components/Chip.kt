package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import com.vynify.app.ui.theme.VynifyTheme

/** Pill filter chip with an optional leading [icon]. Selected = accent fill; unselected = outlined. */
@Composable
fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = VynifyTheme.colors
    val shape = VynifyTheme.shapes.pill
    val content = if (selected) colors.onAccent else colors.textPrimary
    Row(
        modifier
            .height(VynifyTheme.sizes.chipHeight)
            .clip(shape)
            .then(
                if (selected) Modifier.background(colors.accent)
                else Modifier.background(colors.surfaceHigh).border(VynifyTheme.sizes.divider, colors.outline, shape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = VynifyTheme.spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.xs),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(VynifyTheme.sizes.iconSmall))
        }
        Text(label, style = VynifyTheme.type.label, color = content)
    }
}
