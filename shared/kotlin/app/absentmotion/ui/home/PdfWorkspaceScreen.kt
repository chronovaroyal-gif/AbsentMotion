package app.absentmotion.ui.home

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color
import java.io.ByteArrayOutputStream
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.Image
import app.absentmotion.platform.LocalContext
import app.absentmotion.ui.theme.Am
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.min

@Composable
internal fun PdfWorkspaceScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    var uri by remember { mutableStateOf<Uri?>(null) }
    var name by remember { mutableStateOf("") }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageJumpText by remember { mutableStateOf("1") }
    val pageOrder = remember { mutableStateListOf<Int>() }
    val pageRotations = remember { mutableStateMapOf<Int, Int>() }
    val pageAnnotations = remember { mutableStateMapOf<Int, String>() }
    val pageAnnotationColors = remember { mutableStateMapOf<Int, Int>() }
    val pageAnnotationSizes = remember { mutableStateMapOf<Int, Float>() }
    val pageAnnotationBackgrounds = remember { mutableStateMapOf<Int, Int>() }
    var annotationColor by remember { mutableIntStateOf(Color.BLACK) }
    var annotationBackground by remember { mutableIntStateOf(Color.WHITE) }
    var annotationSize by remember { mutableStateOf(36f) }
    var pageRotation by remember { mutableIntStateOf(0) }
    var annotationText by remember { mutableStateOf("") }
    var appliedAnnotation by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var pendingPagePng by remember { mutableStateOf<ByteArray?>(null) }
    var pendingPagePdf by remember { mutableStateOf<ByteArray?>(null) }
    var pendingWholePdf by remember { mutableStateOf<ByteArray?>(null) }
    var saveStatus by remember { mutableStateOf<String?>(null) }
    var exportingWhole by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selected ->
        if (selected != null) {
            uri = selected
            name = runCatching {
                context.contentResolver.query(selected, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull()?.takeIf { it.isNotBlank() } ?: selected.lastPathSegment?.substringAfterLast('/') ?: "PDF"
            runCatching { context.contentResolver.takePersistableUriPermission(selected, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            pageIndex = 0
            pageOrder.clear()
            pageRotations.clear()
            pageAnnotations.clear()
            pageAnnotationColors.clear()
            pageAnnotationSizes.clear()
            pageAnnotationBackgrounds.clear()
            appliedAnnotation = ""
            annotationText = ""
            annotationColor = Color.BLACK
            annotationBackground = Color.WHITE
            annotationSize = 36f
            pageRotation = 0
            error = null
            saveStatus = null
        }
    }
    val savePage = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { target ->
        val bytes = pendingPagePng
        if (target != null && bytes != null) {
            scope.launch {
                saveStatus = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(target, "w")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Не удалось создать файл")
                    }
                    "Страница сохранена в PNG"
                }.getOrElse { it.message ?: "Не удалось сохранить страницу" }
                pendingPagePng = null
            }
        } else {
            pendingPagePng = null
        }
    }
    val savePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        val bytes = pendingPagePdf
        if (target != null && bytes != null) {
            scope.launch {
                saveStatus = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(target, "w")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Не удалось создать PDF")
                    }
                    "Страница сохранена в отдельный PDF"
                }.getOrElse { it.message ?: "Не удалось сохранить PDF" }
                pendingPagePdf = null
            }
        } else {
            pendingPagePdf = null
        }
    }
    val saveWholePdf = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { target ->
        val bytes = pendingWholePdf
        if (target != null && bytes != null) {
            scope.launch {
                saveStatus = runCatching {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(target, "w")?.use { it.write(bytes) }
                            ?: throw IllegalStateException("Не удалось создать PDF")
                    }
                    "Весь документ сохранён. Страницы преобразованы в изображения"
                }.getOrElse { it.message ?: "Не удалось сохранить документ" }
                pendingWholePdf = null
            }
        } else {
            pendingWholePdf = null
        }
    }
    val document by produceState<PdfDocument?>(null, uri) {
        value = null
        val selected = uri ?: return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                val descriptor = context.contentResolver.openFileDescriptor(selected, "r")
                    ?: throw IllegalStateException("Не удалось открыть файл")
                val renderer = PdfRenderer(descriptor)
                PdfDocument(descriptor, renderer)
            } catch (failure: Throwable) {
                error = failure.message ?: "Не удалось открыть PDF"
                null
            }
        }
    }
    DisposableEffect(document) { onDispose { document?.close() } }
    LaunchedEffect(document) {
        pageOrder.clear()
        document?.renderer?.pageCount?.let { count -> pageOrder.addAll(0 until count) }
        pageIndex = 0
    }
    val totalPages = pageOrder.size
    val currentSourcePage = pageOrder.getOrNull(pageIndex) ?: -1
    LaunchedEffect(pageIndex, totalPages) { pageJumpText = if (totalPages > 0) (pageIndex + 1).toString() else "1" }
    LaunchedEffect(currentSourcePage) {
        pageRotation = pageRotations[currentSourcePage] ?: 0
        appliedAnnotation = pageAnnotations[currentSourcePage] ?: ""
        annotationText = appliedAnnotation
        annotationColor = pageAnnotationColors[currentSourcePage] ?: Color.BLACK
        annotationBackground = pageAnnotationBackgrounds[currentSourcePage] ?: Color.WHITE
        annotationSize = pageAnnotationSizes[currentSourcePage] ?: 36f
    }
    if (totalPages > 0 && pageIndex >= totalPages) pageIndex = totalPages - 1
    val bitmap by produceState<Bitmap?>(null, document, pageIndex, pageOrder.toList(), pageRotation, appliedAnnotation, annotationColor, annotationBackground, annotationSize) {
        value = null
        val renderer = document?.renderer ?: return@produceState
        value = withContext(Dispatchers.IO) {
            try {
                if (renderer.pageCount <= 0) return@withContext null
                val page = renderer.openPage(pageOrder.getOrNull(pageIndex)?.coerceIn(0, renderer.pageCount - 1) ?: 0)
                try {
                    val scale = min(1600f / page.width, 2200f / page.height).coerceAtMost(2f)
                    val rendered = Bitmap.createBitmap((page.width * scale).toInt().coerceAtLeast(1), (page.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
                    page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val rotated = if (pageRotation == 0) rendered else Bitmap.createBitmap(
                        rendered, 0, 0, rendered.width, rendered.height,
                        Matrix().apply { postRotate(pageRotation.toFloat()) }, true,
                    ).also { rendered.recycle() }
                    if (appliedAnnotation.isBlank()) rotated else annotatePdfPage(rotated, appliedAnnotation, annotationColor, annotationSize, annotationBackground).also { rotated.recycle() }
                } finally { page.close() }
            } catch (failure: Throwable) {
                error = failure.message ?: "Не удалось отобразить страницу"
                null
            }
        }
    }

    DisposableEffect(bitmap) { onDispose { bitmap?.recycle() } }

    Column(Modifier.fillMaxSize().background(Am.HomeBg)) {
        Row(Modifier.fillMaxWidth().height(58.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(onClick = onClose, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) {
                Text("Назад")
            }
            Text("NexCut PDF", Modifier.weight(1f), color = Am.HomeInk, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
            Button(onClick = { picker.launch(arrayOf("application/pdf")) }, colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy)) {
                Text("Открыть")
            }
        }
        if (uri == null) {
            Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("PDF-документы", color = Am.HomeInk, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text("Открывайте PDF и просматривайте страницы прямо в NexCut.", color = Am.HomeMid, fontSize = 14.sp)
                    Spacer(Modifier.height(18.dp))
                    Button(onClick = { picker.launch(arrayOf("application/pdf")) }) { Text("Выбрать PDF") }
                }
            }
        } else {
            Text(name, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), color = Am.HomeMid, fontSize = 13.sp, maxLines = 1)
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(12.dp)).background(Am.Card), contentAlignment = Alignment.Center) {
                when {
                    error != null -> Text(error.orEmpty(), color = Am.HomeInk, modifier = Modifier.padding(20.dp))
                    bitmap != null -> Image(bitmap!!.asImageBitmap(), null, Modifier.fillMaxSize().padding(8.dp), contentScale = ContentScale.Fit)
                    else -> CircularProgressIndicator(color = Am.Navy)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = pageJumpText,
                    onValueChange = { pageJumpText = it.filter(Char::isDigit).take(6) },
                    modifier = Modifier.width(112.dp),
                    singleLine = true,
                    label = { Text("Страница") },
                )
                Spacer(Modifier.width(8.dp))
                val targetPage = pageJumpText.toIntOrNull()
                Button(
                    onClick = { pageIndex = (targetPage!! - 1).coerceIn(0, totalPages - 1) },
                    enabled = totalPages > 0 && targetPage != null && targetPage in 1..totalPages,
                ) { Text("Перейти") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { pageIndex = (pageIndex - 1).coerceAtLeast(0) }, enabled = pageIndex > 0) { Text("Назад") }
                Spacer(Modifier.width(18.dp))
                Text(if (totalPages > 0) "${pageIndex + 1} / $totalPages" else "—", color = Am.HomeInk, fontSize = 14.sp)
                Spacer(Modifier.width(18.dp))
                Button(onClick = { pageIndex = (pageIndex + 1).coerceAtMost(totalPages - 1) }, enabled = totalPages > 0 && pageIndex < totalPages - 1) { Text("Далее") }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        if (pageIndex > 0) {
                            val current = pageOrder.removeAt(pageIndex)
                            pageOrder.add(pageIndex - 1, current)
                            pageIndex -= 1
                        }
                    },
                    enabled = pageIndex > 0,
                ) { Text("← Переместить") }
                Button(
                    onClick = {
                        if (pageIndex < pageOrder.lastIndex) {
                            val current = pageOrder.removeAt(pageIndex)
                            pageOrder.add(pageIndex + 1, current)
                            pageIndex += 1
                        }
                    },
                    enabled = pageIndex < pageOrder.lastIndex,
                ) { Text("Переместить →") }
                Button(
                    onClick = {
                        if (currentSourcePage >= 0) {
                            pageOrder.add(pageIndex + 1, currentSourcePage)
                            pageIndex += 1
                        }
                    },
                    enabled = currentSourcePage >= 0,
                ) { Text("Дублировать") }
                Button(
                    onClick = {
                        if (pageOrder.size > 1) {
                            val removedPage = pageOrder.removeAt(pageIndex)
                            if (removedPage !in pageOrder) {
                                pageRotations.remove(removedPage)
                                pageAnnotations.remove(removedPage)
                                pageAnnotationColors.remove(removedPage)
                                pageAnnotationSizes.remove(removedPage)
                                pageAnnotationBackgrounds.remove(removedPage)
                            }
                            pageIndex = pageIndex.coerceAtMost(pageOrder.lastIndex)
                        } else {
                            saveStatus = "В документе должна остаться хотя бы одна страница"
                        }
                    },
                    enabled = totalPages > 1,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                ) { Text("Удалить") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = annotationText,
                    onValueChange = { annotationText = it.take(120) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text("Текст на странице") },
                )
                Button(onClick = { appliedAnnotation = annotationText.trim(); if (currentSourcePage >= 0) { pageAnnotations[currentSourcePage] = appliedAnnotation; pageAnnotationColors[currentSourcePage] = annotationColor; pageAnnotationSizes[currentSourcePage] = annotationSize; pageAnnotationBackgrounds[currentSourcePage] = annotationBackground } }, enabled = bitmap != null && annotationText.isNotBlank()) { Text("Добавить") }
                Button(onClick = { annotationText = ""; appliedAnnotation = ""; if (currentSourcePage >= 0) { pageAnnotations.remove(currentSourcePage); pageAnnotationColors.remove(currentSourcePage); pageAnnotationSizes.remove(currentSourcePage); pageAnnotationBackgrounds.remove(currentSourcePage) } }, enabled = appliedAnnotation.isNotBlank()) { Text("Убрать") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { annotationBackground = when (annotationBackground) { Color.WHITE -> Color.rgb(255, 244, 170); Color.TRANSPARENT -> Color.WHITE; else -> Color.TRANSPARENT } }, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) {
                    Text("Фон: ${when (annotationBackground) { Color.WHITE -> "белый"; Color.TRANSPARENT -> "нет"; else -> "жёлтый" }}")
                }
                Button(onClick = { annotationColor = when (annotationColor) { Color.BLACK -> Color.RED; Color.RED -> Color.BLUE; else -> Color.BLACK } }, colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk)) {
                    Text("Цвет: ${when (annotationColor) { Color.RED -> "красный"; Color.BLUE -> "синий"; else -> "чёрный" }}")
                }
                Button(onClick = { annotationSize = (annotationSize - 4f).coerceAtLeast(18f) }, enabled = annotationSize > 18f) { Text("A−") }
                Text("${annotationSize.toInt()} px", color = Am.HomeMid, fontSize = 12.sp)
                Button(onClick = { annotationSize = (annotationSize + 4f).coerceAtMost(72f) }, enabled = annotationSize < 72f) { Text("A+") }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        val renderer = document?.renderer ?: return@Button
                        scope.launch {
                            exportingWhole = true
                            saveStatus = "Подготовка всех страниц…"
                            val result = runCatching {
                                withContext(Dispatchers.IO) {
                                    exportWholePdf(renderer, pageOrder.toList(), pageRotations.toMap(), pageAnnotations.toMap(), pageAnnotationColors.toMap(), pageAnnotationSizes.toMap(), pageAnnotationBackgrounds.toMap())
                                }
                            }
                            exportingWhole = false
                            result.onSuccess {
                                pendingWholePdf = it
                                saveWholePdf.launch("NexCut-PDF-edited.pdf")
                            }.onFailure {
                                saveStatus = it.message ?: "Не удалось подготовить документ"
                            }
                        }
                    },
                    enabled = totalPages > 0 && !exportingWhole,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy),
                ) { Text(if (exportingWhole) "Подготовка…" else "Сохранить весь PDF") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { pageRotation = (pageRotation + 90) % 360; if (currentSourcePage >= 0) pageRotations[currentSourcePage] = pageRotation }, enabled = bitmap != null) { Text("Повернуть 90°") }
                Button(
                    onClick = {
                        if (currentSourcePage >= 0) {
                            pageRotations.remove(currentSourcePage)
                            pageAnnotations.remove(currentSourcePage)
                            pageAnnotationColors.remove(currentSourcePage)
                            pageAnnotationSizes.remove(currentSourcePage)
                            pageAnnotationBackgrounds.remove(currentSourcePage)
                        }
                        pageRotation = 0
                        appliedAnnotation = ""
                        annotationText = ""
                        annotationColor = Color.BLACK
                        annotationBackground = Color.WHITE
                        annotationSize = 36f
                        saveStatus = "Изменения текущей страницы сброшены"
                    },
                    enabled = currentSourcePage >= 0,
                ) { Text("Сбросить страницу") }
                Button(
                    onClick = {
                        val page = bitmap ?: return@Button
                        val output = ByteArrayOutputStream()
                        if (page.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                            pendingPagePng = output.toByteArray()
                            savePage.launch("NexCut-PDF-page-${pageIndex + 1}.png")
                        } else {
                            saveStatus = "Не удалось подготовить страницу к экспорту"
                        }
                    },
                    enabled = bitmap != null && error == null,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy),
                ) { Text("PNG") }
                Button(
                    onClick = {
                        val page = bitmap ?: return@Button
                        val output = ByteArrayOutputStream()
                        val pdf = android.graphics.pdf.PdfDocument()
                        try {
                            val info = android.graphics.pdf.PdfDocument.PageInfo.Builder(page.width, page.height, 1).create()
                            val targetPage = pdf.startPage(info)
                            targetPage.canvas.drawBitmap(page, 0f, 0f, null)
                            pdf.finishPage(targetPage)
                            pdf.writeTo(output)
                            pendingPagePdf = output.toByteArray()
                            savePdf.launch("NexCut-PDF-page-${pageIndex + 1}.pdf")
                        } catch (failure: Throwable) {
                            saveStatus = failure.message ?: "Не удалось подготовить PDF"
                        } finally {
                            pdf.close()
                        }
                    },
                    enabled = bitmap != null && error == null,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Navy, contentColor = Am.OnNavy),
                ) { Text("PDF") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        val page = bitmap ?: return@Button
                        scope.launch {
                            saveStatus = "Подготовка передачи страницы…"
                            runCatching {
                                val shared = withContext(Dispatchers.IO) {
                                    createNexCutShareUri(context, "PDF-page.jpg") { file ->
                                        file.outputStream().use { output ->
                                            check(page.compress(Bitmap.CompressFormat.JPEG, 94, output)) { "Не удалось подготовить страницу" }
                                        }
                                    }
                                }
                                handoffToNexCut(context, shared, "image/jpeg")
                                saveStatus = "Страница передана в NexCut Video"
                            }.onFailure { saveStatus = it.message ?: "Не удалось передать страницу" }
                        }
                    },
                    enabled = bitmap != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                ) { Text("В NexCut Video") }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = {
                        val page = bitmap ?: return@Button
                        scope.launch {
                            saveStatus = "Подготовка передачи в Graphics…"
                            runCatching {
                                val shared = withContext(Dispatchers.IO) {
                                    createNexCutShareUri(context, "PDF-page.jpg") { file ->
                                        file.outputStream().use { output ->
                                            check(page.compress(Bitmap.CompressFormat.JPEG, 94, output)) { "Не удалось подготовить страницу" }
                                        }
                                    }
                                }
                                handoffToNexCutGraphics(context, shared, "image/jpeg")
                                saveStatus = "Страница передана в NexCut Graphics"
                            }.onFailure { saveStatus = it.message ?: "Не удалось передать страницу" }
                        }
                    },
                    enabled = bitmap != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Am.Card, contentColor = Am.HomeInk),
                ) { Text("В Graphics") }
            }
            saveStatus?.let { Text(it, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), color = Am.HomeMid, fontSize = 12.sp) }
        }
    }
}

private class PdfDocument(
    private val descriptor: ParcelFileDescriptor,
    val renderer: PdfRenderer,
) : AutoCloseable {
    override fun close() {
        runCatching { renderer.close() }
        runCatching { descriptor.close() }
    }
}


private fun exportWholePdf(
    renderer: PdfRenderer,
    pageOrder: List<Int>,
    pageRotations: Map<Int, Int>,
    pageAnnotations: Map<Int, String>,
    pageAnnotationColors: Map<Int, Int>,
    pageAnnotationSizes: Map<Int, Float>,
    pageAnnotationBackgrounds: Map<Int, Int>,
): ByteArray {
    require(pageOrder.isNotEmpty()) { "В документе нет страниц" }
    val output = ByteArrayOutputStream()
    val pdf = android.graphics.pdf.PdfDocument()
    try {
        for ((outputIndex, sourceIndex) in pageOrder.withIndex()) {
            val page = renderer.openPage(sourceIndex)
            try {
                val scale = min(1800f / page.width, 2400f / page.height).coerceAtMost(2f)
                val width = (page.width * scale).toInt().coerceAtLeast(1)
                val height = (page.height * scale).toInt().coerceAtLeast(1)
                var pageBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                try {
                    page.render(pageBitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val rotation = pageRotations[sourceIndex] ?: 0
                    if (rotation != 0) {
                        val rotated = Bitmap.createBitmap(
                            pageBitmap, 0, 0, pageBitmap.width, pageBitmap.height,
                            Matrix().apply { postRotate(rotation.toFloat()) }, true,
                        )
                        pageBitmap.recycle()
                        pageBitmap = rotated
                    }
                    val annotation = pageAnnotations[sourceIndex].orEmpty()
                    if (annotation.isNotBlank()) {
                        val annotated = annotatePdfPage(pageBitmap, annotation, pageAnnotationColors[sourceIndex] ?: Color.BLACK, pageAnnotationSizes[sourceIndex] ?: 36f, pageAnnotationBackgrounds[sourceIndex] ?: Color.WHITE)
                        pageBitmap.recycle()
                        pageBitmap = annotated
                    }
                    val info = android.graphics.pdf.PdfDocument.PageInfo.Builder(pageBitmap.width, pageBitmap.height, outputIndex + 1).create()
                    val outputPage = pdf.startPage(info)
                    outputPage.canvas.drawBitmap(pageBitmap, 0f, 0f, null)
                    pdf.finishPage(outputPage)
                } finally {
                    pageBitmap.recycle()
                }
            } finally {
                page.close()
            }
        }
        pdf.writeTo(output)
        return output.toByteArray()
    } finally {
        pdf.close()
    }
}


private fun annotatePdfPage(source: Bitmap, text: String, textColor: Int, requestedTextSize: Float, backgroundColor: Int): Bitmap {
    val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(result)
    canvas.drawBitmap(source, 0f, 0f, null)
    val textSize = requestedTextSize.coerceIn(18f, 72f)
    val foreground = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        this.textSize = textSize
        typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
    }
    val maxWidth = (source.width - 36f).coerceAtLeast(1f)
    var remaining = text.trim().take(120)
    val lines = mutableListOf<String>()
    while (remaining.isNotEmpty() && lines.size < 3) {
        val count = foreground.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
        var cut = count
        if (count < remaining.length) {
            val space = remaining.lastIndexOf(' ', count)
            if (space > 0) cut = space
        }
        lines += remaining.substring(0, cut).trim()
        remaining = remaining.substring(cut).trimStart()
    }
    if (remaining.isNotEmpty() && lines.isNotEmpty()) {
        var last = lines.last() + "…"
        while (last.isNotEmpty() && foreground.measureText(last) > maxWidth) last = last.dropLast(2) + "…"
        lines[lines.lastIndex] = last
    }
    val lineHeight = textSize * 1.2f
    val baseline = source.height - 10f - (lines.size - 1).coerceAtLeast(0) * lineHeight
    val top = (baseline - textSize - 8f).coerceAtLeast(0f)
    if (backgroundColor != Color.TRANSPARENT) {
        val background = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = backgroundColor; alpha = if (backgroundColor == Color.WHITE) 220 else 255 }
        canvas.drawRect(0f, top, source.width.toFloat(), source.height.toFloat(), background)
    }
    lines.forEachIndexed { index, line -> canvas.drawText(line, 18f, baseline + index * lineHeight, foreground) }
    return result
}
