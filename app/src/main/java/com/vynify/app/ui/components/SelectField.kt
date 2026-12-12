package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import com.vynify.app.ui.theme.VynifyTheme

/**
 * Looks like [TextInput] but picks from a list: shows [value] (or [placeholder]) and a down
 * arrow, opens the list on tap ([onClick]); a clear action once something is picked.
 */
@Composable
fun SelectField(
    value: String?,
    placeholder: String,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    val colors = VynifyTheme.colors
    val shape = VynifyTheme.shapes.input
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.xs)) {
        if (label != null) {
            Text(label, style = VynifyTheme.type.caption, color = colors.textSecondary)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(VynifyTheme.sizes.searchFieldHeight)
                .clip(shape)
                .background(colors.surfaceHigh)
                .border(VynifyTheme.sizes.divider, colors.outline, shape)
                .clickable(role = Role.DropdownList, onClick = onClick)
                .padding(start = VynifyTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value ?: placeholder,
                style = VynifyTheme.type.body,
                color = if (value != null) colors.textPrimary else colors.textTertiary,
                maxLines = 1,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                IconAction(Icons.Rounded.Close, "Clear", onClear, size = VynifyTheme.sizes.iconSmall)
            } else {
                Icon(
                    Icons.Rounded.KeyboardArrowDown,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.padding(end = VynifyTheme.spacing.md).size(VynifyTheme.sizes.icon),
                )
            }
        }
    }
}
