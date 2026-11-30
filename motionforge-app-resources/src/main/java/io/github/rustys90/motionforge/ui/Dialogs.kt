package io.github.rustys90.motionforge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rustys90.motionforge.model.CompPresets
import io.github.rustys90.motionforge.model.Composition
import io.github.rustys90.motionforge.model.Easing
import io.github.rustys90.motionforge.state.EditorState

@Composable
fun CompSettingsDialog(
    editor: EditorState,
    initial: Composition,
    title: String,
    onDismiss: () -> Unit,
    onApply: (Composition) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var preset by remember { mutableStateOf(0) }
    var width by remember { mutableStateOf(initial.width.toFloat()) }
    var height by remember { mutableStateOf(initial.height.toFloat()) }
    var fps by remember { mutableStateOf(initial.fps.toFloat()) }
    var durationSec by remember { mutableStateOf((initial.durationMs / 1000f).coerceAtLeast(1f)) }
    var bgColor by remember { mutableStateOf(initial.backgroundColor) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название композиции") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LabelDropdown(
                    "Размер",
                    listOf("Свой размер" to -1) + CompPresets.ALL.mapIndexed { i, it -> it.first to i },
                    preset,
                    { idx ->
                        preset = idx
                        if (idx >= 0) {
                            width = CompPresets.ALL[idx].second.toFloat()
                            height = CompPresets.ALL[idx].third.toFloat()
                        }
                    }
                )
                Row {
                    NumberField("Ширина (пикс.)", width, { width = it.coerceIn(64f, 4096f) }, Modifier.weight(1f))
                    Spacer(Modifier.width(6.dp))
                    NumberField("Высота (пикс.)", height, { height = it.coerceIn(64f, 4096f) }, Modifier.weight(1f))
                }
                Row {
                    NumberField("Кадров/с", fps, { fps = it.coerceIn(1f, 60f) }, Modifier.weight(1f), decimals = 0)
                    Spacer(Modifier.width(6.dp))
                    NumberField("Длительность (с)", durationSec, { durationSec = it.coerceIn(1f, 600f) }, Modifier.weight(1f))
                }
                ColorPickerRow("Цвет фона", bgColor, { bgColor = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onApply(
                    Composition(
                        name = name.ifBlank { "Новая композиция" },
                        width = width.toInt(),
                        height = height.toInt(),
                        fps = fps.toInt(),
                        durationMs = (durationSec * 1000).toLong(),
                        backgroundColor = bgColor
                    )
                )
            }) { Text("Применить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun SaveDialog(
    editor: EditorState,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(editor.project.comp.name) }
    val existing = editor.listProjects()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Сохранить проект") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Название проекта") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text("Существующие (нажмите для перезаписи)", fontSize = 10.sp, color = Color(0xFF9E93C9))
                    existing.forEach { item ->
                        Text(
                            item,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { name = item }
                                .padding(vertical = 6.dp),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (editor.save(name)) onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun OpenDialog(
    editor: EditorState,
    onDismiss: () -> Unit
) {
    val projects = editor.listProjects()
    var refresh by remember { mutableStateOf(0) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Открыть проект") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (projects.isEmpty()) {
                    Text("Сохранённых проектов пока нет.")
                }
                projects.forEach { item ->
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                    ) {
                        Text(
                            item,
                            modifier = Modifier
                                .weight(1f)
                                .clickable {
                                    if (editor.open(item)) onDismiss()
                                }
                                .padding(vertical = 8.dp),
                            fontSize = 14.sp
                        )
                        IconButton(onClick = {
                            java.io.File(editor.projectDir, "$item.json").delete()
                            refresh++
                        }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Удалить $item", tint = Color(0xFF9E93C9))
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } }
    )
    @Suppress("UNUSED_EXPRESSION")
    refresh // subscribe recomposition to project deletions
}

@Composable
fun RenameLayerDialog(
    current: String,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переименовать слой") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Имя слоя") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onApply(text.ifBlank { current }) }) { Text("Переименовать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun EditTextDialog(
    current: String,
    onDismiss: () -> Unit,
    onApply: (String) -> Unit
) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Изменить текст") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Текст (можно с новой строки)") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2,
                maxLines = 5
            )
        },
        confirmButton = {
            TextButton(onClick = { onApply(text) }) { Text("Применить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

@Composable
fun EasingDialog(
    current: Easing,
    layerLabel: String,
    onDismiss: () -> Unit,
    onApply: (Easing) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Плавность ключевого кадра") },
        text = {
            Column {
                Text(layerLabel, fontSize = 11.sp, color = Color(0xFF9E93C9))
                Spacer(Modifier.height(6.dp))
                Easing.entries.forEach { easing ->
                    Text(
                        (if (easing == current) "● " else "○ ") + easing.label,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onApply(easing) }
                            .padding(vertical = 8.dp),
                        fontSize = 14.sp
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } }
    )
}

/** Export progress / configuration dialog state machine, driven by EditorScreen. */
@Composable
fun ExportDialog(
    progress: Float?,
    formatName: String,
    outputInfo: String?,
    busy: Boolean,
    onCancel: () -> Unit,
    onDismiss: () -> Unit,
    onSendToVideo: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (busy) "Экспортируется $formatName…" else "Экспорт $formatName") },
        text = {
            Column {
                if (busy) {
                    LinearProgressIndicator(progress = { progress ?: 0f }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text("Рендер кадров — длинная композиция может обрабатываться дольше.", fontSize = 12.sp)
                } else if (outputInfo != null) {
                    Text(outputInfo, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            if (!busy) Row {
                if (onSendToVideo != null) {
                    TextButton(onClick = onSendToVideo) { Text("В NexCut Video") }
                }
                TextButton(onClick = onDismiss) { Text("Готово") }
            }
        },
        dismissButton = {
            if (busy) TextButton(onClick = onCancel) { Text("Отмена") }
        }
    )
}
