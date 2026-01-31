package com.tachibanayu24.articletoradio.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.tachibanayu24.articletoradio.ui.screens.history.HistoryScreen
import com.tachibanayu24.articletoradio.ui.screens.home.HomeScreen
import com.tachibanayu24.articletoradio.ui.screens.player.PlayerScreen
import com.tachibanayu24.articletoradio.ui.screens.settings.SettingsScreen

sealed class Screen(val route: String) {
    data object Home : Screen("home")
    data object History : Screen("history")
    data object Player : Screen("player/{articleId}") {
        fun createRoute(articleId: Long) = "player/$articleId"
    }
    data object Settings : Screen("settings")
}

@Composable
fun NavGraph(
    navController: NavHostController,
    sharedUrl: String? = null
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Home.route
    ) {
        composable(Screen.Home.route) {
            HomeScreen(
                sharedUrl = sharedUrl,
                onNavigateToHistory = { navController.navigate(Screen.History.route) },
                onNavigateToSettings = { navController.navigate(Screen.Settings.route) },
                onNavigateToPlayer = { articleId ->
                    navController.navigate(Screen.Player.createRoute(articleId))
                }
            )
        }

        composable(Screen.History.route) {
            HistoryScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPlayer = { articleId ->
                    navController.navigate(Screen.Player.createRoute(articleId))
                }
            )
        }

        composable(
            route = Screen.Player.route,
            arguments = listOf(navArgument("articleId") { type = NavType.LongType })
        ) { backStackEntry ->
            val articleId = backStackEntry.arguments?.getLong("articleId") ?: return@composable
            PlayerScreen(
                articleId = articleId,
                onNavigateBack = { navController.popBackStack() }
            )
        }

        composable(Screen.Settings.route) {
            SettingsScreen(
                onNavigateBack = { navController.popBackStack() }
            )
        }
    }
}
