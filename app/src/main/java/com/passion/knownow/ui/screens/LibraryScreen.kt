package com.passion.knownow.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.passion.knownow.data.db.RecentDocRow
import com.passion.knownow.ui.components.CenteredContent
import com.passion.knownow.ui.components.ContinueReadingCard
import com.passion.knownow.ui.components.EmptyState
import com.passion.knownow.ui.components.SectionHeader
import com.passion.knownow.ui.components.relativeTime
import com.passion.knownow.ui.theme.Mint

/**
 * Home. One entry point per intent:
 *
 * - "keep reading where I stopped" -> the resume card
 * - "read something I already have" -> Offline
 * - "what did I mark" -> Bookmarks / Notes
 * - "what did I read lately" -> recently read
 *
 * Nothing here repeats another tab: the offline shelf lives in Offline, the catalog in
 * Discover, so Library stays a short, single-column page that fits on one screen.
 */
@Composable
fun LibraryScreen(
    padding: PaddingValues = PaddingValues(),
    onOpenDocument: (Long) -> Unit,
    onBrowse: () -> Unit,
    onOpenOffline: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHighlights: () -> Unit,
) {
    val vm: LibraryViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()

    val latest = state.recent.firstOrNull()
    // The resume card already shows the most recent page; repeating it in the list below
    // would be the same row twice.
    val earlier = if (latest != null) state.recent.drop(1) else state.recent
    val hasDownloads = state.documentCount > 0

    CenteredContent(modifier = Modifier.padding(padding)) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Home",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        if (latest != null) {
            val topic = latest.topicTitle?.takeIf { it.isNotBlank() && !it.equals(latest.title, ignoreCase = true) }
            val release = latest.releaseName?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
            val subtitle = listOfNotNull(release, topic, relativeTime(latest.lastReadAt))
                .joinToString(" · ")
            item {
                ContinueReadingCard(
                    title = latest.title,
                    topic = subtitle,
                    progress = latest.progressPercent,
                    onResume = { onOpenDocument(latest.id) },
                )
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ShortcutTile(
                    icon = Icons.Filled.BookmarkBorder,
                    value = state.bookmarkCount.toString(),
                    label = "Bookmarks",
                    subLabel = if (state.bookmarkCount == 0) "Nothing saved" else "Saved pages",
                    tint = com.passion.knownow.ui.theme.Violet,
                    onClick = onOpenBookmarks,
                    modifier = Modifier.weight(1f),
                )
                ShortcutTile(
                    icon = Icons.AutoMirrored.Filled.StickyNote2,
                    value = state.noteCount.toString(),
                    label = "Notes",
                    subLabel = if (state.noteCount == 0) "No thoughts yet" else "Your thoughts",
                    tint = com.passion.knownow.ui.theme.Coral,
                    onClick = onOpenNotes,
                    modifier = Modifier.weight(1f),
                )
                ShortcutTile(
                    icon = Icons.Filled.Highlight,
                    value = state.highlightCount.toString(),
                    label = "Highlights",
                    subLabel = if (state.highlightCount == 0) "Nothing marked" else "Marked passages",
                    tint = Mint,
                    onClick = onOpenHighlights,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        if (earlier.isNotEmpty()) {
            item {
                SectionHeader(title = "Recently read")
            }
            items(earlier, key = { "doc-${it.id}" }) { row ->
                RecentDocRowCard(row, onClick = { onOpenDocument(row.id) })
            }
        }

        if (!hasDownloads) {
            item {
                EmptyState(
                    title = "Your shelf is empty",
                    body = "Download a topic from Discover and its pages will be readable here, offline.",
                    actionLabel = "Browse Discover",
                    onAction = onBrowse,
                )
            }
        } else if (latest == null) {
            item {
                EmptyState(
                    title = "Nothing opened yet",
                    body = "${state.documentCount} pages are ready on this device. Pick one to start reading.",
                    actionLabel = "Open library",
                    onAction = onOpenOffline,
                )
            }
        }
    }
    }
}

@Composable
private fun ShortcutTile(
    icon: ImageVector,
    value: String,
    label: String,
    subLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.primary,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 1.dp,
        modifier = modifier,
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 14.dp)) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RecentDocRowCard(row: RecentDocRow, onClick: () -> Unit) {
    val release = row.releaseName?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
    val topic = row.topicTitle?.takeIf {
        it.isNotBlank() && !it.equals(row.title, ignoreCase = true)
    }
    val percent = (row.progressPercent.coerceIn(0f, 1f) * 100).toInt()

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f),
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    row.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (release != null || topic != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        release?.let { label ->
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                            ) {
                                Text(
                                    label,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                )
                            }
                        }
                        topic?.let { label ->
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { row.progressPercent.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(CircleShape),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "$percent%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    buildString {
                        append(relativeTime(row.lastReadAt))
                        row.readingTimeMinutes?.takeIf { it > 0 }?.let { append(" · $it min read") }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
