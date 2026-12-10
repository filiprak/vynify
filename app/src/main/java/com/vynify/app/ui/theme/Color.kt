package com.vynify.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Raw palette. Never use these directly in UI code: go through [VynifyColors] roles. */
internal object Palette {
    val Black = Color(0xFF000000)
    val Ink = Color(0xFF121212)        // app background
    val Graphite = Color(0xFF181818)   // raised surfaces (mini player, sheets)
    val Smoke = Color(0xFF282828)      // pressed / input / placeholder
    val Ash = Color(0xFF3E3E3E)        // dividers, inactive tracks
    val Silver = Color(0xFFB3B3B3)     // secondary text
    val Fog = Color(0xFF7A7A7A)        // tertiary text / disabled
    val White = Color(0xFFFFFFFF)

    val Amber = Color(0xFFF2A541)      // brand accent: vinyl label amber
    val AmberDeep = Color(0xFFC97B1E)  // accent pressed / gradient end
    val Rust = Color(0xFFD9553B)       // retro secondary (label ring)
    val Cream = Color(0xFFF6E7C8)      // retro highlight
    val Error = Color(0xFFF15E6C)
}

/** Semantic color roles. Read them in UI code as `VynifyTheme.colors.<role>`. */
@Immutable
data class VynifyColors(
    val background: Color = Palette.Ink,
    val surface: Color = Palette.Graphite,
    val surfaceHigh: Color = Palette.Smoke,
    val outline: Color = Palette.Ash,
    val textPrimary: Color = Palette.White,
    val textSecondary: Color = Palette.Silver,
    val textTertiary: Color = Palette.Fog,
    val accent: Color = Palette.Amber,
    val accentPressed: Color = Palette.AmberDeep,
    val onAccent: Color = Palette.Black,
    val retro: Color = Palette.Rust,
    val highlight: Color = Palette.Cream,
    val error: Color = Palette.Error,
    /** Primary round play button: light disc, dark glyph. */
    val playButton: Color = Palette.White,
    val onPlayButton: Color = Palette.Black,
    /** Search field is the one light surface on the dark UI. */
    val inputBackground: Color = Palette.White,
    val onInput: Color = Palette.Black,
    val onInputHint: Color = Color(0xFF535353),
    /** Top tint of the Now Playing gradient. */
    val nowPlayingTint: Color = Color(0xFF5A3A17),
)
