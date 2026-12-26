package com.shrobon.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.shrobon.data.AppSettings
import com.shrobon.data.SettingsRepository
import com.shrobon.data.ThemePreference
import com.shrobon.data.WarningAcknowledgement
import com.shrobon.audio.AudioDeviceCatalog
import com.shrobon.audio.AudioDeviceOption
import com.shrobon.audio.HearingServiceController
import com.shrobon.audio.HearingSession
import com.shrobon.ui.theme.ShrobonTheme
import com.shrobon.ui.theme.PlaybackShrobonTheme
import com.shrobon.ui.theme.ShrobonThemeMode
import kotlinx.coroutines.launch

private const val HomeRoute = "home"
private const val SettingsRoute = "settings"
private const val LicensesRoute = "licenses"
private const val PrivacyRoute = "privacy"
private const val DiagnosticConsoleRoute = "diagnostic_console"

@Composable
fun ShrobonApp(modifier: Modifier = Modifier) {
    val applicationContext = LocalContext.current.applicationContext
    val repository = remember(applicationContext) { SettingsRepository(applicationContext) }
    val audioDeviceCatalog = remember(applicationContext) { AudioDeviceCatalog(applicationContext) }
    val initialSettings = remember(repository) { AppSettings(speechEnhancementModel = repository.defaultModel) }
    val settings by repository.settings.collectAsState(initial = initialSettings)
    val audioDevices by audioDeviceCatalog.devices.collectAsState()
    val hearingSession by HearingSession.snapshot.collectAsState()
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val transitionDusk = remember { mutableStateOf<Float?>(null) }
    val updateTransition = remember { { progress: Float? -> transitionDusk.value = progress } }
    var permissionStartPending by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val selectedInput = audioDevices.inputForKey(settings.preferredMicrophoneDeviceKey)
    val selectedOutput = audioDevices
        .outputForKey(settings.preferredOutputDeviceKey)
        ?.takeIf(AudioDeviceOption::isHeadphoneOutput)
    val resolvedOutput = selectedOutput ?: if (settings.preferredOutputDeviceKey == null) {
        audioDevices.outputs.firstOrNull(AudioDeviceOption::isHeadphoneOutput)
    } else {
        null
    }
    val selectableAudioDevices = audioDevices.copy(
        outputs = audioDevices.outputs.filter(AudioDeviceOption::isHeadphoneOutput),
    )
    val relevantBluetoothOutput = audioDevices.outputForId(
        hearingSession.actualOutputDeviceId,
    ) ?: resolvedOutput
    val bluetoothWarningKey = relevantBluetoothOutput
        ?.takeIf(AudioDeviceOption::isBluetooth)
        ?.let { WarningAcknowledgement.bluetoothLatency(it.preferenceKey) }

    DisposableEffect(audioDeviceCatalog) {
        onDispose(audioDeviceCatalog::close)
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        if (!permissionStartPending) return@rememberLauncherForActivityResult
        permissionStartPending = false
        if (
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.RECORD_AUDIO,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            startHearingServiceIfRouteAvailable(
                applicationContext = applicationContext,
                settings = settings,
                selectedInput = selectedInput,
                selectedOutput = resolvedOutput,
            )
        } else {
            HearingSession.reportMicrophonePermissionDenied()
        }
    }
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        audioDeviceCatalog.refresh()
    }

    fun requestBluetoothBatteryPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.BLUETOOTH_CONNECT,
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            audioDeviceCatalog.refresh()
        } else {
            bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }

    fun startHearing() {
        if (resolvedOutput == null) {
            HearingSession.reportHeadphonesRequired()
            return
        }
        val requiredPermissions = buildList {
            if (
                ContextCompat.checkSelfPermission(
                    applicationContext,
                    Manifest.permission.RECORD_AUDIO,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    applicationContext,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
        if (requiredPermissions.isEmpty()) {
            startHearingServiceIfRouteAvailable(
                applicationContext = applicationContext,
                settings = settings,
                selectedInput = selectedInput,
                selectedOutput = resolvedOutput,
            )
        } else {
            permissionStartPending = true
            HearingSession.update(com.shrobon.audio.HearingSessionState.STARTING)
            permissionLauncher.launch(requiredPermissions.toTypedArray())
        }
    }

    LaunchedEffect(
        settings.playbackVolume,
        settings.automaticSpeechEnhancement,
        settings.speechEnhancementModel,
        settings.volumeBooster,
        settings.volumeBoosterLevel,
        settings.extendedGain,
        settings.leftVolume,
        settings.rightVolume,
        settings.balance,
        settings.noiseSuppressionLevel,
        settings.distantVoiceBoost,
        settings.speechClarityBoost,
        settings.presenceGainDb,
        settings.presenceFrequencyHz,
        settings.lowMidCutDb,
        settings.lowMidFrequencyHz,
        settings.outputGainDb,
    ) {
        if (!permissionStartPending) {
            HearingServiceController.setDspConfiguration(applicationContext, settings.toDspConfiguration())
        }
    }

    LaunchedEffect(
        settings.preferredMicrophoneDeviceKey,
        settings.preferredOutputDeviceKey,
    ) {
        val selectedDevicesAvailable =
            (settings.preferredMicrophoneDeviceKey == null || selectedInput != null) &&
                resolvedOutput != null
        if (selectedDevicesAvailable && hearingSession.state.keepsServiceAlive && !permissionStartPending) {
            HearingServiceController.setRoute(
                applicationContext,
                selectedInput?.id,
                resolvedOutput?.id,
            )
        } else if (hearingSession.state.isStartingOrPassingAudio && !permissionStartPending && !selectedDevicesAvailable) {
            HearingServiceController.setRoute(applicationContext, selectedInput?.id, null)
        }
    }

    LaunchedEffect(
        selectedInput?.id,
        resolvedOutput?.id,
    ) {
        val selectedDevicesAvailable =
            (settings.preferredMicrophoneDeviceKey == null || selectedInput != null) &&
                resolvedOutput != null
        if (
            hearingSession.state == com.shrobon.audio.HearingSessionState.DEVICE_DISCONNECTED &&
            selectedDevicesAvailable
        ) {
            HearingServiceController.setRoute(
                applicationContext,
                selectedInput?.id,
                resolvedOutput?.id,
            )
        }
    }

    LaunchedEffect(
        settings.preferredMicrophoneDeviceKey,
        selectedInput?.preferenceKey,
    ) {
        val storedKey = settings.preferredMicrophoneDeviceKey
        val simplifiedKey = selectedInput?.preferenceKey
        if (storedKey != null && simplifiedKey != null && storedKey != simplifiedKey) {
            repository.setPreferredMicrophoneDevice(simplifiedKey)
        }
    }

    LaunchedEffect(
        settings.preferredOutputDeviceKey,
        selectedOutput?.preferenceKey,
    ) {
        val storedKey = settings.preferredOutputDeviceKey
        val simplifiedKey = selectedOutput?.preferenceKey
        if (storedKey != null && simplifiedKey != null && storedKey != simplifiedKey) {
            repository.migratePreferredOutputDevice(simplifiedKey)
        }
    }

    LocalizedAppContent(
        language = settings.language,
        textSize = settings.textSize,
    ) {
        PlaybackShrobonTheme(
            themeMode = settings.theme.toThemeMode(),
            highContrast = settings.highContrast,
            progress = transitionDusk,
        ) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                modifier = modifier,
            ) {
                composable(HomeRoute) {
                    HomeScreen(
                        settings = settings,
                        hearingSession = hearingSession,
                        audioDevices = selectableAudioDevices,
                        onHearingVolumeChange = { value ->
                            scope.launch { repository.setHearingVolume(value) }
                        },
                        onSpeechEnhancementModelChange = { value ->
                            scope.launch { repository.setSpeechEnhancementModel(value) }
                        },
                        onHearingEnabledChange = { enabled ->
                            if (enabled) startHearing()
                            else if (permissionStartPending) {
                                permissionStartPending = false
                                HearingSession.update(com.shrobon.audio.HearingSessionState.OFF)
                            } else HearingServiceController.stop(applicationContext)
                        },
                        onSpeechEnhancementChange = { enabled ->
                            scope.launch { repository.setAutomaticSpeechEnhancement(enabled) }
                        },
                        onNoiseSuppressionLevelChange = { value ->
                            scope.launch { repository.setNoiseSuppressionLevel(value) }
                        },
                        onDistantVoiceBoostChange = { value ->
                            scope.launch { repository.setDistantVoiceBoost(value) }
                        },
                        onSpeechClarityBoostChange = { value ->
                            scope.launch { repository.setSpeechClarityBoost(value) }
                        },
                        onMicrophoneSelected = { option ->
                            scope.launch {
                                repository.setPreferredMicrophoneDevice(option?.preferenceKey)
                                if (hearingSession.state ==
                                    com.shrobon.audio.HearingSessionState.DEVICE_DISCONNECTED
                                ) {
                                    HearingServiceController.setRoute(
                                        applicationContext,
                                        option?.id,
                                        resolvedOutput?.id,
                                    )
                                }
                            }
                        },
                        onOutputSelected = { option ->
                            scope.launch {
                                val safeOption = option?.takeIf(AudioDeviceOption::isHeadphoneOutput)
                                repository.setPreferredOutputDevice(
                                    safeOption?.preferenceKey,
                                    isPhoneSpeaker = false,
                                )
                                if (hearingSession.state ==
                                    com.shrobon.audio.HearingSessionState.DEVICE_DISCONNECTED
                                ) {
                                    HearingServiceController.setRoute(
                                        applicationContext,
                                        selectedInput?.id,
                                        safeOption?.id ?: audioDevices.outputs
                                            .firstOrNull(AudioDeviceOption::isHeadphoneOutput)
                                            ?.id,
                                    )
                                }
                            }
                        },
                        onBluetoothBatteryPermissionRequest =
                            ::requestBluetoothBatteryPermission,
                        showBluetoothLatencyNotice = bluetoothWarningKey != null &&
                            bluetoothWarningKey !in settings.warningAcknowledgements,
                        onBluetoothLatencyAcknowledged = {
                            bluetoothWarningKey?.let { warning ->
                                scope.launch { repository.setWarningAcknowledged(warning, true) }
                            }
                        },
                        onTransitionProgress = updateTransition,
                        onToggleTheme = { toDark, animate ->
                            transitionDusk.value = if (animate) {
                                if (toDark) 0f else 1f
                            } else {
                                null
                            }
                            scope.launch {
                                repository.setTheme(
                                    if (toDark) ThemePreference.Dark else ThemePreference.Light,
                                )
                            }
                        },
                        onSettingsClick = { navController.navigate(SettingsRoute) },
                    )
                }
                composable(SettingsRoute) {
                    SettingsScreen(
                        settings = settings,
                        onEvent = { event ->
                            scope.launch { repository.apply(event) }
                        },
                        onBack = { navController.popBackStack() },
                        onLicenses = { navController.navigate(LicensesRoute) },
                        onPrivacy = { navController.navigate(PrivacyRoute) },
                        onOpenDiagnosticConsole = { navController.navigate(DiagnosticConsoleRoute) },
                        audioDevices = selectableAudioDevices,
                        onMicrophoneSelected = { option ->
                            scope.launch {
                                repository.setPreferredMicrophoneDevice(option?.preferenceKey)
                                if (hearingSession.state ==
                                    com.shrobon.audio.HearingSessionState.DEVICE_DISCONNECTED
                                ) {
                                    HearingServiceController.setRoute(
                                        applicationContext,
                                        option?.id,
                                        resolvedOutput?.id,
                                    )
                                }
                            }
                        },
                        onOutputSelected = { option ->
                            scope.launch {
                                val safeOption = option?.takeIf(AudioDeviceOption::isHeadphoneOutput)
                                repository.setPreferredOutputDevice(
                                    safeOption?.preferenceKey,
                                    isPhoneSpeaker = false,
                                )
                                if (hearingSession.state ==
                                    com.shrobon.audio.HearingSessionState.DEVICE_DISCONNECTED
                                ) {
                                    HearingServiceController.setRoute(
                                        applicationContext,
                                        selectedInput?.id,
                                        safeOption?.id ?: audioDevices.outputs
                                            .firstOrNull(AudioDeviceOption::isHeadphoneOutput)
                                            ?.id,
                                    )
                                }
                            }
                        },
                        onBluetoothBatteryPermissionRequest =
                            ::requestBluetoothBatteryPermission,
                    )
                }
                composable(LicensesRoute) {
                    LicensesScreen(onBack = { navController.popBackStack() })
                }
                composable(PrivacyRoute) {
                    PrivacyScreen(onBack = { navController.popBackStack() })
                }
                composable(DiagnosticConsoleRoute) {
                    DiagnosticConsoleScreen(onBack = { navController.popBackStack() })
                }
            }
        }
    }
}

private fun ThemePreference.toThemeMode(): ShrobonThemeMode = when (this) {
    ThemePreference.System -> ShrobonThemeMode.System
    ThemePreference.Light -> ShrobonThemeMode.Light
    ThemePreference.Dark -> ShrobonThemeMode.Dark
}

private suspend fun SettingsRepository.apply(event: SettingsEvent) {
    when (event) {
        is SettingsEvent.ThemeChanged -> setTheme(event.value)
        is SettingsEvent.TextSizeChanged -> setTextSize(event.value)
        is SettingsEvent.HighContrastChanged -> setHighContrast(event.value)
        is SettingsEvent.HearingVolumeChanged -> setHearingVolume(event.value)
        is SettingsEvent.HapticFeedbackChanged -> setHapticFeedback(event.value)
        is SettingsEvent.BalanceChanged -> setBalance(event.value)
        is SettingsEvent.LeftVolumeChanged -> setLeftVolume(event.value)
        is SettingsEvent.RightVolumeChanged -> setRightVolume(event.value)
        is SettingsEvent.AdvancedModeChanged -> setAdvancedMode(event.value)
        is SettingsEvent.LanguageChanged -> setLanguage(event.value)
        is SettingsEvent.WarningAcknowledged -> setWarningAcknowledged(
            WarningAcknowledgement.BackgroundBatteryGuidance,
            event.value,
        )
        is SettingsEvent.SpeechEnhancementChanged ->
            setAutomaticSpeechEnhancement(event.value)
        is SettingsEvent.SpeechEnhancementModelChanged ->
            setSpeechEnhancementModel(event.value)
        is SettingsEvent.VolumeBoosterChanged -> setVolumeBooster(event.value)
        is SettingsEvent.VolumeBoosterLevelChanged -> setVolumeBoosterLevel(event.value)
        is SettingsEvent.ExtendedGainChanged -> setExtendedGain(event.value)
        is SettingsEvent.StartOnConnectChanged -> setStartWhenDeviceConnects(event.value)
        is SettingsEvent.SpeechTuningChanged -> setSpeechTuning(event.control, event.value)
        SettingsEvent.ResetSpeechTuning -> resetSpeechTuning()
        SettingsEvent.ResetAll -> resetAll()
    }
}

private fun startHearingServiceIfRouteAvailable(
    applicationContext: android.content.Context,
    settings: AppSettings,
    selectedInput: AudioDeviceOption?,
    selectedOutput: AudioDeviceOption?,
) {
    val selectedDevicesAvailable =
        (settings.preferredMicrophoneDeviceKey == null || selectedInput != null) &&
            selectedOutput != null
    if (!selectedDevicesAvailable) {
        if (selectedOutput == null) HearingSession.reportHeadphonesRequired()
        else HearingSession.reportDeviceDisconnected()
        return
    }
    HearingServiceController.start(
        applicationContext,
        settings.toDspConfiguration(),
        selectedInput?.id,
        selectedOutput?.id,
    )
}

private fun AppSettings.toDspConfiguration() = com.shrobon.audio.DspConfiguration.fromControls(
    hearingVolume = playbackVolume,
    speechEqualizerEnabled = automaticSpeechEnhancement,
    speechEnhancementModel = speechEnhancementModel,
    volumeBoosterEnabled = volumeBooster,
    volumeBoosterLevel = volumeBoosterLevel,
    extendedGainEnabled = extendedGain,
    leftVolume = leftVolume,
    rightVolume = rightVolume,
    balance = balance,
    noiseSuppressionLevel = noiseSuppressionLevel,
    distantVoiceBoost = distantVoiceBoost,
    speechClarityBoost = speechClarityBoost,
    presenceGainDb = presenceGainDb,
    presenceFrequencyHz = presenceFrequencyHz,
    lowMidCutDb = lowMidCutDb,
    lowMidFrequencyHz = lowMidFrequencyHz,
    outputGainDb = outputGainDb,
)
