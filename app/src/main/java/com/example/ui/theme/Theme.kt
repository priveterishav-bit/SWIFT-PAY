package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val SwiftPayDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFAFAFA),
    onPrimary = ObsidianInk,
    primaryContainer = Color(0xFF262626),
    onPrimaryContainer = Color(0xFFFAFAFA),
    secondary = Color(0xFFD4D4D4),
    onSecondary = ObsidianInk,
    secondaryContainer = Color(0xFF1F1F1F),
    onSecondaryContainer = Color(0xFFE5E5E5),
    tertiary = Color(0xFFA3A3A3),
    onTertiary = ObsidianInk,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF262626),
    error = ErrorCrimsonLight,
    onError = Color(0xFF450A0A)
)

private val SwiftPayLightColorScheme = lightColorScheme(
    primary = ObsidianInk,
    onPrimary = PureWhite,
    primaryContainer = SoftSurface,
    onPrimaryContainer = ObsidianInk,
    secondary = Color(0xFF262626),
    onSecondary = PureWhite,
    secondaryContainer = SoftSurface,
    onSecondaryContainer = ObsidianInk,
    tertiary = CharcoalMuted,
    onTertiary = PureWhite,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = HairlineBorder,
    error = ErrorCrimson,
    onError = PureWhite
)

val PayPulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun PayPulseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SwiftPayDarkColorScheme else SwiftPayLightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PayPulseTypography,
        shapes = PayPulseShapes,
        content = content
    )
}
