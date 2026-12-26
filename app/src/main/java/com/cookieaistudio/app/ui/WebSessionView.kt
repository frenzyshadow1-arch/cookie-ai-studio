package com.cookieaistudio.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.DetectedWebMedia
import com.cookieaistudio.app.core.SiteSession
import com.cookieaistudio.app.core.VideoDetectorScripts
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken

/**
 * Injects the active session's cookies cleanly into Android's CookieManager before loading
 * the target URL. Provides:
 * - Non-bypassing prompt fill/send composer bar
 * - Passive <video> detector button
 * - Clear login/verification notice banner
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebSessionView(
    session: SiteSession,
    targetUrl: String,
    desktopMode: Boolean,
    reloadToken: Int,
    pageNotice: String?,
    detectedCount: Int,
    onDetectedMedia: (List<DetectedWebMedia>) -> Unit,
    onPageNotice: (String?) -> Unit,
    onToggleDesktop: () -> Unit,
    onClearCookies: () -> Unit,
    onOpenDetectedSheet: () -> Unit,
    onStatusMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var progress by remember { mutableIntStateOf(0) }
    var currentUrl by remember(targetUrl) { mutableStateOf(CookieParser.normalizeBaseUrl(targetUrl)) }
    var promptDraft by remember { mutableStateOf("") }
    var lastLoadedKey by remember { mutableStateOf("") }
    val gson = remember { Gson() }

    Column(modifier = modifier.fillMaxSize()) {
        // Compact browser toolbar
        Surface(color = SurfaceDark, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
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
                        .padding(horizontal = 6.dp)
                )
                IconButton(onClick = onToggleDesktop, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = if (desktopMode) Icons.Default.Computer else Icons.Default.PhoneAndroid,
                        contentDescription = "Toggle Desktop User Agent",
                        tint = if (desktopMode) AccentCyan else TextSecondary
                    )
                }
                IconButton(
                    onClick = {
                        webViewRef?.evaluateJavascript(VideoDetectorScripts.DETECT_VIDEOS_JS) { raw ->
                            val parsed = parseDetectedMedia(raw, gson)
                            if (parsed.isNotEmpty()) {
                                onDetectedMedia(parsed)
                                onOpenDetectedSheet()
                            } else {
                                onStatusMessage("No <video> or MP4 links found on this page yet.")
                            }
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        Icons.Default.VideoLibrary,
                        contentDescription = "Scan videos",
                        tint = if (detectedCount > 0) AccentGreen else TextSecondary
                    )
                }
                IconButton(onClick = onClearCookies, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Default.DeleteSweep, contentDescription = "Clear WebView cookies", tint = AccentAmber)
                }
            }
        }

        if (progress in 1..99) {
            LinearProgressIndicator(
                progress = { progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = AccentCyan,
                trackColor = BgDark
            )
        }

        if (!pageNotice.isNullOrBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AccentAmber.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = pageNotice,
                    color = AccentAmber,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // Embedded WebView with session cookies injected
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val loadKey = "${session.id}|$targetUrl|$desktopMode|$reloadToken"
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
                        settings.databaseEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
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
                        }

                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): Boolean = false

                            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                if (!url.isNullOrBlank()) currentUrl = url
                                view?.evaluateJavascript(VideoDetectorScripts.CHECK_PAGE_STATUS_JS) { raw ->
                                    val notice = parsePageStatusNotice(raw)
                                    onPageNotice(notice)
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

        // Quick prompt helper bar for sending typed text into the visible web composer
        Surface(color = SurfaceDark, tonalElevation = 4.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it },
                    placeholder = { Text("Paste prompt to active web box...", style = MaterialTheme.typography.bodySmall) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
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
                                    onStatusMessage("Prompt sent to web page.")
                                }
                                raw?.contains("NO_INPUT") == true -> {
                                    onStatusMessage("No visible prompt box found on this page.")
                                }
                                else -> {
                                    onStatusMessage("Prompt filled — review and press Send on the page.")
                                }
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan)
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send to page", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Send")
                }
            }
        }
    }
}

private fun injectCookiesIntoWebView(session: SiteSession, targetUrl: String) {
    val cm = CookieManager.getInstance()
    val matched = CookieParser.matchingCookies(session.cookies, targetUrl)
    val baseOrigin = CookieParser.normalizeBaseUrl(targetUrl)

    // Inject only cookies matching the target domain (or blank-domain cookies assigned to this session URL).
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
            challenge -> "Verification / CAPTCHA detected. This app never bypasses checks — complete verification normally or use an API key."
            login -> "Page looks like a login screen. Cookies may be expired, missing HttpOnly cookies, or bound to a different domain."
            else -> null
        }
    }.getOrNull()
}
