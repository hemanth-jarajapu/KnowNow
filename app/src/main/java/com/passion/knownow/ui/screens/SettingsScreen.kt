package com.passion.knownow.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.ContextCompat
import com.passion.knownow.ui.theme.ReaderThemeMode
import com.passion.knownow.ui.theme.ThemeMode
import com.passion.knownow.ui.theme.readerPalette

/**
 * The settings tab. Every control lives here, grouped by what it affects, so nothing is hidden
 * behind a second "Settings" screen. Only the screens that need their own space (the download
 * queue, storage and About) are opened as destinations.
 */
@Composable
fun SettingsScreen(
    padding: PaddingValues = PaddingValues(),
    onOpenDownloads: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val vm: SettingsViewModel = viewModel()
    val theme by vm.themeMode.collectAsStateWithLifecycle()
    val readerTheme by vm.readerTheme.collectAsStateWithLifecycle()
    val dynamicColor by vm.dynamicColor.collectAsStateWithLifecycle()
    val scale by vm.fontScale.collectAsStateWithLifecycle()
    val allowMetered by vm.allowMeteredDownloads.collectAsStateWithLifecycle()
    val tokenFlow by vm.gitHubToken.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    var token by remember(tokenFlow) { mutableStateOf(tokenFlow) }
    var showToken by remember { mutableStateOf(false) }
    var showClearHistory by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(message) {
        message?.let {
            android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show()
            vm.consumeMessage()
        }
    }

    var notificationsGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
        )
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notificationsGranted = granted }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .imePadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text(
                    "Settings",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Make KnowNow look and work the way you want.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SettingsCard("Appearance") {
                Text(
                    "Theme",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(ThemeMode.SYSTEM to "System", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark")
                        .forEach { (mode, label) ->
                            FilterChip(
                                selected = theme == mode,
                                onClick = { vm.setThemeMode(mode) },
                                label = { Text(label) },
                            )
                        }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    ToggleRow(
                        title = "Use wallpaper colors",
                        subtitle = "Material You palette",
                        checked = dynamicColor,
                        onChange = vm::setDynamicColor,
                    )
                }
            }
        }

        item {
            SettingsCard("Reading") {
                Text(
                    "Palette",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    "Applies to documents. You can override it per page in the reader.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReaderThemeMode.entries.chunked(2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { mode ->
                                FilterChip(
                                    selected = readerTheme == mode,
                                    onClick = { vm.setReaderTheme(mode) },
                                    label = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(readerPalette(mode, false).background)
                                            )
                                            Spacer(Modifier.size(6.dp))
                                            Text(
                                                when (mode) {
                                                    ReaderThemeMode.PAPER -> "Paper"
                                                    ReaderThemeMode.SEPIA -> "Sepia"
                                                    ReaderThemeMode.NIGHT -> "Night"
                                                }
                                            )
                                        }
                                    },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                Text(
                    "Text size · ${(scale * 100).toInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                // The slider owns its value while dragging; a slow preference write must not
                // push the thumb back under the finger.
                val sizeSlider = remember { SliderState(scale, 0, 0.85f..1.35f) }
                Slider(state = sizeSlider, onValueChange = { vm.setFontScale(it) })
            }
        }

        item {
            SettingsCard("Downloads") {
                ToggleRow(
                    title = "Download on metered networks",
                    subtitle = "Otherwise downloads wait for Wi-Fi",
                    checked = allowMetered,
                    onChange = vm::setAllowMeteredDownloads,
                )
                if (!notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Download progress notification", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Keep long downloads visible in the shade",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }) { Text("Enable") }
                    }
                }
                SettingsLinkRow(
                    icon = Icons.Filled.Download,
                    title = "Download queue",
                    subtitle = "Inspect, pause, resume or cancel a download",
                    onClick = onOpenDownloads,
                )
            }
        }

        item {
            SettingsCard("Search & history") {
                TextButton(
                    onClick = vm::rebuildSearchIndex,
                    contentPadding = PaddingValues(0.dp),
                ) { Text("Rebuild search index") }
                TextButton(
                    onClick = { showClearHistory = true },
                    contentPadding = PaddingValues(0.dp),
                ) { Text("Clear reading history") }
                Text(
                    "Rebuild the index after a large download. Clearing history resets resume " +
                        "positions but keeps bookmarks, notes and highlights.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            SettingsCard("Storage") {
                SettingsLinkRow(
                    icon = Icons.Filled.Storage,
                    title = "Manage storage",
                    subtitle = "Delete topics, clear caches, free space",
                    onClick = onOpenStorage,
                )
            }
        }

        item {
            SettingsCard("GitHub connection") {
                Text(
                    "Optional. Raises catalogue rate limits and lets private requests use your quota.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("Personal access token") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    singleLine = true,
                    visualTransformation = if (showToken) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        IconButton(onClick = { showToken = !showToken }) {
                            Icon(
                                if (showToken) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (showToken) "Hide token" else "Show token",
                            )
                        }
                    },
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = {
                        vm.saveGitHubToken(token)
                        android.widget.Toast.makeText(context, "Token saved", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Text("Save token") }
                    TextButton(onClick = {
                        token = ""
                        vm.saveGitHubToken("")
                        android.widget.Toast.makeText(context, "Token cleared", android.widget.Toast.LENGTH_SHORT).show()
                    }) { Text("Clear") }
                }
                TextButton(
                    onClick = { uriHandler.openUri("https://github.com/settings/tokens?type=beta") },
                    contentPadding = PaddingValues(0.dp),
                ) { Text("Create a read-only fine-grained token") }
            }
        }

        item {
            SettingsCard("About") {
                SettingsLinkRow(
                    icon = Icons.Filled.Info,
                    title = "About ${com.passion.knownow.BuildConfig.VERSION_NAME}",
                    subtitle = "How KnowNow works",
                    onClick = onOpenAbout,
                )
            }
        }
    }

    if (showClearHistory) {
        AlertDialog(
            onDismissRequest = { showClearHistory = false },
            title = { Text("Clear reading history?") },
            text = {
                Text("Resume positions and “recently read” will be removed. Bookmarks, notes and highlights stay.")
            },
            confirmButton = {
                TextButton(onClick = {
                    showClearHistory = false
                    vm.clearReadingHistory()
                }) { Text("Clear") }
            },
            dismissButton = { TextButton(onClick = { showClearHistory = false }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingsCard(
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
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun ToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun SettingsLinkRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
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
}
