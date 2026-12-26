package com.cookieaistudio.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cookieaistudio.app.core.ChatAdapterConfig
import com.cookieaistudio.app.core.Presets
import com.cookieaistudio.app.core.ResponseMode
import com.cookieaistudio.app.core.VideoAdapterConfig

@Composable
fun AdaptersScreen(
    uiState: AppUiState,
    onSaveChatAdapter: (ChatAdapterConfig) -> Unit,
    onSaveVideoAdapter: (VideoAdapterConfig) -> Unit,
    onImportCurl: (rawCurl: String, target: String) -> Unit,
    onRunDiagnostic: (targetUrl: String) -> Unit
) {
    val session = uiState.activeSession ?: return

    var curlText by remember { mutableStateOf("") }
    var diagUrl by remember(session.id) { mutableStateOf(session.baseUrl) }

    var chatEndpoint by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.chatAdapter.endpointUrl) }
    var modelsEndpoint by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.chatAdapter.modelsEndpointUrl) }
    var chatModel by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.chatAdapter.defaultModel) }
    var chatBody by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.chatAdapter.bodyTemplate) }
    var chatJsonPath by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.chatAdapter.responseJsonPath) }
    var chatStream by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.chatAdapter.useStream) }
    var chatMode by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.chatAdapter.responseMode) }

    var videoSubmitUrl by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.videoAdapter.submitEndpointUrl) }
    var videoPollUrl by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.videoAdapter.pollEndpointTemplate) }
    var videoModel by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.videoAdapter.defaultModel) }
    var videoBody by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.videoAdapter.bodyTemplate) }
    var videoDirectPath by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.videoAdapter.directVideoUrlPath) }
    var videoJobIdPath by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.videoAdapter.jobIdPath) }
    var videoResultPath by remember(session.id, session.updatedAtEpochMs) { mutableStateOf(session.videoAdapter.resultVideoUrlPath) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }

        // Honest capabilities card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.4f)),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Info, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("How Universal Cookie Mode Works", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    Text(
                        "Every website uses its own private API format, so blind auto-calling arbitrary sites isn't possible. CookieAI Studio solves this cleanly with two real modes:\n" +
                            "1. Web Session Mode — injects your cookies directly into that site's real web UI (chat + video + video detector).\n" +
                            "2. Native Adapter Mode — paste a 'Copy as cURL' from DevTools or configure JSON templates below.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Text(
                        "No CAPTCHA/Cloudflare/auth bypasses are included. Use only your own session cookies.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentAmber
                    )
                }
            }
        }

        // cURL Importer
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, contentDescription = null, tint = AccentPurple, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Import From Browser cURL", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    Text(
                        "In DevTools Network tab, right-click any chat or video request → Copy as cURL, then paste here to auto-fill URL, headers, body, and cookies.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedTextField(
                        value = curlText,
                        onValueChange = { curlText = it },
                        label = { Text("Paste cURL Command") },
                        minLines = 3,
                        maxLines = 6,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { onImportCurl(curlText, "chat") },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                            modifier = Modifier.weight(1f)
                        ) { Text("Apply to Chat") }
                        Button(
                            onClick = { onImportCurl(curlText, "video") },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                            modifier = Modifier.weight(1f)
                        ) { Text("Apply to Video") }
                    }
                }
            }
        }

        // Connection & Cookie Diagnostics
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Cookie & Endpoint Diagnostic Test", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                    }
                    OutlinedTextField(
                        value = diagUrl,
                        onValueChange = { diagUrl = it },
                        label = { Text("Test URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { onRunDiagnostic(diagUrl) },
                        enabled = !uiState.isRunningDiagnostic,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (uiState.isRunningDiagnostic) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = BgDark)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Run Real Connection Test")
                    }

                    uiState.diagnosticReport?.let { rep ->
                        val color = if (rep.ok) AccentGreen else AccentRed
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(color.copy(alpha = 0.12f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "HTTP ${rep.statusCode ?: "ERR"} • ${rep.latencyMs}ms • Cookies sent: ${rep.cookiesSentCount}",
                                color = color,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (rep.cookieNamesSent.isNotEmpty()) {
                                Text("Matched: ${rep.cookieNamesSent.joinToString(", ")}", color = TextPrimary, style = MaterialTheme.typography.labelSmall)
                            }
                            rep.redirectedTo?.let { Text("Redirected to: $it", color = AccentAmber, style = MaterialTheme.typography.labelSmall) }
                            if (rep.looksLikeLoginWall) Text("Warning: Response looks like a login wall.", color = AccentAmber, style = MaterialTheme.typography.labelSmall)
                            if (rep.looksLikeChallenge) Text("Warning: Anti-bot / CAPTCHA challenge detected.", color = AccentAmber, style = MaterialTheme.typography.labelSmall)
                            rep.errorMessage?.let { Text("Error: $it", color = AccentRed, style = MaterialTheme.typography.labelSmall) }
                            if (rep.responsePreview.isNotBlank()) {
                                Text(
                                    rep.responsePreview.take(350),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        // Chat Adapter Config
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Chat API Adapter", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val p = Presets.openAiChatAdapter(session.baseUrl)
                            chatEndpoint = p.endpointUrl
                            modelsEndpoint = p.modelsEndpointUrl
                            chatBody = p.bodyTemplate
                            chatJsonPath = p.responseJsonPath
                            chatMode = p.responseMode
                        }) { Text("OpenAI Preset") }
                        OutlinedButton(onClick = {
                            val p = Presets.ollamaChatAdapter(session.baseUrl)
                            chatEndpoint = p.endpointUrl
                            modelsEndpoint = p.modelsEndpointUrl
                            chatModel = p.defaultModel
                            chatBody = p.bodyTemplate
                            chatJsonPath = p.responseJsonPath
                            chatMode = p.responseMode
                        }) { Text("Ollama Preset") }
                    }

                    OutlinedTextField(value = chatEndpoint, onValueChange = { chatEndpoint = it }, label = { Text("Chat Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = modelsEndpoint, onValueChange = { modelsEndpoint = it }, label = { Text("Models Endpoint URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = chatModel, onValueChange = { chatModel = it }, label = { Text("Default Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = chatBody,
                        onValueChange = { chatBody = it },
                        label = { Text("JSON Body ({{prompt}}, {{model}}, {{system}})") },
                        minLines = 2,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = chatJsonPath, onValueChange = { chatJsonPath = it }, label = { Text("Reply JSON Path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(ResponseMode.AUTO, ResponseMode.OPENAI_JSON, ResponseMode.OPENAI_SSE, ResponseMode.JSON_PATH).forEach { mode ->
                            FilterChip(selected = chatMode == mode, onClick = { chatMode = mode }, label = { Text(mode.name.replace("_", " "), style = MaterialTheme.typography.labelSmall) })
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Try SSE Streaming", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                        Switch(checked = chatStream, onCheckedChange = { chatStream = it })
                    }
                    Button(
                        onClick = {
                            onSaveChatAdapter(
                                session.chatAdapter.copy(
                                    endpointUrl = chatEndpoint.trim(),
                                    modelsEndpointUrl = modelsEndpoint.trim(),
                                    defaultModel = chatModel.trim().ifBlank { "auto" },
                                    bodyTemplate = chatBody,
                                    responseJsonPath = chatJsonPath.trim(),
                                    responseMode = chatMode,
                                    useStream = chatStream
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Chat Adapter")
                    }
                }
            }
        }

        // Video Adapter Config
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Video API Adapter", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = TextPrimary)
                    OutlinedTextField(value = videoSubmitUrl, onValueChange = { videoSubmitUrl = it }, label = { Text("Submit Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = videoPollUrl, onValueChange = { videoPollUrl = it }, label = { Text("Poll URL Template ({{job_id}})") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = videoModel, onValueChange = { videoModel = it }, label = { Text("Default Video Model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = videoBody,
                        onValueChange = { videoBody = it },
                        label = { Text("JSON Body ({{prompt}}, {{model}}, {{duration}}, {{aspect_ratio}})") },
                        minLines = 2,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = videoDirectPath, onValueChange = { videoDirectPath = it }, label = { Text("Direct URL Path") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = videoJobIdPath, onValueChange = { videoJobIdPath = it }, label = { Text("Job ID Path") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = videoResultPath, onValueChange = { videoResultPath = it }, label = { Text("Polled Result Video URL Path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(
                        onClick = {
                            onSaveVideoAdapter(
                                session.videoAdapter.copy(
                                    submitEndpointUrl = videoSubmitUrl.trim(),
                                    pollEndpointTemplate = videoPollUrl.trim(),
                                    defaultModel = videoModel.trim().ifBlank { "default-video" },
                                    bodyTemplate = videoBody,
                                    directVideoUrlPath = videoDirectPath.trim(),
                                    jobIdPath = videoJobIdPath.trim(),
                                    resultVideoUrlPath = videoResultPath.trim()
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentPurple),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save Video Adapter")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
