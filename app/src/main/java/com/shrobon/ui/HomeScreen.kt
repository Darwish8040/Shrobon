package com.shrobon.ui

import android.content.res.Configuration
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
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
import com.shrobon.ui.components.ShrobonLabelValue
import com.shrobon.audio.AudioDeviceDirection
import com.shrobon.audio.AudioDeviceOption
import com.shrobon.audio.AudioDeviceSnapshot
import com.shrobon.audio.AudioSafetyPolicy
import com.shrobon.audio.HearingSessionError
import com.shrobon.audio.HearingSessionSnapshot
import com.shrobon.audio.HearingSessionState
import com.shrobon.data.AppSettings
import com.shrobon.data.SpeechEnhancementModel
import com.shrobon.data.ThemePreference
import com.shrobon.ui.components.ShrobonBatteryIndicator
import com.shrobon.ui.components.ShrobonCard
import com.shrobon.ui.components.ShrobonDivider
import com.shrobon.ui.components.ShrobonToggleRow
import com.shrobon.ui.components.ShrobonIconTile
import com.shrobon.ui.components.ShrobonSlider
import com.shrobon.ui.theme.LocalShrobonColors
import com.shrobon.ui.theme.LocalShrobonDarkTheme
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
    onSpeechEnhancementModelChange: (SpeechEnhancementModel) -> Unit = {},
    onHearingEnabledChange: (Boolean) -> Unit = {},
    onSpeechEnhancementChange: (Boolean) -> Unit = {},
    onNoiseSuppressionLevelChange: (Int) -> Unit = {},
    onDistantVoiceBoostChange: (Int) -> Unit = {},
    onSpeechClarityBoostChange: (Int) -> Unit = {},
    onMicrophoneSelected: (AudioDeviceOption?) -> Unit = {},
    onOutputSelected: (AudioDeviceOption?) -> Unit = {},
    onBluetoothBatteryPermissionRequest: () -> Unit = {},
    showBluetoothLatencyNotice: Boolean = false,
    onBluetoothLatencyAcknowledged: () -> Unit = {},
    onToggleTheme: (Boolean, Boolean) -> Unit = { _, _ -> },
    onTransitionProgress: (Float?) -> Unit = {},
    onSettingsClick: (() -> Unit)? = null,
) {
    var devicePicker by rememberSaveable { mutableStateOf<AudioDeviceDirection?>(null) }
    val hapticFeedback = LocalHapticFeedback.current
    val audioTuningAllowed by rememberUpdatedState(
        settings.speechEnhancementModel != SpeechEnhancementModel.Nira,
    )
    val maximumVolume = if (settings.speechEnhancementModel == SpeechEnhancementModel.Nira) 300 else AudioSafetyPolicy.maximumHearingVolume(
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
                (settings.playbackVolume - VolumeStep).coerceAtLeast(MinimumVolume),
            )
        },
        onIncreaseVolume = {
            performHapticIfEnabled()
            onHearingVolumeChange(
                (settings.playbackVolume + VolumeStep).coerceAtMost(maximumVolume),
            )
        },
        onSpeechEnhancementModelChange = onSpeechEnhancementModelChange,
        onSpeechEnhancementChange = {
            if (audioTuningAllowed) {
                performHapticIfEnabled()
                onSpeechEnhancementChange(it)
            }
        },
        onNoiseSuppressionLevelChange = onNoiseSuppressionLevelChange,
        onDistantVoiceBoostChange = { if (audioTuningAllowed) onDistantVoiceBoostChange(it) },
        onSpeechClarityBoostChange = { if (audioTuningAllowed) onSpeechClarityBoostChange(it) },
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
        onTransitionProgress = onTransitionProgress,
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
    onSpeechEnhancementModelChange: (SpeechEnhancementModel) -> Unit = {},
    onSpeechEnhancementChange: (Boolean) -> Unit,
    onNoiseSuppressionLevelChange: (Int) -> Unit,
    onDistantVoiceBoostChange: (Int) -> Unit,
    onSpeechClarityBoostChange: (Int) -> Unit,
    onMicrophoneClick: () -> Unit,
    onOutputClick: () -> Unit,
    onToggleTheme: (Boolean, Boolean) -> Unit,
    onTransitionProgress: (Float?) -> Unit,
    onSettingsClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val isNira = settings.speechEnhancementModel == SpeechEnhancementModel.Nira
    val isSystemDark = isSystemInDarkTheme()
    val isDark = when (settings.theme) {
        ThemePreference.System -> isSystemDark
        ThemePreference.Light -> false
        ThemePreference.Dark -> true
    }

    val reduceMotion = rememberReducedMotion()
    var displayedDark by remember { mutableStateOf(isDark) }
    var playbackTarget by remember { mutableStateOf<Boolean?>(null) }
    var videoVisible by remember { mutableStateOf(false) }
    var videoFinished by remember { mutableStateOf(false) }
    var preparationKey by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var skyFrame by remember { androidx.compose.runtime.mutableIntStateOf(if (isDark) 30 else 0) }
    val colors = LocalShrobonColors.current
    val density = LocalDensity.current
    val skyStills = if (!settings.highContrast) rememberSkyStills() else null
    var headerHeight by remember { mutableStateOf(80.dp) }
    val topInset = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()
    val bottomInset = WindowInsets.safeDrawing.asPaddingValues().calculateBottomPadding()
    val listState = rememberLazyListState()
    fun finish(target: Boolean) {
        if (playbackTarget != null || displayedDark != target) preparationKey++
        displayedDark = target
        skyFrame = if (target) 30 else 0
        playbackTarget = null
        videoVisible = false
        videoFinished = false
        onTransitionProgress(null)
    }
    LaunchedEffect(isDark, reduceMotion, settings.highContrast) {
        if (playbackTarget == null || reduceMotion || settings.highContrast) finish(isDark)
    }
    DisposableEffect(Unit) {
        onDispose { onTransitionProgress(null) }
    }
    LaunchedEffect(videoFinished) {
        if (videoFinished) {
            repeat(2) { withFrameNanos { } }
            delay(400)
            playbackTarget?.let(::finish)
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = colors.bg) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val screenWidth = maxWidth
            val artWidth = screenWidth * 1.04f
            val artHeight = artWidth * (1000f / 1080f)
            val imageTop = topInset + 16.dp + headerHeight + 12.dp + 20.dp - screenWidth * .492f
            if (!settings.highContrast) {
                Box(
                    Modifier.align(Alignment.TopCenter).requiredWidth(artWidth)
                        .height((imageTop + artHeight).coerceAtLeast(1.dp))
                         .graphicsLayer {
                             translationX = -screenWidth.toPx() * .016f
                             translationY = -listState.firstVisibleItemScrollOffset.toFloat() -
                                 if (listState.firstVisibleItemIndex == 1) (headerHeight + 20.dp).toPx() else 0f
                             alpha = if (listState.firstVisibleItemIndex < 2) 1f else 0f
                        }
                        .drawWithContent {
                            drawContent()
                            drawRect(
                                brush = Brush.verticalGradient(
                                    colors = listOf(colors.bg.copy(alpha = 0f), colors.bg),
                                    startY = (imageTop + screenWidth * .64f).toPx(),
                                    endY = (imageTop + screenWidth * .94f).toPx(),
                                ),
                            )
                        },
                ) {
                    Box(Modifier.fillMaxSize().background(Color(SkyFrames.cap(skyFrame))))
                    skyStills?.let { (day, night) ->
                        Image(
                            bitmap = if (displayedDark) night else day,
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth().height(artHeight).offset(y = imageTop),
                            contentScale = ContentScale.FillBounds,
                        )
                    }
                    if (!reduceMotion) {
                        SkyTransitionVideo(
                            target = playbackTarget,
                            prepareToDark = !isDark,
                            preparationKey = preparationKey,
                            modifier = Modifier.fillMaxWidth().height(artHeight).offset(y = imageTop)
                                .graphicsLayer { alpha = if (videoVisible) 1f else 0f },
                            onFirstFrame = { videoVisible = true },
                            onFrame = { frame ->
                                skyFrame = frame
                                onTransitionProgress(SkyFrames.dusk(frame))
                            },
                            onComplete = {
                                displayedDark = playbackTarget ?: isDark
                                skyFrame = if (displayedDark) 30 else 0
                                onTransitionProgress(SkyFrames.dusk(skyFrame))
                                videoFinished = true
                            },
                            onFailure = { finish(playbackTarget ?: isDark) },
                        )
                    }
                }
            }
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentPadding = PaddingValues(start = 20.dp, top = topInset + 16.dp, end = 20.dp, bottom = bottomInset + 32.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item(key = "header") {
                    Header(
                        isDarkTheme = isDark,
                        modifier = Modifier.onSizeChanged { headerHeight = with(density) { it.height.toDp() } },
                        onToggleTheme = {
                            val target = !(playbackTarget ?: isDark)
                            val animate = !reduceMotion && !settings.highContrast && playbackTarget == null && skyStills != null
                            if (!animate) finish(target)
                            else {
                                playbackTarget = target
                                videoFinished = false
                                videoVisible = false
                                skyFrame = if (target) 0 else 30
                                onTransitionProgress(SkyFrames.dusk(skyFrame))
                            }
                            onToggleTheme(target, animate)
                        },
                        onSettingsClick = onSettingsClick?.let { openSettings ->
                            {
                                finish(playbackTarget ?: isDark)
                                openSettings()
                            }
                        },
                    )
                }
                item(key = "hearing") {
                    Box(modifier = Modifier.fillMaxWidth().heightIn(min = 262.dp), contentAlignment = Alignment.BottomCenter) {
                        HearingAssistanceControl(
                            state = hearingSession.state,
                            onEnabledChange = onHearingEnabledChange,
                            reduceMotion = reduceMotion,
                            isDarkTheme = LocalShrobonDarkTheme.current,
                            modifier = Modifier.padding(top = 20.dp, bottom = 6.dp),
                        )
                    }
                }
                item(key = "status") {
                    ListeningStatus(hearingSession = hearingSession)
                }
                item(key = "volume") {
                    VolumeSection(
                            volume = settings.playbackVolume,
                            maximumVolume = if (isNira) 300 else AudioSafetyPolicy.maximumHearingVolume(
                                boosterEnabled = settings.volumeBooster,
                                boosterLevel = settings.volumeBoosterLevel,
                                extendedGainEnabled = settings.extendedGain,
                            ),
                            isExtraVolume = settings.playbackVolume > 100,
                            onVolumeChange = onVolumeChange,
                            onDecrease = onDecreaseVolume,
                            onIncrease = onIncreaseVolume,
                        )
                }
                item(key = "model") {
                    ShrobonCard(modifier = Modifier.fillMaxWidth()) {
                        SpeechEnhancementModelPreference(
                            selectedModel = settings.speechEnhancementModel,
                            onModelSelected = onSpeechEnhancementModelChange,
                        )
                    }
                }
                item(key = "devices") {
                    AudioDevicesSection(
                        settings = settings,
                        hearingSession = hearingSession,
                        audioDevices = audioDevices,
                        onMicrophoneClick = onMicrophoneClick,
                        onOutputClick = onOutputClick,
                    )
                }
                if (!isNira) {
                    item(key = "clarity") {
                        SpeechClaritySection(
                            enabled = settings.automaticSpeechEnhancement,
                            onCheckedChange = onSpeechEnhancementChange,
                        )
                    }
                }
                item(key = "preferences") {
                    if (isNira) {
                        ShrobonCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.fillMaxWidth().padding(18.dp)) {
                                NoiseCancellationSlider(
                                    noiseSuppressionLevel = settings.noiseSuppressionLevel,
                                    onNoiseSuppressionLevelChange = onNoiseSuppressionLevelChange,
                                )
                            }
                        }
                    } else {
                        AdvancedNoiseCancellationSection(
                            noiseSuppressionLevel = settings.noiseSuppressionLevel,
                            distantVoiceBoost = settings.distantVoiceBoost,
                            speechClarityBoost = settings.speechClarityBoost,
                            onNoiseSuppressionLevelChange = onNoiseSuppressionLevelChange,
                            onDistantVoiceBoostChange = onDistantVoiceBoostChange,
                            onSpeechClarityBoostChange = onSpeechClarityBoostChange,
                        )
                    }
                }
                item(key = "privacy") {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    ) {
                        Icon(painterResource(R.drawable.ic_shield), null, Modifier.size(20.dp), tint = colors.muted)
                        Text(localizedStringResource(R.string.local_processing_footer), color = colors.muted,
                            style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f, fill = false))
                    }
                }
            }
        }
    }
}

// Header
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onSettingsClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val colors = LocalShrobonColors.current
    val visualDark = LocalShrobonDarkTheme.current
    val chipColor = if (com.shrobon.ui.theme.LocalShrobonHighContrast.current) colors.bg
        else colors.surface.copy(alpha = .72f)
    FlowRow(modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column {
            Text(localizedStringResource(R.string.app_name), color = colors.fg,
                style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.ExtraBold)
        }
        Row {
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                color = chipColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.size(52.dp),
                ) {
                    Icon(
                        painter = painterResource(if (isDarkTheme) R.drawable.ic_theme_moon else R.drawable.ic_theme_sun),
                        contentDescription = localizedStringResource(R.string.theme) + ": " +
                            localizedStringResource(if (isDarkTheme) R.string.theme_dark else R.string.theme_light),
                        modifier = Modifier.size(22.dp),
                        tint = if (visualDark) Color(0xFFF4E3C8) else colors.coral,
                    )
                }
            }
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            Surface(
                shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
                color = chipColor,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                IconButton(
                    onClick = { onSettingsClick?.invoke() },
                    enabled = onSettingsClick != null,
                    modifier = Modifier.size(52.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = localizedStringResource(R.string.open_settings),
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

// Hearing control
@Composable
private fun HearingAssistanceControl(
    state: HearingSessionState,
    onEnabledChange: (Boolean) -> Unit,
    reduceMotion: Boolean,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalShrobonColors.current
    val isEnabled = state.isStartingOrPassingAudio
    val highContrast = com.shrobon.ui.theme.LocalShrobonHighContrast.current
    val isPaused = state == HearingSessionState.PAUSED_USER ||
        state == HearingSessionState.PAUSED_MEDIA ||
        state == HearingSessionState.PAUSED_CALL ||
        state == HearingSessionState.PAUSED_MIC_CONFLICT ||
        state == HearingSessionState.PAUSED_THERMAL ||
        state == HearingSessionState.DEVICE_DISCONNECTED

    val showRipples = state.isPassingAudio && !reduceMotion
    val fontScale = LocalDensity.current.fontScale
    val preferredDiameter = (224f * (fontScale / 1.3f).coerceAtLeast(1f)).dp

    val ringColor = when {
        state == HearingSessionState.ERROR -> colors.error
        state == HearingSessionState.STARTING -> colors.accent
        isPaused -> colors.warning
        isEnabled -> colors.accent
        highContrast -> colors.outline
        else -> colors.accent.copy(alpha = .3f)
    }
    val containerColor = when {
        state == HearingSessionState.STARTING -> colors.accentSoft
        isPaused -> colors.warningSoft
        isEnabled && isDarkTheme -> colors.accentSoft
        isEnabled -> colors.accent
        else -> colors.surface
    }
    val contentColor = when {
        state == HearingSessionState.STARTING -> colors.onAccentSoft
        isPaused -> colors.onWarning
        isEnabled && isDarkTheme -> colors.onAccentSoft
        isEnabled -> colors.onAccent
        else -> colors.fg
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

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
    val diameter = preferredDiameter.coerceAtMost(maxWidth)
    val controlDensity = LocalDensity.current
    var controlHeight by remember { mutableStateOf(diameter) }
    val controlShape = if (preferredDiameter > maxWidth || controlHeight > diameter + 1.dp) RoundedCornerShape(36.dp) else CircleShape
    Box(
        modifier = Modifier.width(diameter).heightIn(min = diameter)
            .onSizeChanged { controlHeight = with(controlDensity) { it.height.toDp() } },
        contentAlignment = Alignment.Center,
    ) {
        if (showRipples && controlShape == CircleShape) {
            val animation = rememberInfiniteTransition(label = "listening ripples")
            val progress by animation.animateFloat(0f, 1f,
                infiniteRepeatable(tween(2700, easing = LinearEasing), RepeatMode.Restart), label = "ripple progress")
            Canvas(modifier = Modifier.matchParentSize()) {
                repeat(3) { index ->
                    val phase = (progress + index / 3f) % 1f
                    drawCircle(
                        color = colors.coral.copy(alpha = .6f * (1f - phase)),
                        radius = size.minDimension / 2f * (1 + .32f * phase),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
        }
        Spacer(
            Modifier.matchParentSize()
                .drawWithCache {
                    val interior = Path().apply { addOutline(controlShape.createOutline(size, layoutDirection, this@drawWithCache)) }
                    onDrawWithContent {
                        clipPath(interior, ClipOp.Difference) { this@onDrawWithContent.drawContent() }
                    }
                }
                .shadow(16.dp, controlShape, clip = false),
        )
        Surface(
            modifier = Modifier
                .width(diameter).heightIn(min = diameter)
                .border(BorderStroke(3.dp, ringColor), controlShape)
                .toggleable(
                    value = isEnabled,
                    role = Role.Switch,
                    onValueChange = onEnabledChange,
                )
                .semantics {
                    contentDescription = controlLabel
                    stateDescription = stateText
                },
            shape = controlShape,
            color = containerColor.copy(alpha = if (highContrast) 1f else .82f),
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
                    modifier = Modifier.size(52.dp).testTag("hearing-icon"),
                    colorFilter = ColorFilter.tint(when {
                        state == HearingSessionState.ERROR -> colors.error
                        isPaused -> colors.warning
                        isEnabled && highContrast -> contentColor
                        isEnabled && !isDarkTheme && state != HearingSessionState.STARTING -> colors.onAccent
                        else -> colors.accent
                    }),
                )
                Spacer(modifier = Modifier.height(ShrobonSpacing.small))
                Text(
                    text = stateText,
                    fontWeight = FontWeight.ExtraBold,
                    style = MaterialTheme.typography.titleLarge,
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
        if (state == HearingSessionState.STARTING) {
            val rotation = if (reduceMotion) 0f else {
                val animation = rememberInfiniteTransition(label = "starting")
                val angle by animation.animateFloat(0f, 360f,
                    infiniteRepeatable(tween(1100, easing = LinearEasing)), label = "starting arc")
                angle
            }
            Canvas(Modifier.matchParentSize()) {
                drawArc(colors.accent, rotation, 150f, false, style = Stroke(3.dp.toPx()))
            }
        }
    }
    }
}

// Session status
@Composable
private fun ListeningStatus(hearingSession: HearingSessionSnapshot) {
    val isActive = hearingSession.state.isPassingAudio
    val colors = LocalShrobonColors.current
    val paused = hearingSession.state.keepsServiceAlive && !hearingSession.state.isStartingOrPassingAudio
    val error = hearingSession.error != null || hearingSession.state == HearingSessionState.ERROR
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
        Surface(shape = CircleShape, color = when { error -> colors.errorSoft; paused -> colors.warningSoft; else -> colors.surface },
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
            Row(Modifier.padding(horizontal = 18.dp, vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(12.dp).background(when { error -> colors.error; paused -> colors.warning; isActive -> colors.coral; else -> colors.outline }, CircleShape))
                Text(
                    text = statusText,
                    modifier = Modifier.weight(1f, fill = false),
                    color = if (paused && !error) colors.onWarning else colors.fg,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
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

// Input meter
@Composable
private fun AudioActivityMeter(isActive: Boolean, inputLevel: Float = 0f) {
    val normalizedInput = if (isActive && inputLevel.isFinite() && inputLevel > 0.0001f) {
        val decibels = 20f * log10(inputLevel.coerceAtLeast(0.00001f))
        ((decibels + 80f) / 60f).coerceIn(0f, 1f).pow(0.7f)
    } else {
        0f
    }
    val level by animateFloatAsState(
        targetValue = normalizedInput,
        animationSpec = tween(durationMillis = 32, easing = LinearEasing),
        label = "microphone input level",
    )
    val description = if (isActive) {
        localizedStringResource(R.string.activity_meter_level, (normalizedInput * 100).toInt())
    } else {
        localizedStringResource(R.string.activity_meter_inactive)
    }
    val meterColor = if (isActive) LocalShrobonColors.current.coral else {
        MaterialTheme.colorScheme.outline.copy(alpha = if (com.shrobon.ui.theme.LocalShrobonHighContrast.current) 1f else .55f)
    }
    val profile = floatArrayOf(0.45f, 0.70f, 0.95f, 1.0f, 0.95f, 0.70f, 0.45f)

    Canvas(
        modifier = Modifier
            .fillMaxWidth(0.60f)
            .height(36.dp)
            .semantics { contentDescription = description },
    ) {
        val gap = 6.dp.toPx()
        val availableWidth = size.width - gap * (profile.size - 1)
        val barWidth = min(6.dp.toPx(), availableWidth / profile.size)
        val totalWidth = barWidth * profile.size + gap * (profile.size - 1)
        var x = (size.width - totalWidth) / 2f
        val restingHeight = 4.dp.toPx()

        profile.forEach { factor ->
            val dynamicHeight = restingHeight + (size.height - restingHeight) * (factor * level).coerceIn(0f, 1f)
            val barHeight = if (isActive) dynamicHeight else
                restingHeight + (size.height - restingHeight) * factor * .24f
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

// Hearing volume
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

    Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
    Column(modifier = Modifier.fillMaxWidth().padding(18.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        ShrobonLabelValue(
            title = volumeLabel,
            value = valueString,
            titleColor = MaterialTheme.colorScheme.onSurface,
            valueColor = MaterialTheme.colorScheme.primary,
            titleStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            valueStyle = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.ExtraBold),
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
                 color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                IconButton(
                    onClick = onDecrease,
                    enabled = volume > MinimumVolume,
                    modifier = Modifier
                        .size(56.dp)
                        .semantics { contentDescription = decreaseDescription },
                ) {
                    Text(
                        text = localizedStringResource(R.string.decrease_symbol),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (volume > MinimumVolume) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline,
                    )
                }
            }
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            ShrobonSlider(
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
            )
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
            ) {
                IconButton(
                    onClick = onIncrease,
                    enabled = volume < maximumVolume,
                    modifier = Modifier
                        .size(56.dp)
                        .semantics { contentDescription = increaseDescription },
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = increaseDescription,
                        modifier = Modifier.size(24.dp),
                        tint = if (volume < maximumVolume) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
    }
}

// Audio devices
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
            ?: if (settings.preferredOutputDeviceKey == null) audioDevices.outputs.firstOrNull(AudioDeviceOption::isHeadphoneOutput) else null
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
    val outputValue = if (outputOption == null && settings.preferredOutputDeviceKey == null && !showActualRoute) {
        localizedStringResource(R.string.selected_device_unavailable)
    } else if (showActualRoute) {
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
        outputOption == null
    }

    ShrobonCard {
        HomeDeviceRow(
            label = localizedStringResource(R.string.microphone),
            isInput = true,
            value = microphoneValue,
            onClick = onMicrophoneClick,
        )
        ShrobonDivider()
        HomeDeviceRow(
            label = localizedStringResource(R.string.audio_output),
            isInput = false,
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
    isInput: Boolean,
    isUnavailable: Boolean = false,
    batteryPercentage: Int? = null,
) {
    val extraColors = LocalShrobonColors.current
    val valueColor = if (isUnavailable) extraColors.warning else MaterialTheme.colorScheme.onSurface

    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val compact = maxWidth / LocalDensity.current.fontScale < 340.dp
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp)
            .clickable(onClick = onClick, role = Role.Button)
            .padding(horizontal = ShrobonSpacing.medium, vertical = ShrobonSpacing.medium)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ShrobonIconTile(if (isInput) R.drawable.ic_microphone else R.drawable.ic_headphones)
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
            Spacer(modifier = Modifier.height(ShrobonSpacing.extraSmall))
            Text(
                text = value,
                color = valueColor,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.bodyLarge,
            )
            if (compact && batteryPercentage != null) {
                Spacer(modifier = Modifier.height(ShrobonSpacing.small))
                ShrobonBatteryIndicator(batteryPercentage)
            }
        }
        Spacer(modifier = Modifier.width(ShrobonSpacing.small))
        if (!compact && batteryPercentage != null) {
            ShrobonBatteryIndicator(batteryPercentage)
            Spacer(modifier = Modifier.width(ShrobonSpacing.small))
        }
        Icon(
            painter = painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    }
}

// Speech clarity
@Composable
private fun SpeechClaritySection(
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ShrobonCard(modifier = Modifier.fillMaxWidth()) {
        ShrobonToggleRow(
            title = localizedStringResource(R.string.automatic_speech_enhancement),
            summary = null,
            checked = enabled,
            onCheckedChange = onCheckedChange,
            leadingContent = { ShrobonIconTile(R.drawable.ic_voice, warm = true) },
        )
    }
}

// Automatic voice preferences
@Composable
private fun AdvancedNoiseCancellationSection(
    noiseSuppressionLevel: Int,
    distantVoiceBoost: Int,
    speechClarityBoost: Int,
    onNoiseSuppressionLevelChange: (Int) -> Unit,
    onDistantVoiceBoostChange: (Int) -> Unit,
    onSpeechClarityBoostChange: (Int) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }

    var localSuppression by remember(noiseSuppressionLevel) { mutableFloatStateOf(noiseSuppressionLevel.toFloat()) }
    var localDistantBoost by remember(distantVoiceBoost) { mutableFloatStateOf(distantVoiceBoost.toFloat()) }
    var localClarity by remember(speechClarityBoost) { mutableFloatStateOf(speechClarityBoost.toFloat()) }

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
    LaunchedEffect(localClarity) {
        delay(500L)
        val stepped = localClarity.roundToInt()
        if (stepped != speechClarityBoost) {
            onSpeechClarityBoostChange(stepped)
        }
    }

    ShrobonCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp)
                    .clickable(role = Role.Button) { expanded = !expanded }
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ShrobonIconTile(R.drawable.ic_tune)
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = localizedStringResource(R.string.advanced_noise_cancellation),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyLarge,
                    )

                }
                Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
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
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(ShrobonSpacing.medium),
                ) {
                    ShrobonDivider()

                    // Noise suppression
                    TuningSliderRow(
                        title = localizedStringResource(R.string.noise_suppression_floor),
                        valueDisplay = "${localSuppression.roundToInt()}%",
                        value = localSuppression,
                        valueRange = 0f..100f,
                        steps = 19,
                        onValueChange = { localSuppression = it },
                        onValueChangeFinished = {
                            onNoiseSuppressionLevelChange(localSuppression.roundToInt())
                        },
                    )

                    ShrobonDivider()

                    // Distant voice sensitivity
                    val distantBoostDisplay = String.format(Locale.US, "%.1fx", localDistantBoost / 100f)
                    TuningSliderRow(
                        title = localizedStringResource(R.string.distant_voice_sensitivity),
                        valueDisplay = distantBoostDisplay,
                        value = localDistantBoost,
                        valueRange = 100f..400f,
                        steps = 29,
                        onValueChange = { localDistantBoost = it },
                        onValueChangeFinished = {
                            onDistantVoiceBoostChange((localDistantBoost / 10).roundToInt() * 10)
                        },
                    )

                    ShrobonDivider()

                    // Speech clarity boost
                    val clarityDisplay = String.format(Locale.US, "%.1f", localClarity / 10f)
                    TuningSliderRow(
                        title = localizedStringResource(R.string.speech_clarity_boost),
                        valueDisplay = clarityDisplay,
                        value = localClarity,
                        valueRange = 10f..20f,
                        steps = 9,
                        onValueChange = { localClarity = it },
                        onValueChangeFinished = {
                            onSpeechClarityBoostChange(localClarity.roundToInt())
                        },
                    )

                    ShrobonDivider()

                    // Reset defaults
                    OutlinedButton(
                        onClick = {
                            localSuppression = 85f
                            localDistantBoost = 300f
                            localClarity = 15f
                            onNoiseSuppressionLevelChange(85)
                            onDistantVoiceBoostChange(300)
                            onSpeechClarityBoostChange(15)
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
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
internal fun NoiseCancellationSlider(
    noiseSuppressionLevel: Int,
    onNoiseSuppressionLevelChange: (Int) -> Unit,
) {
    TuningSliderRow(
        title = localizedStringResource(R.string.noise_suppression_floor),
        valueDisplay = localizedStringResource(R.string.hearing_volume_percent, noiseSuppressionLevel),
        value = noiseSuppressionLevel.toFloat(),
        valueRange = 0f..100f,
        steps = 19,
        onValueChange = { raw ->
            val stepped = ((raw / 5).roundToInt() * 5).coerceIn(0, 100)
            if (stepped != noiseSuppressionLevel) onNoiseSuppressionLevelChange(stepped)
        },
    )
}

@Composable
internal fun TuningSliderRow(
    title: String,
    valueDisplay: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        ShrobonLabelValue(
            title = title,
            value = valueDisplay,
            titleColor = MaterialTheme.colorScheme.onSurface,
            valueColor = MaterialTheme.colorScheme.primary,
            titleStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            valueStyle = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
        )

        ShrobonSlider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier.fillMaxWidth().semantics {
                contentDescription = title
                stateDescription = valueDisplay
            },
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
            onSpeechClarityBoostChange = {},
            onMicrophoneClick = {},
            onOutputClick = {},
            onToggleTheme = { _, _ -> },
            onTransitionProgress = {},
            onSettingsClick = null,
        )
    }
}
