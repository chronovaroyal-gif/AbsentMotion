package io.github.rustys90.motionforge.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.rustys90.motionforge.model.Layer
import io.github.rustys90.motionforge.render.CompRenderer
import io.github.rustys90.motionforge.render.FrameProvider
import io.github.rustys90.motionforge.state.EditorState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.withFrameNanos

/** Preview-area FrameProvider: still images full; videos show their poster frame. */
class PreviewFrameProvider(private val editor: EditorState) : FrameProvider {
    override fun imageBitmap(layer: Layer): Bitmap? =
        layer.mediaPath?.let { editor.media.imageBitmap(it, 1024) }

    override fun videoBitmap(layer: Layer, sourceTimeMs: Long): Bitmap? =
        layer.mediaPath?.let { editor.media.videoPoster(it) }
}

@Composable
fun PreviewArea(editor: EditorState) {
    val comp = editor.project.comp
    val revision = editor.revision
    val timeMs = editor.currentTimeMs
    val layers = editor.project.layers
    val provider = remember(editor) { PreviewFrameProvider(editor) }

    // Render width capped for speed; aspect is preserved by the renderer.
    val renderW = comp.width.coerceAtMost(720)
    val renderH = (renderW.toLong() * comp.height / comp.width).toInt().coerceAtLeast(8)

    val bitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = timeMs,
        key2 = revision,
        key3 = layers.size
    ) {
        value = withContext(Dispatchers.Default) {
            runCatching {
                CompRenderer.render(comp, layers, timeMs, renderW, renderH, provider)
            }.getOrNull()
        }
    }

    // Playback loop.
    LaunchedEffect(editor.playing) {
        if (!editor.playing) return@LaunchedEffect
        var last = System.nanoTime()
        while (editor.playing) {
            val now = withFrameNanos { it }
            val deltaMs = (now - last) / 1_000_000L
            last = now
            val next = editor.currentTimeMs + deltaMs
            if (next >= comp.durationMs) {
                editor.setTime(0L) // loop like After Effects previews
            } else {
                editor.setTime(next)
            }
        }
    }

    Column {
        val bmp = bitmap
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "Composition preview",
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(comp.width.toFloat() / comp.height.toFloat())
                    .background(Color.Black)
                    .border(1.dp, Color(0xFF2E2940)),
                contentScale = ContentScale.Fit
            )
        } else {
            androidx.compose.foundation.layout.Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(comp.width.toFloat() / comp.height.toFloat())
                    .background(Color.Black)
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(top = 2.dp)
        ) {
            IconButton(onClick = { editor.togglePlaying() }) {
                Icon(
                    if (editor.playing) AppIcons.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (editor.playing) "Pause" else "Play",
                    tint = Accent
                )
            }
            Text(
                "${EditorState.formatTime(editor.currentTimeMs)} / ${EditorState.formatTime(comp.durationMs)}",
                fontSize = 11.sp,
                color = Color(0xFF9E93C9),
                modifier = Modifier.padding(horizontal = 4.dp)
            )
            Slider(
                value = timeMs.toFloat(),
                onValueChange = {
                    if (editor.playing) editor.stop()
                    editor.setTime(it.toLong())
                },
                valueRange = 0f..comp.durationMs.toFloat(),
                modifier = Modifier.weight(1f)
            )
        }
    }
}
