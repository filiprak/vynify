package com.vynify.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vynify.app.R
import com.vynify.app.ui.theme.VynifyTheme

/** Centered vinyl mark with a title, message and optional action. Used for idle, empty and error states. */
@Composable
fun EmptyState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val colors = VynifyTheme.colors
    Column(
        modifier.fillMaxWidth().padding(horizontal = VynifyTheme.spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(VynifyTheme.spacing.sm),
    ) {
        Icon(
            painterResource(R.drawable.ic_vinyl_mark),
            contentDescription = null,
            tint = Color.Unspecified,
            modifier = Modifier.size(96.dp).padding(bottom = VynifyTheme.spacing.sm),
        )
        Text(title, style = VynifyTheme.type.title, color = if (isError) colors.error else colors.textPrimary, textAlign = TextAlign.Center)
        Text(message, style = VynifyTheme.type.bodySmall, color = colors.textSecondary, textAlign = TextAlign.Center)
        if (actionLabel != null) {
            PillButton(actionLabel, onAction, Modifier.padding(top = VynifyTheme.spacing.sm))
        }
    }
}
