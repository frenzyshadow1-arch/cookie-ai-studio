package com.cookieaistudio.app.core

import com.google.gson.JsonParser

/**
 * Extracts assistant text, SSE deltas, model IDs, and video URLs from diverse AI APIs.
 */
object ResponseParser {

    private val commonChatPaths = listOf(
        "choices[0].message.content",
        "choices[0].text",
        "message.content",
        "content[0].text",
        "candidates[0].content.parts[0].text",
        "data.reply",
        "data.text",
        "data.message",
        "data.content",
        "reply",
        "response",
        "output_text",
        "output.text",
        "output",
        "answer",
        "text",
        "result"
    )

    private val commonStreamPaths = listOf(
        "choices[0].delta.content",
        "choices[0].text",
        "delta.text",
        "message.content",
        "response",
        "candidates[0].content.parts[0].text",
        "text",
        "token",
        "content"
    )

    private val commonVideoUrlPaths = listOf(
        "video_url",
        "videoUrl",
        "url",
        "output.video_url",
        "output.url",
        "output[0]",
        "data.video_url",
        "data.url",
        "data[0].url",
        "data.videos[0].url",
        "videos[0].url",
        "result.video_url",
        "result.url",
        "assets.video"
    )

    fun extractChatText(body: String, adapter: ChatAdapterConfig): String {
        val trimmed = body.trim()
        if (trimmed.isEmpty()) return ""

        return when (adapter.responseMode) {
            ResponseMode.RAW_TEXT -> trimmed
            ResponseMode.OPENAI_SSE -> parseSseTranscript(trimmed, adapter.streamDeltaPath)
            ResponseMode.NDJSON -> parseNdjsonTranscript(trimmed, adapter.streamDeltaPath)
            ResponseMode.JSON_PATH -> {
                JsonPathExtractor.extractString(trimmed, adapter.responseJsonPath) ?: trimmed
            }
            ResponseMode.OPENAI_JSON -> {
                JsonPathExtractor.extractString(trimmed, "choices[0].message.content")
                    ?: JsonPathExtractor.extractString(trimmed, "choices[0].text")
                    ?: trimmed
            }
            ResponseMode.AUTO -> {
                if (looksLikeSse(trimmed)) {
                    return parseSseTranscript(trimmed, adapter.streamDeltaPath)
                }
                val json = runCatching { JsonParser.parseString(trimmed) }.getOrNull()
                if (json != null && json.isJsonObject) {
                    val configured = adapter.responseJsonPath.takeIf { it.isNotBlank() }
                        ?.let { JsonPathExtractor.extractString(json, it) }
                    if (!configured.isNullOrBlank()) return configured

                    for (path in commonChatPaths) {
                        val hit = JsonPathExtractor.extractString(json, path)
                        if (!hit.isNullOrBlank()) return hit
                    }
                    return trimmed
                }
                if (looksLikeNdjson(trimmed)) {
                    return parseNdjsonTranscript(trimmed, adapter.streamDeltaPath)
                }
                trimmed
            }
        }
    }

    /**
     * Parses a single SSE `data: ...` payload line into a text chunk.
     * Returns null for [DONE], comments, or non-content metadata frames.
     */
    fun extractStreamDelta(dataPayload: String, preferredPath: String = "choices[0].delta.content"): String? {
        val trimmed = dataPayload.trim()
        if (trimmed.isEmpty() || trimmed == "[DONE]") return null

        val json = runCatching { JsonParser.parseString(trimmed) }.getOrNull()
        if (json == null) return trimmed
        if (!json.isJsonObject) return null

        if (preferredPath.isNotBlank()) {
            val hit = JsonPathExtractor.extractString(json, preferredPath)
            if (hit != null) return hit
        }
        for (path in commonStreamPaths) {
            val hit = JsonPathExtractor.extractString(json, path)
            if (hit != null) return hit
        }
        return null
    }

    fun parseSseTranscript(body: String, preferredPath: String = "choices[0].delta.content"): String {
        val out = StringBuilder()
        body.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("data:")) {
                val payload = trimmed.removePrefix("data:").trim()
                extractStreamDelta(payload, preferredPath)?.let(out::append)
            }
        }
        return out.toString()
    }

    fun parseNdjsonTranscript(body: String, preferredPath: String = "message.content"): String {
        val out = StringBuilder()
        body.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("{")) {
                extractStreamDelta(trimmed, preferredPath)?.let(out::append)
            }
        }
        return out.toString()
    }

    fun extractModelIds(body: String, preferredPath: String = "data[*].id"): List<String> {
        val json = runCatching { JsonParser.parseString(body) }.getOrNull() ?: return emptyList()
        val paths = listOf(preferredPath, "data[*].id", "models[*].name", "models[*].id", "[*].id", "[*]")
        for (path in paths.distinct()) {
            if (path.isBlank()) continue
            val hits = JsonPathExtractor.extractAllStrings(json, path)
                .map { it.trim().removePrefix("models/") }
                .filter { it.isNotEmpty() && !it.startsWith("{") }
                .distinct()
            if (hits.isNotEmpty()) return hits
        }
        return emptyList()
    }

    fun extractVideoUrl(body: String, preferredPaths: List<String>): String? {
        val json = runCatching { JsonParser.parseString(body) }.getOrNull() ?: return null
        val allPaths = (preferredPaths + commonVideoUrlPaths).filter { it.isNotBlank() }.distinct()
        for (path in allPaths) {
            val candidate = JsonPathExtractor.extractString(json, path)?.trim()
            if (!candidate.isNullOrBlank() &&
                (candidate.startsWith("http://") || candidate.startsWith("https://") || candidate.startsWith("/"))
            ) {
                return candidate
            }
        }
        return null
    }

    fun looksLikeLoginOrChallenge(url: String, statusCode: Int, body: String): Pair<Boolean, Boolean> {
        val lowerUrl = url.lowercase()
        val lowerBody = body.take(4000).lowercase()

        val loginWall = statusCode == 401 ||
            lowerUrl.contains("/login") ||
            lowerUrl.contains("/signin") ||
            lowerUrl.contains("/sign-in") ||
            (lowerBody.contains("type=\"password\"") && lowerBody.contains("<form"))

        val challenge = lowerBody.contains("cf-challenge") ||
            lowerBody.contains("just a moment") ||
            lowerBody.contains("verify you are human") ||
            lowerBody.contains("g-recaptcha") ||
            lowerBody.contains("hcaptcha") ||
            lowerBody.contains("turnstile")

        return loginWall to challenge
    }

    private fun looksLikeSse(body: String): Boolean {
        return body.startsWith("data:") || body.contains("\ndata: ")
    }

    private fun looksLikeNdjson(body: String): Boolean {
        val lines = body.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return lines.size >= 2 && lines.all { it.startsWith("{") && it.endsWith("}") }
    }
}
