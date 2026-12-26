package com.cookieaistudio.app.core

import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Domain-isolated in-memory CookieJar backed by the active session's parsed cookies.
 * Ensures cookies for domain A are never sent to domain B.
 */
class SessionCookieJar(
    initialCookies: List<ParsedCookie> = emptyList(),
    private val clockEpochSec: () -> Long = { System.currentTimeMillis() / 1000L }
) : CookieJar {

    private val cookies = CopyOnWriteArrayList(initialCookies)

    fun replaceCookies(newCookies: List<ParsedCookie>) {
        cookies.clear()
        cookies.addAll(newCookies)
    }

    fun snapshot(): List<ParsedCookie> = cookies.toList()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        val host = url.host
        cookies.forEach { incoming ->
            val converted = ParsedCookie(
                name = incoming.name,
                value = incoming.value,
                domain = incoming.domain.ifBlank { host },
                path = incoming.path.ifBlank { "/" },
                expiresAtEpochSec = if (incoming.persistent) incoming.expiresAt / 1000L else null,
                secure = incoming.secure,
                httpOnly = incoming.httpOnly,
                hostOnly = incoming.hostOnly
            )
            this.cookies.removeAll { existing ->
                existing.name == converted.name &&
                    existing.domain.removePrefix(".").equals(converted.domain.removePrefix("."), true) &&
                    existing.path == converted.path
            }
            if (!converted.isExpired(clockEpochSec())) {
                this.cookies.add(converted)
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val matched = CookieParser.matchingCookies(
            cookies = cookies.toList(),
            url = url.toString(),
            nowEpochSec = clockEpochSec()
        )
        return matched.mapNotNull { pc ->
            val cleanDomain = pc.domain.trim().removePrefix(".")
            if (cleanDomain.isBlank()) return@mapNotNull null
            runCatching {
                val builder = Cookie.Builder()
                    .name(pc.name)
                    .value(pc.value)
                    .path(pc.path.ifBlank { "/" })
                if (pc.hostOnly) {
                    builder.hostOnlyDomain(cleanDomain)
                } else {
                    builder.domain(cleanDomain)
                }
                if (pc.secure && url.isHttps) builder.secure()
                if (pc.httpOnly) builder.httpOnly()
                pc.expiresAtEpochSec?.takeIf { it > 0L }?.let {
                    builder.expiresAt(it * 1000L)
                }
                builder.build()
            }.getOrNull()
        }
    }
}
