package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import com.vynify.app.ui.theme.VynifyTheme

/**
 * Dark rounded one-line input with an optional caption [label] above it (filter fields,
 * playlist names). Accent outline when focused; a clear action once something is typed.
 */
@Composable
fun TextInput(
    state: TextFieldState,
    placeholder: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    imeAction: ImeAction = ImeAction.Next,
    onDone: () -> Unit = {},
    focusRequester: FocusRequester? = null,
) {
    val colors = VynifyTheme.colors
    val shape = VynifyTheme.shapes.input
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.xs)) {
        if (label != null) {
            Text(label, style = VynifyTheme.type.caption, color = colors.textSecondary)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(VynifyTheme.sizes.searchFieldHeight)
                .clip(shape)
                .background(colors.surfaceHigh)
                .border(VynifyTheme.sizes.divider, if (focused) colors.accent else colors.outline, shape)
                .padding(start = VynifyTheme.spacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (state.text.isEmpty()) {
                    Text(placeholder, style = VynifyTheme.type.body, color = colors.textTertiary, maxLines = 1)
                }
                BasicTextField(
                    state = state,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    textStyle = VynifyTheme.type.body.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = imeAction),
                    onKeyboardAction = { performDefault ->
                        if (imeAction == ImeAction.Done) onDone() else performDefault()
                    },
                    interactionSource = interaction,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                )
            }
            if (state.text.isNotEmpty()) {
                IconAction(Icons.Rounded.Close, "Clear", { state.clearText() }, size = VynifyTheme.sizes.iconSmall)
            }
        }
    }
}
