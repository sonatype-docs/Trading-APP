package com.btcusdt.lab.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.btcusdt.lab.R
import com.btcusdt.lab.model.CustomThemePalette
import com.btcusdt.lab.model.ThemeMode

val DisplayFont = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val MonoFont = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
    Font(R.font.jetbrains_mono, FontWeight.SemiBold),
    Font(R.font.jetbrains_mono, FontWeight.Bold)
)

@Immutable
data class LabColors(
    val isDark: Boolean,
    val chartBg: Color,
    val panelBg: Color,
    val panelElevated: Color,
    val gridLine: Color,
    val axisText: Color,
    val bullish: Color,
    val bearish: Color,
    val accentCyan: Color,
    val tokyoPurple: Color,
    val gapAmber: Color,
    val londonCyan: Color,
    val zoneBuyGreen: Color,
    val zoneSellTeal: Color,
    val warningAmber: Color,
    val subtleBorder: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color
)

val NavyLabColors = LabColors(
    isDark = true,
    chartBg = Color(0xFF040812),
    panelBg = Color(0xFF0A1020),
    panelElevated = Color(0xFF111C30),
    gridLine = Color(0x2238BDF8),
    axisText = Color(0xFF93C5FD),
    bullish = Color(0xFF10B981),
    bearish = Color(0xFFEF4444),
    accentCyan = Color(0xFF38BDF8),
    tokyoPurple = Color(0xFFC084FC),
    gapAmber = Color(0xFFFBBF24),
    londonCyan = Color(0xFF38BDF8),
    zoneBuyGreen = Color(0xFF10B981),
    zoneSellTeal = Color(0xFFEF4444),
    warningAmber = Color(0xFFFBBF24),
    subtleBorder = Color(0x3838BDF8),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF93C5FD),
    textMuted = Color(0xFF64748B)
)

val DarkLabColors = NavyLabColors

val AmoledLabColors = LabColors(
    isDark = true,
    chartBg = Color(0xFF000000),
    panelBg = Color(0xFF000000),
    panelElevated = Color(0xFF0D0D0D),
    gridLine = Color(0xFF1A1A1A),
    axisText = Color(0xFFA1A1AA),
    bullish = Color(0xFF10B981),
    bearish = Color(0xFFEF4444),
    accentCyan = Color(0xFF00F0FF),
    tokyoPurple = Color(0xFFA855F7),
    gapAmber = Color(0xFFF59E0B),
    londonCyan = Color(0xFF06B6D4),
    zoneBuyGreen = Color(0xFF10B981),
    zoneSellTeal = Color(0xFFEF4444),
    warningAmber = Color(0xFFF59E0B),
    subtleBorder = Color(0xFF262626),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFFA1A1AA),
    textMuted = Color(0xFF71717A)
)

val LightLabColors = LabColors(
    isDark = false,
    chartBg = Color(0xFFFFFFFF),
    panelBg = Color(0xFFF6F8FC),
    panelElevated = Color(0xFFFFFFFF),
    gridLine = Color(0xFFE5EAF2),
    axisText = Color(0xFF334155),
    bullish = Color(0xFF047857),
    bearish = Color(0xFFB91C1C),
    accentCyan = Color(0xFF0369A1),
    tokyoPurple = Color(0xFF5B21B6),
    gapAmber = Color(0xFFB45309),
    londonCyan = Color(0xFF0E7490),
    zoneBuyGreen = Color(0xFF065F46),
    zoneSellTeal = Color(0xFF991B1B),
    warningAmber = Color(0xFFB45309),
    subtleBorder = Color(0xFFCBD5E1),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF334155),
    textMuted = Color(0xFF475569)
)

val LocalLabColors = staticCompositionLocalOf { NavyLabColors }

private val NavyDarkScheme = darkColorScheme(
    primary = Color(0xFF38BDF8),
    onPrimary = Color(0xFF040812),
    primaryContainer = Color(0xFF111C30),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF10B981),
    onSecondary = Color(0xFF040812),
    secondaryContainer = Color(0xFF111C30),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFFFBBF24),
    onTertiary = Color(0xFF040812),
    background = Color(0xFF040812),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF0A1020),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF111C30),
    onSurfaceVariant = Color(0xFF93C5FD),
    surfaceContainerLowest = Color(0xFF040812),
    surfaceContainerLow = Color(0xFF0A1020),
    surfaceContainer = Color(0xFF0A1020),
    surfaceContainerHigh = Color(0xFF111C30),
    surfaceContainerHighest = Color(0xFF1A2642),
    outline = Color(0xFF38BDF8),
    outlineVariant = Color(0x3838BDF8),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF)
)

private val PureAmoledDarkScheme = darkColorScheme(
    primary = Color(0xFF00F0FF),
    onPrimary = Color(0xFF000000),
    primaryContainer = Color(0xFF0D0D0D),
    onPrimaryContainer = Color(0xFFFFFFFF),
    secondary = Color(0xFF10B981),
    onSecondary = Color(0xFF000000),
    secondaryContainer = Color(0xFF0D0D0D),
    onSecondaryContainer = Color(0xFFFFFFFF),
    tertiary = Color(0xFFF59E0B),
    onTertiary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF000000),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF0D0D0D),
    onSurfaceVariant = Color(0xFFA1A1AA),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF000000),
    surfaceContainer = Color(0xFF000000),
    surfaceContainerHigh = Color(0xFF0D0D0D),
    surfaceContainerHighest = Color(0xFF181818),
    outline = Color(0xFF262626),
    outlineVariant = Color(0xFF1F1F1F),
    error = Color(0xFFEF4444),
    onError = Color(0xFFFFFFFF)
)

private val CrispLightScheme = lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF059669),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF065F46),
    tertiary = Color(0xFFD97706),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFFFFFF),
    onBackground = Color(0xFF0F172A),
    surface = Color(0xFFF6F8FC),
    onSurface = Color(0xFF0F172A),
    surfaceVariant = Color(0xFFEBF0F7),
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = Color(0xFFE2E8F0),
    error = Color(0xFFDC2626),
    onError = Color(0xFFFFFFFF)
)

val LabTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.Normal,
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = DisplayFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = MonoFont,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFont,
        fontWeight = FontWeight.Normal,
        fontSize = 10.sp,
        lineHeight = 13.sp
    )
)

@Composable
fun BtcLabTheme(
    themeMode: ThemeMode,
    customPalette: CustomThemePalette = CustomThemePalette(),
    content: @Composable () -> Unit
) {
    val base = when (themeMode) {
        ThemeMode.DARK_NAVY -> NavyLabColors
        ThemeMode.PURE_AMOLED -> AmoledLabColors
        ThemeMode.LIGHT -> LightLabColors
    }
    val colors = if (!customPalette.enabled) {
        base
    } else {
        val bull = Color(customPalette.bullishHex)
        val bear = Color(customPalette.bearishHex)
        val acc = Color(customPalette.accentHex)
        base.copy(
            bullish = bull,
            bearish = bear,
            accentCyan = acc,
            zoneBuyGreen = bull,
            zoneSellTeal = bear,
            gridLine = (if (base.isDark) Color.White else Color.Black).copy(alpha = customPalette.gridAlpha.coerceIn(0.03f, 0.5f))
        )
    }
    val scheme = when (themeMode) {
        ThemeMode.DARK_NAVY -> NavyDarkScheme
        ThemeMode.PURE_AMOLED -> PureAmoledDarkScheme
        ThemeMode.LIGHT -> CrispLightScheme
    }
    CompositionLocalProvider(LocalLabColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = LabTypography,
            content = content
        )
    }
}
