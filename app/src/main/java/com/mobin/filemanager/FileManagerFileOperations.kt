package com.mobin.filemanager

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

internal const val MAX_COPY_ITEMS = 20_000
internal const val MAX_COPY_DEPTH = 64
internal const val MAX_COPY_BYTES = 8L * 1024L * 1024L * 1024L
internal const val COPY_FREE_SPACE_RESERVE = 32L * 1024L * 1024L

internal data class CopyPlan(val totalBytes: Long, val totalItems: Int)

internal data class CopyProgress(
    val bytesCompleted: Long,
    val bytesTotal: Long,
    val itemsCompleted: Int,
    val itemsTotal: Int,
    val cancelRequested: Boolean = false
) {
    val fraction: Float
        get() = when {
            bytesTotal > 0L -> (bytesCompleted.toDouble() / bytesTotal.toDouble()).toFloat().coerceIn(0f, 1f)
            itemsTotal > 0 -> (itemsCompleted.toFloat() / itemsTotal.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

internal class CopyCancellation {
    private val requested = AtomicBoolean(false)
    fun cancel() { requested.set(true) }
    fun isCancelled(): Boolean = requested.get()
    fun throwIfCancelled() {
        if (isCancelled()) throw IOException("Copy cancelled")
    }
}

internal fun isCopyPlanAllowed(plan: CopyPlan?, availableBytes: Long): Boolean {
    if (plan == null || plan.totalItems !in 1..MAX_COPY_ITEMS) return false
    if (plan.totalBytes < 0L || plan.totalBytes > MAX_COPY_BYTES) return false
    if (availableBytes > 0L && plan.totalBytes > 0L) {
        val required = runCatching { Math.addExact(plan.totalBytes, COPY_FREE_SPACE_RESERVE) }
            .getOrDefault(Long.MAX_VALUE)
        if (required > availableBytes) return false
    }
    return true
}

internal fun buildCopyPlan(sources: List<DocumentFile>): CopyPlan? {
    if (sources.isEmpty()) return null
    var items = 0
    var bytes = 0L
    val visited = HashSet<String>()

    fun visit(node: DocumentFile, depth: Int) {
        if (depth > MAX_COPY_DEPTH) throw IOException("Copy depth limit exceeded")
        items++
        if (items > MAX_COPY_ITEMS) throw IOException("Too many copy items")
        val key = runCatching { node.uri.toString() }.getOrDefault("")
        if (key.isBlank() || !visited.add(key)) throw IOException("Duplicate or unreadable document")
        if (runCatching { node.isDirectory }.getOrDefault(false)) {
            val children = runCatching { node.listFiles().toList() }
                .getOrElse { throw IOException("Cannot enumerate source folder") }
            children.forEach { visit(it, depth + 1) }
        } else {
            val length = runCatching { node.length() }.getOrDefault(0L).coerceAtLeast(0L)
            bytes = try { Math.addExact(bytes, length) } catch (_: ArithmeticException) {
                throw IOException("Copy size overflow")
            }
            if (bytes > MAX_COPY_BYTES) throw IOException("Copy size limit exceeded")
        }
    }

    return runCatching {
        sources.forEach { visit(it, 0) }
        CopyPlan(bytes, items)
    }.getOrNull()
}

internal fun openDocumentInputStream(context: Context, uri: Uri): InputStream? =
    if (uri.scheme == "file") uri.path?.let { FileInputStream(it) }
    else context.contentResolver.openInputStream(uri)

internal fun openDocumentOutputStream(context: Context, uri: Uri, mode: String = "w"): OutputStream? =
    if (uri.scheme == "file") uri.path?.let { FileOutputStream(it, mode == "wa") }
    else context.contentResolver.openOutputStream(uri, mode)

/**
 * Creates a document using its exact requested name. Raw file-backed DocumentFile
 * implementations append an extension derived from MIME type, even when the name
 * already includes one; SAF providers receive the original MIME type and display name.
 */
internal fun createDocumentFile(
    parent: DocumentFile,
    mimeType: String,
    displayName: String
): DocumentFile? {
    if (displayName.isBlank() || displayName == "." || displayName == ".." ||
        displayName.contains('/') || displayName.contains('\\')
    ) return null

    if (parent.uri.scheme == "file") {
        val parentPath = parent.uri.path ?: return null
        val target = File(parentPath, displayName)
        if (target.exists()) return null
        return try {
            if (target.createNewFile()) DocumentFile.fromFile(target) else null
        } catch (_: IOException) {
            null
        }
    }

    return runCatching { parent.createFile(mimeType, displayName) }.getOrNull()
}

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
    while (depth++ < MAX_COPY_DEPTH) {
        val current = parent ?: break
        if (current.uri == ancestor.uri) return true
        parent = runCatching { current.parentFile }.getOrNull()
    }
    return false
}

/**
 * Copies SAF documents in bounded chunks. A preflight pass caps recursion, item count and
 * byte size; cancellation or any failed child removes the incomplete destination tree.
 */
internal fun copyDocument(
    context: Context,
    source: DocumentFile,
    destination: DocumentFile,
    cancellation: CopyCancellation = CopyCancellation(),
    onProgress: (CopyProgress) -> Unit = {}
): DocumentFile? {
    if (source.uri == destination.uri) return null
    if (runCatching { source.isDirectory }.getOrDefault(false) && isSameOrInside(destination, source)) return null
    val plan = buildCopyPlan(listOf(source)) ?: return null
    if (!isCopyPlanAllowed(plan, 0L)) return null

    var copiedBytes = 0L
    var copiedItems = 0
    var lastProgressBytes = 0L

    fun report(force: Boolean = false) {
        if (force || copiedBytes - lastProgressBytes >= 256L * 1024L) {
            lastProgressBytes = copiedBytes
            onProgress(CopyProgress(copiedBytes, plan.totalBytes, copiedItems, plan.totalItems, cancellation.isCancelled()))
        }
    }

    fun copyNode(node: DocumentFile, parent: DocumentFile, depth: Int): DocumentFile {
        cancellation.throwIfCancelled()
        if (depth > MAX_COPY_DEPTH) throw IOException("Copy depth limit exceeded")
        val directory = runCatching { node.isDirectory }.getOrDefault(false)
        val originalName = runCatching { node.name }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: if (directory) "پوشه" else "فایل"
        val targetName = uniqueName(parent, originalName)
        val target = if (directory) parent.createDirectory(targetName)
            else createDocumentFile(parent, runCatching { node.type }.getOrNull().orEmpty().ifBlank { mimeFromName(originalName) }, targetName)
        target ?: throw IOException("Cannot create copy target")

        try {
            if (directory) {
                val children = node.listFiles().toList()
                children.forEach { child -> copyNode(child, target, depth + 1) }
            } else {
                val input = openDocumentInputStream(context, node.uri)
                    ?: throw IOException("Cannot open source file")
                val output = openDocumentOutputStream(context, target.uri, "w")
                    ?: throw IOException("Cannot open destination file")
                input.use { sourceStream ->
                    output.use { targetStream ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            cancellation.throwIfCancelled()
                            val read = sourceStream.read(buffer)
                            if (read < 0) break
                            copiedBytes = try { Math.addExact(copiedBytes, read.toLong()) }
                                catch (_: ArithmeticException) { throw IOException("Copy byte counter overflow") }
                            if (copiedBytes > MAX_COPY_BYTES) throw IOException("Copy size limit exceeded")
                            targetStream.write(buffer, 0, read)
                            report()
                        }
                        targetStream.flush()
                        (targetStream as? FileOutputStream)?.fd?.sync()
                    }
                }
            }
            copiedItems++
            report(force = true)
            cancellation.throwIfCancelled()
            return target
        } catch (error: Exception) {
            deleteDocumentTree(target)
            throw error
        }
    }

    return try {
        val copied = copyNode(source, destination, 0)
        cancellation.throwIfCancelled()
        onProgress(CopyProgress(copiedBytes, plan.totalBytes, copiedItems, plan.totalItems, cancellation.isCancelled()))
        copied
    } catch (_: Exception) {
        null
    }
}

/**
 * Writes a sibling temporary document, verifies its SHA-256, then replaces the target through
 * same-folder renames while keeping a restorable backup until the new document is verified.
 * Providers without rename support fail closed and keep the original file intact.
 */
internal fun safeReplaceTextDocument(context: Context, target: DocumentFile, content: String): Boolean {
    val originalName = runCatching { target.name }.getOrNull()?.takeIf { it.isNotBlank() } ?: return false
    val expectedDigest = sha256(content.toByteArray(Charsets.UTF_8))

    // For file:// documents, work with filesystem paths directly. RawDocumentFile wrappers
    // are snapshots of a path; rename operations can leave an older wrapper pointing at a
    // path that has moved. Direct File operations make backup/rollback deterministic.
    if (target.uri.scheme == "file") {
        val targetPath = target.uri.path ?: return false
        val targetFile = File(targetPath)
        val parentFile = targetFile.parentFile ?: return false
        if (!targetFile.isFile || !targetFile.canWrite()) return false

        val parentDocument = DocumentFile.fromFile(parentFile)
        val temporaryFile = File(
            parentFile,
            uniqueName(parentDocument, ".$originalName.mobin-tmp")
        )
        val backupFile = File(
            parentFile,
            uniqueName(parentDocument, ".$originalName.mobin-backup")
        )

        try {
            FileOutputStream(temporaryFile, false).use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.flush()
                output.fd.sync()
            }
            val temporaryDigest = FileInputStream(temporaryFile).use { digestStream(it) }
            if (!temporaryDigest.equals(expectedDigest, ignoreCase = true)) {
                throw IOException("Temporary file verification failed")
            }

            if (!targetFile.renameTo(backupFile)) {
                throw IOException("Could not preserve original local file")
            }
            if (!temporaryFile.renameTo(targetFile)) {
                if (!backupFile.renameTo(targetFile)) {
                    throw IOException("Replacement failed and original backup could not be restored")
                }
                throw IOException("Could not move verified text into place")
            }

            val replacementDigest = FileInputStream(targetFile).use { digestStream(it) }
            if (!replacementDigest.equals(expectedDigest, ignoreCase = true)) {
                targetFile.delete()
                if (!backupFile.renameTo(targetFile)) {
                    throw IOException("Replacement verification failed and original backup could not be restored")
                }
                throw IOException("Replacement file digest verification failed")
            }

            if (!backupFile.delete() && backupFile.exists()) {
                // The verified replacement is already committed. A stale backup is safe
                // to retain rather than deleting the valid replacement or losing original data.
                return true
            }
            return true
        } catch (_: Exception) {
            if (backupFile.exists() && !targetFile.exists()) {
                runCatching { backupFile.renameTo(targetFile) }
            }
            return false
        } finally {
            if (temporaryFile.exists()) runCatching { temporaryFile.delete() }
        }
    }

    // SAF providers are handled through same-folder DocumentFile renames.
    val parent = runCatching { target.parentFile }.getOrNull() ?: return false
    val temporaryName = uniqueName(parent, ".$originalName.mobin-tmp")
    val temporary = createDocumentFile(parent, "application/octet-stream", temporaryName) ?: return false
    var backupName: String? = null
    var backup: DocumentFile? = null

    try {
        val output = openDocumentOutputStream(context, temporary.uri, "w")
            ?: throw IOException("Cannot open temporary file")
        output.use {
            it.write(content.toByteArray(Charsets.UTF_8))
            it.flush()
            (it as? FileOutputStream)?.fd?.sync()
        }
        val tempInput = openDocumentInputStream(context, temporary.uri)
            ?: throw IOException("Cannot verify temporary file")
        val tempDigest = tempInput.use { digestStream(it) }
        if (!tempDigest.equals(expectedDigest, ignoreCase = true)) {
            throw IOException("Temporary file verification failed")
        }

        backupName = uniqueName(parent, ".$originalName.mobin-backup")
        if (!target.renameTo(backupName)) throw IOException("Provider does not support safe replacement")
        backup = parent.findFile(backupName) ?: throw IOException("Original backup could not be located")

        if (!temporary.renameTo(originalName)) {
            throw IOException("Provider could not move the verified temporary file into place")
        }
        val replacement = parent.findFile(originalName)
            ?: throw IOException("Replacement file could not be located")
        val replacementInput = openDocumentInputStream(context, replacement.uri)
            ?: throw IOException("Replacement file could not be verified")
        val replacementDigest = replacementInput.use { digestStream(it) }
        if (!replacementDigest.equals(expectedDigest, ignoreCase = true)) {
            throw IOException("Replacement file digest verification failed")
        }
        backup.delete()
        return true
    } catch (_: Exception) {
        if (backupName != null) {
            val savedBackup = backup ?: parent.findFile(backupName)
            if (savedBackup != null) {
                parent.findFile(originalName)?.let { current ->
                    if (current.uri != savedBackup.uri) runCatching { current.delete() }
                }
                if (parent.findFile(originalName) == null) {
                    runCatching { savedBackup.renameTo(originalName) }
                }
            }
        }
        return false
    } finally {
        if (runCatching { temporary.exists() }.getOrDefault(false)) {
            runCatching { temporary.delete() }
        }
    }
}

private fun digestStream(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) break
        digest.update(buffer, 0, count)
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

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
