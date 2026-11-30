package io.github.rustys90.motionforge.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.net.Uri
import android.provider.MediaStore
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rustys90.motionforge.export.GifExporter
import io.github.rustys90.motionforge.export.Mp4Exporter
import io.github.rustys90.motionforge.model.AnimProperty
import io.github.rustys90.motionforge.model.Easing
import io.github.rustys90.motionforge.model.ShapeKind
import io.github.rustys90.motionforge.state.EditorState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class ExportFormat { MP4, GIF }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(
    editor: EditorState,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showNew by remember { mutableStateOf(false) }
    var showCompSettings by remember { mutableStateOf(false) }
    var showSave by remember { mutableStateOf(false) }
    var showOpen by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    var easingTarget by remember { mutableStateOf<Pair<AnimProperty, Long>?>(null) }
    var compactPanel by remember { mutableStateOf(false) } // false = layers, true = properties

    // Export state.
    var exportFormat by remember { mutableStateOf<ExportFormat?>(null) }
    var exportBusy by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportResult by remember { mutableStateOf<String?>(null) }
    var exportShareUri by remember { mutableStateOf<Uri?>(null) }
    var exportFps by remember { mutableStateOf(30f) }
    var exportSize by remember { mutableStateOf(1280f) }
    // Shared cancel flag for the in-flight export; the dialog's Cancel sets it.
    val exportCancel = remember { java.util.concurrent.atomic.AtomicBoolean(false) }

    fun startExport(format: ExportFormat) {
        exportShareUri = null
        if (editor.project.layers.isEmpty()) {
            return
        }
        val cancel = exportCancel.apply { set(false) }
        scope.launch(Dispatchers.IO) {
            val project = editor.project.deepCopy()
            val dir = File(context.externalCacheDir ?: context.cacheDir, "exports").apply { mkdirs() }
            val ts = java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US)
                .format(java.util.Date())
            val ext = if (format == ExportFormat.MP4) "mp4" else "gif"
            val file = File(dir, "nexcut_$ts.$ext")
            val ok = if (format == ExportFormat.MP4) {
                Mp4Exporter.export(
                    project.comp, project.layers, editor.media, file,
                    fps = exportFps.toInt(),
                    maxWidth = exportSize.toInt(),
                    onProgress = { frac, _ ->
                        scope.launch(Dispatchers.Main) { exportProgress = frac }
                    },
                    isCancelled = { cancel.get() }
                )
            } else {
                GifExporter.export(
                    project.comp, project.layers, editor.media, file,
                    fps = exportFps.toInt().coerceIn(1, 30),
                    maxWidth = exportSize.toInt().coerceAtMost(720),
                    onProgress = { frac ->
                        scope.launch(Dispatchers.Main) { exportProgress = frac }
                    },
                    isCancelled = { cancel.get() }
                )
            }
            if (cancel.get()) file.delete() // don't keep a partial render around
            val shareUri = if (!cancel.get() && ok && file.exists() && format == ExportFormat.MP4) {
                runCatching {
                    createNexCutShareUri(context, file.name) { sharedFile ->
                        file.copyTo(sharedFile, overwrite = true)
                    }
                }.getOrNull()
            } else null
            val resultMsg = if (cancel.get()) {
                "Экспорт отменён."
            } else if (ok && file.exists()) {
                copyToDownloads(context, file)
            } else {
                "Не удалось выполнить экспорт. Попробуйте сократить композицию или уменьшить размер."
            }
            withContext(Dispatchers.Main) {
                exportShareUri = shareUri
                exportResult = resultMsg
                exportBusy = false
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("NexCut Graphics", fontSize = 16.sp, color = Color.White) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF14121A)),
            navigationIcon = {
                IconButton(onClick = onClose) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Назад в NexCut", tint = Color(0xFF9E93C9))
                }
            },
            actions = {
                IconButton(onClick = { editor.undo() }) {
                    Icon(AppIcons.Undo, "Отменить", tint = Color(0xFF9E93C9))
                }
                IconButton(onClick = { editor.redo() }) {
                    Icon(AppIcons.Redo, "Повторить", tint = Color(0xFF9E93C9))
                }
                IconButton(onClick = { showNew = true }) {
                    Icon(Icons.Filled.Add, "Новая композиция", tint = Color(0xFF9E93C9))
                }
                IconButton(onClick = { showOpen = true }) {
                    Icon(AppIcons.FolderOpen, "Открыть проект", tint = Color(0xFF9E93C9))
                }
                IconButton(onClick = { showSave = true }) {
                    Icon(AppIcons.Save, "Сохранить проект", tint = Color(0xFF9E93C9))
                }
                IconButton(onClick = { showCompSettings = true }) {
                    Icon(Icons.Filled.Settings, "Параметры композиции", tint = Color(0xFF9E93C9))
                }
                Box {
                    TextButton(onClick = { exportMenu = true }) {
                        Text("ЭКСПОРТ", color = Accent, fontSize = 13.sp)
                    }
                    DropdownMenu(expanded = exportMenu, onDismissRequest = { exportMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Экспорт MP4") },
                            onClick = {
                                exportMenu = false
                                exportFormat = ExportFormat.MP4
                                exportFps = 30f
                                exportSize = 1280f
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Экспорт GIF") },
                            onClick = {
                                exportMenu = false
                                exportFormat = ExportFormat.GIF
                                exportFps = 12f
                                exportSize = 480f
                            }
                        )
                    }
                }
            }
        )

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 6.dp)
        ) {
            if (maxWidth < 680.dp) {
                // Phone layout: keep the preview and timeline full-width.
                // Layers and properties become switchable bottom panels instead of
                // three squeezed columns that wrap every word into a narrow strip.
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(
                            onClick = { compactPanel = false },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (!compactPanel) "● СЛОИ" else "СЛОИ",
                                color = if (!compactPanel) Accent else Color(0xFF9E93C9)
                            )
                        }
                        TextButton(
                            onClick = { compactPanel = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                if (compactPanel) "● СВОЙСТВА" else "СВОЙСТВА",
                                color = if (compactPanel) Accent else Color(0xFF9E93C9)
                            )
                        }
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                TextButton(onClick = { addMenu = true }) {
                                    Icon(Icons.Filled.Add, null, tint = Accent)
                                    Text("ДОБАВИТЬ СЛОЙ", color = Accent, fontSize = 12.sp)
                                }
                                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                                    DropdownMenuItem(text = { Text("Заливка") }, onClick = { addMenu = false; editor.addSolid() })
                                    DropdownMenuItem(text = { Text("Текст") }, onClick = { addMenu = false; editor.addText() })
                                    DropdownMenuItem(text = { Text("Прямоугольник") }, onClick = { addMenu = false; editor.addShape(ShapeKind.RECTANGLE) })
                                    DropdownMenuItem(text = { Text("Эллипс") }, onClick = { addMenu = false; editor.addShape(ShapeKind.ELLIPSE) })
                                    DropdownMenuItem(text = { Text("Векторный контур") }, onClick = { addMenu = false; editor.addShape(ShapeKind.PATH) })
                                    DropdownMenuItem(text = { Text("Изображение") }, onClick = { addMenu = false; onPickImage() })
                                    DropdownMenuItem(text = { Text("Видеоклип") }, onClick = { addMenu = false; onPickVideo() })
                                }
                            }
                            Text(
                                editor.project.comp.name,
                                fontSize = 11.sp,
                                color = Color(0xFF9E93C9),
                                modifier = Modifier.padding(start = 6.dp)
                            )
                        }
                        PreviewArea(editor)
                        Spacer(Modifier.height(6.dp))
                        Text("ТАЙМЛАЙН — КЛЮЧЕВЫЕ КАДРЫ", fontSize = 11.sp, color = Color(0xFF9E93C9))
                        Timeline(editor, onRequestEasingEdit = { prop, timeMs ->
                            easingTarget = prop to timeMs
                        })
                        Spacer(Modifier.height(12.dp))
                    }
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 190.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = 4.dp)
                    ) {
                        if (compactPanel) PropertyPanel(editor) else LayerPanel(editor)
                    }
                }
            } else {
                // Wide layout: retain the three-pane workstation.
                Row(Modifier.fillMaxSize()) {
                    Column(
                        Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        LayerPanel(editor)
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(
                        Modifier
                            .weight(2.05f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                TextButton(onClick = { addMenu = true }) {
                                    Icon(Icons.Filled.Add, null, tint = Accent)
                                    Text("+ ДОБАВИТЬ СЛОЙ", color = Accent, fontSize = 12.sp)
                                }
                                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                                    DropdownMenuItem(text = { Text("Заливка") }, onClick = { addMenu = false; editor.addSolid() })
                                    DropdownMenuItem(text = { Text("Текст") }, onClick = { addMenu = false; editor.addText() })
                                    DropdownMenuItem(text = { Text("Прямоугольник") }, onClick = { addMenu = false; editor.addShape(ShapeKind.RECTANGLE) })
                                    DropdownMenuItem(text = { Text("Эллипс") }, onClick = { addMenu = false; editor.addShape(ShapeKind.ELLIPSE) })
                                    DropdownMenuItem(text = { Text("Векторный контур") }, onClick = { addMenu = false; editor.addShape(ShapeKind.PATH) })
                                    DropdownMenuItem(text = { Text("Изображение") }, onClick = { addMenu = false; onPickImage() })
                                    DropdownMenuItem(text = { Text("Видеоклип") }, onClick = { addMenu = false; onPickVideo() })
                                }
                            }
                            Text(editor.project.comp.name, fontSize = 11.sp, color = Color(0xFF9E93C9), modifier = Modifier.padding(start = 6.dp))
                        }
                        PreviewArea(editor)
                        Spacer(Modifier.height(6.dp))
                        Text("ТАЙМЛАЙН — КЛЮЧЕВЫЕ КАДРЫ", fontSize = 11.sp, color = Color(0xFF9E93C9))
                        Timeline(editor, onRequestEasingEdit = { prop, timeMs -> easingTarget = prop to timeMs })
                        Spacer(Modifier.height(24.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                    ) {
                        PropertyPanel(editor)
                    }
                }
            }
        }
    }

    // ---------------- dialogs ----------------

    if (showNew) {
        CompSettingsDialog(
            editor, editor.project.comp, "Новая композиция",
            onDismiss = { showNew = false },
            onApply = { comp ->
                editor.newProject(comp)
                showNew = false
            }
        )
    }
    if (showCompSettings) {
        CompSettingsDialog(
            editor, editor.project.comp, "Параметры композиции",
            onDismiss = { showCompSettings = false },
            onApply = { comp ->
                editor.updateComp { c ->
                    c.name = comp.name
                    c.width = comp.width
                    c.height = comp.height
                    c.fps = comp.fps
                    c.durationMs = comp.durationMs
                    c.backgroundColor = comp.backgroundColor
                }
                showCompSettings = false
            }
        )
    }
    if (showSave) SaveDialog(editor, onDismiss = { showSave = false })
    if (showOpen) OpenDialog(editor, onDismiss = { showOpen = false })

    easingTarget?.let { (prop, timeMs) ->
        val layer = editor.selectedLayer
        EasingDialog(
            current = layer?.keyframeAt(prop, timeMs)?.easing ?: Easing.EASE,
            layerLabel = "${layer?.name ?: ""} — ${prop.label} @ ${EditorState.formatTime(timeMs)}",
            onDismiss = { easingTarget = null },
            onApply = { easing ->
                if (layer != null) editor.setKeyframeEasing(prop, timeMs, easing)
                easingTarget = null
            }
        )
    }

    exportFormat?.let { format ->
        if (exportBusy) {
            ExportDialog(
                progress = exportProgress,
                formatName = if (format == ExportFormat.MP4) "MP4" else "GIF",
                outputInfo = null,
                busy = true,
                onCancel = { exportCancel.set(true) },
                onDismiss = {}
            )
        } else if (exportResult == null) {
            ExportConfigDialog(
                format = format,
                fps = exportFps,
                size = exportSize,
                onFpsChange = { exportFps = it },
                onSizeChange = { exportSize = it },
                onDismiss = { exportFormat = null },
                onStart = {
                    exportProgress = 0f
                    exportBusy = true
                    startExport(format)
                }
            )
        } else {
            ExportDialog(
                progress = 1f,
                formatName = if (format == ExportFormat.MP4) "MP4" else "GIF",
                outputInfo = exportResult,
                busy = false,
                onCancel = {},
                onDismiss = {
                    exportFormat = null
                    exportResult = null
                    exportShareUri = null
                },
                onSendToVideo = if (format == ExportFormat.MP4) exportShareUri?.let { uri ->
                    { handoffToNexCut(context, uri, "video/mp4") }
                } else null,
            )
        }
    }
}

@Composable
private fun ExportConfigDialog(
    format: ExportFormat,
    fps: Float,
    size: Float,
    onFpsChange: (Float) -> Unit,
    onSizeChange: (Float) -> Unit,
    onDismiss: () -> Unit,
    onStart: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Экспорт ${if (format == ExportFormat.MP4) "MP4" else "GIF"}") },
        text = {
            Column {
                Text("Частота кадров: ${fps.toInt()} кадр/с", fontSize = 12.sp)
                androidx.compose.material3.Slider(
                    value = fps,
                    onValueChange = onFpsChange,
                    valueRange = if (format == ExportFormat.MP4) 15f..60f else 1f..30f
                )
                Text("Ширина: ${size.toInt()} пикс. (пропорции сохранены)", fontSize = 12.sp)
                androidx.compose.material3.Slider(
                    value = size,
                    onValueChange = onSizeChange,
                    valueRange = if (format == ExportFormat.MP4) 640f..1920f else 240f..720f
                )
                if (format == ExportFormat.MP4) {
                    Text(
                        "Видеослои экспортируются без звука. Экспорт аудио пока недоступен.",
                        fontSize = 11.sp, color = Color(0xFF9E93C9)
                    )
                } else {
                    Text(
                        "GIF ограничен 240 кадрами и шириной 720 пикселей.",
                        fontSize = 11.sp, color = Color(0xFF9E93C9)
                    )
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = onStart) { Text("Экспорт") }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

/** Copy the exported file into the public Downloads collection; returns a status message. */
private fun copyToDownloads(context: Context, file: File): String {
    return try {
        val mime = if (file.extension == "mp4") "video/mp4" else "image/gif"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/NexCut")
        }
        val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            "Экспорт выполнен, но файл не удалось добавить в Загрузки: ${file.absolutePath}"
        } else {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
            "Готово — сохранено в Загрузки/NexCut/${file.name}"
        }
    } catch (e: Exception) {
        "Экспорт выполнен, но не удалось скопировать файл в Загрузки: ${e.message}"
    }
}

@Suppress("unused")
private fun shareFile(context: Context, file: File) {
    val uri = androidx.core.content.FileProvider.getUriForFile(
        context, "${context.packageName}.fileprovider", file
    )
    val mime = if (file.extension == "mp4") "video/mp4" else "image/gif"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Поделиться экспортом"))
}


private fun createNexCutShareUri(context: Context, fileName: String, write: (File) -> Unit): Uri {
    val directory = context.getExternalFilesDir(null)
        ?: throw IllegalStateException("Нет доступной папки для передачи файла")
    val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val output = File(directory, "share-${System.currentTimeMillis()}-$safeName")
    write(output)
    require(output.isFile && output.length() > 0L) { "Не удалось подготовить файл для передачи" }
    return androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", output)
}

private fun handoffToNexCut(context: Context, uri: Uri, mimeType: String) {
    val intent = Intent().apply {
        setClassName(context, "app.absentmotion.ImportActivity")
        action = Intent.ACTION_SEND
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, "NexCut media", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(intent)
}
