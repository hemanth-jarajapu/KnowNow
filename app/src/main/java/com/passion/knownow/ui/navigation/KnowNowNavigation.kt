package com.passion.knownow.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import android.provider.Settings
import com.passion.knownow.ui.components.SwipeBackHost
import com.passion.knownow.ui.screens.AboutScreen
import com.passion.knownow.ui.screens.BookmarksScreen
import com.passion.knownow.ui.screens.DiscoverScreen
import com.passion.knownow.ui.screens.DownloadsScreen
import com.passion.knownow.ui.screens.HighlightsScreen
import com.passion.knownow.ui.screens.LibraryScreen
import com.passion.knownow.ui.screens.NotesScreen
import com.passion.knownow.ui.screens.OfflineScreen
import com.passion.knownow.ui.screens.ReaderScreen
import com.passion.knownow.ui.screens.SearchScreen
import com.passion.knownow.ui.screens.SettingsScreen
import com.passion.knownow.ui.screens.StorageScreen
import com.passion.knownow.ui.screens.TopicScreen
import com.passion.knownow.ui.screens.YouScreen

object Routes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val LIBRARY = "library"
    const val SEARCH = "search"
    const val YOU = "you"

    const val DOWNLOADS = "downloads"
    const val SETTINGS = "settings"
    const val STORAGE = "storage"
    const val NOTES = "notes"
    const val BOOKMARKS = "bookmarks"
    const val HIGHLIGHTS = "highlights"
    const val ABOUT = "about"

    const val READER = "reader/{documentId}"
    fun reader(documentId: Long) = "reader/$documentId"

    const val TOPIC = "topic/{publicationId}"
    fun topic(publicationId: Long) = "topic/$publicationId"

    val topLevel = setOf(HOME, DISCOVER, LIBRARY, SEARCH, YOU)
}

private const val NAV_ANIM_DURATION = 300

@Composable
fun KnowNowNavigation(navController: NavHostController = rememberNavController()) {
    val entry by navController.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val canSwipeBack = entry != null &&
        route !in Routes.topLevel &&
        navController.previousBackStackEntry != null
    val context = LocalContext.current
    // On gesture navigation the system already animates back; the custom drag would repeat it.
    val gestureNavigation = remember {
        runCatching {
            Settings.Secure.getInt(context.contentResolver, "navigation_mode", 0) == 2
        }.getOrDefault(false)
    }
    val reduceMotion = remember {
        runCatching {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) == 0f
        }.getOrDefault(false)
    }
    val navDuration = if (reduceMotion) 0 else NAV_ANIM_DURATION
    val shortDuration = if (reduceMotion) 0 else 200

    SwipeBackHost(enabled = canSwipeBack && !gestureNavigation, onBack = { navController.popBackStack() }) {
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            enterTransition = {
                fadeIn(tween(navDuration)) +
                    slideInHorizontally(tween(navDuration)) { it / 5 } +
                    scaleIn(tween(navDuration), initialScale = 0.97f)
            },
            exitTransition = {
                fadeOut(tween(shortDuration)) +
                    slideOutHorizontally(tween(navDuration)) { -it / 10 } +
                    scaleOut(tween(navDuration), targetScale = 0.98f)
            },
            popEnterTransition = {
                fadeIn(tween(if (reduceMotion) 0 else 220)) +
                    slideInHorizontally(tween(navDuration)) { -it / 7 } +
                    scaleIn(tween(navDuration), initialScale = 0.96f)
            },
            popExitTransition = {
                fadeOut(tween(navDuration)) +
                    slideOutHorizontally(tween(navDuration)) { it } +
                    scaleOut(tween(navDuration), targetScale = 0.92f)
            },
        ) {
            composable(Routes.HOME) {
                LibraryScreen(
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                    onBrowse = { navController.navigateToTab(Routes.DISCOVER) },
                    onOpenOffline = { navController.navigateToTab(Routes.LIBRARY) },
                    onOpenNotes = { navController.navigate(Routes.NOTES) },
                    onOpenBookmarks = { navController.navigate(Routes.BOOKMARKS) },
                )
            }
            composable(Routes.DISCOVER) {
                DiscoverScreen(
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                    onOpenTopic = { id -> navController.navigate(Routes.topic(id)) },
                    onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                )
            }
            composable(Routes.LIBRARY) {
                OfflineScreen(
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                    onOpenTopic = { id -> navController.navigate(Routes.topic(id)) },
                    onDiscover = { navController.navigateToTab(Routes.DISCOVER) },
                )
            }
            composable(Routes.YOU) {
                YouScreen(
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenStorage = { navController.navigate(Routes.STORAGE) },
                    onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                    onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    onOpenOffline = { navController.navigateToTab(Routes.LIBRARY) },
                    onOpenNotes = { navController.navigate(Routes.NOTES) },
                    onOpenBookmarks = { navController.navigate(Routes.BOOKMARKS) },
                    onOpenHighlights = { navController.navigate(Routes.HIGHLIGHTS) },
                )
            }
            composable(Routes.DOWNLOADS) {
                DownloadsScreen(onBack = { navController.popBackStack() })
            }
            composable(Routes.READER) { entry ->
                val id = entry.arguments?.getString("documentId")?.toLongOrNull() ?: 0L
                ReaderScreen(
                    documentId = id,
                    onBackClick = { navController.popBackStack() },
                    onOpenDocument = { docId -> navController.navigate(Routes.reader(docId)) },
                    onOpenTopic = { topicId -> navController.navigate(Routes.topic(topicId)) },
                )
            }
            composable(Routes.TOPIC) { entry ->
                val id = entry.arguments?.getString("publicationId")?.toLongOrNull() ?: 0L
                TopicScreen(
                    publicationId = id,
                    onBack = { navController.popBackStack() },
                    onOpenDocument = { docId -> navController.navigate(Routes.reader(docId)) },
                )
            }
            composable(Routes.SEARCH) {
                SearchScreen(
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                )
            }
            composable(Routes.SETTINGS) {
                SettingsScreen(onBackClick = { navController.popBackStack() })
            }
            composable(Routes.STORAGE) {
                StorageScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenTopic = { id -> navController.navigate(Routes.topic(id)) },
                )
            }
            composable(Routes.NOTES) {
                NotesScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                )
            }
            composable(Routes.BOOKMARKS) {
                BookmarksScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                )
            }
            composable(Routes.HIGHLIGHTS) {
                HighlightsScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                )
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBackClick = { navController.popBackStack() })
            }
        }
    }
}

fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}