package com.shrobon.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp

@Composable
fun ShrobonLabelValue(
    title: String,
    value: String,
    titleStyle: TextStyle,
    valueStyle: TextStyle,
    titleColor: Color,
    valueColor: Color,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val gap = with(LocalDensity.current) { 12.dp.roundToPx() }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val titleWidth = measurer.measure(title, titleStyle, softWrap = false, maxLines = 1).size.width
        val valueWidth = measurer.measure(value, valueStyle, softWrap = false, maxLines = 1).size.width
        if (titleWidth + valueWidth + gap > constraints.maxWidth) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = titleColor, style = titleStyle)
                Text(value, color = valueColor, style = valueStyle, modifier = Modifier.align(Alignment.End))
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title, color = titleColor, style = titleStyle, modifier = Modifier.weight(1f))
                Text(value, color = valueColor, style = valueStyle)
            }
        }
    }
}
