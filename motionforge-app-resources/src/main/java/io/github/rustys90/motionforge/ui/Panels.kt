package io.github.rustys90.motionforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rustys90.motionforge.model.AnimProperty
import io.github.rustys90.motionforge.model.BlendMode
import io.github.rustys90.motionforge.model.FONT_CHOICES
import io.github.rustys90.motionforge.model.Layer
import io.github.rustys90.motionforge.model.LayerType
import io.github.rustys90.motionforge.model.ShapeKind
import io.github.rustys90.motionforge.state.EditorState

@Composable
fun LayerPanel(editor: EditorState) {
    Column(Modifier.fillMaxWidth().background(PanelBg)) {
        SectionTitle("СЛОИ (${editor.project.layers.size})")
        if (editor.project.layers.isEmpty()) {
            Text(
                "Слоёв нет. Нажмите «+» под предпросмотром, чтобы добавить слой.",
                fontSize = 11.sp, color = Color(0xFF9E93C9)
            )
        }
        editor.project.layers.forEach { layer ->
            LayerRow(editor, layer)
            RowDivider()
        }
    }
}

@Composable
private fun LayerRow(editor: EditorState, layer: Layer) {
    val selected = editor.selectedLayerId == layer.id
    var rename by remember(layer.id) { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) Color(0xFF2E2850) else Color.Transparent)
            .clickable { editor.selectLayer(layer.id) }
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = { editor.pushUndo(); layer.visible = !layer.visible; editor.reflow(layer.id) },
            modifier = Modifier.size(30.dp)
        ) {
            Icon(
                if (layer.visible) AppIcons.Visibility else AppIcons.VisibilityOff,
                contentDescription = "Переключить видимость",
                tint = Color(0xFF9E93C9),
                modifier = Modifier.size(16.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(layer.name, fontSize = 12.sp, color = Color.White, maxLines = 1)
            Text(layer.typeLabel(), fontSize = 9.sp, color = Color(0xFF9E93C9))
        }
        IconButton(onClick = { editor.moveLayerUp(layer.id) }, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Filled.KeyboardArrowUp, "Переместить слой выше", tint = Color(0xFF9E93C9), modifier = Modifier.size(16.dp))
        }
        IconButton(onClick = { editor.moveLayerDown(layer.id) }, modifier = Modifier.size(26.dp)) {
            Icon(Icons.Filled.KeyboardArrowDown, "Переместить слой ниже", tint = Color(0xFF9E93C9), modifier = Modifier.size(16.dp))
        }
        if (selected) {
            TextButton(onClick = { rename = true }) { Text("Переименовать", fontSize = 11.sp) }
            IconButton(onClick = { editor.duplicateLayer(layer.id) }, modifier = Modifier.size(26.dp)) {
                Text("⧉", fontSize = 13.sp, color = Color(0xFF9E93C9))
            }
            IconButton(onClick = { editor.deleteLayer(layer.id) }, modifier = Modifier.size(26.dp)) {
                Icon(Icons.Filled.Delete, "Удалить слой", tint = Color(0xFFC42B22), modifier = Modifier.size(15.dp))
            }
        }
    }
    if (rename) {
        RenameLayerDialog(
            current = layer.name,
            onDismiss = { rename = false },
            onApply = { newName ->
                editor.pushUndo()
                layer.name = newName
                editor.reflow(layer.id)
                rename = false
            }
        )
    }
}

fun Layer.typeLabel(): String = when (type) {
    LayerType.SOLID -> "Заливка"
    LayerType.TEXT -> "Текст"
    LayerType.SHAPE -> "Фигура · ${shapeKind.label}"
    LayerType.IMAGE -> "Изображение ${mediaWidth}×$mediaHeight"
    LayerType.VIDEO -> "Видео ${mediaWidth}×$mediaHeight"
}

// ---------------- properties panel ----------------

@Composable
fun PropertyPanel(editor: EditorState) {
    val layer = editor.selectedLayer
    Column(Modifier.fillMaxWidth().background(PanelBg)) {
        if (layer == null) {
            SectionTitle("СВОЙСТВА")
            Text("Ничего не выбрано.", fontSize = 11.sp, color = Color(0xFF9E93C9))
            return
        }
        SectionTitle("СЛОЙ: ${layer.name}")
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                editor.pushUndo()
                layer.locked = !layer.locked
                editor.reflow(layer.id)
            }) {
                Icon(
                    if (layer.locked) Icons.Filled.Lock else AppIcons.LockOpen,
                    contentDescription = "Переключить блокировку",
                    tint = if (layer.locked) Gold else Color(0xFF9E93C9)
                )
            }
            Text(if (layer.locked) "Заблокирован" else "Разблокирован", fontSize = 11.sp, color = Color(0xFF9E93C9))
            Spacer(Modifier.width(12.dp))
            Text("Видимый", fontSize = 11.sp, color = Color(0xFF9E93C9))
            Checkbox(
                checked = layer.visible,
                onCheckedChange = {
                    editor.pushUndo()
                    layer.visible = it
                    editor.reflow(layer.id)
                }
            )
        }
        LabelDropdown(
            "Режим наложения",
            BlendMode.entries.map { it.label to it },
            layer.blendMode,
            { mode ->
                editor.pushUndo()
                layer.blendMode = mode
                editor.reflow(layer.id)
            }
        )
        Spacer(Modifier.height(4.dp))
        Row {
            NumberField(
                "Начало (с)", layer.inPointMs / 1000f,
                { s ->
                    editor.setLayerInPoint(layer.id, (s * 1000).toLong())
                },
                Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            NumberField(
                "Конец (с)", layer.outPointMs / 1000f,
                { s ->
                    editor.setLayerOutPoint(layer.id, (s * 1000).toLong())
                },
                Modifier.weight(1f)
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(4.dp)) {
            TextButton(
                onClick = { editor.setLayerInPoint(layer.id, editor.currentTimeMs) },
                enabled = !layer.locked,
                modifier = Modifier.weight(1f)
            ) {
                Text("Начало по курсору", fontSize = 10.sp, maxLines = 1)
            }
            TextButton(
                onClick = { editor.setLayerOutPoint(layer.id, editor.currentTimeMs) },
                enabled = !layer.locked,
                modifier = Modifier.weight(1f)
            ) {
                Text("Конец по курсору", fontSize = 10.sp, maxLines = 1)
            }
        }

        TransformSection(editor, layer)
        ContentSection(editor, layer)
    }
}

@Composable
private fun TransformSection(editor: EditorState, layer: Layer) {
    val comp = editor.project.comp
    SectionTitle("ТРАНСФОРМАЦИЯ (на текущем кадре)")
    AnimProperty.entries.forEach { prop ->
        val value = layer.valueAt(prop, editor.currentTimeMs)
        val display = toDisplay(prop, value)
        val (range, stepToModel) = rangeFor(prop, comp)
        Column(Modifier.padding(vertical = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(prop.label, fontSize = 11.sp, color = Color.White, modifier = Modifier.weight(1f))
                Text(
                    formatFloat(display, 1) + prop.unit,
                    fontSize = 11.sp, color = Gold
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // One undo snapshot per drag gesture, not per tick.
                var dragSnapshotTaken by remember(layer.id, prop) { mutableStateOf(false) }
                Slider(
                    value = display,
                    onValueChange = {
                        if (!dragSnapshotTaken) {
                            editor.pushUndo()
                            dragSnapshotTaken = true
                        }
                        editor.setPropertyValue(prop, stepToModel(it), recordUndo = false)
                    },
                    onValueChangeFinished = { dragSnapshotTaken = false },
                    valueRange = range,
                    enabled = !layer.locked,
                    modifier = Modifier.weight(1f)
                )
            }
            val track = layer.tracks[prop]
            Text(
                if (track.isNullOrEmpty()) "Ключевых кадров нет — ползунок задаёт постоянное значение. Нажмите ◆ на таймлайне, чтобы добавить ключевой кадр."
                else "Ключевых кадров: ${track.size}. Перетаскивайте ромбы на таймлайне; двойное нажатие меняет плавность.",
                fontSize = 9.sp, color = Color(0xFF9E93C9)
            )
        }
    }
}

private fun toDisplay(prop: AnimProperty, model: Float): Float = when (prop) {
    AnimProperty.SCALE_X, AnimProperty.SCALE_Y, AnimProperty.OPACITY -> model * 100f
    else -> model
}

private fun toModel(prop: AnimProperty, display: Float): Float = when (prop) {
    AnimProperty.SCALE_X, AnimProperty.SCALE_Y, AnimProperty.OPACITY -> display / 100f
    else -> display
}

private fun rangeFor(
    prop: AnimProperty,
    comp: io.github.rustys90.motionforge.model.Composition
): Pair<ClosedFloatingPointRange<Float>, (Float) -> Float> = when (prop) {
    AnimProperty.POS_X -> (0f..comp.width * 1.5f) to { it }
    AnimProperty.POS_Y -> (0f..comp.height * 1.5f) to { it }
    AnimProperty.SCALE_X, AnimProperty.SCALE_Y -> (0f..400f) to { toModel(prop, it) }
    AnimProperty.ROTATION -> (-360f..360f) to { it }
    AnimProperty.OPACITY -> (0f..100f) to { toModel(prop, it) }
}

@Composable
private fun ContentSection(editor: EditorState, layer: Layer) {
    when (layer.type) {
        LayerType.SOLID -> {
            SectionTitle("ЗАЛИВКА")
            ColorPickerRow("Цвет заливки", layer.color, { c ->
                editor.pushUndo(); layer.color = c; editor.reflow(layer.id)
            })
        }
        LayerType.SHAPE -> {
            SectionTitle("ФИГУРА")
            LabelDropdown(
                "Тип",
                ShapeKind.entries.map { it.label to it },
                layer.shapeKind,
                { k -> editor.pushUndo(); layer.shapeKind = k; editor.reflow(layer.id) }
            )
            ColorPickerRow("Цвет заливки", layer.color, { c ->
                editor.pushUndo(); layer.color = c; editor.reflow(layer.id)
            })
            Row {
                NumberField("Ширина (пикс.)", layer.shapeWidth, { v ->
                    editor.pushUndo(); layer.shapeWidth = v.coerceIn(8f, 8192f); editor.reflow(layer.id)
                }, Modifier.weight(1f))
                Spacer(Modifier.width(6.dp))
                NumberField("Высота (пикс.)", layer.shapeHeight, { v ->
                    editor.pushUndo(); layer.shapeHeight = v.coerceIn(8f, 8192f); editor.reflow(layer.id)
                }, Modifier.weight(1f))
            }
            if (layer.shapeKind == ShapeKind.PATH) {
                var pathDraft by remember(layer.id, layer.pathData) { mutableStateOf(layer.pathData) }
                Text("SVG PATH — команды M, L, H, V, C, Q, Z. Координаты внутри размеров фигуры.", fontSize = 10.sp, color = Color(0xFF9E93C9))
                OutlinedTextField(
                    value = pathDraft,
                    onValueChange = { pathDraft = it.take(16_384) },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MaterialTheme.typography.bodySmall,
                    label = { Text("Данные векторного контура") }
                )
                TextButton(
                    onClick = {
                        if (pathDraft != layer.pathData) {
                            editor.pushUndo()
                            layer.pathData = pathDraft
                            editor.reflow(layer.id)
                        }
                    },
                    enabled = !layer.locked && pathDraft != layer.pathData
                ) { Text("Применить контур") }
            }
        }
        LayerType.TEXT -> {
            var editing by remember(layer.id) { mutableStateOf(false) }
            SectionTitle("ТЕКСТ")
            Text(
                layer.text, fontSize = 12.sp, color = Color.White,
                modifier = Modifier
                    .clickable { editing = true }
                    .padding(vertical = 4.dp)
            )
            TextButton(onClick = { editing = true }) { Text("Изменить текст") }
            if (editing) {
                EditTextDialog(
                    current = layer.text,
                    onDismiss = { editing = false },
                    onApply = { t ->
                        editor.pushUndo(); layer.text = t; editor.reflow(layer.id)
                        editing = false
                    }
                )
            }
            ColorPickerRow("Цвет текста", layer.color, { c ->
                editor.pushUndo(); layer.color = c; editor.reflow(layer.id)
            })
            NumberField("Размер (пикс.)", layer.textSizeSp, { v ->
                editor.pushUndo(); layer.textSizeSp = v.coerceIn(8f, 2000f); editor.reflow(layer.id)
            }, Modifier.fillMaxWidth())
            LabelDropdown(
                "Шрифт",
                FONT_CHOICES,
                layer.fontName,
                { f -> editor.pushUndo(); layer.fontName = f; editor.reflow(layer.id) }
            )
        }
        LayerType.IMAGE, LayerType.VIDEO -> {
            SectionTitle(if (layer.type == LayerType.IMAGE) "ИЗОБРАЖЕНИЕ" else "ВИДЕО")
            Text("Источник: ${layer.mediaWidth}×${layer.mediaHeight}", fontSize = 11.sp, color = Color(0xFF9E93C9))
            if (layer.type == LayerType.VIDEO) {
                Text(
                    "Длительность клипа: ${EditorState.formatTime(layer.mediaDurationMs)} — звук не попадёт в экспорт.",
                    fontSize = 11.sp, color = Color(0xFF9E93C9)
                )
                NumberField("Смещение начала (с)", layer.mediaStartMs / 1000f, { s ->
                    editor.pushUndo()
                    layer.mediaStartMs = (s * 1000).toLong().coerceIn(0L, layer.mediaDurationMs)
                    editor.reflow(layer.id)
                }, Modifier.fillMaxWidth())
            } else {
                Box(Modifier.height(4.dp))
            }
        }
    }
}
