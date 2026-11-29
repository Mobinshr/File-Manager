package com.mobin.filemanager

import android.content.Context
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.IOException
import java.util.Locale

internal fun readStorageInfo(): StorageInfo = runCatching {
    val stat = StatFs(Environment.getExternalStorageDirectory().path)
    StorageInfo(stat.totalBytes, stat.availableBytes.coerceAtMost(stat.totalBytes))
}.getOrDefault(StorageInfo(0L, 0L))

internal fun mimeFromName(name: String?): String = when (name.orEmpty().substringAfterLast('.', "").lowercase(Locale.ROOT)) {
    "html", "htm" -> "text/html"
    "css" -> "text/css"
    "js" -> "text/javascript"
    "json" -> "application/json"
    "md" -> "text/markdown"
    "xml" -> "application/xml"
    "csv" -> "text/csv"
    "jpg", "jpeg" -> "image/jpeg"
    "png" -> "image/png"
    "gif" -> "image/gif"
    "webp" -> "image/webp"
    "mp4" -> "video/mp4"
    "mp3" -> "audio/mpeg"
    "pdf" -> "application/pdf"
    "txt" -> "text/plain"
    "apk" -> "application/vnd.android.package-archive"
    "zip" -> "application/zip"
    else -> "*/*"
}

internal fun uniqueName(folder: DocumentFile, desired: String): String {
    if (folder.findFile(desired) == null) return desired
    val dot = desired.lastIndexOf('.')
    val base = if (dot > 0) desired.substring(0, dot) else desired
    val ext = if (dot > 0) desired.substring(dot) else ""
    var index = 1
    while (folder.findFile("$base (کپی $index)$ext") != null) index++
    return "$base (کپی $index)$ext"
}

private fun isSameOrInside(candidate: DocumentFile, ancestor: DocumentFile): Boolean {
    if (candidate.uri == ancestor.uri) return true

    val candidateId = runCatching { DocumentsContract.getDocumentId(candidate.uri) }.getOrNull()
    val ancestorId = runCatching { DocumentsContract.getDocumentId(ancestor.uri) }.getOrNull()
    if (candidateId != null && ancestorId != null &&
        (candidateId == ancestorId || candidateId.startsWith("$ancestorId/"))
    ) return true

    var parent = runCatching { candidate.parentFile }.getOrNull()
    var depth = 0
    while (depth++ < 64) {
        val current = parent ?: break
        if (current.uri == ancestor.uri) return true
        parent = runCatching { current.parentFile }.getOrNull()
    }
    return false
}

internal fun copyDocument(context: Context, source: DocumentFile, destination: DocumentFile): Boolean {
    if (source.uri == destination.uri) return false
    if (runCatching { source.isDirectory }.getOrDefault(false) &&
        isSameOrInside(destination, source)
    ) return false

    var visitedItems = 0
    val visitedUris = HashSet<String>()

    fun removePartialTree(node: DocumentFile, depth: Int = 0) {
        if (depth > 64) return
        if (runCatching { node.isDirectory }.getOrDefault(false)) {
            runCatching { node.listFiles().toList() }.getOrDefault(emptyList())
                .forEach { removePartialTree(it, depth + 1) }
        }
        runCatching { node.delete() }
    }

    fun copyNode(node: DocumentFile, parent: DocumentFile, depth: Int): Boolean {
        if (depth > 64 || ++visitedItems > 20000) return false
        val uriKey = runCatching { node.uri.toString() }.getOrDefault("")
        if (!visitedUris.add(uriKey)) return false
        val directory = runCatching { node.isDirectory }.getOrDefault(false)
        val originalName = runCatching { node.name }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: if (directory) "پوشه" else "فایل"
        val targetName = uniqueName(parent, originalName)

        if (directory) {
            val targetFolder = parent.createDirectory(targetName) ?: return false
            val children = runCatching { node.listFiles().toList() }.getOrElse {
                removePartialTree(targetFolder)
                return false
            }
            for (child in children) {
                if (!copyNode(child, targetFolder, depth + 1)) {
                    removePartialTree(targetFolder)
                    return false
                }
            }
            return true
        }

        val mime = runCatching { node.type }.getOrNull().orEmpty()
            .ifBlank { mimeFromName(originalName) }
        val target = parent.createFile(mime, targetName) ?: return false
        return try {
            val input = context.contentResolver.openInputStream(node.uri)
                ?: throw IOException("Cannot open source")
            input.use { sourceStream ->
                val output = context.contentResolver.openOutputStream(target.uri, "w")
                    ?: throw IOException("Cannot open destination")
                output.use { targetStream -> sourceStream.copyTo(targetStream, 64 * 1024) }
            }
            true
        } catch (_: Exception) {
            runCatching { target.delete() }
            false
        }
    }

    return copyNode(source, destination, 0)
}

internal fun toPersianDigits(value: String): String = buildString(value.length) {
    value.forEach { character ->
        append(if (character in '0'..'9') "۰۱۲۳۴۵۶۷۸۹"[character - '0'] else character)
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "۰ بایت"
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    val tb = gb * 1024.0
    return when {
        bytes >= tb -> toPersianDigits(String.format(Locale.US, "%.1f", bytes / tb)) + " ترابایت"
        bytes >= gb -> toPersianDigits(String.format(Locale.US, "%.1f", bytes / gb)) + " گیگابایت"
        bytes >= mb -> toPersianDigits(String.format(Locale.US, "%.1f", bytes / mb)) + " مگابایت"
        bytes >= kb -> toPersianDigits(String.format(Locale.US, "%.0f", bytes / kb)) + " کیلوبایت"
        else -> toPersianDigits(bytes.toString()) + " بایت"
    }
}
