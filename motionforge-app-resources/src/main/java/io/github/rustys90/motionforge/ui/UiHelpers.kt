package io.github.rustys90.motionforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

val Accent = Color(0xFF7C5CFF)
val AccentDim = Color(0xFF3E3577)
val PanelBg = Color(0xFF1D1A26)
val Gold = Color(0xFFD6A93B)

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        color = Color(0xFF9E93C9),
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
    )
}

@Composable
fun RowDivider() {
    Divider(color = Color(0xFF2E2940), thickness = 1.dp, modifier = Modifier.padding(vertical = 2.dp))
}

/** A labelled text field that commits a Float on Done. */
@Composable
fun NumberField(
    label: String,
    value: Float,
    onCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
    decimals: Int = 1,
    min: Float = Float.NEGATIVE_INFINITY,
    max: Float = Float.POSITIVE_INFINITY
) {
    var text by remember(value) { mutableStateOf(formatFloat(value, decimals)) }
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        label = { Text(label, fontSize = 10.sp) },
        modifier = modifier,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodySmall,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = {
            text.toFloatOrNull()?.let { onCommit(it.coerceIn(min, max)) }
        })
    )
}

fun formatFloat(v: Float, decimals: Int): String =
    "%.${decimals}f".format(v)

/** Simple labelled dropdown. */
@Composable
fun <T> LabelDropdown(
    label: String,
    options: List<Pair<String, T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier) {
        Text(label, fontSize = 10.sp, color = Color(0xFF9E93C9))
        Box(
            Modifier
                .fillMaxWidth()
                .background(PanelBg, MaterialTheme.shapes.small)
                .border(1.dp, Color(0xFF3A3452), MaterialTheme.shapes.small)
                .clickable { expanded = true }
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Text(
                options.firstOrNull { it.second == selected }?.first ?: "",
                fontSize = 13.sp,
                color = Color.White
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (text, value) ->
                DropdownMenuItem(
                    text = { Text(text, fontSize = 13.sp) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}

/** Swatch color picker with a few presets. */
@Composable
fun ColorPickerRow(
    label: String,
    color: Int,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val presets = listOf(
        0xFF7C5CFF.toInt(), 0xFF38AECC.toInt(), 0xFFD6A93B.toInt(),
        0xFFC42B22.toInt(), 0xFF4CAF50.toInt(), 0xFFFF6B9D.toInt(),
        0xFFFFFFFF.toInt(), 0xFF9AA0B4.toInt(), 0xFF000000.toInt()
    )
    Column(modifier) {
        Text(label, fontSize = 10.sp, color = Color(0xFF9E93C9))
        Spacer(Modifier.height(4.dp))
        LazyRow {
            items(presets) { c ->
                Box(
                    Modifier
                        .padding(3.dp)
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(Color(c))
                        .border(
                            width = if (c == color) 3.dp else 1.dp,
                            color = if (c == color) Accent else Color(0xFF3A3452),
                            shape = CircleShape
                        )
                        .clickable { onPick(c) }
                )
            }
        }
    }
}
