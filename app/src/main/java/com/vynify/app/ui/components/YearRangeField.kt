package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.maxLengthReject
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import com.vynify.app.ui.theme.VynifyTheme

/** Digits only, at most four: a year. */
private val YearTransformation = InputTransformation {
    if (!asCharSequence().all(Char::isDigit)) revertAllChanges()
}.maxLengthReject(4)

/**
 * "[From year] – [To year]  ×": two pill-shaped number fields, left-aligned and styled like the
 * genre [Chip]s (accent when holding a year), and a clear action. Empty fields mean open-ended.
 * With [single] it is one "[Year]  ×" field, held in [from].
 */
@Composable
fun YearRangeField(
    from: TextFieldState,
    to: TextFieldState,
    single: Boolean,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = VynifyTheme.spacing
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        if (single) {
            YearPill(from, "Year", ImeAction.Done)
        } else {
            YearPill(from, "From year", ImeAction.Next)
            Text("–", style = VynifyTheme.type.label, color = VynifyTheme.colors.textSecondary)
            YearPill(to, "To year", ImeAction.Done)
        }
        if (from.text.isNotEmpty() || (!single && to.text.isNotEmpty())) {
            IconAction(Icons.Rounded.Close, "Clear years", onClear, size = VynifyTheme.sizes.iconSmall)
        }
    }
}

@Composable
private fun YearPill(state: TextFieldState, placeholder: String, imeAction: ImeAction) {
    val colors = VynifyTheme.colors
    val shape = VynifyTheme.shapes.pill
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val filled = state.text.isNotEmpty()
    val textColor = if (filled) colors.onAccent else colors.textPrimary
    Box(
        Modifier
            .width(VynifyTheme.sizes.yearFieldWidth)
            .height(VynifyTheme.sizes.chipHeight)
            .clip(shape)
            .background(if (filled) colors.accent else colors.surfaceHigh)
            .border(
                VynifyTheme.sizes.divider,
                when {
                    focused -> colors.accent
                    filled -> Color.Transparent
                    else -> colors.outline
                },
                shape,
            )
            .padding(horizontal = VynifyTheme.spacing.md),
        contentAlignment = Alignment.Center,
    ) {
        if (!filled) {
            Text(placeholder, style = VynifyTheme.type.label, color = colors.textTertiary)
        }
        BasicTextField(
            state = state,
            inputTransformation = YearTransformation,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = VynifyTheme.type.label.copy(color = textColor, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(if (filled) colors.onAccent else colors.accent),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
            interactionSource = interaction,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
