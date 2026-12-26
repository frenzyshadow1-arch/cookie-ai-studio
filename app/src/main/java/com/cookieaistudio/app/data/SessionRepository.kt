package com.cookieaistudio.app.data

import android.content.Context
import com.cookieaistudio.app.core.ChatMessage
import com.cookieaistudio.app.core.Presets
import com.cookieaistudio.app.core.SiteSession
import com.cookieaistudio.app.core.VideoGenerationItem
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class SessionRepository(
    context: Context,
    private val cryptoBox: CryptoBox = AndroidKeystoreCryptoBox()
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    fun loadSessions(): List<SiteSession> {
        val raw = prefs.getString(KEY_SESSIONS, null) ?: return Presets.defaultSessions()
        val decoded = cryptoBox.decrypt(raw) ?: return Presets.defaultSessions()
        return runCatching {
            val type = object : TypeToken<List<SiteSession>>() {}.type
            val list: List<SiteSession>? = gson.fromJson(decoded, type)
            if (list.isNullOrEmpty()) Presets.defaultSessions() else list
        }.getOrDefault(Presets.defaultSessions())
    }

    fun saveSessions(sessions: List<SiteSession>) {
        val json = gson.toJson(sessions)
        prefs.edit().putString(KEY_SESSIONS, cryptoBox.encrypt(json)).apply()
    }

    fun loadActiveSessionId(): String? = prefs.getString(KEY_ACTIVE_SESSION, null)

    fun saveActiveSessionId(id: String?) {
        prefs.edit().putString(KEY_ACTIVE_SESSION, id).apply()
    }

    fun loadMessages(): List<ChatMessage> {
        val raw = prefs.getString(KEY_MESSAGES, null) ?: return emptyList()
        val decoded = cryptoBox.decrypt(raw) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<ChatMessage>>() {}.type
            gson.fromJson<List<ChatMessage>>(decoded, type).orEmpty()
        }.getOrDefault(emptyList())
    }

    fun saveMessages(messages: List<ChatMessage>) {
        val trimmed = if (messages.size > 300) messages.takeLast(300) else messages
        prefs.edit().putString(KEY_MESSAGES, cryptoBox.encrypt(gson.toJson(trimmed))).apply()
    }

    fun loadVideos(): List<VideoGenerationItem> {
        val raw = prefs.getString(KEY_VIDEOS, null) ?: return emptyList()
        val decoded = cryptoBox.decrypt(raw) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<VideoGenerationItem>>() {}.type
            gson.fromJson<List<VideoGenerationItem>>(decoded, type).orEmpty()
        }.getOrDefault(emptyList())
    }

    fun saveVideos(videos: List<VideoGenerationItem>) {
        val trimmed = if (videos.size > 100) videos.takeLast(100) else videos
        prefs.edit().putString(KEY_VIDEOS, cryptoBox.encrypt(gson.toJson(trimmed))).apply()
    }

    fun wipeAll() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val PREFS_NAME = "cookie_ai_studio_vault"
        private const val KEY_SESSIONS = "sessions_enc"
        private const val KEY_ACTIVE_SESSION = "active_session_id"
        private const val KEY_MESSAGES = "messages_enc"
        private const val KEY_VIDEOS = "videos_enc"
    }
}
