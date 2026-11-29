package app.absentmotion.ui.home

import android.os.Build
import android.content.ClipData
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import app.absentmotion.platform.sheetDialogProperties
import app.absentmotion.ui.adaptive.AdaptiveWindow
import app.absentmotion.ui.adaptive.adaptiveWindowIsWide
import app.absentmotion.R
import app.absentmotion.library.CrashEntry
import app.absentmotion.library.CrashLogs
import app.absentmotion.library.redactPaths
import app.absentmotion.platform.Context
import app.absentmotion.platform.LocalContext
import app.absentmotion.platform.PlatformFeatures
import app.absentmotion.platform.versionName
import app.absentmotion.ui.theme.Am
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val HomeFolders = listOf(Regex("""(?i)(?:\b[a-z]:)?[\\/]+(?:users|home)[\\/]+[^\\/\s"'<>]+"""))
private val MailAddress = Regex("""[\w.+-]+@[\w-]+(?:\.[\w-]+)+""")

internal fun scrubReport(text: String, home: String? = System.getProperty("user.home")): String {
    var out = text
    if (!home.isNullOrBlank() && home.length > 1) out = out.replace(home, "~").replace(home.replace('\\', '/'), "~")
    out = HomeFolders.fold(out) { acc, regex -> regex.replace(acc, "~") }
    return MailAddress.replace(redactPaths(out), "[email]")
}

internal fun reportDetails(context: Context, summary: String): String {
    val system = if (PlatformFeatures.desktop) "${System.getProperty("os.name")} ${System.getProperty("os.version")} (${System.getProperty("os.arch")})"
        else "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}"
    return scrubReport("NexCut ${versionName(context)}\n$system\n\n$summary")
}

@Composable
internal fun ReportDialog(summary: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val details = remember(summary) { reportDetails(context, summary) }
    LaunchedEffect(details) { clipboard.setClipEntry(ClipData.newPlainText("NexCut report", details).toClipEntry()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.report_title), color = Am.Navy) },
        text = { Text(stringResource(R.string.report_copied), color = Am.Navy, fontSize = 14.sp, lineHeight = 19.sp) },
        confirmButton = { DialogPill(stringResource(R.string.action_close), onClick = onDismiss) },
        containerColor = Am.Card,
    )
}

@Composable
internal fun CrashReportDialog(log: CrashEntry, onDismiss: () -> Unit) {
    val sentence = stringResource(log.reason.sentence)
    val detail by produceState<String?>(null, log.file) { value = withContext(Dispatchers.IO) { CrashLogs.text(log) } }
    detail?.let { ReportDialog("$sentence\n\n$it", onDismiss) }
}
