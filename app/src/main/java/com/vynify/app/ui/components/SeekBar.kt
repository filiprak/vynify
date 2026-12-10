package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.vynify.app.ui.theme.VynifyTheme

/** Thin seek bar with a dot thumb and elapsed / total time underneath. Seeks once the drag ends. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeekBar(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier) {
    val colors = VynifyTheme.colors
    val slider = rememberSliderState()
    val playerFraction = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    // Follow playback unless the user is dragging
    SideEffect { if (!slider.isDragging) slider.value = playerFraction }

    Column(modifier.fillMaxWidth()) {
        Slider(
            state = slider,
            onValueChange = { slider.value = it },
            onValueChangeFinished = { onSeek((slider.value * durationMs).toLong()) },
            enabled = durationMs > 0,
            thumb = {
                Box(Modifier.size(12.dp).clip(VynifyTheme.shapes.circle).background(colors.textPrimary))
            },
            track = { state ->
                Box(
                    Modifier.fillMaxWidth().height(4.dp)
                        .clip(VynifyTheme.shapes.pill).background(colors.outline),
                ) {
                    Box(
                        Modifier.fillMaxHeight().fillMaxWidth(state.coercedValueAsFraction)
                            .background(if (state.isDragging) colors.accent else colors.textPrimary),
                    )
                }
            },
        )
        Row {
            val shownMs = if (slider.isDragging) (slider.value * durationMs).toLong() else positionMs
            Text(formatDuration(shownMs / 1000), style = VynifyTheme.type.caption, color = colors.textSecondary)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(durationMs / 1000), style = VynifyTheme.type.caption, color = colors.textSecondary)
        }
    }
}
