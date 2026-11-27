package com.passion.knownow.ui.navigation

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigationevent.NavigationEvent
import android.provider.Settings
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
    val context = LocalContext.current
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

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            fadeIn(tween(navDuration)) +
                slideInHorizontally(tween(navDuration)) { it / 4 } +
                scaleIn(tween(navDuration), initialScale = 0.98f)
        },
        exitTransition = {
            fadeOut(tween(shortDuration)) +
                slideOutHorizontally(tween(navDuration)) { -it / 8 } +
                scaleOut(tween(navDuration), targetScale = 0.98f)
        },
        // Non-gesture back (back button / three-button navigation): the outgoing page
        // slides away and shrinks while the previous page grows back into place.
        popEnterTransition = {
            fadeIn(tween(if (reduceMotion) 0 else 220)) +
                slideInHorizontally(tween(navDuration)) { -it / 6 } +
                scaleIn(
                    animationSpec = tween(navDuration),
                    initialScale = 0.92f,
                    transformOrigin = TransformOrigin(0f, 0.5f),
                )
        },
        popExitTransition = {
            fadeOut(tween(navDuration)) +
                slideOutHorizontally(tween(navDuration)) { it } +
                scaleOut(
                    animationSpec = tween(navDuration),
                    targetScale = 0.9f,
                    transformOrigin = TransformOrigin(1f, 0.5f),
                )
        },
        // Predictive back: these transitions are seeked directly by the system gesture,
        // so every pixel of the drag maps to the animation progress.
        predictivePopEnterTransition = predictivePopEnter@ {
            // The previous page is revealed underneath and expands back to full size.
            scaleIn(
                animationSpec = tween(navDuration),
                initialScale = 0.9f,
                transformOrigin = TransformOrigin(0f, 0.5f),
            )
        },
        predictivePopExitTransition = predictivePopExit@ { swipeEdge ->
            // Swiping from the left sends the page right; a right-edge gesture mirrors it.
            val direction = if (swipeEdge == NavigationEvent.EDGE_RIGHT) -1f else 1f
            slideOutHorizontally(tween(navDuration)) { width ->
                (width * direction).toInt()
            } +
                scaleOut(
                    animationSpec = tween(navDuration),
                    targetScale = 0.9f,
                    transformOrigin = TransformOrigin(
                        pivotFractionX = if (direction > 0f) 1f else 0f,
                        pivotFractionY = 0.5f,
                    ),
                )
        },
    ) {
            page(Routes.HOME) {
                LibraryScreen(
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                    onBrowse = { navController.navigateToTab(Routes.DISCOVER) },
                    onOpenOffline = { navController.navigateToTab(Routes.LIBRARY) },
                    onOpenNotes = { navController.navigate(Routes.NOTES) },
                    onOpenBookmarks = { navController.navigate(Routes.BOOKMARKS) },
                )
            }
            page(Routes.DISCOVER) {
                DiscoverScreen(
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                    onOpenTopic = { id -> navController.navigate(Routes.topic(id)) },
                    onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                )
            }
            page(Routes.LIBRARY) {
                OfflineScreen(
                    onOpenTopic = { id -> navController.navigate(Routes.topic(id)) },
                    onDiscover = { navController.navigateToTab(Routes.DISCOVER) },
                )
            }
            page(Routes.YOU) {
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
            page(Routes.DOWNLOADS) {
                DownloadsScreen(onBack = { navController.popBackStack() })
            }
            page(Routes.READER) { entry ->
                val id = entry.arguments?.getString("documentId")?.toLongOrNull() ?: 0L
                ReaderScreen(
                    documentId = id,
                    onBackClick = { navController.popBackStack() },
                    onOpenDocument = { docId -> navController.navigate(Routes.reader(docId)) },
                    onOpenTopic = { topicId -> navController.navigate(Routes.topic(topicId)) },
                )
            }
            page(Routes.TOPIC) { entry ->
                val id = entry.arguments?.getString("publicationId")?.toLongOrNull() ?: 0L
                TopicScreen(
                    publicationId = id,
                    onBack = { navController.popBackStack() },
                    onOpenDocument = { docId -> navController.navigate(Routes.reader(docId)) },
                )
            }
            page(Routes.SEARCH) {
                SearchScreen(
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                )
            }
            page(Routes.SETTINGS) {
                SettingsScreen(onBackClick = { navController.popBackStack() })
            }
            page(Routes.STORAGE) {
                StorageScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenTopic = { id -> navController.navigate(Routes.topic(id)) },
                )
            }
            page(Routes.NOTES) {
                NotesScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                )
            }
            page(Routes.BOOKMARKS) {
                BookmarksScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                )
            }
            page(Routes.HIGHLIGHTS) {
                HighlightsScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                )
            }
            page(Routes.ABOUT) {
                AboutScreen(onBackClick = { navController.popBackStack() })
            }
        }
}

/**
 * Paints every destination on its own opaque surface. During the predictive-back transition the
 * outgoing and incoming pages are rendered as separate layers, so without this each page's
 * content would show through the other while they slide and scale.
 */
@Composable
private fun NavPage(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        content()
    }
}

private fun NavGraphBuilder.page(
    route: String,
    content: @Composable (NavBackStackEntry) -> Unit,
) {
    composable(route) { entry ->
        NavPage { content(entry) }
    }
}

fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}