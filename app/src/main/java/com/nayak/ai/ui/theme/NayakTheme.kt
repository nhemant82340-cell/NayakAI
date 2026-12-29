package com.nayak.ai.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NayakRed = Color(0xFFE50914)
val NayakRedGlow = Color(0xFFFF2E3B)
val NayakBlack = Color(0xFF0A0A0C)
val NayakSurfaceDark = Color(0xFF141418)
val NayakCardDark = Color(0xFF1D1D24)
val NayakWhite = Color(0xFFFFFFFF)
val NayakGray = Color(0xFF9EA0AA)

private val DarkColors = darkColorScheme(
    primary = NayakRed,
    onPrimary = NayakWhite,
    secondary = NayakRedGlow,
    background = NayakBlack,
    onBackground = NayakWhite,
    surface = NayakSurfaceDark,
    onSurface = NayakWhite,
    surfaceVariant = NayakCardDark,
    onSurfaceVariant = NayakGray
)

private val LightColors = lightColorScheme(
    primary = NayakRed,
    onPrimary = NayakWhite,
    secondary = NayakRedGlow,
    background = Color(0xFFF6F6F8),
    onBackground = NayakBlack,
    surface = NayakWhite,
    onSurface = NayakBlack,
    surfaceVariant = Color(0xFFEAEAEF),
    onSurfaceVariant = Color(0xFF4F515B)
)

@Composable
fun NayakTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
