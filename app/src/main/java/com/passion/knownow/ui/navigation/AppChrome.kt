package com.passion.knownow.ui.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController

data class AppDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

/**
 * The five tab destinations. Kept next to the navigation graph so that the chrome and the
 * destinations cannot drift apart.
 */
val appTopLevelDestinations = listOf(
    AppDestination(Routes.DISCOVER, "Discover", Icons.Filled.Explore),
    AppDestination(Routes.LIBRARY, "Library", Icons.AutoMirrored.Filled.MenuBook),
    AppDestination(Routes.HOME, "Home", Icons.Filled.Home),
    AppDestination(Routes.SEARCH, "Search", Icons.Filled.Search),
    AppDestination(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
)

/**
 * Chrome for a tab destination.
 *
 * The chrome lives here, on the destination, and not in a shell above the NavHost. A shell
 * that hides its navigation bar and removes its status-bar padding when the route changes
 * resizes the NavHost while the enter/exit animation is running: the outgoing page jumps and
 * the two pages render at different vertical offsets. Owning the chrome here keeps the
 * NavHost's bounds fixed, so transitions only move the pages themselves.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopLevelScaffold(
    currentRoute: String?,
    navController: NavHostController,
    /**
     * The download progress pill, rendered as part of the bottom bar so it is anchored to the
     * navigation bar and the Scaffold reserves its height automatically.
     */
    tray: @Composable () -> Unit = {},
    content: @Composable (PaddingValues) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val expanded = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            if (expanded) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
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
            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                bottomBar = {
                    // The pill and the navigation bar share one container. The Scaffold measures
                    // the whole bottom bar, so the content above it moves up by exactly the
                    // pill's height and the pill always sits directly on the bar.
                    Column {
                        tray()
                        if (!expanded && !WindowInsets.isImeVisible) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                tonalElevation = 0.dp,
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
                    }
                },
            ) { padding ->
                content(padding)
            }
        }
    }
}
