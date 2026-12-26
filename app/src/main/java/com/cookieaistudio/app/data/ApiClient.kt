package com.cookieaistudio.app.data

import com.cookieaistudio.app.core.ChatAdapterConfig
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.DiagnosticReport
import com.cookieaistudio.app.core.ImageAdapterConfig
import com.cookieaistudio.app.core.JsonPathExtractor
import com.cookieaistudio.app.core.ResponseMode
import com.cookieaistudio.app.core.ResponseParser
import com.cookieaistudio.app.core.SessionCookieJar
import com.cookieaistudio.app.core.SiteSession
import com.cookieaistudio.app.core.TemplateEngine
import com.cookieaistudio.app.core.VideoAdapterConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.URI
import java.util.Base64
import java.util.concurrent.TimeUnit

data class ChatApiResult(
    val ok: Boolean,
    val replyText: String,
    val statusCode: Int? = null,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null,
    val rawDebug: String = ""
)

data class ImageApiResult(
    val ok: Boolean,
    val remoteImageUrl: String? = null,
    val downloadedFile: File? = null,
    val statusCode: Int? = null,
    val latencyMs: Long = 0L,
    val errorMessage: String? = null,
    val rawDebug: String = ""
)

data class VideoApiResult(
    val ok: Boolean,
    val remoteJobId: String? = null,
    val remoteVideoUrl: String? = null,
    val downloadedFile: File? = null,
    val status: String = "failed",
    val errorMessage: String? = null,
    val rawDebug: String = ""
)

/**
 * Pure Kotlin/OkHttp client that executes cookie-authenticated requests strictly
 * using the active session's domain-matched cookies.
 */
class ApiClient(
    private val clockEpochSec: () -> Long = { System.currentTimeMillis() / 1000L }
) {

    private fun buildHttpClient(session: SiteSession): Pair<OkHttpClient, SessionCookieJar> {
        val jar = SessionCookieJar(session.cookies, clockEpochSec)
        val client = OkHttpClient.Builder()
            .cookieJar(jar)
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
        return client to jar
    }

    private fun applyHeaders(
        builder: Request.Builder,
        session: SiteSession,
        adapterHeaders: Map<String, String>,
        targetUrl: String
    ): Pair<Int, List<String>> {
        val merged = linkedMapOf<String, String>()
        if (session.userAgent.isNotBlank()) {
            merged["User-Agent"] = session.userAgent
        }
        session.extraHeaders.forEach { (k, v) -> if (k.isNotBlank()) merged[k] = v }
        adapterHeaders.forEach { (k, v) -> if (k.isNotBlank()) merged[k] = v }

        val matchedCookies = CookieParser.matchingCookies(session.cookies, targetUrl, clockEpochSec())
        val cookieHeader = matchedCookies.joinToString("; ") { "${it.name}=${it.value}" }
        val csrfCookie = matchedCookies.firstOrNull {
            val n = it.name.lowercase()
            n.contains("csrf") || n.contains("xsrf")
        }?.value.orEmpty()

        val vars = mapOf(
            "cookie" to cookieHeader,
            "csrf" to csrfCookie,
            "origin" to extractOrigin(session.baseUrl)
        )

        merged.forEach { (k, v) ->
            if (!k.equals("cookie", ignoreCase = true)) {
                builder.header(k, TemplateEngine.renderPlain(v, vars))
            }
        }
        return matchedCookies.size to matchedCookies.map { it.name }
    }

    suspend fun runDiagnostics(session: SiteSession, targetUrl: String = session.baseUrl): DiagnosticReport =
        withContext(Dispatchers.IO) {
            val url = CookieParser.normalizeBaseUrl(targetUrl)
            if (url.isBlank()) {
                return@withContext DiagnosticReport(
                    url = targetUrl,
                    ok = false,
                    errorMessage = "Please enter a valid Site URL first."
                )
            }
            val missingReq = if (session.requiredCookieName.isNotBlank() && !session.hasRequiredCookie(clockEpochSec())) {
                session.requiredCookieName
            } else null

            val (client, _) = buildHttpClient(session)
            val start = System.currentTimeMillis()
            try {
                val reqBuilder = Request.Builder().url(url).get()
                val (cookieCount, cookieNames) = applyHeaders(reqBuilder, session, emptyMap(), url)
                client.newCall(reqBuilder.build()).execute().use { resp ->
                    val latency = System.currentTimeMillis() - start
                    val finalUrl = resp.request.url.toString()
                    val bodyPreview = resp.body?.string().orEmpty().take(1200)
                    val (loginWall, challenge) = ResponseParser.looksLikeLoginOrChallenge(
                        finalUrl, resp.code, bodyPreview
                    )
                    val ok = resp.isSuccessful && !loginWall && !challenge && missingReq == null
                    DiagnosticReport(
                        url = url,
                        ok = ok,
                        statusCode = resp.code,
                        latencyMs = latency,
                        contentType = resp.header("Content-Type").orEmpty(),
                        cookiesSentCount = cookieCount,
                        cookieNamesSent = cookieNames,
                        missingRequiredCookie = missingReq,
                        redirectedTo = if (finalUrl != url) finalUrl else null,
                        looksLikeLoginWall = loginWall,
                        looksLikeChallenge = challenge,
                        responsePreview = bodyPreview
                    )
                }
            } catch (e: Exception) {
                DiagnosticReport(
                    url = url,
                    ok = false,
                    latencyMs = System.currentTimeMillis() - start,
                    missingRequiredCookie = missingReq,
                    errorMessage = e.message ?: e.javaClass.simpleName
                )
            }
        }

    suspend fun fetchModels(session: SiteSession): Result<List<String>> = withContext(Dispatchers.IO) {
        val url = CookieParser.normalizeBaseUrl(session.chatAdapter.modelsEndpointUrl)
        if (url.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Models endpoint URL is empty."))
        }
        val (client, _) = buildHttpClient(session)
        try {
            val reqBuilder = Request.Builder().url(url).get()
            applyHeaders(reqBuilder, session, session.chatAdapter.headers, url)
            client.newCall(reqBuilder.build()).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("HTTP ${resp.code}: ${body.take(300)}")
                    )
                }
                val models = ResponseParser.extractModelIds(body, session.chatAdapter.modelsJsonPath)
                if (models.isEmpty()) {
                    Result.failure(IllegalStateException("No models matched path '${session.chatAdapter.modelsJsonPath}'."))
                } else {
                    Result.success(models)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun sendChat(
        session: SiteSession,
        prompt: String,
        model: String,
        onStreamChunk: (String) -> Unit = {}
    ): ChatApiResult = withContext(Dispatchers.IO) {
        val adapter: ChatAdapterConfig = session.chatAdapter
        val url = CookieParser.normalizeBaseUrl(adapter.endpointUrl)
        if (url.isBlank()) {
            return@withContext ChatApiResult(
                ok = false,
                replyText = "",
                errorMessage = "No Chat API URL set for '${session.effectiveProviderTitle}'. Use the Web Tools tab directly, or add an API URL in Advanced Settings."
            )
        }

        val (client, _) = buildHttpClient(session)
        val start = System.currentTimeMillis()
        try {
            val vars = mapOf(
                "prompt" to prompt,
                "model" to model.ifBlank { session.validationModel.ifBlank { adapter.defaultModel } },
                "system" to adapter.systemPrompt
            )
            val method = adapter.method.uppercase().ifBlank { "POST" }
            val reqBuilder = Request.Builder().url(url)
            applyHeaders(reqBuilder, session, adapter.headers, url)

            if (method == "GET") {
                reqBuilder.get()
            } else {
                val renderedBody = TemplateEngine.renderJson(adapter.bodyTemplate, vars)
                val mediaType = (adapter.headers["Content-Type"] ?: "application/json").toMediaType()
                reqBuilder.method(method, renderedBody.toRequestBody(mediaType))
            }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    val (loginWall, challenge) = ResponseParser.looksLikeLoginOrChallenge(
                        resp.request.url.toString(), resp.code, errBody
                    )
                    val hint = when {
                        challenge -> "Verification check detected on server. Open Web Tools tab instead."
                        loginWall || resp.code == 401 -> "Cookie expired or unauthorized (HTTP ${resp.code})."
                        else -> "HTTP ${resp.code}: ${errBody.take(400)}"
                    }
                    return@withContext ChatApiResult(
                        ok = false,
                        replyText = "",
                        statusCode = resp.code,
                        latencyMs = System.currentTimeMillis() - start,
                        errorMessage = hint,
                        rawDebug = errBody.take(2000)
                    )
                }

                val isSse = contentType.contains("text/event-stream") ||
                    adapter.responseMode == ResponseMode.OPENAI_SSE ||
                    (adapter.useStream && adapter.responseMode == ResponseMode.AUTO)

                if (isSse && resp.body != null) {
                    val full = StringBuilder()
                    val rawPreview = StringBuilder()
                    val reader = BufferedReader(InputStreamReader(resp.body!!.byteStream(), Charsets.UTF_8))
                    reader.useLines { lines ->
                        lines.forEach { line ->
                            if (rawPreview.length < 2000) rawPreview.append(line).append('\n')
                            val trimmed = line.trim()
                            if (trimmed.startsWith("data:")) {
                                val payload = trimmed.removePrefix("data:").trim()
                                val delta = ResponseParser.extractStreamDelta(payload, adapter.streamDeltaPath)
                                if (!delta.isNullOrEmpty()) {
                                    full.append(delta)
                                    onStreamChunk(full.toString())
                                }
                            } else if (trimmed.startsWith("{") && adapter.responseMode == ResponseMode.NDJSON) {
                                val delta = ResponseParser.extractStreamDelta(trimmed, adapter.streamDeltaPath)
                                if (!delta.isNullOrEmpty()) {
                                    full.append(delta)
                                    onStreamChunk(full.toString())
                                }
                            }
                        }
                    }
                    val text = if (full.isNotEmpty()) {
                        full.toString()
                    } else {
                        ResponseParser.extractChatText(rawPreview.toString(), adapter.copy(responseMode = ResponseMode.AUTO))
                    }
                    return@withContext ChatApiResult(
                        ok = true,
                        replyText = text,
                        statusCode = resp.code,
                        latencyMs = System.currentTimeMillis() - start,
                        rawDebug = rawPreview.toString().take(2000)
                    )
                } else {
                    val body = resp.body?.string().orEmpty()
                    val text = ResponseParser.extractChatText(body, adapter)
                    return@withContext ChatApiResult(
                        ok = true,
                        replyText = text,
                        statusCode = resp.code,
                        latencyMs = System.currentTimeMillis() - start,
                        rawDebug = body.take(2000)
                    )
                }
            }
        } catch (e: Exception) {
            ChatApiResult(
                ok = false,
                replyText = "",
                latencyMs = System.currentTimeMillis() - start,
                errorMessage = e.message ?: e.javaClass.simpleName
            )
        }
    }

    suspend fun generateImage(
        session: SiteSession,
        prompt: String,
        model: String,
        size: String = "1024x1024",
        outputFileFactory: (extension: String) -> File
    ): ImageApiResult = withContext(Dispatchers.IO) {
        val adapter: ImageAdapterConfig = session.imageAdapter
        val url = CookieParser.normalizeBaseUrl(adapter.endpointUrl)
        if (url.isBlank()) {
            return@withContext ImageApiResult(
                ok = false,
                errorMessage = "No Photo API URL set for '${session.effectiveProviderTitle}'. Use the Web Tools tab directly, or add an API URL in Advanced Settings."
            )
        }

        val (client, _) = buildHttpClient(session)
        val start = System.currentTimeMillis()
        try {
            val vars = mapOf(
                "prompt" to prompt,
                "model" to model.ifBlank { adapter.defaultModel },
                "size" to size
            )
            val bodyJson = TemplateEngine.renderJson(adapter.bodyTemplate, vars)
            val mediaType = (adapter.headers["Content-Type"] ?: "application/json").toMediaType()
            val reqBuilder = Request.Builder()
                .url(url)
                .method(adapter.method.uppercase().ifBlank { "POST" }, bodyJson.toRequestBody(mediaType))
            applyHeaders(reqBuilder, session, adapter.headers, url)

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val ct = resp.header("Content-Type").orEmpty().lowercase()
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    return@withContext ImageApiResult(
                        ok = false,
                        statusCode = resp.code,
                        latencyMs = System.currentTimeMillis() - start,
                        errorMessage = "HTTP ${resp.code}: ${errBody.take(350)}",
                        rawDebug = errBody.take(2000)
                    )
                }

                // Direct binary image bytes
                if (ct.startsWith("image/") && resp.body != null) {
                    val ext = when {
                        ct.contains("jpeg") || ct.contains("jpg") -> "jpg"
                        ct.contains("webp") -> "webp"
                        else -> "png"
                    }
                    val target = outputFileFactory(ext)
                    resp.body!!.byteStream().use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    }
                    return@withContext ImageApiResult(
                        ok = true,
                        downloadedFile = target,
                        statusCode = resp.code,
                        latencyMs = System.currentTimeMillis() - start
                    )
                }

                val body = resp.body?.string().orEmpty()
                val b64Candidate = listOf(adapter.imageBase64Path, "data[0].b64_json", "image_base64", "b64_json")
                    .firstNotNullOfOrNull { p -> JsonPathExtractor.extractString(body, p) }

                if (!b64Candidate.isNullOrBlank()) {
                    val cleanB64 = b64Candidate.substringAfter("base64,", b64Candidate).trim()
                    val bytes = Base64.getDecoder().decode(cleanB64)
                    val ext = if (b64Candidate.contains("jpeg")) "jpg" else if (b64Candidate.contains("webp")) "webp" else "png"
                    val target = outputFileFactory(ext)
                    target.writeBytes(bytes)
                    return@withContext ImageApiResult(
                        ok = true,
                        downloadedFile = target,
                        statusCode = resp.code,
                        latencyMs = System.currentTimeMillis() - start,
                        rawDebug = body.take(800)
                    )
                }

                val imageUrl = listOf(adapter.imageUrlPath, "data[0].url", "image_url", "output[0]", "url")
                    .firstNotNullOfOrNull { p -> JsonPathExtractor.extractString(body, p) }
                    ?.let { resolveRelativeUrl(url, it) }

                if (imageUrl != null && (imageUrl.startsWith("http://") || imageUrl.startsWith("https://"))) {
                    val dlFile = downloadMediaFile(client, session, imageUrl, outputFileFactory)
                    return@withContext ImageApiResult(
                        ok = true,
                        remoteImageUrl = imageUrl,
                        downloadedFile = dlFile,
                        statusCode = resp.code,
                        latencyMs = System.currentTimeMillis() - start,
                        rawDebug = body.take(1200)
                    )
                }

                ImageApiResult(
                    ok = false,
                    statusCode = resp.code,
                    latencyMs = System.currentTimeMillis() - start,
                    errorMessage = "Response did not include an image URL or base64 data.",
                    rawDebug = body.take(1500)
                )
            }
        } catch (e: Exception) {
            ImageApiResult(
                ok = false,
                latencyMs = System.currentTimeMillis() - start,
                errorMessage = e.message ?: e.javaClass.simpleName
            )
        }
    }

    suspend fun generateVideo(
        session: SiteSession,
        prompt: String,
        model: String,
        durationSec: Int,
        aspectRatio: String,
        outputFileFactory: (extension: String) -> File,
        onProgress: (status: String, label: String, remoteJobId: String?) -> Unit = { _, _, _ -> }
    ): VideoApiResult = withContext(Dispatchers.IO) {
        val adapter: VideoAdapterConfig = session.videoAdapter
        val submitUrl = CookieParser.normalizeBaseUrl(adapter.submitEndpointUrl)
        if (submitUrl.isBlank()) {
            return@withContext VideoApiResult(
                ok = false,
                status = "failed",
                errorMessage = "No Video API URL set for '${session.effectiveProviderTitle}'. Use the Web Tools tab directly, or add an API URL in Advanced Settings."
            )
        }

        val (client, _) = buildHttpClient(session)
        try {
            onProgress("submitting", "Sending video prompt...", null)
            val vars = mapOf(
                "prompt" to prompt,
                "model" to model.ifBlank { adapter.defaultModel },
                "duration" to durationSec.toString(),
                "aspect_ratio" to aspectRatio
            )
            val renderedBody = TemplateEngine.renderJson(adapter.bodyTemplate, vars)
            val mediaType = (adapter.headers["Content-Type"] ?: "application/json").toMediaType()
            val reqBuilder = Request.Builder()
                .url(submitUrl)
                .method(adapter.submitMethod.uppercase().ifBlank { "POST" }, renderedBody.toRequestBody(mediaType))
            applyHeaders(reqBuilder, session, adapter.headers, submitUrl)

            var jobId: String? = null
            var videoUrl: String? = null
            var lastRaw = ""

            client.newCall(reqBuilder.build()).execute().use { resp ->
                val contentType = resp.header("Content-Type").orEmpty().lowercase()
                if (!resp.isSuccessful) {
                    val errBody = resp.body?.string().orEmpty()
                    return@withContext VideoApiResult(
                        ok = false,
                        status = "failed",
                        errorMessage = "HTTP ${resp.code}: ${errBody.take(400)}",
                        rawDebug = errBody.take(2000)
                    )
                }

                if (contentType.startsWith("video/") && resp.body != null) {
                    onProgress("downloading", "Saving video...", null)
                    val ext = when {
                        contentType.contains("webm") -> "webm"
                        contentType.contains("quicktime") -> "mov"
                        else -> "mp4"
                    }
                    val target = outputFileFactory(ext)
                    resp.body!!.byteStream().use { input ->
                        FileOutputStream(target).use { output -> input.copyTo(output) }
                    }
                    return@withContext VideoApiResult(
                        ok = true,
                        downloadedFile = target,
                        status = "completed",
                        rawDebug = "Direct $contentType (${target.length()} bytes)"
                    )
                }

                lastRaw = resp.body?.string().orEmpty()
                videoUrl = ResponseParser.extractVideoUrl(
                    lastRaw,
                    listOf(adapter.directVideoUrlPath, adapter.resultVideoUrlPath)
                )?.let { resolveRelativeUrl(submitUrl, it) }

                if (videoUrl == null) {
                    jobId = JsonPathExtractor.extractString(lastRaw, adapter.jobIdPath)
                }
            }

            if (videoUrl == null && !jobId.isNullOrBlank()) {
                val pollTemplate = adapter.pollEndpointTemplate.ifBlank { "$submitUrl/{{job_id}}" }
                val pollUrl = CookieParser.normalizeBaseUrl(
                    TemplateEngine.renderPlain(pollTemplate, mapOf("job_id" to jobId!!))
                )
                val doneSet = adapter.completedStatuses.map { it.lowercase() }.toSet()
                val failSet = adapter.failedStatuses.map { it.lowercase() }.toSet()

                for (attempt in 1..adapter.maxPollAttempts.coerceIn(1, 200)) {
                    onProgress("polling", "Rendering video ($attempt/${adapter.maxPollAttempts})...", jobId)
                    delay(adapter.pollIntervalMs.coerceIn(20L, 15_000L))

                    val pollReq = Request.Builder().url(pollUrl)
                    if (adapter.pollMethod.equals("POST", ignoreCase = true)) {
                        pollReq.post("{}".toRequestBody("application/json".toMediaType()))
                    } else {
                        pollReq.get()
                    }
                    applyHeaders(pollReq, session, adapter.headers, pollUrl)

                    client.newCall(pollReq.build()).execute().use { pollResp ->
                        val body = pollResp.body?.string().orEmpty()
                        lastRaw = body
                        if (!pollResp.isSuccessful) {
                            return@withContext VideoApiResult(
                                ok = false,
                                remoteJobId = jobId,
                                status = "failed",
                                errorMessage = "Poll HTTP ${pollResp.code}: ${body.take(300)}",
                                rawDebug = body.take(2000)
                            )
                        }

                        val status = JsonPathExtractor.extractString(body, adapter.statusPath)
                            ?.lowercase().orEmpty()
                        val candidateUrl = ResponseParser.extractVideoUrl(
                            body,
                            listOf(adapter.resultVideoUrlPath, adapter.directVideoUrlPath)
                        )?.let { resolveRelativeUrl(pollUrl, it) }

                        if (candidateUrl != null && (status.isEmpty() || status in doneSet || status == "ok")) {
                            videoUrl = candidateUrl
                        } else if (status in failSet) {
                            val errMsg = JsonPathExtractor.extractString(body, adapter.errorMessagePath)
                                ?: "Video job ended with status '$status'."
                            return@withContext VideoApiResult(
                                ok = false,
                                remoteJobId = jobId,
                                status = "failed",
                                errorMessage = errMsg,
                                rawDebug = body.take(2000)
                            )
                        }
                    }

                    if (videoUrl != null) break
                }
            }

            if (videoUrl == null) {
                return@withContext VideoApiResult(
                    ok = false,
                    remoteJobId = jobId,
                    status = "failed",
                    errorMessage = if (jobId == null) {
                        "Response did not include a video URL or job ID."
                    } else {
                        "Video job '$jobId' timed out before returning a video URL."
                    },
                    rawDebug = lastRaw.take(2000)
                )
            }

            onProgress("downloading", "Downloading video...", jobId)
            val dlFile = downloadMediaFile(client, session, videoUrl!!, outputFileFactory)
            VideoApiResult(
                ok = true,
                remoteJobId = jobId,
                remoteVideoUrl = videoUrl,
                downloadedFile = dlFile,
                status = "completed",
                rawDebug = lastRaw.take(2000)
            )
        } catch (e: Exception) {
            VideoApiResult(
                ok = false,
                status = "failed",
                errorMessage = e.message ?: e.javaClass.simpleName
            )
        }
    }

    suspend fun downloadMediaWithSession(
        session: SiteSession,
        mediaUrl: String,
        outputFileFactory: (extension: String) -> File
    ): Result<File> = withContext(Dispatchers.IO) {
        val (client, _) = buildHttpClient(session)
        runCatching {
            if (mediaUrl.startsWith("data:image/")) {
                val b64 = mediaUrl.substringAfter("base64,", "").trim()
                val ext = if (mediaUrl.contains("jpeg")) "jpg" else if (mediaUrl.contains("webp")) "webp" else "png"
                val file = outputFileFactory(ext)
                file.writeBytes(Base64.getDecoder().decode(b64))
                file
            } else {
                downloadMediaFile(client, session, mediaUrl, outputFileFactory)
            }
        }
    }

    private fun downloadMediaFile(
        client: OkHttpClient,
        session: SiteSession,
        url: String,
        outputFileFactory: (extension: String) -> File
    ): File {
        val reqBuilder = Request.Builder().url(url).get()
        applyHeaders(reqBuilder, session, emptyMap(), url)
        client.newCall(reqBuilder.build()).execute().use { resp ->
            if (!resp.isSuccessful || resp.body == null) {
                throw IllegalStateException("Media download failed with HTTP ${resp.code}")
            }
            val ct = resp.header("Content-Type").orEmpty().lowercase()
            val ext = when {
                ct.contains("webm") || url.lowercase().contains(".webm") -> "webm"
                ct.contains("quicktime") || url.lowercase().contains(".mov") -> "mov"
                ct.contains("jpeg") || ct.contains("jpg") || url.lowercase().contains(".jpg") -> "jpg"
                ct.contains("webp") || url.lowercase().contains(".webp") -> "webp"
                ct.contains("png") || url.lowercase().contains(".png") -> "png"
                else -> "mp4"
            }
            val file = outputFileFactory(ext)
            resp.body!!.byteStream().use { input ->
                FileOutputStream(file).use { output -> input.copyTo(output) }
            }
            return file
        }
    }

    private fun resolveRelativeUrl(baseUrl: String, candidate: String): String {
        return if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
            candidate
        } else {
            runCatching { URI(baseUrl).resolve(candidate).toString() }.getOrDefault(candidate)
        }
    }

    private fun extractOrigin(baseUrl: String): String {
        return runCatching {
            val uri = URI(CookieParser.normalizeBaseUrl(baseUrl))
            val portPart = if (uri.port != -1 && uri.port != 80 && uri.port != 443) ":${uri.port}" else ""
            "${uri.scheme}://${uri.host}$portPart"
        }.getOrDefault(baseUrl)
    }
}
