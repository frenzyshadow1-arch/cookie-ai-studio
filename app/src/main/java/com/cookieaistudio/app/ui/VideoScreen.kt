package com.cookieaistudio.app.ui

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cookieaistudio.app.core.DetectedWebMedia
import com.cookieaistudio.app.core.VideoGenerationItem
import java.io.File

@Composable
fun VideoScreen(
    uiState: AppUiState,
    onGenerateVideo: (prompt: String, model: String, aspectRatio: String, durationSec: Int) -> Unit,
    onCancelVideo: () -> Unit,
    onSaveDetectedMedia: (DetectedWebMedia) -> Unit,
    onShareVideo: (VideoGenerationItem) -> Unit,
    onDeleteVideo: (VideoGenerationItem) -> Unit,
    onDetectedMedia: (List<DetectedWebMedia>) -> Unit,
    onPageNotice: (String?) -> Unit,
    onToggleDesktop: () -> Unit,
    onClearWebCookies: () -> Unit,
    onToast: (String) -> Unit
) {
    val session = uiState.activeSession ?: return
    var tabMode by remember(session.id) { mutableIntStateOf(if (session.preferWebMode) 1 else 0) }
    var prompt by remember { mutableStateOf("") }
    var model by remember(session.id) { mutableStateOf(session.videoAdapter.defaultModel.ifBlank { "video-v1" }) }
    var aspectRatio by remember { mutableStateOf("16:9") }
    var durationSec by remember { mutableIntStateOf(5) }
    var playingItem by remember { mutableStateOf<VideoGenerationItem?>(null) }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = SurfaceDark, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = tabMode == 0,
                        onClick = { tabMode = 0 },
                        shape = SegmentedButtonDefaults.itemShape(0, 3)
                    ) { Text("Native API", maxLines = 1) }
                    SegmentedButton(
                        selected = tabMode == 1,
                        onClick = { tabMode = 1 },
                        shape = SegmentedButtonDefaults.itemShape(1, 3)
                    ) { Text("Web Studio", maxLines = 1) }
                    SegmentedButton(
                        selected = tabMode == 2,
                        onClick = { tabMode = 2 },
                        shape = SegmentedButtonDefaults.itemShape(2, 3)
                    ) { Text("Library (${uiState.activeVideos.size})", maxLines = 1) }
                }
            }
        }

        when (tabMode) {
            1 -> {
                WebSessionView(
                    session = session,
                    targetUrl = session.effectiveVideoPageUrl,
                    desktopMode = uiState.webDesktopMode,
                    reloadToken = uiState.webReloadToken,
                    pageNotice = uiState.webPageNotice,
                    detectedCount = uiState.detectedWebMedia.size,
                    onDetectedMedia = onDetectedMedia,
                    onPageNotice = onPageNotice,
                    onToggleDesktop = onToggleDesktop,
                    onClearCookies = onClearWebCookies,
                    onOpenDetectedSheet = { tabMode = 2 },
                    onStatusMessage = onToast,
                    modifier = Modifier.weight(1f)
                )
            }
            2 -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(6.dp)) }

                    if (uiState.detectedWebMedia.isNotEmpty()) {
                        item {
                            Text(
                                "Detected From Web Session (${uiState.detectedWebMedia.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = AccentGreen,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        items(uiState.detectedWebMedia, key = { it.url }) { media ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                                border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.4f)),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(media.label.ifBlank { "Web Video" }, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                                        Text(media.url, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    IconButton(onClick = { onSaveDetectedMedia(media) }) {
                                        Icon(Icons.Default.Download, contentDescription = "Save video", tint = AccentGreen)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            "Saved & Generated Videos (${uiState.activeVideos.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (uiState.activeVideos.isEmpty()) {
                        item {
                            Text(
                                "No videos yet. Generate via Native API or scan a generated <video> inside Web Studio.",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    items(uiState.activeVideos, key = { it.id }) { item ->
                        VideoItemCard(
                            item = item,
                            onPlay = { playingItem = item },
                            onShare = { onShareVideo(item) },
                            onDelete = { onDeleteVideo(item) }
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
            else -> {
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { Spacer(Modifier.height(6.dp)) }

                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                            border = BorderStroke(1.dp, BorderSubtle),
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Native Video Generator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text(
                                    "Submit: ${session.videoAdapter.submitEndpointUrl.ifBlank { "Not configured" }}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = AccentPurple,
                                    maxLines = 2
                                )

                                OutlinedTextField(
                                    value = prompt,
                                    onValueChange = { prompt = it },
                                    label = { Text("Video Prompt") },
                                    placeholder = { Text("A cinematic drone shot over neon Mumbai streets in light rain...") },
                                    minLines = 3,
                                    maxLines = 6,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = model,
                                    onValueChange = { model = it },
                                    label = { Text("Video Model") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text("Aspect Ratio", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("16:9", "9:16", "1:1", "4:3").forEach { ratio ->
                                        FilterChip(
                                            selected = aspectRatio == ratio,
                                            onClick = { aspectRatio = ratio },
                                            label = { Text(ratio) }
                                        )
                                    }
                                }

                                Text("Duration", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(4, 5, 8, 10).forEach { sec ->
                                        FilterChip(
                                            selected = durationSec == sec,
                                            onClick = { durationSec = sec },
                                            label = { Text("${sec}s") }
                                        )
                                    }
                                }

                                if (uiState.isGeneratingVideo) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AccentPurple)
                                    OutlinedButton(
                                        onClick = onCancelVideo,
                                        modifier = Modifier.fillMaxWidth(),
                                        border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.6f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentRed)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Cancel Polling")
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            onGenerateVideo(prompt, model, aspectRatio, durationSec)
                                        },
                                        enabled = prompt.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Icon(Icons.Default.MovieCreation, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Generate Video")
                                    }
                                }
                            }
                        }
                    }

                    items(uiState.activeVideos.take(5), key = { it.id }) { item ->
                        VideoItemCard(
                            item = item,
                            onPlay = { playingItem = item },
                            onShare = { onShareVideo(item) },
                            onDelete = { onDeleteVideo(item) }
                        )
                    }
                    item { Spacer(Modifier.height(16.dp)) }
                }
            }
        }
    }

    if (playingItem != null) {
        val item = playingItem!!
        val file = item.localFilePath?.let { File(it) }?.takeIf { it.exists() }
        AlertDialog(
            onDismissRequest = { playingItem = null },
            title = { Text("Video Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (file != null) {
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
                        Text("Local video file is missing.", color = AccentRed)
                    }
                    Text(item.prompt, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            },
            confirmButton = {
                TextButton(onClick = { onShareVideo(item) }) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { playingItem = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun VideoItemCard(
    item: VideoGenerationItem,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val badgeColor = when (item.status) {
        "completed" -> AccentGreen
        "failed", "canceled" -> AccentRed
        else -> AccentAmber
    }
    Card(
        colors = CardDefaults.cardColors(containerColor = SurfaceDark),
        border = BorderStroke(1.dp, BorderSubtle),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(badgeColor.copy(alpha = 0.2f))
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(item.status.uppercase(), style = MaterialTheme.typography.labelSmall, color = badgeColor, fontWeight = FontWeight.Bold)
                }
                Text("${item.aspectRatio} • ${item.durationSec}s • ${item.model}", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
            Text(item.prompt, style = MaterialTheme.typography.bodyMedium, color = TextPrimary, maxLines = 3)
            if (item.progressLabel.isNotBlank()) {
                Text(item.progressLabel, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            if (!item.errorMessage.isNullOrBlank()) {
                Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = AccentRed)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (item.status == "completed" && !item.localFilePath.isNullOrBlank()) {
                    Button(onClick = onPlay, colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Play")
                    }
                    OutlinedButton(onClick = onShare) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Share")
                    }
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete", tint = AccentRed.copy(alpha = 0.85f))
                }
            }
        }
    }
}
