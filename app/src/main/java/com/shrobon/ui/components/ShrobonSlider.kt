package com.shrobon.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShrobonSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    centered: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Slider(
        value = value.coerceIn(valueRange),
        onValueChange = onValueChange,
        valueRange = valueRange,
        steps = steps,
        onValueChangeFinished = onValueChangeFinished,
        modifier = modifier.height(48.dp),
        thumb = {
            Canvas(Modifier.size(30.dp)) {
                drawCircle(colors.surface)
                drawCircle(colors.primary, radius = size.minDimension / 2 - 2.dp.toPx(), style = Stroke(4.dp.toPx()))
            }
        },
        track = { state ->
            Canvas(Modifier.fillMaxWidth().height(14.dp)) {
                val fraction = ((state.value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
                val start = Offset(if (rtl) size.width else 0f, center.y)
                val end = Offset(if (rtl) 0f else size.width, center.y)
                drawLine(colors.outline.copy(alpha = .4f), start, end, size.height, StrokeCap.Round)
                if (fraction > 0f || centered) drawLine(
                    colors.primary, if (centered) center else start,
                    Offset(if (rtl) size.width * (1 - fraction) else size.width * fraction, center.y),
                    size.height, StrokeCap.Round,
                )
                if (centered) drawLine(colors.outline, Offset(center.x, 2.dp.toPx()),
                    Offset(center.x, size.height - 2.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            }
        },
    )
}
