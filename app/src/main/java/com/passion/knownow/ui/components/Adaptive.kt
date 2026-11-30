package com.passion.knownow.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Width at which the app switches from a bottom bar to the navigation rail. */
val NavigationRailBreakpoint = 600.dp

/** Widest a normal, single-column content page is allowed to get. */
val ContentMaxWidth = 960.dp

/** Settings, search and other forms read best a little narrower. */
val FormContentMaxWidth = 840.dp

/** Width at which the reader can afford a persistent contents rail. */
val ReaderRailBreakpoint = 1000.dp

/** Reading measure: comfortable on phones, a little more generous on tablets. */
fun readerTextMaxWidth(screenWidth: Dp): Dp = when {
    screenWidth >= ReaderRailBreakpoint -> 720.dp
    screenWidth >= 700.dp -> 680.dp
    else -> 620.dp
}

/**
 * Centres [content] in a column capped at [maxWidth]. On compact screens the cap is larger
 * than the screen, so this is exactly the old full-width layout; on tablets it stops cards
 * and forms from stretching from edge to edge.
 */
@Composable
fun CenteredContent(
    modifier: Modifier = Modifier,
    maxWidth: Dp = ContentMaxWidth,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .widthIn(max = maxWidth)
                .fillMaxWidth(),
        ) {
            content()
        }
    }
}
