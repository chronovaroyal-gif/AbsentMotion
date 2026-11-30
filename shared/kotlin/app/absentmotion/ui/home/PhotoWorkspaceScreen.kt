package app.absentmotion.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.absentmotion.platform.LocalContext
import app.absentmotion.ui.theme.Am
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

@Composable
internal fun PhotoWorkspaceScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var sourceName by remember { mutableStateOf("Фото не выбрано") }
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var showOriginalPhoto by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var rotation by remember { mutableStateOf(0) }
    var cropMode by remember { mutableIntStateOf(0) }
    var cropPositionX by remember { mutableFloatStateOf(0.5f) }
    var cropPositionY by remember { mutableFloatStateOf(0.5f) }
    var flipHorizontal by remember { mutableStateOf(false) }
    var flipVertical by remember { mutableStateOf(false) }
    var filterMode by remember { mutableIntStateOf(0) }
    var jpegQuality by remember { mutableIntStateOf(95) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingJpeg by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPng by remember { mutableStateOf<ByteArray?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                message = "Открытие изображения…"
                val loaded = withContext(Dispatchers.IO) { decodePhoto(context, uri) }
                if (loaded != null) {
                    source = loaded
                    showOriginalPhoto = false
                    sourceName = uri.lastPathSegment?.substringAfterLast('/') ?: "Фото"
                    brightness = 0f
                    contrast = 1f
                    saturation = 1f
                    rotation = 0
                    cropMode = 0
                    cropPositionX = 0.5f
                    cropPositionY = 0.5f
                    flipHorizontal = false
                    flipVertical = false
                    filterMode = 0
                    message = "Изображение загружено"
                    runCatching { context.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                } else {
                    message = "Не удалось открыть изображение"
                }
            }
        }
    }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { target ->
        val bytes = pendingJpeg
        if (target != null && bytes != null) {
            scope.launch {
                message = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(target, "w")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Не удалось создать файл")
                    }
                    "Фото сохранено в JPEG"
                }.getOrElse { it.message ?: "Не удалось сохранить фото" }
                pendingJpeg = null
            }
        } else {
            pendingJpeg = null
        }
    }
    val savePngPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { target ->
        val bytes = pendingPng
        if (target != null && bytes != null) {
            scope.launch {
                message = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(target, "w")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Не удалось создать PNG")
                    }
                    "Фото сохранено в PNG без потери качества"
                }.getOrElse { it.message ?: "Не удалось сохранить PNG" }
                pendingPng = null
            }
        } else {
            pendingPng = null
        }
    }
    val preview by produceState<Bitmap?>(null, source, brightness, contrast, saturation, rotation, cropMode, cropPositionX, cropPositionY, flipHorizontal, flipVertical, filterMode) {
        value = null
        val input = source ?: return@produceState
        value = withContext(Dispatchers.Default) {
            renderPhoto(input, brightness, contrast, saturation, rotation, cropMode, cropPositionX, cropPositionY, flipHorizontal, flipVertical, filterMode)
        }
    }
    DisposableEffect(preview) {
        onDispose { preview?.takeIf { it !== source }?.recycle() }
    }

    Column(Modifier.fillMaxSize().background(Am.HomeBg)) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Назад") }
            Text("NexCut Photo", Modifier.weight(1f).padding(start = 12.dp), color = Am.HomeInk, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            if (source != null) Button(onClick = { showOriginalPhoto = !showOriginalPhoto }, colors = ButtonDefaults.buttonColors(containerColor = if (showOriginalPhoto) Am.Navy else Am.Card, contentColor = if (showOriginalPhoto) Am.OnNavy else Am.HomeInk)) { Text(if (showOriginalPhoto) "Результат" else "Оригинал", fontSize = 11.sp) }
            Button(onClick = { picker.launch(arrayOf("image/*")) }, colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy)) { Text("Открыть") }
        }
        if (source == null) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Редактор фотографий", color = Am.HomeInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("Настройте яркость, контраст и насыщенность, поверните кадр или обрежьте его до квадрата.", color = Am.HomeMid, fontSize = 14.sp)
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { picker.launch(arrayOf("image/*")) }) { Text("Выбрать фото") }
                }
            }
        } else {
            Text(sourceName, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), color = Am.HomeMid, fontSize = 12.sp, maxLines = 1)
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(14.dp)).background(Am.Card), contentAlignment = Alignment.Center) {
                val displayedPhoto = if (showOriginalPhoto) source else preview
                if (displayedPhoto != null) {
                    Image(displayedPhoto.asImageBitmap(), null, Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit)
                } else {
                    Text("Подготовка предпросмотра…", color = Am.HomeMid, fontSize = 12.sp)
                }
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Яркость: ${brightness.toInt()}", color = Am.HomeInk, fontSize = 12.sp)
                Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -100f..100f)
                Text("Контраст: ${(contrast * 100).toInt()}%", color = Am.HomeInk, fontSize = 12.sp)
                Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.5f..1.8f)
                Text("Насыщенность: ${(saturation * 100).toInt()}%", color = Am.HomeInk, fontSize = 12.sp)
                Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..2f)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { rotation = (rotation + 90) % 360 }, modifier = Modifier.weight(1f)) { Text("Повернуть 90°") }
                    Button(onClick = { flipHorizontal = !flipHorizontal }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = if (flipHorizontal) Am.Navy else Am.Card, contentColor = if (flipHorizontal) Am.OnNavy else Am.HomeInk)) { Text("Отразить") }
                }
                Button(
                    onClick = { flipVertical = !flipVertical },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = if (flipVertical) Am.Navy else Am.Card, contentColor = if (flipVertical) Am.OnNavy else Am.HomeInk),
                ) { Text("Отразить по вертикали") }
                Text("ФОРМАТ КАДРИРОВАНИЯ", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Исходный", "1:1", "4:3", "16:9", "9:16").forEachIndexed { index, label ->
                        Button(onClick = { cropMode = index }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = if (cropMode == index) Am.Navy else Am.Card, contentColor = if (cropMode == index) Am.OnNavy else Am.HomeInk)) { Text(label, fontSize = 10.sp) }
                    }
                }
                if (cropMode != 0 && source != null) {
                    val ratio = when (cropMode) { 1 -> 1f; 2 -> 4f / 3f; 3 -> 16f / 9f; else -> 9f / 16f }
                    val sourceRatio = source!!.width.toFloat() / source!!.height.coerceAtLeast(1)
                    val canMoveX = sourceRatio > ratio
                    val canMoveY = sourceRatio < ratio
                    Text("ПОЛОЖЕНИЕ ОБЛАСТИ КАДРИРОВАНИЯ", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Text("По горизонтали: ${(cropPositionX * 100).toInt()}%", color = Am.HomeInk, fontSize = 12.sp)
                    Slider(value = cropPositionX, onValueChange = { cropPositionX = it }, valueRange = 0f..1f, enabled = canMoveX)
                    Text("По вертикали: ${(cropPositionY * 100).toInt()}%", color = Am.HomeInk, fontSize = 12.sp)
                    Slider(value = cropPositionY, onValueChange = { cropPositionY = it }, valueRange = 0f..1f, enabled = canMoveY)
                }
                Text("ЦВЕТОВОЙ ФИЛЬТР", color = Am.HomeMid, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("Обычный", "Ч/Б", "Сепия", "Негатив").forEachIndexed { index, label ->
                        Button(onClick = { filterMode = index }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = if (filterMode == index) Am.Navy else Am.Card, contentColor = if (filterMode == index) Am.OnNavy else Am.HomeInk)) { Text(label, fontSize = 11.sp) }
                    }
                }
                Button(onClick = { showOriginalPhoto = false; brightness = 0f; contrast = 1f; saturation = 1f; rotation = 0; cropMode = 0; cropPositionX = 0.5f; cropPositionY = 0.5f; flipHorizontal = false; flipVertical = false; filterMode = 0 }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Сбросить настройки") }
                Text("Качество JPEG: $jpegQuality%", color = Am.HomeInk, fontSize = 13.sp)
                Slider(value = jpegQuality.toFloat(), onValueChange = { jpegQuality = it.toInt() }, valueRange = 50f..100f, steps = 49, enabled = preview != null)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val image = preview ?: return@Button
                            val snapshot = image.copy(Bitmap.Config.ARGB_8888, false) ?: return@Button
                            scope.launch {
                                try {
                                    message = "Подготовка PNG…"
                                    val bytes = withContext(Dispatchers.Default) {
                                        ByteArrayOutputStream().use { output ->
                                            check(snapshot.compress(Bitmap.CompressFormat.PNG, 100, output)) { "Не удалось обработать изображение" }
                                            output.toByteArray()
                                        }
                                    }
                                    pendingPng = bytes
                                    savePngPicker.launch("NexCut-Photo.png")
                                } finally {
                                    snapshot.recycle()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = preview != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                    ) { Text("Сохранить PNG") }
                    Button(
                        onClick = {
                            val image = preview ?: return@Button
                            val snapshot = image.copy(Bitmap.Config.ARGB_8888, false) ?: return@Button
                            scope.launch {
                                try {
                                    message = "Подготовка JPEG…"
                                    val bytes = withContext(Dispatchers.Default) {
                                        ByteArrayOutputStream().use { output ->
                                            check(snapshot.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)) { "Не удалось обработать изображение" }
                                            output.toByteArray()
                                        }
                                    }
                                    pendingJpeg = bytes
                                    savePicker.launch("NexCut-Photo.jpg")
                                } finally {
                                    snapshot.recycle()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = preview != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy),
                    ) { Text("Сохранить JPEG") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val image = preview ?: return@Button
                            val snapshot = image.copy(Bitmap.Config.ARGB_8888, false) ?: return@Button
                            scope.launch {
                                try {
                                    message = "Подготовка передачи…"
                                    runCatching {
                                        val shared = withContext(Dispatchers.IO) {
                                            createNexCutShareUri(context, "Photo.jpg") { file ->
                                                file.outputStream().use { output ->
                                                    check(snapshot.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)) { "Не удалось подготовить JPEG" }
                                                }
                                            }
                                        }
                                        handoffToNexCut(context, shared, "image/jpeg")
                                        message = "Фото передано в NexCut для дальнейшего монтажа"
                                    }.onFailure { message = it.message ?: "Не удалось передать фото" }
                                } finally {
                                    snapshot.recycle()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = preview != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                    ) { Text("В NexCut Video") }
                    Button(
                        onClick = {
                            val image = preview ?: return@Button
                            val snapshot = image.copy(Bitmap.Config.ARGB_8888, false) ?: return@Button
                            scope.launch {
                                try {
                                    message = "Подготовка передачи в Graphics…"
                                    runCatching {
                                        val shared = withContext(Dispatchers.IO) {
                                            createNexCutShareUri(context, "Photo.jpg") { file ->
                                                file.outputStream().use { output ->
                                                    check(snapshot.compress(Bitmap.CompressFormat.JPEG, jpegQuality, output)) { "Не удалось подготовить JPEG" }
                                                }
                                            }
                                        }
                                        handoffToNexCutGraphics(context, shared, "image/jpeg")
                                        message = "Фото передано в NexCut Graphics"
                                    }.onFailure { message = it.message ?: "Не удалось передать фото" }
                                } finally {
                                    snapshot.recycle()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = preview != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                    ) { Text("В Graphics") }
                }
            }
        }
        message?.let { Text(it, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), color = Am.HomeMid, fontSize = 12.sp) }
    }
}

private fun decodePhoto(context: android.content.Context, uri: Uri): Bitmap? {
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 3200) sample *= 2
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalStateException("Не удалось декодировать изображение")
        val degrees = runCatching {
            context.contentResolver.openInputStream(uri)?.use { ExifInterface(it).rotationDegrees } ?: 0
        }.getOrDefault(0)
        if (degrees == 0) decoded else Bitmap.createBitmap(
            decoded, 0, 0, decoded.width, decoded.height,
            Matrix().apply { postRotate(degrees.toFloat()) }, true,
        ).also { decoded.recycle() }
    }.getOrNull()
}

private fun renderPhoto(
    source: Bitmap,
    brightness: Float,
    contrast: Float,
    saturation: Float,
    rotation: Int,
    cropMode: Int,
    cropPositionX: Float,
    cropPositionY: Float,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    filterMode: Int,
): Bitmap {
    val targetRatio = when (cropMode) { 1 -> 1f; 2 -> 4f / 3f; 3 -> 16f / 9f; 4 -> 9f / 16f; else -> 0f }
    val crop = if (targetRatio > 0f) {
        val sourceRatio = source.width.toFloat() / source.height.coerceAtLeast(1)
        val cropWidth: Int
        val cropHeight: Int
        if (sourceRatio > targetRatio) {
            cropHeight = source.height
            cropWidth = (cropHeight * targetRatio).toInt().coerceIn(1, source.width)
        } else {
            cropWidth = source.width
            cropHeight = (cropWidth / targetRatio).toInt().coerceIn(1, source.height)
        }
        val maxLeft = (source.width - cropWidth).coerceAtLeast(0)
        val maxTop = (source.height - cropHeight).coerceAtLeast(0)
        val left = (maxLeft * cropPositionX.coerceIn(0f, 1f)).toInt()
        val top = (maxTop * cropPositionY.coerceIn(0f, 1f)).toInt()
        Bitmap.createBitmap(source, left, top, cropWidth, cropHeight)
    } else source
    val adjusted = Bitmap.createBitmap(crop.width, crop.height, Bitmap.Config.ARGB_8888)
    val contrastOffset = 128f * (1f - contrast) + brightness * 2.55f
    val matrix = ColorMatrix().apply {
        setSaturation(if (filterMode == 1) 0f else saturation)
        if (filterMode == 3) postConcat(ColorMatrix(floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
        )))
        if (filterMode == 2) postConcat(ColorMatrix(floatArrayOf(
            0.393f, 0.769f, 0.189f, 0f, 0f,
            0.349f, 0.686f, 0.168f, 0f, 0f,
            0.272f, 0.534f, 0.131f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )))
        postConcat(ColorMatrix(floatArrayOf(
            contrast, 0f, 0f, 0f, contrastOffset,
            0f, contrast, 0f, 0f, contrastOffset,
            0f, 0f, contrast, 0f, contrastOffset,
            0f, 0f, 0f, 1f, 0f,
        )))
    }
    AndroidCanvas(adjusted).drawBitmap(crop, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) })
    if (crop !== source) crop.recycle()
    val transformed = if (rotation == 0 && !flipHorizontal && !flipVertical) adjusted else Bitmap.createBitmap(
        adjusted, 0, 0, adjusted.width, adjusted.height,
        Matrix().apply {
            postRotate(rotation.toFloat(), adjusted.width / 2f, adjusted.height / 2f)
            if (flipHorizontal || flipVertical) postScale(if (flipHorizontal) -1f else 1f, if (flipVertical) -1f else 1f, adjusted.width / 2f, adjusted.height / 2f)
        }, true,
    ).also { adjusted.recycle() }
    return transformed
}
