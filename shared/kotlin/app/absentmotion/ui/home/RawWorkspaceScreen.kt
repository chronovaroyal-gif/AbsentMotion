package app.absentmotion.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Matrix
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import app.absentmotion.platform.LocalContext
import app.absentmotion.ui.theme.Am
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import java.io.ByteArrayOutputStream
import com.homesoft.photo.libraw.LibRaw

private data class RawInfo(val bitmap: Bitmap?, val camera: String, val lens: String, val iso: String, val exposure: String, val aperture: String, val dimensions: String, val rawDecoded: Boolean, val warning: String?)

@Composable
internal fun RawWorkspaceScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var source by remember { mutableStateOf<android.net.Uri?>(null) }
    var sourceName by remember { mutableStateOf<String?>(null) }
    var showOriginalRaw by remember { mutableStateOf(false) }
    var exposure by remember { mutableStateOf(0f) }
    var contrast by remember { mutableStateOf(1f) }
    var saturation by remember { mutableStateOf(1f) }
    var temperature by remember { mutableStateOf(0f) }
    var tint by remember { mutableStateOf(0f) }
    var jpegQuality by remember { mutableStateOf(95f) }
    var status by remember { mutableStateOf<String?>(null) }
    var pendingJpeg by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPng by remember { mutableStateOf<ByteArray?>(null) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            source = uri
            showOriginalRaw = false
            sourceName = runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')
            exposure = 0f
            contrast = 1f
            saturation = 1f
            temperature = 0f
            tint = 0f
            status = null
            runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        }
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        val bytes = pendingJpeg
        if (uri != null && bytes != null) {
            scope.launch {
                status = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Не удалось создать файл")
                    }
                    "JPEG сохранён"
                }.getOrElse { it.message ?: "Ошибка сохранения" }
                pendingJpeg = null
            }
        } else {
            pendingJpeg = null
        }
    }
    val pngSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        val bytes = pendingPng
        if (uri != null && bytes != null) {
            scope.launch {
                status = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri, "w")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Не удалось создать PNG")
                    }
                    "PNG сохранён без потери качества"
                }.getOrElse { it.message ?: "Ошибка сохранения PNG" }
                pendingPng = null
            }
        } else {
            pendingPng = null
        }
    }
    val info by produceState<RawInfo?>(null, source) {
        value = null
        val uri = source ?: return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                val exif = context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) }
                val rawBitmap = context.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
                    LibRaw().use { raw ->
                        if (raw.openFd(descriptor.fd) == 0) {
                            raw.setQuality(3)
                            raw.setHalfSize(false)
                            raw.setOutputColorSpace(LibRaw.COLORSPACE_SRGB)
                            raw.setCameraWhiteBalance(true)
                            raw.setUseCameraMatrix(LibRaw.USE_CAMERA_MATRIX_DEFAULT)
                            raw.setFbddNoiseReduction(1)
                            if (raw.dcrawProcess() == 0) raw.getBitmap(Bitmap.Config.ARGB_8888) else null
                        } else null
                    }
                }
                val rawDecoded = rawBitmap != null
                val decoded = rawBitmap?.let { raw ->
                    runCatching { raw.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull().also { raw.recycle() }
                } ?: exif?.thumbnailBitmap
                    ?: context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                val rotation = exif?.rotationDegrees ?: 0
                val preview = if (decoded != null && rotation != 0) {
                    Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
                        .also { decoded.recycle() }
                } else decoded
                RawInfo(
                    preview,
                    listOfNotNull(exif?.getAttribute(ExifInterface.TAG_MAKE), exif?.getAttribute(ExifInterface.TAG_MODEL)).joinToString(" ").ifBlank { "Не указана" },
                    exif?.getAttribute(ExifInterface.TAG_LENS_MODEL) ?: "Не указан",
                    exif?.getAttribute(ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY) ?: exif?.getAttribute(ExifInterface.TAG_ISO_SPEED_RATINGS) ?: "—",
                    exif?.getAttribute(ExifInterface.TAG_EXPOSURE_TIME)?.let { "$it s" } ?: "—",
                    exif?.getAttribute(ExifInterface.TAG_F_NUMBER)?.let { "f/$it" } ?: "—",
                    preview?.let { "${it.width} × ${it.height}" } ?: "—",
                    rawDecoded,
                    when {
                        preview == null -> "LibRaw не смог проявить файл, а встроенное превью отсутствует."
                        !rawDecoded -> "RAW-данные не распознаны: показано только встроенное превью или обычное изображение."
                        else -> null
                    },
                )
            } catch (failure: Throwable) {
                RawInfo(null, "—", "—", "—", "—", "—", "—", false, failure.message ?: "Не удалось прочитать файл")
            }
        }
    }
    DisposableEffect(info) { onDispose { info?.bitmap?.recycle() } }
    val matrix = remember(exposure, contrast, saturation, temperature, tint) {
        val gain = contrast * Math.pow(2.0, exposure.toDouble()).toFloat()
        val offset = (1f - contrast) * 127f
        val tone = ColorMatrix(floatArrayOf(
            gain, 0f, 0f, 0f, offset + temperature * 0.65f,
            0f, gain, 0f, 0f, offset + tint * 0.35f,
            0f, 0f, gain, 0f, offset - temperature * 0.65f,
            0f, 0f, 0f, 1f, 0f,
        ))
        ColorMatrix().apply {
            setSaturation(saturation)
            postConcat(tone)
        }.let { ComposeColorMatrix(it.array) }
    }

    Column(Modifier.fillMaxSize().background(Am.HomeBg)) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Назад") }
            Text("NexCut RAW", Modifier.weight(1f).padding(start = 12.dp), color = Am.HomeInk, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            if (source != null) Button(onClick = { showOriginalRaw = !showOriginalRaw }, colors = ButtonDefaults.buttonColors(containerColor = if (showOriginalRaw) Am.Navy else Am.Card, contentColor = if (showOriginalRaw) Am.OnNavy else Am.HomeInk)) { Text(if (showOriginalRaw) "Обработка" else "Оригинал", fontSize = 11.sp) }
            Button(onClick = { picker.launch(arrayOf("image/x-adobe-dng", "image/*")) }, colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy)) { Text("Открыть RAW") }
        }
        if (source == null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("RAW-фотографии", color = Am.HomeInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("Откройте DNG или другой RAW-файл, чтобы просмотреть встроенное изображение и EXIF-параметры съёмки.", color = Am.HomeMid, fontSize = 14.sp)
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { picker.launch(arrayOf("image/x-adobe-dng", "image/*")) }) { Text("Выбрать файл") }
                }
            }
        } else {
            Box(Modifier.weight(1f).fillMaxWidth().padding(10.dp).clip(RoundedCornerShape(12.dp)).background(Am.Card), contentAlignment = Alignment.Center) {
                when {
                    info == null -> Text("Чтение RAW…", color = Am.HomeMid)
                    info?.bitmap != null -> Image(info!!.bitmap!!.asImageBitmap(), null, Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit, colorFilter = if (showOriginalRaw) null else ColorFilter.colorMatrix(matrix))
                    else -> Text(info?.warning ?: "Нет превью", color = Am.HomeInk, modifier = Modifier.padding(20.dp))
                }
            }
            info?.let { data ->
                Column(Modifier.fillMaxWidth().heightIn(max = 132.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(sourceName ?: "RAW-файл", color = Am.HomeInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("ПАРАМЕТРЫ СЪЁМКИ", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("Камера: ${data.camera} · Объектив: ${data.lens}", color = Am.HomeInk, fontSize = 12.sp)
                    Text("ISO ${data.iso} · ${data.exposure} · ${data.aperture} · ${data.dimensions}", color = Am.HomeInk, fontSize = 12.sp)
                    Text(if (data.rawDecoded) "RAW проявлен движком LibRaw. Экспозиция и контраст регулируются поверх проявленного кадра." else "Сейчас показано только встроенное превью; полноценная RAW-проявка для этого файла не выполнена.", color = Am.HomeMid, fontSize = 11.sp)
                    data.warning?.let { Text(it, color = Am.HomeMid, fontSize = 11.sp) }
                }
            }
            Column(Modifier.fillMaxWidth().heightIn(max = 190.dp).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text("Экспозиция: ${"%.1f".format(exposure)} EV", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = exposure, onValueChange = { exposure = it }, valueRange = -2f..2f)
                Text("БЫСТРАЯ КОРРЕКЦИЯ ЭКСПОЗИЦИИ", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = { showOriginalRaw = false; exposure = -1f },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                    ) { Text("Темнее", fontSize = 11.sp) }
                    Button(
                        onClick = { showOriginalRaw = false; exposure = 0f },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                    ) { Text("Нейтрально", fontSize = 11.sp) }
                    Button(
                        onClick = { showOriginalRaw = false; exposure = 1f },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                    ) { Text("Светлее", fontSize = 11.sp) }
                }
                Text("Контраст: ${(contrast * 100).toInt()}%", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.5f..1.8f)
                Text("Насыщенность: ${(saturation * 100).toInt()}%", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..2f)
                Text("Температура: ${temperature.toInt()}", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = temperature, onValueChange = { temperature = it }, valueRange = -100f..100f)
                Text("Оттенок: ${tint.toInt()}", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = tint, onValueChange = { tint = it }, valueRange = -100f..100f)
                Text("БЫСТРЫЙ БАЛАНС БЕЛОГО", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { temperature = 0f; tint = 0f }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Дневной", fontSize = 11.sp) }
                    Button(onClick = { temperature = 38f; tint = 8f }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Тёплый", fontSize = 11.sp) }
                    Button(onClick = { temperature = -38f; tint = -6f }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Холодный", fontSize = 11.sp) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { showOriginalRaw = false; exposure = 0f; contrast = 1f; saturation = 1f; temperature = 0f; tint = 0f }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Сбросить") }
                }
            }
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                Text("Качество JPEG: ${jpegQuality.toInt()}%", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = jpegQuality, onValueChange = { jpegQuality = it }, valueRange = 50f..100f, steps = 49)
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                Button(onClick = {
                    val bitmap = info?.bitmap ?: return@Button
                    val snapshot = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return@Button
                    val adjustments = matrix.values.copyOf()
                    scope.launch {
                        status = "Подготовка JPEG…"
                        runCatching {
                            withContext(Dispatchers.Default) { encodeRawJpeg(snapshot, adjustments, jpegQuality.toInt()) }
                        }.onSuccess {
                            pendingJpeg = it
                            status = "Выберите место сохранения JPEG."
                            saver.launch("NexCut-RAW.jpg")
                        }.onFailure {
                            status = it.message ?: "Не удалось подготовить JPEG"
                        }
                        snapshot.recycle()
                    }
                }, enabled = info?.bitmap != null) { Text("Экспорт JPEG") }
                Button(onClick = {
                    val bitmap = info?.bitmap ?: return@Button
                    val snapshot = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return@Button
                    val adjustments = matrix.values.copyOf()
                    scope.launch {
                        try {
                            status = "Подготовка PNG…"
                            val bytes = withContext(Dispatchers.Default) { encodeRawPng(snapshot, adjustments) }
                            pendingPng = bytes
                            status = "Выберите место сохранения PNG."
                            pngSaver.launch("NexCut-RAW.png")
                        } catch (failure: Throwable) {
                            status = failure.message ?: "Не удалось подготовить PNG"
                        } finally {
                            snapshot.recycle()
                        }
                    }
                }, enabled = info?.bitmap != null) { Text("Экспорт PNG") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                Button(
                    onClick = {
                        val bitmap = info?.bitmap ?: return@Button
                        val snapshot = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return@Button
                        val adjustments = matrix.values.copyOf()
                        scope.launch {
                            status = "Подготовка передачи…"
                            runCatching {
                                val shared = withContext(Dispatchers.IO) {
                                    createNexCutShareUri(context, "RAW.jpg") { file ->
                                        file.writeBytes(encodeRawJpeg(snapshot, adjustments, jpegQuality.toInt()))
                                    }
                                }
                                handoffToNexCut(context, shared, "image/jpeg")
                                status = "Проявленный кадр передан в NexCut Video"
                            }.onFailure { status = it.message ?: "Не удалось передать кадр" }
                            snapshot.recycle()
                        }
                    },
                    enabled = info?.bitmap != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                ) { Text("В NexCut Video") }
                Button(
                    onClick = {
                        val bitmap = info?.bitmap ?: return@Button
                        val snapshot = bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return@Button
                        val adjustments = matrix.values.copyOf()
                        scope.launch {
                            status = "Подготовка передачи в Graphics…"
                            runCatching {
                                val shared = withContext(Dispatchers.IO) {
                                    createNexCutShareUri(context, "RAW.jpg") { file ->
                                        file.writeBytes(encodeRawJpeg(snapshot, adjustments, jpegQuality.toInt()))
                                    }
                                }
                                handoffToNexCutGraphics(context, shared, "image/jpeg")
                                status = "Проявленный кадр передан в NexCut Graphics"
                            }.onFailure { status = it.message ?: "Не удалось передать кадр" }
                            snapshot.recycle()
                        }
                    },
                    enabled = info?.bitmap != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                ) { Text("В Graphics") }
            }
            status?.let { Text(it, Modifier.padding(horizontal = 16.dp), color = Am.HomeMid, fontSize = 11.sp) }
        }
    }
}


private fun encodeRawJpeg(source: Bitmap, matrixValues: FloatArray, quality: Int): ByteArray {
    val output = ByteArrayOutputStream()
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixValues)) }
    val rendered = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    try {
        android.graphics.Canvas(rendered).drawBitmap(source, 0f, 0f, paint)
        check(rendered.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), output)) { "Не удалось подготовить JPEG" }
        return output.toByteArray()
    } finally {
        rendered.recycle()
    }
}


private fun encodeRawPng(source: Bitmap, matrixValues: FloatArray): ByteArray {
    val output = ByteArrayOutputStream()
    val paint = Paint().apply { colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixValues)) }
    val rendered = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    try {
        android.graphics.Canvas(rendered).drawBitmap(source, 0f, 0f, paint)
        check(rendered.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Не удалось подготовить PNG" }
        return output.toByteArray()
    } finally {
        rendered.recycle()
    }
}
