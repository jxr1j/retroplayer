package io.github.jxr1j.retroplayer.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** Vorläufige Farben. Das eigentliche Retro-Design folgt in Etappe 5. */
private val colors = darkColorScheme(
    primary = Color(0xFF39FF6A),
    onPrimary = Color(0xFF06210E),
    background = Color(0xFF24272B),
    onBackground = Color(0xFFE2E5E8),
    surface = Color(0xFF2E3237),
    onSurface = Color(0xFFE2E5E8),
    surfaceVariant = Color(0xFF3A3F45),
    onSurfaceVariant = Color(0xFFB4BAC1),
    error = Color(0xFFFF8A7A),
)

@Composable
fun BlechklangTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, content = content)
