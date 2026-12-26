package com.cookieaistudio.app.data

import com.cookieaistudio.app.core.ChatAdapterConfig
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.DiagnosticReport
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
import java.util.concurrent.TimeUnit

data class ChatApiResult(
    val ok: Boolean,
    val replyText: String,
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
        // SessionCookieJar injects the domain-matched Cookie header automatically on execute.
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
                    DiagnosticReport(
                        url = url,
                        ok = resp.isSuccessful && !loginWall && !challenge,
                        statusCode = resp.code,
                        latencyMs = latency,
                        contentType = resp.header("Content-Type").orEmpty(),
                        cookiesSentCount = cookieCount,
                        cookieNamesSent = cookieNames,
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
                errorMessage = "Chat endpoint URL is not configured. Edit it in Adapters or switch to Web Mode."
            )
        }

        val (client, _) = buildHttpClient(session)
        val start = System.currentTimeMillis()
        try {
            val vars = mapOf(
                "prompt" to prompt,
                "model" to model.ifBlank { adapter.defaultModel },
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
                        challenge -> "Verification/anti-bot challenge detected. Open Web Mode instead."
                        loginWall || resp.code == 401 -> "Session cookie expired or unauthorized (HTTP ${resp.code})."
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
                        // Fallback in case endpoint returned plain JSON despite useStream=true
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
                errorMessage = "Video submit endpoint is not configured. Configure it in Adapters or use Web Mode."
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

                // Direct binary video response
                if (contentType.startsWith("video/") && resp.body != null) {
                    onProgress("downloading", "Saving video stream...", null)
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

            // Async job polling if submit returned a job ID
            if (videoUrl == null && !jobId.isNullOrBlank()) {
                val pollTemplate = adapter.pollEndpointTemplate.ifBlank { "$submitUrl/{{job_id}}" }
                val pollUrl = CookieParser.normalizeBaseUrl(
                    TemplateEngine.renderPlain(pollTemplate, mapOf("job_id" to jobId!!))
                )
                val doneSet = adapter.completedStatuses.map { it.lowercase() }.toSet()
                val failSet = adapter.failedStatuses.map { it.lowercase() }.toSet()

                for (attempt in 1..adapter.maxPollAttempts.coerceIn(1, 200)) {
                    onProgress("polling", "Rendering video (poll $attempt/${adapter.maxPollAttempts})...", jobId)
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
                        } else if (candidateUrl != null && status in doneSet) {
                            videoUrl = candidateUrl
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
                        "Response did not include a video URL or job ID. Check JSON paths in Adapters."
                    } else {
                        "Video job '$jobId' timed out before returning a video URL."
                    },
                    rawDebug = lastRaw.take(2000)
                )
            }

            onProgress("downloading", "Downloading video with session cookies...", jobId)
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

    suspend fun downloadVideoWithSession(
        session: SiteSession,
        mediaUrl: String,
        outputFileFactory: (extension: String) -> File
    ): Result<File> = withContext(Dispatchers.IO) {
        val (client, _) = buildHttpClient(session)
        runCatching {
            downloadMediaFile(client, session, mediaUrl, outputFileFactory)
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
                throw IllegalStateException("Video download failed with HTTP ${resp.code}")
            }
            val ct = resp.header("Content-Type").orEmpty().lowercase()
            val ext = when {
                ct.contains("webm") || url.lowercase().contains(".webm") -> "webm"
                ct.contains("quicktime") || url.lowercase().contains(".mov") -> "mov"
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
