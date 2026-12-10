package com.vynify.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.LocalIndication

private val LocalColors = staticCompositionLocalOf { VynifyColors() }
private val LocalType = staticCompositionLocalOf { VynifyType() }
private val LocalSpacing = staticCompositionLocalOf { VynifySpacing() }
private val LocalShapes = staticCompositionLocalOf { VynifyShapes() }
private val LocalSizes = staticCompositionLocalOf { VynifySizes() }

/**
 * Entry point of the Vynify design system. Wrap the app in [VynifyTheme] and read tokens through
 * the [VynifyTheme] object (`VynifyTheme.colors.accent`, `VynifyTheme.spacing.lg`, ...).
 *
 * Material 3 is configured underneath so stock components (Slider, ripple, progress) pick up
 * matching colors, but UI code should prefer Vynify tokens and `ui.components`.
 */
@Composable
fun VynifyTheme(content: @Composable () -> Unit) {
    val colors = VynifyColors()
    val scheme = darkColorScheme(
        primary = colors.accent,
        onPrimary = colors.onAccent,
        secondary = colors.retro,
        background = colors.background,
        onBackground = colors.textPrimary,
        surface = colors.surface,
        onSurface = colors.textPrimary,
        surfaceVariant = colors.surfaceHigh,
        onSurfaceVariant = colors.textSecondary,
        outline = colors.outline,
        error = colors.error,
    )
    CompositionLocalProvider(
        LocalColors provides colors,
        LocalType provides VynifyType(),
        LocalSpacing provides VynifySpacing(),
        LocalShapes provides VynifyShapes(),
        LocalSizes provides VynifySizes(),
    ) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalIndication provides ripple(color = colors.textPrimary)) {
                content()
            }
        }
    }
}

object VynifyTheme {
    val colors: VynifyColors @Composable @ReadOnlyComposable get() = LocalColors.current
    val type: VynifyType @Composable @ReadOnlyComposable get() = LocalType.current
    val spacing: VynifySpacing @Composable @ReadOnlyComposable get() = LocalSpacing.current
    val shapes: VynifyShapes @Composable @ReadOnlyComposable get() = LocalShapes.current
    val sizes: VynifySizes @Composable @ReadOnlyComposable get() = LocalSizes.current
}
