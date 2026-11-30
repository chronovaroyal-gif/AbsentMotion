package app.absentmotion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.awaitPointerEvent
import androidx.compose.ui.input.pointer.awaitPointerEventScope
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal enum class NexCutTransitionScene(
    val title: String,
    val subtitle: String,
    val accent: Color,
) {
    Motion("NexCut Motion", "Оживляем идеи", Color(0xFFB99AFF)),
    Graphics("NexCut Graphics", "Создаём движение из формы", Color(0xFF72C8FF)),
    Return("NexCut", "Снова на главной", Color(0xFFFFA879)),
}

@Composable
internal fun NexCutTransitionOverlay(
    scene: NexCutTransitionScene,
    onFinished: () -> Unit,
) {
    val progress = remember(scene) { Animatable(0f) }
    val finish by rememberUpdatedState(onFinished)

    LaunchedEffect(scene) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (scene == NexCutTransitionScene.Return) 560 else 760,
                easing = FastOutSlowInEasing,
            ),
        )
        delay(55)
        finish()
    }

    val p = progress.value
    val scale = 0.72f + 0.28f * p
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xF2171322))
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        event.changes.forEach { it.consume() }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val center = Offset(size.width * 0.5f, size.height * 0.40f)
            val radius = size.minDimension * 0.16f
            val pulse = 0.92f + 0.08f * sin(p * PI).toFloat()
            drawCircle(scene.accent.copy(alpha = 0.10f * (1f - p * 0.25f)), radius * 2.45f * pulse, center)
            drawCircle(scene.accent.copy(alpha = 0.08f), radius * 1.85f, center)
            drawCircle(scene.accent.copy(alpha = 0.34f), radius * (1.15f + 0.22f * p), center, style = Stroke(width = 2.2f))
            drawCircle(Color.White.copy(alpha = 0.16f), radius * 1.52f, center, style = Stroke(width = 1f))

            repeat(12) { index ->
                val angle = (index / 12f * 2f * PI + p * 2.4f).toFloat()
                val orbit = radius * (1.42f + 0.12f * sin(p * PI * 2.0 + index).toFloat())
                val point = Offset(center.x + cos(angle) * orbit, center.y + sin(angle) * orbit)
                drawCircle(scene.accent.copy(alpha = 0.35f + 0.45f * p), radius * (0.025f + (index % 3) * 0.008f), point)
            }

            val line = radius * 0.055f
            when (scene) {
                NexCutTransitionScene.Motion -> {
                    val sway = sin(p * PI * 2.0).toFloat() * radius * 0.10f
                    val head = Offset(center.x + sway, center.y - radius * 0.68f)
                    val neck = Offset(center.x + sway, center.y - radius * 0.30f)
                    val hip = Offset(center.x - sway * 0.35f, center.y + radius * 0.36f)
                    val shoulderL = Offset(neck.x - radius * 0.38f, neck.y + radius * 0.12f)
                    val shoulderR = Offset(neck.x + radius * 0.38f, neck.y + radius * 0.12f)
                    val elbowL = Offset(shoulderL.x - radius * 0.28f, shoulderL.y + radius * (0.24f + 0.08f * p))
                    val elbowR = Offset(shoulderR.x + radius * 0.28f, shoulderR.y - radius * (0.10f + 0.16f * p))
                    val handL = Offset(elbowL.x - radius * 0.18f, elbowL.y + radius * 0.22f)
                    val handR = Offset(elbowR.x + radius * 0.18f, elbowR.y - radius * 0.10f)
                    val kneeL = Offset(hip.x - radius * 0.24f, hip.y + radius * 0.38f)
                    val kneeR = Offset(hip.x + radius * 0.24f, hip.y + radius * 0.38f)
                    val footL = Offset(kneeL.x - radius * 0.12f, kneeL.y + radius * 0.30f)
                    val footR = Offset(kneeR.x + radius * 0.12f, kneeR.y + radius * 0.30f)
                    val joints = listOf(
                        neck to hip, neck to shoulderL, shoulderL to elbowL, elbowL to handL,
                        neck to shoulderR, shoulderR to elbowR, elbowR to handR,
                        hip to kneeL, kneeL to footL, hip to kneeR, kneeR to footR,
                    )
                    joints.forEach { (a, b) ->
                        drawLine(scene.accent, a, b, line, cap = StrokeCap.Round)
                    }
                    drawCircle(Color.White, radius * 0.20f, head)
                    listOf(neck, hip, shoulderL, shoulderR, elbowL, elbowR, kneeL, kneeR).forEach {
                        drawCircle(scene.accent, radius * 0.075f, it)
                    }
                }
                NexCutTransitionScene.Graphics -> {
                    val points = listOf(
                        Offset(center.x, center.y - radius * 0.70f),
                        Offset(center.x + radius * 0.68f, center.y - radius * 0.12f),
                        Offset(center.x + radius * 0.42f, center.y + radius * 0.62f),
                        Offset(center.x - radius * 0.42f, center.y + radius * 0.62f),
                        Offset(center.x - radius * 0.68f, center.y - radius * 0.12f),
                    )
                    points.forEachIndexed { index, point ->
                        val next = points[(index + 1) % points.size]
                        drawLine(scene.accent.copy(alpha = 0.85f), point, next, line)
                        drawLine(Color.White.copy(alpha = 0.22f), center, point, line * 0.65f)
                        drawCircle(Color.White, radius * 0.105f, point)
                    }
                    drawCircle(scene.accent, radius * 0.22f, center)
                    drawCircle(Color.White, radius * 0.07f, center)
                }
                NexCutTransitionScene.Return -> {
                    drawArc(
                        color = scene.accent,
                        startAngle = -70f + p * 70f,
                        sweepAngle = 285f,
                        useCenter = false,
                        topLeft = Offset(center.x - radius * 0.70f, center.y - radius * 0.70f),
                        size = Size(radius * 1.40f, radius * 1.40f),
                        style = Stroke(width = line * 1.7f, cap = StrokeCap.Round),
                    )
                    val arrow = Path().apply {
                        moveTo(center.x + radius * 0.56f, center.y - radius * 0.48f)
                        lineTo(center.x + radius * 0.86f, center.y - radius * 0.45f)
                        lineTo(center.x + radius * 0.68f, center.y - radius * 0.18f)
                    }
                    drawPath(arrow, scene.accent, style = Stroke(width = line * 1.7f, cap = StrokeCap.Round))
                    drawRoundRect(
                        Color.White.copy(alpha = 0.90f),
                        topLeft = Offset(center.x - radius * 0.28f, center.y - radius * 0.28f),
                        size = Size(radius * 0.56f, radius * 0.56f),
                        cornerRadius = CornerRadius(radius * 0.12f),
                    )
                    drawCircle(scene.accent, radius * 0.10f, center)
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = (0.65f + 0.35f * p).coerceIn(0f, 1f)
            },
        ) {
            Spacer(Modifier.height(220.dp))
            Text(
                text = scene.title,
                color = Color(0xFFFFF8FF),
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = scene.subtitle,
                color = Color(0xFFB7A9CE),
                fontSize = 12.sp,
                letterSpacing = 0.5.sp,
            )
            Spacer(Modifier.height(22.dp))
            Box(
                Modifier.width(74.dp).height(3.dp).background(Color.White.copy(alpha = 0.16f)),
            ) {
                Box(
                    Modifier.width((74f * p).dp).height(3.dp).background(scene.accent),
                )
            }
        }
    }
}
