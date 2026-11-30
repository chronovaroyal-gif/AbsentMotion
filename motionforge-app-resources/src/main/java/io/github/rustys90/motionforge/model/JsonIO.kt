package io.github.rustys90.motionforge.model

import org.json.JSONArray
import org.json.JSONObject

/** JSON (de)serialisation for MotionForge projects. Format version 1. */
object JsonIO {

    fun projectToJson(project: Project): JSONObject {
        val root = JSONObject()
        root.put("format", "motionforge")
        root.put("version", 1)
        val c = project.comp
        root.put(
            "comp", JSONObject()
                .put("name", c.name)
                .put("width", c.width)
                .put("height", c.height)
                .put("fps", c.fps)
                .put("durationMs", c.durationMs)
                .put("backgroundColor", c.backgroundColor)
        )
        val arr = JSONArray()
        for (layer in project.layers) arr.put(layerToJson(layer))
        root.put("layers", arr)
        return root
    }

    fun projectToString(project: Project): String = projectToJson(project).toString(2)

    fun projectFromString(text: String): Project? = try {
        projectFromJson(JSONObject(text))
    } catch (e: Exception) {
        null
    }

    fun projectFromJson(root: JSONObject): Project {
        val c = root.optJSONObject("comp") ?: JSONObject()
        val comp = Composition(
            name = c.optString("name", "Untitled composition"),
            width = c.optInt("width", 1920).coerceIn(16, 8192),
            height = c.optInt("height", 1080).coerceIn(16, 8192),
            fps = c.optInt("fps", 30).coerceIn(1, 120),
            durationMs = c.optLong("durationMs", 10_000L).coerceIn(100L, 3_600_000L),
            backgroundColor = c.optInt("backgroundColor", 0xFF000000.toInt())
        )
        val project = Project(comp)
        val arr = root.optJSONArray("layers") ?: JSONArray()
        for (i in 0 until arr.length()) {
            arr.optJSONObject(i)?.let { project.layers.add(layerFromJson(it)) }
        }
        // Older or hand-edited files may contain timeline values outside the
        // composition. Normalize them before the editor performs range math.
        project.layers.forEach { layer ->
            layer.inPointMs = layer.inPointMs.coerceIn(0L, comp.durationMs - 100L)
            layer.outPointMs = layer.outPointMs.coerceIn(layer.inPointMs + 100L, comp.durationMs)
            layer.mediaStartMs = layer.mediaStartMs.coerceAtLeast(0L)
            layer.mediaDurationMs = layer.mediaDurationMs.coerceAtLeast(0L)
            if (layer.type == LayerType.VIDEO && layer.mediaDurationMs > 0L) {
                layer.mediaStartMs = layer.mediaStartMs.coerceAtMost(layer.mediaDurationMs - 1L)
                val available = layer.mediaDurationMs - layer.mediaStartMs
                if (available >= 100L) {
                    layer.outPointMs = minOf(layer.outPointMs, layer.inPointMs + available)
                }
            }
            layer.tracks.values.forEach { track ->
                val normalized = track
                    .map { it.copy(timeMs = it.timeMs.coerceIn(0L, comp.durationMs)) }
                    .distinctBy { it.timeMs }
                    .sortedBy { it.timeMs }
                track.clear()
                track.addAll(normalized)
            }
            layer.tracks.entries.removeAll { it.value.isEmpty() }
        }
        return project
    }

    private fun layerToJson(l: Layer): JSONObject {
        val o = JSONObject()
        o.put("id", l.id)
        o.put("name", l.name)
        o.put("type", l.type.name)
        o.put("visible", l.visible)
        o.put("locked", l.locked)
        o.put("blendMode", l.blendMode.name)
        o.put("inPointMs", l.inPointMs)
        o.put("outPointMs", l.outPointMs)
        o.put("x", l.x.toDouble())
        o.put("y", l.y.toDouble())
        o.put("scaleX", l.scaleX.toDouble())
        o.put("scaleY", l.scaleY.toDouble())
        o.put("rotation", l.rotation.toDouble())
        o.put("opacity", l.opacity.toDouble())
        o.put("color", l.color)
        o.put("text", l.text)
        o.put("textSizeSp", l.textSizeSp.toDouble())
        o.put("fontName", l.fontName)
        o.put("shapeKind", l.shapeKind.name)
        o.put("shapeWidth", l.shapeWidth.toDouble())
        o.put("shapeHeight", l.shapeHeight.toDouble())
        o.put("pathData", l.pathData)
        if (l.mediaPath != null) o.put("mediaPath", l.mediaPath)
        o.put("mediaStartMs", l.mediaStartMs)
        o.put("mediaDurationMs", l.mediaDurationMs)
        o.put("mediaWidth", l.mediaWidth)
        o.put("mediaHeight", l.mediaHeight)
        val tracks = JSONObject()
        for ((prop, kfs) in l.tracks) {
            val ka = JSONArray()
            for (kf in kfs) {
                ka.put(
                    JSONObject()
                        .put("timeMs", kf.timeMs)
                        .put("value", kf.value.toDouble())
                        .put("easing", kf.easing.name)
                )
            }
            tracks.put(prop.name, ka)
        }
        o.put("tracks", tracks)
        return o
    }

    private fun layerFromJson(o: JSONObject): Layer {
        val layer = Layer(
            id = o.optString("id").ifEmpty { java.util.UUID.randomUUID().toString() },
            name = o.optString("name", "Layer"),
            type = runCatching { LayerType.valueOf(o.optString("type", "SOLID")) }.getOrDefault(LayerType.SOLID),
            visible = o.optBoolean("visible", true),
            locked = o.optBoolean("locked", false),
            blendMode = runCatching { BlendMode.valueOf(o.optString("blendMode", "NORMAL")) }.getOrDefault(BlendMode.NORMAL),
            inPointMs = o.optLong("inPointMs", 0L),
            outPointMs = o.optLong("outPointMs", 10_000L),
            x = o.optDouble("x", 0.0).toFloat(),
            y = o.optDouble("y", 0.0).toFloat(),
            scaleX = o.optDouble("scaleX", 1.0).toFloat(),
            scaleY = o.optDouble("scaleY", 1.0).toFloat(),
            rotation = o.optDouble("rotation", 0.0).toFloat(),
            opacity = o.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
            color = o.optInt("color", 0xFF7C5CFF.toInt()),
            text = o.optString("text", "Your text"),
            textSizeSp = o.optDouble("textSizeSp", 96.0).toFloat(),
            fontName = o.optString("fontName", "sans-serif"),
            shapeKind = runCatching { ShapeKind.valueOf(o.optString("shapeKind", "RECTANGLE")) }.getOrDefault(ShapeKind.RECTANGLE),
            shapeWidth = o.optDouble("shapeWidth", 640.0).toFloat().coerceIn(8f, 8192f),
            shapeHeight = o.optDouble("shapeHeight", 400.0).toFloat().coerceIn(8f, 8192f),
            pathData = o.optString("pathData", "M 320 40 L 390 160 L 520 180 L 420 270 L 450 390 L 320 330 L 190 390 L 220 270 L 120 180 L 250 160 Z").take(16_384),
            mediaPath = if (o.has("mediaPath") && !o.isNull("mediaPath")) o.optString("mediaPath") else null,
            mediaStartMs = o.optLong("mediaStartMs", 0L),
            mediaDurationMs = o.optLong("mediaDurationMs", 0L),
            mediaWidth = o.optInt("mediaWidth", 0),
            mediaHeight = o.optInt("mediaHeight", 0)
        )
        val tracks = o.optJSONObject("tracks") ?: JSONObject()
        val keys = tracks.keys()
        while (keys.hasNext()) {
            val propName = keys.next()
            val prop = runCatching { AnimProperty.valueOf(propName) }.getOrNull() ?: continue
            val ka = tracks.optJSONArray(propName) ?: continue
            val list = mutableListOf<Keyframe>()
            for (i in 0 until ka.length()) {
                val ko = ka.optJSONObject(i) ?: continue
                list.add(
                    Keyframe(
                        timeMs = ko.optLong("timeMs", 0L),
                        value = ko.optDouble("value", 0.0).toFloat(),
                        easing = runCatching { Easing.valueOf(ko.optString("easing", "EASE")) }.getOrDefault(Easing.EASE)
                    )
                )
            }
            list.sortBy { it.timeMs }
            if (list.isNotEmpty()) layer.tracks[prop] = list
        }
        return layer
    }
}
