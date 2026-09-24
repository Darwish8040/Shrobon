#include "GtcrnProcessor.h"
#include "HearingDsp.h"
#include <cassert>
#include <chrono>
#include <fstream>
#include <iostream>
#include <limits>
#include <vector>

int main(int argc, char **argv) {
  assert(argc == 2);
  std::ifstream in(argv[1], std::ios::binary);
  std::vector<uint8_t> model((std::istreambuf_iterator<char>(in)), {});
  shrobon::GtcrnProcessor engine;
  assert(engine.configure(model.data(), model.size()));
  std::array<float, 768> input{}, output{};
  ShrobonDfMetadata meta{};
  for (int i = 0; i < 40; ++i) {
    assert(engine.process(input.data(), output.data(), meta));
    for (float x : output)
      assert(std::isfinite(x) && std::abs(x) < 1e-9F);
    assert(meta.abi_version == 1 && meta.delay_samples == 828);
    assert(std::abs(meta.attenuation_limit_db - 34.2F) < 0.001F);
  }
  shrobon::HearingDspProcessor dsp;
  dsp.configure(48000);
  dsp.setTuning(4, 2);
  float energy = 0;
  for (int frame = 0; frame < 80; ++frame) {
    for (int i = 0; i < 768; ++i)
      input[i] = 0.0001F * std::sin((frame * 768 + i) * 0.07F);
    assert(engine.process(input.data(), output.data(), meta));
    // Speech evidence must never lower suppression and expose residual noise.
    assert(std::abs(meta.attenuation_limit_db - 34.2F) < 0.001F);
    for (float x : output) {
      const float y = shrobon::limitSample(
          dsp.processAfterEnhancement(x, frame % 2 == 0, 2, meta.activity));
      assert(std::isfinite(y) && std::abs(y) <= 0.85F);
      energy += y * y;
    }
  }
  assert(energy > 1e-12F);
  engine.resetStreamingState();
  input.fill(0);
  for (int i = 0; i < 20; ++i) {
    assert(engine.process(input.data(), output.data(), meta));
    for (float x : output) assert(x == 0);
  }
  engine.setSuppression(0);
  for (int i = 0; i < 100; ++i)
    assert(engine.process(input.data(), output.data(), meta));
  assert(std::abs(meta.attenuation_limit_db - 24) < 0.001F);
  engine.setSuppression(1);
  for (int i = 0; i < 100; ++i)
    assert(engine.process(input.data(), output.data(), meta));
  assert(std::abs(meta.attenuation_limit_db - 36) < 0.001F);
  input[0] = std::numeric_limits<float>::quiet_NaN();
  assert(!engine.process(input.data(), output.data(), meta));
  for (float x : output)
    assert(x == 0);
  input.fill(0);
  engine.resetStreamingState();
  assert(!engine.process(input.data(), output.data(), meta));
  assert(engine.configure(model.data(), model.size()));
  for (int i = 0; i < 20; ++i) {
    assert(engine.process(input.data(), output.data(), meta));
    for (float x : output)
      assert(x == 0);
  }
  // Timing instrumentation overhead is desktop-only; no audio or payload
  // logging.
  volatile int64_t count = 0;
  const auto start = std::chrono::steady_clock::now();
  for (int i = 0; i < 100000; ++i) {
    const auto a = std::chrono::steady_clock::now();
    const auto b = std::chrono::steady_clock::now();
    count += (b - a).count();
  }
  const auto ns = std::chrono::duration_cast<std::chrono::nanoseconds>(
                      std::chrono::steady_clock::now() - start)
                      .count();
  std::cout << "GTCRN initialization, silence, quiet input, limiter, switching "
               "and failure/reset passed; two-clock instrumentation ns/call="
            << ns / 100000.0 << "\n";
  return count < 0 ? 1 : 0;
}
