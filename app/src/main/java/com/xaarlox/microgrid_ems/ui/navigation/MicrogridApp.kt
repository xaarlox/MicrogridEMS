package com.xaarlox.microgrid_ems.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.xaarlox.microgrid_ems.di.AppViewModelProvider
import com.xaarlox.microgrid_ems.ui.alarms.AlarmsScreen
import com.xaarlox.microgrid_ems.ui.analytics.AnalyticsScreen
import com.xaarlox.microgrid_ems.ui.dashboard.DashboardScreen
import com.xaarlox.microgrid_ems.ui.dashboard.DashboardViewModel
import com.xaarlox.microgrid_ems.ui.forecast.ForecastScreen
import com.xaarlox.microgrid_ems.ui.settings.SettingsScreen
import com.xaarlox.microgrid_ems.ui.sources.SourceEditScreen
import com.xaarlox.microgrid_ems.ui.sources.SourcesScreen

/** Navigation routes */
object Routes {
    const val DASHBOARD = "dashboard"
    const val SOURCES = "sources"
    const val FORECAST = "forecast"
    const val ANALYTICS = "analytics"
    const val ALARMS = "alarms"
    const val SETTINGS = "settings"
    const val ARG_SOURCE_ID = "sourceId"
    const val SOURCE_EDIT = "sources/edit?$ARG_SOURCE_ID={$ARG_SOURCE_ID}"

    fun sourceEdit(id: Long?): String =
        if (id == null) "sources/edit" else "sources/edit?$ARG_SOURCE_ID=$id"
}

/** Bottom navigation items (top-level screens) */
enum class TopLevelDestination(val route: String, val label: String, val icon: ImageVector) {
    DASHBOARD(Routes.DASHBOARD, "Моніторинг", Icons.Filled.Home),
    SOURCES(Routes.SOURCES, "Об'єкти", Icons.AutoMirrored.Filled.List),
    FORECAST(Routes.FORECAST, "Прогноз", Icons.Filled.DateRange),
    ANALYTICS(Routes.ANALYTICS, "Аналітика", Icons.Filled.Info),
    ALARMS(Routes.ALARMS, "Тривоги", Icons.Filled.Notifications)
}

/**
 * Root composable: Scaffold with bottom navigation and a NavHost
 */
@Composable
fun MicrogridApp(navController: NavHostController = rememberNavController()) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestination.entries.any { it.route == currentDestination?.route }

    // Shared monitoring ViewModel — also feeds the unacknowledged-alarms badge in the bottom bar
    val dashboardViewModel: DashboardViewModel = viewModel(factory = AppViewModelProvider.Factory)
    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected =
                            currentDestination?.hierarchy?.any { it.route == destination.route } == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateToTopLevel(destination.route) },
                            label = { Text(destination.label) },
                            icon = {
                                val alarms = dashboardState.unacknowledgedAlarms
                                if (destination == TopLevelDestination.ALARMS && alarms > 0) {
                                    BadgedBox(badge = { Badge { Text(if (alarms > 99) "99+" else alarms.toString()) } }) {
                                        Icon(
                                            destination.icon,
                                            contentDescription = destination.label
                                        )
                                    }
                                } else {
                                    Icon(destination.icon, contentDescription = destination.label)
                                }
                            }
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.DASHBOARD,
            modifier = Modifier.padding(innerPadding)
        ) {
            composable(Routes.DASHBOARD) {
                DashboardScreen(
                    viewModel = dashboardViewModel,
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) }
                )
            }
            composable(Routes.SOURCES) {
                SourcesScreen(
                    viewModel = viewModel(factory = AppViewModelProvider.Factory),
                    onAddSource = { navController.navigate(Routes.sourceEdit(null)) },
                    onEditSource = { id -> navController.navigate(Routes.sourceEdit(id)) }
                )
            }
            composable(
                route = Routes.SOURCE_EDIT,
                arguments = listOf(navArgument(Routes.ARG_SOURCE_ID) {
                    type = NavType.LongType
                    defaultValue = -1L
                })
            ) { entry ->
                val id = entry.arguments?.getLong(Routes.ARG_SOURCE_ID)?.takeIf { it > 0 }
                SourceEditScreen(
                    viewModel = viewModel(factory = AppViewModelProvider.sourceEditFactory(id)),
                    onClose = { navController.popBackStack() }
                )
            }
            composable(Routes.FORECAST) {
                ForecastScreen(viewModel = viewModel(factory = AppViewModelProvider.Factory))
            }
            composable(Routes.ANALYTICS) {
                AnalyticsScreen(viewModel = viewModel(factory = AppViewModelProvider.Factory))
            }
            composable(Routes.ALARMS) {
                AlarmsScreen(viewModel = viewModel(factory = AppViewModelProvider.Factory))
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(
                    viewModel = viewModel(factory = AppViewModelProvider.Factory),
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}

/** Navigates between tabs preserving their state (without duplicating back stack entries) */
private fun NavHostController.navigateToTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}