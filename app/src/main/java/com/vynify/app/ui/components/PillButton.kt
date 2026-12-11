package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.vynify.app.ui.theme.VynifyTheme

/** Rounded text button. Primary = white fill (like the play button); secondary = outlined. */
@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true,
) {
    val colors = VynifyTheme.colors
    val shape = VynifyTheme.shapes.pill
    Box(
        modifier
            .defaultMinSize(minHeight = VynifyTheme.sizes.touchTarget)
            .clip(shape)
            .then(
                if (primary) Modifier.background(if (enabled) colors.playButton else colors.outline)
                else Modifier.border(VynifyTheme.sizes.progressThin, colors.outline, shape)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = VynifyTheme.spacing.xl),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = VynifyTheme.type.label,
            color = when {
                !enabled -> colors.textTertiary
                primary -> colors.onPlayButton
                else -> colors.textPrimary
            },
        )
    }
}
