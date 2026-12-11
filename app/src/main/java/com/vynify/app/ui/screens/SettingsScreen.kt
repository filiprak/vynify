package com.vynify.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import com.vynify.app.ui.components.PillButton
import com.vynify.app.ui.components.SecretField
import com.vynify.app.ui.components.TopBar
import com.vynify.app.ui.state.SettingsUiState
import com.vynify.app.ui.state.TokenStatus
import com.vynify.app.ui.theme.VynifyTheme

private const val DISCOGS_DEVELOPERS_URL = "https://www.discogs.com/settings/developers"

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    token: TextFieldState,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    val keyboard = LocalSoftwareKeyboardController.current
    val save = {
        keyboard?.hide()
        onSave()
    }

    Column(
        modifier
            .fillMaxSize()
            .background(colors.background)
            .swallowTouches()
            .systemBarsPadding(),
    ) {
        TopBar("Settings", onBack)
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = spacing.screen, vertical = spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            Text("Discogs", style = VynifyTheme.type.title, color = colors.textPrimary)
            Text(
                buildAnnotatedString {
                    append("Advanced search uses the Discogs catalog and needs a personal access token. Sign in at ")
                    withLink(
                        LinkAnnotation.Url(
                            DISCOGS_DEVELOPERS_URL,
                            TextLinkStyles(SpanStyle(color = colors.textPrimary, textDecoration = TextDecoration.Underline)),
                        )
                    ) { append("discogs.com/settings/developers") }
                    append(", choose “Generate new token” and paste it here. It is stored only on this device.")
                },
                style = VynifyTheme.type.bodySmall,
                color = colors.textSecondary,
            )
            SecretField(token, placeholder = "Personal access token", onDone = save)
            Row(horizontalArrangement = Arrangement.spacedBy(spacing.sm)) {
                PillButton("Save", onClick = save)
                if (state.saved) PillButton("Remove", onClick = onRemove, primary = false)
            }
            val (status, isError) = when (val s = state.tokenStatus) {
                TokenStatus.None -> "Not connected." to false
                TokenStatus.Checking -> "Checking token…" to false
                is TokenStatus.Valid -> "Connected as ${s.username}." to false
                is TokenStatus.Invalid -> s.message to true
            }
            Text(status, style = VynifyTheme.type.bodySmall, color = if (isError) colors.error else colors.textSecondary)
        }
    }
}
