package com.cookieaistudio.app.ui

import android.app.Application
import android.content.Intent
import android.webkit.CookieManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.CurlParser
import com.cookieaistudio.app.core.DetectedWebMedia
import com.cookieaistudio.app.core.DiagnosticReport
import com.cookieaistudio.app.core.Presets
import com.cookieaistudio.app.core.SiteSession
import com.cookieaistudio.app.core.StudioFeedItem
import com.cookieaistudio.app.core.StudioKind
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

data class ModalCheckState(
    val checking: Boolean = false,
    val ok: Boolean? = null,
    val message: String = "",
    val report: DiagnosticReport? = null
)

data class AppUiState(
    val sessions: List<SiteSession> = emptyList(),
    val activeSessionId: String? = null,
    val studioFeed: List<StudioFeedItem> = emptyList(),
    val selectedKind: StudioKind = StudioKind.VIDEO,
    val isGenerating: Boolean = false,
    val discoveredModels: List<String> = emptyList(),
    val detectedWebMedia: List<DetectedWebMedia> = emptyList(),
    val webPageNotice: String? = null,
    val webCurrentToolUrl: String = "",
    val webDesktopMode: Boolean = false,
    val webBlockAds: Boolean = true,
    val blockedAdsCount: Int = 0,
    val webReloadToken: Int = 0,
    val modalOpen: Boolean = false,
    val modalTemplate: SiteSession? = null,
    val modalEditingId: String? = null,
    val modalCheck: ModalCheckState = ModalCheckState(),
    val toastMessage: String? = null
) {
    val activeSession: SiteSession?
        get() = sessions.firstOrNull { it.id == activeSessionId } ?: sessions.firstOrNull()

    val activeProviderAccounts: List<SiteSession>
        get() {
            val active = activeSession ?: return emptyList()
            return sessions
                .filter { it.providerKey == active.providerKey }
                .sortedWith(compareBy<SiteSession> { it.priority }.thenBy { it.name.lowercase() })
        }

    val activeFeed: List<StudioFeedItem>
        get() {
            val active = activeSession ?: return emptyList()
            return studioFeed
                .filter { it.providerKey == active.providerKey }
                .sortedBy { it.createdAtMs }
        }
}

class AppViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SessionRepository(application)
    private val videoStorage = VideoStorage(application)
    private val apiClient = ApiClient()

    private val _uiState = MutableStateFlow(AppUiState())
    val uiState: StateFlow<AppUiState> = _uiState.asStateFlow()

    private var activeGenJob: Job? = null

    init {
        val loadedSessions = repository.loadSessions().ifEmpty { Presets.defaultSessions() }
        val loadedActiveId = repository.loadActiveSessionId()
            ?.takeIf { id -> loadedSessions.any { it.id == id } }
            ?: loadedSessions.firstOrNull()?.id
        val activeSession = loadedSessions.firstOrNull { it.id == loadedActiveId }
        val loadedFeed = repository.loadStudioFeed()

        _uiState.value = AppUiState(
            sessions = loadedSessions,
            activeSessionId = loadedActiveId,
            studioFeed = loadedFeed,
            webCurrentToolUrl = activeSession?.effectiveVideoPageUrl ?: activeSession?.baseUrl.orEmpty(),
            webBlockAds = activeSession?.blockAds ?: true
        )
    }

    fun clearToast() = _uiState.update { it.copy(toastMessage = null) }
    fun showToast(msg: String) = _uiState.update { it.copy(toastMessage = msg) }
    fun setSelectedKind(kind: StudioKind) = _uiState.update { it.copy(selectedKind = kind) }

    fun selectSession(sessionId: String, initialToolUrl: String? = null) {
        val target = _uiState.value.sessions.firstOrNull { it.id == sessionId } ?: return
        repository.saveActiveSessionId(sessionId)
        _uiState.update {
            it.copy(
                activeSessionId = sessionId,
                webCurrentToolUrl = initialToolUrl?.takeIf { u -> u.isNotBlank() }
                    ?: target.effectiveVideoPageUrl.ifBlank { target.baseUrl },
                webBlockAds = target.blockAds,
                blockedAdsCount = 0,
                detectedWebMedia = emptyList(),
                webPageNotice = null,
                webReloadToken = it.webReloadToken + 1
            )
        }
    }

    fun openToolUrl(url: String) {
        if (url.isBlank()) return
        _uiState.update {
            it.copy(
                webCurrentToolUrl = url,
                blockedAdsCount = 0,
                webReloadToken = it.webReloadToken + 1
            )
        }
    }

    fun openAddCookieModal(template: SiteSession, editExisting: SiteSession? = null) {
        _uiState.update {
            it.copy(
                modalOpen = true,
                modalTemplate = editExisting ?: template,
                modalEditingId = editExisting?.id,
                modalCheck = ModalCheckState()
            )
        }
    }

    fun closeModal() {
        _uiState.update {
            it.copy(
                modalOpen = false,
                modalTemplate = null,
                modalEditingId = null,
                modalCheck = ModalCheckState()
            )
        }
    }

    fun checkCookieLive(
        baseUrl: String,
        rawCookie: String,
        requiredCookieName: String,
        validationModel: String
    ) {
        val normalized = CookieParser.normalizeBaseUrl(baseUrl)
        if (normalized.isBlank()) {
            _uiState.update {
                it.copy(modalCheck = ModalCheckState(ok = false, message = "Enter a valid site URL first."))
            }
            return
        }
        val parsed = CookieParser.parse(rawCookie, normalized)
        if (parsed.cookies.isEmpty()) {
            _uiState.update {
                it.copy(
                    modalCheck = ModalCheckState(
                        ok = false,
                        message = "No cookies detected. Paste the Cookie header value or Cookie-Editor JSON."
                    )
                )
            }
            return
        }

        val tempSession = SiteSession(
            name = "check",
            baseUrl = normalized,
            requiredCookieName = requiredCookieName.trim(),
            validationModel = validationModel.trim(),
            cookies = parsed.cookies
        )

        viewModelScope.launch {
            _uiState.update { it.copy(modalCheck = ModalCheckState(checking = true, message = "Checking connection...")) }
            val report = apiClient.runDiagnostics(tempSession, normalized)
            val msg = when {
                report.missingRequiredCookie != null ->
                    "Parsed ${parsed.cookies.size} cookie(s), but missing '${report.missingRequiredCookie}'."
                report.looksLikeChallenge ->
                    "Site showed a verification check (HTTP ${report.statusCode ?: "?"}). Use Web Tools tab directly."
                report.looksLikeLoginWall ->
                    "Site responded with a login page (HTTP ${report.statusCode ?: "?"}). Refresh your cookie."
                report.ok ->
                    "Valid! HTTP ${report.statusCode} • ${report.latencyMs}ms • ${report.cookiesSentCount} cookie(s) matched."
                report.errorMessage != null ->
                    "Connection issue: ${report.errorMessage}"
                else ->
                    "HTTP ${report.statusCode ?: "?"} • ${report.latencyMs}ms"
            }
            _uiState.update {
                it.copy(
                    modalCheck = ModalCheckState(
                        checking = false,
                        ok = report.ok,
                        message = msg,
                        report = report
                    )
                )
            }
        }
    }

    fun saveSingleCookieFromModal(
        providerTitle: String,
        name: String,
        baseUrl: String,
        rawCookie: String,
        requiredCookieName: String,
        validationModel: String,
        priority: Int,
        chatApiUrl: String,
        imageApiUrl: String,
        videoApiUrl: String,
        curlInput: String,
        blockAds: Boolean
    ) {
        val base = _uiState.value.modalTemplate ?: Presets.veoAiFreeTemplate()
        val editId = _uiState.value.modalEditingId
        val normalizedUrl = CookieParser.normalizeBaseUrl(baseUrl.ifBlank { base.baseUrl })
        if (normalizedUrl.isBlank()) {
            showToast("Please enter a site URL.")
            return
        }

        val parsedFromCookie = if (rawCookie.isNotBlank()) CookieParser.parse(rawCookie, normalizedUrl).cookies else emptyList()
        val parsedCurl = if (curlInput.isNotBlank()) CurlParser.parse(curlInput) else null
        val mergedCookies = when {
            parsedFromCookie.isNotEmpty() || (parsedCurl?.cookies?.isNotEmpty() == true) ->
                (parsedFromCookie + parsedCurl?.cookies.orEmpty()).distinctBy {
                    "${it.domain.lowercase()}|${it.path}|${it.name}"
                }
            editId != null -> base.cookies
            else -> emptyList()
        }

        val check = _uiState.value.modalCheck
        val updatedChat = base.chatAdapter.copy(
            endpointUrl = chatApiUrl.trim().ifBlank { parsedCurl?.url ?: base.chatAdapter.endpointUrl },
            method = parsedCurl?.method ?: base.chatAdapter.method,
            headers = base.chatAdapter.headers + (parsedCurl?.headers.orEmpty().filterKeys {
                !it.equals("host", true) && !it.equals("content-length", true)
            }),
            bodyTemplate = parsedCurl?.body ?: base.chatAdapter.bodyTemplate,
            defaultModel = validationModel.trim().ifBlank { base.chatAdapter.defaultModel }
        )
        val updatedImage = base.imageAdapter.copy(endpointUrl = imageApiUrl.trim())
        val updatedVideo = base.videoAdapter.copy(submitEndpointUrl = videoApiUrl.trim())

        val cleanProviderKey = if (base.providerKey == "custom" || editId == null && providerTitle != base.providerTitle) {
            (CookieParser.extractHost(normalizedUrl) ?: providerTitle).lowercase().replace(Regex("[^a-z0-9]+"), "-")
        } else {
            base.providerKey
        }

        val record = base.copy(
            id = editId ?: UUID.randomUUID().toString(),
            providerKey = cleanProviderKey,
            providerTitle = providerTitle.trim().ifBlank { base.effectiveProviderTitle },
            name = name.trim().ifBlank { "main-${priority.coerceAtLeast(1)}" },
            baseUrl = normalizedUrl,
            chatPageUrl = base.chatPageUrl.ifBlank { normalizedUrl },
            imagePageUrl = base.imagePageUrl.ifBlank { normalizedUrl },
            videoPageUrl = base.videoPageUrl.ifBlank { normalizedUrl },
            requiredCookieName = requiredCookieName.trim(),
            validationModel = validationModel.trim(),
            priority = priority.coerceAtLeast(1),
            blockAds = blockAds,
            cookies = mergedCookies,
            lastCheckOk = if (check.ok != null) check.ok else base.lastCheckOk,
            lastCheckMessage = if (check.message.isNotBlank()) check.message else base.lastCheckMessage,
            lastCheckAtMs = if (check.ok != null) System.currentTimeMillis() else base.lastCheckAtMs,
            chatAdapter = updatedChat,
            imageAdapter = updatedImage,
            videoAdapter = updatedVideo,
            preferWebMode = updatedChat.endpointUrl.isBlank() && updatedVideo.submitEndpointUrl.isBlank(),
            updatedAtEpochMs = System.currentTimeMillis()
        )

        val current = _uiState.value.sessions.toMutableList()
        val existingIdx = current.indexOfFirst { it.id == record.id }
        if (existingIdx >= 0) {
            current[existingIdx] = record
        } else {
            current.add(0, record)
        }

        repository.saveSessions(current)
        repository.saveActiveSessionId(record.id)
        _uiState.update {
            it.copy(
                sessions = current,
                activeSessionId = record.id,
                webCurrentToolUrl = record.effectiveVideoPageUrl,
                webBlockAds = record.blockAds,
                modalOpen = false,
                modalTemplate = null,
                modalEditingId = null,
                modalCheck = ModalCheckState(),
                toastMessage = "Saved '${record.name}' (${record.activeCookieCount()} cookies, priority ${record.priority}).",
                webReloadToken = it.webReloadToken + 1
            )
        }
    }

    fun saveBulkCookiesFromModal(
        providerTitle: String,
        baseUrl: String,
        bulkRaw: String,
        requiredCookieName: String,
        validationModel: String,
        startPriority: Int,
        blockAds: Boolean
    ) {
        val base = _uiState.value.modalTemplate ?: Presets.veoAiFreeTemplate()
        val normalizedUrl = CookieParser.normalizeBaseUrl(baseUrl.ifBlank { base.baseUrl })
        val entries = Presets.parseBulkEntries(bulkRaw, prefix = "acc")
        if (entries.isEmpty()) {
            showToast("Paste one cookie per line (or name|cookie).")
            return
        }

        val current = _uiState.value.sessions.toMutableList()
        var lastId = _uiState.value.activeSessionId
        var addedCount = 0

        entries.forEachIndexed { idx, entry ->
            val parsed = CookieParser.parse(entry.rawCookie, normalizedUrl).cookies
            if (parsed.isNotEmpty()) {
                val id = UUID.randomUUID().toString()
                val rec = base.copy(
                    id = id,
                    providerTitle = providerTitle.trim().ifBlank { base.effectiveProviderTitle },
                    name = entry.name,
                    baseUrl = normalizedUrl,
                    requiredCookieName = requiredCookieName.trim(),
                    validationModel = validationModel.trim(),
                    priority = (startPriority.coerceAtLeast(1)) + idx,
                    blockAds = blockAds,
                    cookies = parsed,
                    lastCheckOk = null,
                    lastCheckMessage = "Added via Bulk Add",
                    updatedAtEpochMs = System.currentTimeMillis()
                )
                current.add(rec)
                lastId = id
                addedCount++
            }
        }

        repository.saveSessions(current)
        repository.saveActiveSessionId(lastId)
        _uiState.update {
            it.copy(
                sessions = current,
                activeSessionId = lastId,
                modalOpen = false,
                modalTemplate = null,
                modalEditingId = null,
                modalCheck = ModalCheckState(),
                toastMessage = "Added $addedCount session cookie account(s)!"
            )
        }
    }

    fun toggleSessionEnabled(sessionId: String) {
        val updated = _uiState.value.sessions.map {
            if (it.id == sessionId) it.copy(enabled = !it.enabled) else it
        }
        repository.saveSessions(updated)
        _uiState.update { it.copy(sessions = updated) }
    }

    fun checkSavedSession(sessionId: String) {
        val target = _uiState.value.sessions.firstOrNull { it.id == sessionId } ?: return
        viewModelScope.launch {
            showToast("Checking '${target.name}'...")
            val report = apiClient.runDiagnostics(target, target.baseUrl)
            val statusMsg = when {
                report.missingRequiredCookie != null -> "Missing '${report.missingRequiredCookie}'"
                report.looksLikeChallenge -> "Verification check (use Web Tools)"
                report.looksLikeLoginWall -> "Login page — cookie expired"
                report.ok -> "OK · HTTP ${report.statusCode} · ${report.latencyMs}ms"
                report.errorMessage != null -> report.errorMessage
                else -> "HTTP ${report.statusCode ?: "?"}"
            }
            val updated = _uiState.value.sessions.map {
                if (it.id == sessionId) {
                    it.copy(
                        lastCheckOk = report.ok,
                        lastCheckMessage = statusMsg,
                        lastCheckAtMs = System.currentTimeMillis()
                    )
                } else it
            }
            repository.saveSessions(updated)
            _uiState.update { it.copy(sessions = updated, toastMessage = "${target.name}: $statusMsg") }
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
        _uiState.update { it.copy(sessions = nextList, activeSessionId = nextActive, toastMessage = "Removed cookie account.") }
    }

    /**
     * Generates a Chat, Photo, or Video result inline in the Create feed.
     * Automatically tries enabled accounts for the same provider in Priority order (1 -> 2 -> 3...).
     */
    fun generateInStudio(
        kind: StudioKind,
        prompt: String,
        model: String,
        aspectRatio: String,
        durationSec: Int
    ) {
        val cleanPrompt = prompt.trim()
        val active = _uiState.value.activeSession ?: return
        if (cleanPrompt.isEmpty() || _uiState.value.isGenerating) return

        val candidates = _uiState.value.activeProviderAccounts.filter { it.enabled }
            .ifEmpty { listOf(active) }

        val itemId = UUID.randomUUID().toString()
        val placeholder = StudioFeedItem(
            id = itemId,
            sessionId = active.id,
            providerKey = active.providerKey,
            kind = kind,
            prompt = cleanPrompt,
            model = model.ifBlank {
                when (kind) {
                    StudioKind.CHAT -> active.validationModel.ifBlank { active.chatAdapter.defaultModel }
                    StudioKind.IMAGE -> active.imageAdapter.defaultModel
                    StudioKind.VIDEO -> active.videoAdapter.defaultModel
                }
            },
            status = "running",
            progressLabel = "Running via ${candidates.first().name} (P${candidates.first().priority})..."
        )

        val initialFeed = _uiState.value.studioFeed + placeholder
        repository.saveStudioFeed(initialFeed)
        _uiState.update { it.copy(studioFeed = initialFeed, isGenerating = true) }

        activeGenJob = viewModelScope.launch {
            var lastError = "Failed."
            var lastDebug = ""
            var lastStatus: Int? = null
            var succeeded = false

            for ((idx, acc) in candidates.withIndex()) {
                val labelPrefix = if (candidates.size > 1) {
                    "Trying ${acc.name} (P${acc.priority}, ${idx + 1}/${candidates.size})..."
                } else {
                    "Working via ${acc.name}..."
                }
                updateFeedItem(itemId) { it.copy(progressLabel = labelPrefix, accountUsed = acc.name) }

                when (kind) {
                    StudioKind.CHAT -> {
                        val res = apiClient.sendChat(
                            session = acc,
                            prompt = cleanPrompt,
                            model = placeholder.model,
                            onStreamChunk = { partial ->
                                updateFeedItem(itemId) { it.copy(textContent = partial) }
                            }
                        )
                        if (res.ok) {
                            updateFeedItem(itemId) {
                                it.copy(
                                    status = "completed",
                                    progressLabel = "Done via ${acc.name}",
                                    textContent = res.replyText.ifBlank { "(Empty response)" },
                                    accountUsed = acc.name,
                                    httpStatus = res.statusCode,
                                    latencyMs = res.latencyMs,
                                    rawDebug = res.rawDebug
                                )
                            }
                            succeeded = true
                        } else {
                            lastError = res.errorMessage ?: "Chat failed."
                            lastStatus = res.statusCode
                            lastDebug = res.rawDebug
                        }
                    }
                    StudioKind.IMAGE -> {
                        val size = when (aspectRatio) {
                            "9:16" -> "768x1344"
                            "16:9" -> "1344x768"
                            else -> "1024x1024"
                        }
                        val res = apiClient.generateImage(
                            session = acc,
                            prompt = cleanPrompt,
                            model = placeholder.model,
                            size = size,
                            outputFileFactory = { ext -> videoStorage.createFileForStream(itemId, ext) }
                        )
                        if (res.ok) {
                            updateFeedItem(itemId) {
                                it.copy(
                                    status = "completed",
                                    progressLabel = "Photo ready via ${acc.name}",
                                    accountUsed = acc.name,
                                    remoteMediaUrl = res.remoteImageUrl,
                                    localFilePath = res.downloadedFile?.absolutePath,
                                    httpStatus = res.statusCode,
                                    latencyMs = res.latencyMs,
                                    rawDebug = res.rawDebug
                                )
                            }
                            succeeded = true
                        } else {
                            lastError = res.errorMessage ?: "Photo generation failed."
                            lastStatus = res.statusCode
                            lastDebug = res.rawDebug
                        }
                    }
                    StudioKind.VIDEO -> {
                        val res = apiClient.generateVideo(
                            session = acc,
                            prompt = cleanPrompt,
                            model = placeholder.model,
                            durationSec = durationSec,
                            aspectRatio = aspectRatio,
                            outputFileFactory = { ext -> videoStorage.createFileForStream(itemId, ext) },
                            onProgress = { _, lbl, jobId ->
                                updateFeedItem(itemId) {
                                    it.copy(progressLabel = "${acc.name}: $lbl", remoteJobId = jobId ?: it.remoteJobId)
                                }
                            }
                        )
                        if (res.ok) {
                            updateFeedItem(itemId) {
                                it.copy(
                                    status = "completed",
                                    progressLabel = "Video ready via ${acc.name}",
                                    accountUsed = acc.name,
                                    remoteJobId = res.remoteJobId ?: it.remoteJobId,
                                    remoteMediaUrl = res.remoteVideoUrl,
                                    localFilePath = res.downloadedFile?.absolutePath,
                                    rawDebug = res.rawDebug
                                )
                            }
                            succeeded = true
                        } else {
                            lastError = res.errorMessage ?: "Video generation failed."
                            lastDebug = res.rawDebug
                        }
                    }
                }
                if (succeeded) break
            }

            if (!succeeded) {
                updateFeedItem(itemId) {
                    it.copy(
                        status = "failed",
                        progressLabel = "Failed",
                        errorMessage = lastError,
                        httpStatus = lastStatus,
                        rawDebug = lastDebug
                    )
                }
            }

            _uiState.update { state ->
                repository.saveStudioFeed(state.studioFeed)
                state.copy(isGenerating = false)
            }
        }
    }

    private fun updateFeedItem(id: String, transform: (StudioFeedItem) -> StudioFeedItem) {
        _uiState.update { state ->
            state.copy(studioFeed = state.studioFeed.map { if (it.id == id) transform(it) else it })
        }
    }

    fun cancelGeneration() {
        activeGenJob?.cancel()
        activeGenJob = null
        _uiState.update { state ->
            val updated = state.studioFeed.map {
                if (it.status == "running") it.copy(status = "canceled", progressLabel = "Canceled") else it
            }
            repository.saveStudioFeed(updated)
            state.copy(studioFeed = updated, isGenerating = false, toastMessage = "Canceled.")
        }
    }

    fun saveDetectedMediaToFeed(media: DetectedWebMedia) {
        val active = _uiState.value.activeSession ?: return
        if (media.isBlob) {
            showToast("Temporary blob stream — use the download button inside the web page.")
            return
        }
        val kind = if (media.isImage) StudioKind.IMAGE else StudioKind.VIDEO
        val itemId = UUID.randomUUID().toString()
        val item = StudioFeedItem(
            id = itemId,
            sessionId = active.id,
            providerKey = active.providerKey,
            kind = kind,
            prompt = media.label.ifBlank { if (kind == StudioKind.IMAGE) "Saved Photo" else "Saved Video" },
            model = "web-tool",
            status = "running",
            progressLabel = "Saving from Web Tools...",
            remoteMediaUrl = media.url,
            accountUsed = active.name
        )
        _uiState.update { it.copy(studioFeed = it.studioFeed + item) }

        viewModelScope.launch {
            val res = apiClient.downloadMediaWithSession(
                session = active,
                mediaUrl = media.url,
                outputFileFactory = { ext -> videoStorage.createFileForStream(itemId, ext) }
            )
            res.onSuccess { file ->
                updateFeedItem(itemId) {
                    it.copy(status = "completed", progressLabel = "Saved from Web Tools", localFilePath = file.absolutePath)
                }
                showToast("Saved to Create feed!")
            }.onFailure { err ->
                updateFeedItem(itemId) {
                    it.copy(status = "failed", progressLabel = "Save failed", errorMessage = err.message)
                }
                showToast("Could not download: ${err.message}")
            }
            repository.saveStudioFeed(_uiState.value.studioFeed)
        }
    }

    fun deleteFeedItem(item: StudioFeedItem) {
        videoStorage.deleteFile(item.localFilePath)
        val remaining = _uiState.value.studioFeed.filterNot { it.id == item.id }
        repository.saveStudioFeed(remaining)
        _uiState.update { it.copy(studioFeed = remaining) }
    }

    fun shareFeedMedia(item: StudioFeedItem) {
        val path = item.localFilePath ?: return
        val file = File(path)
        if (!file.exists()) {
            showToast("File no longer exists on device.")
            return
        }
        runCatching {
            val uri = videoStorage.getShareUri(file)
            val mime = videoStorage.guessMimeType(file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, "Share ${item.kind.label}").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            getApplication<Application>().startActivity(chooser)
        }.onFailure {
            showToast("Unable to share: ${it.message}")
        }
    }

    fun onDetectedWebMedia(list: List<DetectedWebMedia>) {
        _uiState.update { state ->
            state.copy(detectedWebMedia = (state.detectedWebMedia + list).distinctBy { it.url }.takeLast(24))
        }
    }

    fun onAdBlocked() {
        _uiState.update { it.copy(blockedAdsCount = it.blockedAdsCount + 1) }
    }

    fun setWebPageNotice(notice: String?) = _uiState.update { it.copy(webPageNotice = notice) }

    fun toggleWebDesktopMode() = _uiState.update {
        it.copy(webDesktopMode = !it.webDesktopMode, webReloadToken = it.webReloadToken + 1)
    }

    fun toggleWebBlockAds() = _uiState.update {
        val next = !it.webBlockAds
        it.copy(
            webBlockAds = next,
            blockedAdsCount = if (next) it.blockedAdsCount else 0,
            webReloadToken = it.webReloadToken + 1,
            toastMessage = if (next) "Clean View ad/popup filter ON" else "Clean View ad/popup filter OFF"
        )
    }

    fun clearWebViewCookies() {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        showToast("Browser cookie jar cleared.")
    }

    fun clearActiveFeed() {
        val key = _uiState.value.activeSession?.providerKey ?: return
        val remaining = _uiState.value.studioFeed.filterNot { it.providerKey == key }
        repository.saveStudioFeed(remaining)
        _uiState.update { it.copy(studioFeed = remaining, toastMessage = "Feed cleared.") }
    }

    fun wipeAllData() {
        repository.wipeAll()
        clearWebViewCookies()
        val defaults = Presets.defaultSessions()
        _uiState.value = AppUiState(
            sessions = defaults,
            activeSessionId = defaults.firstOrNull()?.id,
            webCurrentToolUrl = defaults.firstOrNull()?.effectiveVideoPageUrl.orEmpty(),
            toastMessage = "All cookies & history wiped."
        )
    }
}
