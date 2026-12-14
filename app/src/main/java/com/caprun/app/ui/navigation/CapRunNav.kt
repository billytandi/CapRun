package com.caprun.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.caprun.app.CapRunApp
import com.caprun.app.ui.editor.EditorScreen
import com.caprun.app.ui.projects.ProjectsHomeScreen
import com.caprun.app.ui.setup.ProjectSetupScreen

@Composable
fun CapRunNavHost(app: CapRunApp) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "projects") {
        composable("projects") {
            ProjectsHomeScreen(
                app = app,
                onCreateProject = { navController.navigate("setup") },
                onOpenProject = { id -> navController.navigate("editor/$id") },
            )
        }
        composable("setup") {
            ProjectSetupScreen(
                app = app,
                onBack = { navController.popBackStack() },
                onProjectReady = { id ->
                    navController.navigate("editor/$id") {
                        popUpTo("setup") { inclusive = true }
                    }
                },
            )
        }
        composable(
            route = "editor/{projectId}",
            arguments = listOf(navArgument("projectId") { type = NavType.StringType }),
        ) { backStackEntry ->
            val projectId = backStackEntry.arguments?.getString("projectId") ?: return@composable
            EditorScreen(
                app = app,
                projectId = projectId,
                onBack = { navController.popBackStack() },
            )
        }
    }
}
