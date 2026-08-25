package com.shrobon.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.shrobon.ShrobonAppVisibility
import com.shrobon.data.AppSettings
import com.shrobon.data.SettingsRepository
import com.shrobon.data.SettingsTransfer
import com.shrobon.data.ThemePreference
import com.shrobon.data.WarningAcknowledgement
import com.shrobon.audio.AudioDeviceCatalog
import com.shrobon.audio.AudioDeviceAutoStartPolicy
import com.shrobon.audio.AudioDeviceOption
import com.shrobon.audio.HearingServiceController
import com.shrobon.audio.HearingSession
import com.shrobon.ui.theme.ShrobonTheme
import com.shrobon.ui.theme.ShrobonThemeMode
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
    val settings by repository.settings.collectAsState(initial = AppSettings())
    val audioDevices by audioDeviceCatalog.devices.collectAsState()
    val hearingSession by HearingSession.snapshot.collectAsState()
    val appInForeground by ShrobonAppVisibility.foreground.collectAsState()
    val scope = rememberCoroutineScope()
    val navController = rememberNavController()
    val autoStartPolicy = remember { AudioDeviceAutoStartPolicy() }
    var settingsTransferStatus by remember { mutableStateOf<SettingsTransferStatus?>(null) }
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
    val exportSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                settingsTransferStatus = runCatching {
                    withContext(Dispatchers.IO) {
                        val output = requireNotNull(
                            applicationContext.contentResolver.openOutputStream(uri, "wt"),
                        )
                        output.bufferedWriter().use { it.write(SettingsTransfer.encode(settings)) }
                    }
                }.fold(
                    onSuccess = { SettingsTransferStatus.Exported },
                    onFailure = { SettingsTransferStatus.ExportFailed },
                )
            }
        }
    }
    val importSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                settingsTransferStatus = runCatching {
                    val json = withContext(Dispatchers.IO) {
                        val input = requireNotNull(
                            applicationContext.contentResolver.openInputStream(uri),
                        )
                        input.bufferedReader().use { it.readText() }.also {
                            require(it.length <= MaximumSettingsJsonCharacters)
                        }
                    }
                    repository.importSettings(json)
                }.fold(
                    onSuccess = { SettingsTransferStatus.Imported },
                    onFailure = { SettingsTransferStatus.ImportFailed },
                )
            }
        }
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
            permissionLauncher.launch(requiredPermissions.toTypedArray())
        }
    }

    LaunchedEffect(
        audioDevices.outputs,
        settings.startWhenDeviceConnects,
        appInForeground,
        hearingSession.state,
    ) {
        val connectedHeadphones = audioDevices.outputs
            .filter(AudioDeviceOption::isHeadphoneOutput)
            .mapTo(mutableSetOf(), AudioDeviceOption::preferenceKey)
        if (
            autoStartPolicy.shouldStart(
                connectedHeadphones = connectedHeadphones,
                enabled = settings.startWhenDeviceConnects,
                appInForeground = appInForeground,
                sessionState = hearingSession.state,
            )
        ) {
            startHearing()
        }
    }

    LaunchedEffect(
        settings.hearingVolume,
        settings.automaticSpeechEnhancement,
        settings.noiseReductionMode,
        settings.volumeBooster,
        settings.volumeBoosterLevel,
        settings.extendedGain,
        settings.leftVolume,
        settings.rightVolume,
        settings.balance,
        settings.noiseSuppressionLevel,
        settings.distantVoiceBoost,
        settings.noiseGateThreshold,
        settings.speechClarityBoost,
        settings.automaticSpeechEq,
        settings.manualEqBass,
        settings.manualEqVoiceClarity,
        settings.manualEqTreble,
    ) {
        HearingServiceController.setDspConfiguration(applicationContext, settings.toDspConfiguration())
    }

    LaunchedEffect(
        settings.preferredMicrophoneDeviceKey,
        settings.preferredOutputDeviceKey,
    ) {
        val selectedDevicesAvailable =
            (settings.preferredMicrophoneDeviceKey == null || selectedInput != null) &&
                resolvedOutput != null
        if (selectedDevicesAvailable && hearingSession.state.isStartingOrPassingAudio) {
            HearingServiceController.setRoute(
                applicationContext,
                selectedInput?.id,
                resolvedOutput?.id,
            )
        } else if (hearingSession.state.isStartingOrPassingAudio && resolvedOutput == null) {
            HearingServiceController.setRoute(applicationContext, selectedInput?.id, null)
        }
    }

    LaunchedEffect(
        hearingSession.state,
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
        ShrobonTheme(
            themeMode = settings.theme.toThemeMode(),
            highContrast = settings.highContrast,
        ) {
            NavHost(
                navController = navController,
                startDestination = HomeRoute,
                modifier = modifier,
            ) {
                composable(HomeRoute) {
                    val isSystemDark = isSystemInDarkTheme()
                    val isDarkTheme = when (settings.theme) {
                        ThemePreference.System -> isSystemDark
                        ThemePreference.Light -> false
                        ThemePreference.Dark -> true
                    }
                    HomeScreen(
                        settings = settings,
                        hearingSession = hearingSession,
                        audioDevices = selectableAudioDevices,
                        onHearingVolumeChange = { value ->
                            scope.launch { repository.setHearingVolume(value) }
                        },
                        onHearingEnabledChange = { enabled ->
                            if (enabled) startHearing()
                            else HearingServiceController.stop(applicationContext)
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
                        onToggleTheme = {
                            scope.launch {
                                repository.setTheme(
                                    if (isDarkTheme) ThemePreference.Light else ThemePreference.Dark,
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
                        onExportSettings = { exportSettingsLauncher.launch("shrobon-settings.json") },
                        onImportSettings = {
                            importSettingsLauncher.launch(arrayOf("application/json", "text/plain"))
                        },
                        settingsTransferStatus = settingsTransferStatus,
                        onDismissSettingsTransferStatus = { settingsTransferStatus = null },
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
        is SettingsEvent.NoiseReductionModeChanged -> setNoiseReductionMode(event.value)
        is SettingsEvent.NoiseSuppressionLevelChanged -> setNoiseSuppressionLevel(event.value)
        is SettingsEvent.DistantVoiceBoostChanged -> setDistantVoiceBoost(event.value)
        is SettingsEvent.NoiseGateThresholdChanged -> setNoiseGateThreshold(event.value)
        is SettingsEvent.AutomaticSpeechEqChanged -> setAutomaticSpeechEq(event.value)
        is SettingsEvent.ManualEqBassChanged -> setManualEqBass(event.value)
        is SettingsEvent.ManualEqVoiceClarityChanged -> setManualEqVoiceClarity(event.value)
        is SettingsEvent.ManualEqTrebleChanged -> setManualEqTreble(event.value)
        is SettingsEvent.VolumeBoosterChanged -> setVolumeBooster(event.value)
        is SettingsEvent.VolumeBoosterLevelChanged -> setVolumeBoosterLevel(event.value)
        is SettingsEvent.ExtendedGainChanged -> setExtendedGain(event.value)
        is SettingsEvent.StartOnConnectChanged -> setStartWhenDeviceConnects(event.value)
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
    hearingVolume = hearingVolume,
    noiseReductionEnabled = automaticSpeechEnhancement,
    automaticSpeechEqEnabled = automaticSpeechEq,
    volumeBoosterEnabled = volumeBooster,
    volumeBoosterLevel = volumeBoosterLevel,
    extendedGainEnabled = extendedGain,
    leftVolume = leftVolume,
    rightVolume = rightVolume,
    balance = balance,
    noiseSuppressionLevel = if (noiseReductionMode == com.shrobon.data.NoiseReductionMode.Automatic) {
        85
    } else {
        noiseSuppressionLevel
    },
    distantVoiceBoost = if (noiseReductionMode == com.shrobon.data.NoiseReductionMode.Automatic) {
        150
    } else {
        distantVoiceBoost
    },
    noiseGateThreshold = if (noiseReductionMode == com.shrobon.data.NoiseReductionMode.Automatic) {
        8
    } else {
        noiseGateThreshold
    },
    speechClarityBoost = speechClarityBoost,
    manualEqBass = manualEqBass,
    manualEqVoiceClarity = manualEqVoiceClarity,
    manualEqTreble = manualEqTreble,
)

private const val MaximumSettingsJsonCharacters = 262_144
