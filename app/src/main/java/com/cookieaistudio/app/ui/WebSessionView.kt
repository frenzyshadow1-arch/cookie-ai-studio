package com.cookieaistudio.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cookieaistudio.app.core.AdFilter
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.DetectedWebMedia
import com.cookieaistudio.app.core.SiteSession
import com.cookieaistudio.app.core.VideoDetectorScripts
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import java.io.ByteArrayInputStream

/**
 * Clean distraction-free Web Tools viewer with:
 * - Domain-scoped session cookie injection
 * - Quick Tool Links strip (e.g., Veo Video, Photo to Video, All Tools, Home)
 * - Clean View Ad/Popup Blocker (blocks third-party ad/tracker domains & popup windows)
 * - Inline Captured Results sheet (spots generated photos & videos on the page!)
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebSessionView(
    session: SiteSession,
    targetUrl: String,
    desktopMode: Boolean,
    blockAds: Boolean,
    blockedAdsCount: Int,
    reloadToken: Int,
    pageNotice: String?,
    detectedMedia: List<DetectedWebMedia>,
    onSelectToolUrl: (String) -> Unit,
    onDetectedMedia: (List<DetectedWebMedia>) -> Unit,
    onSaveCapturedMedia: (DetectedWebMedia) -> Unit,
    onPageNotice: (String?) -> Unit,
    onAdBlocked: () -> Unit,
    onToggleDesktop: () -> Unit,
    onToggleBlockAds: () -> Unit,
    onClearCookies: () -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var currentUrl by remember(targetUrl) { mutableStateOf(CookieParser.normalizeBaseUrl(targetUrl)) }
    var promptDraft by remember { mutableStateOf("") }
    var lastLoadedKey by remember { mutableStateOf("") }
    var showMediaSheet by remember { mutableStateOf(false) }
    val gson = remember { Gson() }

    Column(modifier = modifier.fillMaxSize()) {
        // Quick Tool Links strip (e.g. Veo Video, Photo to Video, All Tools, Home)
        if (session.toolLinks.isNotEmpty()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SurfaceDark)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(session.toolLinks) { tool ->
                    val selected = currentUrl.trimEnd('/') == tool.url.trimEnd('/')
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectToolUrl(tool.url) },
                        label = { Text(tool.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentPeach,
                            selectedLabelColor = AccentPeachText
                        )
                    )
                }
            }
        }

        // Toolbar with Clean View Shield, Scan Results, Desktop Toggle
        Surface(color = SurfaceDark) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { webViewRef?.goBack() }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                IconButton(onClick = { webViewRef?.reload() }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.Refresh, contentDescription = "Reload", tint = TextPrimary)
                }
                Text(
                    text = CookieParser.extractHost(currentUrl) ?: currentUrl,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                )
                IconButton(onClick = onToggleBlockAds, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = "Toggle ad/popup filter",
                        tint = if (blockAds) AccentGreen else TextMuted
                    )
                }
                if (blockAds && blockedAdsCount > 0) {
                    Text(
                        "$blockedAdsCount",
                        color = AccentGreen,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onToggleDesktop, modifier = Modifier.size(34.dp)) {
                    Icon(
                        if (desktopMode) Icons.Default.Computer else Icons.Default.PhoneAndroid,
                        contentDescription = "Desktop Mode",
                        tint = if (desktopMode) AccentPeach else TextSecondary
                    )
                }
                IconButton(
                    onClick = {
                        webViewRef?.evaluateJavascript(VideoDetectorScripts.DETECT_VIDEOS_JS) { raw ->
                            val parsed = parseDetectedMedia(raw, gson)
                            if (parsed.isNotEmpty()) {
                                onDetectedMedia(parsed)
                                showMediaSheet = true
                            } else {
                                onStatusMessage("No generated photos or videos detected on this page yet.")
                            }
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.VideoLibrary,
                        contentDescription = "Capture generated photos/videos",
                        tint = if (detectedMedia.isNotEmpty()) AccentPeach else TextSecondary
                    )
                }
                IconButton(onClick = onClearCookies, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear cookies", tint = AccentAmberSoft)
                }
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = AccentPeach,
                trackColor = BgDark
            )
        }

        if (!pageNotice.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AccentAmberSoft.copy(alpha = 0.14f))
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(pageNotice, color = AccentAmberSoft, style = MaterialTheme.typography.labelSmall)
            }
        }

        // Embedded WebView
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val loadKey = "${session.id}|$targetUrl|$desktopMode|$blockAds|$reloadToken"
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.setSupportMultipleWindows(true)
                        settings.javaScriptCanOpenWindowsAutomatically = false
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false

                        val cm = CookieManager.getInstance()
                        cm.setAcceptCookie(true)
                        cm.setAcceptThirdPartyCookies(this, true)

                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                progress = newProgress
                            }

                            override fun onCreateWindow(
                                view: WebView?,
                                isDialog: Boolean,
                                isUserGesture: Boolean,
                                resultMsg: Message?
                            ): Boolean {
                                // Block unwanted popup windows when Clean View ad filter is active
                                if (blockAds) {
                                    onAdBlocked()
                                    return false
                                }
                                return super.onCreateWindow(view, isDialog, isUserGesture, resultMsg)
                            }
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean {
                                val reqUrl = request?.url?.toString().orEmpty()
                                if (blockAds && AdFilter.shouldBlockUrl(reqUrl, currentUrl)) {
                                    onAdBlocked()
                                    return true
                                }
                                return false
                            }

                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val reqUrl = request?.url?.toString().orEmpty()
                                if (blockAds && AdFilter.shouldBlockUrl(reqUrl, currentUrl)) {
                                    onAdBlocked()
                                    return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                                }
                                return super.shouldInterceptRequest(view, request)
                            }

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                if (blockAds) {
                                    view?.evaluateJavascript(AdFilter.CLEAN_VIEW_JS, null)
                                }
                                view?.evaluateJavascript(VideoDetectorScripts.CHECK_PAGE_STATUS_JS) { raw ->
                                    onPageNotice(parsePageStatusNotice(raw))
                                }
                                view?.evaluateJavascript(VideoDetectorScripts.DETECT_VIDEOS_JS) { raw ->
                                    val parsed = parseDetectedMedia(raw, gson)
                                    if (parsed.isNotEmpty()) onDetectedMedia(parsed)
                                }
                            }
                        }
                        webViewRef = this
                    }
                },
                update = { wv ->
                    val defaultUa = WebSettings.getDefaultUserAgent(wv.context)
                    wv.settings.userAgentString = when {
                        session.userAgent.isNotBlank() -> session.userAgent
                        desktopMode -> "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
                        else -> defaultUa
                    }

                    if (lastLoadedKey != loadKey) {
                        lastLoadedKey = loadKey
                        val normalized = CookieParser.normalizeBaseUrl(targetUrl)
                        if (normalized.isNotBlank()) {
                            injectCookiesIntoWebView(session, normalized)
                            wv.loadUrl(normalized)
                        }
                    }
                }
            )
        }

        // Quick prompt bar
        Surface(color = SurfaceDark) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it },
                    placeholder = { Text("Type prompt for active tool...", color = TextMuted, style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = InputBg,
                        unfocusedContainerColor = InputBg,
                        focusedBorderColor = AccentPeach,
                        unfocusedBorderColor = BorderSubtle,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val text = promptDraft.trim()
                        if (text.isEmpty()) return@Button
                        val js = VideoDetectorScripts.buildFillPromptJs(text, autoSubmit = true)
                        webViewRef?.evaluateJavascript(js) { raw ->
                            when {
                                raw?.contains("SUBMITTED") == true || raw?.contains("ENTER_SENT") == true -> {
                                    promptDraft = ""
                                    onStatusMessage("Prompt sent to tool!")
                                }
                                raw?.contains("NO_INPUT") == true -> {
                                    onStatusMessage("Tap inside the site's prompt box directly.")
                                }
                                else -> onStatusMessage("Prompt filled — tap Generate on the page.")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AccentPeach, contentColor = AccentPeachText),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Send", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showMediaSheet) {
        AlertDialog(
            onDismissRequest = { showMediaSheet = false },
            containerColor = SurfaceDark,
            title = { Text("Captured Photos & Videos (${detectedMedia.size})", color = TextPrimary) },
            text = {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(detectedMedia, key = { it.url }) { media ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = InputBg),
                            border = BorderStroke(1.dp, BorderSubtle),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${if (media.isImage) "PHOTO" else "VIDEO"} • ${media.label}",
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(media.url, color = TextSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                                IconButton(onClick = {
                                    onSaveCapturedMedia(media)
                                    showMediaSheet = false
                                }) {
                                    Icon(Icons.Default.Download, contentDescription = "Save to Create feed", tint = AccentPeach)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMediaSheet = false }) { Text("Close", color = AccentPeach) }
            }
        )
    }
}

private fun injectCookiesIntoWebView(session: SiteSession, targetUrl: String) {
    val cm = CookieManager.getInstance()
    val matched = CookieParser.matchingCookies(session.cookies, targetUrl)
    val baseOrigin = CookieParser.normalizeBaseUrl(targetUrl)

    val unbound = session.cookies.filter { !it.isExpired() && it.domain.isBlank() }
    val scoped = (matched + unbound).distinctBy { "${it.domain}|${it.path}|${it.name}" }
    scoped.forEach { cookie ->
        val domainClean = cookie.domain.trim().removePrefix(".")
        val cookieUrl = if (domainClean.isNotEmpty()) {
            val scheme = if (cookie.secure) "https" else "http"
            "$scheme://$domainClean"
        } else {
            baseOrigin
        }
        if (cookieUrl.isNotBlank()) {
            cm.setCookie(cookieUrl, cookie.toSetCookieHeader())
        }
    }
    cm.flush()
}

private fun parseDetectedMedia(rawEval: String?, gson: Gson): List<DetectedWebMedia> {
    if (rawEval.isNullOrBlank() || rawEval == "null") return emptyList()
    return runCatching {
        val unwrapped = JsonParser.parseString(rawEval).asString
        val type = object : TypeToken<List<DetectedWebMedia>>() {}.type
        gson.fromJson<List<DetectedWebMedia>>(unwrapped, type).orEmpty()
    }.getOrDefault(emptyList())
}

private fun parsePageStatusNotice(rawEval: String?): String? {
    if (rawEval.isNullOrBlank() || rawEval == "null") return null
    return runCatching {
        val unwrapped = JsonParser.parseString(rawEval).asString
        val obj = JsonParser.parseString(unwrapped).asJsonObject
        val challenge = obj.get("challengeLike")?.asBoolean ?: false
        val login = obj.get("loginLike")?.asBoolean ?: false
        when {
            challenge -> "Verification / CAPTCHA shown — complete it normally (this app does not bypass verification checks)."
            login -> "Page looks like a login screen. Check your cookie or refresh it."
            else -> null
        }
    }.getOrNull()
}
