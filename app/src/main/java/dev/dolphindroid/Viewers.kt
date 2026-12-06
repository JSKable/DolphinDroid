package dev.dolphindroid

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val MAX_EDITOR_BYTES = 1L * 1024 * 1024 // 1 MB

// ---------------- Text Editor ----------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextEditorScreen(file: File, onClose: () -> Unit, onToast: (String) -> Unit) {
    var text by remember { mutableStateOf<String?>(null) }
    var isDirty by remember { mutableStateOf(false) }
    var showExitConfirm by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(file) {
        text = withContext(Dispatchers.IO) {
            try {
                if (file.length() > MAX_EDITOR_BYTES) null else file.readText()
            } catch (e: Exception) {
                null
            }
        }
        if (text == null) onToast("Cannot open: file too large or unreadable")
    }

    BackHandler(onBack = { if (isDirty) showExitConfirm = true else onClose() })

    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        topBar = {
            TopAppBar(
                title = { Text(file.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp) },
                navigationIcon = {
                    IconButton(onClick = {
                        if (isDirty) showExitConfirm = true else onClose()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back",
                            tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                actions = {
                    IconButton(enabled = isDirty, onClick = {
                        val content = text ?: return@IconButton
                        scope.launch(Dispatchers.IO) {
                            file.writeText(content)
                            scope.launch {
                                isDirty = false
                                onToast("Saved ${file.name}")
                            }
                        }
                    }) {
                        Icon(Icons.Default.Save, "Save",
                            tint = if (isDirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = {
                        text = text?.plus("\n")
                        isDirty = true
                    }) {
                        Icon(Icons.Default.Add, "New line", tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { padding ->
        val content = text
        if (content == null) {
            Box(Modifier.padding(padding).fillMaxSize(), Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        } else {
            DisableSelection {
                OutlinedTextField(
                    value = content,
                    onValueChange = {
                        text = it
                        isDirty = true
                    },
                    modifier = Modifier
                        .padding(padding)
                        .fillMaxSize()
                        .padding(8.dp)
                        .verticalScroll(rememberScrollState()),
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        cursorColor = MaterialTheme.colorScheme.primary
                    )
                )
            }
        }
    }

    if (showExitConfirm) {
        ConfirmDialog(
            title = "Unsaved changes",
            message = "Discard changes to ${file.name}?",
            onDismiss = { showExitConfirm = false },
            onConfirm = { onClose() }
        )
    }
}

// ---------------- Image Viewer ----------------

@Composable
fun ImageViewerScreen(file: File, onClose: () -> Unit, onToast: (String) -> Unit) {
    var bitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }

    LaunchedEffect(file) {
        bitmap = withContext(Dispatchers.IO) {
            try {
                val bounds = android.graphics.BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                while (bounds.outWidth / sample > 4096 ||
                    bounds.outHeight / sample > 4096) sample *= 2
                android.graphics.BitmapFactory.decodeFile(
                    file.absolutePath,
                    android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = sample
                    }
                )
            } catch (e: Exception) {
                null
            }
        }
        if (bitmap == null) onToast("Cannot decode image")
    }

    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = file.name,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y
                    )
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 10f)
                            offset = if (newScale == 1f)
                                androidx.compose.ui.geometry.Offset.Zero
                            else offset + pan
                            scale = newScale
                        }
                    }
            )
        } else {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.primary
            )
        }

        Surface(
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close",
                        tint = MaterialTheme.colorScheme.onSurface)
                }
                Text(
                    file.name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "${bmp?.width ?: "?"}\u00d7${bmp?.height ?: "?"}  \u2022  " +
                        FileOps.humanSize(file.length()),
                    color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                    modifier = Modifier.padding(end = 12.dp)
                )
            }
        }
    }
}

// ---------------- Zip preview / extract ----------------

@Composable
fun ZipPreviewDialog(
    file: File,
    onDismiss: () -> Unit,
    onToast: (String) -> Unit
) {
    var entries by remember { mutableStateOf<List<Pair<String, Long>>?>(null) }
    var extracting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(file) {
        entries = withContext(Dispatchers.IO) {
            try {
                FileOps.listZip(file)
            } catch (e: Exception) {
                emptyList()
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!extracting) onDismiss() },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("\uD83D\uDCDC ${file.name}", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp) },
        text = {
            Column(Modifier.heightIn(max = 360.dp)) {
                val list = entries
                when {
                    list == null -> CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    list.isEmpty() -> Text(
                        "Empty or corrupt archive", color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    else -> {
                        Text(
                            "${list.size} files  \u2022  " +
                                FileOps.humanSize(list.sumOf { it.second }),
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyColumn(Modifier.heightIn(max = 280.dp)) {
                            items(list.take(100)) { (name, _) ->
                                Text(
                                    text = when {
                                        name.contains("/") -> "\uD83D\uDCC2 $name/"
                                        FileOps.isImage(File(name)) -> "\uD83D\uDDBC\uFE0F $name"
                                        FileOps.isText(File(name)) -> "\uD83D\uDCC4 $name"
                                        else -> "\uD83D\uDCC3 $name"
                                    },
                                    color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                )
                            }
                            if (list.size > 100) {
                                item {
                                    Text(
                                        "\u2026 and ${list.size - 100} more",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = entries != null && entries!!.isNotEmpty() && !extracting,
                onClick = {
                    extracting = true
                    scope.launch(Dispatchers.IO) {
                        val n = FileOps.unzip(file, file.parentFile!!)
                        scope.launch {
                            extracting = false
                            onToast("Extracted $n files")
                            onDismiss()
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
            ) {
                if (extracting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        color = Color.Black, strokeWidth = 2.dp
                    )
                } else {
                    Text("Extract here", color = Color.Black)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !extracting, onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
