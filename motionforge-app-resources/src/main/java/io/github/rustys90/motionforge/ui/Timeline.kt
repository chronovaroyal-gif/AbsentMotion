package io.github.rustys90.motionforge.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rustys90.motionforge.model.AnimProperty
import io.github.rustys90.motionforge.model.Layer
import io.github.rustys90.motionforge.state.EditorState
import kotlinx.coroutines.withTimeoutOrNull

private const val LABEL_W = 92

/**
 * After-Effects-style keyframe timeline for the selected layer: one strip per
 * animatable property with draggable diamond keyframes, plus a time ruler.
 */
@Composable
fun Timeline(
    editor: EditorState,
    onRequestEasingEdit: (prop: AnimProperty, timeMs: Long) -> Unit
) {
    val layer = editor.selectedLayer
    Column(Modifier.fillMaxWidth()) {
        if (layer == null) {
            Text(
                "Выберите слой, чтобы редактировать ключевые кадры",
                fontSize = 12.sp,
                color = Color(0xFF9E93C9),
                modifier = Modifier.padding(12.dp)
            )
            return
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val totalPx = with(density) { maxWidth.toPx() }
            val labelPx = with(density) { LABEL_W.dp.toPx() }
            val stripW = (totalPx - labelPx).coerceAtLeast(1f)
            val duration = editor.project.comp.durationMs
            fun msToX(ms: Long): Float = (ms.toFloat() / duration.toFloat()) * stripW
            fun xToMs(x: Float): Long = ((x / stripW) * duration).toLong().coerceIn(0L, duration)

            // Time ruler (also the scrub surface).
            RulerStrip(
                editor = editor,
                labelPx = labelPx,
                stripW = stripW,
                msToX = ::msToX,
                xToMs = ::xToMs
            )
            AnimProperty.entries.forEach { prop ->
                PropertyStrip(
                    editor = editor,
                    layer = layer,
                    prop = prop,
                    labelPx = labelPx,
                    stripW = stripW,
                    msToX = ::msToX,
                    xToMs = ::xToMs,
                    onRequestEasingEdit = onRequestEasingEdit
                )
            }
        }
    }
}

@Composable
private fun RulerStrip(
    editor: EditorState,
    labelPx: Float,
    stripW: Float,
    msToX: (Long) -> Float,
    xToMs: (Float) -> Long
) {
    val measurer = rememberTextMeasurer()
    Row(Modifier.height(26.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            EditorState.formatTime(editor.currentTimeMs),
            fontSize = 10.sp,
            color = Gold,
            modifier = Modifier.width(LABEL_W.dp).padding(start = 4.dp)
        )
        Canvas(
            Modifier
                .weight(1f)
                .height(26.dp)
                .background(Color(0xFF17141F))
                .pointerInput(editor.project.comp.durationMs, stripW) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        editor.setTime(xToMs(down.position.x))
                        var cur = down
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            cur = change
                            editor.setTime(xToMs(change.position.x))
                            change.consume()
                        }
                    }
                }
        ) {
            val duration = editor.project.comp.durationMs
            // Adaptive tick: aim for ~8 major divisions.
            val stepMs = niceStep(duration / 8f)
            var t = 0L
            while (t <= duration) {
                val x = msToX(t)
                drawLine(Color(0xFF4A4363), Offset(x, size.height - 8), Offset(x, size.height))
                drawText(
                    measurer,
                    "${t / 1000}с",
                    topLeft = Offset(x + 3, 2f),
                    style = androidx.compose.ui.text.TextStyle(fontSize = 9.sp, color = Color(0xFF9E93C9))
                )
                t += stepMs
            }
            // Playhead.
            val px = msToX(editor.currentTimeMs)
            drawLine(Gold, Offset(px, 0f), Offset(px, size.height), strokeWidth = 3f)
        }
    }
}

@Composable
private fun PropertyStrip(
    editor: EditorState,
    layer: Layer,
    prop: AnimProperty,
    labelPx: Float,
    stripW: Float,
    msToX: (Long) -> Float,
    xToMs: (Float) -> Long,
    onRequestEasingEdit: (prop: AnimProperty, timeMs: Long) -> Unit
) {
    val density = LocalDensity.current
    var selectedKf by remember(layer.id, prop) { mutableStateOf<Long?>(null) }
    val track = layer.tracks[prop] ?: emptyList()
    val playheadX = msToX(editor.currentTimeMs)
    val hitSlopMs = (20f / stripW * editor.project.comp.durationMs).toLong().coerceAtLeast(16L)

    Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.width(LABEL_W.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val hasKfAtPlayhead = layer.keyframeAt(prop, editor.currentTimeMs) != null
            IconButton(
                onClick = { editor.keyframeSelected(prop) },
                modifier = Modifier.size(26.dp)
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Добавить ключевой кадр для ${prop.label}",
                    tint = if (hasKfAtPlayhead) Gold else Color(0xFF9E93C9),
                    modifier = Modifier.size(16.dp)
                )
            }
            if (hasKfAtPlayhead) {
                IconButton(
                    onClick = { editor.deleteKeyframeAtPlayhead(prop) },
                    modifier = Modifier.size(22.dp)
                ) {
                    Text("×", color = Color(0xFFFF8B8B), fontSize = 17.sp)
                }
            }
            Text(prop.label, fontSize = 10.sp, color = Color.White, maxLines = 1)
        }
        Canvas(
            Modifier
                .weight(1f)
                .height(30.dp)
                .background(if (AnimProperty.entries.indexOf(prop) % 2 == 0) Color(0xFF1D1A26) else Color(0xFF201C2C))
                .pointerInput(layer.id, prop, stripW, track.size, editor.project.comp.durationMs) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        val downTime = xToMs(down.position.x)
                        val hit = track.minByOrNull { kotlin.math.abs(it.timeMs - downTime) }
                            ?.takeIf { kotlin.math.abs(it.timeMs - downTime) <= hitSlopMs }
                        if (hit != null) {
                            // Potential diamond drag.
                            val slop = awaitTouchSlopOrCancellation(down.id) { _, _ -> }
                            if (slop != null) {
                                // Dragging the keyframe.
                                var latest: PointerInputChange = slop
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    latest = change
                                    change.consume()
                                }
                                val newTime = xToMs(latest.position.x)
                                editor.moveKeyframe(prop, hit.timeMs, newTime)
                                selectedKf = newTime
                            } else {
                                // Tap on diamond: select it (double purpose: show easing).
                                selectedKf = hit.timeMs
                            }
                        } else {
                            // Tap on empty strip: seek; two quick taps is fine.
                            val up = waitForUpOrCancellation()
                            if (up != null) {
                                editor.setTime(downTime)
                                selectedKf = null
                            }
                        }
                    }
                }
                .pointerInput(selectedKf, prop) {
                    // Double-tap a diamond to edit its easing.
                    awaitPointerEventScope {
                        detectDoubleTapOnly { selectedKf?.let { onRequestEasingEdit(prop, it) } }
                    }
                }
        ) {
            // Baseline.
            drawLine(
                Color(0xFF35304B),
                Offset(0f, size.height / 2f),
                Offset(size.width, size.height / 2f)
            )
            // Diamonds.
            val d = with(density) { 5.dp.toPx() }
            for (kf in track) {
                val x = msToX(kf.timeMs)
                val y = size.height / 2f
                val selected = selectedKf == kf.timeMs
                drawPath(
                    Path().apply {
                        moveTo(x, y - d * 1.4f)
                        lineTo(x + d, y)
                        lineTo(x, y + d * 1.4f)
                        lineTo(x - d, y)
                        close()
                    },
                    color = if (selected) Gold else Accent
                )
            }
            // Playhead.
            drawLine(Gold, Offset(playheadX, 0f), Offset(playheadX, size.height), strokeWidth = 2.5f)
        }
    }
}

/** Suspend until a second tap; runs [onDoubleTap] only. */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.detectDoubleTapOnly(
    onDoubleTap: (Offset) -> Unit
) {
    // Lightweight: tap, wait up, tap again quickly.
    val first = awaitFirstDown(requireUnconsumed = false)
    waitForUpOrCancellation() ?: return
    val second = withTimeoutOrNull(350L) { awaitFirstDown(requireUnconsumed = false) } ?: return
    if ((second.position - first.position).getDistance() < 48f) {
        onDoubleTap(second.position)
    }
}

private fun niceStep(raw: Float): Long {
    if (raw <= 0f) return 1000L
    val mag = Math.pow(10.0, Math.floor(Math.log10(raw.toDouble()))).toFloat()
    val norm = raw / mag
    val nice = when {
        norm < 1.5f -> 1f
        norm < 3.5f -> 2f
        norm < 7.5f -> 5f
        else -> 10f
    }
    return (nice * mag).toLong().coerceAtLeast(100L)
}
