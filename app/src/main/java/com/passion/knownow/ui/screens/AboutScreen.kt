package com.passion.knownow.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import com.passion.knownow.ui.components.CenteredContent
import com.passion.knownow.ui.components.FormContentMaxWidth

private const val PRIVACY_URL = "https://hemanth-jarajapu.github.io/KnowNow/privacy.html"

private val steps = listOf(
    "Discover" to "Browse releases and topics, then preview a topic before committing to a download.",
    "Download" to "Queue topics in the background and keep browsing. Pause or resume at any time.",
    "Library" to "Every page on this device, grouped by release and topic.",
    "Read" to "A contents sheet, cross-links, adaptive tables and type that fits your eyes.",
    "Search" to "Full-text search across downloaded pages, with glossary-aware term expansion.",
    "Study" to "Highlight passages, start notes from a selection, and keep bookmarks tied to their pages.",
    "Offline" to "Everything you save stays on your device. No account, no ads, no analytics.",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(onBackClick: () -> Unit) {
    val context = LocalContext.current
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        CenteredContent(
            modifier = Modifier.padding(padding),
            maxWidth = FormContentMaxWidth,
        ) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Hero()
            Spacer(Modifier.height(16.dp))
            ValueChips()
            Spacer(Modifier.height(28.dp))
            Text("How it works", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Seven small steps between a question and an answer.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(18.dp))
            Steps()
            Spacer(Modifier.height(26.dp))
            Surface(
                onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, PRIVACY_URL.toUri())) },
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.primary,
            ) {
                Row(
                    Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Privacy policy",
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.primary,
                            textDecoration = TextDecoration.Underline,
                        ),
                    )
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Spacer(Modifier.height(32.dp))
        }
        }
    }
}

@Composable
private fun Hero() {
    val colors = MaterialTheme.colorScheme
    // Theme colours can be light (especially primaryContainer), so white text would wash out.
    // Blending toward black keeps the hero deep in both light and dark themes.
    fun deep(color: Color) = lerp(color, Color.Black, 0.45f)
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 176.dp)
            .background(
                Brush.linearGradient(
                    listOf(deep(colors.primary), deep(colors.tertiary), deep(colors.primaryContainer)),
                ),
                RoundedCornerShape(28.dp),
            ),
    ) {
        // Static decorative orbs: no animation, so the hero costs nothing while you read.
        Canvas(Modifier.matchParentSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.10f),
                radius = 150f,
                center = Offset(size.width - 30f, 10f),
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.07f),
                radius = 92f,
                center = Offset(size.width - 120f, size.height - 20f),
            )
        }
        Column(Modifier.padding(24.dp).align(Alignment.BottomStart)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(com.passion.knownow.R.drawable.ic_splash_icon),
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "KnowNow",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "The docs you need, even when you don't have a signal.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.88f),
            )
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.14f),
                contentColor = Color.White,
            ) {
                Text(
                    "v${com.passion.knownow.BuildConfig.VERSION_NAME}  ·  offline reader",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun ValueChips() {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("No account", "No ads", "On-device data").forEach { label ->
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
            ) {
                Row(
                    Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(7.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(label, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun Steps() {
    // One continuous rail behind all the steps. The circles are opaque and sit on top, so the
    // line runs from the first circle to the last regardless of how tall a card's text is.
    val rail = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val x = 22.dp.toPx()
                drawLine(
                    color = rail,
                    start = Offset(x, 16.dp.toPx()),
                    end = Offset(x, size.height - 16.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                )
            },
    ) {
        steps.forEachIndexed { index, (title, body) ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Box(Modifier.width(44.dp), contentAlignment = Alignment.TopCenter) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                "${index + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(12.dp))
                Surface(
                    Modifier.weight(1f),
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            body,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (index != steps.lastIndex) Spacer(Modifier.height(8.dp))
        }
    }
}
