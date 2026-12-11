package com.vibetraining.assistant.gym.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Swiss Daylight Light Palette
val ObsidianBg = Color(0xFFF4F5F7)      // Warm Alabaster Canvas
val SlateSurface = Color(0xFFFFFFFF)    // Pure White Chrome / Sheets / Nav
val SlateCard = Color(0xFFFFFFFF)       // Elevated Pure White Cards
val SlateElevated = Color(0xFFEEF1F5)   // Soft Cool Gray Pill / Input Surface
val BorderSubtle = Color(0xFFE2E8F0)    // Crisp Hairline Border

val CoralPrimary = Color(0xFFEA580C)    // Energetic Swiss Tangerine
val CoralContainer = Color(0xFFFFF1EB)  // Soft Tangerine Tint
val CyanAccent = Color(0xFF2563EB)      // Crisp Cobalt Blue (Timers & Runners)
val CyanContainer = Color(0xFFEFF6FF)   // Soft Cobalt Tint
val EmeraldSuccess = Color(0xFF059669)  // Clean Emerald
val EmeraldContainer = Color(0xFFECFDF5)
val AmberWarning = Color(0xFFD97706)    // Warm Amber
val AmberContainer = Color(0xFFFEF3C7)
val PurpleAccent = Color(0xFF7C3AED)
val PurpleContainer = Color(0xFFF3E8FF)
val RoseDanger = Color(0xFFDC2626)

val OnAccent = Color(0xFFFFFFFF)        // Pure White text/icons on primary/secondary buttons
val TextPrimary = Color(0xFF111827)     // Deep Ink Charcoal
val TextSecondary = Color(0xFF475569)   // Crisp Slate
val TextMuted = Color(0xFF64748B)       // Subtle Metadata Gray

private val SwissDaylightColorScheme = lightColorScheme(
    primary = CoralPrimary,
    onPrimary = OnAccent,
    primaryContainer = CoralContainer,
    onPrimaryContainer = Color(0xFF9A3412),
    secondary = CyanAccent,
    onSecondary = OnAccent,
    secondaryContainer = CyanContainer,
    onSecondaryContainer = Color(0xFF1E40AF),
    tertiary = EmeraldSuccess,
    onTertiary = OnAccent,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateElevated,
    onSurfaceVariant = TextSecondary,
    outline = BorderSubtle,
    error = RoseDanger,
    onError = OnAccent
)

private val SwissDaylightTypography = Typography(
    headlineLarge = TextStyle(
        fontSize = 27.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.6).sp,
        color = TextPrimary
    ),
    headlineMedium = TextStyle(
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp,
        color = TextPrimary
    ),
    titleLarge = TextStyle(
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.2).sp,
        color = TextPrimary
    ),
    titleMedium = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        color = TextPrimary
    ),
    bodyLarge = TextStyle(
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 22.sp,
        color = TextPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 19.sp,
        color = TextSecondary
    ),
    labelLarge = TextStyle(
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.2.sp
    )
)

@Composable
fun IronPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SwissDaylightColorScheme,
        typography = SwissDaylightTypography,
        content = content
    )
}
