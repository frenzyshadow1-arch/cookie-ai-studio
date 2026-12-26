package com.cookieaistudio.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cookieaistudio.app.core.ChatMessage
import com.cookieaistudio.app.core.DetectedWebMedia

@Composable
fun ChatScreen(
    uiState: AppUiState,
    onSendChat: (String) -> Unit,
    onFetchModels: () -> Unit,
    onSelectModel: (String) -> Unit,
    onClearChat: () -> Unit,
    onDetectedMedia: (List<DetectedWebMedia>) -> Unit,
    onPageNotice: (String?) -> Unit,
    onToggleDesktop: () -> Unit,
    onClearWebCookies: () -> Unit,
    onToast: (String) -> Unit,
    onGoVideoTab: () -> Unit
) {
    val session = uiState.activeSession ?: return
    var useWebMode by remember(session.id) { mutableStateOf(session.preferWebMode) }
    var prompt by remember { mutableStateOf("") }
    var debugMsg by remember { mutableStateOf<ChatMessage?>(null) }
    val listState = rememberLazyListState()
    val context = LocalContext.current

    LaunchedEffect(uiState.activeMessages.size) {
        if (uiState.activeMessages.isNotEmpty()) {
            listState.animateScrollToItem(uiState.activeMessages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Mode switcher bar
        Surface(color = SurfaceDark, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    SegmentedButton(
                        selected = !useWebMode,
                        onClick = { useWebMode = false },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("Native API", maxLines = 1) }
                    SegmentedButton(
                        selected = useWebMode,
                        onClick = { useWebMode = true },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("Web Session", maxLines = 1) }
                }
                if (!useWebMode) {
                    IconButton(onClick = onFetchModels, modifier = Modifier.size(36.dp)) {
                        if (uiState.isFetchingModels) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Fetch Models", tint = AccentCyan)
                        }
                    }
                    IconButton(onClick = onClearChat, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.ClearAll, contentDescription = "Clear Chat", tint = TextSecondary)
                    }
                }
            }
        }

        if (useWebMode) {
            WebSessionView(
                session = session,
                targetUrl = session.effectiveChatPageUrl,
                desktopMode = uiState.webDesktopMode,
                reloadToken = uiState.webReloadToken,
                pageNotice = uiState.webPageNotice,
                detectedCount = uiState.detectedWebMedia.size,
                onDetectedMedia = onDetectedMedia,
                onPageNotice = onPageNotice,
                onToggleDesktop = onToggleDesktop,
                onClearCookies = onClearWebCookies,
                onOpenDetectedSheet = onGoVideoTab,
                onStatusMessage = onToast,
                modifier = Modifier.weight(1f)
            )
        } else {
            // Model picker strip
            val modelOptions = (listOf(session.chatAdapter.defaultModel.ifBlank { "auto" }) + uiState.discoveredModels).distinct()
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(BgDark)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(modelOptions) { m ->
                    FilterChip(
                        selected = uiState.selectedModel == m,
                        onClick = { onSelectModel(m) },
                        label = { Text(m, maxLines = 1) }
                    )
                }
            }

            // Messages list
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (uiState.activeMessages.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 24.dp),
                            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                            border = BorderStroke(1.dp, BorderSubtle),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Native Cookie Chat", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TextPrimary)
                                Text(
                                    "Endpoint: ${session.chatAdapter.endpointUrl.ifBlank { "Not configured yet" }}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = AccentCyan
                                )
                                Text(
                                    "Use 'Native API' for any OpenAI-compatible or custom cURL endpoint using your session cookies. For closed websites with no API template, switch to 'Web Session' above!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }

                items(uiState.activeMessages, key = { it.id }) { msg ->
                    ChatBubble(
                        message = msg,
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("chat", msg.content))
                            onToast("Copied message.")
                        },
                        onInspect = { debugMsg = msg }
                    )
                }
                item { Spacer(Modifier.height(8.dp)) }
            }

            // Input bar
            Surface(color = SurfaceDark, tonalElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = prompt,
                        onValueChange = { prompt = it },
                        placeholder = { Text("Ask ${uiState.selectedModel}...") },
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val text = prompt.trim()
                            if (text.isNotEmpty()) {
                                prompt = ""
                                onSendChat(text)
                            }
                        },
                        enabled = !uiState.isSendingChat && prompt.isNotBlank(),
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (!uiState.isSendingChat && prompt.isNotBlank()) AccentCyan else SurfaceElevated)
                    ) {
                        if (uiState.isSendingChat) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = TextPrimary)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = BgDark)
                        }
                    }
                }
            }
        }
    }

    if (debugMsg != null) {
        val m = debugMsg!!
        AlertDialog(
            onDismissRequest = { debugMsg = null },
            title = { Text("Response Inspector") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("HTTP: ${m.httpStatus ?: "—"}  •  Latency: ${m.latencyMs ?: "—"}ms  •  Model: ${m.model}")
                    Text(
                        m.rawDebug?.ifBlank { "(no raw payload captured)" } ?: "(no raw payload captured)",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        maxLines = 18
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { debugMsg = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onCopy: () -> Unit,
    onInspect: () -> Unit
) {
    val isUser = message.role == "user"
    val isError = message.role == "error"
    val align = if (isUser) Alignment.End else Alignment.Start
    val bg = when {
        isUser -> AccentCyan.copy(alpha = 0.2f)
        isError -> AccentRed.copy(alpha = 0.16f)
        else -> SurfaceDark
    }
    val border = when {
        isUser -> AccentCyan.copy(alpha = 0.45f)
        isError -> AccentRed.copy(alpha = 0.45f)
        else -> BorderSubtle
    }

    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = align) {
        Card(
            modifier = Modifier.widthIn(max = 310.dp),
            colors = CardDefaults.cardColors(containerColor = bg),
            border = BorderStroke(1.dp, border),
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = message.content,
                    color = if (isError) AccentRed else TextPrimary,
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!isUser) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val meta = buildList {
                            if (message.model.isNotBlank()) add(message.model)
                            message.httpStatus?.let { add("HTTP $it") }
                            message.latencyMs?.let { add("${it}ms") }
                        }.joinToString(" • ")
                        Text(meta, style = MaterialTheme.typography.labelSmall, color = TextSecondary, modifier = Modifier.weight(1f, fill = false))
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Copy",
                            tint = TextSecondary,
                            modifier = Modifier
                                .size(14.dp)
                                .clickable { onCopy() }
                        )
                        if (!message.rawDebug.isNullOrBlank()) {
                            Icon(
                                Icons.Default.BugReport,
                                contentDescription = "Inspect",
                                tint = TextSecondary,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onInspect() }
                            )
                        }
                    }
                }
            }
        }
    }
}
