package com.cookieaistudio.app.core

/**
 * Starter presets showing both Universal Web Session Mode and configurable API Adapter templates.
 * No fake bypasses or undocumented private exploits are hardcoded.
 */
object Presets {

    fun defaultSessions(): List<SiteSession> = listOf(
        SiteSession(
            id = "preset-universal-web",
            name = "Universal AI Web Session",
            baseUrl = "https://example.com",
            chatPageUrl = "https://example.com",
            videoPageUrl = "https://example.com",
            preferWebMode = true,
            chatAdapter = ChatAdapterConfig(
                endpointUrl = "https://example.com/api/chat/completions",
                modelsEndpointUrl = "https://example.com/api/models",
                defaultModel = "auto",
                responseMode = ResponseMode.AUTO,
                useStream = true
            ),
            videoAdapter = VideoAdapterConfig(
                submitEndpointUrl = "https://example.com/api/videos/generations",
                pollEndpointTemplate = "https://example.com/api/videos/generations/{{job_id}}",
                defaultModel = "video-default"
            )
        ),
        SiteSession(
            id = "preset-openai-compat",
            name = "OpenAI-Compatible + Video API",
            baseUrl = "http://127.0.0.1:8080",
            preferWebMode = false,
            chatAdapter = ChatAdapterConfig(
                endpointUrl = "http://127.0.0.1:8080/v1/chat/completions",
                modelsEndpointUrl = "http://127.0.0.1:8080/v1/models",
                defaultModel = "gpt-4o-mini",
                responseMode = ResponseMode.AUTO,
                useStream = false
            ),
            videoAdapter = VideoAdapterConfig(
                submitEndpointUrl = "http://127.0.0.1:8080/v1/videos/generations",
                pollEndpointTemplate = "http://127.0.0.1:8080/v1/videos/{{job_id}}",
                defaultModel = "video-v1",
                directVideoUrlPath = "video_url",
                jobIdPath = "id",
                statusPath = "status",
                resultVideoUrlPath = "output.video_url"
            )
        )
    )

    fun ollamaChatAdapter(baseUrl: String): ChatAdapterConfig {
        val root = CookieParser.normalizeBaseUrl(baseUrl)
        return ChatAdapterConfig(
            endpointUrl = "$root/api/chat",
            modelsEndpointUrl = "$root/api/tags",
            defaultModel = "llama3.2",
            bodyTemplate = """{"model":"{{model}}","messages":[{"role":"user","content":"{{prompt}}"}],"stream":false}""",
            responseMode = ResponseMode.JSON_PATH,
            responseJsonPath = "message.content",
            modelsJsonPath = "models[*].name",
            useStream = false
        )
    }

    fun openAiChatAdapter(baseUrl: String): ChatAdapterConfig {
        val root = CookieParser.normalizeBaseUrl(baseUrl)
        return ChatAdapterConfig(
            endpointUrl = "$root/v1/chat/completions",
            modelsEndpointUrl = "$root/v1/models",
            defaultModel = "auto",
            bodyTemplate = """{"model":"{{model}}","messages":[{"role":"user","content":"{{prompt}}"}],"stream":false}""",
            responseMode = ResponseMode.AUTO,
            responseJsonPath = "choices[0].message.content",
            streamDeltaPath = "choices[0].delta.content",
            modelsJsonPath = "data[*].id",
            useStream = false
        )
    }

    fun asyncVideoAdapter(baseUrl: String): VideoAdapterConfig {
        val root = CookieParser.normalizeBaseUrl(baseUrl)
        return VideoAdapterConfig(
            submitEndpointUrl = "$root/v1/videos/generations",
            pollEndpointTemplate = "$root/v1/videos/generations/{{job_id}}",
            defaultModel = "video-v1",
            bodyTemplate = """{"model":"{{model}}","prompt":"{{prompt}}","duration":{{duration}},"aspect_ratio":"{{aspect_ratio}}"}""",
            directVideoUrlPath = "video_url",
            jobIdPath = "id",
            statusPath = "status",
            resultVideoUrlPath = "output.video_url"
        )
    }
}
