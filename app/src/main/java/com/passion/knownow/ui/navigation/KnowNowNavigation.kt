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
import androidx.compose.ui.unit.IntOffset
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

object Routes {
    const val HOME = "home"
    const val DISCOVER = "discover"
    const val LIBRARY = "library"
    const val SEARCH = "search"
    const val SETTINGS = "settings"

    const val DOWNLOADS = "downloads"
    const val STORAGE = "storage"
    const val NOTES = "notes"
    const val BOOKMARKS = "bookmarks"
    const val HIGHLIGHTS = "highlights"
    const val ABOUT = "about"

    const val READER = "reader/{documentId}"
    fun reader(documentId: Long) = "reader/$documentId"

    const val TOPIC = "topic/{publicationId}"
    fun topic(publicationId: Long) = "topic/$publicationId"

    val topLevel = setOf(HOME, DISCOVER, LIBRARY, SEARCH, SETTINGS)
}

private const val NAV_ANIM_DURATION = 300

/** Reader destinations share one reading surface; animating two of them is pure overhead. */
private fun isReaderRoute(route: String?): Boolean = route?.startsWith("reader/") == true

@Composable
fun KnowNowNavigation(
    navController: NavHostController = rememberNavController(),
) {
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
    val slideSpec = tween<IntOffset>(navDuration)
    val fadeSpec = tween<Float>(navDuration)

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        // Ordinary forward/back navigation uses standard Material motion. The scale-and-pivot
        // effects belong to predictive back only, where the system seeks the animation.
        // Tab switches move along the bar: a tab left of Home enters from the left and sends
        // the old page to the right; a tab on the right does the opposite. Other destinations
        // keep the ordinary shorter transition.
        enterTransition = {
            val initial = initialState.destination.route
            val target = targetState.destination.route
            when {
                // Two reader pages are identical shells; sliding both markdown trees is janky.
                isReaderRoute(initial) && isReaderRoute(target) -> fadeIn(tween(0))
                isReaderRoute(initial) || isReaderRoute(target) -> fadeIn(fadeSpec)
                else -> {
                    val direction = tabDirection(initial, target)
                    if (direction != null && direction != 0) {
                        slideInHorizontally(slideSpec) { width ->
                            if (direction > 0) width else -width
                        } + fadeIn(fadeSpec)
                    } else {
                        slideInHorizontally(slideSpec) { it / 4 } + fadeIn(fadeSpec)
                    }
                }
            }
        },
        exitTransition = {
            val initial = initialState.destination.route
            val target = targetState.destination.route
            when {
                isReaderRoute(initial) && isReaderRoute(target) -> fadeOut(tween(0))
                isReaderRoute(initial) || isReaderRoute(target) -> fadeOut(fadeSpec)
                else -> {
                    val direction = tabDirection(initial, target)
                    if (direction != null && direction != 0) {
                        slideOutHorizontally(slideSpec) { width ->
                            if (direction > 0) -width else width
                        } + fadeOut(fadeSpec)
                    } else {
                        slideOutHorizontally(slideSpec) { -it / 4 } + fadeOut(fadeSpec)
                    }
                }
            }
        },
        popEnterTransition = {
            val initial = initialState.destination.route
            val target = targetState.destination.route
            when {
                isReaderRoute(initial) && isReaderRoute(target) -> fadeIn(tween(0))
                isReaderRoute(initial) || isReaderRoute(target) -> fadeIn(fadeSpec)
                else -> {
                    val direction = tabDirection(initial, target)
                    if (direction != null && direction != 0) {
                        slideInHorizontally(slideSpec) { width ->
                            if (direction > 0) width else -width
                        } + fadeIn(fadeSpec)
                    } else {
                        slideInHorizontally(slideSpec) { -it / 4 } + fadeIn(fadeSpec)
                    }
                }
            }
        },
        popExitTransition = {
            val initial = initialState.destination.route
            val target = targetState.destination.route
            when {
                isReaderRoute(initial) && isReaderRoute(target) -> fadeOut(tween(0))
                isReaderRoute(initial) || isReaderRoute(target) -> fadeOut(fadeSpec)
                else -> {
                    val direction = tabDirection(initial, target)
                    if (direction != null && direction != 0) {
                        slideOutHorizontally(slideSpec) { width ->
                            if (direction > 0) -width else width
                        } + fadeOut(fadeSpec)
                    } else {
                        slideOutHorizontally(slideSpec) { it / 4 } + fadeOut(fadeSpec)
                    }
                }
            }
        },
        // Predictive back: these transitions are seeked directly by the system gesture,
        // so every pixel of the drag maps to the animation progress.
        predictivePopEnterTransition = predictivePopEnter@ {
            val betweenReaders = isReaderRoute(initialState.destination.route) &&
                isReaderRoute(targetState.destination.route)
            if (betweenReaders) {
                // No gesture seeking of two markdown trees: swap instantly instead.
                fadeIn(tween(0))
            } else {
                // The previous page is revealed underneath and expands back to full size.
                scaleIn(
                    animationSpec = tween(navDuration),
                    initialScale = 0.9f,
                    transformOrigin = TransformOrigin(0f, 0.5f),
                )
            }
        },
        predictivePopExitTransition = predictivePopExit@ { swipeEdge ->
            val betweenReaders = isReaderRoute(initialState.destination.route) &&
                isReaderRoute(targetState.destination.route)
            if (betweenReaders) {
                fadeOut(tween(0))
            } else {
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
            }
        },
    ) {
            page(Routes.HOME) {
                TopLevelScaffold { padding ->
                    LibraryScreen(
                        padding = padding,
                        onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                        onBrowse = { navController.navigateToTab(Routes.DISCOVER) },
                        onOpenOffline = { navController.navigateToTab(Routes.LIBRARY) },
                        onOpenNotes = { navController.navigate(Routes.NOTES) },
                        onOpenBookmarks = { navController.navigate(Routes.BOOKMARKS) },
                        onOpenHighlights = { navController.navigate(Routes.HIGHLIGHTS) },
                    )
                }
            }
            page(Routes.DISCOVER) {
                TopLevelScaffold { padding ->
                    DiscoverScreen(
                        padding = padding,
                        onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                        onOpenTopic = { id -> navController.navigate(Routes.topic(id)) },
                        onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                    )
                }
            }
            page(Routes.LIBRARY) {
                TopLevelScaffold { padding ->
                    OfflineScreen(
                        padding = padding,
                        onOpenTopic = { id -> navController.navigate(Routes.topic(id)) },
                        onDiscover = { navController.navigateToTab(Routes.DISCOVER) },
                    )
                }
            }
            page(Routes.SETTINGS) {
                TopLevelScaffold { padding ->
                    SettingsScreen(
                        padding = padding,
                        onOpenDownloads = { navController.navigate(Routes.DOWNLOADS) },
                        onOpenStorage = { navController.navigate(Routes.STORAGE) },
                        onOpenAbout = { navController.navigate(Routes.ABOUT) },
                    )
                }
            }
            page(Routes.DOWNLOADS) {
                DownloadsScreen(onBack = { navController.popBackStack() })
            }
            page(Routes.READER) { entry ->
                val id = entry.arguments?.getString("documentId")?.toLongOrNull() ?: 0L
                ReaderScreen(
                    documentId = id,
                    onBackClick = { navController.popBackStack() },
                    // Keep every document on the stack: Back must return to the page the reader
                    // came from. The Home button is the one-tap escape that clears that stack.
                    onOpenDocument = { docId -> navController.navigate(Routes.reader(docId)) },
                    // Clear the reader entry on the way home: keeping it would make Back from
                    // Home drop the user straight back into the document they just left.
                    onHomeClick = { navController.closeToHome() },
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
                TopLevelScaffold { padding ->
                    SearchScreen(
                        padding = padding,
                        onOpenDocument = { id -> navController.navigate(Routes.reader(id)) },
                    )
                }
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
                    onHomeClick = { navController.closeToHome() },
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
                    onHomeClick = { navController.closeToHome() },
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

/** Leave the current stack for Home without dropping Home itself. */
private fun NavHostController.closeToHome() {
    navigate(Routes.HOME) {
        popUpTo(Routes.HOME)
        launchSingleTop = true
    }
}

fun NavHostController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}