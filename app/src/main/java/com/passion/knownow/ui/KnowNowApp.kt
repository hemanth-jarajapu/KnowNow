package com.passion.knownow.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.passion.knownow.ui.components.NavigationRailBreakpoint
import com.passion.knownow.ui.navigation.AppNavigationBar
import com.passion.knownow.ui.navigation.AppNavigationRail
import com.passion.knownow.ui.navigation.KnowNowNavigation
import com.passion.knownow.ui.navigation.Routes
import com.passion.knownow.ui.screens.DownloadsViewModel
import com.passion.knownow.ui.screens.SettingsViewModel
import com.passion.knownow.ui.theme.KnowNowTheme

/**
 * The app shell owns the fixed chrome: the bottom bar (or rail) and the download tray are
 * siblings of the NavHost, so tab switches move only the page content. The chrome's visibility
 * is animated when a page outside the tabs is opened, which keeps that transition smooth too.
 */
@Composable
fun KnowNowApp() {
    val settings: SettingsViewModel = viewModel()
    val themeMode by settings.themeMode.collectAsStateWithLifecycle()
    val dynamicColor by settings.dynamicColor.collectAsStateWithLifecycle()

    KnowNowTheme(themeMode = themeMode, dynamicColor = dynamicColor) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            AppShell()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppShell() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route
    val showChrome = route == null || route in Routes.topLevel

    val downloads: DownloadsViewModel = viewModel()
    val downloadState by downloads.state.collectAsStateWithLifecycle()
    val showTray = showChrome && downloadState.active.isNotEmpty() &&
        route != com.passion.knownow.ui.navigation.Routes.DOWNLOADS

    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Medium windows (tablets in portrait, phones in landscape) already have enough
        // width for a rail, and the rail gives the page back its bottom height.
        val expanded = maxWidth >= NavigationRailBreakpoint
        Row(Modifier.fillMaxSize()) {
            if (expanded && showChrome) {
                AppNavigationRail(
                    currentRoute = route,
                    navController = navController,
                    modifier = Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        // Keep the rail clear of a landscape camera cutout on the start edge.
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Start)
                        ),
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    // With a rail there is no bottom bar to absorb the gesture area, so the
                    // page content has to end above the system navigation bar itself.
                    .then(
                        if (expanded && showChrome) {
                            Modifier
                                .navigationBarsPadding()
                                .windowInsetsPadding(
                                    WindowInsets.displayCutout.only(WindowInsetsSides.End)
                                )
                        } else {
                            Modifier
                        }
                    ),
            ) {
                // Only this area participates in the NavHost transition. The bar is a sibling
                // outside it, so switching tabs never animates the bar.
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    KnowNowNavigation(navController = navController)

                    // A popover pill on its own layer above the page. It never resizes the
                    // content below it, and it stays clear of the fixed navigation bar.
                    DownloadTrayHost(
                        visible = showTray,
                        fraction = downloadState.fraction,
                        completed = downloadState.completedUnits,
                        total = downloadState.totalUnits,
                        running = downloadState.isRunning,
                        waitingForWifi = downloadState.waitingForWifi,
                        onClick = { navController.navigate(com.passion.knownow.ui.navigation.Routes.DOWNLOADS) },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }

                AnimatedVisibility(
                    visible = showChrome && !expanded,
                    enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
                ) {
                    AppNavigationBar(
                        currentRoute = route,
                        navController = navController,
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadTrayHost(
    visible: Boolean,
    fraction: Float,
    completed: Int,
    total: Int,
    running: Boolean,
    waitingForWifi: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
        exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut(),
        modifier = modifier,
    ) {
        DownloadTray(
            fraction = fraction,
            completed = completed,
            total = total,
            running = running,
            waitingForWifi = waitingForWifi,
            onClick = onClick,
        )
    }
}

@Composable
private fun DownloadTray(
    fraction: Float,
    completed: Int,
    total: Int,
    running: Boolean,
    waitingForWifi: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = 4.dp,
    ) {
        Column(Modifier.width(300.dp)) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        when {
                            waitingForWifi && !running -> "Waiting for Wi-Fi"
                            running -> "Downloading"
                            else -> "Queue paused"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        when {
                            waitingForWifi && !running -> "Enable metered downloads in Settings"
                            total > 0 -> "$completed of $total pages"
                            else -> "Preparing…"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    "${(fraction * 100).toInt()}%",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}
