package com.passion.knownow.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.passion.knownow.ui.navigation.KnowNowNavigation
import com.passion.knownow.ui.navigation.Routes
import com.passion.knownow.ui.screens.DownloadsViewModel
import com.passion.knownow.ui.screens.SettingsViewModel
import com.passion.knownow.ui.theme.KnowNowTheme

/**
 * The app shell deliberately does not own navigation chrome.
 *
 * The old shell swapped its navigation bar and status-bar padding the instant the route
 * changed. Because Navigation Compose renders the outgoing and incoming destinations at the
 * same time, that resize moved the outgoing page mid-transition and drew the two pages at
 * different vertical offsets. Each tab destination now owns its own chrome in
 * [com.passion.knownow.ui.navigation.TopLevelScaffold], so the NavHost's bounds stay fixed.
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

@Composable
private fun AppShell() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route

    val downloads: DownloadsViewModel = viewModel()
    val downloadState by downloads.state.collectAsStateWithLifecycle()

    val showTray = route == null || route in Routes.topLevel

    // The shell only hosts the graph. The progress pill is supplied to the tab destinations
    // and drawn inside their bottom bar, so nothing here overlaps or resizes the content.
    Box(Modifier.fillMaxSize()) {
        KnowNowNavigation(navController = navController) {
            DownloadTrayHost(
                visible = showTray && downloadState.active.isNotEmpty() &&
                    route != com.passion.knownow.ui.navigation.Routes.DOWNLOADS,
                fraction = downloadState.fraction,
                completed = downloadState.completedUnits,
                total = downloadState.totalUnits,
                running = downloadState.isRunning,
                waitingForWifi = downloadState.waitingForWifi,
                onClick = { navController.navigate(com.passion.knownow.ui.navigation.Routes.DOWNLOADS) },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            )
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
