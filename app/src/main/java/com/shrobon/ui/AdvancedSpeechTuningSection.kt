package com.shrobon.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.shrobon.R
import com.shrobon.data.AppSettings
import com.shrobon.data.SpeechTuningControl
import com.shrobon.ui.components.ShrobonDivider
import com.shrobon.ui.components.ShrobonPreferenceRow
import com.shrobon.ui.components.ShrobonSection
import com.shrobon.ui.components.ShrobonTuningSliderRow
import com.shrobon.ui.theme.ShrobonSpacing
import kotlin.math.roundToInt

@Composable
internal fun AdvancedSpeechTuningSection(settings: AppSettings, onEvent: (SettingsEvent) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    ShrobonSection(title = localizedStringResource(R.string.advanced_speech_tuning), iconResource = R.drawable.ic_tune) {
        ShrobonPreferenceRow(
            title = localizedStringResource(R.string.advanced_speech_tuning),
            onClick = { expanded = !expanded },
            trailingContent = {
                Icon(if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    localizedStringResource(if (expanded) R.string.collapse else R.string.expand))
            },
        )
        if (expanded) {
            Column(
                modifier = Modifier.padding(ShrobonSpacing.medium),
                verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.medium),
            ) {
                SpeechTuningControl.entries.forEachIndexed { index, control ->
                    if (index > 0) ShrobonDivider()
                    val title = when (control) {
                        SpeechTuningControl.Suppression -> R.string.tuning_suppression
                        SpeechTuningControl.PresenceGain -> R.string.tuning_presence
                        SpeechTuningControl.PresenceFrequency -> R.string.tuning_presence_frequency
                        SpeechTuningControl.LowMidCut -> R.string.tuning_low_mid
                        SpeechTuningControl.LowMidFrequency -> R.string.tuning_low_mid_frequency
                        SpeechTuningControl.OutputGain -> R.string.tuning_output
                    }
                    val value = control.value(settings)
                    val display = when (control) {
                        SpeechTuningControl.Suppression -> localizedStringResource(R.string.hearing_volume_percent, value)
                        SpeechTuningControl.PresenceFrequency, SpeechTuningControl.LowMidFrequency ->
                            localizedStringResource(R.string.tuning_hz, value)
                        SpeechTuningControl.LowMidCut -> localizedStringResource(R.string.tuning_db, -value / 10f)
                        else -> localizedStringResource(R.string.tuning_db, value / 10f)
                    }
                    ShrobonTuningSliderRow(
                        title = localizedStringResource(title),
                        valueDisplay = display,
                        value = value.toFloat(),
                        valueRange = control.range.first.toFloat()..control.range.last.toFloat(),
                        steps = (control.range.last - control.range.first) / control.step - 1,
                        onValueChange = { raw ->
                            val stepped = control.sanitize(
                                ((raw - control.range.first) / control.step).roundToInt() * control.step + control.range.first,
                            )
                            if (stepped != value) onEvent(SettingsEvent.SpeechTuningChanged(control, stepped))
                        },
                    )
                }
                ShrobonDivider()
                OutlinedButton(
                    onClick = { onEvent(SettingsEvent.ResetSpeechTuning) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = ShrobonSpacing.minTouchTarget),
                ) {
                    Text(localizedStringResource(R.string.reset_tuning_defaults))
                }
            }
        }
    }
}
