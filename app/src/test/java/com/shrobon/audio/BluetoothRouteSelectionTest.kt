package com.shrobon.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class BluetoothRouteSelectionTest {
    private fun endpoint(id: Int, address: String = "", name: String = "Headset") =
        BluetoothRouteSelection.Endpoint(id, address, name)

    @Test fun matchesDifferentMicrophoneAndPlaybackIdsByAddress() {
        assertEquals(42, BluetoothRouteSelection.match(endpoint(12, "aa:bb"),
            listOf(endpoint(42, "AA:BB"), endpoint(43, "cc:dd"))))
    }

    @Test fun identicalNamesDoNotOverrideDifferentAddresses() {
        assertFalse(BluetoothRouteSelection.sameDevice(endpoint(12, "aa:bb"), endpoint(42, "cc:dd")))
    }

    @Test fun usesUniqueNameWhenAndroidDoesNotExposeAnAddress() {
        assertEquals(42, BluetoothRouteSelection.match(endpoint(12), listOf(endpoint(42))))
    }

    @Test fun rejectsAmbiguousOrUnknownHeadsets() {
        assertNull(BluetoothRouteSelection.match(endpoint(12), listOf(endpoint(42), endpoint(43))))
        assertNull(BluetoothRouteSelection.match(endpoint(12, name = ""), listOf(endpoint(42, name = ""))))
    }

    @Test fun acceptsSameIdAfterRouteIsReenumerated() {
        assertEquals(12, BluetoothRouteSelection.match(endpoint(12), listOf(endpoint(12), endpoint(43))))
    }
    @Test fun exactAddressWinsOverAnUnnamedEndpointWithTheSameName() {
        assertEquals(42, BluetoothRouteSelection.match(endpoint(12, "aa:bb"),
            listOf(endpoint(42, "AA:BB"), endpoint(43))))
    }

    @Test fun duplicateAddressesRemainAmbiguous() {
        assertNull(BluetoothRouteSelection.match(endpoint(12, "aa:bb"),
            listOf(endpoint(42, "AA:BB"), endpoint(43, "aa:bb"))))
    }

    @Test fun mediaOutputIdentityDoesNotRejectTheSelectedMicrophonesCallRoute() {
        // IDs/profile topology come from the vivo log; names/addresses are synthetic.
        val microphone = endpoint(7381, "call-address", "Call headset")
        val callOutput = endpoint(7378, "call-address", "Call headset")
        val mediaOutput = endpoint(7387, "media-address", "Music headset")
        assertEquals(7378, BluetoothRouteSelection.selectCommunicationOutput(
            microphone, mediaOutput, listOf(callOutput), requestedOutputIsMedia = true))
    }

    @Test fun mediaPlaybackAlwaysUsesTheSelectedMicrophonesPairedCallOutput() {
        val microphone = endpoint(12, "aa:bb")
        val outputs = listOf(endpoint(42, "aa:bb"), endpoint(43, "cc:dd"))
        assertEquals(42, BluetoothRouteSelection.selectCommunicationOutput(
            microphone, endpoint(50, "cc:dd"), outputs, requestedOutputIsMedia = true))
    }

    @Test fun mediaOutputCannotSelectAnUnknownOrAmbiguousMicrophoneRoute() {
        val media = endpoint(50)
        assertNull(BluetoothRouteSelection.selectCommunicationOutput(
            endpoint(12, "aa:bb"), media, emptyList(), requestedOutputIsMedia = true))
        assertNull(BluetoothRouteSelection.selectCommunicationOutput(
            endpoint(12), media, listOf(endpoint(42), endpoint(43)), requestedOutputIsMedia = true))
    }

    @Test fun explicitlySelectedTwoWayOutputMustStillMatchTheMicrophone() {
        val microphone = endpoint(12, "aa:bb")
        val outputs = listOf(endpoint(42, "aa:bb"), endpoint(43, "cc:dd"))
        assertNull(BluetoothRouteSelection.selectCommunicationOutput(
            microphone, outputs[1], outputs, requestedOutputIsMedia = false))
        assertEquals(42, BluetoothRouteSelection.selectCommunicationOutput(
            microphone, outputs[0], outputs, requestedOutputIsMedia = false))
    }
}
