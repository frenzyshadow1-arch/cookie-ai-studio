package com.cookieaistudio.app

import com.cookieaistudio.app.core.AdFilter
import com.cookieaistudio.app.core.CookieParser
import com.cookieaistudio.app.core.ImageAdapterConfig
import com.cookieaistudio.app.core.Presets
import com.cookieaistudio.app.core.SiteSession
import com.cookieaistudio.app.data.ApiClient
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.Base64

class StudioFeaturesTest {

    private lateinit var server: MockWebServer
    private lateinit var tempDir: File
    private val apiClient = ApiClient()

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        tempDir = Files.createTempDirectory("cookie_studio_v2").toFile()
    }

    @After
    fun tearDown() {
        server.shutdown()
        tempDir.deleteRecursively()
    }

    @Test
    fun adFilterBlocksThirdPartyAdsButAllowsSameOrigin() {
        assertTrue(AdFilter.shouldBlockUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "https://veoaifree.com/"))
        assertTrue(AdFilter.shouldBlockUrl("https://www.popads.net/pop.js", "https://veoaifree.com/"))
        assertTrue(AdFilter.shouldBlockUrl("https://cdn.highperformanceformat.com/ad.js", "https://veoaifree.com/"))
        assertTrue(AdFilter.shouldBlockUrl("https://sub.doubleclick.net/pixel", "https://veoaifree.com/"))

        assertFalse(AdFilter.shouldBlockUrl("https://veoaifree.com/veo-video-generator/", "https://veoaifree.com/"))
        assertFalse(AdFilter.shouldBlockUrl("https://cdn.veoaifree.com/output.mp4", "https://veoaifree.com/"))
        assertFalse(AdFilter.shouldBlockUrl("https://example.org/video.mp4", "https://veoaifree.com/"))
    }

    @Test
    fun bulkEntryParserHandlesNamedAndPlainLines() {
        val raw = """
            # comment ignored
            main-1|wordpress_logged_in_abc=111
            wordpress_logged_in_def=222
            backup-3|session=xyz
        """.trimIndent()
        val entries = Presets.parseBulkEntries(raw, prefix = "acc")
        assertEquals(3, entries.size)
        assertEquals("main-1", entries[0].name)
        assertEquals("wordpress_logged_in_abc=111", entries[0].rawCookie)
        assertEquals("acc-2", entries[1].name)
        assertEquals("backup-3", entries[2].name)
    }

    @Test
    fun veoAiFreeTemplateMatchesRequiredCookieAndTools() {
        val veo = Presets.veoAiFreeTemplate()
        assertEquals("https://veoaifree.com", veo.baseUrl)
        assertEquals("wordpress_logged_in", veo.requiredCookieName)
        assertTrue(veo.toolLinks.isNotEmpty())
        assertTrue(veo.blockAds)
        assertFalse(veo.hasRequiredCookie())

        val withCookie = veo.copy(
            cookies = CookieParser.parse("wordpress_logged_in_12345=token_val", "https://veoaifree.com").cookies
        )
        assertTrue(withCookie.hasRequiredCookie())
    }

    @Test
    fun diagnosticFlagsMissingRequiredCookie() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>OK</html>"))
        val baseUrl = server.url("").toString().trimEnd('/')
        val session = SiteSession(
            name = "test",
            baseUrl = baseUrl,
            requiredCookieName = "wordpress_logged_in",
            cookies = CookieParser.parse("other_cookie=123", baseUrl).cookies
        )
        val report = apiClient.runDiagnostics(session, baseUrl)
        assertFalse(report.ok)
        assertEquals("wordpress_logged_in", report.missingRequiredCookie)

        server.enqueue(MockResponse().setResponseCode(200).setBody("<html>OK</html>"))
        val goodSession = session.copy(
            cookies = CookieParser.parse("wordpress_logged_in_abc=tok", baseUrl).cookies
        )
        val okReport = apiClient.runDiagnostics(goodSession, baseUrl)
        assertTrue(okReport.ok)
        assertNull(okReport.missingRequiredCookie)
    }

    @Test
    fun generateImageSupportsBase64AndUrlDownload() = runBlocking {
        val fakePng = byteArrayOf(137.toByte(), 80, 78, 71, 13, 10, 26, 10, 1, 2, 3, 4)
        val b64 = Base64.getEncoder().encodeToString(fakePng)
        val baseUrl = server.url("").toString().trimEnd('/')

        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("""{"data":[{"b64_json":"$b64"}]}""")
        )

        val session = SiteSession(
            name = "img-test",
            baseUrl = baseUrl,
            cookies = CookieParser.parse("session=ok", baseUrl).cookies,
            imageAdapter = ImageAdapterConfig(endpointUrl = "$baseUrl/v1/images/generations")
        )
        val res = apiClient.generateImage(
            session = session,
            prompt = "Neon lotus",
            model = "img-v1",
            size = "1024x1024",
            outputFileFactory = { ext -> File(tempDir, "img.$ext") }
        )
        assertTrue("Expected image generation success: ${res.errorMessage}", res.ok)
        assertNotNull(res.downloadedFile)
        assertTrue(fakePng.contentEquals(res.downloadedFile!!.readBytes()))
    }
}
