package app.absentmotion.ui.home

import android.media.MediaPlayer
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.media.MediaCodec
import android.media.MediaRecorder
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import java.io.File
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.rememberUpdatedState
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
import app.absentmotion.audio.OfflineMix
import app.absentmotion.audio.Resampler
import app.absentmotion.export.wavHeader
import app.absentmotion.export.pcm16
import app.absentmotion.export.pcm24
import app.absentmotion.export.monoFloats
import app.absentmotion.export.FloatMix
import app.absentmotion.model.Layer
import app.absentmotion.model.Scene
import app.absentmotion.model.XmlNode
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun AudioWorkspaceScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val tracks = remember { mutableStateListOf<Uri>() }
    val trackGains = remember { mutableStateListOf<Float>() }
    val trackMuted = remember { mutableStateListOf<Boolean>() }
    val trackOffsetsMs = remember { mutableStateListOf<Int>() }
    val trackFadeInMs = remember { mutableStateListOf<Int>() }
    val trackFadeOutMs = remember { mutableStateListOf<Int>() }
    val mixPlayers = remember { mutableStateListOf<MediaPlayer>() }
    var mixPreparing by remember { mutableStateOf(false) }
    var mixPlaying by remember { mutableStateOf(false) }
    var mixPreparedCount by remember { mutableIntStateOf(0) }
    var mixCompletedCount by remember { mutableIntStateOf(0) }
    var mixGeneration by remember { mutableIntStateOf(0) }
    var mixStatus by remember { mutableStateOf<String?>(null) }
    var mixExportStatus by remember { mutableStateOf<String?>(null) }
    var mixExporting by remember { mutableStateOf(false) }
    var mixExportProgress by remember { mutableFloatStateOf(0f) }
    var mixExportJob by remember { mutableStateOf<Job?>(null) }
    var mixMasterVolume by remember { mutableFloatStateOf(1f) }
    var mixSampleRate by remember { mutableIntStateOf(48_000) }
    var mixBitDepth by remember { mutableIntStateOf(16) }
    var mixChannels by remember { mutableIntStateOf(2) }
    var soloTrackIndex by remember { mutableIntStateOf(-1) }
    fun remapSoloTrack(from: Int, to: Int) {
        soloTrackIndex = when {
            soloTrackIndex == from -> to
            from < to && soloTrackIndex in (from + 1)..to -> soloTrackIndex - 1
            to < from && soloTrackIndex in to until from -> soloTrackIndex + 1
            else -> soloTrackIndex
        }
    }
    var selected by remember { mutableIntStateOf(0) }
    var title by remember { mutableStateOf("Аудиофайл не выбран") }
    var duration by remember { mutableIntStateOf(0) }
    var position by remember { mutableIntStateOf(0) }
    var volume by remember { mutableFloatStateOf(1f) }
    var playbackSpeed by remember { mutableFloatStateOf(1f) }
    var playing by remember { mutableStateOf(false) }
    var previewingTrim by remember { mutableStateOf(false) }
    var loopTrim by remember { mutableStateOf(false) }
    var prepared by remember { mutableStateOf(false) }
    var continuePlaylist by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var trimStart by remember { mutableIntStateOf(0) }
    var trimEnd by remember { mutableIntStateOf(0) }
    var pendingProjectTrimStart by remember { mutableIntStateOf(-1) }
    var pendingProjectTrimEnd by remember { mutableIntStateOf(-1) }
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var recordingFile by remember { mutableStateOf<File?>(null) }
    var recording by remember { mutableStateOf(false) }
    var recordPaused by remember { mutableStateOf(false) }
    var recordStatus by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val latestRecording by rememberUpdatedState(recording)
    val latestRecorder by rememberUpdatedState(recorder)
    val player = remember { MediaPlayer() }
    val startRecording: () -> Unit = {
        runCatching {
            val directory = context.getExternalFilesDir(null) ?: throw IllegalStateException("Нет доступной папки для записи")
            val file = File(directory, "NexCut-recording-${System.currentTimeMillis()}.m4a")
            val active = createAudioRecorder(context)
            try {
                active.setAudioSource(MediaRecorder.AudioSource.MIC)
                active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                active.setAudioEncodingBitRate(192_000)
                active.setAudioSamplingRate(48_000)
                active.setOutputFile(file.absolutePath)
                active.prepare()
                active.start()
                recorder = active
                recordingFile = file
                recording = true
                recordPaused = false
                recordStatus = "Идёт запись…"
            } catch (failure: Throwable) {
                active.release()
                throw failure
            }
        }.onFailure {
            recorder?.release()
            recorder = null
            recording = false
            recordPaused = false
            recordStatus = "Ошибка записи: ${it.message ?: "не удалось запустить микрофон"}"
        }
    }
    val recordPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startRecording() else recordStatus = "Для записи нужно разрешение на микрофон"
    }
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mp4")) { target ->
        val source = tracks.getOrNull(selected)
        if (target != null && source != null) {
            scope.launch {
                exportStatus = "Экспорт…"
                exportStatus = runCatching {
                    withContext(Dispatchers.IO) { exportAudioSegment(context, source, target, trimStart, trimEnd) }
                    "Фрагмент сохранён в M4A"
                }.getOrElse { "Ошибка экспорта: ${it.message ?: "не удалось обработать файл"}" }
            }
        }
    }
    val mixExportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { target ->
        if (target != null) {
            val sources = tracks.toList()
            val gains = trackGains.toList()
            val muted = trackMuted.toList()
            val offsets = trackOffsetsMs.toList()
            val fadesIn = trackFadeInMs.toList()
            val fadesOut = trackFadeOutMs.toList()
            val solo = soloTrackIndex
            val master = mixMasterVolume
            val sampleRate = mixSampleRate
            val bitDepth = mixBitDepth
            val channels = mixChannels
            mixExportJob = scope.launch {
                mixExporting = true
                mixExportProgress = 0f
                mixExportStatus = "Сведение и экспорт WAV…"
                try {
                    withContext(Dispatchers.IO) {
                        exportAudioMix(context, sources, gains, muted, offsets, fadesIn, fadesOut, solo, master, sampleRate, bitDepth, channels, target) { progress ->
                            scope.launch { mixExportProgress = progress }
                        }
                    }
                    mixExportStatus = "Готовый WAV-микс сохранён"
                } catch (cancelled: CancellationException) {
                    mixExportStatus = "Экспорт отменён"
                    throw cancelled
                } catch (error: Throwable) {
                    mixExportStatus = "Ошибка экспорта микса: ${error.message ?: "не удалось обработать дорожки"}"
                } finally {
                    mixExporting = false
                    mixExportJob = null
                }
            }
        }
    }
    var projectStatus by remember { mutableStateOf<String?>(null) }
    val saveProjectPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { target ->
        if (target != null) {
            projectStatus = runCatching {
                val entries = JSONArray()
                tracks.forEachIndexed { index, uri ->
                    entries.put(JSONObject()
                        .put("uri", uri.toString())
                        .put("gain", trackGains.getOrElse(index) { 1f }.coerceIn(0f, 1f).toDouble())
                        .put("muted", trackMuted.getOrElse(index) { false })
                        .put("offsetMs", trackOffsetsMs.getOrElse(index) { 0 }.coerceIn(0, 60_000))
                        .put("fadeInMs", trackFadeInMs.getOrElse(index) { 0 }.coerceIn(0, 5_000))
                        .put("fadeOutMs", trackFadeOutMs.getOrElse(index) { 0 }.coerceIn(0, 5_000)))
                }
                val project = JSONObject()
                    .put("format", "nexcut-audio-project")
                    .put("version", 1)
                    .put("tracks", entries)
                    .put("selected", selected.coerceIn(0, (tracks.size - 1).coerceAtLeast(0)))
                    .put("masterVolume", mixMasterVolume.coerceIn(0f, 1f).toDouble())
                    .put("sampleRate", mixSampleRate)
                    .put("bitDepth", mixBitDepth)
                    .put("channels", mixChannels)
                    .put("soloTrack", soloTrackIndex)
                    .put("volume", volume.coerceIn(0f, 1f).toDouble())
                    .put("playbackSpeed", playbackSpeed.coerceIn(0.5f, 2f).toDouble())
                    .put("trimStart", trimStart.coerceAtLeast(0))
                    .put("trimEnd", trimEnd.coerceAtLeast(0))
                    .put("loopTrim", loopTrim)
                context.contentResolver.openOutputStream(target, "wt")?.bufferedWriter(Charsets.UTF_8)?.use { it.write(project.toString(2)) }
                    ?: error("Не удалось открыть файл для записи")
                "Аудиопроект сохранён (${tracks.size} дорожек)"
            }.getOrElse { "Не удалось сохранить проект: ${it.message ?: "ошибка файла"}" }
        }
    }
    val openProjectPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { target ->
        if (target != null) {
            projectStatus = runCatching {
                val raw = context.contentResolver.openInputStream(target)?.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8_192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 1_048_576) { "Файл проекта слишком большой (максимум 1 МБ)" }
                        output.write(buffer, 0, count)
                    }
                    output.toString(Charsets.UTF_8.name())
                } ?: error("Не удалось прочитать файл проекта")
                val project = JSONObject(raw)
                require(project.optString("format") == "nexcut-audio-project") { "Это не проект NexCut Audio" }
                require(project.optInt("version", 0) == 1) { "Версия проекта не поддерживается" }
                val entries = project.optJSONArray("tracks") ?: JSONArray()
                require(entries.length() <= 64) { "В проекте больше 64 дорожек" }
                val loadedUris = mutableListOf<Uri>()
                val loadedGains = mutableListOf<Float>()
                val loadedMuted = mutableListOf<Boolean>()
                val loadedOffsets = mutableListOf<Int>()
                val loadedFadeIns = mutableListOf<Int>()
                val loadedFadeOuts = mutableListOf<Int>()
                var skipped = 0
                for (i in 0 until entries.length()) {
                    val item = entries.optJSONObject(i)
                    if (item == null) { skipped++; continue }
                    val uriText = item.optString("uri")
                    if (uriText.isBlank()) { skipped++; continue }
                    val uri = runCatching { Uri.parse(uriText) }.getOrNull()
                    if (uri == null) { skipped++; continue }
                    val readable = runCatching { context.contentResolver.openInputStream(uri)?.use { true } ?: false }.getOrDefault(false)
                    if (!readable) { skipped++; continue }
                    runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                    loadedUris += uri
                    loadedGains += item.optDouble("gain", 1.0).toFloat().coerceIn(0f, 1f)
                    loadedMuted += item.optBoolean("muted", false)
                    loadedOffsets += item.optInt("offsetMs", 0).coerceIn(0, 60_000)
                    loadedFadeIns += item.optInt("fadeInMs", 0).coerceIn(0, 5_000)
                    loadedFadeOuts += item.optInt("fadeOutMs", 0).coerceIn(0, 5_000)
                }
                mixExportJob?.cancel()
                mixGeneration += 1
                mixPlayers.forEach { runCatching { it.stop() }; runCatching { it.release() } }
                mixPlayers.clear()
                mixPreparing = false; mixPlaying = false; mixPreparedCount = 0; mixCompletedCount = 0
                runCatching { player.reset() }
                prepared = false; playing = false; previewingTrim = false
                tracks.clear(); tracks.addAll(loadedUris)
                loadedUris.forEach { Waveforms.request(context, it.toString()) }
                trackGains.clear(); trackGains.addAll(loadedGains)
                trackMuted.clear(); trackMuted.addAll(loadedMuted)
                trackOffsetsMs.clear(); trackOffsetsMs.addAll(loadedOffsets)
                trackFadeInMs.clear(); trackFadeInMs.addAll(loadedFadeIns)
                trackFadeOutMs.clear(); trackFadeOutMs.addAll(loadedFadeOuts)
                selected = project.optInt("selected", 0).coerceIn(0, (tracks.size - 1).coerceAtLeast(0))
                mixMasterVolume = project.optDouble("masterVolume", 1.0).toFloat().coerceIn(0f, 1f)
                mixSampleRate = if (project.optInt("sampleRate", 48_000) == 44_100) 44_100 else 48_000
                mixBitDepth = if (project.optInt("bitDepth", 16) == 24) 24 else 16
                mixChannels = if (project.optInt("channels", 2) == 1) 1 else 2
                soloTrackIndex = project.optInt("soloTrack", -1).takeIf { it in tracks.indices } ?: -1
                volume = project.optDouble("volume", 1.0).toFloat().coerceIn(0f, 1f)
                playbackSpeed = project.optDouble("playbackSpeed", 1.0).toFloat().coerceIn(0.5f, 2f)
                pendingProjectTrimStart = if (tracks.isNotEmpty()) project.optInt("trimStart", -1).coerceAtLeast(-1) else -1
                pendingProjectTrimEnd = if (tracks.isNotEmpty()) project.optInt("trimEnd", -1).coerceAtLeast(-1) else -1
                trimStart = pendingProjectTrimStart.coerceAtLeast(0)
                trimEnd = pendingProjectTrimEnd.coerceAtLeast(0)
                loopTrim = project.optBoolean("loopTrim", false)
                duration = 0; position = 0
                title = if (tracks.isEmpty()) "Аудиофайл не выбран" else audioDisplayName(context, tracks[selected], selected + 1)
                if (skipped == 0) "Аудиопроект открыт: ${tracks.size} дорожек"
                else "Проект открыт: ${tracks.size} дорожек, пропущено недоступных файлов: $skipped"
            }.getOrElse { "Не удалось открыть проект: ${it.message ?: "неверный файл"}" }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { files ->
        if (files.isNotEmpty()) {
            val existing = tracks.toSet()
            val uniqueFiles = files.distinct().filterNot { it in existing }
            val availableSlots = (64 - tracks.size).coerceAtLeast(0)
            val added = uniqueFiles.take(availableSlots)
            added.forEach { uri -> runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
            added.forEach { uri -> Waveforms.request(context, uri.toString()) }
            if (tracks.isEmpty()) selected = 0
            tracks.addAll(added)
            trackGains.addAll(List(added.size) { 1f })
            trackMuted.addAll(List(added.size) { false })
            trackOffsetsMs.addAll(List(added.size) { 0 })
            trackFadeInMs.addAll(List(added.size) { 0 })
            trackFadeOutMs.addAll(List(added.size) { 0 })
            mixStatus = when {
                uniqueFiles.size > added.size && availableSlots == 0 -> "Достигнут лимит: 64 дорожки"
                uniqueFiles.size > added.size -> "Добавлено ${added.size} дорожек; лимит — 64"
                added.isEmpty() -> "Выбранные файлы уже есть в списке"
                else -> "Добавлено дорожек: ${added.size}"
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { player.stop() }
            player.release()
            if (latestRecording) runCatching { latestRecorder?.stop() }
            runCatching { latestRecorder?.release() }
            mixPlayers.forEach { runCatching { it.stop() }; runCatching { it.release() } }
            mixPlayers.clear()
            mixExportJob?.cancel()
        }
    }
    LaunchedEffect(tracks.toList(), selected) {
        if (tracks.isEmpty()) return@LaunchedEffect
        Waveforms.request(context, tracks[selected].toString())
        prepared = false
        playing = false
        previewingTrim = false
        failure = null
        position = 0
        try {
            player.reset()
            player.setDataSource(context, tracks[selected])
            player.setOnPreparedListener {
                duration = it.duration.coerceAtLeast(0)
                val loadedStart = pendingProjectTrimStart
                val loadedEnd = pendingProjectTrimEnd
                if (loadedStart >= 0 && loadedEnd >= 0) {
                    val safeStart = loadedStart.coerceIn(0, duration)
                    val safeEnd = loadedEnd.coerceIn(safeStart, duration)
                    if (safeEnd - safeStart >= 250) { trimStart = safeStart; trimEnd = safeEnd }
                    else { trimStart = 0; trimEnd = duration }
                    pendingProjectTrimStart = -1
                    pendingProjectTrimEnd = -1
                } else {
                    trimStart = 0
                    trimEnd = duration
                }
                exportStatus = null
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
    LaunchedEffect(playing, prepared, previewingTrim, trimEnd, trimStart) {
        while (playing && prepared) {
            position = runCatching { player.currentPosition }.getOrDefault(position)
            if (previewingTrim && position >= trimEnd) {
                position = trimStart
                runCatching { player.seekTo(trimStart) }
                if (loopTrim) {
                    delay(40)
                } else {
                    runCatching { player.pause() }
                    playing = false
                    previewingTrim = false
                    break
                }
            }
            delay(100)
        }
    }
    LaunchedEffect(volume, prepared) { if (prepared) player.setVolume(volume, volume) }
    LaunchedEffect(playbackSpeed, prepared) {
        if (prepared && android.os.Build.VERSION.SDK_INT >= 23) {
            runCatching { player.setPlaybackParams(player.playbackParams.setSpeed(playbackSpeed)) }
        }
    }

    Column(Modifier.fillMaxSize().background(Am.HomeBg)) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Назад") }
            Text("NexCut Audio", Modifier.weight(1f).padding(start = 12.dp), color = Am.HomeInk, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Button(onClick = {
                if (recording) {
                    val file = recordingFile
                    runCatching { recorder?.stop() }
                        .onSuccess {
                            recorder?.release()
                            recorder = null
                            recording = false
                            recordPaused = false
                            if (file != null && file.exists() && file.length() > 0L && tracks.size < 64) {
                                val recordedUri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                                tracks.add(recordedUri)
                                Waveforms.request(context, recordedUri.toString())
                                trackGains.add(1f)
                                trackMuted.add(false)
                                trackOffsetsMs.add(0)
                                trackFadeInMs.add(0)
                                trackFadeOutMs.add(0)
                                selected = tracks.lastIndex
                                recordStatus = "Запись добавлена в список аудио"
                            } else if (file != null && file.exists() && file.length() > 0L) {
                                recordStatus = "Запись сохранена, но список уже содержит 64 дорожки"
                            } else {
                                recordStatus = "Запись не содержит данных"
                            }
                        }
                        .onFailure {
                            recorder?.release()
                            recorder = null
                            recording = false
                            recordPaused = false
                            recordStatus = "Не удалось завершить запись: ${it.message ?: "ошибка файла"}"
                        }
                } else if (ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    startRecording()
                } else {
                    recordPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = if (recording) Am.Card else Am.Navy, contentColor = if (recording) Am.HomeInk else Am.OnNavy)) { Text(if (recording) "Стоп" else "Запись") }
            Button(onClick = { picker.launch(arrayOf("audio/*")) }, colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy)) { Text("Добавить") }
        }
        recordStatus?.let { Text(it, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), color = Am.HomeMid, fontSize = 12.sp) }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { openProjectPicker.launch(arrayOf("application/json", "text/json", "*/*")) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Открыть проект") }
            Button(onClick = { saveProjectPicker.launch("NexCut-Audio.ncaudio.json") }, enabled = tracks.isNotEmpty() && !mixExporting, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy)) { Text("Сохранить проект") }
        }
        projectStatus?.let { Text(it, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp), color = Am.HomeMid, fontSize = 12.sp) }
        Text("Проект сохраняет настройки и ссылки на исходные файлы; сами аудиофайлы не копируются.", Modifier.fillMaxWidth().padding(horizontal = 16.dp), color = Am.HomeMid, fontSize = 10.sp)

        if (recording) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                Button(
                    onClick = {
                        runCatching {
                            if (recordPaused) recorder?.resume() else recorder?.pause()
                            recordPaused = !recordPaused
                            recordStatus = if (recordPaused) "Запись приостановлена" else "Идёт запись…"
                        }.onFailure { recordStatus = "Не удалось изменить состояние записи" }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                ) { Text(if (recordPaused) "Продолжить запись" else "Пауза записи") }
            }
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
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("ПЛЕЕР", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text(title, color = Am.HomeInk, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Box(Modifier.fillMaxWidth().height(120.dp).clip(RoundedCornerShape(14.dp)).background(Am.Card), contentAlignment = Alignment.Center) {
                    val peaks = Waveforms.peaks(tracks[selected].toString())
                    if (peaks == null || peaks.data.isEmpty()) {
                        Text(if (prepared) "Анализ волновой формы…" else "Подготовка аудио…", color = Am.HomeMid, fontSize = 12.sp)
                    } else {
                        Canvas(
                            Modifier.fillMaxSize()
                                .padding(horizontal = 8.dp, vertical = 10.dp)
                                .pointerInput(duration, prepared) {
                                    detectTapGestures { tap ->
                                        if (prepared && duration > 0 && size.width > 0) {
                                            val target = (tap.x / size.width * duration).toInt().coerceIn(0, duration)
                                            position = target
                                            player.seekTo(target)
                                        }
                                    }
                                },
                        ) {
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
                                val startX = size.width * trimStart.toFloat() / duration
                                val endX = size.width * trimEnd.toFloat() / duration
                                drawLine(Am.HomeAccent.copy(alpha = 0.8f), Offset(startX, 0f), Offset(startX, size.height), strokeWidth = 2.dp.toPx())
                                drawLine(Am.HomeAccent.copy(alpha = 0.8f), Offset(endX, 0f), Offset(endX, size.height), strokeWidth = 2.dp.toPx())
                                val x = size.width * position.toFloat() / duration
                                drawLine(Color.White.copy(alpha = 0.9f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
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
                            if (playing) { player.pause(); playing = false; previewingTrim = false }
                            else { previewingTrim = false; player.start(); playing = true }
                        }
                    }, enabled = prepared) { Text(if (playing) "Пауза" else "Воспроизвести") }
                    Spacer(Modifier.size(12.dp))
                    Button(onClick = { if (prepared) player.seekTo((position + 10000).coerceAtMost(duration)) }, enabled = prepared) { Text("+10") }
                }
                Text("Громкость: ${(volume * 100).toInt()}%", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = volume, onValueChange = { volume = it }, valueRange = 0f..1f)
                Text("Скорость воспроизведения: ${"%.2f".format(java.util.Locale.ROOT, playbackSpeed)}×", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = playbackSpeed, onValueChange = { playbackSpeed = it }, valueRange = 0.5f..2f, steps = 29, enabled = prepared && android.os.Build.VERSION.SDK_INT >= 23)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("СВЕДЕНИЕ ДОРОЖЕК", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = {
                            val muteAll = tracks.indices.any { trackMuted.getOrNull(it) != true }
                            tracks.indices.forEach { index ->
                                if (index in trackMuted.indices) trackMuted[index] = muteAll
                                val soloedOut = soloTrackIndex >= 0 && soloTrackIndex != index
                                val gain = if (muteAll || soloedOut) 0f else trackGains.getOrElse(index) { 1f } * mixMasterVolume
                                mixPlayers.getOrNull(index)?.let { active -> runCatching { active.setVolume(gain, gain) } }
                            }
                        },
                        enabled = tracks.isNotEmpty() && !mixPreparing,
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                    ) { Text(if (tracks.isNotEmpty() && tracks.indices.all { trackMuted.getOrNull(it) == true }) "Включить все" else "Без звука все") }
                }
                Text("Общая громкость сведения: ${(mixMasterVolume * 100).toInt()}%", color = Am.HomeInk, fontSize = 12.sp)
                Slider(
                    value = mixMasterVolume,
                    onValueChange = { master ->
                        mixMasterVolume = master
                        mixPlayers.forEachIndexed { index, active ->
                            val gain = if (trackMuted.getOrNull(index) == true || (soloTrackIndex >= 0 && soloTrackIndex != index)) 0f else trackGains.getOrElse(index) { 1f }
                            runCatching { active.setVolume(gain * master, gain * master) }
                        }
                    },
                    valueRange = 0f..1f,
                    enabled = tracks.isNotEmpty(),
                )
                Text("Одновременное прослушивание всех добавленных файлов. Громкость каждой дорожки настраивается отдельно.", color = Am.HomeMid, fontSize = 12.sp)
                Text("Формат WAV", color = Am.HomeInk, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { mixSampleRate = 44_100 },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mixSampleRate == 44_100) Am.Navy else Am.Card,
                            contentColor = if (mixSampleRate == 44_100) Am.OnNavy else Am.HomeInk,
                        ),
                    ) { Text("44,1 кГц") }
                    Button(
                        onClick = { mixSampleRate = 48_000 },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mixSampleRate == 48_000) Am.Navy else Am.Card,
                            contentColor = if (mixSampleRate == 48_000) Am.OnNavy else Am.HomeInk,
                        ),
                    ) { Text("48 кГц") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { mixBitDepth = 16 },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mixBitDepth == 16) Am.Navy else Am.Card,
                            contentColor = if (mixBitDepth == 16) Am.OnNavy else Am.HomeInk,
                        ),
                    ) { Text("16 бит") }
                    Button(
                        onClick = { mixBitDepth = 24 },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mixBitDepth == 24) Am.Navy else Am.Card,
                            contentColor = if (mixBitDepth == 24) Am.OnNavy else Am.HomeInk,
                        ),
                    ) { Text("24 бит") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { mixChannels = 1 },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mixChannels == 1) Am.Navy else Am.Card,
                            contentColor = if (mixChannels == 1) Am.OnNavy else Am.HomeInk,
                        ),
                    ) { Text("Моно") }
                    Button(
                        onClick = { mixChannels = 2 },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (mixChannels == 2) Am.Navy else Am.Card,
                            contentColor = if (mixChannels == 2) Am.OnNavy else Am.HomeInk,
                        ),
                    ) { Text("Стерео") }
                }
                Button(
                    onClick = {
                        if (mixExporting) mixExportJob?.cancel()
                        else mixExportPicker.launch("NexCut-Audio-Mix.wav")
                    },
                    enabled = mixExporting || (tracks.isNotEmpty() && !mixPreparing),
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy),
                ) { Text(if (mixExporting) "Отменить экспорт микса" else "Экспортировать общий микс · WAV") }
                mixExportStatus?.let { Text(it, color = Am.HomeMid, fontSize = 12.sp) }
                if (mixExporting) {
                    LinearProgressIndicator(
                        progress = { mixExportProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = Am.Navy,
                        trackColor = Am.Card,
                    )
                    Text("Готово: ${(mixExportProgress * 100).toInt()}%", color = Am.HomeMid, fontSize = 11.sp)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (playing && prepared) { runCatching { player.pause() }; playing = false; previewingTrim = false }
                            mixGeneration += 1
                            val generation = mixGeneration
                            mixPlayers.forEach { runCatching { it.release() } }
                            mixPlayers.clear()
                            mixPreparedCount = 0
                            mixCompletedCount = 0
                            mixPlaying = false
                            mixPreparing = true
                            mixStatus = "Подготовка дорожек к одновременному воспроизведению…"
                            val sources = tracks.toList()
                            val gains = trackGains.toList()
                            if (sources.isEmpty()) {
                                mixPreparing = false
                                mixStatus = "Добавьте аудиофайлы"
                            } else {
                                try {
                                    sources.forEachIndexed { index, uri ->
                                        val layer = MediaPlayer()
                                        mixPlayers.add(layer)
                                        layer.setOnPreparedListener { ready ->
                                            if (generation != mixGeneration) return@setOnPreparedListener
                                            val gain = (if (trackMuted.getOrNull(index) == true || (soloTrackIndex >= 0 && soloTrackIndex != index)) 0f else gains.getOrElse(index) { 1f }) * mixMasterVolume
                                            ready.setVolume(gain, gain)
                                            mixPreparedCount += 1
                                            if (mixPreparedCount == sources.size && generation == mixGeneration) {
                                                mixPreparing = false
                                                mixPlaying = true
                                                mixStatus = "Все дорожки воспроизводятся с заданными задержками"
                                                val offsets = trackOffsetsMs.toList()
                                                mixPlayers.forEachIndexed { playerIndex, active ->
                                                    scope.launch {
                                                        val waitMs = offsets.getOrElse(playerIndex) { 0 }.coerceAtLeast(0)
                                                        if (waitMs > 0) delay(waitMs.toLong())
                                                        if (generation != mixGeneration || !mixPlaying) return@launch
                                                        runCatching { active.start() }
                                                        while (generation == mixGeneration && mixPlaying) {
                                                            if (!runCatching { active.isPlaying }.getOrDefault(false)) break
                                                            val currentMs = runCatching { active.currentPosition }.getOrDefault(0)
                                                            val lengthMs = runCatching { active.duration }.getOrDefault(0)
                                                            val isMuted = trackMuted.getOrNull(playerIndex) == true
                                                            val isSoloedOut = soloTrackIndex >= 0 && soloTrackIndex != playerIndex
                                                            val baseGain = if (isMuted || isSoloedOut) 0f
                                                                else trackGains.getOrElse(playerIndex) { 1f } * mixMasterVolume
                                                            val fade = audioFadeMultiplier(
                                                                currentMs,
                                                                lengthMs,
                                                                trackFadeInMs.getOrElse(playerIndex) { 0 },
                                                                trackFadeOutMs.getOrElse(playerIndex) { 0 },
                                                            )
                                                            val effective = (baseGain * fade).coerceIn(0f, 1f)
                                                            runCatching { active.setVolume(effective, effective) }
                                                            delay(40)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        layer.setOnCompletionListener {
                                            if (generation == mixGeneration) {
                                                mixCompletedCount += 1
                                                if (mixCompletedCount >= sources.size) {
                                                    mixPlaying = false
                                                    mixStatus = "Все дорожки завершены"
                                                } else mixStatus = "Завершено дорожек: $mixCompletedCount из ${sources.size}"
                                            }
                                        }
                                        layer.setOnErrorListener { _, what, extra ->
                                            if (generation == mixGeneration) {
                                                mixGeneration += 1
                                                mixPlayers.forEach { runCatching { it.release() } }
                                                mixPlayers.clear()
                                                mixPreparing = false
                                                mixPlaying = false
                                                mixStatus = "Ошибка сведения дорожек ($what/$extra)"
                                            }
                                            true
                                        }
                                        layer.setDataSource(context, uri)
                                    }
                                    mixPlayers.forEach { it.prepareAsync() }
                                } catch (error: Throwable) {
                                    mixGeneration += 1
                                    mixPlayers.forEach { runCatching { it.release() } }
                                    mixPlayers.clear()
                                    mixPreparing = false
                                    mixPlaying = false
                                    mixStatus = "Не удалось запустить сведение: ${error.message ?: "ошибка аудио"}"
                                }
                            }
                        },
                        enabled = tracks.isNotEmpty() && !mixPreparing,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy),
                    ) { Text(if (mixPreparing) "Подготовка…" else "Слушать все вместе") }
                    Button(
                        onClick = {
                            mixGeneration += 1
                            mixPlayers.forEach { runCatching { it.release() } }
                            mixPlayers.clear()
                            mixPreparedCount = 0
                            mixCompletedCount = 0
                            mixPlaying = false
                            mixPreparing = false
                            mixStatus = "Прослушивание сведения остановлено"
                        },
                        enabled = mixPlaying || mixPreparing,
                        modifier = Modifier.weight(1f),
                    ) { Text("Стоп") }
                }
                mixStatus?.let { Text(it, color = Am.HomeMid, fontSize = 12.sp) }
                Text("ОБРЕЗКА ФРАГМЕНТА", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Text("Начало: ${time(trimStart)}", color = Am.HomeInk, fontSize = 12.sp)
                Slider(value = trimStart.toFloat().coerceIn(0f, trimEnd.coerceAtLeast(1).toFloat()), onValueChange = { trimStart = it.toInt().coerceAtMost((trimEnd - 250).coerceAtLeast(0)) }, valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = prepared && duration > 0)
                Text("Конец: ${time(trimEnd)}", color = Am.HomeInk, fontSize = 12.sp)
                Slider(value = trimEnd.toFloat().coerceIn(trimStart.toFloat(), duration.coerceAtLeast(1).toFloat()), onValueChange = { trimEnd = it.toInt().coerceAtLeast(trimStart + 250).coerceAtMost(duration) }, valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = prepared && duration > 0)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (prepared) {
                                trimStart = position.coerceIn(0, (trimEnd - 250).coerceAtLeast(0))
                                previewingTrim = false
                            }
                        },
                        enabled = prepared && duration >= 250 && position < trimEnd,
                        modifier = Modifier.weight(1f),
                    ) { Text("Начало здесь") }
                    Button(
                        onClick = {
                            if (prepared) {
                                trimEnd = position.coerceIn((trimStart + 250).coerceAtMost(duration), duration)
                                previewingTrim = false
                            }
                        },
                        enabled = prepared && duration >= 250 && position > trimStart,
                        modifier = Modifier.weight(1f),
                    ) { Text("Конец здесь") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Button(
                        onClick = {
                            trimStart = 0
                            trimEnd = duration
                            previewingTrim = false
                            exportStatus = "Диапазон обрезки сброшен"
                        },
                        enabled = prepared && (trimStart != 0 || trimEnd != duration),
                    ) { Text("Сбросить границы") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (prepared && trimEnd - trimStart >= 250) {
                                previewingTrim = true
                                position = trimStart
                                player.seekTo(trimStart)
                                player.start()
                                playing = true
                            }
                        },
                        enabled = prepared && trimEnd - trimStart >= 250,
                        modifier = Modifier.weight(1f),
                    ) { Text("Прослушать фрагмент") }
                    Button(
                        onClick = { loopTrim = !loopTrim },
                        enabled = prepared && trimEnd - trimStart >= 250,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (loopTrim) Am.Navy else Am.Card,
                            contentColor = if (loopTrim) Am.OnNavy else Am.HomeInk,
                        ),
                    ) { Text(if (loopTrim) "Повтор: вкл." else "Повтор") }
                    Button(
                        onClick = { exportPicker.launch("NexCut-Audio-trim.m4a") },
                        enabled = prepared && trimEnd - trimStart >= 250,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy),
                    ) { Text("Экспортировать") }
                }
                Button(
                    onClick = {
                        val source = tracks.getOrNull(selected) ?: return@Button
                        scope.launch {
                            exportStatus = "Подготовка фрагмента для передачи…"
                            runCatching {
                                val shared = withContext(Dispatchers.IO) {
                                    createNexCutShareUri(context, "Audio-trim.m4a") { file ->
                                        file.createNewFile()
                                        exportAudioSegment(context, source, Uri.fromFile(file), trimStart, trimEnd)
                                    }
                                }
                                handoffToNexCut(context, shared, "audio/mp4")
                                exportStatus = "Обрезанный фрагмент передан в NexCut Video"
                            }.onFailure { exportStatus = it.message ?: "Не удалось передать фрагмент" }
                        }
                    },
                    enabled = prepared && trimEnd - trimStart >= 250,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                ) { Text("Передать фрагмент в Video") }
                exportStatus?.let { Text(it, color = Am.HomeMid, fontSize = 12.sp) }
                failure?.let { Text(it, color = Am.HomeMid, fontSize = 12.sp) }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("ДОБАВЛЕННЫЕ ФАЙЛЫ", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Button(
                        onClick = {
                            mixExportJob?.cancel()
                            mixGeneration += 1
                            mixPlayers.forEach { runCatching { it.stop() }; runCatching { it.release() } }
                            mixPlayers.clear()
                            mixPreparing = false
                            mixPlaying = false
                            mixPreparedCount = 0
                            mixCompletedCount = 0
                            runCatching { player.reset() }
                            prepared = false
                            playing = false
                            previewingTrim = false
                            tracks.clear()
                            trackGains.clear()
                            trackMuted.clear()
                            trackOffsetsMs.clear()
                            trackFadeInMs.clear()
                            trackFadeOutMs.clear()
                            soloTrackIndex = -1
                            pendingProjectTrimStart = -1
                            pendingProjectTrimEnd = -1
                            selected = 0
                            duration = 0
                            position = 0
                            title = "Аудиофайл не выбран"
                            mixStatus = "Список дорожек очищен; исходные файлы не удалены"
                        },
                        enabled = tracks.isNotEmpty() && !mixExporting && !mixPreparing,
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeMid),
                    ) { Text("Очистить") }
                }
                tracks.forEachIndexed { index, uri ->
                    Column(Modifier.fillMaxWidth()) {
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
                                if (tracks.size < 64 && index in tracks.indices) {
                                    tracks.add(index + 1, uri)
                                    trackGains.add(index + 1, trackGains.getOrElse(index) { 1f })
                                    trackMuted.add(index + 1, trackMuted.getOrElse(index) { false })
                                    trackOffsetsMs.add(index + 1, trackOffsetsMs.getOrElse(index) { 0 })
                                    trackFadeInMs.add(index + 1, trackFadeInMs.getOrElse(index) { 0 })
                                    trackFadeOutMs.add(index + 1, trackFadeOutMs.getOrElse(index) { 0 })
                                    selected = index + 1
                                    mixStatus = "Дорожка продублирована"
                                }
                            },
                            enabled = tracks.size < 64 && !mixPlaying && !mixPreparing,
                            colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                        ) { Text("Копия") }
                        Button(
                            onClick = {
                                if (index > 0) {
                                    val item = tracks.removeAt(index)
                                    tracks.add(index - 1, item)
                                    val gain = trackGains.removeAt(index)
                                    trackGains.add(index - 1, gain)
                                    val muted = trackMuted.removeAt(index)
                                    trackMuted.add(index - 1, muted)
                                    val offset = trackOffsetsMs.removeAt(index)
                                    trackOffsetsMs.add(index - 1, offset)
                                    val fadeIn = trackFadeInMs.removeAt(index)
                                    trackFadeInMs.add(index - 1, fadeIn)
                                    val fadeOut = trackFadeOutMs.removeAt(index)
                                    trackFadeOutMs.add(index - 1, fadeOut)
                                    remapSoloTrack(index, index - 1)
                                    when (selected) {
                                        index -> selected = index - 1
                                        index - 1 -> selected = index
                                    }
                                }
                            },
                            enabled = index > 0 && !mixPlaying && !mixPreparing,
                            colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                        ) { Text("↑") }
                        Button(
                            onClick = {
                                if (index < tracks.lastIndex) {
                                    val item = tracks.removeAt(index)
                                    tracks.add(index + 1, item)
                                    val gain = trackGains.removeAt(index)
                                    trackGains.add(index + 1, gain)
                                    val muted = trackMuted.removeAt(index)
                                    trackMuted.add(index + 1, muted)
                                    val offset = trackOffsetsMs.removeAt(index)
                                    trackOffsetsMs.add(index + 1, offset)
                                    val fadeIn = trackFadeInMs.removeAt(index)
                                    trackFadeInMs.add(index + 1, fadeIn)
                                    val fadeOut = trackFadeOutMs.removeAt(index)
                                    trackFadeOutMs.add(index + 1, fadeOut)
                                    remapSoloTrack(index, index + 1)
                                    when (selected) {
                                        index -> selected = index + 1
                                        index + 1 -> selected = index
                                    }
                                }
                            },
                            enabled = index < tracks.lastIndex && !mixPlaying && !mixPreparing,
                            colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                        ) { Text("↓") }
                        Button(
                            onClick = {
                                val wasCurrent = index == selected
                                tracks.removeAt(index)
                                trackGains.removeAt(index)
                                trackMuted.removeAt(index)
                                trackOffsetsMs.removeAt(index)
                                trackFadeInMs.removeAt(index)
                                trackFadeOutMs.removeAt(index)
                                soloTrackIndex = when {
                                    soloTrackIndex == index -> -1
                                    soloTrackIndex > index -> soloTrackIndex - 1
                                    else -> soloTrackIndex
                                }
                                when {
                                    tracks.isEmpty() -> {
                                        selected = 0
                                        pendingProjectTrimStart = -1
                                        pendingProjectTrimEnd = -1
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
                            enabled = !mixPlaying && !mixPreparing,
                            colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeMid),
                        ) { Text("Убрать") }
                    }
                    val trackPeaks = Waveforms.peaks(uri.toString())
                    Box(Modifier.fillMaxWidth().height(42.dp).clip(RoundedCornerShape(8.dp)).background(Am.Card), contentAlignment = Alignment.Center) {
                        if (trackPeaks == null || trackPeaks.data.isEmpty()) {
                            Text("Подготовка волновой формы…", color = Am.HomeMid, fontSize = 10.sp)
                        } else {
                            Canvas(Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 5.dp)) {
                                val bars = minOf(240, size.width.toInt().coerceAtLeast(1))
                                val center = size.height / 2f
                                val inset = 2.dp.toPx()
                                val amplitudeRoom = (center - inset).coerceAtLeast(inset)
                                for (bar in 0 until bars) {
                                    val sample = ((bar.toFloat() / bars) * trackPeaks.data.size).toInt().coerceIn(0, trackPeaks.data.lastIndex)
                                    val amplitude = (trackPeaks.data[sample].toInt() and 0xFF) / 255f
                                    val x = (bar + 0.5f) * size.width / bars
                                    val half = inset + amplitude * amplitudeRoom
                                    drawLine(if (index == selected) Am.HomeAccent else Am.Navy, Offset(x, center - half), Offset(x, center + half), strokeWidth = 2.dp.toPx())
                                }
                                if (index == selected && duration > 0) {
                                    val x = size.width * position.toFloat().coerceIn(0f, duration.toFloat()) / duration
                                    drawLine(Am.HomeInk.copy(alpha = 0.95f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Громкость дорожки: ${(trackGains.getOrElse(index) { 1f } * 100).toInt()}%", color = Am.HomeMid, fontSize = 11.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = {
                                    soloTrackIndex = if (soloTrackIndex == index) -1 else index
                                    mixPlayers.forEachIndexed { playerIndex, active ->
                                        val muted = trackMuted.getOrNull(playerIndex) == true
                                        val soloedOut = soloTrackIndex >= 0 && soloTrackIndex != playerIndex
                                        val gain = if (muted || soloedOut) 0f else trackGains.getOrElse(playerIndex) { 1f } * mixMasterVolume
                                        runCatching { active.setVolume(gain, gain) }
                                    }
                                },
                                enabled = !mixPreparing,
                                colors = ButtonDefaults.buttonColors(containerColor = if (soloTrackIndex == index) Am.Navy else Am.Card, contentColor = if (soloTrackIndex == index) Am.OnNavy else Am.HomeInk),
                            ) { Text(if (soloTrackIndex == index) "Соло ✓" else "Соло") }
                            Button(onClick = {
                                val muted = trackMuted.getOrNull(index) == true
                                if (index in trackMuted.indices) trackMuted[index] = !muted
                                val soloedOut = soloTrackIndex >= 0 && soloTrackIndex != index
                                val effectiveGain = if (!muted || soloedOut) 0f else trackGains.getOrElse(index) { 1f } * mixMasterVolume
                                mixPlayers.getOrNull(index)?.setVolume(effectiveGain, effectiveGain)
                            }, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) {
                                Text(if (trackMuted.getOrNull(index) == true) "Включить" else "Без звука")
                            }
                            Button(
                                onClick = {
                                    if (index in trackGains.indices) trackGains[index] = 1f
                                    if (index in trackMuted.indices) trackMuted[index] = false
                                    if (index in trackOffsetsMs.indices) trackOffsetsMs[index] = 0
                                    if (index in trackFadeInMs.indices) trackFadeInMs[index] = 0
                                    if (index in trackFadeOutMs.indices) trackFadeOutMs[index] = 0
                                    if (soloTrackIndex == index) soloTrackIndex = -1
                                    mixPlayers.forEachIndexed { playerIndex, active ->
                                        val muted = trackMuted.getOrNull(playerIndex) == true
                                        val soloedOut = soloTrackIndex >= 0 && soloTrackIndex != playerIndex
                                        val effective = if (muted || soloedOut) 0f
                                            else trackGains.getOrElse(playerIndex) { 1f } * mixMasterVolume
                                        runCatching { active.setVolume(effective, effective) }
                                    }
                                },
                                enabled = !mixPreparing && !mixPlaying,
                                colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                            ) { Text("Сброс") }
                        }
                    }
                    Slider(
                        value = trackGains.getOrElse(index) { 1f },
                        onValueChange = { gain ->
                            if (index in trackGains.indices) {
                                trackGains[index] = gain
                                val effectiveGain = (if (trackMuted.getOrNull(index) == true || (soloTrackIndex >= 0 && soloTrackIndex != index)) 0f else gain) * mixMasterVolume
                                mixPlayers.getOrNull(index)?.setVolume(effectiveGain, effectiveGain)
                            }
                        },
                        valueRange = 0f..1f,
                    )
                    Text("Задержка старта: ${time(trackOffsetsMs.getOrElse(index) { 0 })}", color = Am.HomeMid, fontSize = 11.sp)
                    Slider(
                        value = trackOffsetsMs.getOrElse(index) { 0 }.toFloat(),
                        onValueChange = { offset -> if (index in trackOffsetsMs.indices) trackOffsetsMs[index] = offset.toInt() },
                        valueRange = 0f..60_000f,
                        steps = 59,
                        enabled = !mixPlaying && !mixPreparing,
                    )
                    Text("Плавное появление: ${time(trackFadeInMs.getOrElse(index) { 0 })}", color = Am.HomeMid, fontSize = 11.sp)
                    Slider(
                        value = trackFadeInMs.getOrElse(index) { 0 }.toFloat(),
                        onValueChange = { value -> if (index in trackFadeInMs.indices) trackFadeInMs[index] = value.toInt() },
                        valueRange = 0f..5_000f,
                        steps = 49,
                        enabled = !mixPlaying && !mixPreparing,
                    )
                    Text("Плавное затухание: ${time(trackFadeOutMs.getOrElse(index) { 0 })}", color = Am.HomeMid, fontSize = 11.sp)
                    Slider(
                        value = trackFadeOutMs.getOrElse(index) { 0 }.toFloat(),
                        onValueChange = { value -> if (index in trackFadeOutMs.indices) trackFadeOutMs[index] = value.toInt() },
                        valueRange = 0f..5_000f,
                        steps = 49,
                        enabled = !mixPlaying && !mixPreparing,
                    )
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

private fun exportAudioSegment(
    context: android.content.Context,
    source: Uri,
    target: Uri,
    startMs: Int,
    endMs: Int,
) {
    require(endMs > startMs) { "Некорректный диапазон обрезки" }
    val extractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    var started = false
    try {
        extractor.setDataSource(context, source, null)
        val audioTrack = (0 until extractor.trackCount).firstOrNull {
            extractor.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true
        } ?: throw IllegalArgumentException("В файле не найдена аудиодорожка")
        val format = extractor.getTrackFormat(audioTrack)
        extractor.selectTrack(audioTrack)
        val pfd = context.contentResolver.openFileDescriptor(target, "w")
            ?: throw IllegalStateException("Не удалось создать файл")
        pfd.use { descriptor ->
            val activeMuxer = MediaMuxer(descriptor.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = activeMuxer
            try {
                val outputTrack = activeMuxer.addTrack(format)
                activeMuxer.start()
                started = true
                val buffer = java.nio.ByteBuffer.allocate(1024 * 1024)
                val info = MediaCodec.BufferInfo()
                val startUs = startMs.coerceAtLeast(0).toLong() * 1000L
                val endUs = endMs.toLong() * 1000L
                var writtenSamples = 0
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
                while (true) {
                    buffer.clear()
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    val sampleTime = extractor.sampleTime
                    if (sampleTime < 0 || sampleTime > endUs) break
                    if (sampleTime >= startUs) {
                        info.set(0, size, (sampleTime - startUs).coerceAtLeast(0L), extractor.sampleFlags)
                        activeMuxer.writeSampleData(outputTrack, buffer, info)
                        writtenSamples += 1
                    }
                    if (!extractor.advance()) break
                }
                check(writtenSamples > 0) { "В выбранном диапазоне нет аудиоданных" }
            } finally {
                if (started) runCatching { muxer?.stop() }
                runCatching { muxer?.release() }
                muxer = null
                started = false
            }
        }
    } finally {
        if (started) runCatching { muxer?.stop() }
        runCatching { muxer?.release() }
        runCatching { extractor.release() }
    }
}

@Suppress("DEPRECATION")
private fun createAudioRecorder(context: android.content.Context): MediaRecorder =
    if (android.os.Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
 
private fun audioFadeMultiplier(positionMs: Int, durationMs: Int, fadeInMs: Int, fadeOutMs: Int): Float {
    val duration = durationMs.coerceAtLeast(0)
    if (duration == 0) return 1f
    val fadeIn = fadeInMs.coerceIn(0, duration)
    val fadeOut = fadeOutMs.coerceIn(0, (duration - fadeIn).coerceAtLeast(0))
    val fadeInFactor = if (fadeIn > 0) positionMs.toFloat() / fadeIn else 1f
    val fadeOutFactor = if (fadeOut > 0) (duration - positionMs).toFloat() / fadeOut else 1f
    return minOf(fadeInFactor, fadeOutFactor, 1f).coerceIn(0f, 1f)
}

private fun audioGainNode(gain: Float, fadeInMs: Int, fadeOutMs: Int, durationMs: Int): XmlNode {
    val duration = durationMs.coerceAtLeast(1)
    val fadeIn = fadeInMs.coerceIn(0, duration)
    val fadeOut = fadeOutMs.coerceIn(0, (duration - fadeIn).coerceAtLeast(0))
    val inPoint = fadeIn.toFloat() / duration
    val outPoint = (duration - fadeOut).toFloat() / duration
    val keys = mutableListOf<XmlNode>()
    fun key(at: Float, value: Float) {
        keys += XmlNode(
            "kf",
            mapOf(
                "t" to String.format(java.util.Locale.US, "%.6f", at.coerceIn(0f, 1f)),
                "v" to value.toString(),
            ),
        )
    }
    if (fadeIn > 0) key(0f, 0f)
    if (fadeIn > 0 || fadeOut > 0) key(inPoint, gain)
    if (fadeOut > 0) {
        if (outPoint > inPoint + 0.000001f) key(outPoint, gain)
        key(1f, 0f)
    }
    return XmlNode("gain", mapOf("value" to gain.toString()), keys)
}

private fun audioDurationMs(context: android.content.Context, uri: Uri): Int {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(context, uri, null)
        (0 until extractor.trackCount).mapNotNull { index ->
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(android.media.MediaFormat.KEY_MIME)
            if (mime?.startsWith("audio/") == true && format.containsKey(android.media.MediaFormat.KEY_DURATION)) {
                format.getLong(android.media.MediaFormat.KEY_DURATION).takeIf { it > 0L }
            } else null
        }.maxOrNull()?.div(1000L)?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
            ?: throw IllegalArgumentException("Не удалось определить длительность аудиофайла")
    } finally {
        extractor.release()
    }
}

private suspend fun exportAudioMix(
    context: android.content.Context,
    sources: List<Uri>,
    gains: List<Float>,
    muted: List<Boolean>,
    offsetsMs: List<Int>,
    fadeInsMs: List<Int>,
    fadeOutsMs: List<Int>,
    soloTrackIndex: Int,
    masterVolume: Float,
    sampleRate: Int,
    bitDepth: Int,
    channels: Int,
    target: Uri,
    onProgress: (Float) -> Unit,
) {
    require(sampleRate in setOf(44_100, 48_000)) { "Частота дискретизации не поддерживается" }
    require(bitDepth == 16 || bitDepth == 24) { "Разрядность WAV не поддерживается" }
    require(channels == 1 || channels == 2) { "Количество каналов WAV не поддерживается" }
    require(sources.isNotEmpty()) { "Добавьте хотя бы одну аудиодорожку" }
    val activeIndices = sources.indices.filter { index ->
        val soloedOut = soloTrackIndex >= 0 && soloTrackIndex != index
        val gain = (gains.getOrElse(index) { 1f } * masterVolume).coerceIn(0f, 1f)
        muted.getOrNull(index) != true && !soloedOut && gain > 0f
    }
    require(activeIndices.isNotEmpty()) { "Нет включённых дорожек для экспорта" }
    val durations = IntArray(sources.size)
    activeIndices.forEach { index -> durations[index] = audioDurationMs(context, sources[index]) }
    val totalMs = activeIndices.maxOf { index ->
        offsetsMs.getOrElse(index) { 0 }.coerceAtLeast(0).toLong() + durations[index].toLong()
    }.coerceAtMost(Int.MAX_VALUE.toLong())
    require(totalMs > 0L) { "Не удалось определить длительность микса" }
    val rate = sampleRate
    val bytesPerFrame = channels.toLong() * (bitDepth / 8)
    val totalFrames = totalMs * rate / 1000L
    val dataBytes = totalFrames * bytesPerFrame
    require(dataBytes <= 0xFFFFFFFFL - 36L) { "Микс слишком длинный для WAV; сократите дорожки" }
    var scene = Scene.create("NexCut Audio Mix", 1, 1, 30, android.graphics.Color.BLACK)
    sources.forEachIndexed { index, uri ->
        if (index in activeIndices) {
            val gain = (gains.getOrElse(index) { 1f } * masterVolume).coerceIn(0f, 1f)
            val layer = Layer(
                XmlNode(
                    "audio",
                    mapOf(
                        "id" to Layer.newId().toString(),
                        "src" to uri.toString(),
                        "startTime" to offsetsMs.getOrElse(index) { 0 }.coerceAtLeast(0).toString(),
                        "endTime" to (offsetsMs.getOrElse(index) { 0 }.coerceAtLeast(0).toLong() + durations[index].toLong()).coerceAtMost(Int.MAX_VALUE.toLong()).toString(),
                    ),
                    listOf(audioGainNode(gain, fadeInsMs.getOrElse(index) { 0 }, fadeOutsMs.getOrElse(index) { 0 }, durations[index])),
                ),
            )
            scene = scene.add(layer)
        }
    }
    val mixer = OfflineMix.of(context, scene, Resampler.HIGH, rate)
        ?: throw IllegalStateException("Нет дорожек, доступных для сведения")
    val descriptor = context.contentResolver.openFileDescriptor(target, "w")
    if (descriptor == null) {
        (mixer as? java.io.Closeable)?.close()
        throw IllegalStateException("Не удалось создать WAV-файл")
    }
    try {
        descriptor.use { pfd ->
            val output = java.io.FileOutputStream(pfd.fileDescriptor)
            output.write(wavHeader(rate, channels, bitDepth, dataBytes))
            var frame = 0L
            val blockFrames = 16_384L
            while (frame < totalFrames) {
                currentCoroutineContext().ensureActive()
                val next = minOf(totalFrames, frame + blockFrames)
                val fromUs = frame * 1_000_000L / rate
                val toUs = next * 1_000_000L / rate
                val bytes = if (bitDepth == 24) {
                    val floats = (mixer as? FloatMix)?.floats(fromUs, toUs)
                        ?: mixer(fromUs, toUs).let { pcm -> FloatArray(pcm.size) { pcm[it] / 32768f } }
                    pcm24(monoFloats(floats, channels))
                } else {
                    val pcm = mixer(fromUs, toUs)
                    val outputPcm = if (channels == 1) ShortArray(pcm.size / 2) { index ->
                        ((pcm[index * 2].toInt() + pcm[index * 2 + 1].toInt()) / 2).toShort()
                    } else pcm
                    pcm16(outputPcm)
                }
                output.write(bytes)
                frame = next
                onProgress((frame.toFloat() / totalFrames).coerceIn(0f, 1f))
            }
            output.flush()
            val unreadable = (mixer as? OfflineMix)?.unreadable.orEmpty()
            check(unreadable.isEmpty()) { "Не удалось декодировать ${unreadable.size} аудиодорожек" }
        }
    } catch (failure: Throwable) {
        runCatching { context.contentResolver.delete(target, null, null) }
        throw failure
    } finally {
        (mixer as? java.io.Closeable)?.close()
    }
}
