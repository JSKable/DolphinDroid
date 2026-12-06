package dev.dolphindroid

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

// ---------------- Models ----------------

sealed interface OpenTarget {
    data class TextFile(val file: File) : OpenTarget
    data class ImageFile(val file: File) : OpenTarget
    data class ZipFile(val file: File) : OpenTarget
}

data class Entry(val file: File, val isDir: Boolean, val size: Long, val modified: Long)

enum class SortMode { NAME, SIZE, DATE }

enum class DialogType { NewFolder, NewFile, Rename, Delete, Move, Copy }

// ---------------- Activity ----------------

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            DolphinDroidTheme { DolphinApp() }
        }
    }
}

// ---------------- App UI ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DolphinApp() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasPermission by remember { mutableStateOf(hasAllFilesAccess(ctx)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { hasPermission = hasAllFilesAccess(ctx) }

    var currentPath by remember { mutableStateOf(Environment.getExternalStorageDirectory()) }
    var history by remember { mutableStateOf(listOf<File>()) }
    var entries by remember { mutableStateOf(listOf<Entry>()) }
    var selection by remember { mutableStateOf(setOf<File>()) }
    var showHidden by remember { mutableStateOf(false) }
    var sortMode by remember { mutableStateOf(SortMode.NAME) }
    var sortAsc by remember { mutableStateOf(true) }
    var showSortMenu by remember { mutableStateOf(false) }
    val drawerState = rememberDrawerState(DrawerValue.Closed)

    var dialog by remember { mutableStateOf<DialogType?>(null) }
    var dialogText by remember { mutableStateOf("") }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var snackUndo by remember { mutableStateOf<UndoOp?>(null) }
    var openTarget by remember { mutableStateOf<OpenTarget?>(null) }

    val undoStack = remember { ArrayDeque<UndoOp>() }

    fun refresh(dir: File) {
        currentPath = dir
        selection = emptySet()
        val files = dir.listFiles()?.filter { showHidden || !it.name.startsWith(".") }
            ?: emptyList()
        entries = files.map { Entry(it, it.isDirectory, it.length(), it.lastModified()) }
            .let { list ->
                val comparator = when (sortMode) {
                    SortMode.NAME -> compareBy<Entry> { it.file.name.lowercase() }
                    SortMode.SIZE -> compareBy { if (it.isDir) -1L else it.size }
                    SortMode.DATE -> compareBy { it.modified }
                }
                val sorted = list.sortedWith(comparator)
                if (sortAsc) sorted else sorted.reversed()
            }
    }

    LaunchedEffect(hasPermission, currentPath, showHidden, sortMode, sortAsc) {
        if (hasPermission) refresh(currentPath)
    }

    fun navigate(dir: File) {
        history = history + currentPath
        refresh(dir)
    }

    fun goBack(): Boolean {
        if (history.isEmpty()) return false
        val prev = history.last()
        history = history.dropLast(1)
        refresh(prev)
        return true
    }

    fun snack(msg: String, undo: UndoOp? = null) {
        if (undo != null) {
            undoStack.addLast(undo)
            if (undoStack.size > 20) undoStack.removeFirst()
            snackUndo = undo
        } else {
            snackUndo = null
        }
        statusMsg = msg
        scope.launch {
            delay(4000)
            if (snackUndo === undo) snackUndo = null
            statusMsg = null
        }
    }

    fun toast(msg: String) = snack(msg, null)

    fun performUndo() {
        val op = snackUndo ?: return
        op.undo()
        snackUndo = null
        statusMsg = null
        refresh(currentPath)
        toast("Undone: ${op.description}")
    }

    fun openWith(file: File) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                ctx, "${ctx.packageName}.fileprovider", file
            )
            val mime = android.webkit.MimeTypeMap.getSingleton()
                .getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"

            val view = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addCategory(Intent.CATEGORY_OPENABLE)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            val send = Intent(Intent.ACTION_SEND).apply {
                setDataAndType(uri, mime)
                putExtra(Intent.EXTRA_STREAM, uri)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            ctx.startActivity(
                Intent.createChooser(view, "Open ${file.name} with\u2026")
                    .putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(send))
            )
        } catch (e: android.content.ActivityNotFoundException) {
            toast("No app found to open this file")
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.surface) {
                Spacer(Modifier.height(20.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                ) {
                    Text("\uD83D\uDC2C", fontSize = 26.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        "DolphinDroid",
                        color = MaterialTheme.colorScheme.primary, fontSize = 21.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(12.dp))
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                Spacer(Modifier.height(8.dp))
                val root = Environment.getExternalStorageDirectory()
                val bookmarks = listOf(
                    Triple("Internal storage", root, Icons.Default.Folder),
                    Triple("Downloads", downloadsDir(root), Icons.Default.Download),
                    Triple("Pictures", File(root, "Pictures"), Icons.Default.Photo),
                    Triple("Movies", File(root, "Movies"), Icons.Default.Movie),
                    Triple("Documents", File(root, "Documents"), Icons.Default.Description)
                )
                bookmarks.forEach { (label, dir, icon) ->
                    NavigationDrawerItem(
                        label = { Text(label) },
                        icon = { Icon(icon, null) },
                        selected = currentPath.absolutePath == dir.absolutePath,
                        shape = RoundedCornerShape(28.dp),
                        onClick = {
                            scope.launch { drawerState.close() }
                            navigate(dir)
                        },
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                NavigationDrawerItem(
                    label = { Text("Show hidden files") },
                    icon = { Icon(Icons.Default.Visibility, null) },
                    selected = showHidden,
                    shape = RoundedCornerShape(28.dp),
                    onClick = { showHidden = !showHidden },
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )
                NavigationDrawerItem(
                    label = { Text("Empty trash") },
                    icon = { Icon(Icons.Default.Delete, null) },
                    selected = false,
                    shape = RoundedCornerShape(28.dp),
                    onClick = {
                        FileOps.delete(FileOps.trashDir(ctx))
                        FileOps.trashDir(ctx).mkdirs()
                        undoStack.clear()
                        scope.launch { drawerState.close() }
                        toast("Trash emptied")
                    },
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp)
                )
                Spacer(Modifier.height(12.dp))
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                Column {
                    TopAppBar(
                        title = { BreadcrumbBar(currentPath) { navigate(it) } },
                        navigationIcon = {
                            Row {
                                IconButton(onClick = {
                                    scope.launch { drawerState.open() }
                                }) {
                                    Icon(Icons.Default.Menu, "Menu",
                                        tint = MaterialTheme.colorScheme.onSurface)
                                }
                                IconButton(
                                    enabled = history.isNotEmpty(),
                                    onClick = { goBack() }
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack, "Back",
                                        tint = if (history.isEmpty())
                                            MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(
                                    enabled = currentPath.parentFile != null,
                                    onClick = { currentPath.parentFile?.let { navigate(it) } }
                                ) {
                                    Icon(Icons.Default.ArrowUpward, "Up",
                                        tint = MaterialTheme.colorScheme.onSurface)
                                }
                            }
                        },
                        actions = {
                            IconButton(onClick = { showSortMenu = true }) {
                                Icon(Icons.Default.Sort, "Sort", tint = MaterialTheme.colorScheme.onSurface)
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DropdownMenuItem(text = { Text("Name") }, onClick = {
                                    sortMode = SortMode.NAME; showSortMenu = false
                                })
                                DropdownMenuItem(text = { Text("Size") }, onClick = {
                                    sortMode = SortMode.SIZE; showSortMenu = false
                                })
                                DropdownMenuItem(text = { Text("Date") }, onClick = {
                                    sortMode = SortMode.DATE; showSortMenu = false
                                })
                                DropdownMenuItem(
                                    text = {
                                        Text(if (sortAsc) "\u2193 Ascending"
                                        else "\u2191 Descending")
                                    },
                                    onClick = { sortAsc = !sortAsc; showSortMenu = false }
                                )
                            }
                            IconButton(onClick = {
                                dialog = DialogType.NewFile
                                dialogText = uniqueName(currentPath, "newfile.txt")
                            }) {
                                Icon(Icons.Default.NoteAdd, "New file",
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = {
                                dialog = DialogType.NewFolder
                                dialogText = uniqueName(currentPath, "New Folder")
                            }) {
                                Icon(Icons.Default.CreateNewFolder, "New folder",
                                    tint = MaterialTheme.colorScheme.primary)
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    )
                }
            },
            bottomBar = {
                if (selection.isNotEmpty()) {
                    SelectionBar(
                        count = selection.size,
                        onCopy = { dialog = DialogType.Copy },
                        onMove = { dialog = DialogType.Move },
                        onDelete = { dialog = DialogType.Delete },
                        onRename = {
                            dialogText = selection.firstOrNull()?.name ?: ""
                            dialog = DialogType.Rename
                        },
                        onCompress = {
                            val first = selection.firstOrNull() ?: return@SelectionBar
                            val zipName = first.nameWithoutExtension + ".zip"
                            scope.launch(Dispatchers.IO) {
                                try {
                                    FileOps.zipFiles(
                                        selection.toList(), File(currentPath, zipName)
                                    )
                                    scope.launch {
                                        toast("Created $zipName")
                                        selection = emptySet()
                                    }
                                } catch (e: Exception) {
                                    scope.launch { toast("Compression failed") }
                                }
                            }
                        },
                        onExtract = {
                            val zips = selection.filter { FileOps.isZip(it) }
                            scope.launch(Dispatchers.IO) {
                                var total = 0
                                zips.forEach { total += FileOps.unzip(it, currentPath) }
                                scope.launch {
                                    toast("Extracted $total files")
                                    selection = emptySet()
                                }
                            }
                        },
                        onOpenWith = {
                            if (selection.size == 1) openWith(selection.first())
                        },
                        onClear = { selection = emptySet() }
                    )
                } else {
                    val folderCount = entries.count { it.isDir }
                    val totalSize = FileOps.humanSize(
                        entries.filter { !it.isDir }.sumOf { it.size }
                    )
                    StatusBar(
                        left = "$folderCount folders, ${entries.size - folderCount} files",
                        right = totalSize
                    )
                }
            }
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                if (!hasPermission) {
                    PermissionGate {
                        permissionLauncher.launch(
                            Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${ctx.packageName}")
                            )
                        )
                    }
                } else if (entries.isEmpty()) {
                    Column(
                        Modifier.fillMaxSize(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Default.FolderOpen, null,
                            modifier = Modifier.size(72.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                .copy(alpha = 0.35f)
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "Empty folder",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp
                        )
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(entries, key = { it.file.absolutePath }) { entry ->
                            FileRow(
                                entry = entry,
                                selected = selection.contains(entry.file),
                                onClick = {
                                    when {
                                        entry.isDir -> navigate(entry.file)
                                        FileOps.isText(entry.file) ->
                                            openTarget = OpenTarget.TextFile(entry.file)
                                        FileOps.isImage(entry.file) ->
                                            openTarget = OpenTarget.ImageFile(entry.file)
                                        FileOps.isZip(entry.file) ->
                                            openTarget = OpenTarget.ZipFile(entry.file)
                                        else -> openWith(entry.file)
                                    }
                                },
                                onLongClick = { selection = selection + entry.file }
                            )
                        }
                    }
                }

                statusMsg?.let {
                    Snackbar(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(it, color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f))
                            if (snackUndo != null) {
                                TextButton(onClick = { performUndo() }) {
                                    Icon(
                                        Icons.Default.Undo, null, tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Undo", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ---------- Dialogs ----------
    when (dialog) {
        DialogType.NewFolder -> TextInputDialog(
            title = "New Folder", initial = dialogText,
            onDismiss = { dialog = null },
            onConfirm = {
                File(currentPath, it).mkdirs()
                refresh(currentPath)
                dialog = null
            }
        )
        DialogType.NewFile -> TextInputDialog(
            title = "New File", initial = dialogText,
            onDismiss = { dialog = null },
            onConfirm = {
                val f = File(currentPath, it)
                when {
                    f.exists() -> toast("'$it' already exists")
                    f.createNewFile() -> {
                        refresh(currentPath)
                        toast("Created '$it'")
                    }
                    else -> toast("Could not create '$it'")
                }
                dialog = null
            }
        )
        DialogType.Rename -> TextInputDialog(
            title = "Rename", initial = dialogText,
            onDismiss = { dialog = null },
            onConfirm = {
                selection.firstOrNull()?.let { src ->
                    val dst = File(src.parentFile, it)
                    if (src.renameTo(dst)) {
                        refresh(currentPath)
                        snack("Renamed", UndoOp.RenameOp(src, dst,
                            "renamed to '${dst.name}'"))
                    } else toast("Rename failed")
                }
                dialog = null
            }
        )
        DialogType.Delete -> ConfirmDialog(
            title = "Delete",
            message = "Delete ${selection.size} item(s)? You can undo right after.",
            onDismiss = { dialog = null },
            onConfirm = {
                val trash = FileOps.trashDir(ctx)
                val pairs = selection.map { it to FileOps.toTrash(it, trash) }
                val op = UndoOp.DeleteOp(pairs, "deleted ${pairs.size} item(s)")
                undoStack.addLast(op)
                refresh(currentPath)
                dialog = null
                snack("Moved ${pairs.size} item(s) to trash", op)
            }
        )
        DialogType.Move -> TargetFolderPicker(
            title = "Move ${selection.size} item(s) to\u2026",
            startDir = currentPath,
            onDismiss = { dialog = null },
            onPick = { dst ->
                val moved = selection.toList()
                val from = currentPath
                moved.forEach { FileOps.move(it, dst) }
                refresh(currentPath)
                dialog = null
                snack("Moved ${moved.size} item(s)",
                    UndoOp.MoveOp(moved, from, "moved ${moved.size} item(s)"))
            }
        )
        DialogType.Copy -> TargetFolderPicker(
            title = "Copy ${selection.size} item(s) to\u2026",
            startDir = currentPath,
            onDismiss = { dialog = null },
            onPick = { dst ->
                val created = selection.flatMap { FileOps.copy(it, dst) }
                refresh(currentPath)
                dialog = null
                snack("Copied", UndoOp.CopyOp(created,
                    "copied ${created.size} file(s)"))
            }
        )
        null -> {}
    }

    // ---------- Viewers ----------
    openTarget?.let { target ->
        when (target) {
            is OpenTarget.TextFile -> TextEditorScreen(
                file = target.file,
                onClose = { openTarget = null },
                onToast = { toast(it) }
            )
            is OpenTarget.ImageFile -> ImageViewerScreen(
                file = target.file,
                onClose = { openTarget = null },
                onToast = { toast(it) }
            )
            is OpenTarget.ZipFile -> ZipPreviewDialog(
                file = target.file,
                onDismiss = { openTarget = null },
                onToast = { toast(it) }
            )
        }
    }
}

// ---------------- Components ----------------

@Composable
fun PermissionGate(onGrant: () -> Unit) {
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 32.dp)
        ) {
            Text("\uD83D\uDC2C", fontSize = 56.sp)
            Spacer(Modifier.height(16.dp))
            Text(
                "DolphinDroid needs file access",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Grant “All files access” in settings to browse and manage your storage.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onGrant,
                shape = RoundedCornerShape(24.dp),
                contentPadding = PaddingValues(horizontal = 28.dp, vertical = 4.dp)
            ) {
                Text("Grant access")
            }
        }
    }
}

@Composable
fun BreadcrumbBar(path: File, onClick: (File) -> Unit) {
    val segments = remember(path) { buildSegments(path) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        segments.forEachIndexed { i, seg ->
            if (i > 0) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForwardIos, null,
                    modifier = Modifier
                        .padding(horizontal = 2.dp)
                        .size(9.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                )
            }
            val isLast = i == segments.lastIndex
            Text(
                text = seg.name,
                color = if (isLast) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.primary,
                fontSize = 14.sp,
                fontWeight = if (isLast) FontWeight.Medium else FontWeight.Normal,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (!isLast) Modifier.clickable { onClick(seg.file) } else Modifier)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

data class Seg(val name: String, val file: File)

fun buildSegments(path: File): List<Seg> {
    val parts = path.absolutePath.split("/").filter { it.isNotEmpty() }
    val segs = mutableListOf(Seg("/", File("/")))
    var acc = ""
    parts.forEach {
        acc += "/$it"
        segs.add(Seg(it, File(acc)))
    }
    return segs
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileRow(entry: Entry, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val dateStr = remember(entry.modified) {
        SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
            .format(Date(entry.modified))
    }
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        if (selected) scheme.secondaryContainer.copy(alpha = 0.55f)
        else Color.Transparent,
        label = "rowBackground"
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileThumb(entry)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                entry.file.name, color = scheme.onSurface, fontSize = 15.sp,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                if (entry.isDir) "Folder"
                else "${FileOps.humanSize(entry.size)}  \u2022  $dateStr",
                color = scheme.onSurfaceVariant, fontSize = 12.sp
            )
        }
        if (selected) {
            Icon(
                Icons.Default.CheckCircle, null, tint = scheme.primary,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .size(22.dp)
            )
        } else if (entry.isDir) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowForwardIos, null,
                tint = scheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(12.dp)
            )
        }
    }
}

@Composable
fun FileThumb(entry: Entry) {
    var bmp by remember(entry.file) { mutableStateOf<Bitmap?>(null) }
    val ctx = LocalContext.current
    LaunchedEffect(entry.file) {
        bmp = if (!entry.isDir && FileOps.isImage(entry.file)) {
            withContext(Dispatchers.IO) { loadThumb(ctx, entry.file) }
        } else null
    }
    val kind = fileKind(entry)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(kind.color.copy(alpha = 0.16f))
    ) {
        val b = bmp
        if (b != null) {
            Image(
                bitmap = b.asImageBitmap(), contentDescription = null,
                modifier = Modifier.size(42.dp).clip(CircleShape),
                contentScale = ContentScale.Crop
            )
        } else {
            Icon(kind.icon, null, tint = kind.color, modifier = Modifier.size(22.dp))
        }
    }
}

fun loadThumb(ctx: Context, file: File): Bitmap? = try {
    if (Build.VERSION.SDK_INT >= 29) {
        val uri = androidx.core.content.FileProvider.getUriForFile(
            ctx, "${ctx.packageName}.fileprovider", file
        )
        ctx.contentResolver.loadThumbnail(uri, android.util.Size(192, 192), null)
    } else {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 384) sample *= 2
        BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample }
        )
    }
} catch (e: Throwable) {
    null
}

data class FileKind(val icon: ImageVector, val color: Color)

@Composable
fun fileKind(e: Entry): FileKind {
    val scheme = MaterialTheme.colorScheme
    val ext = e.file.extension.lowercase()
    return when {
        e.isDir -> FileKind(Icons.Default.Folder, scheme.primary)
        ext == "apk" -> FileKind(Icons.Default.Android, Color(0xFF81C784))
        FileOps.isImage(e.file) -> FileKind(Icons.Default.Photo, Color(0xFF81C784))
        ext in setOf("mp4", "mkv", "avi", "mov", "webm") ->
            FileKind(Icons.Default.Movie, Color(0xFFBA68C8))
        ext in setOf("mp3", "flac", "ogg", "m4a", "wav") ->
            FileKind(Icons.Default.MusicNote, Color(0xFF4DD0E1))
        ext == "zip" || ext in setOf("tar", "gz", "7z", "rar") ->
            FileKind(Icons.Default.FolderZip, Color(0xFFFFB74D))
        ext == "pdf" -> FileKind(Icons.Default.PictureAsPdf, Color(0xFFE57373))
        FileOps.isText(e.file) -> FileKind(Icons.Default.Description, scheme.onSurfaceVariant)
        else -> FileKind(Icons.Default.InsertDriveFile, scheme.onSurfaceVariant)
    }
}

@Composable
fun SelectionBar(
    count: Int,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onCompress: () -> Unit,
    onExtract: () -> Unit,
    onOpenWith: () -> Unit,
    onClear: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
        shape = RoundedCornerShape(28.dp),
        modifier = Modifier
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 12.dp)
            .padding(top = 4.dp, bottom = 10.dp)
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "$count selected",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .background(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                        RoundedCornerShape(16.dp)
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            )
            Spacer(Modifier.width(10.dp))
            IconAction(Icons.Default.ContentCopy, "Copy", onCopy)
            IconAction(Icons.Default.DriveFileMove, "Move", onMove)
            IconAction(Icons.Default.Edit, "Rename", onRename)
            IconAction(Icons.Default.Delete, "Delete", onDelete, MaterialTheme.colorScheme.error)
            IconAction(Icons.Default.FolderZip, "Compress", onCompress)
            IconAction(Icons.Default.Unarchive, "Extract", onExtract)
            IconAction(Icons.Default.OpenInNew, "Open with", onOpenWith)
            IconAction(Icons.Default.Close, "Clear selection", onClear)
        }
    }
}

@Composable
fun IconAction(
    icon: ImageVector, label: String, onClick: () -> Unit,
    tint: Color = MaterialTheme.colorScheme.onSurface
) {
    IconButton(onClick = onClick) {
        Icon(icon, label, tint = tint, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun StatusBar(left: String, right: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 22.dp, vertical = 10.dp)
    ) {
        Text(
            left, color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
        Spacer(Modifier.weight(1f))
        Text(
            right, color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp
        )
    }
}

@Composable
fun TextInputDialog(
    title: String, initial: String,
    onDismiss: () -> Unit, onConfirm: (String) -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(title, color = MaterialTheme.colorScheme.onSurface) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text.trim()) }) {
                Text("OK", color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
fun ConfirmDialog(
    title: String, message: String,
    onDismiss: () -> Unit, onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(title, color = MaterialTheme.colorScheme.onSurface) },
        text = { Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("Confirm", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

@Composable
fun TargetFolderPicker(
    title: String, startDir: File,
    onDismiss: () -> Unit, onPick: (File) -> Unit
) {
    var dir by remember { mutableStateOf(startDir) }
    val subs = remember(dir) {
        dir.listFiles()?.filter { it.isDirectory }
            ?.sortedBy { it.name.lowercase() } ?: emptyList()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp) },
        text = {
            Column(
                Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    dir.absolutePath, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                if (dir.parentFile != null) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { dir = dir.parentFile!! }
                            .padding(vertical = 8.dp)
                    ) {
                        Text("\u2B06  ..", color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                subs.forEach { sub ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { dir = sub }
                            .padding(vertical = 8.dp)
                    ) {
                        Text("\uD83D\uDCC1  ${sub.name}", color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(dir) }) {
                Text("Select this folder", color = MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}

fun hasAllFilesAccess(ctx: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= 30)
        Environment.isExternalStorageManager()
    else true
}

// The real downloads folder is usually "Download" (singular); prefer whichever
// candidate actually exists and has content.
fun downloadsDir(root: File): File {
    val candidates = listOf(File(root, "Download"), File(root, "Downloads"))
    return candidates.firstOrNull { it.isDirectory && it.listFiles()?.isNotEmpty() == true }
        ?: candidates.firstOrNull { it.isDirectory }
        ?: candidates.first()
}

// "newfile.txt" -> "newfile (2).txt" if taken
fun uniqueName(dir: File, name: String): String {
    if (!File(dir, name).exists()) return name
    val base = name.substringBeforeLast('.')
    val ext = name.substringAfterLast('.', "")
    var i = 2
    while (File(dir, "$base ($i)$ext").exists()) i++
    return "$base ($i)$ext"
}
