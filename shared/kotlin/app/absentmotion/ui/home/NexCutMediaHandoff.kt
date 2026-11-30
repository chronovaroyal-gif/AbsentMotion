package app.absentmotion.ui.home

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

internal fun handoffToNexCut(context: Context, uri: Uri, mimeType: String) {
    val intent = Intent(context, app.absentmotion.ImportActivity::class.java).apply {
        action = Intent.ACTION_SEND
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, "NexCut media", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(intent)
}

internal fun createNexCutShareUri(context: Context, fileName: String, write: (File) -> Unit): Uri {
    val directory = context.getExternalFilesDir(null) ?: throw IllegalStateException("Нет доступной папки для передачи файла")
    val safeName = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
    val output = File(directory, "share-${System.currentTimeMillis()}-$safeName")
    write(output)
    require(output.isFile && output.length() > 0L) { "Не удалось подготовить файл для передачи" }
    return FileProvider.getUriForFile(context, "${context.packageName}.files", output)
}
internal fun handoffToNexCutGraphics(context: Context, uri: Uri, mimeType: String) {
    val intent = Intent(context, io.github.rustys90.motionforge.MainActivity::class.java).apply {
        action = Intent.ACTION_SEND
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, "NexCut media", uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(intent)
}
