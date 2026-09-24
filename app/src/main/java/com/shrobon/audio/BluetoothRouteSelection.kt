package com.shrobon.audio

internal object BluetoothRouteSelection {
    data class Endpoint(val id: Int, val address: String, val name: String)

    fun sameDevice(a: Endpoint, b: Endpoint): Boolean = when {
        a.id == b.id -> true
        a.address.isNotBlank() && b.address.isNotBlank() -> a.address.equals(b.address, true)
        else -> a.name.isNotBlank() && a.name.equals(b.name, true)
    }

    fun match(input: Endpoint, outputs: List<Endpoint>): Int? {
        outputs.firstOrNull { it.id == input.id }?.let { return it.id }
        val addressMatches = outputs.filter {
            input.address.isNotBlank() && it.address.isNotBlank() &&
                input.address.equals(it.address, true)
        }
        if (addressMatches.isNotEmpty()) return addressMatches.singleOrNull()?.id
        return outputs.filter { sameDevice(input, it) }.singleOrNull()?.id
    }

    fun selectCommunicationOutput(
        input: Endpoint,
        requestedOutput: Endpoint,
        outputs: List<Endpoint>,
        requestedOutputIsMedia: Boolean,
    ): Int? {
        val pairedOutputId = match(input, outputs) ?: return null
        // A2DP is playback-only; headset capture must use the selected microphone's
        // paired call output. Cross-profile names and addresses need not match.
        if (requestedOutputIsMedia) return pairedOutputId
        return pairedOutputId.takeIf { match(requestedOutput, outputs) == it }
    }
}
