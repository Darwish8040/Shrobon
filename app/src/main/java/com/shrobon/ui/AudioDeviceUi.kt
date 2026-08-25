package com.shrobon.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.shrobon.R
import com.shrobon.audio.AudioDeviceDirection
import com.shrobon.audio.AudioDeviceKind
import com.shrobon.audio.AudioDeviceOption
import com.shrobon.audio.AudioDeviceSnapshot
import com.shrobon.ui.components.ShrobonBatteryIndicator
import com.shrobon.ui.theme.ShrobonSpacing

@Composable
fun AudioDevicePickerDialog(
    direction: AudioDeviceDirection,
    devices: AudioDeviceSnapshot,
    selectedKey: String?,
    onSelect: (AudioDeviceOption?) -> Unit,
    onDismiss: () -> Unit,
) {
    val options = if (direction == AudioDeviceDirection.Input) devices.inputs else devices.outputs
    val selectedOption = if (direction == AudioDeviceDirection.Input) {
        devices.inputForKey(selectedKey)
    } else {
        devices.outputForKey(selectedKey)
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = localizedStringResource(
                    if (direction == AudioDeviceDirection.Input) R.string.microphone
                    else R.string.audio_output,
                ),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            LazyColumn {
                item {
                    DeviceOptionRow(
                        label = localizedStringResource(R.string.automatic),
                        selected = selectedKey == null,
                        onClick = { onSelect(null) },
                    )
                }
                items(options, key = AudioDeviceOption::preferenceKey) { option ->
                    DeviceOptionRow(
                        label = audioDeviceLabel(option),
                        batteryPercentage = option.batteryPercentage,
                        selected = selectedOption?.kind == option.kind,
                        onClick = { onSelect(option) },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = ShrobonSpacing.compactTouchTarget),
            ) {
                Text(
                    text = localizedStringResource(R.string.cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
private fun DeviceOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    batteryPercentage: Int? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = ShrobonSpacing.small, vertical = ShrobonSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(modifier = Modifier.width(ShrobonSpacing.medium))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        if (batteryPercentage != null) {
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            BluetoothBatteryIndicator(batteryPercentage)
        }
    }
}

@Composable
fun BluetoothBatteryIndicator(batteryPercentage: Int, modifier: Modifier = Modifier) {
    ShrobonBatteryIndicator(batteryPercentage = batteryPercentage, modifier = modifier)
}

@Composable
fun selectedDeviceLabel(
    direction: AudioDeviceDirection,
    devices: AudioDeviceSnapshot,
    selectedKey: String?,
): String {
    if (selectedKey == null) return localizedStringResource(R.string.automatic)
    val option = if (direction == AudioDeviceDirection.Input) {
        devices.inputForKey(selectedKey)
    } else {
        devices.outputForKey(selectedKey)
    }
    return option?.let { audioDeviceLabel(it) }
        ?: localizedStringResource(R.string.selected_device_unavailable)
}

@Composable
fun routedDeviceLabel(option: AudioDeviceOption?): String = option?.let {
    audioDeviceLabel(it)
} ?: localizedStringResource(R.string.system_selected_route)

@Composable
fun audioDeviceLabel(option: AudioDeviceOption): String {
    return localizedStringResource(
        when (option.kind) {
            AudioDeviceKind.PhoneMicrophone -> R.string.phone_microphone
            AudioDeviceKind.WiredMicrophone -> R.string.wired_headset_microphone
            AudioDeviceKind.UsbMicrophone -> R.string.usb_microphone
            AudioDeviceKind.BluetoothMicrophone -> R.string.bluetooth_headset_microphone
            AudioDeviceKind.OtherInput -> R.string.other_microphone
            AudioDeviceKind.WiredHeadphones -> R.string.wired_headphones
            AudioDeviceKind.UsbAudio -> R.string.usb_audio
            AudioDeviceKind.BluetoothAudio -> R.string.bluetooth_audio
            AudioDeviceKind.HearingDevice -> R.string.hearing_device
            AudioDeviceKind.PhoneSpeaker -> R.string.phone_speaker
            AudioDeviceKind.OtherOutput -> R.string.other_audio_output
        },
    )
}

@Composable
fun BluetoothLatencyDialog(onAcknowledge: () -> Unit) {
    AlertDialog(
        onDismissRequest = onAcknowledge,
        title = {
            Text(
                text = localizedStringResource(R.string.bluetooth_delay_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Text(
                text = localizedStringResource(R.string.bluetooth_delay_message),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onAcknowledge,
                modifier = Modifier.heightIn(min = ShrobonSpacing.compactTouchTarget),
            ) {
                Text(
                    text = localizedStringResource(R.string.got_it),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}
