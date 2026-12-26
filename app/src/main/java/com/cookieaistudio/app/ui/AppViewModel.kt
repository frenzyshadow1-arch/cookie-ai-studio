package com.cookieaistudio.app.ui

import android.app.Application
import android.content.Intent
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cookieaistudio.app.core.ChatAdapterConfig
import com.cookieaistudio.app.core.ChatMessage
import com.cookieaistudio.app.core.CookieFormat
import com.cookieaistudio.app.core.CookieParseResult
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.CurlParser
import com.cookieaistudio.app.core.DetectedWebMedia
import com.cookieaistudio.app.core.DiagnosticReport
import com.cookieaistudio.app.core.ParsedCurlRequest
import com.cookieaistudio.app.core.Presets
import com.cookieaistudio.app.core.SiteSession
import com.cookieaistudio.app.core.VideoAdapterConfig
import com.cookieaistudio.app.core.VideoGenerationItem
import com.cookieaistudio.app.data.ApiClient
import com.cookieaistudio.app.data.SessionRepository
import com.cookieaistudio.app.data.VideoStorage
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class AppUiState(
    val sessions: List<SiteSession> = emptyList(),
    val activeSessionId: String? = null,
    val messages: List<ChatMessage> = emptyList(),
    val videos: List<VideoGenerationItem> = emptyList(),
    val discoveredModels: List<String> = emptyList(),
    val selectedModel: String = "auto",
    val isSendingChat: Boolean = false,
    val isGeneratingVideo: Boolean = false,
    val isFetchingModels: Boolean = false,
    val isRunningDiagnostic: Boolean = false,
    val diagnosticReport: DiagnosticReport? = null,
    val lastCookiePreview: CookieParseResult? = null,
    val detectedWebMedia: List<DetectedWebMedia> = emptyList(),
    val webPageNotice: String? = null,
    val webDesktopMode: Boolean = false,
    val toastMessage: String? = null,
    val webReloadToken: Int = 0
) {
    val activeSession: SiteSession?
        get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()

    val activeMessages: List<ChatMessage>
        get() {
            val sid = activeSession?.id ?: return emptyList()
            return messages.filter { it.sessionId == sid }
        }

    val activeVideos: List<VideoGenerationItem>
        get() {
            val sid = activeSession?.id ?: return emptyList()
            return videos.filter { it.sessionId == sid }.sortedByDescending { it.createdAtMs }
        }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SessionRepository(application)
    private val videoStorage = VideoStorage(application)
    private val apiClient = ApiClient()

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var videoJob: Job? = null

    init {
        val loadedSessions = repository.loadSessions()
        val loadedActiveId = repository.loadActiveSessionId()
            ?.takeIf { id -> loadedSessions.any { it.id == id } }
            ?: loadedSessions.firstOrNull()?.id
        val loadedMessages = repository.loadMessages()
        val loadedVideos = repository.loadVideos()
        val activeModel = loadedSessions.firstOrNull { it.id == loadedActiveId }
            ?.chatAdapter?.defaultModel ?: "auto"

        _uiState.value = AppUiState(
            sessions = loadedSessions,
            activeSessionId = loadedActiveId,
            messages = loadedMessages,
            videos = loadedVideos,
            selectedModel = activeModel
        )
    }

    fun clearToast() {
        _uiState.update { it.copy(toastMessage = null) }
    }

    fun showToast(message: String) {
        _uiState.update { it.copy(toastMessage = message) }
    }

    fun selectSession(sessionId: String) {
        val target = _uiState.value.sessions.firstOrNull { it.id == sessionId } ?: return
        repository.saveActiveSessionId(sessionId)
        _uiState.update {
            it.copy(
                activeSessionId = sessionId,
                selectedModel = target.chatAdapter.defaultModel.ifBlank { "auto" },
                discoveredModels = emptyList(),
                diagnosticReport = null,
                detectedWebMedia = emptyList(),
                webPageNotice = null,
                webReloadToken = it.webReloadToken + 1
            )
        }
    }

    fun previewCookies(rawText: String, targetUrl: String) {
        val parsed = CookieParser.parse(rawText, targetUrl)
        _uiState.update { it.copy(lastCookiePreview = parsed) }
    }

    fun createOrSaveSession(
        name: String,
        baseUrl: String,
        chatPageUrl: String,
        videoPageUrl: String,
        rawCookies: String,
        preferWebMode: Boolean,
        replaceExistingId: String? = null
    ) {
        val normalizedBase = CookieParser.normalizeBaseUrl(baseUrl)
        if (normalizedBase.isBlank()) {
            showToast("Enter a valid Site URL first.")
            return
        }
        val parsed = if (rawCookies.isNotBlank()) {
            CookieParser.parse(rawCookies, normalizedBase)
        } else {
            null
        }

        val currentSessions = _uiState.value.sessions.toMutableList()
        val existingIdx = replaceExistingId?.let { id -> currentSessions.indexOfFirst { it.id == id } } ?: -1

        val saved = if (existingIdx >= 0) {
            val prev = currentSessions[existingIdx]
            prev.copy(
                name = name.ifBlank { prev.name },
                baseUrl = normalizedBase,
                chatPageUrl = chatPageUrl.trim(),
                videoPageUrl = videoPageUrl.trim(),
                cookies = parsed?.cookies?.takeIf { it.isNotEmpty() } ?: prev.cookies,
                preferWebMode = preferWebMode,
                updatedAtEpochMs = System.currentTimeMillis()
            ).also { currentSessions[existingIdx] = it }
        } else {
            val host = CookieParser.extractHost(normalizedBase) ?: "Site"
            val newSession = SiteSession(
                id = UUID.randomUUID().toString(),
                name = name.ifBlank { host },
                baseUrl = normalizedBase,
                chatPageUrl = chatPageUrl.trim(),
                videoPageUrl = videoPageUrl.trim(),
                cookies = parsed?.cookies.orEmpty(),
                preferWebMode = preferWebMode,
                chatAdapter = Presets.openAiChatAdapter(normalizedBase),
                videoAdapter = Presets.asyncVideoAdapter(normalizedBase),
                updatedAtEpochMs = System.currentTimeMillis()
            )
            currentSessions.add(0, newSession)
            newSession
        }

        repository.saveSessions(currentSessions)
        repository.saveActiveSessionId(saved.id)

        val cookieMsg = when {
            parsed == null -> "Session saved."
            parsed.format == CookieFormat.UNKNOWN -> "Session saved (no cookies parsed)."
            else -> "Saved ${saved.cookies.size} cookie(s) [${parsed.format.label}]."
        }
        _uiState.update {
            it.copy(
                sessions = currentSessions,
                activeSessionId = saved.id,
                selectedModel = saved.chatAdapter.defaultModel.ifBlank { "auto" },
                lastCookiePreview = parsed,
                toastMessage = cookieMsg,
                webReloadToken = it.webReloadToken + 1
            )
        }
    }

    fun deleteSession(sessionId: String) {
        val remaining = _uiState.value.sessions.filterNot { it.id == sessionId }
        val nextList = if (remaining.isEmpty()) Presets.defaultSessions() else remaining
        val nextActive = if (_uiState.value.activeSessionId == sessionId) {
            nextList.firstOrNull()?.id
        } else {
            _uiState.value.activeSessionId
        }
        repository.saveSessions(nextList)
        repository.saveActiveSessionId(nextActive)
        _uiState.update {
            it.copy(
                sessions = nextList,
                activeSessionId = nextActive,
                toastMessage = "Session deleted."
            )
        }
    }

    fun updateActiveSession(transform: (SiteSession) -> SiteSession, message: String? = null) {
        val active = _uiState.value.activeSession ?: return
        val updated = transform(active).copy(updatedAtEpochMs = System.currentTimeMillis())
        val nextList = _uiState.value.sessions.map { if (it.id == updated.id) updated else it }
        repository.saveSessions(nextList)
        _uiState.update {
            it.copy(
                sessions = nextList,
                selectedModel = updated.chatAdapter.defaultModel.ifBlank { it.selectedModel },
                toastMessage = message ?: it.toastMessage
            )
        }
    }

    fun updateChatAdapter(adapter: ChatAdapterConfig) {
        updateActiveSession(
            transform = { it.copy(chatAdapter = adapter) },
            message = "Chat adapter saved."
        )
    }

    fun updateVideoAdapter(adapter: VideoAdapterConfig) {
        updateActiveSession(
            transform = { it.copy(videoAdapter = adapter) },
            message = "Video adapter saved."
        )
    }

    fun applyCurlToSession(rawCurl: String, target: String): ParsedCurlRequest {
        val parsed = CurlParser.parse(rawCurl)
        if (parsed.url.isBlank()) {
            showToast(parsed.warnings.firstOrNull() ?: "Invalid cURL command.")
            return parsed
        }
        val active = _uiState.value.activeSession ?: return parsed
        val mergedCookies = (active.cookies + parsed.cookies).distinctBy {
            "${it.domain.lowercase()}|${it.path}|${it.name}"
        }
        val updatedHeaders = parsed.headers.filterKeys {
            !it.equals("content-length", true) && !it.equals("host", true)
        }
        val nextSession = when (target) {
            "video" -> active.copy(
                baseUrl = active.baseUrl.ifBlank { parsed.url },
                cookies = mergedCookies,
                videoAdapter = active.videoAdapter.copy(
                    submitEndpointUrl = parsed.url,
                    submitMethod = parsed.method,
                    headers = active.videoAdapter.headers + updatedHeaders,
                    bodyTemplate = parsed.body ?: active.videoAdapter.bodyTemplate
                )
            )
            else -> active.copy(
                baseUrl = active.baseUrl.ifBlank { parsed.url },
                cookies = mergedCookies,
                chatAdapter = active.chatAdapter.copy(
                    endpointUrl = parsed.url,
                    method = parsed.method,
                    headers = active.chatAdapter.headers + updatedHeaders,
                    bodyTemplate = parsed.body ?: active.chatAdapter.bodyTemplate
                )
            )
        }
        updateActiveSession(
            transform = { nextSession },
            message = "Imported cURL (${parsed.method}) + ${parsed.cookies.size} cookie(s) to $target adapter!"
        )
        return parsed
    }

    fun setSelectedModel(model: String) {
        _uiState.update { it.copy(selectedModel = model) }
    }

    fun fetchModels() {
        val session = _uiState.value.activeSession ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingModels = true) }
            val result = apiClient.fetchModels(session)
            result.onSuccess { models ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        discoveredModels = models,
                        selectedModel = models.firstOrNull() ?: it.selectedModel,
                        toastMessage = "Found ${models.size} model(s)."
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isFetchingModels = false,
                        toastMessage = err.message ?: "Failed to fetch models."
                    )
                }
            }
        }
    }

    fun sendChat(prompt: String) {
        val session = _uiState.value.activeSession ?: return
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _uiState.value.isSendingChat) return

        val model = _uiState.value.selectedModel.ifBlank { session.chatAdapter.defaultModel }
        val userMsg = ChatMessage(sessionId = session.id, role = "user", content = cleanPrompt, model = model)
        val assistantMsgId = UUID.randomUUID().toString()
        val placeholder = ChatMessage(
            id = assistantMsgId,
            sessionId = session.id,
            role = "assistant",
            content = "Thinking...",
            model = model
        )

        val updatedList = _uiState.value.messages + userMsg + placeholder
        repository.saveMessages(updatedList)
        _uiState.update { it.copy(messages = updatedList, isSendingChat = true) }

        viewModelScope.launch {
            val result = apiClient.sendChat(
                session = session,
                prompt = cleanPrompt,
                model = model,
                onStreamChunk = { partialText ->
                    _uiState.update { state ->
                        state.copy(
                            messages = state.messages.map { m ->
                                if (m.id == assistantMsgId) m.copy(content = partialText) else m
                            }
                        )
                    }
                }
            )

            _uiState.update { state ->
                val finalMessages = state.messages.map { m ->
                    if (m.id != assistantMsgId) {
                        m
                    } else if (result.ok) {
                        m.copy(
                            role = "assistant",
                            content = result.replyText.ifBlank { "(Empty response body)" },
                            httpStatus = result.statusCode,
                            latencyMs = result.latencyMs,
                            rawDebug = result.rawDebug
                        )
                    } else {
                        m.copy(
                            role = "error",
                            content = result.errorMessage ?: "Request failed.",
                            httpStatus = result.statusCode,
                            latencyMs = result.latencyMs,
                            rawDebug = result.rawDebug
                        )
                    }
                }
                repository.saveMessages(finalMessages)
                state.copy(messages = finalMessages, isSendingChat = false)
            }
        }
    }

    fun clearActiveChat() {
        val sid = _uiState.value.activeSession?.id ?: return
        val remaining = _uiState.value.messages.filterNot { it.sessionId == sid }
        repository.saveMessages(remaining)
        _uiState.update { it.copy(messages = remaining, toastMessage = "Chat cleared.") }
    }

    fun generateVideo(prompt: String, model: String, aspectRatio: String, durationSec: Int) {
        val session = _uiState.value.activeSession ?: return
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _uiState.value.isGeneratingVideo) return

        val itemId = UUID.randomUUID().toString()
        val item = VideoGenerationItem(
            id = itemId,
            sessionId = session.id,
            prompt = cleanPrompt,
            model = model.ifBlank { session.videoAdapter.defaultModel },
            aspectRatio = aspectRatio,
            durationSec = durationSec,
            status = "submitting",
            progressLabel = "Submitting video request..."
        )
        val initialVideos = _uiState.value.videos + item
        repository.saveVideos(initialVideos)
        _uiState.update { it.copy(videos = initialVideos, isGeneratingVideo = true) }

        videoJob = viewModelScope.launch {
            val result = apiClient.generateVideo(
                session = session,
                prompt = cleanPrompt,
                model = item.model,
                durationSec = durationSec,
                aspectRatio = aspectRatio,
                outputFileFactory = { ext -> videoStorage.createFileForStream(itemId, ext) },
                onProgress = { status, label, remoteJobId ->
                    _uiState.update { state ->
                        state.copy(
                            videos = state.videos.map { v ->
                                if (v.id == itemId) {
                                    v.copy(status = status, progressLabel = label, remoteJobId = remoteJobId ?: v.remoteJobId)
                                } else v
                            }
                        )
                    }
                }
            )

            _uiState.update { state ->
                val finalVideos = state.videos.map { v ->
                    if (v.id != itemId) {
                        v
                    } else if (result.ok) {
                        v.copy(
                            status = "completed",
                            progressLabel = "Saved locally",
                            remoteJobId = result.remoteJobId ?: v.remoteJobId,
                            remoteVideoUrl = result.remoteVideoUrl,
                            localFilePath = result.downloadedFile?.absolutePath,
                            rawDebug = result.rawDebug
                        )
                    } else {
                        v.copy(
                            status = "failed",
                            progressLabel = "Failed",
                            remoteJobId = result.remoteJobId ?: v.remoteJobId,
                            errorMessage = result.errorMessage,
                            rawDebug = result.rawDebug
                        )
                    }
                }
                repository.saveVideos(finalVideos)
                state.copy(
                    videos = finalVideos,
                    isGeneratingVideo = false,
                    toastMessage = if (result.ok) "Video ready!" else (result.errorMessage ?: "Video generation failed.")
                )
            }
        }
    }

    fun cancelVideoGeneration() {
        videoJob?.cancel()
        videoJob = null
        _uiState.update { state ->
            val updated = state.videos.map {
                if (it.status == "submitting" || it.status == "polling" || it.status == "downloading") {
                    it.copy(status = "canceled", progressLabel = "Canceled")
                } else it
            }
            repository.saveVideos(updated)
            state.copy(videos = updated, isGeneratingVideo = false, toastMessage = "Video job canceled.")
        }
    }

    fun saveDetectedWebVideo(media: DetectedWebMedia) {
        val session = _uiState.value.activeSession ?: return
        if (media.isBlob) {
            showToast("Blob video detected — play/save directly inside the web page or use direct MP4 URL.")
            return
        }
        val itemId = UUID.randomUUID().toString()
        val item = VideoGenerationItem(
            id = itemId,
            sessionId = session.id,
            prompt = media.label.ifBlank { "Captured from Web Session" },
            model = "web-session",
            status = "downloading",
            progressLabel = "Downloading with session cookies...",
            remoteVideoUrl = media.url
        )
        _uiState.update { it.copy(videos = it.videos + item) }

        viewModelScope.launch {
            val res = apiClient.downloadVideoWithSession(
                session = session,
                mediaUrl = media.url,
                outputFileFactory = { ext -> videoStorage.createFileForStream(itemId, ext) }
            )
            _uiState.update { state ->
                val updated = state.videos.map { v ->
                    if (v.id != itemId) v
                    else res.fold(
                        onSuccess = { file ->
                            v.copy(status = "completed", progressLabel = "Saved from web", localFilePath = file.absolutePath)
                        },
                        onFailure = { err ->
                            v.copy(status = "failed", progressLabel = "Download failed", errorMessage = err.message)
                        }
                    )
                }
                repository.saveVideos(updated)
                state.copy(
                    videos = updated,
                    toastMessage = if (res.isSuccess) "Video saved to library!" else "Failed to download video."
                )
            }
        }
    }

    fun deleteVideo(item: VideoGenerationItem) {
        videoStorage.deleteFile(item.localFilePath)
        val remaining = _uiState.value.videos.filterNot { it.id == item.id }
        repository.saveVideos(remaining)
        _uiState.update { it.copy(videos = remaining, toastMessage = "Video removed.") }
    }

    fun shareVideo(item: VideoGenerationItem) {
        val path = item.localFilePath ?: return
        val file = File(path)
        if (!file.exists()) {
            showToast("Video file no longer exists on device.")
            return
        }
        runCatching {
            val uri = videoStorage.getShareUri(file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "video/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Share Video").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            getApplication<Application>().startActivity(chooser)
        }.onFailure {
            showToast("Unable to share video: ${it.message}")
        }
    }

    fun runDiagnostic(targetUrl: String) {
        val session = _uiState.value.activeSession ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningDiagnostic = true, diagnosticReport = null) }
            val report = apiClient.runDiagnostics(session, targetUrl)
            _uiState.update { it.copy(isRunningDiagnostic = false, diagnosticReport = report) }
        }
    }

    fun onDetectedWebMedia(list: List<DetectedWebMedia>) {
        _uiState.update { state ->
            val merged = (state.detectedWebMedia + list).distinctBy { it.url }.takeLast(20)
            state.copy(detectedWebMedia = merged)
        }
    }

    fun setWebPageNotice(notice: String?) {
        _uiState.update { it.copy(webPageNotice = notice) }
    }

    fun toggleWebDesktopMode() {
        _uiState.update { it.copy(webDesktopMode = !it.webDesktopMode, webReloadToken = it.webReloadToken + 1) }
    }

    fun triggerWebReload() {
        _uiState.update { it.copy(webReloadToken = it.webReloadToken + 1) }
    }

    fun clearWebViewCookies() {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        showToast("WebView cookie jar cleared.")
    }

    fun wipeAllData() {
        repository.wipeAll()
        clearWebViewCookies()
        val defaults = Presets.defaultSessions()
        _uiState.value = AppUiState(
            sessions = defaults,
            activeSessionId = defaults.firstOrNull()?.id,
            toastMessage = "All encrypted cookies & history wiped."
        )
    }
}
