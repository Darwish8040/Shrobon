package com.shrobon.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shrobon.R
import com.shrobon.audio.AudioDeviceDirection
import com.shrobon.audio.AudioDeviceOption
import com.shrobon.audio.AudioDeviceSnapshot
import com.shrobon.audio.AudioSafetyPolicy
import com.shrobon.audio.HearingVolumePreview
import com.shrobon.data.AppSettings
import com.shrobon.data.LanguagePreference
import com.shrobon.data.SpeechEnhancementModel
import com.shrobon.data.SpeechTuningControl
import com.shrobon.data.TextSizePreference
import com.shrobon.data.ThemePreference
import com.shrobon.data.WarningAcknowledgement
import com.shrobon.ui.components.ShrobonBalanceSliderRow
import com.shrobon.ui.components.ShrobonBatteryIndicator
import com.shrobon.ui.components.ShrobonCard
import com.shrobon.ui.components.ShrobonDivider
import com.shrobon.ui.components.ShrobonPreferenceRow
import com.shrobon.ui.components.ShrobonScreenHeader
import com.shrobon.ui.components.ShrobonSection
import com.shrobon.ui.components.ShrobonSegmentedChoiceRow
import com.shrobon.ui.components.ShrobonSliderRow
import com.shrobon.ui.components.ShrobonToggleRow
import com.shrobon.ui.theme.LocalShrobonExtraColors
import com.shrobon.ui.theme.ShrobonSpacing
import com.shrobon.ui.theme.ShrobonTheme

sealed interface SettingsEvent {
    data class ThemeChanged(val value: ThemePreference) : SettingsEvent
    data class TextSizeChanged(val value: TextSizePreference) : SettingsEvent
    data class HighContrastChanged(val value: Boolean) : SettingsEvent
    data class HearingVolumeChanged(val value: Int) : SettingsEvent
    data class HapticFeedbackChanged(val value: Boolean) : SettingsEvent
    data class BalanceChanged(val value: Int) : SettingsEvent
    data class LeftVolumeChanged(val value: Int) : SettingsEvent
    data class RightVolumeChanged(val value: Int) : SettingsEvent
    data class AdvancedModeChanged(val value: Boolean) : SettingsEvent
    data class LanguageChanged(val value: LanguagePreference) : SettingsEvent
    data class WarningAcknowledged(val value: Boolean) : SettingsEvent
    data class SpeechEnhancementChanged(val value: Boolean) : SettingsEvent
    data class SpeechEnhancementModelChanged(val value: SpeechEnhancementModel) : SettingsEvent
    data class VolumeBoosterChanged(val value: Boolean) : SettingsEvent
    data class VolumeBoosterLevelChanged(val value: Int) : SettingsEvent
    data class ExtendedGainChanged(val value: Boolean) : SettingsEvent
    data class StartOnConnectChanged(val value: Boolean) : SettingsEvent
    data class SpeechTuningChanged(val control: com.shrobon.data.SpeechTuningControl, val value: Int) : SettingsEvent
    data object ResetSpeechTuning : SettingsEvent
    data object ResetAll : SettingsEvent
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onEvent: (SettingsEvent) -> Unit,
    onBack: () -> Unit,
    onLicenses: () -> Unit,
    onPrivacy: () -> Unit,
    onOpenDiagnosticConsole: () -> Unit,
    modifier: Modifier = Modifier,
    audioDevices: AudioDeviceSnapshot = AudioDeviceSnapshot(),
    onMicrophoneSelected: (AudioDeviceOption?) -> Unit = {},
    onOutputSelected: (AudioDeviceOption?) -> Unit = {},
    onBluetoothBatteryPermissionRequest: () -> Unit = {},
) {
    var selectionDialog by rememberSaveable { mutableStateOf<SelectionDialog?>(null) }
    var deviceDialog by rememberSaveable { mutableStateOf<AudioDeviceDirection?>(null) }
    var showGuidance by rememberSaveable { mutableStateOf(false) }
    var showResetConfirmation by rememberSaveable { mutableStateOf(false) }
    var showBoosterPreview by rememberSaveable { mutableStateOf(false) }
    var showExtendedGainWarning by rememberSaveable { mutableStateOf(false) }
    var boosterPreviewLevel by rememberSaveable {
        mutableIntStateOf(AudioSafetyPolicy.InitialBoosterLevel)
    }
    var previewFailed by rememberSaveable { mutableStateOf(false) }
    val hapticFeedback = LocalHapticFeedback.current
    val context = LocalContext.current
    val extraColors = LocalShrobonExtraColors.current
    val inspectionMode = LocalInspectionMode.current
    val isNira = settings.speechEnhancementModel == SpeechEnhancementModel.Nira
    val niraSelected by rememberUpdatedState(isNira)
    val previewPlayer = remember(context, inspectionMode) {
        if (inspectionMode) null else HearingVolumePreview(context)
    }
    val previewReady = previewPlayer?.ready?.collectAsState()?.value ?: false
    val selectedPreviewOutput = audioDevices
        .outputForKey(settings.preferredOutputDeviceKey)
        ?.takeIf(AudioDeviceOption::isHeadphoneOutput)
    val previewOutput = selectedPreviewOutput ?: if (
        settings.preferredOutputDeviceKey == null
    ) {
        audioDevices.outputs.firstOrNull(AudioDeviceOption::isHeadphoneOutput)
    } else {
        null
    }
    val maximumHearingVolume = if (isNira) 300 else AudioSafetyPolicy.maximumHearingVolume(
        boosterEnabled = settings.volumeBooster,
        boosterLevel = settings.volumeBoosterLevel,
        extendedGainEnabled = settings.extendedGain,
    )

    DisposableEffect(previewPlayer) {
        onDispose { previewPlayer?.close() }
    }

    LaunchedEffect(isNira) {
        if (isNira) {
            previewPlayer?.stopPreview()
            showBoosterPreview = false
            showExtendedGainWarning = false
        }
    }

    fun dispatch(event: SettingsEvent) {
        val changesAudioTuning = when (event) {
            is SettingsEvent.BalanceChanged,
            is SettingsEvent.LeftVolumeChanged,
            is SettingsEvent.RightVolumeChanged,
            is SettingsEvent.AdvancedModeChanged,
            is SettingsEvent.SpeechEnhancementChanged,
            is SettingsEvent.VolumeBoosterChanged,
            is SettingsEvent.VolumeBoosterLevelChanged,
            is SettingsEvent.ExtendedGainChanged,
            SettingsEvent.ResetSpeechTuning -> true
            is SettingsEvent.SpeechTuningChanged -> event.control != SpeechTuningControl.Suppression
            else -> false
        }
        if (niraSelected && changesAudioTuning) return
        val shouldHaptic = settings.hapticFeedback ||
            event == SettingsEvent.HapticFeedbackChanged(true)
        if (shouldHaptic) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        onEvent(event)
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentPadding = PaddingValues(
                start = ShrobonSpacing.screenHorizontal,
                top = ShrobonSpacing.small,
                end = ShrobonSpacing.screenHorizontal,
                bottom = ShrobonSpacing.extraLarge,
            ),
            verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.sectionGap),
        ) {
            item {
                ShrobonScreenHeader(
                    title = localizedStringResource(R.string.settings),
                    onBack = onBack,
                )
            }

            // Hearing
            item {
                ShrobonSection(title = localizedStringResource(R.string.settings_hearing), iconResource = R.drawable.ic_ear_on) {
                    ShrobonSliderRow(
                        title = localizedStringResource(R.string.hearing_volume),
                        value = settings.playbackVolume,
                        valueRange = 0f..maximumHearingVolume.toFloat(),
                        valueLabel = localizedStringResource(
                            R.string.hearing_volume_percent,
                            settings.playbackVolume,
                        ),
                        step = 5,
                        onValueChange = { dispatch(SettingsEvent.HearingVolumeChanged(it)) },
                        onDecrease = {
                            dispatch(
                                SettingsEvent.HearingVolumeChanged(
                                    (settings.playbackVolume - 5).coerceAtLeast(0),
                                ),
                            )
                        },
                        onIncrease = {
                            dispatch(
                                SettingsEvent.HearingVolumeChanged(
                                    (settings.playbackVolume + 5).coerceAtMost(maximumHearingVolume),
                                ),
                            )
                        },
                    )
                    ShrobonDivider()
                    if (isNira) {
                        Column(modifier = Modifier.padding(ShrobonSpacing.medium)) {
                            NoiseCancellationSlider(
                                noiseSuppressionLevel = settings.noiseSuppressionLevel,
                                onNoiseSuppressionLevelChange = {
                                    dispatch(SettingsEvent.SpeechTuningChanged(SpeechTuningControl.Suppression, it))
                                },
                            )
                        }
                    } else {
                        ShrobonBalanceSliderRow(
                            balance = settings.balance,
                            onBalanceChange = { dispatch(SettingsEvent.BalanceChanged(it)) },
                        )
                        ShrobonDivider()
                        ShrobonToggleRow(
                            title = localizedStringResource(R.string.automatic_speech_enhancement),
                            checked = settings.automaticSpeechEnhancement,
                            onCheckedChange = {
                                dispatch(SettingsEvent.SpeechEnhancementChanged(it))
                            },
                        )
                    }
                    ShrobonDivider()
                    SpeechEnhancementModelPreference(
                        selectedModel = settings.speechEnhancementModel,
                        onModelSelected = {
                            dispatch(SettingsEvent.SpeechEnhancementModelChanged(it))
                        },
                    )
                }
            }

            // Audio devices
            item {
                ShrobonSection(title = localizedStringResource(R.string.settings_audio), iconResource = R.drawable.ic_headphones) {
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.microphone),
                        summary = selectedDeviceLabel(
                            AudioDeviceDirection.Input,
                            audioDevices,
                            settings.preferredMicrophoneDeviceKey,
                        ),
                        onClick = {
                            if (audioDevices.inputs.any(AudioDeviceOption::isBluetooth)) {
                                onBluetoothBatteryPermissionRequest()
                            }
                            deviceDialog = AudioDeviceDirection.Input
                        },
                    )
                    ShrobonDivider()
                    val outputBattery = audioDevices
                        .outputForKey(settings.preferredOutputDeviceKey)
                        ?.batteryPercentage
                    val outputOption = audioDevices.outputForKey(settings.preferredOutputDeviceKey)
                    val isOutputUnavailable = settings.preferredOutputDeviceKey != null && outputOption == null

                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.audio_output),
                        summary = selectedDeviceLabel(
                            AudioDeviceDirection.Output,
                            audioDevices,
                            settings.preferredOutputDeviceKey,
                        ),
                        summaryColor = if (isOutputUnavailable) extraColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = {
                            if (audioDevices.outputs.any(AudioDeviceOption::isBluetooth)) {
                                onBluetoothBatteryPermissionRequest()
                            }
                            deviceDialog = AudioDeviceDirection.Output
                        },
                        trailingContent = if (outputBattery != null) {
                            { ShrobonBatteryIndicator(outputBattery) }
                        } else {
                            null
                        },
                    )
                    if (!isNira) {
                        ShrobonDivider()
                        ShrobonToggleRow(
                            title = localizedStringResource(R.string.volume_booster),
                            checked = settings.volumeBooster,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    boosterPreviewLevel = AudioSafetyPolicy.InitialBoosterLevel
                                    previewFailed = false
                                    showBoosterPreview = true
                                } else {
                                    dispatch(SettingsEvent.VolumeBoosterChanged(false))
                                }
                            },
                        )
                        if (settings.volumeBooster) {
                            ShrobonDivider()
                            ShrobonSegmentedChoiceRow(
                                title = localizedStringResource(R.string.booster_level),
                                selectedLevel = settings.volumeBoosterLevel,
                                maxLevel = AudioSafetyPolicy.maximumBoosterLevel(settings.extendedGain),
                                onLevelSelected = { level ->
                                    dispatch(SettingsEvent.VolumeBoosterLevelChanged(level))
                                },
                            )
                        }
                    }
                }
            }

            if (!isNira) {
                item {
                    AdvancedSpeechTuningSection(settings, ::dispatch)
                }
            }

            // Accessibility
            item {
                ShrobonSection(title = localizedStringResource(R.string.settings_accessibility), icon = Icons.Default.Person) {
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.language),
                        summary = languageLabel(settings.language),
                        onClick = { selectionDialog = SelectionDialog.Language },
                    )
                    ShrobonDivider()
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.text_size),
                        summary = textSizeLabel(settings.textSize),
                        onClick = { selectionDialog = SelectionDialog.TextSize },
                    )
                    ShrobonDivider()
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.theme),
                        summary = themeLabel(settings.theme),
                        onClick = { selectionDialog = SelectionDialog.Theme },
                    )
                    ShrobonDivider()
                    ShrobonToggleRow(
                        title = localizedStringResource(R.string.high_contrast),
                        checked = settings.highContrast,
                        onCheckedChange = { dispatch(SettingsEvent.HighContrastChanged(it)) },
                    )
                    ShrobonDivider()
                    ShrobonToggleRow(
                        title = localizedStringResource(R.string.haptic_feedback),
                        checked = settings.hapticFeedback,
                        onCheckedChange = { dispatch(SettingsEvent.HapticFeedbackChanged(it)) },
                    )
                }
            }

            // App behavior
            item {
                ShrobonSection(title = localizedStringResource(R.string.settings_behavior), icon = Icons.Default.Settings) {
                    ShrobonToggleRow(
                        title = localizedStringResource(R.string.start_when_device_connects),
                        checked = settings.startWhenDeviceConnects,
                        onCheckedChange = { dispatch(SettingsEvent.StartOnConnectChanged(it)) },
                    )
                    ShrobonDivider()
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.background_battery_guidance),
                        onClick = { showGuidance = true },
                    )
                }
            }

            // Advanced
            if (!isNira) item {
                ShrobonSection(title = localizedStringResource(R.string.settings_advanced), icon = Icons.Default.Build) {
                    ShrobonToggleRow(
                        title = localizedStringResource(R.string.enable_advanced_settings),
                        checked = settings.advancedMode,
                        onCheckedChange = { dispatch(SettingsEvent.AdvancedModeChanged(it)) },
                    )
                    AnimatedVisibility(
                        visible = settings.advancedMode,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically(),
                    ) {
                        Column {
                            ShrobonDivider()
                            ShrobonSliderRow(
                                title = localizedStringResource(R.string.left_volume),
                                value = settings.leftVolume,
                                valueRange = 0f..100f,
                                valueLabel = localizedStringResource(
                                    R.string.channel_volume_percent,
                                    settings.leftVolume,
                                ),
                                step = 5,
                                onValueChange = { dispatch(SettingsEvent.LeftVolumeChanged(it)) },
                                onDecrease = {
                                    dispatch(
                                        SettingsEvent.LeftVolumeChanged(
                                            (settings.leftVolume - 5).coerceAtLeast(0),
                                        ),
                                    )
                                },
                                onIncrease = {
                                    dispatch(
                                        SettingsEvent.LeftVolumeChanged(
                                            (settings.leftVolume + 5).coerceAtMost(100),
                                        ),
                                    )
                                },
                            )
                            ShrobonDivider()
                            ShrobonSliderRow(
                                title = localizedStringResource(R.string.right_volume),
                                value = settings.rightVolume,
                                valueRange = 0f..100f,
                                valueLabel = localizedStringResource(
                                    R.string.channel_volume_percent,
                                    settings.rightVolume,
                                ),
                                step = 5,
                                onValueChange = { dispatch(SettingsEvent.RightVolumeChanged(it)) },
                                onDecrease = {
                                    dispatch(
                                        SettingsEvent.RightVolumeChanged(
                                            (settings.rightVolume - 5).coerceAtLeast(0),
                                        ),
                                    )
                                },
                                onIncrease = {
                                    dispatch(
                                        SettingsEvent.RightVolumeChanged(
                                            (settings.rightVolume + 5).coerceAtMost(100),
                                        ),
                                    )
                                },
                            )
                            ShrobonDivider()
                            ShrobonToggleRow(
                                title = localizedStringResource(R.string.extended_gain),
                                checked = settings.extendedGain,
                                onCheckedChange = { enabled ->
                                    if (enabled) showExtendedGainWarning = true
                                    else dispatch(SettingsEvent.ExtendedGainChanged(false))
                                },
                            )
                        }
                    }
                }
            }

            // About
            item {
                ShrobonSection(title = localizedStringResource(R.string.settings_about), icon = Icons.Default.Info) {
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.licenses),
                        onClick = onLicenses,
                    )
                    ShrobonDivider()
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.privacy),
                        onClick = onPrivacy,
                    )
                    ShrobonDivider()
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.diagnostic_logs),
                        onClick = onOpenDiagnosticConsole,
                    )
                    ShrobonDivider()
                    ShrobonPreferenceRow(
                        title = localizedStringResource(R.string.reset_all_settings),
                        titleColor = MaterialTheme.colorScheme.error,
                        onClick = { showResetConfirmation = true },
                    )
                }
            }

            // Footer
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = ShrobonSpacing.medium),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = localizedStringResource(R.string.settings_credit_footer),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    selectionDialog?.let { dialog ->
        SelectionDialog(
            dialog = dialog,
            settings = settings,
            onSelect = { event ->
                dispatch(event)
                selectionDialog = null
            },
            onDismiss = { selectionDialog = null },
        )
    }

    deviceDialog?.let { direction ->
        AudioDevicePickerDialog(
            direction = direction,
            devices = audioDevices,
            selectedKey = if (direction == AudioDeviceDirection.Input) {
                settings.preferredMicrophoneDeviceKey
            } else {
                settings.preferredOutputDeviceKey
            },
            onSelect = { option ->
                if (direction == AudioDeviceDirection.Input) onMicrophoneSelected(option)
                else onOutputSelected(option)
                deviceDialog = null
            },
            onDismiss = { deviceDialog = null },
        )
    }

    if (showGuidance) {
        GuidanceDialog(
            acknowledged = WarningAcknowledgement.BackgroundBatteryGuidance in
                settings.warningAcknowledgements,
            onAcknowledgedChange = {
                dispatch(SettingsEvent.WarningAcknowledged(it))
            },
            onDismiss = { showGuidance = false },
        )
    }

    if (showResetConfirmation) {
        ResetConfirmationDialog(
            onConfirm = {
                dispatch(SettingsEvent.ResetAll)
                showResetConfirmation = false
            },
            onDismiss = { showResetConfirmation = false },
        )
    }

    if (showBoosterPreview && !isNira) {
        val previewSentence = localizedStringResource(R.string.preview_speech_sentence)
        BoosterPreviewDialog(
            level = boosterPreviewLevel,
            maximumLevel = AudioSafetyPolicy.maximumBoosterLevel(settings.extendedGain),
            previewReady = previewReady,
            headphoneAvailable = previewOutput != null,
            previewFailed = previewFailed,
            onLevelSelected = {
                boosterPreviewLevel = it
                previewFailed = false
            },
            onPreview = {
                previewFailed = previewPlayer?.play(
                    sentence = previewSentence,
                    languageTag = settings.language.languageTag,
                    outputDeviceId = previewOutput?.id ?: 0,
                    volume = AudioSafetyPolicy.previewVolume(
                        boosterPreviewLevel,
                        settings.extendedGain,
                    ),
                ) != true
            },
            onEnable = {
                dispatch(SettingsEvent.VolumeBoosterLevelChanged(boosterPreviewLevel))
                dispatch(SettingsEvent.VolumeBoosterChanged(true))
                showBoosterPreview = false
            },
            onDismiss = {
                previewPlayer?.stopPreview()
                showBoosterPreview = false
            },
        )
    }

    if (showExtendedGainWarning && !isNira) {
        ExtendedGainWarningDialog(
            onConfirm = {
                dispatch(SettingsEvent.ExtendedGainChanged(true))
                showExtendedGainWarning = false
            },
            onDismiss = { showExtendedGainWarning = false },
        )
    }
}

// Open source licenses
@Composable
fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    InformationScreen(
        title = localizedStringResource(R.string.licenses),
        onBack = onBack,
        modifier = modifier,
    ) {
        Text(
            text = localizedStringResource(R.string.licenses_title),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = localizedStringResource(R.string.licenses_intro_long),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 22.sp,
        )

        ShrobonDivider()

        LicenseComponentItem(
            name = "Google Oboe (C++ Audio Library)",
            license = "Apache License 2.0",
            description = localizedStringResource(R.string.license_oboe_desc),
        )

        LicenseComponentItem(
            name = "GTCRN, Nira & ONNX Runtime",
            license = "MIT",
            description = localizedStringResource(R.string.license_df_desc),
        )

        LicenseComponentItem(
            name = "Jetpack Compose & Material Design 3",
            license = "Apache License 2.0",
            description = localizedStringResource(R.string.license_compose_desc),
        )

        LicenseComponentItem(
            name = "AndroidX Preferences DataStore",
            license = "Apache License 2.0",
            description = localizedStringResource(R.string.license_datastore_desc),
        )

        LicenseComponentItem(
            name = "Kotlin & Kotlin Coroutines / Flows",
            license = "Apache License 2.0",
            description = localizedStringResource(R.string.license_kotlin_desc),
        )

        val context = LocalContext.current
        val nunitoLicense = remember(context) {
            context.assets.open("NUNITO/OFL-nunito.txt").bufferedReader().use { it.readText() }
        }
        LicenseComponentItem(name = "Nunito", license = "SIL Open Font License 1.1", description = nunitoLicense)

        ShrobonDivider()

        Text(
            text = localizedStringResource(R.string.license_apache_notice_title),
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = localizedStringResource(R.string.license_apache_notice_body),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            lineHeight = 18.sp,
        )
    }
}

@Composable
private fun LicenseComponentItem(
    name: String,
    license: String,
    description: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = name,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Text(
            text = localizedStringResource(R.string.license_prefix, license),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Medium,
            style = MaterialTheme.typography.labelMedium,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 22.sp,
        )
    }
}

// Privacy
@Composable
fun PrivacyScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    InformationScreen(
        title = localizedStringResource(R.string.privacy),
        onBack = onBack,
        modifier = modifier,
    ) {
        Text(
            text = localizedStringResource(R.string.privacy_title),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = localizedStringResource(R.string.privacy_intro),
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 22.sp,
        )

        ShrobonDivider()

        PrivacyPillarItem(
            title = localizedStringResource(R.string.privacy_p1_title),
            content = localizedStringResource(R.string.privacy_p1_desc),
        )

        PrivacyPillarItem(
            title = localizedStringResource(R.string.privacy_p2_title),
            content = localizedStringResource(R.string.privacy_p2_desc),
        )

        PrivacyPillarItem(
            title = localizedStringResource(R.string.privacy_p3_title),
            content = localizedStringResource(R.string.privacy_p3_desc),
        )

        PrivacyPillarItem(
            title = localizedStringResource(R.string.privacy_p4_title),
            content = localizedStringResource(R.string.privacy_p4_desc),
        )

        PrivacyPillarItem(
            title = localizedStringResource(R.string.privacy_p5_title),
            content = localizedStringResource(R.string.privacy_p5_desc),
        )
    }
}

@Composable
private fun PrivacyPillarItem(
    title: String,
    content: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.titleSmall,
        )
        Text(
            text = content,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyMedium,
            lineHeight = 22.sp,
        )
    }
}

@Composable
private fun InformationScreen(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ShrobonSpacing.screenHorizontal, vertical = ShrobonSpacing.small),
            verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.large),
        ) {
            ShrobonScreenHeader(title = title, onBack = onBack)
            ShrobonCard(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(ShrobonSpacing.large),
                    verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.medium),
                ) {
                    content()
                }
            }
        }
    }
}

private enum class SelectionDialog {
    Theme,
    TextSize,
    Language,
}

private data class SelectionOption(
    val label: String,
    val selected: Boolean,
    val event: SettingsEvent,
    val previewScale: Float? = null,
    val enabled: Boolean = true,
)

@Composable
private fun SelectionDialog(
    dialog: SelectionDialog,
    settings: AppSettings,
    onSelect: (SettingsEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    val title = when (dialog) {
        SelectionDialog.Theme -> localizedStringResource(R.string.theme)
        SelectionDialog.TextSize -> localizedStringResource(R.string.text_size)
        SelectionDialog.Language -> localizedStringResource(R.string.language)
    }
    val cancelLabel = localizedStringResource(R.string.cancel)
    val options = when (dialog) {
        SelectionDialog.Theme -> ThemePreference.entries.map {
            SelectionOption(themeLabel(it), settings.theme == it, SettingsEvent.ThemeChanged(it))
        }
        SelectionDialog.TextSize -> TextSizePreference.entries.map {
            SelectionOption(
                textSizeLabel(it),
                settings.textSize == it,
                SettingsEvent.TextSizeChanged(it),
                previewScale = it.scale,
            )
        }
        SelectionDialog.Language -> LanguagePreference.entries.map {
            SelectionOption(
                languageLabel(it),
                settings.language == it,
                SettingsEvent.LanguageChanged(it),
            )
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            LazyColumn(modifier = Modifier.selectableGroup()) {
                items(options) { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 64.dp)
                            .selectable(
                                selected = option.selected,
                                enabled = option.enabled,
                                role = Role.RadioButton,
                                onClick = { onSelect(option.event) },
                            )
                            .padding(horizontal = ShrobonSpacing.small, vertical = ShrobonSpacing.small),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = option.selected,
                            onClick = null,
                            enabled = option.enabled,
                        )
                        Spacer(modifier = Modifier.width(ShrobonSpacing.medium))
                        if (option.previewScale != null) {
                            val baseDensity = LocalDensity.current
                            val previewDensity = Density(
                                density = baseDensity.density,
                                fontScale = baseDensity.fontScale * option.previewScale,
                            )
                            CompositionLocalProvider(LocalDensity provides previewDensity) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        } else {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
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
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = ShrobonSpacing.compactTouchTarget),
            ) {
                Text(
                    text = cancelLabel,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

// Extra volume safety dialog
@Composable
private fun BoosterPreviewDialog(
    level: Int,
    maximumLevel: Int,
    previewReady: Boolean,
    headphoneAvailable: Boolean,
    previewFailed: Boolean,
    onLevelSelected: (Int) -> Unit,
    onPreview: () -> Unit,
    onEnable: () -> Unit,
    onDismiss: () -> Unit,
) {
    val title = localizedStringResource(R.string.booster_level)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = localizedStringResource(R.string.volume_booster_preview_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.medium),
            ) {
                Text(
                    text = localizedStringResource(R.string.volume_booster_preview_body),
                    style = MaterialTheme.typography.bodyLarge,
                )
                ShrobonSegmentedChoiceRow(
                    title = title,
                    selectedLevel = level,
                    maxLevel = maximumLevel,
                    onLevelSelected = onLevelSelected,
                )
                OutlinedButton(
                    onClick = onPreview,
                    enabled = previewReady && headphoneAvailable,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = ShrobonSpacing.minTouchTarget),
                ) {
                    Text(
                        text = localizedStringResource(R.string.play_preview),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                if (!headphoneAvailable) {
                    Text(
                        text = localizedStringResource(R.string.headphones_required),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                } else if (!previewReady || previewFailed) {
                    Text(
                        text = localizedStringResource(R.string.preview_unavailable),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onEnable,
                enabled = headphoneAvailable,
                modifier = Modifier.heightIn(min = ShrobonSpacing.minTouchTarget),
            ) {
                Text(
                    text = localizedStringResource(R.string.enable_booster),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = ShrobonSpacing.minTouchTarget),
            ) {
                Text(
                    text = localizedStringResource(R.string.cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

// Higher boost warning
@Composable
private fun ExtendedGainWarningDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val extraColors = LocalShrobonExtraColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = localizedStringResource(R.string.extended_gain_warning_title),
                style = MaterialTheme.typography.headlineSmall,
                color = extraColors.warning,
            )
        },
        text = {
            Text(
                text = localizedStringResource(R.string.extended_gain_warning),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = ShrobonSpacing.minTouchTarget),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
            ) {
                Text(
                    text = localizedStringResource(R.string.i_understand),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = ShrobonSpacing.minTouchTarget),
            ) {
                Text(
                    text = localizedStringResource(R.string.cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

// Guidance dialog
@Composable
private fun GuidanceDialog(
    acknowledged: Boolean,
    onAcknowledgedChange: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = localizedStringResource(R.string.background_battery_guidance),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.medium),
            ) {
                Text(
                    text = localizedStringResource(R.string.background_battery_guidance_details),
                    style = MaterialTheme.typography.bodyLarge,
                )
                ShrobonToggleRow(
                    title = localizedStringResource(R.string.i_understand),
                    checked = acknowledged,
                    onCheckedChange = onAcknowledgedChange,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = ShrobonSpacing.minTouchTarget),
            ) {
                Text(
                    text = localizedStringResource(R.string.done),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

// Reset confirmation
@Composable
private fun ResetConfirmationDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = localizedStringResource(R.string.reset_settings_title),
                style = MaterialTheme.typography.headlineSmall,
            )
        },
        text = {
            Text(
                text = localizedStringResource(R.string.reset_all_settings_confirmation),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                modifier = Modifier.heightIn(min = ShrobonSpacing.minTouchTarget),
            ) {
                Text(
                    text = localizedStringResource(R.string.reset),
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = ShrobonSpacing.minTouchTarget),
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
private fun themeLabel(value: ThemePreference): String = localizedStringResource(
    when (value) {
        ThemePreference.System -> R.string.theme_system
        ThemePreference.Light -> R.string.theme_light
        ThemePreference.Dark -> R.string.theme_dark
    },
)

@Composable
private fun textSizeLabel(value: TextSizePreference): String = localizedStringResource(
    when (value) {
        TextSizePreference.Normal -> R.string.text_size_normal
        TextSizePreference.Large -> R.string.text_size_large
        TextSizePreference.ExtraLarge -> R.string.text_size_extra_large
    },
)

@Composable
private fun languageLabel(value: LanguagePreference): String {
    val label = localizedStringResource(
        when (value) {
            LanguagePreference.System -> R.string.language_system
            LanguagePreference.EnglishUS -> R.string.language_english_us
            LanguagePreference.EnglishUK -> R.string.language_english_uk
            LanguagePreference.Bengali -> R.string.language_bengali
            LanguagePreference.Hindi -> R.string.language_hindi
            LanguagePreference.SimplifiedChinese -> R.string.language_simplified_chinese
            LanguagePreference.TraditionalChinese -> R.string.language_traditional_chinese
            LanguagePreference.Italian -> R.string.language_italian
            LanguagePreference.Spanish -> R.string.language_spanish
            LanguagePreference.Arabic -> R.string.language_arabic
            LanguagePreference.Turkish -> R.string.language_turkish
            LanguagePreference.Afrikaans -> R.string.language_afrikaans
            LanguagePreference.Japanese -> R.string.language_japanese
            LanguagePreference.Korean -> R.string.language_korean
            LanguagePreference.Russian -> R.string.language_russian
        },
    )
    val flag = when (value) {
        LanguagePreference.System -> null
        LanguagePreference.EnglishUS -> "🇺🇸"
        LanguagePreference.EnglishUK -> "🇬🇧"
        LanguagePreference.Bengali -> "🇧🇩"
        LanguagePreference.Hindi -> "🇮🇳"
        LanguagePreference.SimplifiedChinese -> "🇨🇳"
        LanguagePreference.TraditionalChinese -> "🇹🇼"
        LanguagePreference.Italian -> "🇮🇹"
        LanguagePreference.Spanish -> "🇪🇸"
        LanguagePreference.Arabic -> "🇸🇦"
        LanguagePreference.Turkish -> "🇹🇷"
        LanguagePreference.Afrikaans -> "🇿🇦"
        LanguagePreference.Japanese -> "🇯🇵"
        LanguagePreference.Korean -> "🇰🇷"
        LanguagePreference.Russian -> "🇷🇺"
    }
    return if (flag == null) label else "$flag $label"
}

@Preview(name = "Settings light", showBackground = true, widthDp = 360, heightDp = 900)
@Preview(
    name = "Settings dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 900,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun SettingsScreenPreview() {
    ShrobonTheme {
        SettingsScreen(
            settings = AppSettings(),
            onEvent = {},
            onBack = {},
            onLicenses = {},
            onPrivacy = {},
            onOpenDiagnosticConsole = {},
        )
    }
}
