package com.lockin.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.lockin.app.R

val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

data class LockInPalette(
    val isDark: Boolean,
    val bg: Color,
    val surface: Color,
    val surfaceBand: Color,
    val surfaceAlt: Color,
    val surfaceGlass: Color,
    val hairline: Color,
    val bronzeContainer: Color,
    val accent: Color,
    val accentPressed: Color,
    val onAccent: Color,
    val accentHi: Color,
    val accentLo: Color,
    val accentBg: Color,
    val ink: Color,
    val muted: Color,
    val subtle: Color,
    val shortBreak: Color,
    val shortBreakBg: Color,
    val longBreak: Color,
    val longBreakBg: Color,
    val good: Color,
    val goodBg: Color,
    val amber: Color,
    val amberBg: Color,
    val urgent: Color,
    val urgentBg: Color,
    val canvasPaper: Color,
    val canvasDot: Color
)

// Warm Sage & Linen: Light Mode (Main)
val WarmSageLightPalette = LockInPalette(
    isDark = false,
    bg = Color(0xFFF4F5F0),           // Warm Alabaster
    surface = Color(0xFFFAFBF8),      // Soft Linen
    surfaceBand = Color(0xFFF0F2EC),
    surfaceAlt = Color(0xFFEAECE4),   // Warm Stone (inputs, inactive pills, track, neutral Pause/Reset)
    surfaceGlass = Color(0xF5FAFBF8),
    hairline = Color(0xFFDCE0D5),     // Calm 1px border
    bronzeContainer = Color(0xFFE1EAE5),
    accent = Color(0xFF4A6B5D),       // Deep Calm Sage (Focus Ring & Primary CTA)
    accentPressed = Color(0xFF3B574B),
    onAccent = Color(0xFFFAFBF8),     // Contrast ~5.7:1 on Deep Calm Sage
    accentHi = Color(0xFF2F473D),     // Selected chip text
    accentLo = Color(0xFF3B574B),
    accentBg = Color(0xFFE1EAE5),     // Selected chip fill
    ink = Color(0xFF232B24),          // Deep Forest Charcoal (~13.3:1 WCAG AAA)
    muted = Color(0xFF556157),        // Muted Moss (~5.9:1)
    subtle = Color(0xFF849086),       // Placeholder / completed strike
    shortBreak = Color(0xFF4E6E80),   // Muted Slate Blue
    shortBreakBg = Color(0xFFE3ECEF),
    longBreak = Color(0xFF7D6652),    // Warm Clay
    longBreakBg = Color(0xFFEDE7E1),
    good = Color(0xFF4A6B5D),
    goodBg = Color(0xFFE1EAE5),
    amber = Color(0xFF7D6652),
    amberBg = Color(0xFFEDE7E1),
    urgent = Color(0xFFA8544E),       // Dusty Terracotta
    urgentBg = Color(0xFFF3E6E5),
    canvasPaper = Color(0xFFFAFBF8),
    canvasDot = Color(0xFFDCE0D5)
)

// Deep Moss Night Study: Dark Mode (1:1 Mapping)
val WarmSageDarkPalette = LockInPalette(
    isDark = true,
    bg = Color(0xFF161A17),           // Deep Moss Black (no pure #000000 halation)
    surface = Color(0xFF1E2420),      // Card Surface
    surfaceBand = Color(0xFF1A201C),
    surfaceAlt = Color(0xFF272F2A),   // Nested Surface / Timer Track / Neutral Pause
    surfaceGlass = Color(0xF21E2420),
    hairline = Color(0xFF2D3530),     // 1px solid border
    bronzeContainer = Color(0xFF26342D),
    accent = Color(0xFF7BA190),       // Calm Night Sage
    accentPressed = Color(0xFF698E7D),
    onAccent = Color(0xFF131815),     // High-contrast button ink
    accentHi = Color(0xFFA2C4B4),
    accentLo = Color(0xFF5E8271),
    accentBg = Color(0xFF26342D),
    ink = Color(0xFFE4E8E3),          // Text Primary
    muted = Color(0xFF9AA69C),        // Text Secondary
    subtle = Color(0xFF6E7A70),
    shortBreak = Color(0xFF7A9EB3),   // Short Break Ring
    shortBreakBg = Color(0xFF212E35),
    longBreak = Color(0xFFB0947D),    // Long Break Ring
    longBreakBg = Color(0xFF302721),
    good = Color(0xFF7BA190),
    goodBg = Color(0xFF26342D),
    amber = Color(0xFFB0947D),
    amberBg = Color(0xFF302721),
    urgent = Color(0xFFCF7B75),
    urgentBg = Color(0xFF332221),
    canvasPaper = Color(0xFF1A201C),
    canvasDot = Color(0xFF2D3530)
)

object LockInColors {
    var current by mutableStateOf(WarmSageLightPalette)
        internal set

    val isDark: Boolean get() = current.isDark
    val Bg: Color get() = current.bg
    val Surface: Color get() = current.surface
    val SurfaceBand: Color get() = current.surfaceBand
    val SurfaceAlt: Color get() = current.surfaceAlt
    val SurfaceGlass: Color get() = current.surfaceGlass
    val Hairline: Color get() = current.hairline
    val Border: Color get() = current.hairline
    val BronzeContainer: Color get() = current.bronzeContainer
    val Accent: Color get() = current.accent
    val AccentPressed: Color get() = current.accentPressed
    val OnAccent: Color get() = current.onAccent
    val AccentHi: Color get() = current.accentHi
    val AccentLo: Color get() = current.accentLo
    val AccentBg: Color get() = current.accentBg
    val Ink: Color get() = current.ink
    val Muted: Color get() = current.muted
    val Subtle: Color get() = current.subtle
    val ShortBreak: Color get() = current.shortBreak
    val ShortBreakBg: Color get() = current.shortBreakBg
    val LongBreak: Color get() = current.longBreak
    val LongBreakBg: Color get() = current.longBreakBg
    val Good: Color get() = current.good
    val GoodBg: Color get() = current.goodBg
    val Amber: Color get() = current.amber
    val AmberBg: Color get() = current.amberBg
    val Urgent: Color get() = current.urgent
    val UrgentBg: Color get() = current.urgentBg
    val CanvasPaper: Color get() = current.canvasPaper
    val CanvasDot: Color get() = current.canvasDot
}

private val LightScheme = lightColorScheme(
    primary = WarmSageLightPalette.accent,
    onPrimary = WarmSageLightPalette.onAccent,
    primaryContainer = WarmSageLightPalette.accentBg,
    onPrimaryContainer = WarmSageLightPalette.accentHi,
    secondary = WarmSageLightPalette.shortBreak,
    onSecondary = WarmSageLightPalette.onAccent,
    background = WarmSageLightPalette.bg,
    onBackground = WarmSageLightPalette.ink,
    surface = WarmSageLightPalette.surface,
    onSurface = WarmSageLightPalette.ink,
    surfaceVariant = WarmSageLightPalette.surfaceAlt,
    onSurfaceVariant = WarmSageLightPalette.muted,
    outline = WarmSageLightPalette.hairline,
    error = WarmSageLightPalette.urgent
)

private val DarkScheme = darkColorScheme(
    primary = WarmSageDarkPalette.accent,
    onPrimary = WarmSageDarkPalette.onAccent,
    primaryContainer = WarmSageDarkPalette.accentBg,
    onPrimaryContainer = WarmSageDarkPalette.ink,
    secondary = WarmSageDarkPalette.shortBreak,
    onSecondary = WarmSageDarkPalette.onAccent,
    background = WarmSageDarkPalette.bg,
    onBackground = WarmSageDarkPalette.ink,
    surface = WarmSageDarkPalette.surface,
    onSurface = WarmSageDarkPalette.ink,
    surfaceVariant = WarmSageDarkPalette.surfaceAlt,
    onSurfaceVariant = WarmSageDarkPalette.muted,
    outline = WarmSageDarkPalette.hairline,
    error = WarmSageDarkPalette.urgent
)

private val LockInTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 23.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.45.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun LockInTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val target = if (darkTheme) WarmSageDarkPalette else WarmSageLightPalette
    if (LockInColors.current != target) {
        LockInColors.current = target
    }
    MaterialTheme(
        colorScheme = if (darkTheme) DarkScheme else LightScheme,
        typography = LockInTypography,
        content = content
    )
}
