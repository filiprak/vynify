package com.vynify.app.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 4dp spacing grid. Read as `VynifyTheme.spacing.<step>`. */
@Immutable
data class VynifySpacing(
    val xxs: Dp = 2.dp,
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val xxxl: Dp = 48.dp,
    /** Horizontal page margin used by every screen. */
    val screen: Dp = 16.dp,
)

/** Corner shapes. Read as `VynifyTheme.shapes.<shape>`. */
@Immutable
data class VynifyShapes(
    val artworkSmall: Shape = RoundedCornerShape(4.dp),
    val artworkLarge: Shape = RoundedCornerShape(8.dp),
    val card: Shape = RoundedCornerShape(8.dp),
    val input: Shape = RoundedCornerShape(6.dp),
    val pill: Shape = RoundedCornerShape(50),
    val circle: Shape = CircleShape,
)

/** Fixed component sizes. Read as `VynifyTheme.sizes.<size>`. */
@Immutable
data class VynifySizes(
    val rowArtwork: Dp = 52.dp,
    val miniPlayerArtwork: Dp = 40.dp,
    val miniPlayerHeight: Dp = 60.dp,
    val iconSmall: Dp = 20.dp,
    val icon: Dp = 24.dp,
    val iconLarge: Dp = 32.dp,
    val touchTarget: Dp = 48.dp,
    val playButtonLarge: Dp = 68.dp,
    val searchFieldHeight: Dp = 48.dp,
    val chipHeight: Dp = 32.dp,
    val progressThin: Dp = 2.dp,
    val progressStroke: Dp = 2.dp,
    val albumArtwork: Dp = 160.dp,
    val bottomNavHeight: Dp = 64.dp,
    val divider: Dp = 1.dp,
    val yearFieldWidth: Dp = 96.dp,
    /** Tallest the playlist list in the "Add to" dialog grows before it scrolls. */
    val dialogList: Dp = 320.dp,
    /** How far Now Playing must be dragged down before it closes. */
    val dismissDrag: Dp = 120.dp,
)
