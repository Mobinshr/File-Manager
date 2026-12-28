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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeDashboard(
    modifier: Modifier,
    rootFolder: DocumentFile?,
    storageInfo: StorageInfo,
    recentFiles: List<DocumentFile>,
    largestFiles: List<DocumentFile>,
    favoriteCount: Int,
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
    onOpenFavorites: () -> Unit,
    onOpenRecent: () -> Unit,
    onSearch: (String) -> Unit,
    onCategory: (FileCategory) -> Unit,
    onOpenFile: (DocumentFile) -> Unit
) {
    var searchValue by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            TextField(
                value = searchValue,
                onValueChange = { searchValue = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("جستجو در فایل‌ها") },
                trailingIcon = {
                    IconButton(onClick = { if (searchValue.isNotBlank()) onSearch(searchValue.trim()) }) {
                        Icon(Icons.Default.Search, contentDescription = "جستجو")
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(32.dp),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onSearch = { if (searchValue.isNotBlank()) onSearch(searchValue.trim()) }
                ),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    disabledContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    cursorColor = MaterialTheme.colorScheme.primary
                )
            )
        }

        if (showCategories) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("دسته‌بندی فایل‌ها", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if (scanning) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    }
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        FileCategory.IMAGES,
                        FileCategory.VIDEOS,
                        FileCategory.DOCUMENTS,
                        FileCategory.AUDIO,
                        FileCategory.APK,
                        FileCategory.ARCHIVES
                    ).forEach { item ->
                        CategoryTile(
                            item,
                            categoryCounts[item] ?: 0,
                            Modifier.width(92.dp),
                            onCategory
                        )
                    }
                }
            }
        }

        item {
            Text("موقعیت مکانی", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(23.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column {
                    if (showStorage) {
                        StorageLocationRow(storageInfo, onOpenFiles)
                    }
                    if (showStorage && rootFolder != null) {
                        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                    }
                    if (rootFolder != null) {
                        LocationRow(
                            icon = Icons.Default.FolderOpen,
                            title = "پوشهٔ اصلی",
                            subtitle = if (showSummary) {
                                cachedName(rootFolder).ifBlank { "پوشهٔ انتخاب‌شده" } + " • " +
                                    toPersianDigits(fileCount.toString()) + " فایل، " +
                                    toPersianDigits(folderCount.toString()) + " پوشه"
                            } else {
                                cachedName(rootFolder).ifBlank { "پوشهٔ انتخاب‌شده" }
                            },
                            trailing = null,
                            onClick = onOpenFiles
                        )
                    } else {
                        LocationRow(
                            icon = Icons.Default.FolderOpen,
                            title = "انتخاب پوشهٔ اصلی",
                            subtitle = "برای دسترسی به فایل‌ها یک پوشه انتخاب کن",
                            trailing = null,
                            onClick = onChooseFolder
                        )
                    }
                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                    LocationRow(
                        icon = Icons.Default.FavoriteBorder,
                        title = "علاقه‌مندی‌ها",
                        subtitle = "فایل‌هایی که ذخیره کرده‌ای",
                        trailing = toPersianDigits(favoriteCount.toString()) + " مورد",
                        onClick = onOpenFavorites
                    )
                    if (showRecent) {
                        Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))
                        LocationRow(
                            icon = Icons.Default.History,
                            title = "اخیراً بازشده",
                            subtitle = "دسترسی به فایل‌های استفاده‌شده",
                            trailing = toPersianDigits(recentFiles.size.toString()) + " مورد",
                            onClick = onOpenRecent
                        )
                    }
                }
            }
        }

        if (showLargest && rootFolder != null && largestFiles.isNotEmpty()) {
            item {
                SectionHeading("فایل‌های حجیم", "پنج فایل بزرگ در پوشهٔ انتخاب‌شده")
            }
            items(largestFiles, key = { "largest_" + it.uri.toString() }) { file ->
                FileRowCard(file, false, false, false, { onOpenFile(file) }, {}, {})
            }
        }

        if (scanLimited) {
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
private fun StorageLocationRow(info: StorageInfo, onClick: () -> Unit) {
    val fraction = info.fraction.coerceIn(0f, 1f)
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 17.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            modifier = Modifier.size(43.dp),
            shape = RoundedCornerShape(11.dp),
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.PhoneAndroid, contentDescription = null, modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("ذخیره‌ساز داخلی", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                formatBytes(info.used) + " از " + formatBytes(info.total) + " استفاده شده",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LinearProgressIndicator(
                progress = fraction,
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(formatBytes(info.free), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text("آزاد", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LocationRow(icon: ImageVector, title: String, subtitle: String, trailing: String?, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Surface(Modifier.size(38.dp), RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!trailing.isNullOrBlank()) {
            Text(trailing, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(6.dp))
        }
        Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun categoryTint(category: FileCategory): Color = when (category) {
    FileCategory.IMAGES -> Color(0xFF55B98B)
    FileCategory.VIDEOS -> Color(0xFFF2A43A)
    FileCategory.AUDIO -> Color(0xFF9A72E8)
    FileCategory.DOCUMENTS -> Color(0xFF4F9DE7)
    FileCategory.APK -> Color(0xFF56A4A8)
    FileCategory.ARCHIVES -> Color(0xFFE18C54)
    else -> Color(0xFF8A9BAE)
}

@Composable
private fun CategoryTile(category: FileCategory, count: Int, modifier: Modifier, onClick: (FileCategory) -> Unit) {
    val tint = categoryTint(category)
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surface).clickable { onClick(category) }.padding(horizontal = 10.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp), horizontalAlignment = Alignment.Start) {
        Surface(shape = RoundedCornerShape(12.dp), color = tint.copy(alpha = 0.13f), modifier = Modifier.size(42.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(category.icon, contentDescription = null, tint = tint, modifier = Modifier.size(23.dp))
            }
        }
        Text(category.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Text(toPersianDigits(count.toString()) + " مورد", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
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
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("جستجو در پوشه‌های انتخاب‌شده") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            trailingIcon = { if (query.isNotBlank()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Default.Close, contentDescription = "پاک کردن") } },
            shape = RoundedCornerShape(16.dp),
            colors = TextFieldDefaults.colors(focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f), focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, cursorColor = MaterialTheme.colorScheme.primary)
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
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRowCard(file: DocumentFile, selected: Boolean, favorite: Boolean, grid: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onToggleFavorite: () -> Unit, onDetails: () -> Unit = {}) {
    val folder = cachedIsDirectory(file)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f) else Color.Transparent)
            .padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            FileIconBox(fileIcon(file), folder, 38.dp)
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(cachedName(file).ifBlank { "بدون نام" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (folder) "پوشه" else formatBytes(cachedLength(file)) + " • " + friendlyFileType(file), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = "انتخاب شده", tint = MaterialTheme.colorScheme.primary)
            } else {
                IconButton(modifier = Modifier.size(40.dp), onClick = onToggleFavorite) {
                    Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = "علاقه‌مندی",
                        tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(19.dp))
                }
                IconButton(modifier = Modifier.size(40.dp), onClick = onDetails) {
                    Icon(Icons.Default.Info, contentDescription = "جزئیات", modifier = Modifier.size(19.dp))
                }
            }
        }
        Divider(modifier = Modifier.padding(start = 52.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), thickness = 0.7.dp)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCard(file: DocumentFile, selected: Boolean, favorite: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, onToggleFavorite: () -> Unit, onDetails: () -> Unit) {
    val folder = cachedIsDirectory(file)
    val cardShape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(cardShape)
        .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f), cardShape)
        .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(11.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FileIconBox(fileIcon(file), folder, 40.dp)
            Spacer(Modifier.weight(1f))
            if (selected) {
                Icon(Icons.Default.Check, contentDescription = "انتخاب شده", tint = MaterialTheme.colorScheme.primary)
            } else {
                IconButton(modifier = Modifier.size(36.dp), onClick = onToggleFavorite) {
                    Icon(if (favorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, contentDescription = "علاقه‌مندی",
                        tint = if (favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                }
                IconButton(modifier = Modifier.size(36.dp), onClick = onDetails) {
                    Icon(Icons.Default.MoreVert, contentDescription = "جزئیات", modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(cachedName(file).ifBlank { "بدون نام" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
        Text(if (folder) "پوشه" else formatBytes(cachedLength(file)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun FileIconBox(icon: ImageVector, folder: Boolean, size: Dp = 44.dp) {
    Surface(Modifier.size(size), shape = RoundedCornerShape(15.dp), color = if (folder) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.58f)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, contentDescription = null, tint = if (folder) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(size * 0.52f)) }
    }
}

@Composable
internal fun RecentFilesScreen(
    modifier: Modifier,
    files: List<DocumentFile>,
    onOpen: (DocumentFile) -> Unit,
    onClear: () -> Unit
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    SectionHeading("اخیراً بازشده", "فایل‌هایی که آخرین بار استفاده شده‌اند")
                }
                if (files.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("پاک‌کردن") }
                }
            }
        }
        if (files.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 42.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("هنوز فایلی باز نشده", fontWeight = FontWeight.SemiBold)
                    Text("فایل‌های استفاده‌شده در این بخش نمایش داده می‌شوند.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            items(files, key = { "recent_screen_" + it.uri.toString() }) { file ->
                FileRowCard(file, false, false, false, { onOpen(file) }, {}, {})
            }
        }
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
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        SectionHeading("تنظیمات", "مدیریت رفتار و ظاهر برنامه")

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
private fun SettingsGroup(title: String, icon: ImageVector, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 1.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(modifier = Modifier.size(31.dp), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.09f)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                }
            }
            Spacer(Modifier.width(9.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f), thickness = 0.8.dp)
        content()
    }
}

@Composable
private fun SettingsSwitchRow(title: String, description: String, icon: ImageVector, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(7.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsSortRow(sortMode: SortMode, onSortMode: (SortMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Sort, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text("مرتب‌سازی پیش‌فرض", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text("ترتیب اولیهٔ فایل‌ها در فهرست", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            TextButton(onClick = { expanded = true }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                Text(sortMode.label)
                Icon(Icons.Default.ExpandMore, contentDescription = null)
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            SortMode.values().forEach { mode ->
                DropdownMenuItem(text = { Text(mode.label) }, leadingIcon = { if (mode == sortMode) Icon(Icons.Default.Check, contentDescription = null) },
                    onClick = { onSortMode(mode); expanded = false })
            }
        }
    }
}

@Composable
private fun SettingsActionRow(title: String, description: String, icon: ImageVector, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 3.dp, vertical = 5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Surface(modifier = Modifier.size(32.dp), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp))
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Default.ChevronLeft, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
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
