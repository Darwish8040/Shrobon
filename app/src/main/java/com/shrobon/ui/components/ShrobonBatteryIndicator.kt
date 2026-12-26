package com.shrobon.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrobon.R
import com.shrobon.ui.localizedStringResource

// Battery indicator
@Composable
fun ShrobonBatteryIndicator(
    batteryPercentage: Int,
    modifier: Modifier = Modifier,
) {
    val level = batteryPercentage.coerceIn(0, 100)
    val outlineColor = MaterialTheme.colorScheme.outline
    val fillColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val description = localizedStringResource(R.string.bluetooth_battery_level, level)

    Row(
        modifier = modifier.semantics { contentDescription = description },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Battery body
        Box(
            modifier = Modifier.sizeIn(minWidth = 50.dp, minHeight = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val strokeWidth = 1.5.dp.toPx()
                drawRoundRect(
                    color = outlineColor,
                    topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f),
                    size = Size(size.width - strokeWidth, size.height - strokeWidth),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(strokeWidth),
                )
                val innerPadding = 2.5.dp.toPx()
                val maxFillWidth = size.width - innerPadding * 2f
                val fillWidth = maxFillWidth * level / 100f
                if (fillWidth > 0f) {
                    drawRoundRect(
                        color = fillColor,
                        topLeft = Offset(innerPadding, innerPadding),
                        size = Size(fillWidth, size.height - innerPadding * 2f),
                        cornerRadius = CornerRadius(2.dp.toPx()),
                    )
                }
            }

            Text(
                text = "$level%",
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(
                        alignment = LineHeightStyle.Alignment.Center,
                        trim = LineHeightStyle.Trim.Both,
                    ),
                    textAlign = TextAlign.Center,
                ),
            )
        }

        // Battery terminal
        Canvas(
            modifier = Modifier.size(width = 3.dp, height = 8.dp),
        ) {
            drawRoundRect(
                color = outlineColor,
                topLeft = Offset(0.5.dp.toPx(), 0f),
                size = Size(2.dp.toPx(), size.height),
                cornerRadius = CornerRadius(1.dp.toPx()),
            )
        }
    }
}
