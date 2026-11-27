package com.passion.knownow.ui.screens

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    Scaffold(topBar = { TopAppBar(title = { Text("About & Guide") }, navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            Text("KnowNow", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.primary)
            Text("Offline ServiceNow documentation reader", style = MaterialTheme.typography.bodyMedium)
            Text(
                "Version ${com.passion.knownow.BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(top = 4.dp),
            )

            Text("Guide", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp))
            Text("1. Discover releases and topics, then preview a topic before downloading it.", style = MaterialTheme.typography.bodyMedium)
            Text("2. Watch the queue download while you keep browsing; pause or resume any time.", style = MaterialTheme.typography.bodyMedium)
            Text("3. The Offline tab lists every page that lives on this device, with progress.", style = MaterialTheme.typography.bodyMedium)
            Text("4. Read with an editorial palette, a contents sheet, cross-links and adjustable type.", style = MaterialTheme.typography.bodyMedium)
            Text("5. Tables keep their columns: card view for phones, table view when you want to compare.", style = MaterialTheme.typography.bodyMedium)
            Text("6. Search reads the full text of every downloaded page, not just titles.", style = MaterialTheme.typography.bodyMedium)
            Text("7. Select any passage while reading to highlight it or start a note from that text.", style = MaterialTheme.typography.bodyMedium)
            Text("8. Bookmark, highlight and take notes while reading; they stay linked to the page.", style = MaterialTheme.typography.bodyMedium)

            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, "https://github.com/hemanth-jarajapu/KnowNow/blob/master/PRIVACY.md".toUri()))
            }, modifier = Modifier.padding(top = 16.dp)) {
                Text("Privacy Policy")
            }
            TextButton(onClick = {
                context.startActivity(Intent(Intent.ACTION_VIEW, "https://github.com/hemanth-jarajapu/KnowNow".toUri()))
            }) {
                Text("Source code")
            }
        }
    }
}