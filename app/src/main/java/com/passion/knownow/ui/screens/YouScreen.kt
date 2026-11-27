package com.passion.knownow.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.passion.knownow.ui.components.relativeTime

@Composable
fun YouScreen(
    onOpenSettings: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenOffline: () -> Unit,
    onOpenNotes: () -> Unit,
    onOpenBookmarks: () -> Unit,
    onOpenHighlights: () -> Unit,
) {
    val vm: LibraryViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    val lastRead = state.recent.firstOrNull()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text("You", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(
                    buildString {
                        append("${state.documentCount} pages · ${state.topicCount} ")
                        append(if (state.topicCount == 1) "topic" else "topics")
                        if (lastRead != null) {
                            append(" · Last read ${relativeTime(lastRead.lastReadAt)}")
                        } else {
                            append(" · No reading yet")
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SettingsGroup(title = "Reading") {
                SettingsRow(
                    icon = Icons.Filled.DownloadDone,
                    title = "Library",
                    subtitle = if (state.documentCount == 0) {
                        "Downloaded pages appear here"
                    } else {
                        "${state.documentCount} pages you can read anywhere"
                    },
                    onClick = onOpenOffline,
                    showDivider = true,
                )
                SettingsRow(
                    icon = Icons.Filled.BookmarkBorder,
                    title = "Bookmarks",
                    subtitle = if (state.bookmarkCount == 0) "Save a page from the reader" else "${state.bookmarkCount} saved pages",
                    onClick = onOpenBookmarks,
                    showDivider = true,
                )
                SettingsRow(
                    icon = Icons.AutoMirrored.Filled.StickyNote2,
                    title = "Notes",
                    subtitle = if (state.noteCount == 0) "Jot down what matters" else "${state.noteCount} note${if (state.noteCount == 1) "" else "s"}",
                    onClick = onOpenNotes,
                    showDivider = true,
                )
                SettingsRow(
                    icon = Icons.Filled.Highlight,
                    title = "Highlights",
                    subtitle = "Passages you marked",
                    onClick = onOpenHighlights,
                    showDivider = false,
                )
            }
        }

        item {
            SettingsGroup(title = "App") {
                SettingsRow(
                    icon = Icons.Filled.Palette,
                    title = "Appearance & reading",
                    subtitle = "Theme, reader palette, font size",
                    onClick = onOpenSettings,
                    showDivider = true,
                )
                SettingsRow(
                    icon = Icons.Filled.Download,
                    title = "Downloads",
                    subtitle = "Queue, pause, resume, storage",
                    onClick = onOpenDownloads,
                    showDivider = true,
                )
                SettingsRow(
                    icon = Icons.Filled.Storage,
                    title = "Storage",
                    subtitle = "Delete topics, clear caches, free space",
                    onClick = onOpenStorage,
                    showDivider = true,
                )
                SettingsRow(
                    icon = Icons.Filled.Info,
                    title = "About",
                    subtitle = "Version ${com.passion.knownow.BuildConfig.VERSION_NAME} · how KnowNow works",
                    onClick = onOpenAbout,
                    showDivider = false,
                )
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        Text(
            title.uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(content = content)
        }
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    showDivider: Boolean,
) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
        if (showDivider) {
            HorizontalDivider(
                modifier = Modifier.padding(start = 50.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
        }
    }
}
