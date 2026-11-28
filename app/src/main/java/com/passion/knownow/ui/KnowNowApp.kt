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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
        val expanded = maxWidth >= 840.dp
        Row(Modifier.fillMaxSize()) {
            if (expanded && showChrome) {
                AppNavigationRail(
                    currentRoute = route,
                    navController = navController,
                    modifier = Modifier
                        .statusBarsPadding()
                        .navigationBarsPadding(),
                )
            }
            Column(Modifier.weight(1f).fillMaxSize()) {
                // Only this area participates in the NavHost transition. The bar and the tray
                // are siblings outside it, so switching tabs never animates them.
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    KnowNowNavigation(navController = navController)
                }

                DownloadTrayHost(
                    visible = showTray,
                    attached = !expanded,
                    fraction = downloadState.fraction,
                    completed = downloadState.completedUnits,
                    total = downloadState.totalUnits,
                    running = downloadState.isRunning,
                    waitingForWifi = downloadState.waitingForWifi,
                    onClick = { navController.navigate(com.passion.knownow.ui.navigation.Routes.DOWNLOADS) },
                    // No vertical margin: the pill's bottom edge touches the bar below it.
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(horizontal = 16.dp),
                )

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
    /** True when a bottom bar sits directly beneath the pill. */
    attached: Boolean,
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
            attached = attached,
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
    attached: Boolean,
) {
    val bottomCorner = if (attached) 0.dp else 20.dp
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(
            topStart = 20.dp,
            topEnd = 20.dp,
            bottomStart = bottomCorner,
            bottomEnd = bottomCorner,
        ),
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
                    .clip(RoundedCornerShape(bottomStart = bottomCorner, bottomEnd = bottomCorner)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }
    }
}
