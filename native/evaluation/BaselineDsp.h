// Frozen production DSP from 529f644e46fa5d41ef8e6ddd7a3309ec39d53624.
// Evaluation baseline only; the candidate uses HearingDsp.h directly.
#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>
namespace baseline {
constexpr float kLimiterCeiling = 0.85F;
constexpr float kPi = 3.14159265358979323846F;
constexpr float kSpeechHighPassHz = 100.0F;
constexpr float kSpeechPresenceHz = 2400.0F;
constexpr float kSpeechPresenceDb = 3.5F;
constexpr float kLowLevelSpeechBoostMax = 2.0F;
constexpr float kCompressionThreshold = 0.10F;
constexpr float kCompressionRatio = 3.2F;
constexpr float kCompressionMakeupGain = 1.15F;
constexpr float kMaximumBoosterGain = 2.0F;
float sanitizeUnitGain(float gain) {
    if (!std::isfinite(gain)) return 0.0F;
    return std::clamp(gain, 0.0F, 1.0F);
}

float sanitizeBalance(float balance) {
    if (!std::isfinite(balance)) return 0.0F;
    return std::clamp(balance, -1.0F, 1.0F);
}

float sanitizeBoosterGain(float gain) {
    if (!std::isfinite(gain)) return 1.0F;
    return std::clamp(gain, 1.0F, kMaximumBoosterGain);
}

float limitSample(float sample) {
    if (!std::isfinite(sample)) return 0.0F;
    return std::clamp(sample, -kLimiterCeiling, kLimiterCeiling);
}

class Biquad {
public:
    void configureHighPass(float sampleRate, float frequency, float q) {
        const float omega = 2.0F * kPi * frequency / sampleRate;
        const float cosine = std::cos(omega);
        const float alpha = std::sin(omega) / (2.0F * q);
        setCoefficients(
            (1.0F + cosine) * 0.5F,
            -(1.0F + cosine),
            (1.0F + cosine) * 0.5F,
            1.0F + alpha,
            -2.0F * cosine,
            1.0F - alpha
        );
    }

    void configurePeak(
        float sampleRate,
        float frequency,
        float q,
        float gainDb
    ) {
        const float amplitude = std::pow(10.0F, gainDb / 40.0F);
        const float omega = 2.0F * kPi * frequency / sampleRate;
        const float cosine = std::cos(omega);
        const float alpha = std::sin(omega) / (2.0F * q);
        setCoefficients(
            1.0F + alpha * amplitude,
            -2.0F * cosine,
            1.0F - alpha * amplitude,
            1.0F + alpha / amplitude,
            -2.0F * cosine,
            1.0F - alpha / amplitude
        );
    }

    float process(float input) {
        const float output = mB0 * input + mState1;
        mState1 = mB1 * input - mA1 * output + mState2;
        mState2 = mB2 * input - mA2 * output;
        if (std::isfinite(output) && std::isfinite(mState1) && std::isfinite(mState2)) {
            return output;
        }
        reset();
        return 0.0F;
    }

    void reset() {
        mState1 = 0.0F;
        mState2 = 0.0F;
    }

private:
    void setCoefficients(
        float b0,
        float b1,
        float b2,
        float a0,
        float a1,
        float a2
    ) {
        if (!std::isfinite(a0) || std::abs(a0) < 0.000001F) return;
        mB0 = b0 / a0;
        mB1 = b1 / a0;
        mB2 = b2 / a0;
        mA1 = a1 / a0;
        mA2 = a2 / a0;
        reset();
    }

    float mB0 = 1.0F;
    float mB1 = 0.0F;
    float mB2 = 0.0F;
    float mA1 = 0.0F;
    float mA2 = 0.0F;
    float mState1 = 0.0F;
    float mState2 = 0.0F;
};

class HearingDspProcessor {
public:
    void configure(int32_t sampleRate) {
        mSampleRate = std::max(sampleRate, 8000);
        mHighPass.configureHighPass(mSampleRate, kSpeechHighPassHz, 0.707F);
        mPresence.configurePeak(
            mSampleRate,
            kSpeechPresenceHz,
            0.9F,
            kSpeechPresenceDb
        );
        mPreGainAttack = timeCoefficient(0.015F);
        mPreGainRelease = timeCoefficient(0.35F);
        mNoiseGateAttack = timeCoefficient(0.005F);
        mNoiseGateRelease = timeCoefficient(0.080F);
        mCompressorAttack = timeCoefficient(0.008F);
        mCompressorRelease = timeCoefficient(0.22F);
        reset();
    }

    void setTuning(
        float noiseSuppressionLevel,
        float distantVoiceBoost,
        float noiseGateThreshold,
        float speechClarityBoost
    ) {
        mNoiseSuppressionLevel = std::clamp(noiseSuppressionLevel, 0.0F, 1.0F);
        mDistantVoiceBoost = std::clamp(distantVoiceBoost, 1.0F, 3.0F);
        mNoiseGateThreshold = std::clamp(noiseGateThreshold, 0.0F, 0.05F);
        mSpeechClarityBoost = std::clamp(speechClarityBoost, 1.0F, 8.0F);
    }

    float conditionInput(float input, bool speechEnhancementEnabled) {
        const float safeInput = std::isfinite(input) ? input : 0.0F;
        if (speechEnhancementEnabled != mSpeechEnhancementWasEnabled) {
            mHighPass.reset();
            mPresence.reset();
            mInputRmsEnvelope = 0.0F;
            mSpeechEnhancementWasEnabled = speechEnhancementEnabled;
        }
        if (!speechEnhancementEnabled) return safeInput;

        const float highPassed = mHighPass.process(safeInput);
        mInputRmsEnvelope = followEnvelope(
            mInputRmsEnvelope,
            std::abs(highPassed),
            mPreGainAttack,
            mPreGainRelease
        );

        // Adaptive pre-gain for distant / quiet speech
        float preGain = 1.0F;
        if (mInputRmsEnvelope < 0.15F && mDistantVoiceBoost > 1.0F) {
            const float quietRatio = 1.0F - (mInputRmsEnvelope / 0.15F);
            preGain = 1.0F + (mDistantVoiceBoost - 1.0F) * quietRatio;
        }
        return std::clamp(highPassed * preGain, -1.0F, 1.0F);
    }

    float processAfterEnhancement(
        float input,
        bool speechEqualizerEnabled,
        float boosterGain
    ) {
        const float safeInput = std::isfinite(input) ? input : 0.0F;

        // 1. Noise gate & background noise floor suppression
        mNoiseGateEnvelope = followEnvelope(
            mNoiseGateEnvelope,
            std::abs(safeInput),
            mNoiseGateAttack,
            mNoiseGateRelease
        );
        float gateGain = 1.0F;
        if (speechEqualizerEnabled && mNoiseGateThreshold > 0.0001F) {
            if (mNoiseGateEnvelope < mNoiseGateThreshold) {
                const float ratio = mNoiseGateEnvelope / mNoiseGateThreshold;
                const float minGain = std::clamp(1.0F - mNoiseSuppressionLevel, 0.0F, 1.0F);
                gateGain = minGain + (1.0F - minGain) * (ratio * ratio);
            }
        }
        const float gatedInput = safeInput * gateGain;

        const float equalized = speechEqualizerEnabled
            ? mPresence.process(gatedInput)
            : gatedInput;

        // 2. Vocal boost and gentle low-level dynamic makeup
        float speechGain = mSpeechClarityBoost;
        if (speechEqualizerEnabled && mCompressorEnvelope < kCompressionThreshold) {
            const float quietRatio = 1.0F - (mCompressorEnvelope / kCompressionThreshold);
            speechGain += (kLowLevelSpeechBoostMax * quietRatio);
        }

        const float gainControlled = equalized * speechGain;

        mCompressorEnvelope = followEnvelope(
            mCompressorEnvelope,
            std::abs(gainControlled),
            mCompressorAttack,
            mCompressorRelease
        );
        float compressorGain = 1.0F;
        if (mCompressorEnvelope > kCompressionThreshold) {
            const float exponent = (1.0F / kCompressionRatio) - 1.0F;
            compressorGain = std::pow(
                mCompressorEnvelope / kCompressionThreshold,
                exponent
            );
        }
        const float output = gainControlled * compressorGain *
            kCompressionMakeupGain * sanitizeBoosterGain(boosterGain);
        return std::isfinite(output) ? output : 0.0F;
    }

    void reset() {
        mHighPass.reset();
        mPresence.reset();
        mInputRmsEnvelope = 0.0F;
        mNoiseGateEnvelope = 0.0F;
        mCompressorEnvelope = 0.0F;
        mSpeechEnhancementWasEnabled = false;
    }

private:
    float timeCoefficient(float seconds) const {
        return std::exp(-1.0F / (seconds * static_cast<float>(mSampleRate)));
    }

    static float followEnvelope(
        float current,
        float target,
        float attack,
        float release
    ) {
        const float coefficient = target > current ? attack : release;
        return coefficient * current + (1.0F - coefficient) * target;
    }

    Biquad mHighPass;
    Biquad mPresence;
    int32_t mSampleRate = 48000;
    float mPreGainAttack = 0.0F;
    float mPreGainRelease = 0.0F;
    float mNoiseGateAttack = 0.0F;
    float mNoiseGateRelease = 0.0F;
    float mInputRmsEnvelope = 0.0F;
    float mNoiseGateEnvelope = 0.0F;
    float mCompressorAttack = 0.0F;
    float mCompressorRelease = 0.0F;
    float mCompressorEnvelope = 0.0F;
    float mNoiseSuppressionLevel = 0.85F;
    float mDistantVoiceBoost = 1.5F;
    float mNoiseGateThreshold = 0.008F;
    float mSpeechClarityBoost = 4.5F;
    bool mSpeechEnhancementWasEnabled = false;
};


}
