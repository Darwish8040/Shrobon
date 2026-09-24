# UI

> **Navigation aid.** Component inventory and prop signatures extracted via AST. Read the source files before adding props or modifying component logic.

**45 components** (jetpack-compose)

## Client Components

- **LocalizedAppContent** — props: language, textSize — `app\src\main\java\com\shrobon\ui\AppLocalization.kt`
- **AudioDevicePickerDialog** — props: direction, devices, selectedKey, onSelect — `app\src\main\java\com\shrobon\ui\AudioDeviceUi.kt`
- **DeviceOptionRow** — props: label, selected, onClick — `app\src\main\java\com\shrobon\ui\AudioDeviceUi.kt`
- **BluetoothBatteryIndicator** — props: batteryPercentage — `app\src\main\java\com\shrobon\ui\AudioDeviceUi.kt`
- **BluetoothLatencyDialog** — props: onAcknowledge — `app\src\main\java\com\shrobon\ui\AudioDeviceUi.kt`
- **ShrobonBatteryIndicator** — props: batteryPercentage — `app\src\main\java\com\shrobon\ui\components\ShrobonBatteryIndicator.kt`
- **ShrobonCard** — props: shape, containerColor — `app\src\main\java\com\shrobon\ui\components\ShrobonCards.kt`
- **ShrobonSection** — props: title, icon, titleColor — `app\src\main\java\com\shrobon\ui\components\ShrobonCards.kt`
- **ShrobonScreenHeader** — props: title, subtitle, onBack — `app\src\main\java\com\shrobon\ui\components\ShrobonHeader.kt`
- **ShrobonPreferenceRow** — props: title, onClick — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonToggleRow** — props: title, checked, onCheckedChange — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonSliderRow** — props: title, value, valueRange, onValueChange — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonBalanceSliderRow** — props: balance, onBalanceChange — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonSegmentedChoiceRow** — props: title, selectedLevel, maxLevel, onLevelSelected — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonStepperRow** — props: title, value, canDecrease, canIncrease, onDecrease — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **ShrobonDivider** — props: color — `app\src\main\java\com\shrobon\ui\components\ShrobonPreferenceRow.kt`
- **DiagnosticConsoleScreen** — props: onBack — `app\src\main\java\com\shrobon\ui\DiagnosticConsoleScreen.kt`
- **TerminalLine** — props: line — `app\src\main\java\com\shrobon\ui\DiagnosticConsoleScreen.kt`
- **HomeScreen** — props: settings — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **HomeScreenContent** — props: hearingSession, audioDevices, settings, onHearingEnabledChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **Header** — props: isDarkTheme, onToggleTheme — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **HearingAssistanceControl** — props: state, onEnabledChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **ListeningStatus** — props: hearingSession — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **AudioActivityMeter** — props: isActive, inputLevel — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **VolumeSection** — props: volume, maximumVolume, isExtraVolume, onVolumeChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **AudioDevicesSection** — props: settings, hearingSession, audioDevices, onMicrophoneClick — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **HomeDeviceRow** — props: label, value, onClick — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **SpeechClaritySection** — props: enabled, onCheckedChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **AdvancedNoiseCancellationSection** — props: noiseSuppressionLevel, distantVoiceBoost, noiseGateThreshold, speechClarityBoost, onNoiseSuppressionLevelChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **TuningSliderRow** — props: title, valueDisplay, description, value, valueRange, steps, onValueChange — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **HomeScreenPreview** — `app\src\main\java\com\shrobon\ui\HomeScreen.kt`
- **SettingsScreen** — props: settings, onEvent — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **LicensesScreen** — props: onBack — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **LicenseComponentItem** — props: name, license, description — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **PrivacyScreen** — props: onBack — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **PrivacyPillarItem** — props: title, content — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **InformationScreen** — props: title, onBack — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **SelectionDialog** — props: dialog, settings, onSelect — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **BoosterPreviewDialog** — props: level, maximumLevel, previewReady, headphoneAvailable, previewFailed, onLevelSelected — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **ExtendedGainWarningDialog** — props: onConfirm — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **GuidanceDialog** — props: acknowledged, onAcknowledgedChange — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **ResetConfirmationDialog** — props: onConfirm — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **SettingsScreenPreview** — `app\src\main\java\com\shrobon\ui\SettingsScreen.kt`
- **ShrobonApp** — `app\src\main\java\com\shrobon\ui\ShrobonApp.kt`
- **ShrobonTheme** — props: themeMode, highContrast, dynamicColor — `app\src\main\java\com\shrobon\ui\theme\Theme.kt`

---
_Back to [overview.md](./overview.md)_