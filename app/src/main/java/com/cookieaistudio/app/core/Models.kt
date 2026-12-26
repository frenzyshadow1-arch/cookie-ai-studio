package com.cookieaistudio.app.core

import java.util.UUID

data class ToolLink(
    val label: String,
    val url: String
)

data class ParsedCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/",
    val expiresAtEpochSec: Long? = null,
    val secure: Boolean = true,
    val httpOnly: Boolean = false,
    val sameSite: String? = null,
    val hostOnly: Boolean = false
) {
    fun isExpired(nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean {
        val exp = expiresAtEpochSec ?: return false
        return exp > 0L && exp <= nowEpochSec
    }

    fun looksLikeAuthCookie(): Boolean {
        val lower = name.lowercase()
        val keywords = listOf(
            "session", "sess", "token", "auth", "jwt", "sid", "ssid",
            "login", "user", "access", "refresh", "csrf", "xsrf", "bearer",
            "connect.sid", "next-auth", "__secure-", "__host-", "clerk",
            "supabase", "firebase", "id_token", "remember", "wordpress_logged_in"
        )
        return keywords.any { lower.contains(it) }
    }

    fun toSetCookieHeader(): String {
        val parts = mutableListOf("$name=$value")
        val cleanDomain = domain.trim().removePrefix(".")
        if (cleanDomain.isNotEmpty() && !hostOnly) {
            parts.add("Domain=$cleanDomain")
        }
        parts.add("Path=${path.ifBlank { "/" }}")
        if (expiresAtEpochSec != null && expiresAtEpochSec > 0L) {
            val delta = expiresAtEpochSec - (System.currentTimeMillis() / 1000L)
            if (delta > 0) parts.add("Max-Age=$delta")
        }
        if (secure) parts.add("Secure")
        if (httpOnly) parts.add("HttpOnly")
        if (!sameSite.isNullOrBlank()) parts.add("SameSite=$sameSite")
        return parts.joinToString("; ")
    }
}

enum class CookieFormat(val label: String) {
    JSON("JSON Array / Cookie-Editor"),
    NETSCAPE("Netscape cookies.txt"),
    SET_COOKIE("Set-Cookie Headers"),
    COOKIE_HEADER("Raw Cookie Header"),
    CURL("cURL Command"),
    UNKNOWN("Unknown")
}

data class CookieParseResult(
    val format: CookieFormat,
    val cookies: List<ParsedCookie>,
    val warnings: List<String> = emptyList(),
    val expiredCount: Int = 0
)

enum class ResponseMode(val label: String) {
    AUTO("Auto-Detect"),
    OPENAI_JSON("OpenAI JSON"),
    OPENAI_SSE("OpenAI SSE Stream"),
    JSON_PATH("Custom JSON Path"),
    NDJSON("Ollama / NDJSON"),
    RAW_TEXT("Raw Text")
}

data class ChatAdapterConfig(
    val endpointUrl: String = "",
    val modelsEndpointUrl: String = "",
    val method: String = "POST",
    val defaultModel: String = "auto",
    val systemPrompt: String = "",
    val bodyTemplate: String = """{"model":"{{model}}","messages":[{"role":"user","content":"{{prompt}}"}],"stream":false}""",
    val headers: Map<String, String> = mapOf("Content-Type" to "application/json"),
    val responseMode: ResponseMode = ResponseMode.AUTO,
    val responseJsonPath: String = "choices[0].message.content",
    val streamDeltaPath: String = "choices[0].delta.content",
    val modelsJsonPath: String = "data[*].id",
    val useStream: Boolean = false
)

data class ImageAdapterConfig(
    val endpointUrl: String = "",
    val method: String = "POST",
    val defaultModel: String = "default-image",
    val bodyTemplate: String = """{"model":"{{model}}","prompt":"{{prompt}}","size":"{{size}}","n":1}""",
    val headers: Map<String, String> = mapOf("Content-Type" to "application/json"),
    val imageUrlPath: String = "data[0].url",
    val imageBase64Path: String = "data[0].b64_json"
)

data class VideoAdapterConfig(
    val submitEndpointUrl: String = "",
    val submitMethod: String = "POST",
    val defaultModel: String = "default-video",
    val bodyTemplate: String = """{"model":"{{model}}","prompt":"{{prompt}}","duration":{{duration}},"aspect_ratio":"{{aspect_ratio}}"}""",
    val headers: Map<String, String> = mapOf("Content-Type" to "application/json"),
    val directVideoUrlPath: String = "video_url",
    val jobIdPath: String = "id",
    val pollEndpointTemplate: String = "",
    val pollMethod: String = "GET",
    val pollIntervalMs: Long = 2500L,
    val maxPollAttempts: Int = 60,
    val statusPath: String = "status",
    val completedStatuses: List<String> = listOf("succeeded", "completed", "done", "ready", "success", "finished"),
    val failedStatuses: List<String> = listOf("failed", "error", "canceled", "cancelled", "rejected"),
    val resultVideoUrlPath: String = "output.video_url",
    val errorMessagePath: String = "error"
)

data class SiteSession(
    val id: String = UUID.randomUUID().toString(),
    val providerKey: String = "custom",
    val providerTitle: String = "",
    val name: String,
    val baseUrl: String,
    val chatPageUrl: String = "",
    val imagePageUrl: String = "",
    val videoPageUrl: String = "",
    val requiredCookieName: String = "",
    val validationModel: String = "",
    val priority: Int = 1,
    val enabled: Boolean = true,
    val blockAds: Boolean = true,
    val lastCheckOk: Boolean? = null,
    val lastCheckMessage: String = "",
    val lastCheckAtMs: Long? = null,
    val toolLinks: List<ToolLink> = emptyList(),
    val cookies: List<ParsedCookie> = emptyList(),
    val extraHeaders: Map<String, String> = emptyMap(),
    val userAgent: String = "",
    val chatAdapter: ChatAdapterConfig = ChatAdapterConfig(),
    val imageAdapter: ImageAdapterConfig = ImageAdapterConfig(),
    val videoAdapter: VideoAdapterConfig = VideoAdapterConfig(),
    val preferWebMode: Boolean = true,
    val updatedAtEpochMs: Long = System.currentTimeMillis()
) {
    val effectiveProviderTitle: String
        get() = providerTitle.ifBlank { name }

    val effectiveChatPageUrl: String
        get() = chatPageUrl.ifBlank { baseUrl }

    val effectiveImagePageUrl: String
        get() = imagePageUrl.ifBlank { baseUrl }

    val effectiveVideoPageUrl: String
        get() = videoPageUrl.ifBlank { baseUrl }

    fun activeCookieCount(nowEpochSec: Long = System.currentTimeMillis() / 1000L): Int =
        cookies.count { !it.isExpired(nowEpochSec) }

    fun hasRequiredCookie(nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean {
        val req = requiredCookieName.trim().lowercase()
        if (req.isEmpty()) return activeCookieCount(nowEpochSec) > 0
        return cookies.any { !it.isExpired(nowEpochSec) && it.name.lowercase().startsWith(req) }
    }
}

enum class StudioKind(val label: String) {
    CHAT("Chat"),
    IMAGE("Photo"),
    VIDEO("Video")
}

data class StudioFeedItem(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val providerKey: String,
    val kind: StudioKind,
    val prompt: String,
    val model: String = "",
    val status: String = "pending", // pending | running | completed | failed | canceled
    val progressLabel: String = "",
    val textContent: String = "",
    val accountUsed: String = "",
    val remoteJobId: String? = null,
    val remoteMediaUrl: String? = null,
    val localFilePath: String? = null,
    val errorMessage: String? = null,
    val httpStatus: Int? = null,
    val latencyMs: Long? = null,
    val rawDebug: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val role: String,
    val content: String,
    val model: String = "",
    val timestampMs: Long = System.currentTimeMillis(),
    val httpStatus: Int? = null,
    val latencyMs: Long? = null,
    val rawDebug: String? = null
)

data class VideoGenerationItem(
    val id: String = UUID.randomUUID().toString(),
    val sessionId: String,
    val prompt: String,
    val model: String,
    val aspectRatio: String = "16:9",
    val durationSec: Int = 5,
    val status: String = "pending",
    val progressLabel: String = "",
    val remoteJobId: String? = null,
    val remoteVideoUrl: String? = null,
    val localFilePath: String? = null,
    val errorMessage: String? = null,
    val rawDebug: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

data class DetectedWebMedia(
    val url: String,
    val mimeType: String = "video/mp4",
    val label: String = "",
    val isBlob: Boolean = false,
    val isImage: Boolean = false,
    val detectedAtMs: Long = System.currentTimeMillis()
)

data class DiagnosticReport(
    val url: String,
    val ok: Boolean,
    val statusCode: Int? = null,
    val latencyMs: Long = 0L,
    val contentType: String = "",
    val cookiesSentCount: Int = 0,
    val cookieNamesSent: List<String> = emptyList(),
    val missingRequiredCookie: String? = null,
    val redirectedTo: String? = null,
    val looksLikeLoginWall: Boolean = false,
    val looksLikeChallenge: Boolean = false,
    val responsePreview: String = "",
    val errorMessage: String? = null
)

data class ParsedCurlRequest(
    val url: String,
    val method: String = "GET",
    val headers: Map<String, String> = emptyMap(),
    val cookies: List<ParsedCookie> = emptyList(),
    val body: String? = null,
    val warnings: List<String> = emptyList()
)

data class BulkCookieEntry(
    val name: String,
    val rawCookie: String
)
