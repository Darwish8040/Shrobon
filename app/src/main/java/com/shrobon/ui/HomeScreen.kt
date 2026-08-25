package com.shrobon.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.shrobon.R
import com.shrobon.audio.AudioDeviceDirection
import com.shrobon.audio.AudioDeviceOption
import com.shrobon.audio.AudioDeviceSnapshot
import com.shrobon.audio.AudioSafetyPolicy
import com.shrobon.audio.HearingSessionError
import com.shrobon.audio.HearingSessionSnapshot
import com.shrobon.audio.HearingSessionState
import com.shrobon.data.AppSettings
import com.shrobon.data.ThemePreference
import com.shrobon.ui.components.ShrobonBatteryIndicator
import com.shrobon.ui.components.ShrobonCard
import com.shrobon.ui.components.ShrobonDivider
import com.shrobon.ui.components.ShrobonScreenHeader
import com.shrobon.ui.components.ShrobonSection
import com.shrobon.ui.components.ShrobonToggleRow
import com.shrobon.ui.theme.LocalShrobonExtraColors
import com.shrobon.ui.theme.ShrobonSpacing
import com.shrobon.ui.theme.ShrobonTheme
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private const val VolumeStep = 5
private const val MinimumVolume = 0

@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    settings: AppSettings = AppSettings(),
    hearingSession: HearingSessionSnapshot = HearingSessionSnapshot(),
    audioDevices: AudioDeviceSnapshot = AudioDeviceSnapshot(),
    onHearingVolumeChange: (Int) -> Unit = {},
    onHearingEnabledChange: (Boolean) -> Unit = {},
    onSpeechEnhancementChange: (Boolean) -> Unit = {},
    onNoiseSuppressionLevelChange: (Int) -> Unit = {},
    onDistantVoiceBoostChange: (Int) -> Unit = {},
    onNoiseGateThresholdChange: (Int) -> Unit = {},
    onSpeechClarityBoostChange: (Int) -> Unit = {},
    onMicrophoneSelected: (AudioDeviceOption?) -> Unit = {},
    onOutputSelected: (AudioDeviceOption?) -> Unit = {},
    onBluetoothBatteryPermissionRequest: () -> Unit = {},
    showBluetoothLatencyNotice: Boolean = false,
    onBluetoothLatencyAcknowledged: () -> Unit = {},
    onToggleTheme: () -> Unit = {},
    onSettingsClick: (() -> Unit)? = null,
) {
    var devicePicker by rememberSaveable { mutableStateOf<AudioDeviceDirection?>(null) }
    val hapticFeedback = LocalHapticFeedback.current
    val maximumVolume = AudioSafetyPolicy.maximumHearingVolume(
        boosterEnabled = settings.volumeBooster,
        boosterLevel = settings.volumeBoosterLevel,
        extendedGainEnabled = settings.extendedGain,
    )

    fun performHapticIfEnabled() {
        if (settings.hapticFeedback) {
            hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }

    HomeScreenContent(
        hearingSession = hearingSession,
        audioDevices = audioDevices,
        settings = settings,
        onHearingEnabledChange = {
            performHapticIfEnabled()
            onHearingEnabledChange(it)
        },
        onVolumeChange = {
            performHapticIfEnabled()
            onHearingVolumeChange(it.coerceIn(MinimumVolume, maximumVolume))
        },
        onDecreaseVolume = {
            performHapticIfEnabled()
            onHearingVolumeChange(
                (settings.hearingVolume - VolumeStep).coerceAtLeast(MinimumVolume),
            )
        },
        onIncreaseVolume = {
            performHapticIfEnabled()
            onHearingVolumeChange(
                (settings.hearingVolume + VolumeStep).coerceAtMost(maximumVolume),
            )
        },
        onSpeechEnhancementChange = {
            performHapticIfEnabled()
            onSpeechEnhancementChange(it)
        },
        onNoiseSuppressionLevelChange = onNoiseSuppressionLevelChange,
        onDistantVoiceBoostChange = onDistantVoiceBoostChange,
        onNoiseGateThresholdChange = onNoiseGateThresholdChange,
        onSpeechClarityBoostChange = onSpeechClarityBoostChange,
        onMicrophoneClick = {
            if (audioDevices.inputs.any(AudioDeviceOption::isBluetooth)) {
                onBluetoothBatteryPermissionRequest()
            }
            devicePicker = AudioDeviceDirection.Input
        },
        onOutputClick = {
            if (audioDevices.outputs.any(AudioDeviceOption::isBluetooth)) {
                onBluetoothBatteryPermissionRequest()
            }
            devicePicker = AudioDeviceDirection.Output
        },
        onToggleTheme = onToggleTheme,
        onSettingsClick = onSettingsClick,
        modifier = modifier,
    )

    devicePicker?.let { direction ->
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
                devicePicker = null
            },
            onDismiss = { devicePicker = null },
        )
    }
    if (showBluetoothLatencyNotice) {
        BluetoothLatencyDialog(onAcknowledge = onBluetoothLatencyAcknowledged)
    }
}

@Composable
private fun HomeScreenContent(
    hearingSession: HearingSessionSnapshot,
    audioDevices: AudioDeviceSnapshot,
    settings: AppSettings,
    onHearingEnabledChange: (Boolean) -> Unit,
    onVolumeChange: (Int) -> Unit,
    onDecreaseVolume: () -> Unit,
    onIncreaseVolume: () -> Unit,
    onSpeechEnhancementChange: (Boolean) -> Unit,
    onNoiseSuppressionLevelChange: (Int) -> Unit,
    onDistantVoiceBoostChange: (Int) -> Unit,
    onNoiseGateThresholdChange: (Int) -> Unit,
    onSpeechClarityBoostChange: (Int) -> Unit,
    onMicrophoneClick: () -> Unit,
    onOutputClick: () -> Unit,
    onToggleTheme: () -> Unit,
    onSettingsClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isSystemDark = isSystemInDarkTheme()
    val isDark = when (settings.theme) {
        ThemePreference.System -> isSystemDark
        ThemePreference.Light -> false
        ThemePreference.Dark -> true
    }

    val darkAlpha by animateFloatAsState(
        targetValue = if (isDark) 1f else 0f,
        animationSpec = tween(
            durationMillis = 280,
            easing = androidx.compose.animation.core.FastOutSlowInEasing,
        ),
        label = "background dark alpha",
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            // Day background layer
            Image(
                painter = painterResource(R.drawable.bg_day),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .graphicsLayer { alpha = 1f - darkAlpha },
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )

            // Night background layer (smooth crossfade)
            Image(
                painter = painterResource(R.drawable.bg_night),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxWidth()
                    .matchParentSize()
                    .graphicsLayer { alpha = darkAlpha },
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .safeDrawingPadding()
                    .padding(
                        start = ShrobonSpacing.screenHorizontal,
                        top = ShrobonSpacing.medium,
                        end = ShrobonSpacing.screenHorizontal,
                        bottom = ShrobonSpacing.extraLarge,
                    ),
                verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.large),
            ) {
                Header(
                    isDarkTheme = isDark,
                    onToggleTheme = onToggleTheme,
                    onSettingsClick = onSettingsClick,
                )
                HearingAssistanceControl(
                    state = hearingSession.state,
                    onEnabledChange = onHearingEnabledChange,
                )
                ListeningStatus(hearingSession = hearingSession)
                VolumeSection(
                    volume = settings.hearingVolume,
                    maximumVolume = AudioSafetyPolicy.maximumHearingVolume(
                        boosterEnabled = settings.volumeBooster,
                        boosterLevel = settings.volumeBoosterLevel,
                        extendedGainEnabled = settings.extendedGain,
                    ),
                    isExtraVolume = settings.hearingVolume > 100,
                    onVolumeChange = onVolumeChange,
                    onDecrease = onDecreaseVolume,
                    onIncrease = onIncreaseVolume,
                )
                AudioDevicesSection(
                    settings = settings,
                    hearingSession = hearingSession,
                    audioDevices = audioDevices,
                    onMicrophoneClick = onMicrophoneClick,
                    onOutputClick = onOutputClick,
                )
                SpeechClaritySection(
                    enabled = settings.automaticSpeechEnhancement,
                    onCheckedChange = onSpeechEnhancementChange,
                )
                AdvancedNoiseCancellationSection(
                    noiseSuppressionLevel = settings.noiseSuppressionLevel,
                    distantVoiceBoost = settings.distantVoiceBoost,
                    noiseGateThreshold = settings.noiseGateThreshold,
                    speechClarityBoost = settings.speechClarityBoost,
                    onNoiseSuppressionLevelChange = onNoiseSuppressionLevelChange,
                    onDistantVoiceBoostChange = onDistantVoiceBoostChange,
                    onNoiseGateThresholdChange = onNoiseGateThresholdChange,
                    onSpeechClarityBoostChange = onSpeechClarityBoostChange,
                )
            }
        }
    }
}

// 1 & 6.1 Flat Header with Theme Toggle (Sun for Day, Moon for Dark) and Settings Target
@Composable
private fun Header(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSettingsClick: (() -> Unit)?,
) {
    val sunColor = Color(0xFFF59E0B)
    val moonColor = Color(0xFFE2E8F0)

    ShrobonScreenHeader(
        title = localizedStringResource(R.string.app_name),
        actions = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        painter = painterResource(if (isDarkTheme) R.drawable.ic_theme_moon else R.drawable.ic_theme_sun),
                        contentDescription = localizedStringResource(R.string.theme),
                        modifier = Modifier.size(22.dp),
                        tint = if (isDarkTheme) moonColor else sunColor,
                    )
                }
            }
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                IconButton(
                    onClick = { onSettingsClick?.invoke() },
                    enabled = onSettingsClick != null,
                    modifier = Modifier.size(42.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = localizedStringResource(R.string.open_settings),
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    )
}

// 1 & 6.3 Main Hearing Assistance Control (Using ic_ear_on / ic_ear_off drawables)
@Composable
private fun HearingAssistanceControl(
    state: HearingSessionState,
    onEnabledChange: (Boolean) -> Unit,
) {
    val extraColors = LocalShrobonExtraColors.current
    val isEnabled = state.isStartingOrPassingAudio
    val isPaused = state == HearingSessionState.PAUSED_USER ||
        state == HearingSessionState.PAUSED_MEDIA ||
        state == HearingSessionState.PAUSED_CALL ||
        state == HearingSessionState.PAUSED_MIC_CONFLICT ||
        state == HearingSessionState.PAUSED_THERMAL ||
        state == HearingSessionState.DEVICE_DISCONNECTED

    val ringColor by animateColorAsState(
        targetValue = when {
            isEnabled -> MaterialTheme.colorScheme.primary
            isPaused -> extraColors.warning
            else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        },
        animationSpec = tween(durationMillis = 250),
        label = "ring color",
    )

    val containerColor by animateColorAsState(
        targetValue = when {
            isEnabled -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.82f)
            isPaused -> extraColors.warningContainer.copy(alpha = 0.82f)
            else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
        },
        animationSpec = tween(durationMillis = 250),
        label = "container color",
    )

    val contentColor = when {
        isEnabled -> MaterialTheme.colorScheme.onPrimaryContainer
        isPaused -> extraColors.onWarningContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    val stateText = when {
        state == HearingSessionState.STARTING -> localizedStringResource(R.string.hearing_starting)
        isEnabled -> localizedStringResource(R.string.hearing_on)
        isPaused -> localizedStringResource(R.string.hearing_paused)
        else -> localizedStringResource(R.string.hearing_off)
    }

    val actionText = when {
        state == HearingSessionState.STARTING -> localizedStringResource(R.string.hearing_starting_detail)
        isEnabled -> localizedStringResource(R.string.tap_to_stop)
        isPaused -> localizedStringResource(R.string.tap_to_start)
        else -> localizedStringResource(R.string.tap_to_start)
    }

    val controlLabel = localizedStringResource(R.string.hearing_assistance)
    val earDrawable = if (isEnabled) R.drawable.ic_ear_on else R.drawable.ic_ear_off

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = ShrobonSpacing.small),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .size(224.dp)
                .border(BorderStroke(3.dp, ringColor), CircleShape)
                .toggleable(
                    value = isEnabled,
                    role = Role.Switch,
                    onValueChange = onEnabledChange,
                )
                .semantics {
                    contentDescription = controlLabel
                    stateDescription = stateText
                },
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
        ) {
            Column(
                modifier = Modifier.padding(ShrobonSpacing.medium),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Image(
                    painter = painterResource(earDrawable),
                    contentDescription = null,
                    modifier = Modifier.size(52.dp),
                    colorFilter = ColorFilter.tint(contentColor),
                )
                Spacer(modifier = Modifier.height(ShrobonSpacing.small))
                Text(
                    text = stateText,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(ShrobonSpacing.extraSmall))
                Text(
                    text = actionText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = contentColor.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

// 6.4 Listening Status and Activity Meter (decaying completely to 0)
@Composable
private fun ListeningStatus(hearingSession: HearingSessionSnapshot) {
    val isActive = hearingSession.state.isPassingAudio
    val statusText = if (hearingSession.feedbackDetected) {
        localizedStringResource(R.string.feedback_detected)
    } else when (hearingSession.error) {
        HearingSessionError.MICROPHONE_PERMISSION ->
            localizedStringResource(R.string.microphone_permission_required)
        HearingSessionError.HEADPHONES_REQUIRED ->
            localizedStringResource(R.string.headphones_required)
        HearingSessionError.AUDIO_ENGINE ->
            localizedStringResource(R.string.hearing_audio_error)
        null -> when (hearingSession.state) {
            HearingSessionState.OFF -> localizedStringResource(R.string.ready_to_listen)
            HearingSessionState.STARTING -> localizedStringResource(R.string.hearing_starting)
            HearingSessionState.ACTIVE -> localizedStringResource(R.string.listening)
            HearingSessionState.PAUSED_USER -> localizedStringResource(R.string.hearing_paused_user)
            HearingSessionState.PAUSED_MEDIA -> localizedStringResource(R.string.hearing_paused_media)
            HearingSessionState.PAUSED_CALL -> localizedStringResource(R.string.hearing_paused_call)
            HearingSessionState.PAUSED_MIC_CONFLICT -> localizedStringResource(R.string.hearing_paused_mic_conflict)
            HearingSessionState.PAUSED_THERMAL -> localizedStringResource(R.string.hearing_paused_thermal)
            HearingSessionState.DEVICE_DISCONNECTED -> localizedStringResource(R.string.hearing_device_disconnected)
            HearingSessionState.ERROR -> localizedStringResource(R.string.hearing_audio_error)
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = statusText,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Medium,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(ShrobonSpacing.medium))
        AudioActivityMeter(isActive = isActive, inputLevel = hearingSession.inputLevel)
        if (hearingSession.routeFallback) {
            Spacer(modifier = Modifier.height(ShrobonSpacing.small))
            Text(
                text = localizedStringResource(R.string.unsupported_audio_route),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

// 2. 7 Rounded Bars Meter (drops cleanly to resting baseline when silent)
@Composable
private fun AudioActivityMeter(isActive: Boolean, inputLevel: Float = 0f) {
    val normalizedInput = if (isActive && inputLevel > 0.005f) {
        val decibels = 20f * log10(inputLevel.coerceAtLeast(0.00001f))
        ((decibels + 50f) / 45f).coerceIn(0f, 1f).pow(0.6f)
    } else {
        0f
    }
    val level by animateFloatAsState(
        targetValue = normalizedInput,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "microphone input level",
    )
    val description = if (isActive) {
        localizedStringResource(R.string.activity_meter_level, (normalizedInput * 100).toInt())
    } else {
        localizedStringResource(R.string.activity_meter_inactive)
    }
    val meterColor = if (isActive) MaterialTheme.colorScheme.primary else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    }
    val profile = floatArrayOf(0.45f, 0.70f, 0.95f, 1.0f, 0.95f, 0.70f, 0.45f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth(0.60f)
            .height(36.dp)
            .semantics { contentDescription = description },
    ) {
        val gap = 8.dp.toPx()
        val availableWidth = size.width - gap * (profile.size - 1)
        val barWidth = min(8.dp.toPx(), availableWidth / profile.size)
        val totalWidth = barWidth * profile.size + gap * (profile.size - 1)
        var x = (size.width - totalWidth) / 2f
        val restingHeight = 4.dp.toPx()

        profile.forEach { factor ->
            val dynamicHeight = restingHeight + (size.height - restingHeight) * (factor * level).coerceIn(0f, 1f)
            val barHeight = if (isActive) dynamicHeight else restingHeight
            drawRoundRect(
                color = meterColor,
                topLeft = Offset(x, (size.height - barHeight) / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
            x += barWidth + gap
        }
    }
}

// 6.5 Hearing Volume
@Composable
private fun VolumeSection(
    volume: Int,
    maximumVolume: Int,
    isExtraVolume: Boolean,
    onVolumeChange: (Int) -> Unit,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
) {
    val decreaseDescription = localizedStringResource(R.string.decrease_hearing_volume)
    val increaseDescription = localizedStringResource(R.string.increase_hearing_volume)
    val volumeLabel = localizedStringResource(R.string.hearing_volume)
    val valueString = localizedStringResource(R.string.hearing_volume_percent, volume)

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = volumeLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(ShrobonSpacing.extraSmall))
        Text(
            text = valueString,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.displaySmall,
            textAlign = TextAlign.Center,
        )
        if (isExtraVolume) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = localizedStringResource(R.string.extra_volume_active),
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        Spacer(modifier = Modifier.height(ShrobonSpacing.small))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                IconButton(
                    onClick = onDecrease,
                    enabled = volume > MinimumVolume,
                    modifier = Modifier
                        .size(42.dp)
                        .semantics { contentDescription = decreaseDescription },
                ) {
                    Text(
                        text = localizedStringResource(R.string.decrease_symbol),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (volume > MinimumVolume) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    )
                }
            }
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            Slider(
                value = volume.toFloat(),
                onValueChange = { raw ->
                    val stepped = (raw / VolumeStep).roundToInt() * VolumeStep
                    onVolumeChange(stepped.coerceIn(MinimumVolume, maximumVolume))
                },
                valueRange = MinimumVolume.toFloat()..maximumVolume.toFloat(),
                steps = if (maximumVolume > MinimumVolume) (maximumVolume - MinimumVolume) / VolumeStep - 1 else 0,
                modifier = Modifier
                    .weight(1f)
                    .semantics {
                        contentDescription = volumeLabel
                        stateDescription = valueString
                    },
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            )
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                IconButton(
                    onClick = onIncrease,
                    enabled = volume < maximumVolume,
                    modifier = Modifier
                        .size(42.dp)
                        .semantics { contentDescription = increaseDescription },
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = increaseDescription,
                        modifier = Modifier.size(24.dp),
                        tint = if (volume < maximumVolume) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
}

// 6.6 Audio Devices Section
@Composable
private fun AudioDevicesSection(
    settings: AppSettings,
    hearingSession: HearingSessionSnapshot,
    audioDevices: AudioDeviceSnapshot,
    onMicrophoneClick: () -> Unit,
    onOutputClick: () -> Unit,
) {
    val showActualRoute = hearingSession.state.isPassingAudio
    val outputOption = if (showActualRoute) {
        audioDevices.outputForId(hearingSession.actualOutputDeviceId)
    } else {
        audioDevices.outputForKey(settings.preferredOutputDeviceKey)
    }
    val microphoneValue = if (showActualRoute) {
        routedDeviceLabel(audioDevices.inputForId(hearingSession.actualInputDeviceId))
    } else {
        selectedDeviceLabel(
            AudioDeviceDirection.Input,
            audioDevices,
            settings.preferredMicrophoneDeviceKey,
        )
    }
    val outputValue = if (showActualRoute) {
        routedDeviceLabel(outputOption)
    } else {
        selectedDeviceLabel(
            AudioDeviceDirection.Output,
            audioDevices,
            settings.preferredOutputDeviceKey,
        )
    }

    val isOutputUnavailable = if (showActualRoute) {
        outputOption == null
    } else {
        settings.preferredOutputDeviceKey != null && outputOption == null
    }

    ShrobonSection(title = localizedStringResource(R.string.settings_audio)) {
        HomeDeviceRow(
            label = localizedStringResource(R.string.microphone),
            value = microphoneValue,
            onClick = onMicrophoneClick,
        )
        ShrobonDivider()
        HomeDeviceRow(
            label = localizedStringResource(R.string.audio_output),
            value = outputValue,
            isUnavailable = isOutputUnavailable,
            batteryPercentage = outputOption?.batteryPercentage,
            onClick = onOutputClick,
        )
    }
}

@Composable
private fun HomeDeviceRow(
    label: String,
    value: String,
    onClick: () -> Unit,
    isUnavailable: Boolean = false,
    batteryPercentage: Int? = null,
) {
    val extraColors = LocalShrobonExtraColors.current
    val valueColor = if (isUnavailable) extraColors.warning else MaterialTheme.colorScheme.onSurface

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = ShrobonSpacing.medium, vertical = ShrobonSpacing.medium)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
            Spacer(modifier = Modifier.height(ShrobonSpacing.extraSmall))
            Text(
                text = value,
                color = valueColor,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        Spacer(modifier = Modifier.width(ShrobonSpacing.small))
        if (batteryPercentage != null) {
            ShrobonBatteryIndicator(batteryPercentage)
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = localizedStringResource(R.string.open_setting),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// 6.7 Speech Clarity Row
@Composable
private fun SpeechClaritySection(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ShrobonCard(modifier = Modifier.fillMaxWidth()) {
        ShrobonToggleRow(
            title = localizedStringResource(R.string.automatic_speech_enhancement),
            summary = localizedStringResource(R.string.automatic_speech_enhancement_summary),
            checked = enabled,
            onCheckedChange = onCheckedChange,
        )
    }
}

// Advanced Noise Cancellation Dropdown Section with Debounced Realtime Sync & Reset Button
@Composable
private fun AdvancedNoiseCancellationSection(
    noiseSuppressionLevel: Int,
    distantVoiceBoost: Int,
    noiseGateThreshold: Int,
    speechClarityBoost: Int,
    onNoiseSuppressionLevelChange: (Int) -> Unit,
    onDistantVoiceBoostChange: (Int) -> Unit,
    onNoiseGateThresholdChange: (Int) -> Unit,
    onSpeechClarityBoostChange: (Int) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    var localSuppression by remember(noiseSuppressionLevel) { mutableFloatStateOf(noiseSuppressionLevel.toFloat()) }
    var localDistantBoost by remember(distantVoiceBoost) { mutableFloatStateOf(distantVoiceBoost.toFloat()) }
    var localGate by remember(noiseGateThreshold) { mutableFloatStateOf(noiseGateThreshold.toFloat()) }
    var localClarity by remember(speechClarityBoost) { mutableFloatStateOf(speechClarityBoost.toFloat()) }

    // 0.5s grace period debounce sync
    LaunchedEffect(localSuppression) {
        delay(500L)
        if (localSuppression.roundToInt() != noiseSuppressionLevel) {
            onNoiseSuppressionLevelChange(localSuppression.roundToInt())
        }
    }
    LaunchedEffect(localDistantBoost) {
        delay(500L)
        val stepped = (localDistantBoost / 10).roundToInt() * 10
        if (stepped != distantVoiceBoost) {
            onDistantVoiceBoostChange(stepped)
        }
    }
    LaunchedEffect(localGate) {
        delay(500L)
        if (localGate.roundToInt() != noiseGateThreshold) {
            onNoiseGateThresholdChange(localGate.roundToInt())
        }
    }
    LaunchedEffect(localClarity) {
        delay(500L)
        val stepped = (localClarity / 5).roundToInt() * 5
        if (stepped != speechClarityBoost) {
            onSpeechClarityBoostChange(stepped)
        }
    }

    ShrobonCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(ShrobonSpacing.medium),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { expanded = !expanded },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = localizedStringResource(R.string.advanced_noise_cancellation),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold,
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = localizedStringResource(R.string.advanced_noise_cancellation_summary),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) localizedStringResource(R.string.collapse) else localizedStringResource(R.string.expand),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = ShrobonSpacing.medium),
                    verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.medium),
                ) {
                    ShrobonDivider()

                    // 1. Noise Suppression Level
                    TuningSliderRow(
                        title = localizedStringResource(R.string.noise_suppression_floor),
                        valueDisplay = "${localSuppression.roundToInt()}%",
                        description = localizedStringResource(R.string.noise_suppression_floor_summary),
                        value = localSuppression,
                        valueRange = 0f..100f,
                        steps = 19,
                        onValueChange = { localSuppression = it },
                        onValueChangeFinished = {
                            onNoiseSuppressionLevelChange(localSuppression.roundToInt())
                        },
                    )

                    ShrobonDivider()

                    // 2. Distant Voice Sensitivity
                    val distantBoostDisplay = String.format(Locale.US, "%.1fx", localDistantBoost / 100f)
                    TuningSliderRow(
                        title = localizedStringResource(R.string.distant_voice_sensitivity),
                        valueDisplay = distantBoostDisplay,
                        description = localizedStringResource(R.string.distant_voice_sensitivity_summary),
                        value = localDistantBoost,
                        valueRange = 100f..300f,
                        steps = 19,
                        onValueChange = { localDistantBoost = it },
                        onValueChangeFinished = {
                            onDistantVoiceBoostChange((localDistantBoost / 10).roundToInt() * 10)
                        },
                    )

                    ShrobonDivider()

                    // 3. Noise Gate Threshold
                    val gateDisplay = String.format(Locale.US, "%.3f", localGate / 1000f)
                    TuningSliderRow(
                        title = localizedStringResource(R.string.noise_gate_threshold),
                        valueDisplay = gateDisplay,
                        description = localizedStringResource(R.string.noise_gate_threshold_summary),
                        value = localGate,
                        valueRange = 0f..50f,
                        steps = 49,
                        onValueChange = { localGate = it },
                        onValueChangeFinished = {
                            onNoiseGateThresholdChange(localGate.roundToInt())
                        },
                    )

                    ShrobonDivider()

                    // 4. Speech Clarity Boost
                    val clarityDisplay = String.format(Locale.US, "%.1fx", localClarity / 10f)
                    TuningSliderRow(
                        title = localizedStringResource(R.string.speech_clarity_boost),
                        valueDisplay = clarityDisplay,
                        description = localizedStringResource(R.string.speech_clarity_boost_summary),
                        value = localClarity,
                        valueRange = 10f..80f,
                        steps = 13,
                        onValueChange = { localClarity = it },
                        onValueChangeFinished = {
                            onSpeechClarityBoostChange((localClarity / 5).roundToInt() * 5)
                        },
                    )

                    ShrobonDivider()

                    // Reset to default settings button
                    OutlinedButton(
                        onClick = {
                            localSuppression = 85f
                            localDistantBoost = 150f
                            localGate = 8f
                            localClarity = 45f
                            onNoiseSuppressionLevelChange(85)
                            onDistantVoiceBoostChange(150)
                            onNoiseGateThresholdChange(8)
                            onSpeechClarityBoostChange(45)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                    ) {
                        Text(
                            text = localizedStringResource(R.string.reset_tuning_defaults),
                            fontWeight = FontWeight.Medium,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TuningSliderRow(
    title: String,
    valueDisplay: String,
    description: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueDisplay,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleSmall,
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = description,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(modifier = Modifier.height(ShrobonSpacing.extraSmall))
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth(),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
            ),
        )
    }
}

@Preview(name = "Light", showBackground = true, widthDp = 360, heightDp = 800)
@Preview(
    name = "Dark",
    showBackground = true,
    widthDp = 360,
    heightDp = 800,
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun HomeScreenPreview() {
    ShrobonTheme {
        HomeScreenContent(
            hearingSession = HearingSessionSnapshot(),
            settings = AppSettings(),
            audioDevices = AudioDeviceSnapshot(),
            onHearingEnabledChange = {},
            onVolumeChange = {},
            onDecreaseVolume = {},
            onIncreaseVolume = {},
            onSpeechEnhancementChange = {},
            onNoiseSuppressionLevelChange = {},
            onDistantVoiceBoostChange = {},
            onNoiseGateThresholdChange = {},
            onSpeechClarityBoostChange = {},
            onMicrophoneClick = {},
            onOutputClick = {},
            onToggleTheme = {},
            onSettingsClick = null,
        )
    }
}
