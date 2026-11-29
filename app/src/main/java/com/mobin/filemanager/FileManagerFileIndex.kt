package com.mobin.filemanager

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.documentfile.provider.DocumentFile
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

internal data class FileScanSummary(
    val files: List<DocumentFile>,
    val categoryCounts: Map<FileCategory, Int>,
    val fileCount: Int,
    val folderCount: Int,
    val largestFiles: List<DocumentFile>,
    val scanLimited: Boolean
)

private data class FolderScanResult(val files: List<DocumentFile>, val scanLimited: Boolean)

internal fun scanFolderSummary(root: DocumentFile?): FileScanSummary {
    root?.let(::cacheDocumentMetadata)
    val scan = root?.let { scanFolderTree(it, maxDepth = 32, maxItems = 15000) }
        ?: FolderScanResult(emptyList(), false)
    val files = scan.files
    val counts = FileCategory.values().associateWith { 0 }.toMutableMap()
    var fileCount = 0
    var folderCount = 0
    counts[FileCategory.ALL] = files.size
    files.forEach { file ->
        if (cachedIsDirectory(file)) {
            folderCount++
            counts[FileCategory.FOLDERS] = (counts[FileCategory.FOLDERS] ?: 0) + 1
        } else {
            fileCount++
            val category = detectFileCategory(cachedName(file), cachedMimeType(file))
            if (category != null) counts[category] = (counts[category] ?: 0) + 1
        }
    }
    val largestFiles = files.asSequence()
        .filterNot { cachedIsDirectory(it) }
        .sortedByDescending { cachedLength(it) }
        .take(5)
        .toList()
    return FileScanSummary(files, counts, fileCount, folderCount, largestFiles, scan.scanLimited)
}

private fun scanFolderTree(root: DocumentFile, maxDepth: Int, maxItems: Int): FolderScanResult {
    val result = ArrayList<DocumentFile>()
    val visitedFolders = HashSet<String>()
    var limited = false
    fun walk(folder: DocumentFile, depth: Int) {
        if (depth > maxDepth || result.size >= maxItems) {
            limited = true
            return
        }
        val folderKey = runCatching { folder.uri.toString() }.getOrDefault("")
        if (!visitedFolders.add(folderKey)) return
        val childrenResult = runCatching { folder.listFiles().toList() }
        if (childrenResult.isFailure) limited = true
        val children = childrenResult.getOrDefault(emptyList())
        for (child in children) {
            if (result.size >= maxItems) {
                limited = true
                break
            }
            cacheDocumentMetadata(child)
            result.add(child)
            if (cachedIsDirectory(child)) walk(child, depth + 1)
        }
    }
    walk(root, 0)
    return FolderScanResult(result, limited)
}

private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic")
private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "mov", "avi", "webm", "3gp")
private val AUDIO_EXTENSIONS = setOf("mp3", "wav", "aac", "flac", "ogg", "m4a")
private val DOCUMENT_EXTENSIONS = setOf("pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "rtf", "csv")
private val ARCHIVE_EXTENSIONS = setOf("zip", "rar", "7z", "tar", "gz", "bz2")

internal fun matchesCategory(file: DocumentFile, category: FileCategory): Boolean = when (category) {
    FileCategory.ALL -> true
    FileCategory.FOLDERS -> cachedIsDirectory(file)
    else -> !cachedIsDirectory(file) && detectFileCategory(cachedName(file), cachedMimeType(file)) == category
}

private fun detectFileCategory(name: String, mimeType: String): FileCategory? {
    val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    return when {
        mimeType.startsWith("image/") || extension in IMAGE_EXTENSIONS -> FileCategory.IMAGES
        mimeType.startsWith("video/") || extension in VIDEO_EXTENSIONS -> FileCategory.VIDEOS
        mimeType.startsWith("audio/") || extension in AUDIO_EXTENSIONS -> FileCategory.AUDIO
        mimeType.startsWith("text/") || mimeType == "application/pdf" || mimeType.contains("word") || mimeType.contains("excel") ||
            extension in DOCUMENT_EXTENSIONS -> FileCategory.DOCUMENTS
        mimeType == "application/vnd.android.package-archive" || extension in setOf("apk", "xapk", "apks") -> FileCategory.APK
        extension in ARCHIVE_EXTENSIONS -> FileCategory.ARCHIVES
        else -> null
    }
}

internal fun friendlyFileType(file: DocumentFile): String {
    if (cachedIsDirectory(file)) return "پوشه"
    return when (detectFileCategory(cachedName(file), cachedMimeType(file))) {
        FileCategory.IMAGES -> "تصویر"
        FileCategory.VIDEOS -> "ویدئو"
        FileCategory.AUDIO -> "فایل صوتی"
        FileCategory.DOCUMENTS -> "سند"
        FileCategory.APK -> "برنامه"
        FileCategory.ARCHIVES -> "فایل فشرده"
        else -> when (cachedName(file).substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "html", "htm" -> "صفحه وب"
            "css" -> "شیوه‌نامه"
            "js" -> "فایل جاوااسکریپت"
            "json" -> "داده جیسون"
            "xml" -> "فایل ایکس‌ام‌ال"
            else -> "فایل"
        }
    }
}

internal fun hasExtension(file: DocumentFile, extensions: Set<String>): Boolean =
    cachedName(file).substringAfterLast('.', "").lowercase(Locale.ROOT) in extensions

internal fun fileIcon(file: DocumentFile): ImageVector = when {
    cachedIsDirectory(file) -> Icons.Default.Folder
    matchesCategory(file, FileCategory.IMAGES) -> Icons.Default.Image
    matchesCategory(file, FileCategory.VIDEOS) -> Icons.Default.Movie
    matchesCategory(file, FileCategory.AUDIO) -> Icons.Default.MusicNote
    matchesCategory(file, FileCategory.DOCUMENTS) -> Icons.Default.Description
    matchesCategory(file, FileCategory.APK) -> Icons.Default.Android
    matchesCategory(file, FileCategory.ARCHIVES) -> Icons.Default.Archive
    else -> Icons.Default.InsertDriveFile
}

internal data class CachedDocumentMetadata(
    val name: String,
    val isDirectory: Boolean,
    val mimeType: String,
    val size: Long,
    val lastModified: Long
)

private const val MAX_DOCUMENT_METADATA_ENTRIES = 20_000
internal val documentMetadataCache = ConcurrentHashMap<String, CachedDocumentMetadata>()

internal fun cacheDocumentMetadata(file: DocumentFile) {
    val key = file.uri.toString()
    if (!documentMetadataCache.containsKey(key) && documentMetadataCache.size >= MAX_DOCUMENT_METADATA_ENTRIES) {
        // Cached values are an optimization only; clearing them never invalidates SAF access.
        documentMetadataCache.clear()
    }
    documentMetadataCache.computeIfAbsent(key) {
        val directory = runCatching { file.isDirectory }.getOrDefault(false)
        val name = runCatching { file.name }.getOrNull().orEmpty()
        val mimeType = if (directory) "" else runCatching { file.type }.getOrNull().orEmpty()
        val size = if (directory) 0L else runCatching { file.length() }.getOrDefault(0L)
        val modified = runCatching { file.lastModified() }.getOrDefault(0L)
        CachedDocumentMetadata(name, directory, mimeType, size, modified)
    }
}

private fun cachedMetadata(file: DocumentFile): CachedDocumentMetadata? =
    documentMetadataCache[file.uri.toString()]

internal fun cachedName(file: DocumentFile): String =
    cachedMetadata(file)?.name ?: runCatching { file.name }.getOrNull().orEmpty()

internal fun cachedIsDirectory(file: DocumentFile): Boolean =
    cachedMetadata(file)?.isDirectory ?: runCatching { file.isDirectory }.getOrDefault(false)

internal fun cachedMimeType(file: DocumentFile): String =
    cachedMetadata(file)?.mimeType ?: runCatching { file.type }.getOrNull().orEmpty()

internal fun cachedLength(file: DocumentFile): Long =
    cachedMetadata(file)?.size ?: 0L

internal fun cachedLastModified(file: DocumentFile): Long =
    cachedMetadata(file)?.lastModified ?: 0L
