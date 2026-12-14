package com.vibetraining.assistant.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.vibetraining.assistant.bike.ui.BikeSection
import com.vibetraining.assistant.gym.GymScreen
import com.vibetraining.assistant.ui.screens.ActivityCalendarScreen
import com.vibetraining.assistant.ui.screens.ChicagoScreen
import com.vibetraining.assistant.ui.screens.CompareScreen
import com.vibetraining.assistant.ui.screens.HomeScreen
import com.vibetraining.assistant.ui.screens.SettingsScreen
import com.vibetraining.assistant.ui.screens.TrainingScreen

sealed class Screen(val route: String) {
    object Home : Screen("home")
    object Training : Screen("training")
    object Compare : Screen("compare")
    object Settings : Screen("settings")
    object Gym : Screen("gym")
    object Chicago : Screen("chicago")
    object Bike : Screen("bike")
    object Calendar : Screen("calendar")
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = Screen.Home.route) {
        composable(Screen.Home.route) {
            HomeScreen(
                onCalendar = { navController.navigate(Screen.Calendar.route) },
                onTraining = { navController.navigate(Screen.Training.route) },
                onCompare = { navController.navigate(Screen.Compare.route) },
                onGym = { navController.navigate(Screen.Gym.route) },
                onChicago = { navController.navigate(Screen.Chicago.route) },
                onBike = { navController.navigate(Screen.Bike.route) },
                onSettings = { navController.navigate(Screen.Settings.route) }
            )
        }
        composable(Screen.Training.route) {
            TrainingScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Compare.route) {
            CompareScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Chicago.route) {
            ChicagoScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Bike.route) {
            BikeSection(onBack = { navController.popBackStack() })
        }
        composable(Screen.Gym.route) {
            GymScreen(
                onBack = { navController.popBackStack() },
                onOpenSettings = { navController.navigate(Screen.Settings.route) },
                onOpenCalendar = { navController.navigate(Screen.Calendar.route) }
            )
        }
        composable(Screen.Calendar.route) {
            ActivityCalendarScreen(onBack = { navController.popBackStack() })
        }
        composable(Screen.Settings.route) {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
