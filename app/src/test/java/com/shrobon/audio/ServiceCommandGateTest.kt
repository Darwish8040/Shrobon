package com.shrobon.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ServiceCommandGateTest {
    @Test
    fun newerCommandInvalidatesQueuedStop() {
        val gate = ServiceCommandGate()
        val stop = gate.next()
        val restart = gate.next()

        assertFalse(gate.isCurrent(stop))
        assertTrue(gate.isCurrent(restart))
    }
}
