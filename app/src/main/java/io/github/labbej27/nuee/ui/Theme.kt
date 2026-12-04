package io.github.labbej27.nuee.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

// Bleu « nuage », dans l'esprit de Nextcloud.
private val Blue = Color(0xFF0082C9)
private val BlueLight = Color(0xFF7CC4F5)

private val Light = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD3E9FF),
    onPrimaryContainer = Color(0xFF001D33),
    secondary = Color(0xFF4F6070),
    secondaryContainer = Color(0xFFD3E4F6),
    onSecondaryContainer = Color(0xFF0B1D2B),
    tertiary = Color(0xFF66587C),
    background = Color(0xFFF7F9FC),
    onBackground = Color(0xFF181C20),
    surface = Color(0xFFF7F9FC),
    onSurface = Color(0xFF181C20),
    surfaceVariant = Color(0xFFDEE3EB),
    onSurfaceVariant = Color(0xFF42474E),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF1F4F8),
    surfaceContainer = Color(0xFFEBEEF3),
    surfaceContainerHigh = Color(0xFFE5E8ED),
    surfaceContainerHighest = Color(0xFFE0E3E7),
    outline = Color(0xFF72787F),
)

private val Dark = darkColorScheme(
    primary = BlueLight,
    onPrimary = Color(0xFF003354),
    primaryContainer = Color(0xFF004A77),
    onPrimaryContainer = Color(0xFFD3E9FF),
    secondary = Color(0xFFB7C8DA),
    secondaryContainer = Color(0xFF37485A),
    onSecondaryContainer = Color(0xFFD3E4F6),
    tertiary = Color(0xFFD1BFE7),
    background = Color(0xFF0F1418),
    onBackground = Color(0xFFDFE3E8),
    surface = Color(0xFF0F1418),
    onSurface = Color(0xFFDFE3E8),
    surfaceVariant = Color(0xFF42474E),
    onSurfaceVariant = Color(0xFFC2C7CF),
    surfaceContainerLowest = Color(0xFF0A0F12),
    surfaceContainerLow = Color(0xFF171C20),
    surfaceContainer = Color(0xFF1B2024),
    surfaceContainerHigh = Color(0xFF252A2F),
    surfaceContainerHighest = Color(0xFF30353A),
    outline = Color(0xFF8C9199),
)

@Composable
fun NueeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) Dark else Light,
        shapes = Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(14.dp),
            large = RoundedCornerShape(22.dp),
        ),
        content = content,
    )
}
