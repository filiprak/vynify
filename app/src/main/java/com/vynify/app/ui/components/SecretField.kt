package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.vynify.app.ui.theme.VynifyTheme

/** Light rounded input for a token or password: hidden by default, with a show/hide toggle. */
@Composable
fun SecretField(
    state: TextFieldState,
    placeholder: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    var revealed by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier
            .fillMaxWidth()
            .height(VynifyTheme.sizes.searchFieldHeight)
            .clip(VynifyTheme.shapes.input)
            .background(colors.inputBackground)
            .padding(start = VynifyTheme.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.sm),
    ) {
        Box(Modifier.weight(1f)) {
            if (state.text.isEmpty()) {
                Text(placeholder, style = VynifyTheme.type.body, color = colors.onInputHint, maxLines = 1)
            }
            BasicSecureTextField(
                state = state,
                textObfuscationMode = if (revealed) TextObfuscationMode.Visible else TextObfuscationMode.RevealLastTyped,
                textStyle = VynifyTheme.type.body.copy(color = colors.onInput),
                cursorBrush = SolidColor(colors.accentPressed),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                onKeyboardAction = { onDone() },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        IconButton(onClick = { revealed = !revealed }) {
            Icon(
                if (revealed) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                contentDescription = if (revealed) "Hide" else "Show",
                tint = colors.onInput,
            )
        }
    }
}
