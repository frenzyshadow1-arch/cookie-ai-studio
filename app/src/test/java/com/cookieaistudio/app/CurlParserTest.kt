package com.cookieaistudio.app

import com.cookieaistudio.app.core.CurlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CurlParserTest {

    @Test
    fun parsesChromeDevToolsMultilineCurl() {
        val cmd = """
            curl 'https://chat.example.com/api/v1/completions' \
              -H 'content-type: application/json' \
              -H 'x-csrf-token: tok123' \
              -b 'sid=session_abc; prefs=dark' \
              --data-raw '{"model":"fast-llm","prompt":"hello world"}' \
              --compressed
        """.trimIndent()

        val parsed = CurlParser.parse(cmd)
        assertEquals("https://chat.example.com/api/v1/completions", parsed.url)
        assertEquals("POST", parsed.method)
        assertEquals("tok123", parsed.headers["x-csrf-token"])
        assertEquals(2, parsed.cookies.size)
        assertEquals("sid", parsed.cookies[0].name)
        assertEquals("session_abc", parsed.cookies[0].value)
        assertTrue(parsed.body!!.contains("fast-llm"))
    }

    @Test
    fun parsesCookieHeaderFlagWithoutBFlag() {
        val cmd = """curl -X POST "https://video.example.org/gen" -H "Cookie: auth=my_jwt; lang=en" -d '{"prompt":"ocean"}'"""
        val parsed = CurlParser.parse(cmd)
        assertEquals("POST", parsed.method)
        assertEquals(2, parsed.cookies.size)
        assertTrue(parsed.headers.keys.none { it.equals("cookie", ignoreCase = true) })
        assertEquals("video.example.org", parsed.cookies[0].domain)
    }
}
