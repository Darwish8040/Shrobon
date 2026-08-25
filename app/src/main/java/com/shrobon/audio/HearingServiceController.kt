package com.shrobon.audio

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

object HearingServiceController {
    fun start(
        context: Context,
        configuration: DspConfiguration,
        inputDeviceId: Int?,
        outputDeviceId: Int?,
    ) {
        val intent = HearingService.intent(context, HearingService.ActionStart)
            .putExtra(HearingService.ExtraInputDeviceId, inputDeviceId ?: 0)
            .putExtra(HearingService.ExtraOutputDeviceId, outputDeviceId ?: 0)
            .putDspConfiguration(configuration)
        ContextCompat.startForegroundService(context, intent)
    }

    fun stop(context: Context) {
        context.startService(HearingService.intent(context, HearingService.ActionStop))
    }

    fun setDspConfiguration(context: Context, configuration: DspConfiguration) {
        if (!HearingSession.snapshot.value.state.keepsServiceAlive) return
        context.startService(
            HearingService.intent(context, HearingService.ActionSetDsp)
                .putDspConfiguration(configuration),
        )
    }

    fun setRoute(context: Context, inputDeviceId: Int?, outputDeviceId: Int?) {
        if (!HearingSession.snapshot.value.state.keepsServiceAlive) return
        context.startService(
            HearingService.intent(context, HearingService.ActionSetRoute)
                .putExtra(HearingService.ExtraInputDeviceId, inputDeviceId ?: 0)
                .putExtra(HearingService.ExtraOutputDeviceId, outputDeviceId ?: 0),
        )
    }

    private fun Intent.putDspConfiguration(configuration: DspConfiguration): Intent {
        val safe = configuration.sanitized()
        return putExtra(HearingService.ExtraHearingGain, safe.hearingGain)
            .putExtra(HearingService.ExtraNoiseReduction, safe.noiseReductionEnabled)
            .putExtra(HearingService.ExtraAutomaticSpeechEq, safe.automaticSpeechEqEnabled)
            .putExtra(HearingService.ExtraVolumeBooster, safe.volumeBoosterEnabled)
            .putExtra(HearingService.ExtraBoosterGain, safe.boosterGain)
            .putExtra(HearingService.ExtraLeftGain, safe.leftGain)
            .putExtra(HearingService.ExtraRightGain, safe.rightGain)
            .putExtra(HearingService.ExtraBalance, safe.balance)
            .putExtra(HearingService.ExtraNoiseSuppressionLevel, safe.noiseSuppressionLevel)
            .putExtra(HearingService.ExtraDistantVoiceBoost, safe.distantVoiceBoost)
            .putExtra(HearingService.ExtraNoiseGateThreshold, safe.noiseGateThreshold)
            .putExtra(HearingService.ExtraSpeechClarityBoost, safe.speechClarityBoost)
            .putExtra(HearingService.ExtraManualEqBass, safe.manualEqBassDb)
            .putExtra(HearingService.ExtraManualEqVoiceClarity, safe.manualEqVoiceClarityDb)
            .putExtra(HearingService.ExtraManualEqTreble, safe.manualEqTrebleDb)
    }
}
