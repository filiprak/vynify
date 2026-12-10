package com.vynify.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vynify.app.ui.components.Artwork
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.components.PlayButtonLarge
import com.vynify.app.ui.components.SeekBar
import com.vynify.app.ui.state.PlayerUiState
import com.vynify.app.ui.theme.VynifyTheme

@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    onCollapse: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.track ?: return
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing

    Column(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(colors.nowPlayingTint, colors.background)))
            // Overlays the search list: swallow touches so they don't reach the rows beneath.
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            .systemBarsPadding()
            .padding(horizontal = spacing.xl),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = spacing.sm), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.Rounded.KeyboardArrowDown, "Close player", onCollapse, size = VynifyTheme.sizes.iconLarge)
            Text(
                "Now playing",
                style = VynifyTheme.type.label,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(VynifyTheme.sizes.touchTarget))
        }

        Spacer(Modifier.weight(1f))
        Artwork(
            track.thumbnailUrl,
            size = null,
            shape = VynifyTheme.shapes.artworkLarge,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .shadow(24.dp, VynifyTheme.shapes.artworkLarge),
        )
        Spacer(Modifier.weight(1f))

        Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
            Text(track.title, style = VynifyTheme.type.headline, color = colors.textPrimary, maxLines = 1, modifier = Modifier.basicMarquee())
            Text(track.artist, style = VynifyTheme.type.body, color = colors.textSecondary, maxLines = 1)
        }
        Spacer(Modifier.height(spacing.lg))
        SeekBar(state.positionMs, state.durationMs, onSeek)

        state.error?.let {
            Text(it, style = VynifyTheme.type.caption, color = colors.error, modifier = Modifier.padding(top = spacing.sm))
        }

        Row(
            Modifier.fillMaxWidth().padding(vertical = spacing.lg),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconAction(Icons.Rounded.Replay10, "Back 10 seconds", { onSeekBy(-10_000) }, size = VynifyTheme.sizes.iconLarge)
            PlayButtonLarge(state.isPlaying, state.loading, onPlayPause)
            IconAction(Icons.Rounded.Forward10, "Forward 10 seconds", { onSeekBy(10_000) }, size = VynifyTheme.sizes.iconLarge)
        }
        Spacer(Modifier.height(spacing.xxl))
    }
}
