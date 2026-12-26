package com.cookieaistudio.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.cookieaistudio.app.core.CookieParseResult
import com.cookieaistudio.app.core.ParsedCookie
import com.cookieaistudio.app.core.SiteSession

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionsScreen(
    uiState: AppUiState,
    onPreviewCookies: (raw: String, url: String) -> Unit,
    onSaveSession: (
        name: String,
        baseUrl: String,
        chatUrl: String,
        videoUrl: String,
        rawCookies: String,
        preferWebMode: Boolean,
        editId: String?
    ) -> Unit,
    onSelectSession: (String) -> Unit,
    onDeleteSession: (String) -> Unit,
    onOpenChatTab: () -> Unit,
    onWipeAll: () -> Unit
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var baseUrl by remember { mutableStateOf("https://") }
    var chatUrl by remember { mutableStateOf("") }
    var videoUrl by remember { mutableStateOf("") }
    var rawCookies by remember { mutableStateOf("") }
    var preferWebMode by remember { mutableStateOf(true) }

    val preview: CookieParseResult? = uiState.lastCookiePreview
    val active = uiState.activeSession

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }

        // Hero status card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, BorderSubtle),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Lock, contentDescription = null, tint = AccentGreen, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "On-Device Encrypted Cookie Vault",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Paste cookies in JSON (Cookie-Editor), Netscape cookies.txt, Set-Cookie, raw Cookie header, or cURL format. Cookies stay AES-256 encrypted on this phone and are only sent to matching domains.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Import / Edit Session form
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                border = BorderStroke(1.dp, if (editingId != null) AccentCyan else BorderSubtle),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (editingId != null) "Edit Session" else "Add New Web Session",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                        if (editingId != null) {
                            OutlinedButton(onClick = {
                                editingId = null
                                name = ""
                                baseUrl = "https://"
                                chatUrl = ""
                                videoUrl = ""
                                rawCookies = ""
                            }) { Text("New") }
                        }
                    }

                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Session Name (e.g. My AI Site)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = baseUrl,
                        onValueChange = { baseUrl = it },
                        label = { Text("Site URL (required)") },
                        placeholder = { Text("https://your-ai-site.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = chatUrl,
                            onValueChange = { chatUrl = it },
                            label = { Text("Chat Page URL") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = videoUrl,
                            onValueChange = { videoUrl = it },
                            label = { Text("Video Page URL") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = rawCookies,
                        onValueChange = {
                            rawCookies = it
                            if (it.length > 4) onPreviewCookies(it, baseUrl)
                        },
                        label = { Text("Paste Session Cookies or cURL") },
                        placeholder = { Text("session=abc123; token=xyz  OR  [{...}]  OR  cookies.txt") },
                        minLines = 4,
                        maxLines = 8,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (preview != null && rawCookies.isNotBlank()) {
                        CookiePreviewBanner(preview)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Default to Universal Web Mode", color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Turn off to open Native API Chat/Video first",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(checked = preferWebMode, onCheckedChange = { preferWebMode = it })
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onPreviewCookies(rawCookies, baseUrl) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Cookie, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Parse")
                        }
                        Button(
                            onClick = {
                                onSaveSession(name, baseUrl, chatUrl, videoUrl, rawCookies, preferWebMode, editingId)
                                editingId = null
                                rawCookies = ""
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                            modifier = Modifier.weight(1.4f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(if (editingId != null) "Update" else "Save Session")
                        }
                    }
                }
            }
        }

        // Saved sessions list
        item {
            Text(
                "Saved Sessions (${uiState.sessions.size})",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(uiState.sessions, key = { it.id }) { session ->
            val isSelected = session.id == active?.id
            SessionCard(
                session = session,
                isSelected = isSelected,
                onSelect = {
                    onSelectSession(session.id)
                    onOpenChatTab()
                },
                onEdit = {
                    editingId = session.id
                    name = session.name
                    baseUrl = session.baseUrl
                    chatUrl = session.chatPageUrl
                    videoUrl = session.videoPageUrl
                    preferWebMode = session.preferWebMode
                    rawCookies = ""
                },
                onDelete = { onDeleteSession(session.id) }
            )
        }

        // Active session cookies inspector
        if (active != null && active.cookies.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SurfaceDark),
                    border = BorderStroke(1.dp, BorderSubtle),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            "Cookies in '${active.name}' (${active.cookies.size})",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            active.cookies.take(24).forEach { cookie ->
                                CookieChip(cookie)
                            }
                        }
                    }
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onWipeAll,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                border = BorderStroke(1.dp, AccentRed.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentRed)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Wipe All Stored Cookies & History")
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun CookiePreviewBanner(preview: CookieParseResult) {
    val bg = if (preview.cookies.isEmpty()) AccentRed.copy(alpha = 0.14f) else AccentGreen.copy(alpha = 0.14f)
    val fg = if (preview.cookies.isEmpty()) AccentRed else AccentGreen
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (preview.cookies.isEmpty()) Icons.Default.Warning else Icons.Default.CheckCircle,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "${preview.format.label}: ${preview.cookies.size} cookie(s) detected" +
                    if (preview.expiredCount > 0) " (${preview.expiredCount} expired)" else "",
                color = fg,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium
            )
        }
        preview.warnings.forEach { w ->
            Text("• $w", color = AccentAmber, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun SessionCard(
    session: SiteSession,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelect() },
        colors = CardDefaults.cardColors(containerColor = if (isSelected) SurfaceElevated else SurfaceDark),
        border = BorderStroke(1.dp, if (isSelected) AccentCyan else BorderSubtle),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        session.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(AccentCyan.copy(alpha = 0.2f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text("ACTIVE", style = MaterialTheme.typography.labelSmall, color = AccentCyan)
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(session.baseUrl, style = MaterialTheme.typography.bodySmall, color = TextSecondary, maxLines = 1)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${session.activeCookieCount()} active cookie(s) • ${if (session.preferWebMode) "Web Mode" else "API Adapter Mode"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (session.activeCookieCount() > 0) AccentGreen else AccentAmber
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = "Edit session", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete session", tint = AccentRed.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun CookieChip(cookie: ParsedCookie) {
    val expired = cookie.isExpired()
    val isAuth = cookie.looksLikeAuthCookie()
    val bg = when {
        expired -> AccentRed.copy(alpha = 0.16f)
        isAuth -> AccentPurple.copy(alpha = 0.2f)
        else -> SurfaceElevated
    }
    val fg = when {
        expired -> AccentRed
        isAuth -> AccentPurple
        else -> TextSecondary
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        val flags = buildList {
            if (cookie.httpOnly) add("H")
            if (cookie.secure) add("S")
            if (expired) add("EXP")
        }.joinToString("")
        Text(
            text = if (flags.isNotEmpty()) "${cookie.name} [$flags]" else cookie.name,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
            color = fg
        )
    }
}
