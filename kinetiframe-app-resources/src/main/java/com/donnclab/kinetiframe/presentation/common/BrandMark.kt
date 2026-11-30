package com.donnclab.kinetiframe.presentation.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.stringResource
import com.donnclab.kinetiframe.presentation.R

/** NexCut's static film/play mark. No inherited bouncing-ball artwork or animation. */
@Composable
fun BrandMark(modifier: Modifier = Modifier, contentDescription: String? = null) {
    val brand = MaterialTheme.colorScheme.primary
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics { this.contentDescription = contentDescription }
    } else {
        Modifier
    }
    Canvas(modifier.then(semanticsModifier)) {
        val inset = size.minDimension * 0.12f
        drawRoundRect(
            color = brand,
            topLeft = Offset(inset, inset),
            size = Size(size.width - inset * 2f, size.height - inset * 2f),
            cornerRadius = CornerRadius(size.minDimension * 0.18f),
        )
        val play = Path().apply {
            moveTo(size.width * 0.43f, size.height * 0.30f)
            lineTo(size.width * 0.70f, size.height * 0.50f)
            lineTo(size.width * 0.43f, size.height * 0.70f)
            close()
        }
        drawPath(play, Color.White)
    }
}

/** NexCut wordmark used by the animation workspace's shared top bar. */
@Composable
fun BrandWordmark(modifier: Modifier = Modifier) {
    Text(
        text = "NexCut",
        modifier = modifier,
        color = MaterialTheme.colorScheme.onSurface,
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        maxLines = 1,
    )
}

/** NexCut launcher-style badge used throughout the animation workspace. */
@Composable
fun BrandBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(contentAlignment = Alignment.Center) {
            BrandMark(
                modifier = Modifier.fillMaxSize().padding(7.dp),
                contentDescription = stringResource(R.string.brand_name),
            )
        }
    }
}
