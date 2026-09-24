#pragma once
#include <array>
#include <atomic>
#include <cstdint>

namespace shrobon {
struct DspSettings {
  float hearingGain = 0, enabled = 1, booster = 1, left = 1, right = 1,
        balance = 0;
  float suppression = 0.85F, maximumVoiceGain = 3.0F, voiceTarget = 1.5F;
  float presenceGainDb = 3.5F, presenceFrequencyHz = 2400, lowMidCutDb = 0,
        lowMidFrequencyHz = 350, outputGainDb = 0;
};

// One serialized control producer; one audio consumer. Every payload access is
// atomic. A contended snapshot keeps the previous block's settings, with no
// retry or wait.
class DspMailbox {
public:
  void publish(const DspSettings &s) {
    mSequence.fetch_add(1);
    const std::array<float, 14> values{
        s.hearingGain, s.enabled,     s.booster,          s.left,       s.right,
        s.balance,     s.suppression, s.maximumVoiceGain, s.voiceTarget,
        s.presenceGainDb, s.presenceFrequencyHz, s.lowMidCutDb, s.lowMidFrequencyHz, s.outputGainDb};
    for (size_t i = 0; i < values.size(); ++i)
      mValues[i].store(values[i]);
    mSequence.fetch_add(1);
  }
  bool consume(DspSettings &s) const {
    const uint32_t before = mSequence.load();
    if (before == 0 || (before & 1U))
      return false;
    std::array<float, 14> v{};
    for (size_t i = 0; i < v.size(); ++i)
      v[i] = mValues[i].load();
    if (mSequence.load() != before)
      return false;
    s = {v[0], v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12], v[13]};
    return true;
  }

private:
  static_assert(std::atomic<float>::is_always_lock_free);
  static_assert(std::atomic<uint32_t>::is_always_lock_free);
  std::atomic<uint32_t> mSequence{0};
  std::array<std::atomic<float>, 14> mValues{};
};
} // namespace shrobon
