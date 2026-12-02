package com.example.youricreader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF23654C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD9F0E4),
    onPrimaryContainer = Color(0xFF103D2B),
    background = Color(0xFFF6F8F5),
    surface = Color(0xFFF6F8F5),
    surfaceVariant = Color(0xFFE7EDE6),
    onSurface = Color(0xFF18231D),
    onSurfaceVariant = Color(0xFF536057),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF9CD6B5),
    onPrimary = Color(0xFF003824),
    primaryContainer = Color(0xFF164F36),
    onPrimaryContainer = Color(0xFFB7F1CF),
    background = Color(0xFF111814),
    surface = Color(0xFF111814),
    surfaceVariant = Color(0xFF29372E),
    onSurface = Color(0xFFE1E9DF),
    onSurfaceVariant = Color(0xFFBBCABD),
)

@Composable
fun YourICReaderTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography,
        content = content,
    )
}
