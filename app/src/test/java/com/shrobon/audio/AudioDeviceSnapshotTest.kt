package com.shrobon.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class AudioDeviceSnapshotTest {
    @Test
    fun actualBluetoothCommunicationRouteResolvesEvenWhenPickerShowsMediaRoute() {
        val media = AudioDeviceOption(8, "output:BluetoothAudio", "Headset", AudioDeviceDirection.Output, AudioDeviceKind.BluetoothAudio)
        val communication = media.copy(id = 9)
        val snapshot = AudioDeviceSnapshot(outputs = listOf(media), outputRoutes = listOf(media, communication))

        assertEquals(media, snapshot.outputForKey(media.preferenceKey))
        assertEquals(communication, snapshot.outputForId(9))
        assertEquals(1, snapshot.outputs.size)
    }
}
