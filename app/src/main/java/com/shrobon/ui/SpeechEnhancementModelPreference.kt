package com.shrobon.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shrobon.R
import com.shrobon.audio.NativeAudioEngine
import com.shrobon.data.SpeechEnhancementModel
import com.shrobon.ui.theme.LocalShrobonDarkTheme
import com.shrobon.ui.theme.LocalShrobonHighContrast
import com.shrobon.ui.theme.ShrobonSpacing

@Composable
internal fun SpeechEnhancementModelPreference(
    selectedModel: SpeechEnhancementModel,
    onModelSelected: (SpeechEnhancementModel) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val inspectionMode = LocalInspectionMode.current
    val niraSupported = remember(inspectionMode) {
        !inspectionMode && NativeAudioEngine.isNiraSupported()
    }
    val title = localizedStringResource(R.string.noise_cancellation_model)
    val cancelLabel = localizedStringResource(R.string.cancel)
    val requirements = localizedStringResource(R.string.nira_requirements)
    val options = SpeechEnhancementModel.entries.map { model ->
        ModelOption(
            model = model,
            label = localizedStringResource(
                if (model == SpeechEnhancementModel.Nira) R.string.speech_enhancement_model_nira
                else R.string.speech_enhancement_model_gtcrn,
            ),
            badge = localizedStringResource(
                if (model == SpeechEnhancementModel.Nira) R.string.model_quality else R.string.model_fast,
            ),
            color = speechEnhancementModelColor(model),
            enabled = model != SpeechEnhancementModel.Nira || niraSupported,
        )
    }
    val selected = options.first { it.model == selectedModel }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ShrobonSpacing.twoLineRowHeight)
            .clickable(role = Role.Button) { showPicker = true }
            .padding(horizontal = ShrobonSpacing.medium, vertical = ShrobonSpacing.small),
        verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.extraSmall),
    ) {
        Text(
            text = title,
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = ImageVector.vectorResource(
                    if (selectedModel == SpeechEnhancementModel.Nira) R.drawable.ic_model_quality
                    else R.drawable.ic_model_fast,
                ),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = selected.color,
            )
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            Text(
                text = selected.label,
                modifier = Modifier.weight(1f),
                color = selected.color,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            ModelBadge(selected.badge, selected.color)
        }
        if (!selected.enabled) {
            Text(
                text = requirements,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
            text = {
                LazyColumn(modifier = Modifier.selectableGroup()) {
                    items(options, key = { it.model }) { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 64.dp)
                                .selectable(
                                    selected = option.model == selectedModel,
                                    enabled = option.enabled,
                                    role = Role.RadioButton,
                                    onClick = {
                                        if (option.enabled) {
                                            showPicker = false
                                            onModelSelected(option.model)
                                        }
                                    },
                                )
                                .padding(horizontal = ShrobonSpacing.small, vertical = ShrobonSpacing.small),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = option.model == selectedModel,
                                onClick = null,
                                enabled = option.enabled,
                            )
                            Spacer(modifier = Modifier.width(ShrobonSpacing.medium))
                            Icon(
                                painter = painterResource(
                                    if (option.model == SpeechEnhancementModel.Nira) R.drawable.ic_model_quality
                                    else R.drawable.ic_model_fast,
                                ),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp).testTag(
                                    if (option.model == SpeechEnhancementModel.Nira) "nira-quality-icon"
                                    else "gtcrn-fast-icon",
                                ),
                                tint = option.color,
                            )
                            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.extraSmall),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = option.label,
                                        modifier = Modifier.weight(1f),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = option.color,
                                    )
                                    Spacer(modifier = Modifier.width(ShrobonSpacing.small))
                                    ModelBadge(option.badge, option.color)
                                }
                                if (!option.enabled) {
                                    Text(
                                        text = requirements,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(
                    onClick = { showPicker = false },
                    modifier = Modifier.heightIn(min = ShrobonSpacing.compactTouchTarget),
                ) {
                    Text(cancelLabel, style = MaterialTheme.typography.labelLarge)
                }
            },
        )
    }
}

private data class ModelOption(
    val model: SpeechEnhancementModel,
    val label: String,
    val badge: String,
    val color: Color,
    val enabled: Boolean,
)

@Composable
private fun speechEnhancementModelColor(model: SpeechEnhancementModel): Color {
    if (model != SpeechEnhancementModel.Nira) return MaterialTheme.colorScheme.onSurface
    return when {
        LocalShrobonHighContrast.current && LocalShrobonDarkTheme.current -> Color(0xFFFFE09A)
        LocalShrobonHighContrast.current -> Color(0xFF634400)
        LocalShrobonDarkTheme.current -> Color(0xFFF4C66B)
        else -> Color(0xFF805B00)
    }
}

@Composable
private fun ModelBadge(label: String, color: Color) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = Color.Transparent,
        border = BorderStroke(1.dp, color),
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            color = color,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
