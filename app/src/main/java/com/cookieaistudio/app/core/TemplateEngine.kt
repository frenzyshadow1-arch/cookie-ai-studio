package com.cookieaistudio.app.core

import com.google.gson.Gson

/**
 * Safely renders URL, header, and JSON body templates containing {{placeholders}}.
 * Escapes string values properly when rendering JSON bodies so quotes, newlines,
 * emoji, and Unicode text never corrupt the request payload.
 */
object TemplateEngine {

    private val gson = Gson()
    private val placeholderRegex = Regex("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*}}")

    fun escapeJsonContent(value: String): String {
        val quoted = gson.toJson(value)
        return if (quoted.length >= 2 && quoted.startsWith("\"") && quoted.endsWith("\"")) {
            quoted.substring(1, quoted.length - 1)
        } else {
            value
        }
    }

    fun renderJson(template: String, variables: Map<String, String>): String {
        return placeholderRegex.replace(template) { match ->
            val key = match.groupValues[1]
            val value = variables[key] ?: return@replace ""
            escapeJsonContent(value)
        }
    }

    fun renderPlain(template: String, variables: Map<String, String>): String {
        return placeholderRegex.replace(template) { match ->
            val key = match.groupValues[1]
            variables[key] ?: ""
        }
    }
}
