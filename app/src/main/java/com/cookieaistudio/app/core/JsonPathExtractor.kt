package com.cookieaistudio.app.core

import com.google.gson.JsonElement
import com.google.gson.JsonParser

/**
 * Lightweight dot/bracket JSON path extractor supporting:
 * - "choices[0].message.content"
 * - "data.videos[0].url"
 * - "data[*].id" (wildcard array flattening)
 * - "$.output.video_url" (optional leading "$." stripped)
 */
object JsonPathExtractor {

    private sealed class Segment {
        data class Field(val name: String) : Segment()
        data class Index(val index: Int) : Segment()
        data object Wildcard : Segment()
    }

    fun extractString(json: String, path: String): String? {
        val el = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return null
        return extractString(el, path)
    }

    fun extractString(root: JsonElement, path: String): String? {
        val list = extractAllStrings(root, path)
        return list.firstOrNull { it.isNotBlank() }
    }

    fun extractAllStrings(json: String, path: String): List<String> {
        val el = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return emptyList()
        return extractAllStrings(el, path)
    }

    fun extractAllStrings(root: JsonElement, path: String): List<String> {
        val cleanPath = path.trim().removePrefix("$").removePrefix(".")
        if (cleanPath.isEmpty()) return elementToStrings(root)

        val segments = parsePath(cleanPath)
        var current = listOf(root)
        for (seg in segments) {
            val next = mutableListOf<JsonElement>()
            for (el in current) {
                when (seg) {
                    is Segment.Field -> {
                        if (el.isJsonObject) {
                            el.asJsonObject.get(seg.name)?.takeIf { !it.isJsonNull }?.let(next::add)
                        }
                    }
                    is Segment.Index -> {
                        if (el.isJsonArray) {
                            val arr = el.asJsonArray
                            if (seg.index in 0 until arr.size()) {
                                val item = arr.get(seg.index)
                                if (!item.isJsonNull) next.add(item)
                            }
                        }
                    }
                    Segment.Wildcard -> {
                        if (el.isJsonArray) {
                            el.asJsonArray.forEach { item ->
                                if (!item.isJsonNull) next.add(item)
                            }
                        }
                    }
                }
            }
            current = next
            if (current.isEmpty()) return emptyList()
        }
        return current.flatMap { elementToStrings(it) }
    }

    private fun elementToStrings(el: JsonElement): List<String> = when {
        el.isJsonNull -> emptyList()
        el.isJsonPrimitive -> listOf(el.asString)
        el.isJsonArray -> el.asJsonArray.flatMap { elementToStrings(it) }
        el.isJsonObject -> listOf(el.toString())
        else -> emptyList()
    }

    private fun parsePath(path: String): List<Segment> {
        val segments = mutableListOf<Segment>()
        var i = 0
        val fieldBuf = StringBuilder()

        fun flushField() {
            if (fieldBuf.isNotEmpty()) {
                segments.add(Segment.Field(fieldBuf.toString()))
                fieldBuf.setLength(0)
            }
        }

        while (i < path.length) {
            when (val ch = path[i]) {
                '.' -> {
                    flushField()
                    i++
                }
                '[' -> {
                    flushField()
                    val end = path.indexOf(']', i + 1)
                    if (end == -1) break
                    val inside = path.substring(i + 1, end).trim()
                    when {
                        inside == "*" -> segments.add(Segment.Wildcard)
                        inside.toIntOrNull() != null -> segments.add(Segment.Index(inside.toInt()))
                        else -> segments.add(Segment.Field(inside.trim('\'', '"')))
                    }
                    i = end + 1
                }
                else -> {
                    fieldBuf.append(ch)
                    i++
                }
            }
        }
        flushField()
        return segments
    }
}
