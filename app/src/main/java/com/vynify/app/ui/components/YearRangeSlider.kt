package com.vynify.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.vynify.app.ui.theme.VynifyTheme
import kotlin.math.roundToInt

/**
 * Year range picker: label with the chosen years and a two-thumb slider. The whole range reads
 * as "Any year". [onChosen] fires when a drag ends.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YearRangeSlider(
    from: Int,
    to: Int,
    min: Int,
    max: Int,
    onChange: (from: Int, to: Int) -> Unit,
    onChosen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    val active = from != min || to != max
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Text("Years", style = VynifyTheme.type.label, color = colors.textPrimary)
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    !active -> "Any year"
                    from == to -> "$from"
                    else -> "$from – $to"
                },
                style = VynifyTheme.type.label,
                color = if (active) colors.accent else colors.textSecondary,
            )
        }
        val slider = remember(min, max) { RangeSliderState(from.toFloat(), to.toFloat(), 0, min.toFloat()..max.toFloat()) }
        RangeSlider(
            state = slider,
            onValueChange = { range ->
                slider.startValue = range.start
                slider.endValue = range.endInclusive
                onChange(range.start.roundToInt(), range.endInclusive.roundToInt())
            },
            onValueChangeFinished = onChosen,
            colors = SliderDefaults.colors(
                thumbColor = if (active) colors.accent else colors.textPrimary,
                activeTrackColor = if (active) colors.accent else colors.textPrimary,
                inactiveTrackColor = colors.outline,
            ),
        )
    }
}
