package com.cookieaistudio.app.core

/**
 * Parses Chrome DevTools / bash "Copy as cURL" commands into URL, method, headers,
 * cookies, and request body so users can configure any legitimate endpoint quickly.
 */
object CurlParser {

    fun parse(rawInput: String): ParsedCurlRequest {
        val warnings = mutableListOf<String>()
        val normalized = rawInput
            .replace("\\\r\n", " ")
            .replace("\\\n", " ")
            .replace("^\r\n", " ") // PowerShell / cmd continuation
            .replace("^\n", " ")
            .trim()

        val tokens = tokenize(normalized)
        if (tokens.isEmpty() || !tokens.first().equals("curl", ignoreCase = true)) {
            return ParsedCurlRequest(
                url = "",
                warnings = listOf("Input does not start with 'curl'.")
            )
        }

        var url = ""
        var method: String? = null
        val headers = linkedMapOf<String, String>()
        val cookies = mutableListOf<ParsedCookie>()
        val bodyParts = mutableListOf<String>()
        val cookieRawValues = mutableListOf<String>()

        var i = 1
        while (i < tokens.size) {
            val tok = tokens[i]
            when {
                tok == "-X" || tok == "--request" -> {
                    if (i + 1 < tokens.size) {
                        method = tokens[++i].uppercase()
                    }
                }
                tok == "-H" || tok == "--header" -> {
                    if (i + 1 < tokens.size) {
                        val header = tokens[++i]
                        val colon = header.indexOf(':')
                        if (colon > 0) {
                            val key = header.substring(0, colon).trim()
                            val value = header.substring(colon + 1).trim()
                            if (key.equals("cookie", ignoreCase = true)) {
                                cookieRawValues.add(value)
                            } else if (!key.startsWith(":")) {
                                headers[key] = value
                            }
                        }
                    }
                }
                tok == "-b" || tok == "--cookie" -> {
                    if (i + 1 < tokens.size) {
                        cookieRawValues.add(tokens[++i])
                    }
                }
                tok == "-d" || tok == "--data" || tok == "--data-raw" ||
                    tok == "--data-binary" || tok == "--data-urlencode" -> {
                    if (i + 1 < tokens.size) {
                        bodyParts.add(tokens[++i])
                        if (method == null) method = "POST"
                    }
                }
                tok == "-A" || tok == "--user-agent" -> {
                    if (i + 1 < tokens.size) {
                        headers["User-Agent"] = tokens[++i]
                    }
                }
                tok == "-e" || tok == "--referer" -> {
                    if (i + 1 < tokens.size) {
                        headers["Referer"] = tokens[++i]
                    }
                }
                tok == "--url" -> {
                    if (i + 1 < tokens.size) {
                        url = tokens[++i]
                    }
                }
                tok == "-u" || tok == "--user" || tok == "-o" || tok == "--output" ||
                    tok == "-m" || tok == "--max-time" -> {
                    if (i + 1 < tokens.size) i++
                }
                tok.startsWith("--data-raw=") -> {
                    bodyParts.add(tok.removePrefix("--data-raw="))
                    if (method == null) method = "POST"
                }
                tok.startsWith("--data=") -> {
                    bodyParts.add(tok.removePrefix("--data="))
                    if (method == null) method = "POST"
                }
                tok.startsWith("--url=") -> {
                    url = tok.removePrefix("--url=")
                }
                tok.startsWith("-") -> {
                    // Ignore boolean flags such as --compressed, -s, -L, -i
                }
                else -> {
                    if (url.isEmpty() && (tok.startsWith("http://") || tok.startsWith("https://"))) {
                        url = tok
                    }
                }
            }
            i++
        }

        val host = CookieParser.extractHost(url).orEmpty()
        cookieRawValues.forEach { rawCookie ->
            val parsed = CookieParser.parse(rawCookie, url)
            parsed.cookies.forEach { c ->
                cookies.add(if (c.domain.isBlank()) c.copy(domain = host) else c)
            }
        }

        if (url.isEmpty()) {
            warnings.add("Could not locate an http(s) URL inside the cURL command.")
        }

        val body = if (bodyParts.isEmpty()) null else bodyParts.joinToString("&")
        return ParsedCurlRequest(
            url = url,
            method = method ?: "GET",
            headers = headers,
            cookies = cookies,
            body = body,
            warnings = warnings
        )
    }

    internal fun tokenize(command: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inSingle = false
        var inDouble = false
        var hasToken = false

        var i = 0
        while (i < command.length) {
            val ch = command[i]
            when {
                inSingle -> {
                    if (ch == '\'') {
                        inSingle = false
                    } else {
                        current.append(ch)
                    }
                }
                inDouble -> {
                    if (ch == '\\' && i + 1 < command.length) {
                        val next = command[i + 1]
                        if (next == '"' || next == '\\' || next == '$' || next == '`') {
                            current.append(next)
                            i++
                        } else {
                            current.append(ch)
                        }
                    } else if (ch == '"') {
                        inDouble = false
                    } else {
                        current.append(ch)
                    }
                }
                ch == '\'' -> {
                    inSingle = true
                    hasToken = true
                }
                ch == '"' -> {
                    inDouble = true
                    hasToken = true
                }
                ch == '\\' && i + 1 < command.length -> {
                    current.append(command[++i])
                    hasToken = true
                }
                ch == '$' && i + 1 < command.length && command[i + 1] == '\'' -> {
                    // Bash ANSI-C quoting: $'...'
                    i += 2
                    hasToken = true
                    while (i < command.length && command[i] != '\'') {
                        if (command[i] == '\\' && i + 1 < command.length) {
                            when (val esc = command[i + 1]) {
                                'n' -> current.append('\n')
                                'r' -> current.append('\r')
                                't' -> current.append('\t')
                                '\'' -> current.append('\'')
                                '\\' -> current.append('\\')
                                else -> current.append(esc)
                            }
                            i += 2
                        } else {
                            current.append(command[i])
                            i++
                        }
                    }
                }
                ch.isWhitespace() -> {
                    if (hasToken) {
                        result.add(current.toString())
                        current.setLength(0)
                        hasToken = false
                    }
                }
                else -> {
                    current.append(ch)
                    hasToken = true
                }
            }
            i++
        }
        if (hasToken) {
            result.add(current.toString())
        }
        return result
    }
}
