package com.vynify.app.ui.screens

import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.vynify.app.ui.components.Artwork
import com.vynify.app.ui.components.IconAction
import com.vynify.app.ui.components.PlayButtonLarge
import com.vynify.app.ui.components.SeekBar
import com.vynify.app.ui.components.formatMatch
import com.vynify.app.ui.state.PlayerUiState
import com.vynify.app.ui.theme.VynifyTheme

@Composable
fun NowPlayingScreen(
    state: PlayerUiState,
    onCollapse: () -> Unit,
    onPlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onToggleLoop: () -> Unit,
    onToggleShuffle: () -> Unit,
    onAddToPlaylist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.track ?: return
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing

    // Swipe down to close: the screen follows the finger, revealing the list beneath
    var dragY by remember { mutableFloatStateOf(0f) }
    val dismissPx = with(LocalDensity.current) { VynifyTheme.sizes.dismissDrag.toPx() }
    val dragState = rememberDraggableState { delta -> dragY = (dragY + delta).coerceAtLeast(0f) }

    Column(
        modifier
            .fillMaxSize()
            .offset { IntOffset(0, dragY.roundToInt()) }
            .draggable(
                state = dragState,
                orientation = Orientation.Vertical,
                onDragStopped = { velocity ->
                    if (dragY > dismissPx || velocity > dismissPx * FLING_FACTOR) {
                        onCollapse()
                    } else {
                        animate(dragY, 0f) { value, _ -> dragY = value }
                    }
                },
            )
            .background(Brush.verticalGradient(listOf(colors.nowPlayingTint, colors.background)))
            .swallowTouches()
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
            IconAction(Icons.AutoMirrored.Rounded.PlaylistAdd, "Add to playlist", onAddToPlaylist)
            IconAction(
                Icons.Rounded.Shuffle,
                if (state.shuffle) "Shuffle results: on" else "Shuffle results: off",
                onToggleShuffle,
                selected = state.shuffle,
            )
            IconAction(
                Icons.Rounded.Repeat,
                if (state.loop) "Loop results: on" else "Loop results: off",
                onToggleLoop,
                selected = state.loop,
            )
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
            formatMatch(track.matchSource?.label, track.matchTitle, track.title)?.let { match ->
                Text(
                    match,
                    style = VynifyTheme.type.caption,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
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
            IconAction(Icons.Rounded.SkipPrevious, "Previous track", onPrevious, size = VynifyTheme.sizes.iconLarge)
            IconAction(Icons.Rounded.Replay10, "Back 10 seconds", { onSeekBy(-10_000) }, size = VynifyTheme.sizes.iconLarge)
            PlayButtonLarge(state.isPlaying, state.loading, onPlayPause)
            IconAction(Icons.Rounded.Forward10, "Forward 10 seconds", { onSeekBy(10_000) }, size = VynifyTheme.sizes.iconLarge)
            IconAction(Icons.Rounded.SkipNext, "Next track", onNext, size = VynifyTheme.sizes.iconLarge)
        }
        Spacer(Modifier.height(spacing.xxl))
    }
}

/** A downward fling faster than this many dismiss distances per second closes the screen. */
private const val FLING_FACTOR = 6
