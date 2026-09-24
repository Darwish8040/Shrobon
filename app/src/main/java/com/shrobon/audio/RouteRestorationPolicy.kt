package com.shrobon.audio

internal class RouteRestorationPolicy {
    private var stableChecks = 0

    fun isReady(modeRestored: Boolean, bluetoothCaptureReleased: Boolean, devicesAvailable: Boolean): Boolean {
        stableChecks = if (modeRestored && bluetoothCaptureReleased && devicesAvailable) stableChecks + 1 else 0
        return stableChecks >= 4
    }
}
