# Shrobon — AI Context Map

> **Stack:** android | none | jetpack-compose | kotlin

> 1 routes (1 inferred) | 0 models | 45 components | 0 lib files | 0 env vars | 0 middleware
> **Token savings:** this file is ~1,800 tokens. Without it, AI exploration would cost ~20,300 tokens. **Saves ~18,500 tokens per conversation.**
> **Last scanned:** 2026-09-14 23:03 — re-run after significant changes

---

# Routes

- `ACTIVITY` `/MainActivity` `[inferred]`

---

# Components

- **LocalizedAppContent** [client] — props: language, textSize — `app\src\main\java\com\shrobon\ui\AppLocalization.kt`
- **AudioDevicePickerDialog** [client] — props: direction, devices, selectedKey, onSelect — `app\src\main\java\com\shrobon\ui\AudioDeviceUi.kt`
- **DeviceOptionRow** [client] — props: label, selected, onClick — `app\src\main\java\com\shrobon\ui\AudioDeviceUi.kt`
- **BluetoothBatteryIndicator** [client] — props: batteryPercentage — `app\src\main\java\com\shrobon\ui\AudioDeviceUi.kt`
- **BluetoothLatencyDialog** [client] — props: onAcknowledge — `app\src\main\java\com\shrobon\ui\AudioDeviceUi.kt`
- **ShrobonBatteryIndicator** [client] — props: batteryPercentage — `app\src\main\java\com\shrobon\ui\components\ShrobonBatteryIndicator.kt`
- **ShrobonCard** [client] — props: shape, containerColor — `app\src\main\java\com\shrobon\ui\components\ShrobonCards.kt`
- **ShrobonSection** [client] — props: title, icon, titleColor — `app\src\main\java\com\shrobon\ui\components\ShrobonCards.kt`
- **ShrobonScreenHeader** [client] — props: title, subtitle, onBack — `app\src\main\java\com\shrobon\ui\components\ShrobonHeader.kt`
- **ShrobonPreferenceRow** [client] — props: title, onClick — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonToggleRow** [client] — props: title, checked, onCheckedChange — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonSliderRow** [client] — props: title, value, valueRange, onValueChange — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonBalanceSliderRow** [client] — props: balance, onBalanceChange — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonSegmentedChoiceRow** [client] — props: title, selectedLevel, maxLevel, onLevelSelected — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonStepperRow** [client] — props: title, value, canDecrease, canIncrease, onDecrease — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonDivider** [client] — props: color — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **DiagnosticConsoleScreen** [client] — props: onBack — `app\src\main\java\com\shrobon\ui\DiagnosticConsoleScreen.kt`
- **TerminalLine** [client] — props: line — `app\src\main\java\com\shrobon\ui\DiagnosticConsoleScreen.kt`
- **HomeScreen** [client] — props: settings — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **HomeScreenContent** [client] — props: hearingSession, audioDevices, settings, onHearingEnabledChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **Header** [client] — props: isDarkTheme, onToggleTheme — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **HearingAssistanceControl** [client] — props: state, onEnabledChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **ListeningStatus** [client] — props: hearingSession — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **AudioActivityMeter** [client] — props: isActive, inputLevel — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **VolumeSection** [client] — props: volume, maximumVolume, isExtraVolume, onVolumeChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **AudioDevicesSection** [client] — props: settings, hearingSession, audioDevices, onMicrophoneClick — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **HomeDeviceRow** [client] — props: label, value, onClick — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **SpeechClaritySection** [client] — props: enabled, onCheckedChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **AdvancedNoiseCancellationSection** [client] — props: noiseSuppressionLevel, distantVoiceBoost, noiseGateThreshold, speechClarityBoost, onNoiseSuppressionLevelChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **TuningSliderRow** [client] — props: title, valueDisplay, description, value, valueRange, steps, onValueChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **HomeScreenPreview** [client] — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **SettingsScreen** [client] — props: settings, onEvent — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **LicensesScreen** [client] — props: onBack — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **LicenseComponentItem** [client] — props: name, license, description — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **PrivacyScreen** [client] — props: onBack — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **PrivacyPillarItem** [client] — props: title, content — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **InformationScreen** [client] — props: title, onBack — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **SelectionDialog** [client] — props: dialog, settings, onSelect — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **BoosterPreviewDialog** [client] — props: level, maximumLevel, previewReady, headphoneAvailable, previewFailed, onLevelSelected — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **ExtendedGainWarningDialog** [client] — props: onConfirm — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **GuidanceDialog** [client] — props: acknowledged, onAcknowledgedChange — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **ResetConfirmationDialog** [client] — props: onConfirm — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **SettingsScreenPreview** [client] — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **ShrobonApp** [client] — `app\src\main\java\com\shrobon\ui\ShrobonApp.kt`
- **ShrobonTheme** [client] — props: themeMode, highContrast, dynamicColor — `app\src\main\java\com\shrobon\ui\theme\Theme.kt`

---

_Generated by [codesight](https://github.com/Houseofmvps/codesight) — see your codebase clearly_