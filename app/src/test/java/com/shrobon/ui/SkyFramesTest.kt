package com.shrobon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyFramesTest {
    @Test
    fun playbackMapsBothDirectionsToMatchingStillEndpoints() {
        assertEquals(0, SkyFrames.index(0, true))
        assertEquals(30, SkyFrames.index(1033, true))
        assertEquals(30, SkyFrames.index(0, false))
        assertEquals(0, SkyFrames.index(1033, false))
        assertEquals(0f, SkyFrames.dusk(0))
        assertEquals(1f, SkyFrames.dusk(30))
        assertEquals(0xFFFEE0D1, SkyFrames.cap(0))
        assertEquals(0xFF0B112B, SkyFrames.cap(30))
    }

    @Test
    fun progressIsMonotonicAndLateCallbacksClampToEndpoint() {
        (0..29).forEach { assertTrue(SkyFrames.dusk(it) <= SkyFrames.dusk(it + 1)) }
        assertEquals(30, SkyFrames.index(Int.MAX_VALUE, true))
        assertEquals(0, SkyFrames.index(-1, true))
    }
}
