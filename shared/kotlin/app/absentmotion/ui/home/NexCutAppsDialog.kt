package app.absentmotion.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable

@Composable
internal fun NexCutAppsDialog(
    onDismiss: () -> Unit,
    onVideo: () -> Unit,
    onMotion: () -> Unit,
    onGraphics: () -> Unit,
    onPhotoConvert: () -> Unit,
    onPhotoEnhance: () -> Unit,
    onAudioExtract: () -> Unit,
    onAudioStudio: () -> Unit,
    onPdf: () -> Unit,
    onRaw: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Приложения NexCut", color = Am.HomeInk, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                AppChoice("NexCut Video", "Видеомонтаж", "play", onVideo)
                AppChoice("NexCut Motion", "2D-анимация", "pencil", onMotion)
                AppChoice("NexCut Graphics", "Motion Graphics", "layers", onGraphics)
                AppChoice("NexCut Photo", "Конвертация изображений", "image", onPhotoConvert)
                AppChoice("NexCut Photo", "Улучшение изображений", "sparkles", onPhotoEnhance)
                AppChoice("NexCut Audio", "Аудиоплеер и список дорожек", "audio", onAudioStudio)
                AppChoice("Инструмент Audio", "Извлечение звука из видео · M4A / MP3", "audio", onAudioExtract)
                AppChoice("NexCut PDF", "Открытие и просмотр PDF-документов", "document", onPdf)
                AppChoice("NexCut RAW", "RAW-превью, EXIF и экспорт JPEG", "camera", onRaw)
                Text("Полная RAW-разработка с демозаикой ещё разрабатывается.", color = Am.HomeMid, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.padding(top = 5.dp))
            }
        },
        confirmButton = {},
        containerColor = Am.Card,
        shape = RoundedCornerShape(20.dp),
    )
}

@Composable
private fun AppChoice(title: String, subtitle: String, iconName: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Am.HomeBg)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(HomeIcons.Pencil, null, Modifier.size(21.dp), tint = Am.HomeAccent)
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Text(title, color = Am.HomeInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Am.HomeMid, fontSize = 12.sp)
        }
    }
}
