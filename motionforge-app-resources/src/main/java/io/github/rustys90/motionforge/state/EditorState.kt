package io.github.rustys90.motionforge.state

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.rustys90.motionforge.media.MediaFiles
import io.github.rustys90.motionforge.model.AnimProperty
import io.github.rustys90.motionforge.model.Composition
import io.github.rustys90.motionforge.model.Easing
import io.github.rustys90.motionforge.model.Keyframe
import io.github.rustys90.motionforge.model.Layer
import io.github.rustys90.motionforge.model.LayerType
import io.github.rustys90.motionforge.model.Project
import io.github.rustys90.motionforge.model.ShapeKind
import java.io.File

/**
 * All mutable editor state. Mutations call [touch] so every composable
 * re-reads the model, and snapshots are JSON strings on an undo stack.
 */
class EditorState(private val context: Context, val media: MediaFiles) {

    var project by mutableStateOf(Project())
        private set
    var selectedLayerId by mutableStateOf<String?>(null)
        private set
    var currentTimeMs by mutableLongStateOf(0L)
        private set
    var playing by mutableStateOf(false)
        private set
    var selectedProperty by mutableStateOf<AnimProperty?>(null)
        private set
    /** Revision counter — bumped on any mutation so canvas/preview recompose. */
    var revision by mutableLongStateOf(0L)
        private set

    private val undoStack = ArrayDeque<String>()
    private val redoStack = ArrayDeque<String>()

    var statusMessage by mutableStateOf<String?>(null)
    var toastRevision by mutableLongStateOf(0L)

    val selectedLayer: Layer?
        get() = project.layerById(selectedLayerId)

    val projectDir: File
        get() = File(context.filesDir, "projects").apply { mkdirs() }

    private fun touch() {
        revision++
    }

    /** Public recompose trigger for panels that mutate the model directly. */
    fun reflow(@Suppress("UNUSED_PARAMETER") layerId: String? = null) {
        touch()
    }

    private fun toast(msg: String) {
        statusMessage = msg
        toastRevision++
    }

    fun message(): String? = statusMessage

    // ---------- history ----------

    private fun snapshot() = io.github.rustys90.motionforge.model.JsonIO.projectToString(project)

    fun pushUndo() {
        undoStack.addLast(snapshot())
        if (undoStack.size > 50) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo(): Boolean {
        if (undoStack.isEmpty()) return false
        redoStack.addLast(snapshot())
        val s = undoStack.removeLast()
        val p = io.github.rustys90.motionforge.model.JsonIO.projectFromString(s) ?: return false
        project = p
        selectedLayerId = project.layerById(selectedLayerId)?.id
        touch()
        return true
    }

    fun redo(): Boolean {
        if (redoStack.isEmpty()) return false
        undoStack.addLast(snapshot())
        val s = redoStack.removeLast()
        val p = io.github.rustys90.motionforge.model.JsonIO.projectFromString(s) ?: return false
        project = p
        selectedLayerId = project.layerById(selectedLayerId)?.id
        touch()
        return true
    }

    // ---------- playback ----------

    fun setTime(ms: Long) {
        currentTimeMs = ms.coerceIn(0L, project.comp.durationMs)
        touch()
    }

    fun togglePlaying() {
        playing = !playing
        touch()
    }

    fun stop() {
        playing = false
        touch()
    }

    // ---------- project ----------

    fun newProject(comp: Composition) {
        pushUndo()
        project = Project(comp)
        selectedLayerId = null
        currentTimeMs = 0L
        playing = false
        touch()
    }

    fun updateComp(mutator: (Composition) -> Unit) {
        pushUndo()
        mutator(project.comp)
        // Keep the stored composition value valid, not just the local clamp.
        project.comp.width = project.comp.width.coerceIn(16, 8192)
        project.comp.height = project.comp.height.coerceIn(16, 8192)
        project.comp.fps = project.comp.fps.coerceIn(1, 120)
        project.comp.durationMs = project.comp.durationMs.coerceIn(100L, 3_600_000L)
        val duration = project.comp.durationMs
        project.layers.forEach { layer ->
            layer.inPointMs = layer.inPointMs.coerceIn(0L, duration - 100L)
            layer.outPointMs = layer.outPointMs.coerceIn(layer.inPointMs + 100L, duration)
            if (layer.type == LayerType.VIDEO && layer.mediaDurationMs > 0L) {
                layer.mediaDurationMs = layer.mediaDurationMs.coerceAtLeast(0L)
                layer.mediaStartMs = layer.mediaStartMs.coerceIn(0L, layer.mediaDurationMs - 1L)
                val available = layer.mediaDurationMs - layer.mediaStartMs
                if (available >= 100L) {
                    layer.outPointMs = minOf(layer.outPointMs, layer.inPointMs + available)
                }
            }
            layer.tracks.values.forEach { track ->
                val normalized = track
                    .map { it.copy(timeMs = it.timeMs.coerceIn(0L, duration)) }
                    .distinctBy { it.timeMs }
                    .sortedBy { it.timeMs }
                track.clear()
                track.addAll(normalized)
            }
            layer.tracks.entries.removeAll { it.value.isEmpty() }
        }
        currentTimeMs = currentTimeMs.coerceIn(0L, duration)
        touch()
    }

    fun setLayerInPoint(id: String, requestedMs: Long) {
        val layer = project.layerById(id) ?: return
        if (layer.locked) return
        var maxStart = minOf(layer.outPointMs - 100L, project.comp.durationMs - 100L)
            .coerceAtLeast(0L)
        if (layer.type == LayerType.VIDEO && layer.mediaDurationMs > 0L) {
            val availableSource = (layer.mediaDurationMs - layer.mediaStartMs - 100L)
                .coerceAtLeast(0L)
            maxStart = minOf(maxStart, layer.inPointMs + availableSource)
        }
        val value = requestedMs.coerceIn(0L, maxStart)
        if (value == layer.inPointMs) return
        pushUndo()
        val previousIn = layer.inPointMs
        if (layer.type == LayerType.VIDEO) {
            // Keep the source-frame alignment when the visible start is trimmed.
            val sourceStart = (layer.mediaStartMs + value - previousIn).coerceAtLeast(0L)
            val sourceDuration = layer.mediaDurationMs
            layer.mediaStartMs = if (sourceDuration > 0L) {
                sourceStart.coerceAtMost((sourceDuration - 1L).coerceAtLeast(0L))
            } else sourceStart
            if (sourceDuration > 0L) {
                val remainingSource = (sourceDuration - layer.mediaStartMs).coerceAtLeast(100L)
                layer.outPointMs = minOf(layer.outPointMs, value + remainingSource)
            }
        }
        layer.inPointMs = value
        touch()
    }

    fun setLayerOutPoint(id: String, requestedMs: Long) {
        val layer = project.layerById(id) ?: return
        if (layer.locked) return
        val duration = project.comp.durationMs.coerceIn(100L, 3_600_000L)
        val minEnd = (layer.inPointMs + 100L).coerceAtMost(duration)
        var maxEnd = duration
        if (layer.type == LayerType.VIDEO && layer.mediaDurationMs > 0L) {
            val availableSource = (layer.mediaDurationMs - layer.mediaStartMs).coerceAtLeast(0L)
            if (availableSource >= 100L) {
                maxEnd = minOf(duration, layer.inPointMs + availableSource)
            }
        }
        val value = requestedMs.coerceIn(minEnd, maxOf(minEnd, maxEnd))
        if (value == layer.outPointMs) return
        pushUndo()
        layer.outPointMs = value
        touch()
    }

    // ---------- layers ----------

    private fun defaultLayer(name: String, type: LayerType): Layer =
        Layer(
            name = name,
            type = type,
            x = project.comp.width / 2f,
            y = project.comp.height / 2f,
            inPointMs = 0L,
            outPointMs = project.comp.durationMs
        )

    fun addSolid() {
        pushUndo()
        val layer = defaultLayer("Заливка ${project.layers.size + 1}", LayerType.SOLID)
        project.layers.add(0, layer)
        selectedLayerId = layer.id
        touch()
    }

    fun addText() {
        pushUndo()
        val layer = defaultLayer("Текст ${project.layers.size + 1}", LayerType.TEXT)
        project.layers.add(0, layer)
        selectedLayerId = layer.id
        touch()
    }

    fun addShape(kind: ShapeKind) {
        pushUndo()
        val layer = defaultLayer(
            "${kind.label} ${project.layers.size + 1}", LayerType.SHAPE
        ).apply { shapeKind = kind }
        project.layers.add(0, layer)
        selectedLayerId = layer.id
        touch()
    }

    fun addMedia(uri: Uri, isVideo: Boolean): Boolean {
        val info = media.importUri(uri) ?: return false
        pushUndo()
        val layer = defaultLayer(
            (if (isVideo) "Видео" else "Изображение") + " ${project.layers.size + 1}",
            if (isVideo) LayerType.VIDEO else LayerType.IMAGE
        ).apply {
            mediaPath = info.path
            mediaWidth = info.width
            mediaHeight = info.height
            mediaDurationMs = info.durationMs
            if (isVideo) outPointMs = minOf(project.comp.durationMs, info.durationMs.takeIf { it > 0 } ?: project.comp.durationMs)
        }
        project.layers.add(0, layer)
        selectedLayerId = layer.id
        touch()
        return true
    }

    fun selectLayer(id: String?) {
        selectedLayerId = id
        touch()
    }

    fun deleteLayer(id: String) {
        val layer = project.layerById(id) ?: return
        pushUndo()
        project.layers.remove(layer)
        if (selectedLayerId == id) selectedLayerId = null
        touch()
    }

    fun duplicateLayer(id: String) {
        val layer = project.layerById(id) ?: return
        pushUndo()
        val copy = layer.deepCopy()
            .copy(id = java.util.UUID.randomUUID().toString())
        copy.name = "${layer.name} копия"
        project.layers.add(project.layers.indexOf(layer) + 1, copy)
        selectedLayerId = copy.id
        touch()
    }

    fun moveLayerUp(id: String) { // toward the top of the stack (index 0)
        val i = project.layers.indexOfFirst { it.id == id }
        if (i > 0) {
            pushUndo()
            val layer = project.layers.removeAt(i)
            project.layers.add(i - 1, layer)
            touch()
        }
    }

    fun moveLayerDown(id: String) {
        val i = project.layers.indexOfFirst { it.id == id }
        if (i >= 0 && i < project.layers.size - 1) {
            pushUndo()
            val layer = project.layers.removeAt(i)
            project.layers.add(i + 1, layer)
            touch()
        }
    }

    // ---------- per-layer edits ----------

    fun editSelected(mutator: (Layer) -> Unit, recordUndo: Boolean = true) {
        val layer = selectedLayer ?: return
        if (layer.locked) {
            toast("Слой заблокирован")
            return
        }
        if (recordUndo) pushUndo()
        mutator(layer)
        touch()
    }

    fun setPropertyValue(prop: AnimProperty, value: Float, recordUndo: Boolean = true) {
        val layer = selectedLayer ?: return
        if (layer.locked) {
            toast("Слой заблокирован")
            return
        }
        if (!value.isFinite()) {
            toast("Значение должно быть конечным числом")
            return
        }
        val safeValue = when (prop) {
            AnimProperty.OPACITY -> value.coerceIn(0f, 1f)
            else -> value.coerceIn(-1_000_000f, 1_000_000f)
        }
        if (layer.baseValue(prop) == safeValue && layer.keyframeAt(prop, currentTimeMs)?.value == safeValue) return
        if (recordUndo) pushUndo()
        layer.setBaseValue(prop, safeValue)
        // Keep the keyframe at the playhead in sync if one exists there.
        layer.keyframeAt(prop, currentTimeMs)?.value = safeValue
        touch()
    }

    /** Add (or update) a keyframe for [prop] at the playhead with the layer's current value. */
    fun keyframeSelected(prop: AnimProperty) {
        val layer = selectedLayer ?: return
        if (layer.locked) {
            toast("Слой заблокирован")
            return
        }
        pushUndo()
        layer.upsertKeyframe(prop, currentTimeMs, layer.valueAt(prop, currentTimeMs), Easing.EASE)
        touch()
        toast("Ключевой кадр добавлен — ${prop.label} @ ${formatTime(currentTimeMs)}")
    }

    fun deleteKeyframeAtPlayhead(prop: AnimProperty) {
        val layer = selectedLayer ?: return
        if (layer.locked) {
            toast("Слой заблокирован")
            return
        }
        if (layer.keyframeAt(prop, currentTimeMs) == null) {
            toast("На текущем кадре нет ключевого кадра")
            return
        }
        pushUndo()
        layer.removeKeyframe(prop, currentTimeMs)
        touch()
    }

    fun moveKeyframe(prop: AnimProperty, fromMs: Long, toMs: Long) {
        val layer = selectedLayer ?: return
        if (layer.locked) {
            toast("Слой заблокирован")
            return
        }
        val kf = layer.keyframeAt(prop, fromMs) ?: return
        val targetTime = toMs.coerceIn(0L, project.comp.durationMs)
        if (targetTime == fromMs) return
        if (layer.keyframeAt(prop, targetTime) != null) {
            toast("На этой позиции уже есть ключевой кадр")
            return
        }
        pushUndo()
        layer.removeKeyframe(prop, fromMs)
        layer.upsertKeyframe(prop, targetTime, kf.value, kf.easing)
        touch()
    }

    fun setKeyframeEasing(prop: AnimProperty, timeMs: Long, easing: Easing) {
        val layer = selectedLayer ?: return
        if (layer.locked) {
            toast("Слой заблокирован")
            return
        }
        val keyframe = layer.keyframeAt(prop, timeMs) ?: return
        if (keyframe.easing == easing) return
        pushUndo()
        keyframe.easing = easing
        touch()
    }

    // ---------- project persistence ----------

    private fun projectFile(name: String): File? {
        val safe = name.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .takeIf { it.isNotBlank() } ?: return null
        val directory = projectDir.canonicalFile
        val file = File(directory, "$safe.json").canonicalFile
        return file.takeIf { it.parentFile == directory }
    }

    fun save(name: String): Boolean {
        val safe = name.trim()
            .replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .takeIf { it.isNotBlank() }
            ?: return false.also { toast("Введите название проекта") }
        val target = projectFile(safe) ?: return false
        val temporary = File(projectDir, ".$safe.${java.util.UUID.randomUUID()}.tmp")
        val backup = File(projectDir, ".$safe.${java.util.UUID.randomUUID()}.bak")
        return try {
            val serialized = io.github.rustys90.motionforge.model.JsonIO.projectToString(project)
            temporary.writeText(serialized)
            if (io.github.rustys90.motionforge.model.JsonIO.projectFromString(temporary.readText()) == null) {
                throw IllegalStateException("Не удалось проверить файл проекта")
            }
            val hadPrevious = target.exists()
            if (hadPrevious && !target.renameTo(backup)) {
                throw IllegalStateException("Не удалось подготовить предыдущую версию")
            }
            if (!temporary.renameTo(target)) {
                if (hadPrevious) backup.renameTo(target)
                throw IllegalStateException("Не удалось завершить сохранение")
            }
            backup.delete()
            toast("Сохранено: $safe")
            true
        } catch (e: Exception) {
            temporary.delete()
            if (backup.exists() && !target.exists()) backup.renameTo(target)
            toast("Не удалось сохранить: ${e.message}")
            false
        } finally {
            temporary.delete()
        }
    }

    fun listProjects(): List<String> =
        projectDir.listFiles { f -> f.extension == "json" }
            ?.map { it.nameWithoutExtension }
            ?.sorted() ?: emptyList()

    fun open(name: String): Boolean {
        val file = projectFile(name)
        val p = file?.takeIf { it.isFile }
            ?.let { io.github.rustys90.motionforge.model.JsonIO.projectFromString(it.readText()) }
            ?: return false.also { toast("Не удалось открыть: $name") }
        pushUndo()
        project = p
        selectedLayerId = null
        currentTimeMs = 0L
        playing = false
        touch()
        toast("Открыт проект: $name")
        return true
    }

    companion object {
        fun formatTime(ms: Long): String {
            val totalSec = ms / 1000
            val m = totalSec / 60
            val s = totalSec % 60
            val cs = (ms % 1000) / 10
            return "%02d:%02d.%02d".format(m, s, cs)
        }
    }
}
