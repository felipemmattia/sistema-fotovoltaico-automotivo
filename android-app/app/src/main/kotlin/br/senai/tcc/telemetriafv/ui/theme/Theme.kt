package br.senai.tcc.telemetriafv.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val SolaxLightColorScheme = lightColorScheme(
    primary = SolaxTeal,
    onPrimary = Color.White,
    primaryContainer = SolaxTealSoft,
    onPrimaryContainer = NavyPrimary,
    secondary = CableBlue,
    onSecondary = Color.White,
    tertiary = NavyPrimary,
    background = PageBackground,
    onBackground = NavyPrimary,
    surface = CardWhite,
    onSurface = NavyPrimary,
    surfaceVariant = CardSubtleFill,
    onSurfaceVariant = TextMuted,
    outline = DividerLight
)

@Composable
fun TelemetriaFVTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SolaxLightColorScheme,
        typography = Typography,
        content = content
    )
}
