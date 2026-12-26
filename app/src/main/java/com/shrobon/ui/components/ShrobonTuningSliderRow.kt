package com.shrobon.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import com.shrobon.ui.theme.ShrobonSpacing

@Composable
fun ShrobonTuningSliderRow(
    title: String,
    valueDisplay: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth(),
    ) {
        ShrobonLabelValue(
            title = title,
            value = valueDisplay,
            titleStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            valueStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
            titleColor = MaterialTheme.colorScheme.onSurface,
            valueColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(modifier = Modifier.height(ShrobonSpacing.small))
        ShrobonSlider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    contentDescription = title
                    stateDescription = valueDisplay
                },
        )
    }
}
