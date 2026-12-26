package com.cookieaistudio.app.core

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.URI
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Universal cookie parser supporting:
 * 1. JSON array or object (Cookie-Editor, EditThisCookie, DevTools export)
 * 2. Netscape cookies.txt (including #HttpOnly_ lines)
 * 3. Set-Cookie header lines
 * 4. Raw HTTP Cookie: header string (name=value; name2=value2)
 * 5. cURL commands (delegates to CurlParser)
 */
object CookieParser {

    fun parse(rawInput: String, defaultUrl: String = ""): CookieParseResult {
        val input = rawInput.trim()
        if (input.isEmpty()) {
            return CookieParseResult(CookieFormat.UNKNOWN, emptyList(), listOf("No cookie text provided."))
        }

        val defaultDomain = extractHost(defaultUrl).orEmpty()
        val nowSec = System.currentTimeMillis() / 1000L

        val result = when {
            looksLikeCurl(input) -> {
                val parsed = CurlParser.parse(input)
                CookieParseResult(
                    format = CookieFormat.CURL,
                    cookies = parsed.cookies,
                    warnings = parsed.warnings + if (parsed.cookies.isEmpty()) {
                        listOf("No Cookie header or -b flag found inside the cURL command.")
                    } else emptyList()
                )
            }
            input.startsWith("[") || input.startsWith("{") -> parseJson(input, defaultDomain)
            looksLikeNetscape(input) -> parseNetscape(input)
            looksLikeSetCookieLines(input) -> parseSetCookieLines(input, defaultDomain, nowSec)
            else -> parseCookieHeader(input, defaultDomain)
        }

        val deduped = deduplicate(result.cookies)
        val expiredCount = deduped.count { it.isExpired(nowSec) }
        val warnings = result.warnings.toMutableList()
        if (deduped.any { it.domain.isBlank() }) {
            warnings.add("Some cookies are missing a domain — set a Site URL to bind them safely.")
        }
        if (expiredCount > 0) {
            warnings.add("$expiredCount cookie(s) appear expired and will be skipped on requests.")
        }
        return result.copy(
            cookies = deduped,
            warnings = warnings,
            expiredCount = expiredCount
        )
    }

    fun extractHost(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val normalized = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return runCatching { URI(normalized).host?.lowercase(Locale.ROOT) }.getOrNull()
    }

    fun normalizeBaseUrl(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        return withScheme.trimEnd('/')
    }

    fun domainMatches(cookieDomain: String, host: String, hostOnly: Boolean = false): Boolean {
        val targetHost = host.lowercase(Locale.ROOT).trim().trimEnd('.')
        val rawDomain = cookieDomain.lowercase(Locale.ROOT).trim().trimEnd('.')
        if (rawDomain.isEmpty() || targetHost.isEmpty()) return false

        val cleanDomain = rawDomain.removePrefix(".")
        if (targetHost == cleanDomain) return true
        if (hostOnly) return false
        return targetHost.endsWith(".$cleanDomain")
    }

    fun pathMatches(cookiePath: String, requestPath: String): Boolean {
        val cPath = cookiePath.ifBlank { "/" }
        val rPath = requestPath.ifBlank { "/" }
        if (rPath == cPath) return true
        if (rPath.startsWith(cPath)) {
            if (cPath.endsWith("/")) return true
            if (rPath.length > cPath.length && rPath[cPath.length] == '/') return true
        }
        return false
    }

    fun buildCookieHeader(
        cookies: List<ParsedCookie>,
        url: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): String {
        val matching = matchingCookies(cookies, url, nowEpochSec)
        return matching.joinToString("; ") { "${it.name}=${it.value}" }
    }

    fun matchingCookies(
        cookies: List<ParsedCookie>,
        url: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): List<ParsedCookie> {
        val normalized = normalizeBaseUrl(url)
        val uri = runCatching { URI(normalized) }.getOrNull() ?: return emptyList()
        val host = uri.host?.lowercase(Locale.ROOT) ?: return emptyList()
        val isHttps = uri.scheme.equals("https", ignoreCase = true)
        val isLocalhost = host == "localhost" || host == "127.0.0.1" || host == "::1"
        val reqPath = uri.rawPath.orEmpty().ifBlank { "/" }

        // Deduplicate by name, preferring longer path & exact domain match
        val candidates = cookies.filter { cookie ->
            !cookie.isExpired(nowEpochSec) &&
                cookie.name.isNotBlank() &&
                domainMatches(cookie.domain, host, cookie.hostOnly) &&
                pathMatches(cookie.path, reqPath) &&
                (!cookie.secure || isHttps || isLocalhost)
        }

        val byName = linkedMapOf<String, ParsedCookie>()
        candidates.sortedWith(
            compareBy<ParsedCookie> { it.path.length }
                .thenBy { if (it.domain.removePrefix(".").equals(host, true)) 1 else 0 }
        ).forEach { cookie ->
            byName[cookie.name] = cookie
        }
        return byName.values.toList()
    }

    private fun looksLikeCurl(input: String): Boolean {
        val firstLine = input.lineSequence().firstOrNull()?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return firstLine.startsWith("curl ") || firstLine == "curl"
    }

    private fun looksLikeNetscape(input: String): Boolean {
        val lines = input.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.any { it.contains("Netscape HTTP Cookie File", ignoreCase = true) }) return true
        return lines.any { line ->
            val stripped = line.removePrefix("#HttpOnly_")
            !stripped.startsWith("#") && stripped.count { it == '\t' } >= 6
        }
    }

    private fun looksLikeSetCookieLines(input: String): Boolean {
        return input.lines().any { it.trim().startsWith("set-cookie:", ignoreCase = true) }
    }

    private fun parseJson(input: String, defaultDomain: String): CookieParseResult {
        val warnings = mutableListOf<String>()
        val cookies = mutableListOf<ParsedCookie>()
        return try {
            val element: JsonElement = JsonParser.parseString(input)
            when {
                element.isJsonArray -> {
                    element.asJsonArray.forEach { item ->
                        if (item.isJsonObject) {
                            parseCookieObject(item.asJsonObject, defaultDomain)?.let(cookies::add)
                        }
                    }
                }
                element.isJsonObject -> {
                    val obj = element.asJsonObject
                    when {
                        obj.has("cookies") && obj.get("cookies").isJsonArray -> {
                            obj.getAsJsonArray("cookies").forEach { item ->
                                if (item.isJsonObject) {
                                    parseCookieObject(item.asJsonObject, defaultDomain)?.let(cookies::add)
                                }
                            }
                        }
                        obj.has("name") && obj.has("value") -> {
                            parseCookieObject(obj, defaultDomain)?.let(cookies::add)
                        }
                        else -> {
                            // Simple key-value map {"session":"abc","theme":"dark"}
                            obj.entrySet().forEach { (k, v) ->
                                if (k.isNotBlank() && v.isJsonPrimitive) {
                                    cookies.add(
                                        ParsedCookie(
                                            name = k.trim(),
                                            value = v.asString,
                                            domain = defaultDomain,
                                            path = "/",
                                            secure = true
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                else -> warnings.add("JSON input was neither an array nor an object.")
            }
            CookieParseResult(CookieFormat.JSON, cookies, warnings)
        } catch (e: Exception) {
            CookieParseResult(
                CookieFormat.JSON,
                emptyList(),
                listOf("Invalid JSON cookie format: ${e.message ?: "parse error"}")
            )
        }
    }

    private fun parseCookieObject(obj: JsonObject, defaultDomain: String): ParsedCookie? {
        val name = obj.stringOrNull("name")?.trim().orEmpty()
        if (name.isEmpty()) return null
        val value = obj.stringOrNull("value").orEmpty()
        val domain = obj.stringOrNull("domain")?.trim().orEmpty().ifBlank { defaultDomain }
        val path = obj.stringOrNull("path")?.trim().orEmpty().ifBlank { "/" }
        val secure = obj.boolOrDefault("secure", true)
        val httpOnly = obj.boolOrDefault("httpOnly", false)
        val hostOnly = obj.boolOrDefault("hostOnly", false)
        val sameSite = obj.stringOrNull("sameSite")?.takeIf {
            it.isNotBlank() && !it.equals("unspecified", ignoreCase = true)
        }
        val expiration = obj.doubleOrNull("expirationDate")
            ?: obj.doubleOrNull("expires")
            ?: obj.doubleOrNull("expiry")
        val expiresSec = expiration?.let {
            if (it > 10_000_000_000.0) (it / 1000.0).toLong() else it.toLong()
        }
        return ParsedCookie(
            name = name,
            value = value,
            domain = domain,
            path = path,
            expiresAtEpochSec = expiresSec,
            secure = secure,
            httpOnly = httpOnly,
            sameSite = sameSite,
            hostOnly = hostOnly
        )
    }

    private fun parseNetscape(input: String): CookieParseResult {
        val cookies = mutableListOf<ParsedCookie>()
        val warnings = mutableListOf<String>()

        input.lines().forEachIndexed { idx, rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            val isHttpOnly = trimmed.startsWith("#HttpOnly_", ignoreCase = true)
            val line = if (isHttpOnly) trimmed.removePrefix("#HttpOnly_").removePrefix("#httponly_") else trimmed
            if (!isHttpOnly && line.startsWith("#")) return@forEachIndexed

            val cols = line.split('\t')
            if (cols.size < 7) {
                warnings.add("Skipped Netscape line ${idx + 1}: expected 7 tab-separated columns.")
                return@forEachIndexed
            }
            val domain = cols[0].trim()
            val includeSubdomains = cols[1].trim().equals("TRUE", ignoreCase = true)
            val path = cols[2].trim().ifBlank { "/" }
            val secure = cols[3].trim().equals("TRUE", ignoreCase = true)
            val expires = cols[4].trim().toLongOrNull()?.takeIf { it > 0L }
            val name = cols[5].trim()
            val value = cols[6].trim()
            if (name.isNotEmpty()) {
                cookies.add(
                    ParsedCookie(
                        name = name,
                        value = value,
                        domain = domain,
                        path = path,
                        expiresAtEpochSec = expires,
                        secure = secure,
                        httpOnly = isHttpOnly,
                        hostOnly = !includeSubdomains && !domain.startsWith(".")
                    )
                )
            }
        }
        return CookieParseResult(CookieFormat.NETSCAPE, cookies, warnings)
    }

    private fun parseSetCookieLines(input: String, defaultDomain: String, nowSec: Long): CookieParseResult {
        val cookies = mutableListOf<ParsedCookie>()
        val warnings = mutableListOf<String>()

        input.lines().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            val headerValue = if (line.startsWith("set-cookie:", ignoreCase = true)) {
                line.substringAfter(":").trim()
            } else {
                line
            }
            parseSingleSetCookie(headerValue, defaultDomain, nowSec)?.let(cookies::add)
                ?: warnings.add("Skipped malformed Set-Cookie line.")
        }
        return CookieParseResult(CookieFormat.SET_COOKIE, cookies, warnings)
    }

    fun parseSingleSetCookie(
        headerValue: String,
        defaultDomain: String,
        nowSec: Long = System.currentTimeMillis() / 1000L
    ): ParsedCookie? {
        val parts = headerValue.split(";").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val first = parts.first()
        val eqIdx = first.indexOf('=')
        if (eqIdx <= 0) return null
        val name = first.substring(0, eqIdx).trim()
        val value = first.substring(eqIdx + 1).trim()

        var domain = defaultDomain
        var path = "/"
        var secure = false
        var httpOnly = false
        var sameSite: String? = null
        var expires: Long? = null
        var hostOnly = true

        parts.drop(1).forEach { attr ->
            val attrEq = attr.indexOf('=')
            val attrKey = (if (attrEq >= 0) attr.substring(0, attrEq) else attr).trim().lowercase(Locale.ROOT)
            val attrVal = if (attrEq >= 0) attr.substring(attrEq + 1).trim() else ""
            when (attrKey) {
                "domain" -> if (attrVal.isNotEmpty()) {
                    domain = attrVal
                    hostOnly = false
                }
                "path" -> if (attrVal.isNotEmpty()) path = attrVal
                "secure" -> secure = true
                "httponly" -> httpOnly = true
                "samesite" -> if (attrVal.isNotEmpty()) sameSite = attrVal
                "max-age" -> attrVal.toLongOrNull()?.let { delta ->
                    expires = if (delta <= 0) 1L else nowSec + delta
                }
                "expires" -> if (expires == null) {
                    expires = parseHttpDateEpochSec(attrVal)
                }
            }
        }
        return ParsedCookie(
            name = name,
            value = value,
            domain = domain,
            path = path,
            expiresAtEpochSec = expires,
            secure = secure,
            httpOnly = httpOnly,
            sameSite = sameSite,
            hostOnly = hostOnly
        )
    }

    private fun parseCookieHeader(input: String, defaultDomain: String): CookieParseResult {
        val cleaned = input
            .replace(Regex("(?i)^cookie:\\s*"), "")
            .replace("\r\n", "; ")
            .replace("\n", "; ")
        val cookies = mutableListOf<ParsedCookie>()
        val warnings = mutableListOf<String>()

        cleaned.split(";").forEach { segment ->
            val part = segment.trim()
            if (part.isEmpty()) return@forEach
            val eqIdx = part.indexOf('=')
            if (eqIdx <= 0) {
                warnings.add("Ignored non key=value fragment: '$part'")
                return@forEach
            }
            val name = part.substring(0, eqIdx).trim()
            val value = part.substring(eqIdx + 1).trim()
            if (name.isNotEmpty()) {
                cookies.add(
                    ParsedCookie(
                        name = name,
                        value = value,
                        domain = defaultDomain,
                        path = "/",
                        secure = true
                    )
                )
            }
        }
        return CookieParseResult(CookieFormat.COOKIE_HEADER, cookies, warnings)
    }

    private fun deduplicate(cookies: List<ParsedCookie>): List<ParsedCookie> {
        val map = linkedMapOf<String, ParsedCookie>()
        cookies.forEach { cookie ->
            val key = "${cookie.domain.lowercase(Locale.ROOT)}|${cookie.path}|${cookie.name}"
            map[key] = cookie
        }
        return map.values.toList()
    }

    private fun parseHttpDateEpochSec(dateStr: String): Long? {
        val patterns = listOf(
            "EEE, dd MMM yyyy HH:mm:ss zzz",
            "EEE, dd-MMM-yyyy HH:mm:ss zzz",
            "EEE, dd MMM yyyy HH:mm:ss 'GMT'",
            "EEE, dd-MMM-yy HH:mm:ss zzz",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            runCatching {
                val fmt = SimpleDateFormat(pattern, Locale.US)
                fmt.timeZone = TimeZone.getTimeZone("GMT")
                val parsed = fmt.parse(dateStr)
                if (parsed != null) return parsed.time / 1000L
            }
        }
        return null
    }

    private fun JsonObject.stringOrNull(key: String): String? {
        val el = get(key) ?: return null
        if (el.isJsonNull) return null
        return runCatching { el.asString }.getOrNull()
    }

    private fun JsonObject.boolOrDefault(key: String, default: Boolean): Boolean {
        val el = get(key) ?: return default
        if (el.isJsonNull) return default
        return runCatching { el.asBoolean }.getOrDefault(default)
    }

    private fun JsonObject.doubleOrNull(key: String): Double? {
        val el = get(key) ?: return null
        if (el.isJsonNull) return null
        return runCatching { el.asDouble }.getOrNull()
    }
}
