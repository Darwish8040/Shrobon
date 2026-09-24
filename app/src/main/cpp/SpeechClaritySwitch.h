#pragma once
#include <algorithm>
#include <cmath>

namespace shrobon {
// Fade through silence so delayed model output never overlaps live microphone audio.
class SpeechClaritySwitch {
public:
  void reset(bool enabled, int sampleRate) {
    mEnabled = enabled;
    mGain = 1.0F;
    mFadeOutStep = 1.0F / std::max(1, sampleRate / 100);
    mFadeInStep = 1.0F / std::max(1, sampleRate / 20);
  }

  template <typename Enhance, typename Reset>
  float process(float input, bool requested, Enhance enhance, Reset resetState) {
    if (requested != mEnabled) {
      mGain = std::max(0.0F, mGain - mFadeOutStep);
      if (mGain == 0.0F) {
        mEnabled = requested;
        resetState();
      }
    } else {
      mGain = std::min(1.0F, mGain + mFadeInStep);
    }
    const float safe = std::isfinite(input) ? std::clamp(input, -1.0F, 1.0F) : 0.0F;
    return mEnabled ? enhance(safe) : safe;
  }

  bool enabled() const { return mEnabled; }
  float gain() const { return mGain; }

private:
  bool mEnabled = true;
  float mGain = 1.0F, mFadeOutStep = 1.0F, mFadeInStep = 1.0F;
};
} // namespace shrobon
