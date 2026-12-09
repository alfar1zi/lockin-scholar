package com.lockin.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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

/**
 * Light-only Warm Sage & Linen palette tuned for calm iOS editorial minimalism:
 * - Warm Alabaster canvas (#F4F5F0) for low-glare reading
 * - Pure Soft Linen cards (#FAFBF8) with whisper-thin hairline (#E3E6DD)
 * - Deep Calm Sage (#4A6B5D) as the single locked accent color
 * - Calm Slate Blue (#4E6E80) and Warm Clay (#7D6652) strictly for Pomodoro rest transitions
 */
object LockInColors {
    val Bg = Color(0xFFF4F5F0)            // Warm Alabaster canvas
    val Surface = Color(0xFFFAFBF8)       // Soft Linen elevated card
    val SurfacePure = Color(0xFFFFFFFF)   // Pure paper highlight for active segments & sheets
    val SurfaceBand = Color(0xFFF0F2EC)
    val SurfaceAlt = Color(0xFFEAECE4)    // Warm Stone track, inputs, neutral secondary buttons
    val SurfaceGlass = Color(0xF7FAFBF8)
    val Hairline = Color(0xFFE2E5DC)      // Whisper-quiet 0.8dp divider / border
    val Border = Hairline
    val BronzeContainer = Color(0xFFE1EAE5)

    val Accent = Color(0xFF4A6B5D)        // Deep Calm Sage
    val AccentPressed = Color(0xFF3B574B)
    val OnAccent = Color(0xFFFAFBF8)
    val AccentHi = Color(0xFF2F473D)      // Selected chip text & active tint
    val AccentLo = Color(0xFF3B574B)
    val AccentBg = Color(0xFFE3ECE7)      // Soft Sage wash

    val Ink = Color(0xFF1F2620)           // Deep Forest Charcoal (~14:1 contrast)
    val Muted = Color(0xFF5D695F)         // Muted Moss secondary copy
    val Subtle = Color(0xFF8C978E)        // Quiet hints, chevrons, timestamps

    val ShortBreak = Color(0xFF4E6E80)    // Muted Slate Blue
    val ShortBreakBg = Color(0xFFE4EEF2)
    val LongBreak = Color(0xFF7D6652)     // Warm Clay
    val LongBreakBg = Color(0xFFEEE8E2)

    val Good = Color(0xFF4A6B5D)
    val GoodBg = Color(0xFFE3ECE7)
    val Amber = Color(0xFF7D6652)
    val AmberBg = Color(0xFFEEE8E2)
    val Urgent = Color(0xFFA8544E)        // Dusty Terracotta
    val UrgentBg = Color(0xFFF4E8E7)

    val CanvasPaper = Color(0xFFFAFBF8)
    val CanvasDot = Color(0xFFDCE0D5)
}

private val LightScheme = lightColorScheme(
    primary = LockInColors.Accent,
    onPrimary = LockInColors.OnAccent,
    primaryContainer = LockInColors.AccentBg,
    onPrimaryContainer = LockInColors.AccentHi,
    secondary = LockInColors.ShortBreak,
    onSecondary = LockInColors.OnAccent,
    secondaryContainer = LockInColors.ShortBreakBg,
    onSecondaryContainer = LockInColors.Ink,
    tertiary = LockInColors.LongBreak,
    onTertiary = LockInColors.OnAccent,
    tertiaryContainer = LockInColors.LongBreakBg,
    onTertiaryContainer = LockInColors.Ink,
    background = LockInColors.Bg,
    onBackground = LockInColors.Ink,
    surface = LockInColors.Surface,
    onSurface = LockInColors.Ink,
    surfaceVariant = LockInColors.SurfaceAlt,
    onSurfaceVariant = LockInColors.Muted,
    surfaceTint = LockInColors.Accent,
    inverseSurface = LockInColors.Ink,
    inverseOnSurface = LockInColors.SurfacePure,
    inversePrimary = Color(0xFF7BA190),
    outline = LockInColors.Hairline,
    outlineVariant = LockInColors.Hairline,
    surfaceContainerLowest = LockInColors.SurfacePure,
    surfaceContainerLow = LockInColors.Surface,
    surfaceContainer = LockInColors.SurfaceBand,
    surfaceContainerHigh = LockInColors.SurfaceAlt,
    surfaceContainerHighest = LockInColors.SurfaceAlt,
    error = LockInColors.Urgent,
    onError = LockInColors.OnAccent,
    errorContainer = LockInColors.UrgentBg,
    onErrorContainer = LockInColors.Urgent
)

private val LockInTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 44.sp,
        lineHeight = 48.sp,
        letterSpacing = (-1.4).sp,
        fontFeatureSettings = "tnum"
    ),
    displaySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.8).sp,
        fontFeatureSettings = "tnum"
    ),
    headlineLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.75).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = (-0.4).sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        letterSpacing = (-0.25).sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontFeatureSettings = "tnum"
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum"
    )
)

@Composable
fun LockInTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightScheme,
        typography = LockInTypography,
        content = content
    )
}
