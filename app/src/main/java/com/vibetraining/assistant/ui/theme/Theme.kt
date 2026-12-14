package com.vibetraining.assistant.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.vibetraining.assistant.R

/**
 * Lakefront: the one look for the whole app (picked by Antoine, Dec 2026).
 * Built around the Chicago flag: lake navy, flag blue stripes, star red for action,
 * tall condensed Barlow headings and numbers, Inter for running text.
 */
object Lake {
    val Navy = Color(0xFF0D1B2A)        // background
    val NavyDeep = Color(0xFF0A1622)
    val Surface = Color(0xFF14263A)     // cards
    val Surface2 = Color(0xFF1C3249)    // tiles, inputs, raised bits
    val Surface3 = Color(0xFF243C56)
    val Border = Color(0xFF284360)
    val BorderStrong = Color(0xFF3A5878)
    val Text = Color(0xFFF4F8FB)
    val Muted = Color(0xFF93A8BE)
    val Faint = Color(0xFF6B8199)

    val Red = Color(0xFFE63946)         // star red: action
    val RedDeep = Color(0xFF5A1A22)
    val RedSoft = Color(0xFFFFD9DC)
    val Blue = Color(0xFF8ECDF0)        // flag blue: accent, labels
    val BlueDeep = Color(0xFF1F4A66)
    val BlueSoft = Color(0xFFD6EEFB)
    val Yellow = Color(0xFFF4D35E)
    val YellowDeep = Color(0xFF4A3F12)
    val Green = Color(0xFF5DD39E)
    val GreenDeep = Color(0xFF173F33)
    val Orange = Color(0xFFF59E5B)

    // Activity kinds, the same everywhere (calendar, legends, Home tiles).
    val Run = Red
    val Ride = Blue
    val Gym = Yellow
    val Other = Color(0xFF7D90A5)
}

private val LakeColors = darkColorScheme(
    primary = Lake.Red,
    onPrimary = Color.White,
    primaryContainer = Lake.RedDeep,
    onPrimaryContainer = Lake.RedSoft,
    inversePrimary = Color(0xFFB3202C),
    secondary = Lake.Blue,
    onSecondary = Lake.Navy,
    secondaryContainer = Lake.BlueDeep,
    onSecondaryContainer = Lake.BlueSoft,
    tertiary = Lake.Yellow,
    onTertiary = Color(0xFF2A2100),
    tertiaryContainer = Lake.YellowDeep,
    onTertiaryContainer = Color(0xFFFBEFC0),
    background = Lake.Navy,
    onBackground = Lake.Text,
    surface = Lake.Navy,
    onSurface = Lake.Text,
    surfaceVariant = Lake.Surface2,
    onSurfaceVariant = Lake.Muted,
    surfaceTint = Lake.Blue,
    surfaceBright = Lake.Surface3,
    surfaceDim = Lake.NavyDeep,
    surfaceContainerLowest = Lake.NavyDeep,
    surfaceContainerLow = Lake.Surface,
    surfaceContainer = Lake.Surface,
    surfaceContainerHigh = Lake.Surface2,
    // Cards (Card() uses this slot) sit on the navy as plain Surface, like the mockups.
    surfaceContainerHighest = Lake.Surface,
    inverseSurface = Color(0xFFE8EEF4),
    inverseOnSurface = Lake.Navy,
    outline = Lake.BorderStrong,
    outlineVariant = Lake.Border,
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF2A0006),
    errorContainer = Color(0xFF5C1418),
    onErrorContainer = Color(0xFFFFDAD6),
    scrim = Color.Black
)

/** Tall condensed face for headings and numbers. */
val Barlow = FontFamily(
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
    Font(R.font.barlow_condensed_extrabold, FontWeight.ExtraBold)
)

@OptIn(ExperimentalTextApi::class)
private fun inter(w: Int) = Font(
    R.font.inter_variable,
    FontWeight(w),
    variationSettings = FontVariation.Settings(FontVariation.weight(w))
)

/** Running text. */
val Inter = FontFamily(inter(400), inter(500), inter(600), inter(700))

private fun barlow(size: Int, weight: FontWeight = FontWeight.Bold, spacing: Double = 0.3, line: Int = (size * 1.1).toInt()) =
    TextStyle(fontFamily = Barlow, fontWeight = weight, fontSize = size.sp, letterSpacing = spacing.sp, lineHeight = line.sp)

private fun interStyle(size: Double, weight: Int, line: Double, spacing: Double = 0.0) =
    TextStyle(fontFamily = Inter, fontWeight = FontWeight(weight), fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

private val LakeType = Typography(
    displayLarge = barlow(56, FontWeight.ExtraBold, 0.0),
    displayMedium = barlow(46, FontWeight.ExtraBold, 0.2),
    displaySmall = barlow(38, FontWeight.ExtraBold, 0.3),
    headlineLarge = barlow(34, FontWeight.ExtraBold),
    headlineMedium = barlow(29),
    headlineSmall = barlow(25),
    titleLarge = barlow(25),
    titleMedium = barlow(20, FontWeight.Bold, 0.4, 24),
    titleSmall = interStyle(14.0, 600, 20.0),
    bodyLarge = interStyle(15.5, 400, 23.0),
    bodyMedium = interStyle(14.0, 400, 20.0),
    bodySmall = interStyle(12.5, 400, 17.0),
    labelLarge = interStyle(14.0, 600, 20.0, 0.1),
    labelMedium = interStyle(12.5, 600, 16.0, 0.2),
    labelSmall = interStyle(11.0, 600, 14.0, 0.4)
)

private val LakeShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun VibeTrainingTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LakeColors,
        typography = LakeType,
        shapes = LakeShapes,
        content = content
    )
}

/** Big numbers (stats, watts, km): Barlow, like a race bib or a finish clock. */
object LakeNumber {
    val Large = barlow(36, FontWeight.ExtraBold, 0.0, 38)
    val Medium = barlow(26, FontWeight.Bold, 0.0, 28)
    val Small = barlow(19, FontWeight.Bold, 0.2, 22)
}

/** Screen title for a top bar, in upper case like the rest of the Lakefront headings. */
@Composable
fun ScreenTitle(text: String, fontSize: TextUnit = 26.sp) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.titleLarge.copy(fontSize = fontSize, letterSpacing = 0.6.sp),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

/** Small section label above a group ("NEXT PLANNED SESSION"), in flag blue. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, color: Color = Lake.Blue) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        color = color,
        style = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold, fontSize = 15.sp, letterSpacing = 1.1.sp)
    )
}

/** The two flag-blue stripes of the Chicago flag, used under big titles. */
@Composable
fun FlagStripes(modifier: Modifier = Modifier, width: Dp = 120.dp) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(2) {
            Spacer(Modifier.width(width).height(5.dp).background(Lake.Blue, RoundedCornerShape(2.dp)))
        }
    }
}
