package com.vynify.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val Base = TextStyle(fontFamily = FontFamily.SansSerif, letterSpacing = 0.sp)

/** Type scale. Read as `VynifyTheme.type.<style>`; colors come from [VynifyColors]. */
@Immutable
data class VynifyType(
    /** Screen titles ("Search"). */
    val display: TextStyle = Base.copy(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em),
    /** Now Playing track title. */
    val headline: TextStyle = Base.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 28.sp),
    /** Section headings, empty-state titles. */
    val title: TextStyle = Base.copy(fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 24.sp),
    /** List item primary line. */
    val body: TextStyle = Base.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium, lineHeight = 20.sp),
    /** Secondary lines, artist names. */
    val bodySmall: TextStyle = Base.copy(fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 18.sp),
    /** Chips, buttons. */
    val label: TextStyle = Base.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    /** Timestamps, meta. */
    val caption: TextStyle = Base.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp),
    /** Log lines, stack frames. */
    val mono: TextStyle = Base.copy(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp),
)
