package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import com.vynify.app.ui.theme.VynifyTheme

/** The light, rounded search input ("What do you want to play?"). */
@Composable
fun SearchField(
    state: TextFieldState,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "What do you want to play?",
) {
    val colors = VynifyTheme.colors
    val sizes = VynifyTheme.sizes
    Row(
        modifier
            .fillMaxWidth()
            .height(sizes.searchFieldHeight)
            .clip(VynifyTheme.shapes.input)
            .background(colors.inputBackground)
            .padding(start = VynifyTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.sm),
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.onInput, modifier = Modifier.size(sizes.icon))
        Box(Modifier.weight(1f)) {
            if (state.text.isEmpty()) {
                Text(placeholder, style = VynifyTheme.type.body, color = colors.onInputHint, maxLines = 1)
            }
            BasicTextField(
                state = state,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = VynifyTheme.type.body.copy(color = colors.onInput),
                cursorBrush = SolidColor(colors.accentPressed),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                onKeyboardAction = { onSearch() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (state.text.isNotEmpty()) {
            IconButton(onClick = { state.clearText() }) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = colors.onInput)
            }
        }
    }
}
