package com.example.cooktok.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val DarkColorScheme = darkColorScheme(
    primary = CookTokEmeraldLight,
    onPrimary = Color(0xFF062916),
    primaryContainer = CookTokEmeraldDark,
    onPrimaryContainer = CookTokMintContainer,
    secondary = Color(0xFF7CD4B5),
    onSecondary = Color(0xFF083225),
    secondaryContainer = Color(0xFF1B4538),
    onSecondaryContainer = CookTokSecondaryContainer,
    tertiary = Color(0xFFFFB494),
    onTertiary = Color(0xFF4D1D08),
    background = CookTokDarkBackground,
    onBackground = CookTokDarkText,
    surface = CookTokDarkSurface,
    onSurface = CookTokDarkText,
    surfaceVariant = CookTokDarkSurfaceHigh,
    onSurfaceVariant = CookTokDarkMuted,
    surfaceContainerLow = Color(0xFF191F1C),
    surfaceContainerHigh = CookTokDarkSurfaceHigh,
    outline = CookTokDarkOutline,
    outlineVariant = Color(0xFF28312C)
)

private val LightColorScheme = lightColorScheme(
    primary = CookTokEmerald,
    onPrimary = CookTokWhite,
    primaryContainer = CookTokMintContainer,
    onPrimaryContainer = CookTokOnMintContainer,
    secondary = CookTokTealSecondary,
    onSecondary = CookTokWhite,
    secondaryContainer = CookTokSecondaryContainer,
    onSecondaryContainer = CookTokOnSecondaryContainer,
    tertiary = CookTokWarmAccent,
    onTertiary = CookTokWhite,
    tertiaryContainer = CookTokWarmContainer,
    onTertiaryContainer = Color(0xFF5A2108),
    background = CookTokWhite,
    onBackground = CookTokInk,
    surface = CookTokWhite,
    onSurface = CookTokInk,
    surfaceVariant = CookTokSurfaceSoft,
    onSurfaceVariant = CookTokMuted,
    surfaceContainerLow = CookTokBackground,
    surfaceContainerHigh = CookTokSurfaceSoft,
    outline = CookTokOutline,
    outlineVariant = CookTokSurfaceHigh
)

@Composable
fun CookTokTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
