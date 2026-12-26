package com.cookieaistudio.app

import com.cookieaistudio.app.core.ChatAdapterConfig
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.ParsedCookie
import com.cookieaistudio.app.core.ResponseMode
import com.cookieaistudio.app.core.SessionCookieJar
import com.cookieaistudio.app.core.SiteSession
import com.cookieaistudio.app.core.VideoAdapterConfig
import com.cookieaistudio.app.data.ApiClient
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class MockWebServerIntegrationTest {

    private lateinit var server: MockWebServer
    private lateinit var tempDir: File
    private val apiClient = ApiClient()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        tempDir = Files.createTempDirectory("cookie_ai_test").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    private fun testSession(baseUrl: String, cookies: List<ParsedCookie>): SiteSession {
        return SiteSession(
            name = "Mock AI Web",
            baseUrl = baseUrl,
            cookies = cookies,
            chatAdapter = ChatAdapterConfig(
                endpointUrl = "$baseUrl/api/chat",
                modelsEndpointUrl = "$baseUrl/api/models",
                defaultModel = "mock-chat-v1",
                responseMode = ResponseMode.AUTO,
                useStream = false
            ),
            videoAdapter = VideoAdapterConfig(
                submitEndpointUrl = "$baseUrl/api/video/create",
                pollEndpointTemplate = "$baseUrl/api/video/status/{{job_id}}",
                defaultModel = "mock-video-v1",
                pollIntervalMs = 30L,
                maxPollAttempts = 10,
                jobIdPath = "job_id",
                statusPath = "state",
                resultVideoUrlPath = "output.video_url"
            )
        )
    }

    @Test
    fun endToEndCookieAuthenticatedChatModelsAndAsyncVideoFlow() = runBlocking {
        val baseUrl = server.url("").toString().trimEnd('/')
        val host = CookieParser.extractHost(baseUrl)!!
        val fakeMp4Bytes = byteArrayOf(0, 0, 0, 24, 'f'.code.toByte(), 't'.code.toByte(), 'y'.code.toByte(), 'p'.code.toByte(), 1, 2, 3, 4)
        val pollCount = AtomicInteger(0)

        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val cookie = request.getHeader("Cookie").orEmpty()
                if (!cookie.contains("session=valid_session_123")) {
                    return MockResponse().setResponseCode(401).setBody("""{"error":"Missing or invalid session cookie"}""")
                }
                return when (request.path) {
                    "/" -> MockResponse().setResponseCode(200).setBody("<html><body>OK authenticated</body></html>")
                    "/api/models" -> MockResponse()
                        .setResponseCode(200)
                        .addHeader("Content-Type", "application/json")
                        .setBody("""{"data":[{"id":"mock-chat-v1"},{"id":"mock-pro-v2"}]}""")
                    "/api/chat" -> {
                        val body = request.body.readUtf8()
                        assertTrue("Request body should contain prompt", body.contains("Hello via cookie"))
                        MockResponse()
                            .setResponseCode(200)
                            .addHeader("Content-Type", "application/json")
                            .setBody("""{"choices":[{"message":{"content":"Reply from mock-chat-v1 using cookie!"}}]}""")
                    }
                    "/api/chat-sse" -> MockResponse()
                        .setResponseCode(200)
                        .addHeader("Content-Type", "text/event-stream")
                        .setBody(
                            "data: {\"choices\":[{\"delta\":{\"content\":\"Streamed \"}}]}\n\n" +
                                "data: {\"choices\":[{\"delta\":{\"content\":\"cookie reply!\"}}]}\n\n" +
                                "data: [DONE]\n\n"
                        )
                    "/api/video/create" -> MockResponse()
                        .setResponseCode(202)
                        .addHeader("Content-Type", "application/json")
                        .setBody("""{"job_id":"job_42","state":"queued"}""")
                    "/api/video/status/job_42" -> {
                        val n = pollCount.incrementAndGet()
                        if (n < 2) {
                            MockResponse()
                                .setResponseCode(200)
                                .addHeader("Content-Type", "application/json")
                                .setBody("""{"job_id":"job_42","state":"processing"}""")
                        } else {
                            MockResponse()
                                .setResponseCode(200)
                                .addHeader("Content-Type", "application/json")
                                .setBody("""{"job_id":"job_42","state":"completed","output":{"video_url":"/media/job_42.mp4"}}""")
                        }
                    }
                    "/media/job_42.mp4" -> MockResponse()
                        .setResponseCode(200)
                        .addHeader("Content-Type", "video/mp4")
                        .setBody(Buffer().write(fakeMp4Bytes))
                    else -> MockResponse().setResponseCode(404)
                }
            }
        }

        val cookies = CookieParser.parse("session=valid_session_123; csrf=abc", baseUrl).cookies
        assertEquals(host, cookies.first().domain)
        val session = testSession(baseUrl, cookies)

        // 1. Diagnostics
        val diag = apiClient.runDiagnostics(session, baseUrl)
        assertTrue(diag.ok)
        assertEquals(200, diag.statusCode)
        assertEquals(2, diag.cookiesSentCount)

        // 2. Models discovery
        val models = apiClient.fetchModels(session).getOrThrow()
        assertEquals(listOf("mock-chat-v1", "mock-pro-v2"), models)

        // 3. JSON Chat
        val chatRes = apiClient.sendChat(session, "Hello via cookie", "mock-chat-v1")
        assertTrue(chatRes.ok)
        assertEquals("Reply from mock-chat-v1 using cookie!", chatRes.replyText)

        // 4. Streaming SSE Chat
        val streamChunks = mutableListOf<String>()
        val sseSession = session.copy(
            chatAdapter = session.chatAdapter.copy(endpointUrl = "$baseUrl/api/chat-sse", useStream = true)
        )
        val sseRes = apiClient.sendChat(sseSession, "Stream test", "mock-chat-v1") { chunk ->
            streamChunks.add(chunk)
        }
        assertTrue(sseRes.ok)
        assertEquals("Streamed cookie reply!", sseRes.replyText)
        assertTrue(streamChunks.isNotEmpty())

        // 5. Async Video Generation (submit -> poll -> download MP4 using cookie auth)
        val progressStates = mutableListOf<String>()
        val videoRes = apiClient.generateVideo(
            session = session,
            prompt = "A futuristic skyline at sunset",
            model = "mock-video-v1",
            durationSec = 5,
            aspectRatio = "16:9",
            outputFileFactory = { ext -> File(tempDir, "out.$ext") },
            onProgress = { status, _, _ -> progressStates.add(status) }
        )
        assertTrue("Expected video generation success: ${videoRes.errorMessage}", videoRes.ok)
        assertEquals("completed", videoRes.status)
        assertEquals("job_42", videoRes.remoteJobId)
        assertNotNull(videoRes.downloadedFile)
        assertTrue(videoRes.downloadedFile!!.exists())
        assertTrue(fakeMp4Bytes.contentEquals(videoRes.downloadedFile!!.readBytes()))
        assertTrue(progressStates.contains("submitting"))
        assertTrue(progressStates.contains("polling"))
        assertTrue(progressStates.contains("downloading"))

        // 6. Unauthorized check when cookie is missing
        val badSession = testSession(baseUrl, emptyList())
        val unauthChat = apiClient.sendChat(badSession, "Should fail", "mock-chat-v1")
        assertFalse(unauthChat.ok)
        assertEquals(401, unauthChat.statusCode)
    }

    @Test
    fun cookieJarNeverLeaksCookiesAcrossDomains() {
        val jar = SessionCookieJar(
            listOf(ParsedCookie(name = "secret", value = "only-for-a", domain = "site-a.example", secure = true))
        )
        val forA = jar.loadForRequest("https://site-a.example/api".toHttpUrl())
        val forB = jar.loadForRequest("https://site-b.example/api".toHttpUrl())
        assertEquals(1, forA.size)
        assertEquals("secret", forA[0].name)
        assertTrue(forB.isEmpty())
    }
}
