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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.absentmotion.ui.theme.Am
import androidx.compose.ui.text.font.FontWeight

@Composable
internal fun NexCutAppsDialog(
    onDismiss: () -> Unit,
    onVideo: () -> Unit,
    onMotionDraw: () -> Unit,
    onMotion: () -> Unit,
    onGraphics: () -> Unit,
    onPhotoConvert: () -> Unit,
    onPhotoEnhance: () -> Unit,
    onPhotoEdit: () -> Unit,
    onAudioExtract: () -> Unit,
    onAudioStudio: () -> Unit,
    onPdf: () -> Unit,
    onRaw: () -> Unit,
) {
    var motionOptions by remember { mutableStateOf(false) }
    var photoOptions by remember { mutableStateOf(false) }
    var audioOptions by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Приложения NexCut", color = Am.HomeInk, fontWeight = FontWeight.SemiBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                AppChoice("NexCut Video", "Профессиональный видеомонтаж", "play", onVideo)
                AppChoice("NexCut Motion", "Рисованная анимация и анимация с костями", "motion", { motionOptions = true })
                AppChoice("NexCut Graphics", "Композиции, слои, ключевые кадры и экспорт", "layers", onGraphics)
                AppChoice("NexCut Photo", "Редактирование и конвертация фото", "image", { photoOptions = true })
                AppChoice("NexCut Audio", "Запись, монтаж и обработка звука", "audio", { audioOptions = true })
                AppChoice("NexCut PDF", "Просмотр и работа с PDF-документами", "document", onPdf)
                AppChoice("NexCut RAW", "Проявка и обработка RAW-фотографий", "camera", onRaw)
            }
        },
        confirmButton = {},
        containerColor = Am.Card,
        shape = RoundedCornerShape(20.dp),
    )


    if (motionOptions) {
        AlertDialog(
            onDismissRequest = { motionOptions = false },
            title = { Text("NexCut Motion", color = Am.HomeInk, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AppChoice("Рисованная анимация", "Рисуй кадры, используй слои и таймлайн", "motion") {
                        motionOptions = false
                        onMotionDraw()
                    }
                    AppChoice("Анимация с костями", "Управляй персонажем через скелет и IK", "motion") {
                        motionOptions = false
                        onMotion()
                    }
                }
            },
            confirmButton = {},
            containerColor = Am.Card,
            shape = RoundedCornerShape(20.dp),
        )
    }

    if (photoOptions) {
        AlertDialog(
            onDismissRequest = { photoOptions = false },
            title = { Text("NexCut Photo", color = Am.HomeInk, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AppChoice("Редактор фото", "Яркость, контраст, цвет, поворот и кадрирование", "image") {
                        photoOptions = false
                        onPhotoEdit()
                    }
                    AppChoice("Конвертация фото", "Форматы и параметры изображения", "image") {
                        photoOptions = false
                        onPhotoConvert()
                    }
                    AppChoice("Улучшение фото", "AI-коррекция и повышение качества", "sparkles") {
                        photoOptions = false
                        onPhotoEnhance()
                    }
                }
            },
            confirmButton = {},
            containerColor = Am.Card,
            shape = RoundedCornerShape(20.dp),
        )
    }

    if (audioOptions) {
        AlertDialog(
            onDismissRequest = { audioOptions = false },
            title = { Text("NexCut Audio", color = Am.HomeInk, fontWeight = FontWeight.SemiBold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    AppChoice("Аудиостудия", "Дорожки, прослушивание и монтаж", "audio") {
                        audioOptions = false
                        onAudioStudio()
                    }
                    AppChoice("Извлечь аудио", "Получить звуковую дорожку из видео", "extract") {
                        audioOptions = false
                        onAudioExtract()
                    }
                }
            },
            confirmButton = {},
            containerColor = Am.Card,
            shape = RoundedCornerShape(20.dp),
        )
    }
}

@Composable
private fun AppChoice(title: String, subtitle: String, iconName: String, onClick: () -> Unit) {
    val icon = when (iconName) {
        "play" -> HomeIcons.ProjectsTabOff
        "motion" -> HomeIcons.Pencil
        "layers" -> HomeIcons.Duplicate
        "image" -> HomeIcons.ImageConvert
        "audio" -> HomeIcons.Audio
        "document" -> HomeIcons.Notes
        "camera" -> HomeIcons.Aspect
        "sparkles" -> HomeIcons.Pencil
        "extract" -> HomeIcons.Export
        else -> HomeIcons.Pencil
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Am.HomeBg)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(21.dp), tint = Am.HomeAccent)
        Column(Modifier.weight(1f).padding(start = 11.dp)) {
            Text(title, color = Am.HomeInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Am.HomeMid, fontSize = 12.sp)
        }
    }
}
