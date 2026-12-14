package com.vibetraining.assistant.gym.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.vibetraining.assistant.ui.theme.Lake
import com.vibetraining.assistant.ui.theme.VibeTrainingTheme

// The Gym section now wears the app-wide Lakefront look. These names come from the
// original VibeGym app and are kept so its screens don't need rewriting; each one
// points at the matching Lakefront colour.
val ObsidianBg = Lake.Navy               // screen background
val SlateSurface = Lake.Surface          // bars, sheets, nav
val SlateCard = Lake.Surface             // cards
val SlateElevated = Lake.Surface2        // pills, inputs
val BorderSubtle = Lake.Border           // hairlines

val CoralPrimary = Lake.Red              // action
val CoralContainer = Color(0xFF3A1D2A)   // soft red tint on navy
val CyanAccent = Lake.Blue               // timers & runners
val CyanContainer = Color(0xFF1B3A52)
val EmeraldSuccess = Lake.Green
val EmeraldContainer = Lake.GreenDeep
val AmberWarning = Lake.Yellow
val AmberContainer = Lake.YellowDeep
val PurpleAccent = Color(0xFFC3A6FF)
val PurpleContainer = Color(0xFF2E2550)
val RoseDanger = Color(0xFFFF6B6B)

val OnAccent = Color(0xFFFFFFFF)         // text/icons on red buttons
val OnCyan = Lake.Navy                   // text/icons on flag-blue buttons
val TextPrimary = Lake.Text
val TextSecondary = Color(0xFFB7C6D6)
val TextMuted = Lake.Muted

@Composable
fun IronPulseTheme(content: @Composable () -> Unit) {
    VibeTrainingTheme(content = content)
}
