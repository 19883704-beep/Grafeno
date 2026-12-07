package com.example.ui.navigation

import androidx.compose.material3.windowsizeclass.WindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.di.AppContainer
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.player.PlayerScreen
import com.example.ui.player.PlayerViewModel
import com.example.ui.plugins.KinoPluginsViewModel
import com.example.ui.theme.LocalLumaVisualConfig
import com.example.ui.theme.LumaTransitions
import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

@Serializable
data class PlayerRoute(
    val videoUri: String,
    val pluginId: String? = null,
    val pluginRef: String? = null,
    val pluginTitle: String? = null,
)

@Composable
fun LumaCineNavHost(
    navController: NavHostController,
    container: AppContainer,
    windowSizeClass: WindowSizeClass,
    isInPipMode: Boolean,
    externalVideoUri: String?,
    onExternalVideoConsumed: () -> Unit,
    onPlayerActiveChanged: (Boolean) -> Unit,
) {
    val visualConfig = LocalLumaVisualConfig.current

    LaunchedEffect(externalVideoUri) {
        if (!externalVideoUri.isNullOrBlank()) {
            navController.navigate(PlayerRoute(externalVideoUri)) {
                launchSingleTop = true
            }
            onExternalVideoConsumed()
        }
    }

    NavHost(
        navController = navController,
        startDestination = LibraryRoute,
        enterTransition = { LumaTransitions.navEnter(this, visualConfig) },
        exitTransition = { LumaTransitions.navExit(this, visualConfig) },
        popEnterTransition = { LumaTransitions.navPopEnter(this, visualConfig) },
        popExitTransition = { LumaTransitions.navPopExit(this, visualConfig) },
    ) {
        composable<LibraryRoute> {
            LaunchedEffect(Unit) { onPlayerActiveChanged(false) }
            val libraryViewModel: LibraryViewModel = viewModel(
                factory = LibraryViewModel.Factory(
                    repository = container.libraryRepository,
                    preferences = container.preferences,
                    supervisor = container.supervisor,
                ),
            )
            val kinoPluginsViewModel: KinoPluginsViewModel = viewModel(
                factory = KinoPluginsViewModel.Factory(
                    repository = container.kinoPluginRepository,
                    runtime = container.kinoPluginRuntime,
                ),
            )
            LibraryScreen(
                viewModel = libraryViewModel,
                kinoPluginsViewModel = kinoPluginsViewModel,
                windowSizeClass = windowSizeClass,
                onOpenPlayer = { uri ->
                    navController.navigate(PlayerRoute(uri)) {
                        launchSingleTop = true
                    }
                },
                onOpenPluginMovie = { pluginId, ref, title ->
                    navController.navigate(
                        PlayerRoute(
                            videoUri = "kino-plugin://$pluginId/${android.net.Uri.encode(ref)}",
                            pluginId = pluginId,
                            pluginRef = ref,
                            pluginTitle = title,
                        ),
                    ) {
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<PlayerRoute> { backStackEntry ->
            val route: PlayerRoute = backStackEntry.toRoute()
            LaunchedEffect(Unit) { onPlayerActiveChanged(true) }
            val playerViewModel: PlayerViewModel = viewModel(
                factory = PlayerViewModel.Factory(
                    repository = container.libraryRepository,
                    playerSandbox = container.playerSandbox,
                    kinoPluginRepository = container.kinoPluginRepository,
                    kinoPluginRuntime = container.kinoPluginRuntime,
                    preferences = container.preferences,
                    supervisor = container.supervisor,
                ),
            )
            PlayerScreen(
                videoUri = route.videoUri,
                pluginId = route.pluginId,
                pluginRef = route.pluginRef,
                pluginTitle = route.pluginTitle,
                viewModel = playerViewModel,
                isInPipMode = isInPipMode,
                onNavigateBack = {
                    onPlayerActiveChanged(false)
                    if (!navController.popBackStack()) {
                        navController.navigate(LibraryRoute)
                    }
                },
            )
        }
    }
}
