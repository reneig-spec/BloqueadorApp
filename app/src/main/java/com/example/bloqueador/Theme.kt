package com.example.bloqueador

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF4F46E5), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE4E2FF), onPrimaryContainer = Color(0xFF1B1470),
    secondary = Color(0xFF5B6178),
    tertiaryContainer = Color(0xFFFFE7BD), onTertiaryContainer = Color(0xFF3D2800),
    background = Color(0xFFF4F5FA), onBackground = Color(0xFF1A1C22),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF1A1C22),
    surfaceVariant = Color(0xFFE6E8F2), onSurfaceVariant = Color(0xFF4A4E5C),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    outline = Color(0xFF8A8E9E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFB6B9FF), onPrimary = Color(0xFF1F1A8C),
    primaryContainer = Color(0xFF33349E), onPrimaryContainer = Color(0xFFE4E2FF),
    secondary = Color(0xFFC3C7D4),
    tertiaryContainer = Color(0xFF4B3800), onTertiaryContainer = Color(0xFFFFE7BD),
    background = Color(0xFF0F1115), onBackground = Color(0xFFE4E6EE),
    surface = Color(0xFF1A1D25), onSurface = Color(0xFFE4E6EE),
    surfaceVariant = Color(0xFF2A2E39), onSurfaceVariant = Color(0xFFC3C7D4),
    errorContainer = Color(0xFF5C1A15), onErrorContainer = Color(0xFFFFDAD6),
    outline = Color(0xFF8A8E9E)
)

@Composable
fun BloqueadorTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content
    )
}
