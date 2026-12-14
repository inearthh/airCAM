package com.zoncam.camera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AirCamDarkColorScheme = darkColorScheme(
    primary = AirRed,
    onPrimary = Color.White,
    primaryContainer = AirRedContainer,
    onPrimaryContainer = AirRedBright,
    secondary = AirRedBright,
    onSecondary = Color.White,
    secondaryContainer = AirSurfaceElevated,
    onSecondaryContainer = AirTextPrimary,
    tertiary = AirRedBright,
    background = AirBlack,
    onBackground = AirTextPrimary,
    surface = AirSurface,
    onSurface = AirTextPrimary,
    surfaceVariant = AirSurfaceHigh,
    onSurfaceVariant = AirTextSecondary,
    outline = AirOutline,
    error = AirRedBright,
    onError = Color.White,
)

@Composable
fun ZonCamTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = AirCamDarkColorScheme,
        typography = Typography,
        content = content,
    )
}
