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
    HOME("خانه"), FILES("فایل‌ها"), FAVORITES("علاقه‌مندی‌ها"), SETTINGS("تنظیمات")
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
    val used: Long get() = (total - free).coerceAtLeast(0L)
    val fraction: Float get() = if (total > 0L) (used.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
}
