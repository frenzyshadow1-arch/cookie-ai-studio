package com.cookieaistudio.app

import com.cookieaistudio.app.core.ChatAdapterConfig
import com.cookieaistudio.app.core.JsonPathExtractor
import com.cookieaistudio.app.core.ResponseMode
import com.cookieaistudio.app.core.ResponseParser
import com.cookieaistudio.app.core.TemplateEngine
import com.cookieaistudio.app.core.VideoDetectorScripts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateAndParserTest {

    @Test
    fun templateEngineEscapesQuotesNewlinesAndUnicode() {
        val template = """{"model":"{{model}}","prompt":"{{prompt}}"}"""
        val rendered = TemplateEngine.renderJson(
            template,
            mapOf("model" to "m1", "prompt" to "Namaste \"duniya\"\nLine 2")
        )
        val extracted = JsonPathExtractor.extractString(rendered, "prompt")
        assertEquals("Namaste \"duniya\"\nLine 2", extracted)
    }

    @Test
    fun jsonPathExtractsNestedArraysAndWildcards() {
        val json = """
            {"data":[{"id":"gpt-x"},{"id":"video-z"}],"output":{"videos":[{"url":"https://cdn.example.com/v1.mp4"}]}}
        """.trimIndent()
        assertEquals(listOf("gpt-x", "video-z"), JsonPathExtractor.extractAllStrings(json, "data[*].id"))
        assertEquals("https://cdn.example.com/v1.mp4", JsonPathExtractor.extractString(json, "$.output.videos[0].url"))
    }

    @Test
    fun responseParserHandlesOpenAiJsonSseAndModels() {
        val adapter = ChatAdapterConfig(responseMode = ResponseMode.AUTO)

        val openAiJson = """{"choices":[{"message":{"content":"Hello from cookie session!"}}]}"""
        assertEquals("Hello from cookie session!", ResponseParser.extractChatText(openAiJson, adapter))

        val sse = """
            data: {"choices":[{"delta":{"content":"Hello "}}]}

            data: {"choices":[{"delta":{"content":"world!"}}]}

            data: [DONE]
        """.trimIndent()
        assertEquals("Hello world!", ResponseParser.extractChatText(sse, adapter))

        val models = ResponseParser.extractModelIds("""{"data":[{"id":"model-a"},{"id":"model-b"}]}""")
        assertEquals(listOf("model-a", "model-b"), models)
    }

    @Test
    fun loginAndChallengeDetectionWorks() {
        val (login, challenge) = ResponseParser.looksLikeLoginOrChallenge(
            "https://example.com/signin",
            200,
            "<form><input type=\"password\" /></form>"
        )
        assertTrue(login)
        assertEquals(false, challenge)

        val (_, cfChallenge) = ResponseParser.looksLikeLoginOrChallenge(
            "https://example.com/chat",
            403,
            "<html>Just a moment... verify you are human cf-challenge</html>"
        )
        assertTrue(cfChallenge)
    }

    @Test
    fun videoDetectorScriptsProperlyEscapePrompt() {
        val js = VideoDetectorScripts.buildFillPromptJs("Say \"hi\"\nnow", autoSubmit = true)
        assertTrue(js.contains("""\"hi\""""))
        assertTrue(js.contains("if (true)"))
        assertTrue(VideoDetectorScripts.DETECT_VIDEOS_JS.contains("querySelectorAll('video')"))
    }
}
