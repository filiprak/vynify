package com.vynify.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.vynify.app.ui.theme.VynifyTheme

/**
 * A row of radio options: pick exactly one of [options]. The selected option's ring and label
 * are accent; the others are secondary text.
 */
@Composable
fun <T> RadioGroup(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = VynifyTheme.spacing
    Row(
        modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(spacing.lg),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val color = if (isSelected) VynifyTheme.colors.accent else VynifyTheme.colors.textSecondary
            Row(
                Modifier
                    .height(VynifyTheme.sizes.touchTarget)
                    .clip(VynifyTheme.shapes.pill)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option) })
                    .padding(end = spacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.sm),
            ) {
                Icon(
                    if (isSelected) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(VynifyTheme.sizes.iconSmall),
                )
                Text(
                    label(option),
                    style = VynifyTheme.type.label,
                    color = if (isSelected) VynifyTheme.colors.textPrimary else VynifyTheme.colors.textSecondary,
                )
            }
        }
    }
}
