package com.notesticky.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val NoteColors = listOf(
    Color(0xFFFFF9C4),
    Color(0xFFD7E8D3),
    Color(0xFFB3E5FC),
    Color(0xFFE1BEE7),
    Color(0xFFFFCCBC),
    Color(0xFFF8BBD0),
    Color(0xFFFFECB3),
    Color(0xFFD1C4E9)
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFF9A825),
    onPrimary = Color.White,
    secondary = Color(0xFF6D4C41),
    onSecondary = Color.White,
    background = Color(0xFFFAFAFA),
    onBackground = Color(0xFF212121),
    surface = Color.White,
    onSurface = Color(0xFF212121)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFCA28),
    onPrimary = Color(0xFF3E2723),
    secondary = Color(0xFF8D6E63),
    onSecondary = Color.White,
    background = Color(0xFF121212),
    onBackground = Color(0xFFE0E0E0),
    surface = Color(0xFF1E1E1E),
    onSurface = Color(0xFFE0E0E0)
)

@Composable
fun NoteStickyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        typography = androidx.compose.material3.Typography(),
        content = content
    )
}