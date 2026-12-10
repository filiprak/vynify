package com.vynify.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import com.vynify.app.ui.theme.VynifyTheme

/**
 * Square cover art. Non-square thumbnails (music videos) are center-cropped, the way music apps
 * show them. Shows a note glyph while loading or when there is no image.
 */
@Composable
fun Artwork(
    url: String?,
    size: Dp?,
    modifier: Modifier = Modifier,
    shape: Shape = VynifyTheme.shapes.artworkSmall,
) {
    val sized = if (size != null) modifier.size(size) else modifier
    Box(
        sized.clip(shape).background(VynifyTheme.colors.surfaceHigh),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.MusicNote,
            contentDescription = null,
            tint = VynifyTheme.colors.textTertiary,
            modifier = Modifier.fillMaxSize().padding(VynifyTheme.spacing.md),
        )
        if (url != null) {
            AsyncImage(
                model = url,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
