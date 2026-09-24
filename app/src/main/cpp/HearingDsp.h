#pragma once
#include <algorithm>
#include <cmath>
#include <cstdint>
namespace shrobon {
constexpr float kLimiterCeiling = 0.85F;
constexpr float kPi = 3.14159265358979323846F;
constexpr float kMaximumBoosterGain = 3.0F;
constexpr float kOutputMakeupGain = 2.0F;
inline float sanitizeUnitGain(float gain) {
  if (!std::isfinite(gain))
    return 0.0F;
  return std::clamp(gain, 0.0F, 1.0F);
}

inline float sanitizeBalance(float balance) {
  if (!std::isfinite(balance))
    return 0.0F;
  return std::clamp(balance, -1.0F, 1.0F);
}

inline float sanitizeBoosterGain(float gain) {
  if (!std::isfinite(gain))
    return 1.0F;
  return std::clamp(gain, 1.0F, kMaximumBoosterGain);
}

inline float limitSample(float sample) {
  if (!std::isfinite(sample))
    return 0.0F;
  return std::clamp(sample, -kLimiterCeiling, kLimiterCeiling);
}

class Biquad {
public:
  void configureHighPass(float sampleRate, float frequency, float q) {
    const float omega = 2.0F * kPi * frequency / sampleRate;
    const float cosine = std::cos(omega);
    const float alpha = std::sin(omega) / (2.0F * q);
    setCoefficients((1.0F + cosine) * 0.5F, -(1.0F + cosine),
                    (1.0F + cosine) * 0.5F, 1.0F + alpha, -2.0F * cosine,
                    1.0F - alpha);
  }

  void configurePeak(float sampleRate, float frequency, float q, float gainDb,
                     int rampSamples = 0) {
    frequency = std::min(frequency, sampleRate * 0.45F);
    const float amplitude = std::pow(10.0F, gainDb / 40.0F);
    const float omega = 2.0F * kPi * frequency / sampleRate;
    const float cosine = std::cos(omega);
    const float alpha = std::sin(omega) / (2.0F * q);
    setCoefficients(1.0F + alpha * amplitude, -2.0F * cosine,
                    1.0F - alpha * amplitude, 1.0F + alpha / amplitude,
                    -2.0F * cosine, 1.0F - alpha / amplitude, rampSamples);
  }

  float process(float input) {
    if (mRampRemaining > 0) {
      const float fraction = 1.0F / mRampRemaining--;
      mB0 += (mTargetB0 - mB0) * fraction;
      mB1 += (mTargetB1 - mB1) * fraction;
      mB2 += (mTargetB2 - mB2) * fraction;
      mA1 += (mTargetA1 - mA1) * fraction;
      mA2 += (mTargetA2 - mA2) * fraction;
    }
    const float output = mB0 * input + mState1;
    mState1 = mB1 * input - mA1 * output + mState2;
    mState2 = mB2 * input - mA2 * output;
    if (std::isfinite(output) && std::isfinite(mState1) &&
        std::isfinite(mState2)) {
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
  void setCoefficients(float b0, float b1, float b2, float a0, float a1,
                       float a2, int rampSamples = 0) {
    if (!std::isfinite(a0) || std::abs(a0) < 0.000001F)
      return;
    mTargetB0 = b0 / a0;
    mTargetB1 = b1 / a0;
    mTargetB2 = b2 / a0;
    mTargetA1 = a1 / a0;
    mTargetA2 = a2 / a0;
    mRampRemaining = rampSamples;
    if (rampSamples == 0) {
      mB0 = mTargetB0; mB1 = mTargetB1; mB2 = mTargetB2;
      mA1 = mTargetA1; mA2 = mTargetA2;
      reset();
    }
  }

  float mB0 = 1.0F;
  float mB1 = 0.0F;
  float mB2 = 0.0F;
  float mA1 = 0.0F;
  float mA2 = 0.0F;
  int mRampRemaining = 0;
  float mTargetB0 = 1, mTargetB1 = 0, mTargetB2 = 0;
  float mTargetA1 = 0, mTargetA2 = 0;
  float mState1 = 0.0F;
  float mState2 = 0.0F;
};

class HearingDspProcessor {
public:
  void configure(int32_t sampleRate) {
    mSampleRate = std::max(sampleRate, 8000);
    mHighPass.configureHighPass(mSampleRate, 100.0F, 0.707F);
    mPresence.configurePeak(mSampleRate, mPresenceHz, 0.9F, mPresenceDb);
    mLowMid.configurePeak(mSampleRate, mLowMidHz, 0.9F, -mLowMidDb);
    mLevelAttack = coefficient(0.008F);
    mLevelRelease = coefficient(0.22F);
    mGainRise = coefficient(0.8F);
    mGainFall = coefficient(0.02F);
    mGainRelax = coefficient(1.5F);
    mSwitchSmoothing = coefficient(0.05F);
    reset();
  }

  void setTuning(float maximumVoiceGain, float voiceTarget) {
    mMaximumVoiceGain = bounded(maximumVoiceGain, 1.0F, 4.0F, 3.0F);
    mVoiceTarget = 0.03F * bounded(voiceTarget, 1.0F, 2.0F, 1.5F);
  }

  void setSpeechTuning(float presenceDb, float presenceHz, float lowMidDb,
                       float lowMidHz, float outputDb) {
    presenceDb = bounded(presenceDb, 0, 6, 3.5F);
    presenceHz = bounded(presenceHz, 2000, 4000, 2400);
    lowMidDb = bounded(lowMidDb, 0, 6, 0);
    lowMidHz = bounded(lowMidHz, 200, 500, 350);
    outputDb = bounded(outputDb, -12, 6, 0);
    const int rampSamples = std::max(1, mSampleRate / 20);
    if (presenceDb != mPresenceDb || presenceHz != mPresenceHz) {
      mPresenceDb = presenceDb; mPresenceHz = presenceHz;
      mPresence.configurePeak(mSampleRate, presenceHz, 0.9F, presenceDb, rampSamples);
    }
    if (lowMidDb != mLowMidDb || lowMidHz != mLowMidHz) {
      mLowMidDb = lowMidDb; mLowMidHz = lowMidHz;
      mLowMid.configurePeak(mSampleRate, lowMidHz, 0.9F, -lowMidDb, rampSamples);
    }
    if (outputDb != mOutputDb) {
      mOutputDb = outputDb;
      mOutputTarget = std::pow(10.0F, outputDb / 20.0F);
    }
  }

  float conditionInput(float input) {
    const float safe =
        std::isfinite(input) ? std::clamp(input, -1.0F, 1.0F) : 0.0F;
    return std::clamp(mHighPass.process(safe), -1.0F, 1.0F);
  }

  float processAfterEnhancement(float input, bool enabled, float boosterGain,
                                float activity, float outputGain = 1.0F) {
    const float safe = std::isfinite(input) ? input : 0.0F;
    const float presence = mLowMid.process(mPresence.process(safe));
    mOutputTrim = smooth(mOutputTrim, mOutputTarget, mSwitchSmoothing);
    mOptionalMix =
        smooth(mOptionalMix, enabled ? 1.0F : 0.0F, mSwitchSmoothing);
    const float equalized = safe + mOptionalMix * (presence - safe);
    mEnvelope =
        follow(mEnvelope, std::abs(equalized), mLevelAttack, mLevelRelease);
    const float downstream = kOutputMakeupGain * mOutputTrim *
                             sanitizeBoosterGain(boosterGain) *
                             sanitizeUnitGain(outputGain);
    const float headroomGain =
        0.55F / std::max(0.0001F, std::abs(equalized) * downstream);
    const float levelGain = mVoiceTarget / std::max(mEnvelope, 0.0001F);
    float target = mVoiceGain;
    const float evidence = bounded(activity, 0.0F, 1.0F, 0.0F);
    if (enabled && evidence > 0.2F) {
      target = std::clamp(levelGain, 1.0F, mMaximumVoiceGain);
    } else if (!enabled || evidence < 0.2F) {
      target = 1.0F;
    }
    target =
        std::min({target, mMaximumVoiceGain, std::max(1.0F, headroomGain)});
    const float rate =
        target > mVoiceGain
            ? mGainRise
            : (evidence < 0.2F && headroomGain >= mVoiceGain ? mGainRelax
                                                             : mGainFall);
    mVoiceGain = smooth(mVoiceGain, target, rate);
    const float controlled =
        equalized * (1.0F + mOptionalMix * (mVoiceGain - 1.0F));
    mCompressorEnvelope = follow(mCompressorEnvelope, std::abs(controlled),
                                 mLevelAttack, mLevelRelease);
    const float compressorGain =
        mCompressorEnvelope > 0.10F
            ? std::pow(mCompressorEnvelope / 0.10F, (1.0F / 3.2F) - 1.0F)
            : 1.0F;
    const float output = controlled * compressorGain *
                         sanitizeBoosterGain(boosterGain) * kOutputMakeupGain * mOutputTrim;
    return std::isfinite(output) ? output : 0.0F;
  }

  float voiceGain() const { return mVoiceGain; }
  void reset() {
    mHighPass.reset();
    mPresence.reset();
    mLowMid.reset();
    mOutputTrim = mOutputTarget;
    mEnvelope = mCompressorEnvelope = mOptionalMix = 0.0F;
    mVoiceGain = 1.0F;
  }

private:
  static float bounded(float x, float low, float high, float fallback) {
    return std::isfinite(x) ? std::clamp(x, low, high) : fallback;
  }
  float coefficient(float seconds) const {
    return std::exp(-1.0F / (seconds * mSampleRate));
  }
  static float smooth(float value, float target, float rate) {
    return rate * value + (1.0F - rate) * target;
  }
  static float follow(float value, float target, float attack, float release) {
    return smooth(value, target, target > value ? attack : release);
  }
  Biquad mHighPass, mPresence, mLowMid;
  float mPresenceDb = 3.5F, mPresenceHz = 2400, mLowMidDb = 0, mLowMidHz = 350;
  float mOutputDb = 0, mOutputTarget = 1, mOutputTrim = 1;
  int32_t mSampleRate = 48000;
  float mLevelAttack = 0, mLevelRelease = 0, mGainRise = 0, mGainFall = 0;
  float mGainRelax = 0, mSwitchSmoothing = 0;
  float mEnvelope = 0, mCompressorEnvelope = 0, mOptionalMix = 0;
  float mVoiceGain = 1, mMaximumVoiceGain = 3.0F, mVoiceTarget = 0.045F;
};
} // namespace shrobon
