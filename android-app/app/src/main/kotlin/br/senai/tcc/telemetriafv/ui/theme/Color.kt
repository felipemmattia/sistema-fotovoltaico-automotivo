package br.senai.tcc.telemetriafv.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val storageKey: String, val labelPt: String) {
    LIGHT("light", "Claro"),
    DARK("dark", "Escuro"),
    SYSTEM("system", "Sistema");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: LIGHT
    }
}

// Paleta oficial base (Light Mode — SolaX Cloud Clean Ice/Teal)
val SkyGradientTop = Color(0xFFDCEAF8)
val SkyGradientMid = Color(0xFFECF4FC)
val PageBackground = Color(0xFFF4F7FB)
val CardWhite = Color(0xFFFFFFFF)
val CardSubtleFill = Color(0xFFF1F5F9)

val NavyPrimary = Color(0xFF101D30)
val NavySecondary = Color(0xFF22324A)
val TextMuted = Color(0xFF7D8B9E)
val TextSubtle = Color(0xFFA0AEC0)
val DividerLight = Color(0xFFE6EDF5)

val SolaxTeal = Color(0xFF15B89A)
val SolaxTealDark = Color(0xFF22D3B0)
val SolaxTealSoft = Color(0xFFE4F8F3)
val SolaxTealTrack = Color(0xFFE5EEF4)

val CableBlue = Color(0xFF3E7FA5)
val CableBlueBright = Color(0xFF5CA8D6)
val CableGlowCyan = Color(0xFF2CE6C8)
val SolarLimeLine = Color(0xFFA6E22E)
val SolarAmberLine = Color(0xFFF5A623)
val SocPurpleLine = Color(0xFF6B66E8)
val SocPurpleLineDark = Color(0xFF918CF8)

val AlertWarnBg = Color(0xFFFFF6E5)
val AlertWarnText = Color(0xFFD97706)
val AlertErrorBg = Color(0xFFFEECEC)
val AlertErrorText = Color(0xFFDC2626)
val OfflineBadgeBg = Color(0xFFEDF2F7)
val OfflineBadgeText = Color(0xFF64748B)

// Fundos pastel do card "Benefícios ambientais" (Light)
val EnvCo2Bg = Color(0xFFFDF5EC)
val EnvTreesBg = Color(0xFFEEFBF3)
val EnvCoalBg = Color(0xFFF0F6FD)

@Immutable
data class SolaxPalette(
    val isDark: Boolean,
    val skyGradientTop: Color,
    val skyGradientMid: Color,
    val pageBackground: Color,
    val cardSurface: Color,
    val cardSubtleFill: Color,
    val cardElevatedFill: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val textSubtle: Color,
    val divider: Color,
    val borderSubtle: Color,
    val teal: Color,
    val tealSoft: Color,
    val tealTrack: Color,
    val cableBlue: Color,
    val infoSoftBg: Color,
    val infoTint: Color,
    val neutralSoftBg: Color,
    val neutralIconTint: Color,
    val socPurple: Color,
    val alertWarnBg: Color,
    val alertWarnText: Color,
    val alertErrorBg: Color,
    val alertErrorText: Color,
    val offlineBadgeBg: Color,
    val offlineBadgeText: Color,
    val simBadgeBg: Color,
    val simBadgeText: Color,
    val envCo2Bg: Color,
    val envTreesBg: Color,
    val envCoalBg: Color,
    val calloutGradientStart: Color,
    val calloutGradientMid: Color,
    val calloutGradientEnd: Color,
    val weatherPillBg: Color,
    val weatherPillBorder: Color
)

val LightSolaxPalette = SolaxPalette(
    isDark = false,
    skyGradientTop = SkyGradientTop,
    skyGradientMid = SkyGradientMid,
    pageBackground = PageBackground,
    cardSurface = CardWhite,
    cardSubtleFill = CardSubtleFill,
    cardElevatedFill = Color(0xFFF1F6FB),
    textPrimary = NavyPrimary,
    textSecondary = NavySecondary,
    textMuted = TextMuted,
    textSubtle = TextSubtle,
    divider = DividerLight,
    borderSubtle = Color(0xFFCBD5E1),
    teal = SolaxTeal,
    tealSoft = SolaxTealSoft,
    tealTrack = SolaxTealTrack,
    cableBlue = CableBlue,
    infoSoftBg = Color(0xFFE6F2FE),
    infoTint = Color(0xFF2B7DE9),
    neutralSoftBg = Color(0xFFEDF2F7),
    neutralIconTint = Color(0xFF4A5568),
    socPurple = SocPurpleLine,
    alertWarnBg = AlertWarnBg,
    alertWarnText = AlertWarnText,
    alertErrorBg = AlertErrorBg,
    alertErrorText = AlertErrorText,
    offlineBadgeBg = OfflineBadgeBg,
    offlineBadgeText = OfflineBadgeText,
    simBadgeBg = Color(0xFFE0F2FE),
    simBadgeText = Color(0xFF0369A1),
    envCo2Bg = EnvCo2Bg,
    envTreesBg = EnvTreesBg,
    envCoalBg = EnvCoalBg,
    calloutGradientStart = Color(0xF2FFFFFF),
    calloutGradientMid = Color(0xD8FFFFFF),
    calloutGradientEnd = Color(0x38FFFFFF),
    weatherPillBg = Color(0xE8FFFFFF),
    weatherPillBorder = Color(0x99CBD5E1)
)

val DarkSolaxPalette = SolaxPalette(
    isDark = true,
    skyGradientTop = Color(0xFF0C1829),
    skyGradientMid = Color(0xFF102036),
    pageBackground = Color(0xFF0A111C),
    cardSurface = Color(0xFF131E2F),
    cardSubtleFill = Color(0xFF1B293E),
    cardElevatedFill = Color(0xFF18263A),
    textPrimary = Color(0xFFF1F5F9),
    textSecondary = Color(0xFFCBD5E1),
    textMuted = Color(0xFF94A3B8),
    textSubtle = Color(0xFF64748B),
    divider = Color(0xFF22324A),
    borderSubtle = Color(0xFF2E4361),
    teal = SolaxTealDark,
    tealSoft = Color(0xFF103635),
    tealTrack = Color(0xFF1F3147),
    cableBlue = CableBlueBright,
    infoSoftBg = Color(0xFF132C47),
    infoTint = Color(0xFF60A5FA),
    neutralSoftBg = Color(0xFF1C2A3E),
    neutralIconTint = Color(0xFF94A3B8),
    socPurple = SocPurpleLineDark,
    alertWarnBg = Color(0xFF382710),
    alertWarnText = Color(0xFFFBBF24),
    alertErrorBg = Color(0xFF3D1920),
    alertErrorText = Color(0xFFF87171),
    offlineBadgeBg = Color(0xFF1E293B),
    offlineBadgeText = Color(0xFF94A3B8),
    simBadgeBg = Color(0xFF12324D),
    simBadgeText = Color(0xFF38BDF8),
    envCo2Bg = Color(0xFF261F19),
    envTreesBg = Color(0xFF122923),
    envCoalBg = Color(0xFF142438),
    calloutGradientStart = Color(0xEB152338),
    calloutGradientMid = Color(0xCC152338),
    calloutGradientEnd = Color(0x36152338),
    weatherPillBg = Color(0xE6152338),
    weatherPillBorder = Color(0x88334A6B)
)

val LocalSolaxPalette = staticCompositionLocalOf { LightSolaxPalette }
