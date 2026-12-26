package com.cookieaistudio.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.SiteSession

/**
 * Clean warm-dark modal mirroring the user's reference screenshot:
 * Title + close X -> Single / Bulk Add pill toggle -> Name ->
 * "How to get the session credential" guide with Open Site link ->
 * Session Cookie input + Check cookie button -> collapsible Advanced Settings ->
 * Validation Model -> Priority -> Save / Cancel.
 */
@Composable
fun AddCookieModal(
    template: SiteSession,
    editing: Boolean,
    checkState: ModalCheckState,
    onDismiss: () -> Unit,
    onCheckCookie: (baseUrl: String, rawCookie: String, reqCookie: String, validationModel: String) -> Unit,
    onSaveSingle: (
        providerTitle: String,
        name: String,
        baseUrl: String,
        rawCookie: String,
        reqCookie: String,
        validationModel: String,
        priority: Int,
        chatApiUrl: String,
        imageApiUrl: String,
        videoApiUrl: String,
        curlInput: String,
        blockAds: Boolean
    ) -> Unit,
    onSaveBulk: (
        providerTitle: String,
        baseUrl: String,
        bulkRaw: String,
        reqCookie: String,
        validationModel: String,
        startPriority: Int,
        blockAds: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    var bulkMode by remember { mutableStateOf(false) }
    var advancedExpanded by remember { mutableStateOf(false) }

    var providerTitle by remember(template.id) { mutableStateOf(template.effectiveProviderTitle) }
    var name by remember(template.id) { mutableStateOf(if (editing) template.name else "main-1") }
    var baseUrl by remember(template.id) { mutableStateOf(template.baseUrl) }
    var rawCookie by remember(template.id) { mutableStateOf("") }
    var bulkRaw by remember { mutableStateOf("") }
    var requiredCookie by remember(template.id) { mutableStateOf(template.requiredCookieName) }
    var validationModel by remember(template.id) { mutableStateOf(template.validationModel) }
    var priorityText by remember(template.id) { mutableStateOf(template.priority.toString()) }
    var blockAds by remember(template.id) { mutableStateOf(template.blockAds) }

    var chatApiUrl by remember(template.id) { mutableStateOf(template.chatAdapter.endpointUrl) }
    var imageApiUrl by remember(template.id) { mutableStateOf(template.imageAdapter.endpointUrl) }
    var videoApiUrl by remember(template.id) { mutableStateOf(template.videoAdapter.submitEndpointUrl) }
    var curlInput by remember { mutableStateOf("") }

    val host = CookieParser.extractHost(baseUrl) ?: "site"
    val reqLabel = requiredCookie.ifBlank { "session" }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = InputBg,
        unfocusedContainerColor = InputBg,
        focusedBorderColor = AccentPeach,
        unfocusedBorderColor = BorderSubtle,
        focusedTextColor = TextPrimary,
        unfocusedTextColor = TextPrimary,
        cursorColor = AccentPeach
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 760.dp),
            colors = CardDefaults.cardColors(containerColor = SurfaceDark),
            border = BorderStroke(1.dp, BorderSubtle),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header: "Add Veo AI Free session cookie" + X
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (editing) "Edit $providerTitle cookie" else "Add $providerTitle session cookie",
                        color = TextPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Single | Bulk Add toggle pill
                if (!editing) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(InputBg)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PillTab(label = "Single", selected = !bulkMode) { bulkMode = false }
                        PillTab(label = "Bulk Add", selected = bulkMode) { bulkMode = true }
                    }
                }

                // Name field (Single mode)
                if (!bulkMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Name", color = TextPrimary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            placeholder = { Text("main-2", color = TextMuted) },
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                // "How to get the session credential" warm guide box
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(SurfaceElevated)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.CloudQueue,
                            contentDescription = null,
                            tint = AccentAmberSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "How to get the session credential",
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        "$providerTitle uses a browser web session instead of an API key.",
                        color = AccentAmberSoft,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        "Required cookie: $reqLabel cookie",
                        color = AccentPeach,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(CookieParser.normalizeBaseUrl(baseUrl)))
                                context.startActivity(intent)
                            }
                        }
                    ) {
                        Text(
                            buildAnnotatedString {
                                append("1. Sign in to $providerTitle in your browser. ")
                                withStyle(
                                    SpanStyle(
                                        color = AccentPeach,
                                        textDecoration = TextDecoration.Underline,
                                        fontWeight = FontWeight.Medium
                                    )
                                ) {
                                    append("Open $host")
                                }
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.width(3.dp))
                        Icon(Icons.Default.OpenInNew, contentDescription = null, tint = AccentPeach, modifier = Modifier.size(12.dp))
                    }

                    Text(
                        "2. Fast path: Cookie Editor extension → open $host tab → find $reqLabel (select all chunks if split) → Export → Copy as \"Cookie header\".",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        lineHeight = 16.sp
                    )
                    Text(
                        "3. Manual path: DevTools (F12 → Network) → open a request → copy the Cookie header value (omit the \"Cookie:\" prefix).",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        lineHeight = 16.sp
                    )
                    Text(
                        "4. Paste below and tap Check cookie. If it expires later, replace it with a fresh value.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelSmall,
                        lineHeight = 16.sp
                    )
                    Text(
                        "Treat this like a password: it can access your signed-in web account until it expires or is revoked.",
                        color = AccentAmberSoft,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Cookie Input + Check cookie button (Single or Bulk Add)
                if (bulkMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Paste Cookies (one per line or name|cookie)",
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium
                        )
                        OutlinedTextField(
                            value = bulkRaw,
                            onValueChange = { bulkRaw = it },
                            placeholder = {
                                Text(
                                    "main-1|$reqLabel=...\nmain-2|$reqLabel=...",
                                    color = TextMuted,
                                    fontFamily = FontFamily.Monospace
                                )
                            },
                            minLines = 4,
                            maxLines = 7,
                            colors = fieldColors,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "Session Cookie",
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = rawCookie,
                                onValueChange = { rawCookie = it },
                                placeholder = {
                                    Text(
                                        if (editing && template.cookies.isNotEmpty()) "(Keep existing ${template.cookies.size} cookie(s) or paste new)"
                                        else "$reqLabel=... or full Cookie header",
                                        color = TextMuted,
                                        fontSize = 12.sp
                                    )
                                },
                                singleLine = true,
                                colors = fieldColors,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    onCheckCookie(
                                        baseUrl,
                                        rawCookie.ifBlank {
                                            template.cookies.joinToString("; ") { "${it.name}=${it.value}" }
                                        },
                                        requiredCookie,
                                        validationModel
                                    )
                                },
                                enabled = !checkState.checking,
                                border = BorderStroke(1.dp, BorderSubtle),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(52.dp)
                            ) {
                                if (checkState.checking) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AccentPeach)
                                } else {
                                    Text("Check\ncookie", color = TextPrimary, fontSize = 11.sp, lineHeight = 13.sp)
                                }
                            }
                        }
                        Text(
                            "Paste the Cookie header or Cookie-Editor JSON from your signed-in session. Omit \"Cookie:\" prefix.",
                            color = TextMuted,
                            style = MaterialTheme.typography.labelSmall
                        )

                        if (checkState.message.isNotBlank()) {
                            val fg = when (checkState.ok) {
                                true -> AccentGreen
                                false -> AccentRed
                                null -> AccentAmberSoft
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(fg.copy(alpha = 0.14f))
                                    .padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(checkState.message, color = fg, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                // Collapsible Advanced Settings (keeps main dialog super clean!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { advancedExpanded = !advancedExpanded }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (advancedExpanded) Icons.Default.ExpandMore else Icons.Default.ChevronRight,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Advanced Settings",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }

                AnimatedVisibility(visible = advancedExpanded) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(InputBg)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = providerTitle,
                            onValueChange = { providerTitle = it },
                            label = { Text("Provider Name") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("Website URL") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = requiredCookie,
                            onValueChange = { requiredCookie = it },
                            label = { Text("Required Cookie Name (optional)") },
                            placeholder = { Text("e.g. wordpress_logged_in") },
                            singleLine = true,
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Hide Ads & Popups in Web Tools", color = TextPrimary, style = MaterialTheme.typography.bodySmall)
                            Switch(
                                checked = blockAds,
                                onCheckedChange = { blockAds = it },
                                colors = SwitchDefaults.colors(checkedThumbColor = AccentPeach, checkedTrackColor = AccentPeach.copy(alpha = 0.35f))
                            )
                        }
                        if (!bulkMode) {
                            Text("Optional API URLs (for direct Create tab generation):", color = AccentAmberSoft, style = MaterialTheme.typography.labelSmall)
                            OutlinedTextField(value = chatApiUrl, onValueChange = { chatApiUrl = it }, label = { Text("Chat API URL") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = imageApiUrl, onValueChange = { imageApiUrl = it }, label = { Text("Photo API URL") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = videoApiUrl, onValueChange = { videoApiUrl = it }, label = { Text("Video API URL") }, singleLine = true, colors = fieldColors, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(
                                value = curlInput,
                                onValueChange = { curlInput = it },
                                label = { Text("Or Paste cURL (auto-fills URL & headers)") },
                                minLines = 2,
                                maxLines = 4,
                                colors = fieldColors,
                                textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Validation Model
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Validation Model", color = TextPrimary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = validationModel,
                        onValueChange = { validationModel = it },
                        placeholder = { Text("e.g. meta-llama/llama-3.1-8b-instruct", color = TextMuted) },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Optional model used when verifying API endpoints. Leave blank to auto-pick.",
                        color = TextMuted,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                // Priority
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Priority", color = TextPrimary, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
                    OutlinedTextField(
                        value = priorityText,
                        onValueChange = { priorityText = it.filter { ch -> ch.isDigit() } },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        colors = fieldColors,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(2.dp))

                // Save (peach) | Cancel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            val p = priorityText.toIntOrNull()?.coerceAtLeast(1) ?: 1
                            if (bulkMode) {
                                onSaveBulk(providerTitle, baseUrl, bulkRaw, requiredCookie, validationModel, p, blockAds)
                            } else {
                                onSaveSingle(
                                    providerTitle,
                                    name,
                                    baseUrl,
                                    rawCookie,
                                    requiredCookie,
                                    validationModel,
                                    p,
                                    chatApiUrl,
                                    imageApiUrl,
                                    videoApiUrl,
                                    curlInput,
                                    blockAds
                                )
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentPeach,
                            contentColor = AccentPeachText
                        ),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(46.dp)
                    ) {
                        Text(if (bulkMode) "Save All" else "Save", fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        border = BorderStroke(1.dp, BorderSubtle),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Cancel", color = TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
private fun PillTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) AccentPeach else InputBg)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) AccentPeachText else TextSecondary,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}
