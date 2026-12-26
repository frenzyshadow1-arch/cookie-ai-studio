package com.cookieaistudio.app.core

/**
 * Clean provider presets matching the user's screenshot workflow:
 * - Veo AI Free (veoaifree.com) with required cookie hint `wordpress_logged_in` & public tool pages
 * - Custom AI Website (paste any URL + session cookie)
 * - OpenAI / Ollama Compatible API (for direct inline Chat + Photo + Video APIs)
 */
object Presets {

    fun parseBulkEntries(raw: String, prefix: String = "acc"): List<BulkCookieEntry> {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val entries = mutableListOf<BulkCookieEntry>()
        lines.forEachIndexed { idx, line ->
            val pipeIdx = line.indexOf('|')
            if (pipeIdx > 0 && pipeIdx < 40 && !line.substring(0, pipeIdx).contains("=")) {
                val label = line.substring(0, pipeIdx).trim()
                val cookie = line.substring(pipeIdx + 1).trim()
                if (cookie.isNotEmpty()) entries.add(BulkCookieEntry(label, cookie))
            } else {
                entries.add(BulkCookieEntry("$prefix-${idx + 1}", line))
            }
        }
        return entries
    }

    fun veoAiFreeTemplate(
        name: String = "main-1",
        priority: Int = 1,
        validationModel: String = ""
    ): SiteSession = SiteSession(
        id = "preset-veo-ai-free",
        providerKey = "veoaifree",
        providerTitle = "Veo AI Free",
        name = name,
        baseUrl = "https://veoaifree.com",
        chatPageUrl = "https://veoaifree.com/",
        imagePageUrl = "https://veoaifree.com/photo-and-image-to-video-generator/",
        videoPageUrl = "https://veoaifree.com/veo-video-generator/",
        requiredCookieName = "wordpress_logged_in",
        validationModel = validationModel,
        priority = priority,
        preferWebMode = true,
        blockAds = true,
        toolLinks = listOf(
            ToolLink("Veo Video", "https://veoaifree.com/veo-video-generator/"),
            ToolLink("Photo to Video", "https://veoaifree.com/photo-and-image-to-video-generator/"),
            ToolLink("All Tools", "https://veoaifree.com/all-ai-video-generators/"),
            ToolLink("Home", "https://veoaifree.com/")
        ),
        chatAdapter = ChatAdapterConfig(
            endpointUrl = "",
            defaultModel = "veo-chat"
        ),
        imageAdapter = ImageAdapterConfig(
            endpointUrl = "",
            defaultModel = "nano-banana"
        ),
        videoAdapter = VideoAdapterConfig(
            submitEndpointUrl = "",
            defaultModel = "veo-3.1"
        )
    )

    fun customWebTemplate(
        title: String = "Custom AI Site",
        baseUrl: String = "https://example.com",
        name: String = "main-1",
        requiredCookieName: String = "",
        priority: Int = 1
    ): SiteSession {
        val root = CookieParser.normalizeBaseUrl(baseUrl)
        val key = (CookieParser.extractHost(root) ?: "custom").replace(".", "-")
        return SiteSession(
            id = "preset-custom-$key",
            providerKey = key,
            providerTitle = title,
            name = name,
            baseUrl = root,
            chatPageUrl = root,
            imagePageUrl = root,
            videoPageUrl = root,
            requiredCookieName = requiredCookieName,
            priority = priority,
            preferWebMode = true,
            blockAds = true,
            toolLinks = listOf(ToolLink("Open Site", root)),
            chatAdapter = openAiChatAdapter(root),
            imageAdapter = openAiImageAdapter(root),
            videoAdapter = asyncVideoAdapter(root)
        )
    }

    fun defaultSessions(): List<SiteSession> = listOf(
        veoAiFreeTemplate(),
        SiteSession(
            id = "preset-openai-compat",
            providerKey = "openai-compat",
            providerTitle = "OpenAI / Local API",
            name = "api-1",
            baseUrl = "http://127.0.0.1:8080",
            priority = 1,
            preferWebMode = false,
            blockAds = true,
            toolLinks = listOf(ToolLink("API Base", "http://127.0.0.1:8080")),
            chatAdapter = openAiChatAdapter("http://127.0.0.1:8080"),
            imageAdapter = openAiImageAdapter("http://127.0.0.1:8080"),
            videoAdapter = asyncVideoAdapter("http://127.0.0.1:8080")
        )
    )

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

    fun openAiImageAdapter(baseUrl: String): ImageAdapterConfig {
        val root = CookieParser.normalizeBaseUrl(baseUrl)
        return ImageAdapterConfig(
            endpointUrl = "$root/v1/images/generations",
            defaultModel = "gpt-image-1",
            bodyTemplate = """{"model":"{{model}}","prompt":"{{prompt}}","size":"{{size}}","n":1}""",
            imageUrlPath = "data[0].url",
            imageBase64Path = "data[0].b64_json"
        )
    }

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
