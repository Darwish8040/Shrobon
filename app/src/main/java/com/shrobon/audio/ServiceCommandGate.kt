package com.shrobon.audio

import java.util.concurrent.atomic.AtomicLong

internal class ServiceCommandGate {
    private val generation = AtomicLong()

    fun next(): Long = generation.incrementAndGet()

    fun isCurrent(command: Long): Boolean = generation.get() == command
}
