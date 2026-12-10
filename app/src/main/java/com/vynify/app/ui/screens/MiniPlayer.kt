package com.vynify.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.vynify.app.ui.components.Artwork
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.state.PlayerUiState
import com.vynify.app.ui.theme.VynifyTheme

/** Floating bar above the bottom edge: artwork, title/artist, play/pause, thin progress line. */
@Composable
fun MiniPlayer(state: PlayerUiState, onExpand: () -> Unit, onPlayPause: () -> Unit, modifier: Modifier = Modifier) {
    val track = state.track ?: return
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val sizes = VynifyTheme.sizes

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = spacing.sm)
            .clip(VynifyTheme.shapes.card)
            .background(colors.surfaceHigh)
            .clickable(onClick = onExpand),
    ) {
        Row(
            Modifier.fillMaxWidth().height(sizes.miniPlayerHeight).padding(start = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Artwork(track.thumbnailUrl, sizes.miniPlayerArtwork)
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = VynifyTheme.type.label,
                    color = colors.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.basicMarquee(),
                )
                Text(
                    state.error ?: track.artist,
                    style = VynifyTheme.type.caption,
                    color = if (state.error != null) colors.error else colors.textSecondary,
                    maxLines = 1,
                )
            }
            if (state.loading) {
                Box(Modifier.size(sizes.touchTarget), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = colors.textPrimary, strokeWidth = 2.dp, modifier = Modifier.size(sizes.iconSmall))
                }
            } else {
                IconAction(
                    if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                    onClick = onPlayPause,
                    size = sizes.iconLarge,
                )
            }
        }
        val progress = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
        Box(
            Modifier.fillMaxWidth().padding(horizontal = spacing.sm).height(sizes.progressThin)
                .clip(VynifyTheme.shapes.pill).background(colors.outline),
        ) {
            Box(Modifier.fillMaxWidth(progress).height(sizes.progressThin).background(colors.textPrimary))
        }
    }
}
