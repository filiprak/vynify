package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vynify.app.ui.theme.VynifyTheme

/** Big round play/pause disc used on Now Playing. Shows a spinner while [loading]. */
@Composable
fun PlayButtonLarge(isPlaying: Boolean, loading: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = VynifyTheme.colors
    Box(
        modifier
            .size(VynifyTheme.sizes.playButtonLarge)
            .clip(VynifyTheme.shapes.circle)
            .background(colors.playButton)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(color = colors.onPlayButton, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
        } else {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = colors.onPlayButton,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

/** Flat icon action (mini player play/pause, skip, close, loop toggle). */
@Composable
fun IconAction(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = VynifyTheme.sizes.icon,
    enabled: Boolean = true,
    /** Toggle that is on (e.g. loop): drawn in the accent color. */
    selected: Boolean = false,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier.size(VynifyTheme.sizes.touchTarget)) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = when {
                !enabled -> VynifyTheme.colors.textTertiary
                selected -> VynifyTheme.colors.accent
                else -> VynifyTheme.colors.textPrimary
            },
            modifier = Modifier.size(size),
        )
    }
}
