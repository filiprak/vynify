package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.vynify.app.ui.theme.VynifyTheme

/** Short confirmation shown above the mini player ("Added to Road trip"). */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = VynifyTheme.type.label,
        color = VynifyTheme.colors.onPlayButton,
        maxLines = 2,
        modifier = modifier
            .clip(VynifyTheme.shapes.pill)
            .background(VynifyTheme.colors.playButton)
            .padding(horizontal = VynifyTheme.spacing.lg, vertical = VynifyTheme.spacing.sm),
    )
}
