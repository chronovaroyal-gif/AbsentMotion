package io.github.rustys90.motionforge.render

import android.graphics.Bitmap
import android.graphics.BlendMode as GfxBlendMode
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import io.github.rustys90.motionforge.model.AnimProperty
import io.github.rustys90.motionforge.model.BlendMode
import io.github.rustys90.motionforge.model.Composition
import io.github.rustys90.motionforge.model.Layer
import io.github.rustys90.motionforge.model.LayerType
import io.github.rustys90.motionforge.model.ShapeKind

/**
 * Supplies pixels for media layers. The preview passes posters for video;
 * the exporter passes true frames sampled at the right source time.
 */
interface FrameProvider {
    fun imageBitmap(layer: Layer): Bitmap?
    fun videoBitmap(layer: Layer, sourceTimeMs: Long): Bitmap?
}

/**
 * Renders a composition frame at a point in time into a bitmap using
 * android.graphics.Canvas. The same code path drives the live preview
 * and both exporters, so what you see is what gets exported.
 */
object CompRenderer {

    fun render(
        comp: Composition,
        layers: List<Layer>,
        timeMs: Long,
        outWidth: Int,
        outHeight: Int,
        frames: FrameProvider
    ): Bitmap {
        val bmp = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(comp.backgroundColor)
        val k = outWidth.toFloat() / comp.width.toFloat()
        // Layers list is top-first; paint bottom layer first.
        for (layer in layers.asReversed()) {
            if (!layer.isActiveAt(timeMs)) continue
            drawLayer(canvas, comp, layer, timeMs, k, frames)
        }
        return bmp
    }

    private fun drawLayer(
        canvas: Canvas,
        comp: Composition,
        layer: Layer,
        timeMs: Long,
        k: Float,
        frames: FrameProvider
    ) {
        val opacity = layer.valueAt(AnimProperty.OPACITY, timeMs).coerceIn(0f, 1f)
        if (opacity <= 0.003f) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = (opacity * 255f).toInt().coerceIn(0, 255)
            blendMode = layer.blendMode.toGfx()
        }

        val x = layer.valueAt(AnimProperty.POS_X, timeMs) * k
        val y = layer.valueAt(AnimProperty.POS_Y, timeMs) * k
        val sx = layer.valueAt(AnimProperty.SCALE_X, timeMs)
        val sy = layer.valueAt(AnimProperty.SCALE_Y, timeMs)
        val rot = layer.valueAt(AnimProperty.ROTATION, timeMs)

        // Compose T * R * S so scale and rotation act about the layer's own
        // anchor and translation places the result. Android post* calls
        // left-multiply (M' = op * M), so the calls run in reverse order.
        val matrix = Matrix().apply {
            postScale(sx, sy)
            postRotate(rot)
            postTranslate(x, y)
        }

        canvas.save()
        canvas.concat(matrix)
        when (layer.type) {
            LayerType.SOLID -> {
                // A solid is a composition-sized rect centered on its anchor.
                paint.style = Paint.Style.FILL
                paint.color = layer.color
                val w = comp.width * k
                val h = comp.height * k
                canvas.drawRect(-w / 2f, -h / 2f, w / 2f, h / 2f, paint)
            }
            LayerType.SHAPE -> {
                paint.style = Paint.Style.FILL
                paint.color = layer.color
                val w = layer.shapeWidth * k
                val h = layer.shapeHeight * k
                val rect = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
                when (layer.shapeKind) {
                    ShapeKind.RECTANGLE -> canvas.drawRect(rect, paint)
                    ShapeKind.ELLIPSE -> canvas.drawOval(rect, paint)
                }
            }
            LayerType.IMAGE, LayerType.VIDEO -> {
                val src: Bitmap? = if (layer.type == LayerType.IMAGE) {
                    frames.imageBitmap(layer)
                } else {
                    val local = (timeMs - layer.inPointMs).coerceAtLeast(0L)
                    frames.videoBitmap(layer, layer.mediaStartMs + local)
                }
                if (src != null && !src.isRecycled) {
                    val w = src.width * k
                    val h = src.height * k
                    val dst = RectF(-w / 2f, -h / 2f, w / 2f, h / 2f)
                    canvas.drawBitmap(src, null, dst, paint)
                }
            }
            LayerType.TEXT -> {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    alpha = paint.alpha
                    blendMode = paint.blendMode
                    color = layer.color
                    typeface = Typeface.create(layer.fontName, Typeface.NORMAL)
                    textSize = layer.textSizeSp * k
                    textAlign = Paint.Align.CENTER
                }
                val lines = layer.text.split("\n")
                val lineH = textPaint.textSize * 1.18f
                val totalH = lineH * lines.size
                var ty = -totalH / 2f - textPaint.fontMetrics.ascent
                for (line in lines) {
                    canvas.drawText(line, 0f, ty, textPaint)
                    ty += lineH
                }
            }
        }
        canvas.restore()
    }

    private fun BlendMode.toGfx(): GfxBlendMode? = when (this) {
        BlendMode.NORMAL -> null // default SRC_OVER
        BlendMode.MULTIPLY -> GfxBlendMode.MULTIPLY
        BlendMode.SCREEN -> GfxBlendMode.SCREEN
        BlendMode.OVERLAY -> GfxBlendMode.OVERLAY
        BlendMode.DARKEN -> GfxBlendMode.DARKEN
        BlendMode.LIGHTEN -> GfxBlendMode.LIGHTEN
        BlendMode.ADD -> GfxBlendMode.PLUS
        BlendMode.DIFFERENCE -> GfxBlendMode.DIFFERENCE
        BlendMode.COLOR_DODGE -> GfxBlendMode.COLOR_DODGE
        BlendMode.COLOR_BURN -> GfxBlendMode.COLOR_BURN
        BlendMode.HARD_LIGHT -> GfxBlendMode.HARD_LIGHT
        BlendMode.SOFT_LIGHT -> GfxBlendMode.SOFT_LIGHT
    }
}
