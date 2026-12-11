package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
 * "Years  [From] – [To]  ×": two number fields typed on the keyboard, and a clear action that
 * resets to any year. Empty fields mean open-ended.
 */
@Composable
fun YearRangeField(
    from: TextFieldState,
    to: TextFieldState,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val empty = from.text.isEmpty() && to.text.isEmpty()
    Row(
        modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
    ) {
        Text("Years", style = VynifyTheme.type.label, color = colors.textPrimary)
        Spacer(Modifier.weight(1f))
        YearBox(from, "From", ImeAction.Next)
        Text("–", style = VynifyTheme.type.body, color = colors.textSecondary)
        YearBox(to, "To", ImeAction.Done)
        if (empty) {
            Text(
                "Any year",
                style = VynifyTheme.type.caption,
                color = colors.textTertiary,
                textAlign = TextAlign.End,
                modifier = Modifier.width(VynifyTheme.sizes.touchTarget),
            )
        } else {
            IconAction(Icons.Rounded.Close, "Clear years", onClear, size = VynifyTheme.sizes.iconSmall)
        }
    }
}

@Composable
private fun YearBox(state: TextFieldState, placeholder: String, imeAction: ImeAction) {
    val colors = VynifyTheme.colors
    Box(
        Modifier
            .width(VynifyTheme.sizes.yearFieldWidth)
            .height(VynifyTheme.sizes.smallInputHeight)
            .clip(VynifyTheme.shapes.input)
            .background(colors.surfaceHigh)
            .padding(horizontal = VynifyTheme.spacing.sm),
        contentAlignment = Alignment.Center,
    ) {
        if (state.text.isEmpty()) {
            Text(placeholder, style = VynifyTheme.type.body, color = colors.textTertiary)
        }
        BasicTextField(
            state = state,
            inputTransformation = YearTransformation,
            lineLimits = TextFieldLineLimits.SingleLine,
            textStyle = VynifyTheme.type.body.copy(color = colors.textPrimary, textAlign = TextAlign.Center),
            cursorBrush = SolidColor(colors.accentPressed),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = imeAction),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
