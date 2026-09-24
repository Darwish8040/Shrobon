#include "DspMailbox.h"
#include "HearingDsp.h"
#include "SpeechClaritySwitch.h"
#include <atomic>
#include <cassert>
#include <iostream>
#include <limits>
#include <thread>

int main() {
  using namespace shrobon;
  HearingDspProcessor dsp;
  dsp.configure(48000);
  dsp.setTuning(3, 2);
  for (int i = 0; i < 48000 * 5; ++i) {
    const float input = 0.002F * std::sin(i * 0.15F);
    const auto output = dsp.processAfterEnhancement(input, true, 2, 0.8F);
    assert(std::isfinite(output));
    assert(std::abs(limitSample(output)) <= 0.85F);
    assert(dsp.voiceGain() >= 1 && dsp.voiceGain() <= 3.001F);
  }
  const float speechGain = dsp.voiceGain();
  assert(speechGain > 2.8F);
  for (int i = 0; i < 48000 * 3; ++i) {
    dsp.processAfterEnhancement(0.001F, true, 1, 0);
    assert(dsp.voiceGain() <= speechGain);
  }
  assert(dsp.voiceGain() < 1.4F);
  dsp.processAfterEnhancement(100, true, 2, 1);
  assert(limitSample(100) == 0.85F && limitSample(-100) == -0.85F);
  const float nan = std::numeric_limits<float>::quiet_NaN();
  assert(limitSample(nan) == 0);
  assert(std::isfinite(dsp.conditionInput(nan)));
  assert(std::isfinite(dsp.processAfterEnhancement(nan, true, nan, nan)));
  dsp.reset();
  assert(dsp.voiceGain() == 1);
  // Switching does not reset the high-pass or replay any input.
  float previous = dsp.processAfterEnhancement(0.002F, true, 1, 1);
  for (int i = 1; i < 48000; ++i) {
    const float out = dsp.processAfterEnhancement(0.002F, i < 24000, 1, 1);
    assert(std::abs(out - previous) < 0.005F);
    previous = out;
  }
  dsp.reset();
  for (int i = 0; i < 48000; ++i)
    assert(dsp.processAfterEnhancement(0, true, 1, 0) == 0);
  // A quiet onset remains nonzero without an amplitude gate.
  assert(dsp.processAfterEnhancement(1e-7F, true, 1, 0) > 0);

  // Output makeup remains available with clarity off; zero volume and the
  // final per-ear limit remain authoritative.
  dsp.reset();
  float boosted = 0;
  for (int i = 0; i < 48000; ++i)
    boosted = dsp.processAfterEnhancement(0.03F, false, 1, 0);
  assert(std::abs(boosted - 0.06F) < 1e-5F);
  assert(limitSample(boosted * sanitizeUnitGain(0)) == 0);
  assert(sanitizeBoosterGain(100) == 3.0F);
  for (float booster : {1.0F, 2.0F, 3.0F}) {
    for (float sample : {-10.0F, -0.8F, 0.0F, 0.8F, 10.0F}) {
      const float out = dsp.processAfterEnhancement(sample, true, booster, 1);
      for (float ear : {0.0F, 0.25F, 1.0F}) {
        assert(std::abs(limitSample(out * ear)) <= kLimiterCeiling);
        if (ear == 0)
          assert(limitSample(out * ear) == 0);
      }
    }
  }

  // The off state passes every microphone sample unchanged without invoking the model.
  SpeechClaritySwitch clarity;
  clarity.reset(false, 48000);
  int inferences = 0, resets = 0;
  auto enhance = [&](float x) { ++inferences; return x * 0.1F; };
  auto resetState = [&] { ++resets; };
  for (int i = 0; i < 4800; ++i) {
    const float sample = 0.1F * std::sin(i * 0.31F);
    assert(clarity.process(sample, false, enhance, resetState) == sample);
    assert(clarity.gain() == 1.0F);
  }
  assert(inferences == 0 && resets == 0);
  for (int transition = 0; transition < 6; ++transition) {
    const bool enabled = transition % 2 == 0;
    float previousOutput = enabled ? 0.1F : 0.01F;
    for (int i = 0; i < 4800; ++i) {
      const float sample = clarity.process(0.1F, enabled, enhance, resetState);
      const float output = sample * clarity.gain();
      assert(std::abs(output - previousOutput) < 0.001F);
      previousOutput = output;
    }
    assert(clarity.enabled() == enabled && clarity.gain() == 1.0F);
    assert(resets == transition + 1);
  }
  const int callsAfterDisable = inferences;
  for (int i = 0; i < 4800; ++i)
    assert(clarity.process(0.1F, false, enhance, resetState) == 0.1F);
  assert(callsAfterDisable == inferences);
  assert(clarity.process(nan, false, enhance, resetState) == 0.0F);

  // The two EQ bands have the requested gain at their selected centers.
  for (float center : {200.0F, 350.0F, 500.0F, 2000.0F, 2400.0F, 4000.0F}) {
    for (float db : {-6.0F, 0.0F, 3.5F, 6.0F}) {
      Biquad filter;
      filter.configurePeak(48000, center, 0.9F, db);
      double inputEnergy = 0, outputEnergy = 0;
      for (int i = 0; i < 48000; ++i) {
        const float x = 0.01F * std::sin(2 * kPi * center * i / 48000);
        const float y = filter.process(x);
        if (i > 24000) { inputEnergy += x*x; outputEnergy += y*y; }
      }
      assert(std::abs(10 * std::log10(outputEnergy / inputEnergy) - db) < 0.025);
    }
  }
  // The actual post-model path applies both user bands before the limiter.
  for (bool presence : {true, false}) {
    HearingDspProcessor flat, tuned;
    flat.configure(48000); tuned.configure(48000);
    flat.setSpeechTuning(0, 3000, 0, 350, 0);
    tuned.setSpeechTuning(presence ? 6 : 0, 3000, presence ? 0 : 6, 350, 0);
    double flatEnergy = 0, tunedEnergy = 0;
    for (int i = 0; i < 48000; ++i) {
      const float x = 0.001F * std::sin(2 * kPi * (presence ? 3000 : 350) * i / 48000);
      const float a = flat.processAfterEnhancement(x, true, 1, 0);
      const float b = tuned.processAfterEnhancement(x, true, 1, 0);
      if (i > 24000) { flatEnergy += a*a; tunedEnergy += b*b; }
    }
    assert(std::abs(10 * std::log10(tunedEnergy / flatEnergy) - (presence ? 6 : -6)) < 0.03);
  }
  // EQ adjustments cannot color the settled clarity-off path.
  HearingDspProcessor bypassA, bypassB;
  bypassA.configure(48000); bypassB.configure(48000);
  bypassB.setSpeechTuning(6, 4000, 6, 200, 0);
  for (int i = 0; i < 48000; ++i) {
    const float x = 0.01F * std::sin(i * 0.07F);
    assert(bypassA.processAfterEnhancement(x, false, 1, 0) ==
           bypassB.processAfterEnhancement(x, false, 1, 0));
  }
  // Output trim changes continuously and settles to the requested dB ratio.
  HearingDspProcessor trim;
  trim.configure(48000);
  float prior = trim.processAfterEnhancement(0.005F, false, 1, 0);
  trim.setSpeechTuning(3.5F, 2400, 0, 350, 6);
  for (int i = 0; i < 48000; ++i) {
    float out = trim.processAfterEnhancement(0.005F, false, 1, 0);
    assert(std::abs(out - prior) < 0.00001F);
    prior = out;
  }
  assert(std::abs(prior / 0.01F - std::pow(10.0F, 6.0F/20)) < 0.001F);
  trim.setSpeechTuning(3.5F, 2400, 0, 350, -12);
  for (int i = 0; i < 48000; ++i) {
    float out = trim.processAfterEnhancement(0.005F, false, 1, 0);
    assert(std::abs(out - prior) < 0.00001F);
    prior = out;
  }
  assert(std::abs(prior / 0.01F - std::pow(10.0F, -12.0F/20)) < 0.001F);
  // Rapid band retargeting must keep filter history and stay stable.
  for (int rate : {8000, 16000, 44100, 48000, 96000}) {
    HearingDspProcessor live;
    live.configure(rate);
    float last = 0;
    for (int i = 0; i < rate * 2; ++i) {
      if (i % 257 == 0) {
        const bool high = (i / 257) % 2;
        live.setSpeechTuning(high ? 6 : 0, high ? 4000 : 2000,
                             high ? 0 : 6, high ? 500 : 200, high ? 6 : -12);
      }
      const float x = 0.002F * std::sin(2 * kPi * 300 * i / rate);
      const float out = live.processAfterEnhancement(x, true, 1, 0);
      assert(std::isfinite(out) && std::abs(out - last) < 0.003F);
      last = out;
    }
    live.setSpeechTuning(6, 4000, 6, 500, 6);
    for (int i = 0; i < rate; ++i) {
      float out = live.processAfterEnhancement(i % 2 ? 10 : -10, true, 3, 1);
      assert(std::isfinite(out) && std::abs(limitSample(out)) <= kLimiterCeiling);
    }
    live.setSpeechTuning(nan, nan, nan, nan, nan);
    for (int i = 0; i < rate; ++i) {
      float out = live.processAfterEnhancement(i % 2 ? 10 : -10, true, 3, 1);
      assert(std::isfinite(out));
      assert(std::abs(limitSample(out)) <= kLimiterCeiling);
      assert(limitSample(out * 0) == 0);
    }
  }

  DspMailbox mailbox;
  std::atomic<bool> finished{false};
  std::thread writer([&] {
    for (int i = 1; i < 100000; ++i) {
      const float n = static_cast<float>(i);
      mailbox.publish({n, n, n, n, n, n, n, n, n, n, n, n, n, n});
    }
    finished = true;
  });
  DspSettings settings;
  while (!finished) {
    if (mailbox.consume(settings)) {
      assert(settings.hearingGain == settings.voiceTarget);
      assert(settings.hearingGain == settings.presenceGainDb);
      assert(settings.hearingGain == settings.presenceFrequencyHz);
      assert(settings.hearingGain == settings.lowMidCutDb);
      assert(settings.hearingGain == settings.lowMidFrequencyHz);
      assert(settings.hearingGain == settings.outputGainDb);
      assert(settings.left == settings.suppression);
      assert(settings.enabled == settings.maximumVoiceGain);
    }
  }
  writer.join();
  std::cout << "DSP safety, quiet onset, gain/pause/switch/reset and "
               "concurrent handoff passed\n";
}
