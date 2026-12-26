package com.cookieaistudio.app

import com.cookieaistudio.app.core.CookieFormat
import com.cookieaistudio.app.core.CookieParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieParserTest {

    private val futureEpoch = (System.currentTimeMillis() / 1000L) + 86400L * 30
    private val pastEpoch = (System.currentTimeMillis() / 1000L) - 3600L

    @Test
    fun parsesCookieEditorJsonArray() {
        val json = """
            [
              {"name":"session_id","value":"abc123","domain":".example.com","path":"/","secure":true,"httpOnly":true,"expirationDate":$futureEpoch},
              {"name":"expired_tok","value":"old","domain":"example.com","path":"/","secure":true,"httpOnly":false,"expirationDate":$pastEpoch}
            ]
        """.trimIndent()

        val result = CookieParser.parse(json, "https://example.com")
        assertEquals(CookieFormat.JSON, result.format)
        assertEquals(2, result.cookies.size)
        assertEquals(1, result.expiredCount)
        assertTrue(result.cookies[0].httpOnly)
        assertTrue(result.cookies[0].looksLikeAuthCookie())

        val header = CookieParser.buildCookieHeader(result.cookies, "https://app.example.com/chat")
        assertEquals("session_id=abc123", header)
    }

    @Test
    fun parsesNetscapeCookiesIncludingHttpOnly() {
        val netscape = """
            # Netscape HTTP Cookie File
            #HttpOnly_.example.org	TRUE	/	TRUE	$futureEpoch	__Secure-auth	tok_999
            example.org	FALSE	/api	FALSE	0	theme	dark
        """.trimIndent()

        val result = CookieParser.parse(netscape, "https://example.org")
        assertEquals(CookieFormat.NETSCAPE, result.format)
        assertEquals(2, result.cookies.size)
        assertTrue(result.cookies[0].httpOnly)
        assertEquals("__Secure-auth=tok_999", CookieParser.buildCookieHeader(result.cookies, "https://sub.example.org/home"))
        assertTrue(
            CookieParser.buildCookieHeader(result.cookies, "https://example.org/api/v1")
                .contains("theme=dark")
        )
    }

    @Test
    fun parsesSetCookieLines() {
        val raw = """
            Set-Cookie: sid=xyz789; Domain=.myapp.io; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=3600
            Set-Cookie: csrftoken=csrf_1; Path=/; Secure
        """.trimIndent()

        val result = CookieParser.parse(raw, "https://myapp.io")
        assertEquals(CookieFormat.SET_COOKIE, result.format)
        assertEquals(2, result.cookies.size)
        assertTrue(result.cookies[0].httpOnly)
        assertEquals("Lax", result.cookies[0].sameSite)
        assertEquals("myapp.io", result.cookies[1].domain)
    }

    @Test
    fun parsesRawCookieHeaderAndIsolatesDomains() {
        val raw = "Cookie: alpha=1; beta=2; session=secret_val"
        val result = CookieParser.parse(raw, "https://site-a.example")
        assertEquals(CookieFormat.COOKIE_HEADER, result.format)
        assertEquals(3, result.cookies.size)

        val matchedA = CookieParser.buildCookieHeader(result.cookies, "https://site-a.example/v1/chat")
        val matchedB = CookieParser.buildCookieHeader(result.cookies, "https://site-b.example/v1/chat")
        assertTrue(matchedA.contains("session=secret_val"))
        assertEquals("", matchedB)
    }

    @Test
    fun domainAndPathMatchingAreStrict() {
        assertTrue(CookieParser.domainMatches(".example.com", "sub.example.com", false))
        assertTrue(CookieParser.domainMatches("example.com", "example.com", true))
        assertFalse(CookieParser.domainMatches("example.com", "evil-example.com", false))
        assertFalse(CookieParser.domainMatches("example.com", "sub.example.com", true))
        assertTrue(CookieParser.pathMatches("/api", "/api/chat"))
        assertFalse(CookieParser.pathMatches("/api", "/apiv2/chat"))
    }
}
