package br.com.pedroflix.tv.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val PedroflixColors = darkColorScheme(
    primary = Color(0xFFE50914), secondary = Color(0xFFFFA3A8), background = Color(0xFF080808),
    surface = Color(0xFF181818), surfaceVariant = Color(0xFF2A2A2A), onPrimary = Color.White,
    onSecondary = Color(0xFF170002), onBackground = Color(0xFFF8F8FA), onSurface = Color(0xFFF8F8FA),
    onSurfaceVariant = Color(0xFFF0F0F3), outline = Color(0xFF777780),
    error = Color(0xFFFF5A64), onError = Color.White
)

@Composable fun PedroflixTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = PedroflixColors, content = content)
