package app.mihon.companion.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.mihon.companion.data.SettingsStore

@Composable
fun CompanionApp(
    settingsStore: SettingsStore,
    searchViewModel: SearchViewModel = viewModel(),
    settingsViewModel: SettingsViewModel = viewModel(),
) {
    val navController = rememberNavController()
    NavHost(navController = navController, startDestination = "search") {
        composable("search") {
            LaunchedEffect(settingsStore.load()) {
                searchViewModel.refreshConnection()
            }
            SearchScreen(
                viewModel = searchViewModel,
                onOpenSettings = { navController.navigate("settings") },
            )
        }
        composable("settings") {
            SettingsScreen(
                viewModel = settingsViewModel,
                onBack = {
                    searchViewModel.refreshConnection()
                    navController.popBackStack()
                },
            )
        }
    }
}
