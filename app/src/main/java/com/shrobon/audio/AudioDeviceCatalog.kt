package com.shrobon.audio

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import java.io.Closeable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AudioDeviceDirection {
    Input,
    Output,
}

enum class AudioDeviceKind {
    PhoneMicrophone,
    WiredMicrophone,
    UsbMicrophone,
    BluetoothMicrophone,
    OtherInput,
    WiredHeadphones,
    UsbAudio,
    BluetoothAudio,
    HearingDevice,
    PhoneSpeaker,
    OtherOutput,
}

data class AudioDeviceOption(
    val id: Int,
    val preferenceKey: String,
    val productName: String,
    val direction: AudioDeviceDirection,
    val kind: AudioDeviceKind,
    val batteryPercentage: Int? = null,
    private val verifiedHeadphoneOutput: Boolean = direction == AudioDeviceDirection.Output &&
        kind in setOf(
            AudioDeviceKind.WiredHeadphones,
            AudioDeviceKind.UsbAudio,
            AudioDeviceKind.BluetoothAudio,
            AudioDeviceKind.HearingDevice,
        ),
) {
    val isBluetooth: Boolean
        get() = kind == AudioDeviceKind.BluetoothMicrophone ||
            kind == AudioDeviceKind.BluetoothAudio ||
            kind == AudioDeviceKind.HearingDevice

    val isPhoneSpeaker: Boolean
        get() = kind == AudioDeviceKind.PhoneSpeaker

    val isHeadphoneOutput: Boolean
        get() = verifiedHeadphoneOutput
}

data class AudioDeviceSnapshot(
    val inputs: List<AudioDeviceOption> = emptyList(),
    val outputs: List<AudioDeviceOption> = emptyList(),
    val inputRoutes: List<AudioDeviceOption> = inputs,
    val outputRoutes: List<AudioDeviceOption> = outputs,
) {
    fun inputForKey(key: String?): AudioDeviceOption? =
        key?.let { selected -> optionsForKey(inputs, selected, AudioDeviceDirection.Input) }

    fun outputForKey(key: String?): AudioDeviceOption? =
        key?.let { selected -> optionsForKey(outputs, selected, AudioDeviceDirection.Output) }

    fun inputForId(id: Int?): AudioDeviceOption? =
        id?.let { routed -> inputRoutes.firstOrNull { it.id == routed } }

    fun outputForId(id: Int?): AudioDeviceOption? =
        id?.let { routed -> outputRoutes.firstOrNull { it.id == routed } }
}

class AudioDeviceCatalog(context: Context) : Closeable {
    private val applicationContext = context.applicationContext
    private val audioManager = applicationContext.getSystemService(AudioManager::class.java)
    private val bluetoothManager = applicationContext.getSystemService(BluetoothManager::class.java)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val batteryLevelsByAddress = mutableMapOf<String, Int>()
    private val batteryLevelsByName = mutableMapOf<String, Int>()
    private val mutableDevices = MutableStateFlow(readDevices())
    val devices: StateFlow<AudioDeviceSnapshot> = mutableDevices.asStateFlow()

    private val callback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) = refresh()

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) = refresh()
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != BluetoothBatteryAction) return
            val level = intent.getIntExtra(BluetoothBatteryLevelExtra, BatteryUnknown)
            if (level !in 0..100) return
            val device = intent.bluetoothDeviceExtra()
            synchronized(batteryLevelsByAddress) {
                device?.safeAddress()?.takeIf(String::isNotBlank)?.let {
                    batteryLevelsByAddress[it] = level
                }
                device?.safeName()?.takeIf(String::isNotBlank)?.let {
                    batteryLevelsByName[it] = level
                }
            }
            refresh()
        }
    }

    init {
        audioManager.registerAudioDeviceCallback(callback, mainHandler)
        registerBatteryReceiver()
        refresh()
    }

    override fun close() {
        audioManager.unregisterAudioDeviceCallback(callback)
        runCatching { applicationContext.unregisterReceiver(batteryReceiver) }
    }

    fun refresh() {
        mutableDevices.value = readDevices()
    }

    private fun readDevices(): AudioDeviceSnapshot {
        val inputs = audioManager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .filter(AudioDeviceInfo::isSource)
            .sortedWith(audioDeviceComparator(AudioDeviceDirection.Input))
            .map { it.toOption(AudioDeviceDirection.Input, batteryPercentage(it)) }
        val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter(AudioDeviceInfo::isSink)
            .sortedWith(audioDeviceComparator(AudioDeviceDirection.Output))
            .map { it.toOption(AudioDeviceDirection.Output, batteryPercentage(it)) }
        return AudioDeviceSnapshot(
            inputs = inputs.distinctBy(AudioDeviceOption::kind),
            outputs = outputs.distinctBy(AudioDeviceOption::kind),
            inputRoutes = inputs,
            outputRoutes = outputs,
        )
    }

    @SuppressLint("MissingPermission")
    private fun batteryPercentage(info: AudioDeviceInfo): Int? {
        val kind = if (info.isSource) inputKind(info.type) else outputKind(info.type)
        if (!kind.isBluetoothKind) return null
        val address = info.safeAddress()
        val name = info.productName?.toString()?.trim().orEmpty()
        synchronized(batteryLevelsByAddress) {
            batteryLevelsByAddress[address]?.let { return it }
            batteryLevelsByName[name]?.let { return it }
        }
        if (!canReadBluetoothDevices()) return null
        val device = runCatching {
            bluetoothManager?.adapter?.bondedDevices.orEmpty().firstOrNull { candidate ->
                val candidateAddress = candidate.safeAddress()
                val candidateName = candidate.safeName()
                (address.isNotBlank() && candidateAddress.equals(address, ignoreCase = true)) ||
                    (name.isNotBlank() && candidateName.equals(name, ignoreCase = true))
            }
        }.getOrNull() ?: return null
        val level = runCatching {
            BluetoothDevice::class.java
                .getMethod("getBatteryLevel")
                .invoke(device) as? Int
        }.getOrNull()?.takeIf { it in 0..100 } ?: return null
        synchronized(batteryLevelsByAddress) {
            device.safeAddress().takeIf(String::isNotBlank)?.let {
                batteryLevelsByAddress[it] = level
            }
            device.safeName().takeIf(String::isNotBlank)?.let {
                batteryLevelsByName[it] = level
            }
        }
        return level
    }

    private fun canReadBluetoothDevices(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            applicationContext.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) ==
            PackageManager.PERMISSION_GRANTED

    private fun registerBatteryReceiver() {
        val filter = IntentFilter(BluetoothBatteryAction)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            applicationContext.registerReceiver(
                batteryReceiver,
                filter,
                Context.RECEIVER_EXPORTED,
            )
        } else {
            @Suppress("DEPRECATION")
            applicationContext.registerReceiver(batteryReceiver, filter)
        }
    }
}

private fun AudioDeviceInfo.toOption(
    direction: AudioDeviceDirection,
    batteryPercentage: Int?,
): AudioDeviceOption {
    val name = productName?.toString()?.trim().orEmpty()
    val kind = if (direction == AudioDeviceDirection.Input) inputKind(type) else outputKind(type)
    return AudioDeviceOption(
        id = id,
        preferenceKey = "${direction.name.lowercase()}:${kind.name}",
        productName = name,
        direction = direction,
        kind = kind,
        batteryPercentage = batteryPercentage,
        verifiedHeadphoneOutput = direction == AudioDeviceDirection.Output &&
            AudioOutputSafety.isHeadphoneOutput(this),
    )
}

private fun optionsForKey(
    options: List<AudioDeviceOption>,
    key: String,
    direction: AudioDeviceDirection,
): AudioDeviceOption? = options.firstOrNull { it.preferenceKey == key }
    ?: legacyKindForKey(key, direction)?.let { kind -> options.firstOrNull { it.kind == kind } }

private fun legacyKindForKey(key: String, direction: AudioDeviceDirection): AudioDeviceKind? {
    val parts = key.split(':', limit = 3)
    val expectedPrefix = direction.name.lowercase()
    if (parts.size < 2 || parts[0] != expectedPrefix) return null
    val legacyType = parts[1].toIntOrNull() ?: return null
    return if (direction == AudioDeviceDirection.Input) inputKind(legacyType) else {
        outputKind(legacyType)
    }
}

private fun audioDeviceComparator(
    direction: AudioDeviceDirection,
): Comparator<AudioDeviceInfo> = compareBy(
    { info ->
        if (direction == AudioDeviceDirection.Input) inputRank(inputKind(info.type))
        else outputRank(outputKind(info.type))
    },
    { info -> deviceTypeRank(info.type, direction) },
    { it.productName?.toString()?.lowercase().orEmpty() },
)

private fun deviceTypeRank(type: Int, direction: AudioDeviceDirection): Int = when {
    direction == AudioDeviceDirection.Input && type == AudioDeviceInfo.TYPE_BUILTIN_MIC -> 0
    direction == AudioDeviceDirection.Output && type == AudioDeviceInfo.TYPE_BLE_HEADSET -> 0
    direction == AudioDeviceDirection.Output && type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> 1
    direction == AudioDeviceDirection.Output && type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> 2
    else -> 3
}

private val AudioDeviceKind.isBluetoothKind: Boolean
    get() = this == AudioDeviceKind.BluetoothMicrophone ||
        this == AudioDeviceKind.BluetoothAudio ||
        this == AudioDeviceKind.HearingDevice

private fun AudioDeviceInfo.safeAddress(): String = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    runCatching { address.orEmpty() }.getOrDefault("")
} else {
    ""
}

private fun BluetoothDevice.safeAddress(): String =
    runCatching { address.orEmpty() }.getOrDefault("")

@SuppressLint("MissingPermission")
private fun BluetoothDevice.safeName(): String =
    runCatching { name.orEmpty() }.getOrDefault("")

private fun Intent.bluetoothDeviceExtra(): BluetoothDevice? = if (
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
) {
    getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
} else {
    @Suppress("DEPRECATION")
    getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
}

private const val BluetoothBatteryAction =
    "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
private const val BluetoothBatteryLevelExtra =
    "android.bluetooth.device.extra.BATTERY_LEVEL"
private const val BatteryUnknown = -1

private fun inputKind(type: Int): AudioDeviceKind = when (type) {
    AudioDeviceInfo.TYPE_BUILTIN_MIC,
    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
    -> AudioDeviceKind.PhoneMicrophone
    AudioDeviceInfo.TYPE_WIRED_HEADSET -> AudioDeviceKind.WiredMicrophone
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    -> AudioDeviceKind.UsbMicrophone
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    -> AudioDeviceKind.BluetoothMicrophone
    else -> AudioDeviceKind.OtherInput
}

private fun outputKind(type: Int): AudioDeviceKind = when (type) {
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
    -> AudioDeviceKind.WiredHeadphones
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_ACCESSORY,
    AudioDeviceInfo.TYPE_USB_HEADSET,
    -> AudioDeviceKind.UsbAudio
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_BLE_BROADCAST,
    -> AudioDeviceKind.BluetoothAudio
    AudioDeviceInfo.TYPE_HEARING_AID -> AudioDeviceKind.HearingDevice
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
    -> AudioDeviceKind.PhoneSpeaker
    else -> AudioDeviceKind.OtherOutput
}

private fun inputRank(kind: AudioDeviceKind): Int = when (kind) {
    AudioDeviceKind.PhoneMicrophone -> 0
    AudioDeviceKind.WiredMicrophone -> 1
    AudioDeviceKind.UsbMicrophone -> 2
    AudioDeviceKind.BluetoothMicrophone -> 3
    else -> 4
}

private fun outputRank(kind: AudioDeviceKind): Int = when (kind) {
    AudioDeviceKind.HearingDevice -> 0
    AudioDeviceKind.WiredHeadphones -> 1
    AudioDeviceKind.UsbAudio -> 2
    AudioDeviceKind.BluetoothAudio -> 3
    AudioDeviceKind.PhoneSpeaker -> 4
    else -> 5
}
