package app.absentmotion.ui.home

import android.media.MediaPlayer
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.absentmotion.platform.LocalContext
import app.absentmotion.ui.theme.Am
import app.absentmotion.audio.Waveforms
import kotlinx.coroutines.delay

@Composable
internal fun AudioWorkspaceScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val tracks = remember { mutableStateListOf<Uri>() }
    var selected by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("Аудиофайл не выбран") }
    var duration by remember { mutableIntStateOf(0) }
    var position by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(1f) }
    var playing by remember { mutableStateOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var continuePlaylist by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val player = remember { MediaPlayer() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) {
            files.forEach { uri -> runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            val existing = tracks.toSet()
            val added = files.filterNot { it in existing }
            if (tracks.isEmpty()) selected = 0
            tracks.addAll(added)
        }
    }
    DisposableEffect(Unit) {
        onDispose { runCatching { player.stop() }; player.release() }
    }
    LaunchedEffect(tracks.toList(), selected) {
        if (tracks.isEmpty()) return@LaunchedEffect
        Waveforms.request(context, tracks[selected].toString())
        prepared = false
        playing = false
        failure = null
        position = 0
        try {
            player.reset()
            player.setDataSource(context, tracks[selected])
            player.setOnPreparedListener {
                duration = it.duration.coerceAtLeast(0)
                prepared = true
                it.setVolume(volume, volume)
                if (continuePlaylist) {
                    continuePlaylist = false
                    it.start()
                    playing = true
                }
            }
            player.setOnCompletionListener {
                if (selected < tracks.lastIndex) {
                    continuePlaylist = true
                    selected += 1
                } else {
                    playing = false
                    position = duration
                }
            }
            player.setOnErrorListener { _, what, extra ->
                failure = "Ошибка воспроизведения ($what/$extra)"
                playing = false
                prepared = false
                true
            }
            player.prepareAsync()
            title = audioDisplayName(context, tracks[selected], selected + 1)
        } catch (error: Throwable) {
            failure = error.message ?: "Не удалось открыть аудио"
        }
    }
    LaunchedEffect(playing, prepared) {
        while (playing && prepared) {
            position = runCatching { player.currentPosition }.getOrDefault(position)
            delay(250)
        }
    }
    LaunchedEffect(volume, prepared) { if (prepared) player.setVolume(volume, volume) }

    Column(Modifier.fillMaxSize().background(Am.HomeBg)) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Назад") }
            Text("NexCut Audio", Modifier.weight(1f).padding(start = 12.dp), color = Am.HomeInk, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Button(onClick = { picker.launch(arrayOf("audio/*")) }, colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy)) { Text("Добавить") }
        }
        if (tracks.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Аудиостудия", color = Am.HomeInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("Добавьте аудиофайлы, прослушивайте их, переключайтесь между дорожками и регулируйте громкость.", color = Am.HomeMid, fontSize = 14.sp)
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { picker.launch(arrayOf("audio/*")) }) { Text("Выбрать аудио") }
                }
            }
        } else {
            Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("ПЛЕЕР", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(title, color = Am.HomeInk, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(14.dp)).background(Am.Card), contentAlignment = Alignment.Center) {
                    val peaks = Waveforms.peaks(tracks[selected].toString())
                    if (peaks == null || peaks.data.isEmpty()) {
                        Text(if (prepared) "Анализ волновой формы…" else "Подготовка аудио…", color = Am.HomeMid, fontSize = 12.sp)
                    } else {
                        Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp)) {
                            val centre = size.height / 2f
                            val step = 3.dp.toPx()
                            val count = (size.width / step).toInt().coerceAtLeast(1)
                            for (i in 0 until count) {
                                val from = duration.toDouble() * i / count
                                val to = duration.toDouble() * (i + 1) / count
                                val level = peaks.peak(from, to).coerceIn(0f, 1f)
                                val half = (3.dp.toPx() + level * (size.height / 2f - 4.dp.toPx())).coerceAtLeast(2.dp.toPx())
                                val x = i * step + step / 2f
                                drawLine(Am.HomeAccent, Offset(x, centre - half), Offset(x, centre + half), strokeWidth = step * 0.62f)
                            }
                            if (duration > 0) {
                                val x = size.width * position.toFloat() / duration
                                drawLine(Color.White.copy(alpha = 0.85f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                            }
                        }
                    }
                }
                Slider(value = if (duration > 0) position.toFloat().coerceIn(0f, duration.toFloat()) else 0f, onValueChange = { position = it.toInt() }, onValueChangeFinished = {
                    if (prepared) player.seekTo(position)
                }, valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = prepared)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(time(position), color = Am.HomeMid, fontSize = 12.sp)
                    Text(time(duration), color = Am.HomeMid, fontSize = 12.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { if (prepared) player.seekTo((position - 10000).coerceAtLeast(0)) }, enabled = prepared) { Text("−10") }
                    Spacer(Modifier.size(12.dp))
                    Button(onClick = {
                        if (prepared) {
                            if (playing) { player.pause(); playing = false }
                            else { player.start(); playing = true }
                        }
                    }, enabled = prepared) { Text(if (playing) "Пауза" else "Воспроизвести") }
                    Spacer(Modifier.size(12.dp))
                    Button(onClick = { if (prepared) player.seekTo((position + 10000).coerceAtMost(duration)) }, enabled = prepared) { Text("+10") }
                }
                Text("Громкость: ${(volume * 100).toInt()}%", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1f)
                failure?.let { Text(it, color = Am.HomeMid, fontSize = 12.sp) }
                Spacer(Modifier.height(8.dp))
                Text("ДОБАВЛЕННЫЕ ФАЙЛЫ", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                tracks.forEachIndexed { index, uri ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Button(
                            onClick = { selected = index },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = if (index == selected) Am.Navy else Am.Card, contentColor = if (index == selected) Am.OnNavy else Am.HomeInk),
                        ) {
                            Text(audioDisplayName(context, uri, index + 1), maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val wasCurrent = index == selected
                                tracks.removeAt(index)
                                when {
                                    tracks.isEmpty() -> {
                                        selected = 0
                                        runCatching { player.reset() }
                                        prepared = false
                                        playing = false
                                        duration = 0
                                        position = 0
                                        title = "Аудиофайл не выбран"
                                    }
                                    index < selected -> selected -= 1
                                    wasCurrent -> selected = index.coerceAtMost(tracks.lastIndex)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeMid),
                        ) { Text("Убрать") }
                    }
                }
            }
        }
    }
}

private fun audioDisplayName(context: android.content.Context, uri: Uri, index: Int): String {
    val providerName = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (column >= 0) cursor.getString(column)?.takeIf { it.isNotBlank() } else null
            } else null
        }
    }.getOrNull()
    return providerName ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Аудио $index"
}

private fun time(ms: Int): String {
    val seconds = ms.coerceAtLeast(0) / 1000
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
