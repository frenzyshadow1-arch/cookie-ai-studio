package com.cookieaistudio.app.data

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

class VideoStorage(private val context: Context) {

    val videosDir: File
        get() = File(context.filesDir, "videos").apply { if (!exists()) mkdirs() }

    fun saveBytes(id: String, bytes: ByteArray, extension: String = "mp4"): File {
        val safeExt = extension.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "mp4" }
        val safeId = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(videosDir, "media_${safeId}_${System.currentTimeMillis()}.$safeExt")
        file.writeBytes(bytes)
        return file
    }

    fun createFileForStream(id: String, extension: String = "mp4"): File {
        val safeExt = extension.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "mp4" }
        val safeId = id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(videosDir, "media_${safeId}_${System.currentTimeMillis()}.$safeExt")
    }

    fun getShareUri(file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun guessMimeType(file: File): String = when (file.extension.lowercase()) {
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        else -> "video/mp4"
    }

    fun deleteFile(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching { File(path).takeIf { it.exists() }?.delete() }
    }
}
