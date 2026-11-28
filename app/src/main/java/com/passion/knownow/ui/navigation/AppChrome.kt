package com.passion.knownow.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController

data class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * The five tab destinations, in reading order from left of Home to right of Home. The order is
 * used to pick the direction of tab transitions.
 */
val appTopLevelDestinations = listOf(
    AppDestination(Routes.DISCOVER, "Discover", Icons.Filled.Explore),
    AppDestination(Routes.LIBRARY, "Library", Icons.AutoMirrored.Filled.MenuBook),
    AppDestination(Routes.HOME, "Home", Icons.Filled.Home),
    AppDestination(Routes.SEARCH, "Search", Icons.Filled.Search),
    AppDestination(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
)

/** Position of a tab in the bar, or null for a non-tab destination. */
fun tabIndex(route: String?): Int? =
    appTopLevelDestinations.indexOfFirst { it.route == route }.takeIf { it >= 0 }

/**
 * How far a tab switch moves, positive to the right of Home and negative to its left.
 * Null when either end is not a tab, so normal pages keep their ordinary transitions.
 */
fun tabDirection(from: String?, to: String?): Int? {
    val start = tabIndex(from) ?: return null
    val end = tabIndex(to) ?: return null
    return end - start
}

/**
 * The tab content. The navigation bar and rail are owned by the shell, outside the NavHost, so
 * they stay fixed while the page behind them changes.
 */
@Composable
fun TopLevelScaffold(
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        containerColor = Color.Transparent,
        content = content,
    )
}

/** The fixed bottom bar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppNavigationBar(
    currentRoute: String?,
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    if (WindowInsets.isImeVisible) return
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 0.dp,
        modifier = modifier,
    ) {
        appTopLevelDestinations.forEach { destination ->
            NavigationBarItem(
                selected = currentRoute == destination.route,
                onClick = { navController.navigateToTab(destination.route) },
                icon = {
                    Icon(
                        destination.icon,
                        contentDescription = destination.label,
                        modifier = Modifier.size(22.dp),
                    )
                },
                label = { Text(destination.label) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
        }
    }
}

/** The fixed rail used on wide screens. */
@Composable
fun AppNavigationRail(
    currentRoute: String?,
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier,
    ) {
        appTopLevelDestinations.forEach { destination ->
            NavigationRailItem(
                selected = currentRoute == destination.route,
                onClick = { navController.navigateToTab(destination.route) },
                icon = {
                    Icon(
                        destination.icon,
                        contentDescription = destination.label,
                        modifier = Modifier.size(22.dp),
                    )
                },
                label = { Text(destination.label) },
            )
        }
    }
}
