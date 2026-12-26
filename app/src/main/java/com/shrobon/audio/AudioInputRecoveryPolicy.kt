package com.shrobon.audio

internal class AudioInputRecoveryPolicy(
    private val stallTimeoutMillis: Long = 2500L,
    private val maximumRestarts: Int = 2,
) {
    enum class Decision { Healthy, Restart, Pause }

    private var lastFramesRead: Long? = null
    private var lastProgressMillis = 0L
    private var restarts = 0

    fun reset() {
        streamStarted()
        restarts = 0
    }

    fun streamStarted() {
        lastFramesRead = null
        lastProgressMillis = 0L
    }

    fun check(framesRead: Long, nowMillis: Long): Decision {
        if (lastFramesRead == null || framesRead != lastFramesRead) {
            lastFramesRead = framesRead
            lastProgressMillis = nowMillis
            return Decision.Healthy
        }
        if (nowMillis - lastProgressMillis < stallTimeoutMillis) return Decision.Healthy

        streamStarted()
        return if (restarts < maximumRestarts) {
            restarts++
            Decision.Restart
        } else {
            Decision.Pause
        }
    }
}
