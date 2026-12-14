package com.vibetraining.assistant.gym

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vibetraining.assistant.gym.ui.GymViewModel
import com.vibetraining.assistant.gym.ui.IronPulseApp
import com.vibetraining.assistant.gym.ui.theme.IronPulseTheme

/**
 * The VibeGym app (originally a standalone app, `com.vibegym.app`) as a section of Vibe Training.
 * Its ViewModel is scoped to the activity rather than the navigation entry, so a workout in
 * progress survives going back to Home and coming in again. Gym settings live in the app's main
 * Settings screen, which reaches the same ViewModel.
 */
@Composable
fun GymScreen(onBack: () -> Unit = {}, onOpenSettings: () -> Unit = {}, onOpenCalendar: () -> Unit = {}) {
    val activity = LocalContext.current as ComponentActivity
    val gymViewModel: GymViewModel = viewModel(viewModelStoreOwner = activity)
    IronPulseTheme {
        IronPulseApp(viewModel = gymViewModel, onBack = onBack, onOpenSettings = onOpenSettings, onOpenCalendar = onOpenCalendar)
    }
}
