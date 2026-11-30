package io.github.rustys90.motionforge.model

import java.util.UUID
import kotlin.math.abs

/** Easing curves expressed as cubic-bezier control points (x1, y1, x2, y2). */
enum class Easing(
    val x1: Float, val y1: Float,
    val x2: Float, val y2: Float,
    val label: String
) {
    LINEAR(0f, 0f, 1f, 1f, "Линейная"),
    EASE(0.25f, 0.1f, 0.25f, 1f, "Плавно"),
    EASE_IN(0.42f, 0f, 1f, 1f, "Плавный вход"),
    EASE_OUT(0f, 0f, 0.58f, 1f, "Плавный выход"),
    EASE_IN_OUT(0.42f, 0f, 0.58f, 1f, "Плавный вход и выход"),
    EASE_IN_CUBIC(0.55f, 0.06f, 0.68f, 0.19f, "Кубический вход"),
    EASE_OUT_CUBIC(0.22f, 0.61f, 0.36f, 1f, "Кубический выход"),
    BACK_OUT(0.34f, 1.4f, 0.64f, 1f, "Пружина"),
    BOUNCE_OUT(0f, 0f, 0f, 0f, "Отскок"), // evaluated piecewise in apply(), not a bezier
    SMOOTH(0.9f, 0f, 0.1f, 1f, "Плавно (медленное начало и конец)");

    /**
     * Evaluate the easing at linear progress [t] in 0..1.
     * Solves the bezier x(t) = t for the curve parameter, then returns y.
     */
    fun apply(t: Float): Float {
        if (t <= 0f) return 0f
        if (t >= 1f) return 1f
        if (this == LINEAR) return t
        if (this == BOUNCE_OUT) return bounceOut(t)
        // Newton iterations with a bisection fallback are standard for cubic beziers.
        var u = t
        repeat(6) {
            val x = cubic(u, x1, x2) - t
            if (abs(x) < 1e-5f) return cubic(u, y1, y2)
            val d = cubicDerivative(u, x1, x2)
            if (abs(d) < 1e-6f) return@repeat
            u -= x / d
            u = u.coerceIn(0f, 1f)
        }
        return cubic(u, y1, y2)
    }

    /** Classic easeOutBounce: piecewise parabolas, gravity constant 7.5625. */
    private fun bounceOut(t: Float): Float {
        val n = 7.5625f
        val d = 2.75f
        return when {
            t < 1f / d -> n * t * t
            t < 2f / d -> {
                val u = t - 1.5f / d
                n * u * u + 0.75f
            }
            t < 2.5f / d -> {
                val u = t - 2.25f / d
                n * u * u + 0.9375f
            }
            else -> {
                val u = t - 2.625f / d
                n * u * u + 0.984375f
            }
        }
    }

    private fun cubic(u: Float, p1: Float, p2: Float): Float {
        val v = 1f - u
        return 3f * v * v * u * p1 + 3f * v * u * u * p2 + u * u * u
    }

    private fun cubicDerivative(u: Float, p1: Float, p2: Float): Float {
        val v = 1f - u
        return 3f * v * v * p1 + 6f * v * u * (p2 - p1) + 3f * u * u * (1f - p2)
    }
}

/** Properties that can carry a keyframe track. */
enum class AnimProperty(val label: String, val unit: String) {
    POS_X("Позиция X", "px"),
    POS_Y("Позиция Y", "px"),
    SCALE_X("Масштаб X", "%"),
    SCALE_Y("Масштаб Y", "%"),
    ROTATION("Поворот", "°"),
    OPACITY("Непрозрачность", "%")
}

data class Keyframe(
    var timeMs: Long,
    var value: Float,
    var easing: Easing = Easing.EASE
)

enum class LayerType { SOLID, TEXT, SHAPE, IMAGE, VIDEO }

enum class ShapeKind(val label: String) { RECTANGLE("Прямоугольник"), ELLIPSE("Эллипс"), PATH("Векторный контур") }

enum class BlendMode(val label: String) {
    NORMAL("Обычный"),
    MULTIPLY("Умножение"),
    SCREEN("Экран"),
    OVERLAY("Перекрытие"),
    DARKEN("Затемнение"),
    LIGHTEN("Осветление"),
    ADD("Сложение"),
    DIFFERENCE("Разница"),
    COLOR_DODGE("Осветление основы"),
    COLOR_BURN("Затемнение основы"),
    HARD_LIGHT("Жёсткий свет"),
    SOFT_LIGHT("Мягкий свет")
}

data class Layer(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "Слой",
    var type: LayerType = LayerType.SOLID,
    var visible: Boolean = true,
    var locked: Boolean = false,
    var blendMode: BlendMode = BlendMode.NORMAL,
    /** Layer is active on the composition timeline between these times. */
    var inPointMs: Long = 0L,
    var outPointMs: Long = 10_000L,
    // Base transform values (used where a property has no keyframe track value).
    var x: Float = 0f,          // center X in composition pixels
    var y: Float = 0f,          // center Y in composition pixels
    var scaleX: Float = 1f,     // 1 = 100%
    var scaleY: Float = 1f,
    var rotation: Float = 0f,   // degrees
    var opacity: Float = 1f,    // 0..1
    val tracks: MutableMap<AnimProperty, MutableList<Keyframe>> = mutableMapOf(),
    // Content
    var color: Int = 0xFF7C5CFF.toInt(),       // solid / shape fill (ARGB)
    var text: String = "Ваш текст",
    var textSizeSp: Float = 96f,               // text size in composition px at 100%
    var fontName: String = "sans-serif",
    var shapeKind: ShapeKind = ShapeKind.RECTANGLE,
    var shapeWidth: Float = 640f,
    var shapeHeight: Float = 400f,
    /** SVG path-data commands in the shape's local 0..width / 0..height space. */
    var pathData: String = "M 320 40 L 390 160 L 520 180 L 420 270 L 450 390 L 320 330 L 190 390 L 220 270 L 120 180 L 250 160 Z",
    /** Internal-storage file path for IMAGE / VIDEO layers. */
    var mediaPath: String? = null,
    /** For VIDEO layers: offset into the source clip where playback starts. */
    var mediaStartMs: Long = 0L,
    /** Source media duration (VIDEO), natural pixel size (IMAGE / VIDEO). */
    var mediaDurationMs: Long = 0L,
    var mediaWidth: Int = 0,
    var mediaHeight: Int = 0
) {
    fun baseValue(prop: AnimProperty): Float = when (prop) {
        AnimProperty.POS_X -> x
        AnimProperty.POS_Y -> y
        AnimProperty.SCALE_X -> scaleX
        AnimProperty.SCALE_Y -> scaleY
        AnimProperty.ROTATION -> rotation
        AnimProperty.OPACITY -> opacity
    }

    fun setBaseValue(prop: AnimProperty, v: Float) {
        when (prop) {
            AnimProperty.POS_X -> x = v
            AnimProperty.POS_Y -> y = v
            AnimProperty.SCALE_X -> scaleX = v
            AnimProperty.SCALE_Y -> scaleY = v
            AnimProperty.ROTATION -> rotation = v
            AnimProperty.OPACITY -> opacity = v.coerceIn(0f, 1f)
        }
    }

    /** Animated value of [prop] at composition time [timeMs]. */
    fun valueAt(prop: AnimProperty, timeMs: Long): Float {
        val track = tracks[prop]
        if (track.isNullOrEmpty()) return baseValue(prop)
        val sorted = track // tracks are kept sorted by time
        if (timeMs <= sorted.first().timeMs) return sorted.first().value
        if (timeMs >= sorted.last().timeMs) return sorted.last().value
        var i = 0
        while (i < sorted.size - 1 && sorted[i + 1].timeMs <= timeMs) i++
        val a = sorted[i]
        val b = sorted[i + 1]
        val span = (b.timeMs - a.timeMs).coerceAtLeast(1L)
        val t = (timeMs - a.timeMs).toFloat() / span.toFloat()
        val eased = a.easing.apply(t)
        return a.value + (b.value - a.value) * eased
    }

    fun isActiveAt(timeMs: Long): Boolean = visible && timeMs >= inPointMs && timeMs < outPointMs

    /** Keyframe exactly at [timeMs] for [prop], if any. */
    fun keyframeAt(prop: AnimProperty, timeMs: Long): Keyframe? =
        tracks[prop]?.firstOrNull { it.timeMs == timeMs }

    /** Insert or replace a keyframe, keeping the track sorted. Returns the keyframe. */
    fun upsertKeyframe(prop: AnimProperty, timeMs: Long, value: Float, easing: Easing = Easing.EASE): Keyframe {
        val track = tracks.getOrPut(prop) { mutableListOf() }
        val existing = track.firstOrNull { it.timeMs == timeMs }
        if (existing != null) {
            existing.value = value
            existing.easing = easing
            return existing
        }
        val kf = Keyframe(timeMs, value, easing)
        track.add(kf)
        track.sortBy { it.timeMs }
        return kf
    }

    fun removeKeyframe(prop: AnimProperty, timeMs: Long) {
        val track = tracks[prop] ?: return
        track.removeAll { it.timeMs == timeMs }
        if (track.isEmpty()) tracks.remove(prop)
    }

    fun deepCopy(): Layer {
        val copy = copy(tracks = mutableMapOf())
        for ((k, v) in tracks) copy.tracks[k] = v.map { it.copy() }.toMutableList()
        return copy
    }
}

data class Composition(
    var name: String = "Новая композиция",
    var width: Int = 1920,
    var height: Int = 1080,
    var fps: Int = 30,
    var durationMs: Long = 10_000L,
    var backgroundColor: Int = 0xFF000000.toInt()
)

data class Project(
    var comp: Composition = Composition(),
    val layers: MutableList<Layer> = mutableListOf() // index 0 = TOP layer (After Effects order)
) {
    fun deepCopy(): Project =
        Project(comp.copy(), layers.map { it.deepCopy() }.toMutableList())

    fun layerById(id: String?): Layer? = layers.firstOrNull { it.id == id }
}

/** Composition presets: label, width, height. */
object CompPresets {
    val ALL: List<Triple<String, Int, Int>> = listOf(
        Triple("Полный HD 1920×1080", 1920, 1080),
        Triple("HD 1280×720", 1280, 720),
        Triple("Вертикальный 1080×1920 (9:16)", 1080, 1920),
        Triple("Вертикальный 720×1280 (9:16)", 720, 1280),
        Triple("Квадрат 1080×1080 (1:1)", 1080, 1080),
        Triple("Классический 1440×1080 (4:3)", 1440, 1080),
        Triple("SD 854×480", 854, 480)
    )
}

/** Built-in text typeface choices: display label -> Android family name. */
val FONT_CHOICES: List<Pair<String, String>> = listOf(
    "Без засечек" to "sans-serif",
    "Без засечек, жирный" to "sans-serif-black",
    "Без засечек, узкий" to "sans-serif-condensed",
    "С засечками" to "serif",
    "Моноширинный" to "monospace",
    "Рукописный" to "cursive",
    "Неформальный" to "casual"
)
