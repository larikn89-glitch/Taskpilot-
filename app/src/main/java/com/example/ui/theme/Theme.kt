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

private val TaskPilotDarkColorScheme = darkColorScheme(
    primary = CyanPulse,
    onPrimary = ObsidianInk,
    primaryContainer = CyanContainerDark,
    onPrimaryContainer = CyanOnContainerDark,
    secondary = AmberSpark,
    onSecondary = ObsidianInk,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = AmberOnContainerDark,
    tertiary = EmeraldSuccess,
    onTertiary = ObsidianInk,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = SlateTextPrimary,
    background = ObsidianVoid,
    onBackground = SlateTextPrimary,
    surface = ObsidianNavy,
    onSurface = SlateTextPrimary,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianNavy,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianCardHigh,
    surfaceContainerHighest = ObsidianOutline,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineVariant,
    error = CoralError,
    onError = ObsidianInk,
    errorContainer = CoralContainerDark,
    onErrorContainer = SlateTextPrimary
)

val TaskPilotShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun TaskPilotTheme(
    content: @Composable () -> Unit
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
        colorScheme = TaskPilotDarkColorScheme,
        typography = TaskPilotTypography,
        shapes = TaskPilotShapes,
        content = content
    )
}
