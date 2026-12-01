package br.senai.tcc.telemetriafv.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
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

private val SolaxDarkColorScheme = darkColorScheme(
    primary = SolaxTealDark,
    onPrimary = Color(0xFF062923),
    primaryContainer = Color(0xFF103635),
    onPrimaryContainer = Color(0xFFD1FAE5),
    secondary = CableBlueBright,
    onSecondary = Color(0xFF082032),
    tertiary = Color(0xFFF1F5F9),
    background = DarkSolaxPalette.pageBackground,
    onBackground = DarkSolaxPalette.textPrimary,
    surface = DarkSolaxPalette.cardSurface,
    onSurface = DarkSolaxPalette.textPrimary,
    surfaceVariant = DarkSolaxPalette.cardSubtleFill,
    onSurfaceVariant = DarkSolaxPalette.textMuted,
    outline = DarkSolaxPalette.divider
)

@Composable
private fun animateToken(target: Color, label: String): Color {
    val animated by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 300),
        label = label
    )
    return animated
}

@Composable
fun TelemetriaFVTheme(
    themeMode: ThemeMode = ThemeMode.LIGHT,
    darkThemeOverride: Boolean? = null,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = darkThemeOverride ?: when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> systemDark
    }

    val target = if (isDark) DarkSolaxPalette else LightSolaxPalette
    val animatedPalette = SolaxPalette(
        isDark = isDark,
        skyGradientTop = animateToken(target.skyGradientTop, "skyTop"),
        skyGradientMid = animateToken(target.skyGradientMid, "skyMid"),
        pageBackground = animateToken(target.pageBackground, "pageBg"),
        cardSurface = animateToken(target.cardSurface, "cardSurface"),
        cardSubtleFill = animateToken(target.cardSubtleFill, "cardSubtle"),
        cardElevatedFill = animateToken(target.cardElevatedFill, "cardElevated"),
        textPrimary = animateToken(target.textPrimary, "textPrimary"),
        textSecondary = animateToken(target.textSecondary, "textSecondary"),
        textMuted = animateToken(target.textMuted, "textMuted"),
        textSubtle = animateToken(target.textSubtle, "textSubtle"),
        divider = animateToken(target.divider, "divider"),
        borderSubtle = animateToken(target.borderSubtle, "borderSubtle"),
        teal = animateToken(target.teal, "teal"),
        tealSoft = animateToken(target.tealSoft, "tealSoft"),
        tealTrack = animateToken(target.tealTrack, "tealTrack"),
        cableBlue = animateToken(target.cableBlue, "cableBlue"),
        infoSoftBg = animateToken(target.infoSoftBg, "infoSoftBg"),
        infoTint = animateToken(target.infoTint, "infoTint"),
        neutralSoftBg = animateToken(target.neutralSoftBg, "neutralSoftBg"),
        neutralIconTint = animateToken(target.neutralIconTint, "neutralIconTint"),
        socPurple = animateToken(target.socPurple, "socPurple"),
        alertWarnBg = animateToken(target.alertWarnBg, "alertWarnBg"),
        alertWarnText = animateToken(target.alertWarnText, "alertWarnText"),
        alertErrorBg = animateToken(target.alertErrorBg, "alertErrorBg"),
        alertErrorText = animateToken(target.alertErrorText, "alertErrorText"),
        offlineBadgeBg = animateToken(target.offlineBadgeBg, "offlineBadgeBg"),
        offlineBadgeText = animateToken(target.offlineBadgeText, "offlineBadgeText"),
        simBadgeBg = animateToken(target.simBadgeBg, "simBadgeBg"),
        simBadgeText = animateToken(target.simBadgeText, "simBadgeText"),
        envCo2Bg = animateToken(target.envCo2Bg, "envCo2Bg"),
        envTreesBg = animateToken(target.envTreesBg, "envTreesBg"),
        envCoalBg = animateToken(target.envCoalBg, "envCoalBg"),
        calloutGradientStart = animateToken(target.calloutGradientStart, "calloutStart"),
        calloutGradientMid = animateToken(target.calloutGradientMid, "calloutMid"),
        calloutGradientEnd = animateToken(target.calloutGradientEnd, "calloutEnd"),
        weatherPillBg = animateToken(target.weatherPillBg, "weatherPillBg"),
        weatherPillBorder = animateToken(target.weatherPillBorder, "weatherPillBorder")
    )

    CompositionLocalProvider(LocalSolaxPalette provides animatedPalette) {
        MaterialTheme(
            colorScheme = if (isDark) SolaxDarkColorScheme else SolaxLightColorScheme,
            typography = buildTypography(animatedPalette),
            content = content
        )
    }
}
