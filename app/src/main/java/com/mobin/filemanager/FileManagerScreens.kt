package com.mobin.filemanager

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import com.mobin.filemanager.ui.theme.FileManagerTheme
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun FileManagerBackdrop(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
}

@Composable
internal fun HomeDashboard(
    modifier: Modifier,
    rootFolder: DocumentFile?,
    storageInfo: StorageInfo,
    recentFiles: List<DocumentFile>,
    largestFiles: List<DocumentFile>,
    fileCount: Int,
    folderCount: Int,
    categoryCounts: Map<FileCategory, Int>,
    scanning: Boolean,
    scanLimited: Boolean,
    showSummary: Boolean,
    showStorage: Boolean,
    showCategories: Boolean,
    showRecent: Boolean,
    showLargest: Boolean,
    onChooseFolder: () -> Unit,
    onOpenFiles: () -> Unit,
    onCategory: (FileCategory) -> Unit,
    onOpenFile: (DocumentFile) -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        item {
            HomeFolderCard(
                rootFolder = rootFolder,
                fileCount = fileCount,
                folderCount = folderCount,
                scanning = scanning,
                showSummary = showSummary,
                onChooseFolder = onChooseFolder,
                onOpenFiles = onOpenFiles
            )
        }

        if (rootFolder != null && showCategories) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SectionHeading("دسترسی سریع", "انتخاب نوع فایل برای مشاهده")
                    }
                    Text(
                        "۶ دسته",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CategoryTile(FileCategory.IMAGES, categoryCounts[FileCategory.IMAGES] ?: 0, Modifier.weight(1f), onCategory)
                        CategoryTile(FileCategory.VIDEOS, categoryCounts[FileCategory.VIDEOS] ?: 0, Modifier.weight(1f), onCategory)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CategoryTile(FileCategory.AUDIO, categoryCounts[FileCategory.AUDIO] ?: 0, Modifier.weight(1f), onCategory)
                        CategoryTile(FileCategory.DOCUMENTS, categoryCounts[FileCategory.DOCUMENTS] ?: 0, Modifier.weight(1f), onCategory)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CategoryTile(FileCategory.APK, categoryCounts[FileCategory.APK] ?: 0, Modifier.weight(1f), onCategory)
                        CategoryTile(FileCategory.ARCHIVES, categoryCounts[FileCategory.ARCHIVES] ?: 0, Modifier.weight(1f), onCategory)
                    }
                }
            }
        }

        if (rootFolder != null && showRecent) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        SectionHeading("اخیراً بازشده", "فایل‌هایی که آخرین بار استفاده شده‌اند")
                    }
                    if (scanning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            if (recentFiles.isEmpty()) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
                        )
                    ) {
                        Row(
                            Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(25.dp)
                            )
                            Spacer(Modifier.width(11.dp))
                            Column {
                                Text("هنوز فایلی باز نشده", fontWeight = FontWeight.SemiBold)
                                Text(
                                    "فایل‌های استفاده‌شده در این بخش نمایش داده می‌شوند.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            } else {
                items(recentFiles, key = { "recent_" + it.uri.toString() }) { file ->
                    FileRowCard(file, false, false, false, { onOpenFile(file) }, {}, {})
                }
            }
        }

        if (rootFolder != null && showLargest && largestFiles.isNotEmpty()) {
            item {
                SectionHeading("فایل‌های حجیم", "پنج فایل بزرگ در پوشهٔ انتخاب‌شده")
            }
            items(largestFiles, key = { "largest_" + it.uri.toString() }) { file ->
                FileRowCard(file, false, false, false, { onOpenFile(file) }, {}, {})
            }
        }

        if (showStorage) {
            item { StorageOverview(storageInfo) }
        }

        if (rootFolder != null && scanLimited) {
            item {
                Text(
                    "به‌دلیل محدودیت ایمنی، ممکن است نمایه‌سازی همهٔ فایل‌های پوشه‌های بسیار بزرگ یا عمیق کامل نشده باشد.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HomeFolderCard(
    rootFolder: DocumentFile?,
    fileCount: Int,
    folderCount: Int,
    scanning: Boolean,
    showSummary: Boolean,
    onChooseFolder: () -> Unit,
    onOpenFiles: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.20f)
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(48.dp),
                    shape = RoundedCornerShape(15.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (rootFolder == null) "پوشهٔ اصلی انتخاب نشده" else "پوشهٔ فعال",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        rootFolder?.let { cachedName(it).ifBlank { "حافظهٔ انتخاب‌شده" } }
                            ?: "برای مدیریت فایل‌ها یک پوشه انتخاب کن",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (scanning) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(21.dp),
                        strokeWidth = 2.dp
                    )
                }
            }

            if (rootFolder != null && showSummary) {
                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    HomeSummaryValue("فایل", toPersianDigits(fileCount.toString()), Modifier.weight(1f))
                    HomeSummaryValue("پوشه", toPersianDigits(folderCount.toString()), Modifier.weight(1f))
                }
            }

            Button(
                onClick = if (rootFolder == null) onChooseFolder else onOpenFiles,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    if (rootFolder == null) Icons.Default.FolderOpen else Icons.Default.Folder,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(if (rootFolder == null) "انتخاب پوشهٔ اصلی" else "باز کردن فایل‌ها")
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.ArrowBack, contentDescription = null, modifier = Modifier.size(17.dp))
            }
        }
    }
}

@Composable
private fun HomeSummaryValue(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(13.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun StorageOverview(info: StorageInfo) {
    val fraction = info.fraction.coerceIn(0f, 1f)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(25.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.66f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.padding(17.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(7.dp))
                        Text("حافظه داخلی گوشی", fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(formatBytes(info.used), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                    Text("از " + formatBytes(info.total) + " استفاده شده", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(76.dp)) {
                    CircularProgressIndicator(
                        progress = fraction,
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 6.dp,
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(toPersianDigits(String.format(Locale.US, "%.0f", fraction * 100f)) + "٪", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.primary)
                        Text("مصرف", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(17.dp))
            LinearProgressIndicator(
                progress = fraction,
                modifier = Modifier.fillMaxWidth().height(7.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                StorageLegend("اشغال‌شده", formatBytes(info.used), MaterialTheme.colorScheme.primary)
                StorageLegend("فضای آزاد", formatBytes(info.free), MaterialTheme.colorScheme.secondary)
            }
            Spacer(Modifier.height(10.dp))
            Text(
                "این آمار مربوط به حافظهٔ داخلی گوشی است و کارت حافظه یا پوشهٔ انتخاب‌شده را جداگانه اندازه‌گیری نمی‌کند.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StorageLegend(label: String, value: String, tint: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(tint))
        Spacer(Modifier.width(6.dp))
        Column {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

private fun categoryTint(category: FileCategory): Color = when (category) {
    FileCategory.IMAGES -> Color(0xFFE66A91)
    FileCategory.VIDEOS -> Color(0xFF9275E8)
    FileCategory.AUDIO -> Color(0xFF4FAF83)
    FileCategory.DOCUMENTS -> Color(0xFF4F94D5)
    FileCategory.APK -> Color(0xFFE4A33A)
    FileCategory.ARCHIVES -> Color(0xFF6E8EAB)
    else -> Color(0xFFFFB52E)
}

@Composable
private fun CategoryTile(category: FileCategory, count: Int, modifier: Modifier, onClick: (FileCategory) -> Unit) {
    val tint = categoryTint(category)
    Card(
        modifier = modifier,
        onClick = { onClick(category) },
        shape = RoundedCornerShape(21.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.20f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(13.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(13.dp), color = tint.copy(alpha = 0.16f), modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(category.icon, contentDescription = null, tint = tint, modifier = Modifier.size(21.dp)) }
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f), modifier = Modifier.size(17.dp))
            }
            Spacer(Modifier.height(11.dp))
            Text(category.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(2.dp))
            Text("$count مورد", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SectionHeading(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun BrowserScreen(
    modifier: Modifier,
    rootFolder: DocumentFile?,
    currentFolder: DocumentFile?,
    pathStack: List<DocumentFile>,
    files: List<DocumentFile>,
    query: String,
    onQuery: (String) -> Unit,
    category: FileCategory,
    onCategory: (FileCategory) -> Unit,
    gridMode: Boolean,
    selectedUris: Set<String>,
    allSelected: Boolean,
    selectedCount: Int,
    clipboardCount: Int,
    clipboardIsCut: Boolean,
    busy: Boolean,
    scanLimited: Boolean,
    onChooseFolder: () -> Unit,
    onOpen: (DocumentFile) -> Unit,
    onLongSelect: (DocumentFile) -> Unit,
    onToggleSelect: (DocumentFile) -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onPaste: () -> Unit,
    onRefresh: () -> Unit,
    onClearSelection: () -> Unit,
    onZip: () -> Unit,
    onExtract: () -> Unit,
    onDetails: (DocumentFile) -> Unit,
    isFavorite: (DocumentFile) -> Boolean,
    onToggleFavorite: (DocumentFile) -> Unit,
    onToggleSelectAll: () -> Unit,
    onNavigateTo: (Int) -> Unit
) {
    if (rootFolder == null) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(58.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("هنوز پوشه‌ای انتخاب نشده", fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(12.dp))
                Button(onClick = onChooseFolder) { Text("انتخاب پوشه") }
            }
        }
        return
    }
    Column(modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(10.dp))
        if (currentFolder != null) {
            Text(
                cachedName(currentFolder).ifBlank { "حافظه" },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        TextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f), RoundedCornerShape(18.dp)),
            singleLine = true,
            placeholder = { Text("جستجو در پوشه‌های انتخاب‌شده") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, contentDescription = "پاک کردن") } },
            shape = RoundedCornerShape(18.dp),
            colors = TextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.68f), unfocusedContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.56f), focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent)
        )
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            FileCategory.values().forEach { item ->
                FilterChip(selected = category == item, onClick = { onCategory(item) }, label = { Text(item.label) })
            }
        }
        if (category == FileCategory.ALL && query.isBlank()) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                pathStack.forEachIndexed { index, folder ->
                    TextButton(
                        onClick = { onNavigateTo(index) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = if (index == pathStack.lastIndex) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(
                            cachedName(folder).ifBlank { "حافظه" },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (index == pathStack.lastIndex) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    if (index != pathStack.lastIndex) Icon(Icons.Default.ChevronLeft, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (selectedCount > 0) {
            SelectionActions(selectedCount, onCopy, onCut, onFavorite, onShare, onDelete, onRename, onClearSelection, onZip, onExtract)
        } else if (clipboardCount > 0 && category == FileCategory.ALL && query.isBlank()) {
            FilledTonalButton(onClick = onPaste, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.ContentPaste, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (clipboardIsCut) "انتقال $clipboardCount مورد به این پوشه" else "جای‌گذاری $clipboardCount مورد")
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(files.size.toString() + " مورد", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (busy) Text("در حال پردازش…", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            if (files.isNotEmpty()) {
                TextButton(onClick = onToggleSelectAll, contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Text(if (allSelected) "لغو انتخاب همه" else "انتخاب همه")
                }
            }
            TextButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("به‌روزرسانی") }
        }
        if (scanLimited && (query.isNotBlank() || category != FileCategory.ALL)) {
            Text(
                "به‌دلیل محدودیت ایمنی، جست‌وجوی سراسری ممکن است همهٔ فایل‌های پوشه‌های بسیار بزرگ یا عمیق را پوشش ندهد.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 3.dp)
            )
        }
        if (files.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (busy) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(10.dp))
                        Text("در حال آماده‌سازی فهرست فایل‌ها…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(52.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(10.dp))
                        Text(if (query.isNotBlank()) "نتیجه‌ای پیدا نشد" else "در این بخش فایلی وجود ندارد", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else if (gridMode) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                gridItems(files, key = { it.uri.toString() }) { file ->
                    FileGridCard(file, selectedUris.contains(file.uri.toString()), isFavorite(file),
                        onClick = { if (selectedCount > 0) onToggleSelect(file) else onOpen(file) },
                        onLongClick = { onLongSelect(file) },
                        onToggleFavorite = { onToggleFavorite(file) },
                        onDetails = { onDetails(file) })
                }
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 96.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.uri.toString() }) { file ->
                    FileRowCard(file, selectedUris.contains(file.uri.toString()), isFavorite(file), false,
                        onClick = { if (selectedCount > 0) onToggleSelect(file) else onOpen(file) },
                        onLongClick = { onLongSelect(file) },
                        onToggleFavorite = { onToggleFavorite(file) },
                        onDetails = { onDetails(file) })
                }
            }
        }
    }
}

@Composable
private fun SelectionActions(
    count: Int,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onFavorite: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onClear: () -> Unit,
    onZip: () -> Unit,
    onExtract: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.62f)).padding(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$count انتخاب شده", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onClear) { Icon(Icons.Default.Close, contentDescription = "لغو انتخاب") }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ActionChip("کپی", Icons.Default.ContentCopy, onCopy)
            ActionChip("برش", Icons.Default.ContentCut, onCut)
            ActionChip("علاقه‌مندی", Icons.Default.FavoriteBorder, onFavorite)
            ActionChip("اشتراک", Icons.Default.Share, onShare)
            if (count == 1) ActionChip("تغییر نام", Icons.Default.Edit, onRename)
            ActionChip("فشرده‌سازی ZIP", Icons.Default.Archive, onZip)
            if (count == 1) ActionChip("استخراج ZIP", Icons.Default.Archive, onExtract)
            ActionChip("حذف", Icons.Default.Delete, onDelete)
        }
    }
}

@Composable
private fun ActionChip(label: String, icon: ImageVector, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(5.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRowCard(
    file: DocumentFile,
    selected: Boolean,
    favorite: Boolean,
    grid: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDetails: () -> Unit = {}
) {
    val folder = cachedIsDirectory(file)
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(20.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.58f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.20f)),
        colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.66f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
            FileIconBox(fileIcon(file), folder)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(cachedName(file).ifBlank { "بدون نام" }, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (folder) "پوشه" else formatBytes(cachedLength(file)) + "  •  " + friendlyFileType(file), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selected) Icon(Icons.Default.Check, contentDescription = "انتخاب شده", tint = MaterialTheme.colorScheme.primary)
            else {
                IconButton(onClick = onToggleFavorite) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = "علاقه‌مندی", tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                IconButton(onClick = onDetails) { Icon(Icons.Default.Info, contentDescription = "جزئیات") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCard(
    file: DocumentFile,
    selected: Boolean,
    favorite: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDetails: () -> Unit
) {
    val folder = cachedIsDirectory(file)
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick),
        shape = RoundedCornerShape(19.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.22f)),
        colors = CardDefaults.cardColors(containerColor = if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.17f) else MaterialTheme.colorScheme.surface.copy(alpha = 0.58f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileIconBox(fileIcon(file), folder, 48.dp)
                Spacer(Modifier.weight(1f))
                if (selected) Icon(Icons.Default.Check, contentDescription = "انتخاب شده", tint = MaterialTheme.colorScheme.primary)
                else {
                    IconButton(onClick = onToggleFavorite) { Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = "علاقه‌مندی", tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) }
                    IconButton(onClick = onDetails) { Icon(Icons.Default.MoreVert, contentDescription = "جزئیات") }
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(cachedName(file).ifBlank { "بدون نام" }, fontWeight = FontWeight.SemiBold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (folder) "پوشه" else formatBytes(cachedLength(file)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FileIconBox(icon: ImageVector, folder: Boolean, size: Dp = 44.dp) {
    Surface(Modifier.size(size), shape = RoundedCornerShape(15.dp), color = if (folder) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = if (folder) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(size * 0.52f)) }
    }
}

@Composable
internal fun FavoritesScreen(
    modifier: Modifier,
    files: List<DocumentFile>,
    onOpen: (DocumentFile) -> Unit,
    onRemove: (DocumentFile) -> Unit,
    onChooseFolder: () -> Unit
) {
    if (files.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.FavoriteBorder, contentDescription = null, modifier = Modifier.size(54.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(12.dp))
                Text("هنوز فایلی به علاقه‌مندی‌ها اضافه نشده", fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text("در بخش فایل‌ها روی علامت قلب بزن", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(14.dp))
                TextButton(onClick = onChooseFolder) { Text("انتخاب پوشه") }
            }
        }
    } else {
        LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item { SectionHeading("فایل‌های منتخب", files.size.toString() + " مورد ذخیره‌شده") }
            items(files, key = { it.uri.toString() }) { file ->
                FileRowCard(file, false, true, false, { onOpen(file) }, {}, { onRemove(file) })
            }
        }
    }
}

@Composable
internal fun SettingsScreen(
    modifier: Modifier,
    currentVersionName: String,
    updateStatus: String,
    updateChecking: Boolean,
    latestVersionName: String?,
    onCheckUpdates: () -> Unit,
    onShowUpdate: () -> Unit,
    rootFolder: DocumentFile?,
    showHidden: Boolean,
    gridMode: Boolean,
    sortMode: SortMode,
    recordRecentFiles: Boolean,
    confirmBeforeDelete: Boolean,
    homeShowSummary: Boolean,
    homeShowStorage: Boolean,
    homeShowCategories: Boolean,
    homeShowRecent: Boolean,
    homeShowLargest: Boolean,
    onShowHidden: (Boolean) -> Unit,
    onGridMode: (Boolean) -> Unit,
    onSortMode: (SortMode) -> Unit,
    onRecordRecentFiles: (Boolean) -> Unit,
    onConfirmBeforeDelete: (Boolean) -> Unit,
    onHomeShowSummary: (Boolean) -> Unit,
    onHomeShowStorage: (Boolean) -> Unit,
    onHomeShowCategories: (Boolean) -> Unit,
    onHomeShowRecent: (Boolean) -> Unit,
    onHomeShowLargest: (Boolean) -> Unit,
    onChooseFolder: () -> Unit,
    onRescan: () -> Unit,
    onClearRecents: () -> Unit,
    onResetSettings: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionHeading("تنظیمات File Manager", "رفتار برنامه و بخش‌های صفحهٔ اصلی را شخصی‌سازی کن")

        SettingsGroup("رفتار فایل‌ها", Icons.Default.Tune) {
            SettingsSwitchRow(
                "نمایش فایل‌های مخفی",
                "فایل‌ها و پوشه‌هایی که نامشان با نقطه شروع می‌شود",
                Icons.Default.Visibility,
                showHidden,
                onShowHidden
            )
            SettingsSwitchRow(
                "نمایش شبکه‌ای",
                "حالت پیش‌فرض نمایش فایل‌ها به‌صورت کارت‌های دو ستونه",
                Icons.Default.GridView,
                gridMode,
                onGridMode
            )
            SettingsSortRow(sortMode, onSortMode)
            SettingsSwitchRow(
                "ثبت فایل‌های اخیر",
                "فایل‌هایی که باز می‌کنی در تاریخچه ذخیره شوند",
                Icons.Default.History,
                recordRecentFiles,
                onRecordRecentFiles
            )
            SettingsSwitchRow(
                "تأیید پیش از حذف",
                "قبل از حذف فایل‌ها یک پیام تأیید نمایش داده شود",
                Icons.Default.Delete,
                confirmBeforeDelete,
                onConfirmBeforeDelete
            )
        }

        SettingsGroup("نمایش صفحهٔ اصلی", Icons.Default.Home) {
            SettingsSwitchRow(
                "نمایش آمار فایل‌ها و پوشه‌ها",
                "تعداد موارد در کارت پوشهٔ فعال",
                Icons.Default.Assessment,
                homeShowSummary,
                onHomeShowSummary
            )
            SettingsSwitchRow(
                "نمایش وضعیت حافظه",
                "میزان فضای مصرف‌شده و آزاد حافظهٔ داخلی",
                Icons.Default.Storage,
                homeShowStorage,
                onHomeShowStorage
            )
            SettingsSwitchRow(
                "نمایش دسته‌بندی سریع",
                "میانبر تصاویر، ویدئوها، موسیقی، اسناد و فایل‌های دیگر",
                Icons.Default.FolderCopy,
                homeShowCategories,
                onHomeShowCategories
            )
            SettingsSwitchRow(
                "نمایش فایل‌های اخیر",
                "فهرست فایل‌هایی که اخیراً باز کرده‌ای",
                Icons.Default.History,
                homeShowRecent,
                onHomeShowRecent
            )
            SettingsSwitchRow(
                "نمایش فایل‌های حجیم",
                "پنج فایل بزرگ پوشهٔ انتخاب‌شده",
                Icons.Default.BarChart,
                homeShowLargest,
                onHomeShowLargest
            )
        }

        SettingsGroup("به‌روزرسانی برنامه", Icons.Default.Refresh) {
            Text(
                "نسخهٔ نصب‌شده: " + currentVersionName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
            )
            SettingsActionRow(
                "بررسی به‌روزرسانی",
                updateStatus,
                Icons.Default.Refresh,
                onCheckUpdates
            )
            if (latestVersionName != null) {
                SettingsActionRow(
                    "مشاهده و نصب نسخهٔ " + latestVersionName,
                    "نسخهٔ جدید برای این برنامه منتشر شده است",
                    Icons.Default.Download,
                    onShowUpdate
                )
            }
        }

        SettingsGroup("پوشه و نگهداری", Icons.Default.FolderOpen) {
            Text(
                rootFolder?.let { cachedName(it).ifBlank { "پوشهٔ انتخاب‌شده" } }
                    ?: "هنوز پوشه‌ای انتخاب نشده",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
            )
            SettingsActionRow(
                "تغییر پوشهٔ اصلی",
                "انتخاب پوشه‌ای که فایل‌منیجر به آن دسترسی دارد",
                Icons.Default.FolderOpen,
                onChooseFolder
            )
            SettingsActionRow(
                "بازسازی فهرست فایل‌ها",
                "اسکن دوبارهٔ پوشهٔ انتخاب‌شده",
                Icons.Default.Refresh,
                onRescan
            )
            SettingsActionRow(
                "پاک کردن تاریخچهٔ اخیر",
                "حذف فهرست فایل‌های اخیراً بازشده",
                Icons.Default.DeleteOutline,
                onClearRecents
            )
            SettingsActionRow(
                "بازنشانی تنظیمات",
                "برگرداندن گزینه‌های این صفحه به حالت پیش‌فرض",
                Icons.Default.RestartAlt,
                onResetSettings
            )
        }

        Column(
            modifier = Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Text("File Manager • نسخهٔ " + currentVersionName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("ساخته شده توسط mobin", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(19.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            content = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
                content()
            }
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    description: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsSortRow(
    sortMode: SortMode,
    onSortMode: (SortMode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Default.Sort, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("مرتب‌سازی پیش‌فرض", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("ترتیب اولیهٔ فایل‌ها در فهرست", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            TextButton(onClick = { expanded = true }) {
                Text(sortMode.label)
                Icon(Icons.Default.ExpandMore, contentDescription = null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SortMode.values().forEach { mode ->
                DropdownMenuItem(
                    text = { Text(mode.label) },
                    leadingIcon = {
                        if (mode == sortMode) Icon(Icons.Default.Check, contentDescription = null)
                    },
                    onClick = {
                        onSortMode(mode)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingsActionRow(
    title: String,
    description: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun DetailLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
        Divider(color = MaterialTheme.colorScheme.surfaceVariant)
    }
}
