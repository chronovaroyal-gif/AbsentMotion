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
    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var sourceName by remember { mutableStateOf("Фото не выбрано") }
    var source by remember { mutableStateOf<Bitmap?>(null) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }
    var rotation by remember { mutableStateOf(0) }
    var squareCrop by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var pendingJpeg by remember { mutableStateOf<ByteArray?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                message = "Открытие изображения…"
                val loaded = withContext(Dispatchers.IO) { decodePhoto(context, uri) }
                if (loaded != null) {
                    source?.recycle()
                    source = loaded
                    sourceUri = uri
                    sourceName = uri.lastPathSegment?.substringAfterLast('/') ?: "Фото"
                    brightness = 0f
                    contrast = 1f
                    saturation = 1f
                    rotation = 0
                    squareCrop = false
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
    val preview by produceState<Bitmap?>(null, source, brightness, contrast, saturation, rotation, squareCrop) {
        value = null
        val input = source ?: return@produceState
        value = withContext(Dispatchers.Default) {
            renderPhoto(input, brightness, contrast, saturation, rotation, squareCrop)
        }
    }
    DisposableEffect(preview) {
        onDispose { preview?.takeIf { it !== source }?.recycle() }
    }

    Column(Modifier.fillMaxSize().background(Am.HomeBg)) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Назад") }
            Text("NexCut Photo", Modifier.weight(1f).padding(start = 12.dp), color = Am.HomeInk, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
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
                if (preview != null) {
                    Image(preview!!.asImageBitmap(), null, Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit)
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
                    Button(onClick = { squareCrop = !squareCrop }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = if (squareCrop) Am.Navy else Am.Card, contentColor = if (squareCrop) Am.OnNavy else Am.HomeInk)) { Text(if (squareCrop) "Квадрат: вкл." else "Обрезать 1:1") }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { brightness = 0f; contrast = 1f; saturation = 1f; rotation = 0; squareCrop = false }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) { Text("Сбросить") }
                    Button(
                        onClick = {
                            val image = preview ?: return@Button
                            scope.launch {
                                message = "Подготовка JPEG…"
                                val bytes = withContext(Dispatchers.Default) {
                                    ByteArrayOutputStream().use { output ->
                                        check(image.compress(Bitmap.CompressFormat.JPEG, 95, output)) { "Не удалось обработать изображение" }
                                        output.toByteArray()
                                    }
                                }
                                pendingJpeg = bytes
                                savePicker.launch("NexCut-Photo.jpg")
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = preview != null,
                        colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy),
                    ) { Text("Сохранить JPEG") }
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
    squareCrop: Boolean,
): Bitmap {
    val crop = if (squareCrop) {
        val side = minOf(source.width, source.height)
        Bitmap.createBitmap(source, (source.width - side) / 2, (source.height - side) / 2, side, side)
    } else source
    val adjusted = Bitmap.createBitmap(crop.width, crop.height, Bitmap.Config.ARGB_8888)
    val contrastOffset = 128f * (1f - contrast) + brightness * 2.55f
    val matrix = ColorMatrix().apply {
        setSaturation(saturation)
        postConcat(ColorMatrix(floatArrayOf(
            contrast, 0f, 0f, 0f, contrastOffset,
            0f, contrast, 0f, 0f, contrastOffset,
            0f, 0f, contrast, 0f, contrastOffset,
            0f, 0f, 0f, 1f, 0f,
        )))
    }
    AndroidCanvas(adjusted).drawBitmap(crop, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = ColorMatrixColorFilter(matrix) })
    if (crop !== source) crop.recycle()
    if (rotation == 0) return adjusted
    return Bitmap.createBitmap(adjusted, 0, 0, adjusted.width, adjusted.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        .also { adjusted.recycle() }
}
