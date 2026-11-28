package com.example.ui.navigation

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.di.SynthGridContainer
import com.example.ui.screens.ProjectHubScreen
import com.example.ui.screens.StudioScreen
import com.example.viewmodel.ProjectListViewModel
import com.example.viewmodel.StudioViewModel

const val ROUTE_PROJECT_HUB = "project_hub"
const val ROUTE_STUDIO = "studio/{projectId}"

@Composable
fun SynthGridNavHost(container: SynthGridContainer) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = ROUTE_PROJECT_HUB,
    ) {
        composable(ROUTE_PROJECT_HUB) {
            val vm: ProjectListViewModel = viewModel(
                factory = ProjectListViewModel.Factory(
                    repository = container.projectRepository,
                    soundFontRepository = container.soundFontRepository,
                    synthEngine = container.synthEngine,
                    appUpdateManager = container.appUpdateManager,
                ),
            )
            ProjectHubScreen(
                viewModel = vm,
                onOpenProject = { projectId ->
                    navController.navigate("studio/$projectId")
                },
            )
        }

        composable(
            route = ROUTE_STUDIO,
            arguments = listOf(navArgument("projectId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
            val vm: StudioViewModel = viewModel(
                key = "studio_$projectId",
                factory = StudioViewModel.Factory(
                    projectId = projectId,
                    projectRepository = container.projectRepository,
                    soundFontRepository = container.soundFontRepository,
                    aiPreferencesStore = container.aiPreferencesStore,
                    synthEngine = container.synthEngine,
                    midiHardwareManager = container.midiHardwareManager,
                    aiRepository = container.aiAgentRepository,
                    appUpdateManager = container.appUpdateManager,
                ),
            )
            StudioScreen(
                viewModel = vm,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
