package com.vynify.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.vynify.app.ui.theme.VynifyTheme

/**
 * One search result: artwork, title, "Kind • Artist", duration and an optional [trailing]
 * action (add to / remove from a playlist). Title turns accent when playing.
 */
@Composable
fun TrackRow(
    title: String,
    subtitle: String,
    durationSec: Long,
    artworkUrl: String?,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = VynifyTheme.colors
    val spacing = VynifyTheme.spacing
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = spacing.screen, end = if (trailing != null) spacing.xs else spacing.screen, top = spacing.sm, bottom = spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.md),
    ) {
        Artwork(artworkUrl, VynifyTheme.sizes.rowArtwork)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
            Text(
                title,
                style = VynifyTheme.type.body,
                color = if (isCurrent) colors.accent else colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = VynifyTheme.type.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (durationSec > 0) {
            Text(formatDuration(durationSec), style = VynifyTheme.type.caption, color = colors.textTertiary)
        }
        trailing?.invoke()
    }
}
