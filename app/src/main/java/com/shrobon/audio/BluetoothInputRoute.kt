package com.shrobon.audio

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import com.shrobon.diagnostics.DiagnosticLog
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

// Route setup must stay off the audio callback.
@Suppress("DEPRECATION")
class BluetoothInputRoute(
    private val context: Context,
    private val manager: AudioManager,
    private val executor: ScheduledExecutorService,
) {
    data class Route(val inputId: Int, val outputId: Int, val communication: Boolean)
    private var generation = 0
    private var previousMode: Int? = null
    private var selectedOutput: AudioDeviceInfo? = null
    private var receiver: BroadcastReceiver? = null
    private var legacyScoStarted = false
    private var restoringMode: Int? = null
    private var lastInput: AudioDeviceInfo? = null
    private var lastOutput: AudioDeviceInfo? = null
    @Volatile private var scoConnected = false
    val ownsRoute: Boolean get() = previousMode != null
    var isPreparing = false
        private set

    fun prepare(inputId: Int, outputId: Int, ready: (Route?) -> Unit) {
        val requestedInput = manager.getDevices(AudioManager.GET_DEVICES_INPUTS).firstOrNull { it.id == inputId }
            ?: lastInput?.takeIf { it.id == inputId }
        val requestedOutput = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).firstOrNull { it.id == outputId }
            ?: lastOutput?.takeIf { it.id == outputId }
        lastInput = requestedInput
        lastOutput = requestedOutput
        release()
        val token = generation
        isPreparing = true
        fun complete(route: Route?) {
            if (generation != token) return
            isPreparing = false
            ready(route)
        }
        val restoration = RouteRestorationPolicy()
        fun awaitRestoredMode(attempt: Int) {
            if (generation != token) return
            val inputs = manager.getDevices(AudioManager.GET_DEVICES_INPUTS).toList()
            val outputs = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
            val resolvedInput = requestedInput?.resolve(inputs) ?: inputs.firstOrNull { it.id == inputId }
            val resolvedOutput = requestedOutput?.resolve(outputs) ?: outputs.firstOrNull { it.id == outputId }
            val restoring = restoringMode
            if (restoring != null) {
                val captureReleased = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    manager.communicationDevice?.let { !isBluetoothInput(it.type) } ?: true
                } else !manager.isBluetoothScoOn
                val settled = restoration.isReady(
                    modeRestored = manager.mode == restoring,
                    bluetoothCaptureReleased = captureReleased,
                    devicesAvailable = (inputId == 0 || resolvedInput != null) && resolvedOutput != null,
                )
                if (!settled) {
                    if (attempt >= 50) {
                        DiagnosticLog.info("bluetooth-route", "restore timed out mode=${manager.mode} captureReleased=$captureReleased")
                        complete(null)
                    } else {
                        executor.schedule({ awaitRestoredMode(attempt + 1) }, 100, TimeUnit.MILLISECONDS)
                    }
                    return
                }
                DiagnosticLog.info("bluetooth-route", "restored media route input=${resolvedInput?.id ?: 0} output=${resolvedOutput?.id}")
            }
            if ((inputId != 0 && resolvedInput == null) || resolvedOutput == null) {
                complete(null)
                return
            }
            restoringMode = null
            lastInput = resolvedInput
            lastOutput = resolvedOutput
            runCatching { prepareRoute(resolvedInput?.id ?: 0, resolvedOutput.id) { route ->
                isPreparing = false
                ready(route)
            } }.onFailure {
                DiagnosticLog.info("bluetooth-route", "setup exception=${it.javaClass.simpleName}")
                release()
                ready(null)
            }
        }
        awaitRestoredMode(0)
    }

    private fun prepareRoute(inputId: Int, outputId: Int, ready: (Route?) -> Unit) {
        val input = manager.getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { it.id == inputId }
        if (inputId != 0 && input == null) {
            DiagnosticLog.info("audio-route", "selected input disappeared before preparation input=$inputId")
            ready(null)
            return
        }
        if (input == null || !isBluetoothInput(input.type)) {
            ready(Route(inputId, outputId, false))
            return
        }
        val requestedOutput = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.id == outputId }
        val outputs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.availableCommunicationDevices
        } else {
            manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        }
        val candidates = outputs.filter { it.type == input.type }
        val selectedId = requestedOutput?.takeIf { isBluetoothOutput(it.type) }?.let {
            BluetoothRouteSelection.selectCommunicationOutput(
                input.endpoint(), it.endpoint(), candidates.map { candidate -> candidate.endpoint() },
                requestedOutputIsMedia = it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            )
        }
        val selected = candidates.firstOrNull { it.id == selectedId }
        DiagnosticLog.info("bluetooth-route", "prepare api=${Build.VERSION.SDK_INT} mode=${manager.mode} " +
            "input=${input.id}/${input.type} output=$outputId/${requestedOutput?.type} " +
            "candidates=${candidates.joinToString { "${it.id}/${it.type}" }} selected=$selectedId")
        if (selected == null) {
            DiagnosticLog.info("bluetooth-route", "no matching two-way headset route")
            ready(null)
            return
        }
        DiagnosticLog.info("bluetooth-route", "using microphone-paired output=${selected.id} " +
            "requestedOutput=$outputId mediaProfile=${requestedOutput?.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP}")
        if (manager.mode != AudioManager.MODE_NORMAL) {
            DiagnosticLog.info("bluetooth-route", "communication mode already in use")
            ready(null)
            return
        }
        previousMode = manager.mode
        selectedOutput = selected
        val accepted = runCatching {
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                manager.setCommunicationDevice(selected)
            } else {
                scoConnected = false
                receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        if (intent?.action == AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED) {
                            scoConnected = intent.getIntExtra(AudioManager.EXTRA_SCO_AUDIO_STATE, -1) ==
                                AudioManager.SCO_AUDIO_STATE_CONNECTED
                        }
                    }
                }.also { context.registerReceiver(it, IntentFilter(AudioManager.ACTION_SCO_AUDIO_STATE_UPDATED)) }
                legacyScoStarted = true
                manager.startBluetoothSco()
                manager.isBluetoothScoOn = true
                true
            }
        }.getOrElse {
            DiagnosticLog.info("bluetooth-route", "request failed: ${it.javaClass.simpleName}")
            false
        }
        if (!accepted) {
            release()
            ready(null)
            return
        }
        val token = generation
        var stableChecks = 0
        fun awaitRoute(attempt: Int) {
            if (token != generation) return
            val inputs = manager.getDevices(AudioManager.GET_DEVICES_INPUTS)
                .filter { it.type == input.type }
            val activeInputId = BluetoothRouteSelection.match(input.endpoint(), inputs.map { it.endpoint() })
            stableChecks = if (isReady() && activeInputId != null) stableChecks + 1 else 0
            if (stableChecks >= 4 && activeInputId != null) {
                DiagnosticLog.info("bluetooth-route", "ready input=$activeInputId output=${selected.id}")
                ready(Route(activeInputId, selected.id, true))
            } else if (attempt >= 80) {
                DiagnosticLog.info("bluetooth-route", "connection timed out mode=${manager.mode} " +
                    "ready=${isReady()} input=$activeInputId expectedOutput=${selected.id}")
                release()
                ready(null)
            } else {
                executor.schedule({ awaitRoute(attempt + 1) }, 100, TimeUnit.MILLISECONDS)
            }
        }
        awaitRoute(0)
    }

    fun isReady(): Boolean = !ownsRoute || runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.communicationDevice?.id == selectedOutput?.id
        } else scoConnected
    }.getOrDefault(false)

    fun release() {
        generation++
        isPreparing = false
        val mode = previousMode
        if (mode != null) {
            restoringMode = mode
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching { manager.clearCommunicationDevice() }
            } else if (legacyScoStarted) {
                runCatching { manager.stopBluetoothSco(); manager.isBluetoothScoOn = false }
            }
            runCatching {
                if (manager.mode == AudioManager.MODE_IN_COMMUNICATION) {
                    manager.mode = mode
                }
            }
        }
        receiver?.let { runCatching { context.unregisterReceiver(it) } }
        receiver = null
        legacyScoStarted = false
        scoConnected = false
        selectedOutput = null
        previousMode = null
    }

    private fun AudioDeviceInfo.endpoint() = BluetoothRouteSelection.Endpoint(
        id, if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) address.orEmpty() else "",
        productName?.toString().orEmpty(),
    )

    private fun AudioDeviceInfo.resolve(devices: List<AudioDeviceInfo>): AudioDeviceInfo? {
        val candidates = devices.filter { it.type == type }
        val matched = BluetoothRouteSelection.match(endpoint(), candidates.map { it.endpoint() })
        return candidates.firstOrNull { it.id == matched }
    }

    private fun isBluetoothOutput(type: Int) = isBluetoothInput(type) ||
        type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP

    private fun isBluetoothInput(type: Int) = type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && type == AudioDeviceInfo.TYPE_BLE_HEADSET)
}
