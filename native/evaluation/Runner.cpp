#include "BaselineDsp.h"
#include "GtcrnProcessor.h"
#include "HearingDsp.h"
#include "SpeechClaritySwitch.h"
#include "deepfilter_bridge.h"
#include <array>
#include <chrono>
#include <fstream>
#include <iostream>
#include <stdexcept>
#include <string>
#include <vector>

int main(int argc, char **argv) {
  if (argc != 5 && argc != 11)
    return 2;
  const std::string mode = argv[1];
  const bool bypass = mode == "bypass";
  const bool candidate = mode == "candidate" || bypass;
  if (!candidate && mode != "baseline" && mode != "gate-neutral")
    return 2;
  std::ifstream model(argv[2], std::ios::binary);
  std::vector<uint8_t> bytes((std::istreambuf_iterator<char>(model)), {});
  auto *state =
      candidate ? nullptr : shrobon_df_create(bytes.data(), bytes.size());
  shrobon::GtcrnProcessor gtcrn;
  if (candidate ? (!bypass && !gtcrn.configure(bytes.data(), bytes.size()))
                : state == nullptr)
    return 3;
  if (!candidate)
    shrobon_df_set_baseline(state);
  const int hop = candidate ? 768 : 480;
  std::ifstream in(argv[3], std::ios::binary);
  std::ofstream out(argv[4], std::ios::binary);
  if (!in || !out)
    return 4;
  shrobon::HearingDspProcessor dsp;
  baseline::HearingDspProcessor old;
  dsp.configure(48000);
  shrobon::SpeechClaritySwitch clarity;
  clarity.reset(!bypass, 48000);
  dsp.setTuning(3.0F, 1.5F);
  if (argc == 11) {
    if (!candidate) return 2;
    gtcrn.setSuppression(std::stof(argv[5]));
    dsp.setSpeechTuning(std::stof(argv[6]), std::stof(argv[7]),
                        std::stof(argv[8]), std::stof(argv[9]), std::stof(argv[10]));
  }
  old.configure(48000);
  old.setTuning(0.85F, 1.5F, mode == "gate-neutral" ? 0 : 0.008F, 4.5F);
  std::array<float, 768> input{}, output{};
  int count = 0, index = hop;
  uint64_t samples = 0, frames = 0, nanos = 0, maximum = 0;
  ShrobonDfMetadata meta{};
  std::ofstream metrics(std::string(argv[4]) + ".metrics.csv");
  metrics << "output_time,activity,snr,cap,enhanced_rms,gain\n";
  float x;
  while (in.read(reinterpret_cast<char *>(&x), sizeof(x))) {
    if (bypass) {
      const float raw = clarity.process(x, false, [](float) -> float {
        throw std::runtime_error("Bypass invoked model");
      }, [] {});
      const float processed = dsp.processAfterEnhancement(raw, false, 1, 0, 0.75F);
      const float fade = std::min(1.0F, static_cast<float>(++samples) / 5760);
      const float y = shrobon::limitSample(processed * 0.75F * fade);
      out.write(reinterpret_cast<const char *>(&y), sizeof(y));
      continue;
    }
    input[count++] =
        candidate ? dsp.conditionInput(x) : old.conditionInput(x, true);
    if (count == hop) {
      const auto start = std::chrono::steady_clock::now();
      const bool ok = candidate
                          ? gtcrn.process(input.data(), output.data(), meta)
                          : shrobon_df_process_frame(state, input.data(),
                                                     output.data(), &meta);
      if (!ok)
        return 5;
      const uint64_t elapsed =
          std::chrono::duration_cast<std::chrono::nanoseconds>(
              std::chrono::steady_clock::now() - start)
              .count();
      nanos += elapsed;
      maximum = std::max(maximum, elapsed);
      ++frames;
      double energy = 0;
      for (int i = 0; i < hop; ++i)
        energy += output[i] * output[i];
      metrics << (samples - static_cast<double>(meta.delay_samples)) / 48000.0
              << "," << meta.activity << "," << meta.local_snr_db << ","
              << meta.attenuation_limit_db << "," << std::sqrt(energy / hop)
              << "," << dsp.voiceGain() << "\n";
      count = 0;
      index = 0;
    }
    const float enhanced = index < hop ? output[index++] : 0;
    const float processed =
        candidate ? dsp.processAfterEnhancement(enhanced, true, 1,
                                                meta.activity, 0.75F)
                  : old.processAfterEnhancement(enhanced, true, 1);
    const float fade = std::min(1.0F, static_cast<float>(++samples) / 5760);
    const float y = shrobon::limitSample(processed * 0.75F * fade);
    out.write(reinterpret_cast<const char *>(&y), sizeof(y));
  }
  shrobon_df_free(state);

  std::cout << "{\"frames\":" << frames
            << ",\"mean_frame_us\":" << (frames ? nanos / (frames * 1000.0) : 0)
            << ",\"max_frame_us\":" << maximum / 1000.0
            << ",\"model_delay_samples\":" << meta.delay_samples
            << ",\"adapter_delay_samples\":" << (bypass ? 0 : hop - 1) << "}\n";
}
