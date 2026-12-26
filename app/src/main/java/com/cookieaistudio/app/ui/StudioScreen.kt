package com.cookieaistudio.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cookieaistudio.app.core.StudioFeedItem
import com.cookieaistudio.app.core.StudioKind
import java.io.File

/**
 * Unified inline Studio screen: pick Chat, Photo, or Video, enter one prompt,
 * and watch the result render directly in front of you in the feed.
 */
@Composable
fun StudioScreen(
    uiState: AppUiState,
    onSelectKind: (StudioKind) -> Unit,
    onGenerate: (kind: StudioKind, prompt: String, model: String, aspectRatio: String, durationSec: Int) -> Unit,
    onCancel: () -> Unit,
    onShare: (StudioFeedItem) -> Unit,
    onDelete: (StudioFeedItem) -> Unit,
    onClearFeed: () -> Unit,
    onOpenWebTools: () -> Unit,
    onToast: (String) -> Unit
) {
    val active = uiState.activeSession ?: return
    val accounts = uiState.activeProviderAccounts
    val kind = uiState.selectedKind
    var prompt by remember { mutableStateOf("") }
    var aspectRatio by remember { mutableStateOf("16:9") }
    var durationSec by remember { mutableIntStateOf(5) }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    val hasApiForKind = when (kind) {
        StudioKind.CHAT -> active.chatAdapter.endpointUrl.isNotBlank()
        StudioKind.IMAGE -> active.imageAdapter.endpointUrl.isNotBlank()
        StudioKind.VIDEO -> active.videoAdapter.submitEndpointUrl.isNotBlank()
    }

    LaunchedEffect(uiState.activeFeed.size) {
        if (uiState.activeFeed.isNotEmpty()) {
            listState.animateScrollToItem(uiState.activeFeed.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Provider & mode strip
        Surface(color = SurfaceDark) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            active.effectiveProviderTitle,
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        val enabledCount = accounts.count { it.enabled }
                        Text(
                            "${enabledCount} cookie account(s) • Priority auto-failover ready",
                            color = AccentPeach,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                    IconButton(onClick = onClearFeed, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.ClearAll, contentDescription = "Clear feed", tint = TextSecondary)
                    }
                }

                // Chat | Photo | Video pills
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioKind.entries.forEach { k ->
                        val icon = when (k) {
                            StudioKind.CHAT -> Icons.Default.ChatBubbleOutline
                            StudioKind.IMAGE -> Icons.Default.Image
                            StudioKind.VIDEO -> Icons.Default.Videocam
                        }
                        FilterChip(
                            selected = kind == k,
                            onClick = { onSelectKind(k) },
                            leadingIcon = { Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            label = { Text(k.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentPeach,
                                selectedLabelColor = AccentPeachText,
                                selectedLeadingIconColor = AccentPeachText
                            )
                        )
                    }
                }
            }
        }

        // Inline Results Feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            if (!hasApiForKind) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceElevated),
                        border = BorderStroke(1.dp, AccentPeach.copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Use ${active.effectiveProviderTitle}'s live tools directly",
                                color = TextPrimary,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "This provider uses its web page directly (no public ${kind.label.lowercase()} API URL configured). Tap below to open its ad-filtered tool page with your cookie loaded — generated photos & videos can be saved right back here!",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = onOpenWebTools,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentPeach,
                                    contentColor = AccentPeachText
                                ),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Open ${active.effectiveProviderTitle} Tools", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            if (uiState.activeFeed.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "Type a prompt below — your ${kind.label.lowercase()} result will appear right here.",
                            color = TextMuted,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            items(uiState.activeFeed, key = { it.id }) { item ->
                InlineResultCard(
                    item = item,
                    onCopy = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("result", item.textContent.ifBlank { item.prompt }))
                        onToast("Copied!")
                    },
                    onShare = { onShare(item) },
                    onDelete = { onDelete(item) },
                    onOpenWebTools = onOpenWebTools
                )
            }

            item { Spacer(Modifier.height(6.dp)) }
        }

        // Bottom prompt composer (with quick aspect/duration options for Photo & Video)
        Surface(color = SurfaceDark, tonalElevation = 4.dp) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (kind == StudioKind.IMAGE || kind == StudioKind.VIDEO) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("16:9", "9:16", "1:1").forEach { r ->
                            FilterChip(
                                selected = aspectRatio == r,
                                onClick = { aspectRatio = r },
                                label = { Text(r, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                        if (kind == StudioKind.VIDEO) {
                            Spacer(Modifier.width(4.dp))
                            listOf(5, 8).forEach { s ->
                                FilterChip(
                                    selected = durationSec == s,
                                    onClick = { durationSec = s },
                                    label = { Text("${s}s", style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = { Text("Describe your ${kind.label.lowercase()}...", color = TextMuted) },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = InputBg,
                            unfocusedContainerColor = InputBg,
                            focusedBorderColor = AccentPeach,
                            unfocusedBorderColor = BorderSubtle,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    if (uiState.isGenerating) {
                        IconButton(
                            onClick = onCancel,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(AccentRed.copy(alpha = 0.2f))
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Cancel", tint = AccentRed)
                        }
                    } else {
                        IconButton(
                            onClick = {
                                val text = prompt.trim()
                                if (text.isNotEmpty()) {
                                    prompt = ""
                                    onGenerate(kind, text, "", aspectRatio, durationSec)
                                }
                            },
                            enabled = prompt.isNotBlank(),
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (prompt.isNotBlank()) AccentPeach else SurfaceElevated)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Generate",
                                tint = if (prompt.isNotBlank()) AccentPeachText else TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineResultCard(
    item: StudioFeedItem,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onOpenWebTools: () -> Unit
) {
    val file = item.localFilePath?.let { File(it) }?.takeIf { it.exists() }
    var playingVideo by remember(item.id) { mutableStateOf(false) }

    val badgeColor = when (item.status) {
        "completed" -> AccentGreen
        "failed", "canceled" -> AccentRed
        else -> AccentPeach
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(badgeColor.copy(alpha = 0.18f))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(item.kind.label.uppercase(), color = badgeColor, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    }
                    if (item.accountUsed.isNotBlank()) {
                        Text("via ${item.accountUsed}", color = TextMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(26.dp)) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = TextMuted, modifier = Modifier.size(16.dp))
                }
            }

            // Prompt
            Text(item.prompt, color = TextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)

            // Progress
            if (item.status == "running") {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AccentPeach, trackColor = InputBg)
                Text(item.progressLabel, color = AccentAmberSoft, style = MaterialTheme.typography.labelSmall)
            }

            // Inline Chat result
            if (item.kind == StudioKind.CHAT && item.textContent.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(InputBg)
                        .padding(10.dp)
                ) {
                    Text(item.textContent, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }

            // Inline Generated Photo
            if (item.kind == StudioKind.IMAGE && file != null) {
                val bitmap = remember(file.absolutePath, file.length()) {
                    runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
                }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = item.prompt,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
            }

            // Inline Playable Video
            if (item.kind == StudioKind.VIDEO && file != null) {
                if (playingVideo) {
                    AndroidView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(BgDark),
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.fromFile(file))
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        }
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(InputBg)
                            .clickable { playingVideo = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(27.dp))
                                    .background(AccentPeach),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play video", tint = AccentPeachText, modifier = Modifier.size(30.dp))
                            }
                            Spacer(Modifier.height(8.dp))
                            Text("Tap to play video inline", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Error hint with 1-tap fallback to Web Tools
            if (item.status == "failed" && !item.errorMessage.isNullOrBlank()) {
                Text(item.errorMessage, color = AccentRed, style = MaterialTheme.typography.bodySmall)
                OutlinedButton(
                    onClick = onOpenWebTools,
                    border = BorderStroke(1.dp, AccentPeach.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null, tint = AccentPeach, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Open in Web Tools", color = AccentPeach, style = MaterialTheme.typography.labelSmall)
                }
            }

            // Action buttons
            if (item.status == "completed") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (item.kind == StudioKind.CHAT) {
                        OutlinedButton(onClick = onCopy, shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    if (file != null) {
                        Button(
                            onClick = onShare,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPeach, contentColor = AccentPeachText),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save / Share", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
