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
import androidx.compose.ui.text.style.TextAlign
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

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { FileManagerTheme { FileManagerApp() } }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun FileManagerApp() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("tiger_files_preferences", Context.MODE_PRIVATE) }
    val initialRoot = remember(context, prefs) { restorePersistedRootFolder(context, prefs) }
    var rootFolder by remember { mutableStateOf(initialRoot) }
    val pathStack = remember { mutableStateListOf<DocumentFile>().apply { initialRoot?.let { add(it) } } }
    var screen by remember { mutableStateOf(AppScreen.HOME) }
    var category by remember { mutableStateOf(FileCategory.ALL) }
    var query by remember { mutableStateOf("") }
    var sortMode by remember(prefs) {
        mutableStateOf(
            runCatching {
                SortMode.valueOf(prefs.getString("sort_mode", SortMode.NAME.name) ?: SortMode.NAME.name)
            }.getOrDefault(SortMode.NAME)
        )
    }
    var gridMode by remember(prefs) { mutableStateOf(prefs.getBoolean("grid_mode", true)) }
    var showHidden by remember(prefs) { mutableStateOf(prefs.getBoolean("show_hidden", false)) }
    var recordRecentFiles by remember(prefs) { mutableStateOf(prefs.getBoolean("record_recent", true)) }
    var confirmBeforeDelete by remember(prefs) { mutableStateOf(prefs.getBoolean("confirm_delete", true)) }
    var homeShowSummary by remember(prefs) { mutableStateOf(prefs.getBoolean("home_show_summary", true)) }
    var homeShowStorage by remember(prefs) { mutableStateOf(prefs.getBoolean("home_show_storage", true)) }
    var homeShowCategories by remember(prefs) { mutableStateOf(prefs.getBoolean("home_show_categories", true)) }
    var homeShowRecent by remember(prefs) { mutableStateOf(prefs.getBoolean("home_show_recent", true)) }
    var homeShowLargest by remember(prefs) { mutableStateOf(prefs.getBoolean("home_show_largest", true)) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(false) }
    var loadingFolder by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var allFiles by remember { mutableStateOf<List<DocumentFile>>(emptyList()) }
    var currentFolderFiles by remember { mutableStateOf<List<DocumentFile>>(emptyList()) }
    var dashboardCounts by remember { mutableStateOf(FileCategory.values().associateWith { 0 }) }
    var dashboardFileCount by remember { mutableIntStateOf(0) }
    var dashboardFolderCount by remember { mutableIntStateOf(0) }
    var dashboardLargestFiles by remember { mutableStateOf<List<DocumentFile>>(emptyList()) }
    var dashboardScanLimited by remember { mutableStateOf(false) }
    var storageInfo by remember { mutableStateOf(StorageInfo(0L, 0L)) }
    var transferProgress by remember { mutableStateOf<CopyProgress?>(null) }
    var transferCancellation by remember { mutableStateOf<CopyCancellation?>(null) }
    val selectedUris = remember { mutableStateListOf<String>() }
    val favoriteUris = remember { mutableStateListOf<String>().apply { addAll(prefs.getStringSet("favorites", emptySet()).orEmpty()) } }
    val recentUris = remember { mutableStateListOf<String>().apply { addAll(prefs.getString("recents", "").orEmpty().split("\n").filter { it.isNotBlank() }) } }
    var clipboardFiles by remember { mutableStateOf<List<DocumentFile>>(emptyList()) }
    var clipboardIsCut by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var createAsFile by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showDetailsDialog by remember { mutableStateOf(false) }
    var nameInput by remember { mutableStateOf("") }
    var detailsTarget by remember { mutableStateOf<DocumentFile?>(null) }
    var showEditorDialog by remember { mutableStateOf(false) }
    var editorFile by remember { mutableStateOf<DocumentFile?>(null) }
    var editorText by remember { mutableStateOf("") }
    var editorLoading by remember { mutableStateOf(false) }
    var editorSaving by remember { mutableStateOf(false) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var moreMenuExpanded by remember { mutableStateOf(false) }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var updateChecking by remember { mutableStateOf(false) }
    var updateStatus by remember { mutableStateOf("هنوز بررسی نشده") }
    var showUpdateDialog by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val currentFolder = pathStack.lastOrNull()
    val currentVersionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "نامشخص"
        }.getOrDefault("نامشخص")
    }

    fun checkForUpdates() {
        if (updateChecking) return
        scope.launch {
            updateChecking = true
            updateStatus = "در حال بررسی نسخهٔ جدید..."
            val result = runCatching { AppUpdateClient.checkForUpdate(context) }
            result.onSuccess { available ->
                prefs.edit().putLong("last_update_check", System.currentTimeMillis()).apply()
                updateInfo = available
                if (available != null) {
                    updateStatus = "نسخهٔ جدید " + available.versionName + " آماده است"
                    showUpdateDialog = true
                } else {
                    updateStatus = "برنامه به‌روز است"
                }
            }.onFailure {
                updateStatus = "بررسی ناموفق بود؛ اتصال اینترنت را بررسی کن"
            }
            updateChecking = false
        }
    }

    LaunchedEffect(Unit) {
        val lastCheck = prefs.getLong("last_update_check", 0L)
        val oneDay = 24L * 60L * 60L * 1000L
        if (System.currentTimeMillis() - lastCheck >= oneDay) checkForUpdates()
    }

    fun refreshFileData() {
        documentMetadataCache.clear()
        refreshKey++
    }
    LaunchedEffect(refreshKey) {
        storageInfo = withContext(Dispatchers.IO) { readStorageInfo() }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
                val grants = context.contentResolver.persistedUriPermissions.map {
                    PersistedTreeGrant(it.uri.toString(), it.isReadPermission, it.isWritePermission)
                }
                check(hasRequiredPersistedTreeGrant(uri.toString(), grants)) { "Persisted read/write access was not granted" }
                val chosen = requireNotNull(DocumentFile.fromTreeUri(context, uri)) {
                    "Selected folder is unavailable"
                }
                check(chosen.exists() && chosen.canRead() && chosen.canWrite()) {
                    "Selected folder is not readable and writable"
                }
                rootFolder = chosen
                pathStack.clear()
                pathStack.add(chosen)
                prefs.edit().putString("root_uri", uri.toString()).apply()
                selectedUris.clear()
                query = ""
                category = FileCategory.ALL
                screen = AppScreen.HOME
                refreshFileData()
            }.onFailure {
                prefs.edit().remove("root_uri").apply()
                Toast.makeText(context, "پوشه انتخاب‌شده دسترسی خواندن و نوشتن پایدار ندارد؛ دوباره انتخابش کن", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(rootFolder, refreshKey) {
        scanning = true
        // Drop references and metadata from the previous scan immediately. This
        // also prevents global search from briefly showing results from an old root.
        allFiles = emptyList()
        documentMetadataCache.clear()
        try {
            val summary = withContext(Dispatchers.IO) { scanFolderSummary(rootFolder) }
            allFiles = summary.files
            dashboardCounts = summary.categoryCounts
            dashboardFileCount = summary.fileCount
            dashboardFolderCount = summary.folderCount
            dashboardLargestFiles = summary.largestFiles
            dashboardScanLimited = summary.scanLimited
        } finally {
            scanning = false
        }
    }

    // Enumerate the current folder on IO and keep the previous list until the new one is ready.
    LaunchedEffect(currentFolder, refreshKey) {
        loadingFolder = true
        try {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { currentFolder?.listFiles()?.toList().orEmpty().onEach(::cacheDocumentMetadata) }
                    .getOrDefault(emptyList())
            }
            currentFolderFiles = loaded
        } finally {
            loadingFolder = false
        }
    }

    val indexedFiles = remember(allFiles) { allFiles.associateBy { it.uri.toString() } }
    val favoriteKeys = favoriteUris.toList()
    val recentKeys = recentUris.toList()
    val selectedKeys = selectedUris.toSet()
    val favoriteFiles = remember(indexedFiles, favoriteKeys) { favoriteKeys.mapNotNull { indexedFiles[it] } }
    val recentFiles = remember(indexedFiles, recentKeys) {
        recentKeys.mapNotNull { indexedFiles[it] }.distinctBy { it.uri.toString() }.take(8)
    }
    var visibleFiles by remember { mutableStateOf<List<DocumentFile>>(emptyList()) }
    var preparingList by remember { mutableStateOf(false) }
    LaunchedEffect(
        screen, favoriteFiles, allFiles, currentFolderFiles, query, showHidden, category, sortMode
    ) {
        preparingList = true
        try {
            val source = when (screen) {
                AppScreen.FAVORITES -> favoriteFiles
                AppScreen.FILES -> if (query.isNotBlank() || category != FileCategory.ALL) allFiles else currentFolderFiles
                else -> emptyList()
            }
            val prepared = withContext(Dispatchers.Default) {
                val filtered = if (screen == AppScreen.FILES) source.filter { file ->
                    val name = cachedName(file)
                    val nameOk = query.isBlank() || name.contains(query, ignoreCase = true)
                    val hiddenOk = showHidden || !name.startsWith(".")
                    nameOk && hiddenOk && matchesCategory(file, category)
                } else source
                when (sortMode) {
                    SortMode.NAME -> filtered.sortedWith(compareBy<DocumentFile>({ !cachedIsDirectory(it) }, { cachedName(it).lowercase(Locale.ROOT) }))
                    SortMode.SIZE -> filtered.sortedByDescending { cachedLength(it) }
                    SortMode.DATE -> filtered.sortedByDescending { cachedLastModified(it) }
                    SortMode.TYPE -> filtered.sortedWith(compareBy<DocumentFile>(
                        { !cachedIsDirectory(it) },
                        { cachedName(it).substringAfterLast('.', "").lowercase(Locale.ROOT) },
                        { cachedName(it).lowercase(Locale.ROOT) }
                    ))
                }
            }
            visibleFiles = prepared
        } finally {
            preparingList = false
        }
    }
    val selectedFiles = remember(visibleFiles, selectedKeys) {
        visibleFiles.filter { selectedKeys.contains(it.uri.toString()) }
    }

    fun persistFavorites() { prefs.edit().putStringSet("favorites", favoriteUris.toSet()).apply() }
    fun toggleFavorite(file: DocumentFile) {
        val key = file.uri.toString()
        if (favoriteUris.contains(key)) favoriteUris.remove(key) else favoriteUris.add(key)
        persistFavorites()
    }
    fun recordRecent(file: DocumentFile) {
        if (!recordRecentFiles) return
        val key = file.uri.toString()
        recentUris.remove(key)
        recentUris.add(0, key)
        while (recentUris.size > 30) recentUris.removeAt(recentUris.lastIndex)
        prefs.edit().putString("recents", recentUris.joinToString("\n")).apply()
    }
    fun navigateToFolder(folder: DocumentFile) {
        pathStack.add(folder)
        screen = AppScreen.FILES
        category = FileCategory.ALL
        query = ""
        selectedUris.clear()
    }
    fun selectCategory(item: FileCategory) {
        category = item
        screen = AppScreen.FILES
        query = ""
        selectedUris.clear()
    }
    fun navigateToBreadcrumb(index: Int) {
        if (index in pathStack.indices) {
            while (pathStack.lastIndex > index) pathStack.removeAt(pathStack.lastIndex)
            selectedUris.clear()
            query = ""
            category = FileCategory.ALL
        }
    }
    fun openDocument(file: DocumentFile) {
        if (cachedIsDirectory(file)) {
            navigateToFolder(file)
        } else {
            recordRecent(file)
            if (isEditableTextFile(file)) {
                scope.launch {
                    val fileSize = withContext(Dispatchers.IO) {
                        cachedLength(file).takeIf { it > 0L }
                            ?: runCatching { file.length() }.getOrDefault(0L)
                    }
                    if (fileSize > MAX_TEXT_EDITOR_BYTES) {
                        Toast.makeText(context, "این فایل برای ویرایش داخلی بیش از یک مگابایت است", Toast.LENGTH_LONG).show()
                        return@launch
                    }
                    editorFile = file
                    editorText = ""
                    editorLoading = true
                    showEditorDialog = true
                    val loaded = withContext(Dispatchers.IO) {
                        runCatching {
                            val input = context.contentResolver.openInputStream(file.uri)
                                ?: throw IOException("Cannot open text file")
                            input.bufferedReader(Charsets.UTF_8).use { reader ->
                                val output = StringBuilder()
                                val buffer = CharArray(8192)
                                while (true) {
                                    val count = reader.read(buffer)
                                    if (count < 0) break
                                    if (output.length + count > MAX_TEXT_EDITOR_CHARS) {
                                        throw IOException("Text file exceeds editor limit")
                                    }
                                    output.append(buffer, 0, count)
                                }
                                output.toString()
                            }
                        }
                    }
                    editorLoading = false
                    val content = loaded.getOrNull()
                    if (loaded.isSuccess && content != null) {
                        editorText = content
                    } else {
                        showEditorDialog = false
                        editorFile = null
                        Toast.makeText(context, "خواندن فایل انجام نشد", Toast.LENGTH_SHORT).show()
                    }
                }
            } else {
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(file.uri, cachedMimeType(file).ifBlank { mimeFromName(cachedName(file)) })
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                try {
                    context.startActivity(Intent.createChooser(intent, "باز کردن فایل با"))
                } catch (_: Exception) {
                    Toast.makeText(context, "برنامه‌ای برای باز کردن این فایل پیدا نشد", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun saveEditedFile() {
        val target = editorFile ?: return
        val content = editorText
        scope.launch {
            editorSaving = true
            val saved = withContext(Dispatchers.IO) {
                safeReplaceTextDocument(context, target, content)
            }
            editorSaving = false
            if (saved) {
                showEditorDialog = false
                editorFile = null
                Toast.makeText(context, "تغییرات با بررسی سلامت ذخیره شد", Toast.LENGTH_SHORT).show()
                refreshFileData()
            } else {
                Toast.makeText(context, "ذخیره امن ممکن نشد؛ فایل قبلی حفظ شد. پوشه‌ای را انتخاب کن که تغییر نام فایل را پشتیبانی کند.", Toast.LENGTH_LONG).show()
            }
        }
    }
    fun shareFiles(files: List<DocumentFile>) {
        if (files.isEmpty()) return
        try {
            val uris = ArrayList<Uri>().apply { addAll(files.map { it.uri }) }
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = cachedMimeType(files.first()).ifBlank { "*/*" }
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                    clipData = ClipData.newUri(context.contentResolver, "فایل", uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = "*/*"
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    clipData = ClipData.newUri(context.contentResolver, "فایل‌ها", uris.first()).also { clip ->
                        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
                    }
                }
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری"))
        } catch (_: Exception) { Toast.makeText(context, "اشتراک‌گذاری انجام نشد", Toast.LENGTH_SHORT).show() }
    }
    fun deleteSelected() {
        if (busy) return
        val targets = selectedFiles.toList()
        scope.launch {
            busy = true
            val removed = withContext(Dispatchers.IO) { targets.count { deleteDocumentTree(it) } }
            busy = false
            selectedUris.clear()
            refreshFileData()
            Toast.makeText(context, "$removed مورد حذف شد", Toast.LENGTH_SHORT).show()
        }
    }
    fun copyOrCutSelection(cut: Boolean) {
        if (busy) return
        clipboardFiles = selectedFiles.toList()
        clipboardIsCut = cut
        selectedUris.clear()
        Toast.makeText(context, if (cut) "برای انتقال، وارد مقصد شو و جای‌گذاری را بزن" else "برای کپی، وارد مقصد شو و جای‌گذاری را بزن", Toast.LENGTH_SHORT).show()
    }
    fun pasteClipboard() {
        if (busy) return
        val destination = currentFolder ?: return
        val pending = clipboardFiles
        val moving = clipboardIsCut
        if (pending.isEmpty()) return
        scope.launch {
            busy = true
            val planAndStorage = withContext(Dispatchers.IO) {
                buildCopyPlan(pending) to readStorageInfo()
            }
            val plan = planAndStorage.first
            val storage = planAndStorage.second
            if (plan == null || !isCopyPlanAllowed(plan, storage.free)) {
                busy = false
                val reason = when {
                    plan == null -> "برآورد عملیات انجام نشد یا تعداد/عمق موارد بیش از حد مجاز است"
                    plan.totalBytes > MAX_COPY_BYTES -> "حجم عملیات از سقف ۸ گیگابایت بیشتر است"
                    storage.free > 0L && plan.totalBytes > 0L -> "فضای خالی کافی نیست؛ ۳۲ مگابایت فضای رزرو نیز در نظر گرفته می‌شود"
                    else -> "عملیات از محدودیت ایمنی عبور می‌کند"
                }
                Toast.makeText(context, reason, Toast.LENGTH_LONG).show()
                return@launch
            }

            val cancellation = CopyCancellation()
            transferCancellation = cancellation
            transferProgress = CopyProgress(0L, plan.totalBytes, 0, plan.totalItems)
            var completed = 0
            var failed = 0
            var sourceDeleteFailed = 0
            var cancelled = false
            var completedBytes = 0L
            var completedItems = 0
            val remaining = ArrayList<DocumentFile>()

            withContext(Dispatchers.IO) {
                for ((index, source) in pending.withIndex()) {
                    if (cancellation.isCancelled()) {
                        cancelled = true
                        remaining.addAll(pending.drop(index))
                        break
                    }
                    val sourcePlan = buildCopyPlan(listOf(source))
                    if (sourcePlan == null) {
                        failed++
                        remaining.add(source)
                        continue
                    }
                    val copied = copyDocument(context, source, destination, cancellation) { progress ->
                        transferProgress = CopyProgress(
                            (completedBytes + progress.bytesCompleted).coerceAtMost(plan.totalBytes),
                            plan.totalBytes,
                            (completedItems + progress.itemsCompleted).coerceAtMost(plan.totalItems),
                            plan.totalItems,
                            cancellation.isCancelled()
                        )
                    }
                    if (copied == null) {
                        if (cancellation.isCancelled()) {
                            cancelled = true
                            remaining.add(source)
                            remaining.addAll(pending.drop(index + 1))
                            break
                        }
                        failed++
                        remaining.add(source)
                    } else {
                        if (moving && cancellation.isCancelled()) {
                            deleteDocumentTree(copied)
                            cancelled = true
                            remaining.add(source)
                            remaining.addAll(pending.drop(index + 1))
                            break
                        }
                        completed++
                        if (moving && !runCatching { source.delete() }.getOrDefault(false)) {
                            sourceDeleteFailed++
                        }
                    }
                    completedBytes = (completedBytes + sourcePlan.totalBytes).coerceAtMost(plan.totalBytes)
                    completedItems = (completedItems + sourcePlan.totalItems).coerceAtMost(plan.totalItems)
                    transferProgress = CopyProgress(
                        completedBytes, plan.totalBytes, completedItems, plan.totalItems, cancellation.isCancelled()
                    )
                }
            }
            busy = false
            transferCancellation = null
            transferProgress = null
            clipboardFiles = remaining
            if (clipboardFiles.isEmpty()) clipboardIsCut = false
            refreshFileData()
            val action = if (moving) "منتقل شد" else "کپی شد"
            val message = buildString {
                append("$completed مورد $action")
                if (moving && sourceDeleteFailed > 0) append("؛ حذف $sourceDeleteFailed فایل مبدا ناموفق بود و نسخه کپی‌شده باقی ماند")
                if (failed > 0) append("؛ $failed مورد ناموفق ماند و در کلیپ‌بورد حفظ شد")
                if (cancelled) append("؛ عملیات به درخواست کاربر متوقف شد")
            }
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }

    fun compressSelectedFiles() {
        if (busy) return
        val sources = selectedFiles.toList()
        val destination = currentFolder
        if (sources.isEmpty() || destination == null) return
        scope.launch {
            busy = true
            val archive = withContext(Dispatchers.IO) {
                createZipArchive(context, sources, destination, "FileManager_${System.currentTimeMillis()}.zip")
            }
            busy = false
            if (archive != null) {
                selectedUris.clear()
                refreshFileData()
                Toast.makeText(context, "فایل فشرده ساخته شد", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "فشرده‌سازی انجام نشد؛ فضای خالی و دسترسی پوشه را بررسی کن", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun extractSelectedZip() {
        if (busy) return
        val archive = selectedFiles.singleOrNull()
        val destination = currentFolder
        if (archive == null || destination == null) return
        if (!hasExtension(archive, setOf("zip"))) {
            Toast.makeText(context, "فعلاً فقط فایل‌های ZIP قابل استخراج هستند", Toast.LENGTH_SHORT).show()
            return
        }
        scope.launch {
            busy = true
            val extracted = withContext(Dispatchers.IO) {
                extractZipArchive(context, archive, destination)
            }
            busy = false
            if (extracted != null) {
                selectedUris.clear()
                refreshFileData()
                Toast.makeText(context, "${extracted.second} فایل استخراج شد", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "استخراج انجام نشد؛ فایل ZIP ممکن است خراب یا بیش از حد بزرگ باشد", Toast.LENGTH_LONG).show()
            }
        }
    }

    BackHandler(enabled = screen == AppScreen.FILES && pathStack.size > 1) {
        pathStack.removeAt(pathStack.lastIndex)
        selectedUris.clear()
        query = ""
        category = FileCategory.ALL
    }

    Box(Modifier.fillMaxSize()) {
        FileManagerBackdrop(Modifier.matchParentSize())
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            if (screen == AppScreen.HOME) "مرور" else screen.label,
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.End,
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    navigationIcon = {
                        if (screen == AppScreen.FILES && pathStack.size > 1) {
                            IconButton(onClick = {
                                pathStack.removeAt(pathStack.lastIndex)
                                selectedUris.clear()
                                query = ""
                                category = FileCategory.ALL
                            }) {
                                Icon(Icons.Default.ArrowBack, contentDescription = "بازگشت")
                            }
                        }
                    },
                    actions = {
                        if (screen == AppScreen.FILES) {
                            IconButton(onClick = {
                                val nextMode = !gridMode
                                gridMode = nextMode
                                prefs.edit().putBoolean("grid_mode", nextMode).apply()
                            }) {
                                Icon(if (gridMode) Icons.Default.List else Icons.Default.GridView, contentDescription = "تغییر نمایش")
                            }
                            Box {
                                IconButton(onClick = { sortMenuExpanded = true }) {
                                    Icon(Icons.Default.Sort, contentDescription = "مرتب‌سازی")
                                }
                                DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                                    SortMode.values().forEach { mode ->
                                        DropdownMenuItem(
                                            text = { Text("مرتب‌سازی بر اساس " + mode.label) },
                                            onClick = {
                                                sortMode = mode
                                                prefs.edit().putString("sort_mode", mode.name).apply()
                                                sortMenuExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        Box {
                            IconButton(onClick = { moreMenuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "گزینه‌های بیشتر")
                            }
                            DropdownMenu(expanded = moreMenuExpanded, onDismissRequest = { moreMenuExpanded = false }) {
                                DropdownMenuItem(
                                    text = { Text("علاقه‌مندی‌ها") },
                                    leadingIcon = { Icon(Icons.Default.FavoriteBorder, contentDescription = null) },
                                    onClick = {
                                        moreMenuExpanded = false
                                        screen = AppScreen.FAVORITES
                                        selectedUris.clear()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("انتخاب پوشهٔ اصلی") },
                                    leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null) },
                                    onClick = {
                                        moreMenuExpanded = false
                                        folderPicker.launch(null)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("تازه‌سازی") },
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                    onClick = {
                                        moreMenuExpanded = false
                                        refreshFileData()
                                    }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            },
            bottomBar = {
                Column {
                    Divider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f), thickness = 0.7.dp)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        tonalElevation = 0.dp
                    ) {
                        listOf(AppScreen.RECENT, AppScreen.HOME, AppScreen.SETTINGS).forEach { item ->
                            val icon = when (item) {
                                AppScreen.RECENT -> Icons.Default.History
                                AppScreen.HOME -> Icons.Default.Folder
                                AppScreen.SETTINGS -> Icons.Default.Settings
                                AppScreen.FILES -> Icons.Default.FolderOpen
                                AppScreen.FAVORITES -> Icons.Default.Favorite
                            }
                            NavigationBarItem(
                                selected = screen == item || (item == AppScreen.HOME && screen == AppScreen.FILES),
                                onClick = {
                                    screen = item
                                    selectedUris.clear()
                                    query = ""
                                },
                                icon = { Icon(icon, contentDescription = null) },
                                label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (screen == AppScreen.FILES && currentFolder != null) {
                    FloatingActionButton(onClick = {
                        createAsFile = false
                        nameInput = ""
                        showCreateDialog = true
                    }) { Icon(Icons.Default.CreateNewFolder, contentDescription = "ایجاد فایل یا پوشه") }
                }
            },
            containerColor = MaterialTheme.colorScheme.background
        ) { padding ->

        when (screen) {
            AppScreen.HOME -> HomeDashboard(
                modifier = Modifier.padding(padding),
                rootFolder = rootFolder,
                storageInfo = storageInfo,
                recentFiles = recentFiles,
                largestFiles = dashboardLargestFiles,
                favoriteCount = favoriteFiles.size,
                fileCount = dashboardFileCount,
                folderCount = dashboardFolderCount,
                categoryCounts = dashboardCounts,
                scanning = scanning,
                scanLimited = dashboardScanLimited,
                showSummary = homeShowSummary,
                showStorage = homeShowStorage,
                showCategories = homeShowCategories,
                showRecent = homeShowRecent,
                showLargest = homeShowLargest,
                onChooseFolder = { folderPicker.launch(null) },
                onOpenFiles = { screen = AppScreen.FILES; category = FileCategory.ALL; query = "" },
                onOpenFavorites = { screen = AppScreen.FAVORITES; selectedUris.clear() },
                onOpenRecent = { screen = AppScreen.RECENT; selectedUris.clear() },
                onSearch = { searchQuery ->
                    query = searchQuery
                    category = FileCategory.ALL
                    selectedUris.clear()
                    screen = AppScreen.FILES
                },
                onCategory = { selectCategory(it) },
                onOpenFile = { openDocument(it) }
            )
            AppScreen.FILES -> BrowserScreen(
                Modifier.padding(padding), rootFolder, currentFolder, pathStack.toList(),
                if (preparingList || loadingFolder) emptyList() else visibleFiles,
                query, { query = it; selectedUris.clear() }, category, { category = it; selectedUris.clear() }, gridMode,
                selectedUris.toSet(),
                visibleFiles.isNotEmpty() && visibleFiles.all { selectedUris.contains(it.uri.toString()) },
                selectedUris.size, clipboardFiles.size, clipboardIsCut, busy || scanning || loadingFolder || preparingList,
                dashboardScanLimited,
                onChooseFolder = { folderPicker.launch(null) },
                onOpen = { openDocument(it) },
                onLongSelect = { if (!selectedUris.contains(it.uri.toString())) selectedUris.add(it.uri.toString()) },
                onToggleSelect = { val key = it.uri.toString(); if (selectedUris.contains(key)) selectedUris.remove(key) else selectedUris.add(key) },
                onCopy = { copyOrCutSelection(false) },
                onCut = { copyOrCutSelection(true) },
                onFavorite = { selectedFiles.forEach { file -> toggleFavorite(file) }; selectedUris.clear() },
                onShare = { shareFiles(selectedFiles) },
                onDelete = {
                    if (confirmBeforeDelete) showDeleteDialog = true else deleteSelected()
                },
                onRename = { nameInput = selectedFiles.singleOrNull()?.let { cachedName(it) }.orEmpty(); showRenameDialog = true },
                onPaste = { pasteClipboard() },
                onRefresh = { refreshFileData() },
                onClearSelection = { selectedUris.clear() },
                onZip = { compressSelectedFiles() },
                onExtract = { extractSelectedZip() },
                onDetails = { detailsTarget = it; showDetailsDialog = true },
                isFavorite = { favoriteUris.contains(it.uri.toString()) },
                onToggleFavorite = { toggleFavorite(it) },
                onToggleSelectAll = {
                    val keys = visibleFiles.map { it.uri.toString() }
                    if (keys.isNotEmpty() && keys.all { selectedUris.contains(it) }) selectedUris.clear()
                    else {
                        selectedUris.clear()
                        selectedUris.addAll(keys)
                    }
                },
                onNavigateTo = { navigateToBreadcrumb(it) }
            )
            AppScreen.RECENT -> RecentFilesScreen(
                modifier = Modifier.padding(padding),
                files = recentFiles,
                onOpen = { openDocument(it) },
                onClear = {
                    recentUris.clear()
                    prefs.edit().remove("recents").apply()
                }
            )
            AppScreen.FAVORITES -> FavoritesScreen(
                Modifier.padding(padding), favoriteFiles, { openDocument(it) }, { toggleFavorite(it) },
                { folderPicker.launch(null) }
            )
            AppScreen.SETTINGS -> SettingsScreen(
                modifier = Modifier.padding(padding),
                currentVersionName = currentVersionName,
                updateStatus = if (updateChecking) "در حال بررسی..." else updateStatus,
                updateChecking = updateChecking,
                latestVersionName = updateInfo?.versionName,
                onCheckUpdates = { checkForUpdates() },
                onShowUpdate = { if (updateInfo != null) showUpdateDialog = true },
                rootFolder = rootFolder,
                showHidden = showHidden,
                gridMode = gridMode,
                sortMode = sortMode,
                recordRecentFiles = recordRecentFiles,
                confirmBeforeDelete = confirmBeforeDelete,
                homeShowSummary = homeShowSummary,
                homeShowStorage = homeShowStorage,
                homeShowCategories = homeShowCategories,
                homeShowRecent = homeShowRecent,
                homeShowLargest = homeShowLargest,
                onShowHidden = {
                    showHidden = it
                    prefs.edit().putBoolean("show_hidden", it).apply()
                },
                onGridMode = {
                    gridMode = it
                    prefs.edit().putBoolean("grid_mode", it).apply()
                },
                onSortMode = {
                    sortMode = it
                    prefs.edit().putString("sort_mode", it.name).apply()
                },
                onRecordRecentFiles = {
                    recordRecentFiles = it
                    prefs.edit().putBoolean("record_recent", it).apply()
                },
                onConfirmBeforeDelete = {
                    confirmBeforeDelete = it
                    prefs.edit().putBoolean("confirm_delete", it).apply()
                },
                onHomeShowSummary = {
                    homeShowSummary = it
                    prefs.edit().putBoolean("home_show_summary", it).apply()
                },
                onHomeShowStorage = {
                    homeShowStorage = it
                    prefs.edit().putBoolean("home_show_storage", it).apply()
                },
                onHomeShowCategories = {
                    homeShowCategories = it
                    prefs.edit().putBoolean("home_show_categories", it).apply()
                },
                onHomeShowRecent = {
                    homeShowRecent = it
                    prefs.edit().putBoolean("home_show_recent", it).apply()
                },
                onHomeShowLargest = {
                    homeShowLargest = it
                    prefs.edit().putBoolean("home_show_largest", it).apply()
                },
                onChooseFolder = { folderPicker.launch(null) },
                onRescan = { refreshFileData() },
                onClearRecents = {
                    recentUris.clear()
                    prefs.edit().remove("recents").apply()
                },
                onResetSettings = {
                    showHidden = false
                    gridMode = true
                    sortMode = SortMode.NAME
                    recordRecentFiles = true
                    confirmBeforeDelete = true
                    homeShowSummary = true
                    homeShowStorage = true
                    homeShowCategories = true
                    homeShowRecent = true
                    homeShowLargest = true
                    prefs.edit()
                        .putBoolean("show_hidden", false)
                        .putBoolean("grid_mode", true)
                        .putString("sort_mode", SortMode.NAME.name)
                        .putBoolean("record_recent", true)
                        .putBoolean("confirm_delete", true)
                        .putBoolean("home_show_summary", true)
                        .putBoolean("home_show_storage", true)
                        .putBoolean("home_show_categories", true)
                        .putBoolean("home_show_recent", true)
                        .putBoolean("home_show_largest", true)
                        .apply()
                    Toast.makeText(context, "تنظیمات به حالت پیش‌فرض برگشت", Toast.LENGTH_SHORT).show()
                }
            )
        }
        }
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false; nameInput = ""; createAsFile = false },
            title = { Text(if (createAsFile) "ساخت فایل جدید" else "ساخت پوشه جدید") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !createAsFile,
                            onClick = { createAsFile = false },
                            label = { Text("پوشه") }
                        )
                        FilterChip(
                            selected = createAsFile,
                            onClick = { createAsFile = true },
                            label = { Text("فایل") }
                        )
                    }
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        singleLine = true,
                        label = { Text(if (createAsFile) "نام فایل" else "نام پوشه") },
                        placeholder = { Text(if (createAsFile) "مثلاً notes.txt" else "نام پوشه") }
                    )
                    if (createAsFile) {
                        Text(
                            "اگر پسوند وارد نکنی، فایل با پسوند ‎.txt ساخته می‌شود.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (busy) return@TextButton
                    val rawName = nameInput.trim()
                    val name = if (createAsFile && rawName.isNotEmpty() && rawName.substringAfterLast('.', "").isEmpty()) "$rawName.txt" else rawName
                    val makeFile = createAsFile
                    val validName = name.isNotEmpty() && name != "." && name != ".." &&
                        name.none { it == '/' || it == 92.toChar() || it == 0.toChar() }
                    val destination = currentFolder
                    showCreateDialog = false
                    nameInput = ""
                    createAsFile = false
                    if (!validName || destination == null) {
                        Toast.makeText(context, "نام واردشده معتبر نیست", Toast.LENGTH_SHORT).show()
                    } else {
                        scope.launch {
                            busy = true
                            val result = withContext(Dispatchers.IO) {
                                runCatching {
                                    if (destination.findFile(name) != null) 0
                                    else {
                                        val created = if (makeFile) destination.createFile(mimeFromName(name), name)
                                            else destination.createDirectory(name)
                                        if (created != null) 1 else -1
                                    }
                                }.getOrDefault(-1)
                            }
                            busy = false
                            when (result) {
                                1 -> {
                                    Toast.makeText(context, if (makeFile) "فایل ساخته شد" else "پوشه ساخته شد", Toast.LENGTH_SHORT).show()
                                    refreshFileData()
                                }
                                0 -> Toast.makeText(context, "این نام از قبل وجود دارد", Toast.LENGTH_SHORT).show()
                                else -> Toast.makeText(context, "ایجاد مورد جدید انجام نشد", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                }) { Text("ساخت") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false; nameInput = ""; createAsFile = false }) { Text("انصراف") }
            }
        )
    }
    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("تغییر نام") },
            text = { OutlinedTextField(value = nameInput, onValueChange = { nameInput = it }, singleLine = true, label = { Text("نام جدید") }) },
            confirmButton = {
                TextButton(onClick = {
                    if (busy) return@TextButton
                    val target = selectedFiles.singleOrNull()
                    val name = nameInput.trim()
                    showRenameDialog = false
                    if (target != null && name.isNotEmpty() && name != "." && name != ".." &&
                        !name.contains('/') && !name.contains(92.toChar()) && !name.contains(0.toChar())) {
                        scope.launch {
                            busy = true
                            val ok = withContext(Dispatchers.IO) {
                                runCatching {
                                    val parent = runCatching { target.parentFile }.getOrNull()
                                    when {
                                        cachedName(target) == name -> true
                                        parent != null && parent.findFile(name) != null -> false
                                        else -> target.renameTo(name)
                                    }
                                }.getOrDefault(false)
                            }
                            busy = false
                            Toast.makeText(context, if (ok) "نام فایل تغییر کرد" else "تغییر نام انجام نشد", Toast.LENGTH_SHORT).show()
                            selectedUris.clear()
                            if (ok) refreshFileData()
                        }
                    } else if (name.isNotEmpty()) {
                        Toast.makeText(context, "نام جدید معتبر نیست", Toast.LENGTH_SHORT).show()
                    }
                }) { Text("ذخیره") }
            },
            dismissButton = { TextButton(onClick = { showRenameDialog = false }) { Text("انصراف") } }
        )
    }
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("حذف موارد انتخاب‌شده؟") },
            text = { Text("تعداد " + selectedFiles.size + " مورد برای حذف انتخاب شده است. این کار قابل بازگشت نیست.") },
            confirmButton = { TextButton(onClick = { showDeleteDialog = false; deleteSelected() }) { Text("حذف") } },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("انصراف") } }
        )
    }
    if (showDetailsDialog && detailsTarget != null) {
        val file = detailsTarget!!
        AlertDialog(
            onDismissRequest = { showDetailsDialog = false; detailsTarget = null },
            title = { Text("جزئیات فایل") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    DetailLine("نام", cachedName(file).ifBlank { "بدون نام" })
                    DetailLine("نوع", friendlyFileType(file))
                    DetailLine("حجم", if (cachedIsDirectory(file)) "—" else formatBytes(cachedLength(file)))
                    DetailLine("آخرین تغییر", if (cachedLastModified(file) > 0L) DateFormat.getDateTimeInstance().format(Date(cachedLastModified(file))) else "نامشخص")
                    DetailLine("شناسه", file.uri.lastPathSegment ?: "—")
                }
            },
            confirmButton = { TextButton(onClick = { showDetailsDialog = false; detailsTarget = null }) { Text("بستن") } }
        )
    }
    if (showEditorDialog && editorFile != null) {
        FileEditorDialog(
            fileName = editorFile?.let { cachedName(it) } ?: "ویرایش فایل",
            text = editorText,
            loading = editorLoading,
            saving = editorSaving,
            onTextChange = { if (it.length <= MAX_TEXT_EDITOR_CHARS) editorText = it },
            onDismiss = {
                showEditorDialog = false
                editorFile = null
            },
            onSave = { saveEditedFile() }
        )
    }
    if (showUpdateDialog && updateInfo != null) {
        AppUpdateDialog(
            info = updateInfo!!,
            onDismiss = { showUpdateDialog = false }
        )
    }
    if (transferProgress != null) {
        val progress = transferProgress!!
        AlertDialog(
            onDismissRequest = {},
            title = { Text("در حال انتقال فایل‌ها") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (progress.bytesTotal > 0L) {
                        LinearProgressIndicator(progress = progress.fraction, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        if (progress.bytesTotal > 0L) {
                            formatBytes(progress.bytesCompleted) + " از " + formatBytes(progress.bytesTotal)
                        } else {
                            progress.itemsCompleted.toString() + " از " + progress.itemsTotal + " مورد"
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        if (progress.bytesTotal > 0L) {
                            progress.itemsCompleted.toString() + " از " + progress.itemsTotal + " مورد"
                        } else {
                            "فهرست موارد در حال پردازش است"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (progress.cancelRequested) {
                        Text("در حال توقف امن عملیات…", style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !progress.cancelRequested,
                    onClick = {
                        transferCancellation?.cancel()
                        transferProgress = progress.copy(cancelRequested = true)
                    }
                ) { Text("توقف عملیات") }
            }
        )
    }
}

