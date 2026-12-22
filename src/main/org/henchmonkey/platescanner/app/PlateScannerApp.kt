package org.henchmonkey.platescanner.app

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.serialization.Serializable
import org.henchmonkey.platescanner.data.LookupResult
import org.henchmonkey.platescanner.domain.PlateQuery
import org.henchmonkey.platescanner.ui.confirm.ConfirmScreen
import org.henchmonkey.platescanner.ui.confirm.ConfirmViewModel
import org.henchmonkey.platescanner.ui.results.ResultsScreen
import org.henchmonkey.platescanner.ui.results.ResultsViewModel

// Navigation needs access to the routes, so they cannot be private.
@Serializable
internal data object ConfirmRoute

@Serializable
internal data class ResultsRoute(val plate: String, val state: String)

/** The whole app: its theme, its screens, and how to move between them. */
@Composable
fun PlateScannerApp(findViolations: suspend (PlateQuery) -> LookupResult) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(),
    ) {
        val navController = rememberNavController()
        NavHost(navController, startDestination = ConfirmRoute) {
            composable<ConfirmRoute> {
                val viewModel = viewModel { ConfirmViewModel(createSavedStateHandle()) }
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                ConfirmScreen(
                    uiState = uiState,
                    onPlateChange = viewModel::setPlate,
                    onStateChange = viewModel::setState,
                    onLookUp = { query ->
                        // A second tap must not open the screen twice.
                        navController.navigate(ResultsRoute(query.plate, query.state)) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable<ResultsRoute> { entry ->
                val route = entry.toRoute<ResultsRoute>()
                val viewModel = viewModel {
                    ResultsViewModel(
                        query = requireNotNull(PlateQuery.of(route.plate, route.state)),
                        findViolations = findViolations,
                    )
                }
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                ResultsScreen(
                    query = viewModel.query,
                    uiState = uiState,
                    onEdit = { navController.popBackStack<ConfirmRoute>(inclusive = false) },
                    onRetry = viewModel::retry,
                )
            }
        }
    }
}
