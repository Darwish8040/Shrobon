# Offline evaluation protocol


The tuning speakers are LibriSpeech 5703 and OpenSLR Bengali speaker 47e8d.

Held-out speakers are LibriSpeech 198 and Bengali speaker 93080. The competing

speaker is LibriSpeech 3436, never a target. Fixture hashes and attribution are

in fixtures.json. Do not use the held-out set to tune parameters.


Before opening held-out results, the following engineering screening criteria

were recorded on 2026-09-15, after baseline/tuning comparisons:


- Normal speech: per-speaker STOI decrease no more than 0.02 and ESTOI decrease

  no more than 0.03 relative to the original pipeline.

- Quiet speech: mean STOI improvement at least 0.02 across quiet and very-quiet

  cases; no quiet per-case STOI regression greater than 0.03.

- Reverberant speech: STOI and ESTOI decreases no more than 0.03.

- Finite output and absolute sample peak no greater than 0.85 in every run.

- Inspect gain-normalized edge projection and noise-only energy as supporting

  evidence. They are not intelligibility scores. The model may retain more

  ambience; listening review remains required for that tradeoff.


These are limited engineering screens derived from the observed tuning baseline,

not universal thresholds or proof of hearing benefit. If they fail, disclose the

failure and do not claim validated quality. User listening, realistic traffic,

Bluetooth latency, real device scheduling, battery, and thermal behavior remain

separate checks.


The runner pads 0.5 seconds at the end, removes the reported model delay and the

479-sample frame adapter delay, and excludes one-second end padding from STOI.

No alignment search is used to hide variable delays. Model shortcut behavior in

the frozen baseline can itself disrupt alignment after prolonged low-level input;

that is part of the baseline defect, and affects interpretation of metrics.


All processing here uses the real Rust bridge and shared production HearingDsp.h.

BaselineDsp.h is frozen from commit 529f644e46fa5d41ef8e6ddd7a3309ec39d53624;

its only gate-neutral difference is a zero threshold. The candidate always runs

inference; the baseline preserves the upstream low-power shortcut.


Synthetic fan noise uses seed 8040, a low-pass random process and a 120 Hz tone.

The distant condition uses a synthetic room impulse response with early

reflections and a decaying tail, not attenuation alone. This is an approximation,

not a measured room. Recorded engine noise comes from ESC-50 1-18527-A-44.wav

(original Freesound item 18527), for noncommercial research under CC-BY-NC 3.0.

ESC-50 attribution: https://github.com/karoldvl/ESC-50/blob/master/LICENSE

No public fixtures or private recordings are included in the application.


Candidate parameters frozen before held-out use: 1.5x fixed input conditioning,

18–20 dB protected attenuation cap and 24–30 dB sustained-noise cap, default

preference 0.85, activity threshold 0.2, 250 ms hold, maximum voice gain 3x

(default; user range 1–4x), 300 ms gain rise, 20 ms reduction, 1.5 s pause relaxation,

and 50 ms optional-enhancement transition. Hold-only confidence freezes gain;

it never raises gain during a pause. The 3.5 dB speech-presence EQ and 3.2:1

compressor remain, with no fixed 4.5x makeup gain.


First held-out screen: the 300 ms gain-rise candidate missed the Bengali

reverberant STOI guard (about -0.032 versus the -0.03 bound). Those four original

speakers are now development/regression material, not an untouched final test.

A subsequent candidate restores the slower 800 ms gain rise to reduce level

modulation; it must be screened on new reserved speakers using the same thresholds.

No threshold is relaxed in response to the failure.


GTCRN selection: the user preferred the official GTCRN streaming ONNX result on

2026-09-15. The replacement is now evaluated through the full Rust/Tract and C++

chain. The four original target speakers are development fixtures. Final reserved

targets are LibriSpeech 6930 and Bengali 69449 (see fixtures.json). The same

engineering thresholds apply before these reserved results are opened. GTCRN

estimates activity from enhanced-to-removed spectral energy; this is an uncertain

proxy, not the DeepFilterNet local-SNR output or a calibrated speech probability.

The hangover is 16 frames (256 ms) at GTCRN's 16 ms hop. Spectral residual limiting

uses the same aligned STFT frame; resampling and overlap-add continue during silence.

The host baseline remains the original DeepFilterNet pipeline for this comparison.

Final implementation adjustment before delivery: GTCRN uses ONNX Runtime 1.20.0
with preallocated tensors. The Tract prototype was rejected for callback timing.
Input conditioning is a 100 Hz high-pass with unity gain, no microphone boost.
Final reserved-set runs are reported even when thresholds fail. No quality pass
is inferred from successful compilation or the user's model preference.
