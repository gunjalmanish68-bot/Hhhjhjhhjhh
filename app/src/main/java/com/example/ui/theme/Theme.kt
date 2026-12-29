package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val ColorTokenHighest = androidx.compose.ui.graphics.Color(0xFF22304D)

private val VoxaDarkColorScheme = darkColorScheme(
    primary = ElectricCyan,
    onPrimary = DarkOnAccent,
    primaryContainer = ObsidianSurfaceHigh,
    onPrimaryContainer = ElectricCyan,
    secondary = ElectricIndigo,
    onSecondary = TextPrimary,
    secondaryContainer = DeepIndigo.copy(alpha = 0.25f),
    onSecondaryContainer = ElectricIndigo,
    tertiary = EmeraldLive,
    onTertiary = DarkOnAccent,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ColorTokenHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSoft,
    error = CallRed,
    onError = TextPrimary,
)

val VoxaShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun VoxaTheme(
    content: @Composable () -> Unit,
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
            }
        }
    }

    MaterialTheme(
        colorScheme = VoxaDarkColorScheme,
        typography = VoxaTypography,
        shapes = VoxaShapes,
        content = content,
    )
}
