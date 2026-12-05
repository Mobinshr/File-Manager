package com.mobin.filemanager

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Archive
import androidx.compose.ui.graphics.vector.ImageVector

internal enum class AppScreen(val label: String) {
    HOME("مرور"), FILES("فایل‌ها"), FAVORITES("علاقه‌مندی‌ها"), SETTINGS("من"), RECENT("اخیر")
}
internal enum class FileCategory(val label: String, val icon: ImageVector) {
    ALL("همه فایل‌ها", Icons.Default.FolderOpen),
    FOLDERS("پوشه‌ها", Icons.Default.Folder),
    IMAGES("تصاویر", Icons.Default.Image),
    VIDEOS("ویدئوها", Icons.Default.Movie),
    AUDIO("موسیقی", Icons.Default.MusicNote),
    DOCUMENTS("اسناد", Icons.Default.Description),
    APK("برنامه‌ها", Icons.Default.Android),
    ARCHIVES("فشرده", Icons.Default.Archive)
}
internal enum class SortMode(val label: String) {
    NAME("نام"), SIZE("حجم"), DATE("آخرین تغییر"), TYPE("نوع فایل")
}
internal data class StorageInfo(val total: Long, val free: Long) {
    private val safeTotal: Long get() = total.coerceAtLeast(0L)
    private val safeFree: Long get() = free.coerceIn(0L, safeTotal)

    val used: Long get() = safeTotal - safeFree
    val fraction: Float get() =
        if (safeTotal > 0L) used.toFloat() / safeTotal.toFloat() else 0f
}

internal fun compareVersionNames(first: String, second: String): Int {
    val a = Regex("""\d+""").findAll(first).mapNotNull { it.value.toLongOrNull() }.toList()
    val b = Regex("""\d+""").findAll(second).mapNotNull { it.value.toLongOrNull() }.toList()
    for (index in 0 until maxOf(a.size, b.size)) {
        val left = a.getOrElse(index) { 0L }
        val right = b.getOrElse(index) { 0L }
        if (left != right) return left.compareTo(right)
    }
    return 0
}
