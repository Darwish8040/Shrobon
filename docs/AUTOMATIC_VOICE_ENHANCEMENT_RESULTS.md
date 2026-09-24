# Automatic voice enhancement: implementation and evaluation

Current follow-up: [0.9.5 advanced speech tuning, gain rollback, Bluetooth and waveform changes](AUDIO_FEEDBACK_0_9_5.md).
The user subsequently requested Speech clarity Off to bypass noise cancellation;
this supersedes the earlier always-on denoising requirement below.

Date: 2026-09-15. See [the 0.9.3 follow-up](AUDIO_FEEDBACK_0_9_3.md) for the current gain, suppression, Bluetooth routing, and verification results. The measurements below describe the preceding build. Implementation and debug build are complete. Full speech-quality
acceptance is **not achieved**; device validation also remains outstanding.

## Delivered behavior

The user preferred GTCRN after listening to locally processed versions of their
supplied recording. The app therefore uses the pinned streaming GTCRN model with
ONNX Runtime 1.20.0. This supersedes the original plan to retain DeepFilterNet as
the production model. No weights were trained. DeepFilterNet remains in source
for reproducible host baselines and is excluded from the APK.

- Every hearing frame runs through GTCRN, including when Automatic Speech
  Enhancement is off. The switch smoothly controls optional voice gain and EQ.
- Removed the amplitude gate, stored gate setting, UI, service extra, and JNI
  argument. Hearing volume, per-ear controls, balance, explicit switch state,
  and output profiles are preserved.
- Advanced preferences bound suppression, maximum voice gain (1–4x, default 3x),
  and the voice-level target (0.03–0.06, default 0.045). Migration maps old gain
  preferences into those ranges. Reset restores automatic defaults.
- Gain rises over 800 ms with activity evidence, reduces over 20 ms for loud
  input/headroom limits, holds on activity hangover, and relaxes over 1.5 seconds
  in noise. EQ transitions take 50 ms. The 3.5 dB presence EQ and 3.2:1 compressor
  remain; fixed 4.5x makeup was removed.
- Input conditioning is a 100 Hz high-pass at unity gain. The model runs at
  16 kHz with 256-sample hops. Fixed 63-tap filters convert the 48 kHz stream in
  both directions. There is no sentence buffer or additional speech hold buffer.
- A bounded atomic mailbox applies coherent configuration at block boundaries.
  The audio consumer never waits or retries. The control thread never mutates
  live envelopes, filters, model caches, or adaptive state.
- The final ±0.85 limiter, headphone enforcement, route checks, feedback
  protection, and fade-in remain. Failure latches silence. Restart reconstructs
  the model and streaming state. Missing input advances the model with zeros
  while muting the missing output portion, avoiding stale replay.
- Numeric counters cover missing input, input/output xruns, model failures,
  feedback mutes, inference/callback overruns, and last processing durations.
  They are read outside the callback every 10 seconds. Unsupported xrun counters
  report -1. App diagnostics contain no audio, spectra, or transcripts.

## Model and runtime

- GTCRN commit: `502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73`.
- Asset: `app/src/main/assets/gtcrn_502ebfab.onnx`, 535,190 bytes.
- SHA-256: `b4718df6228e7bdf1a8a435cf98f838636eb2fd331acabf86ba87c5192ebcb87`.
- [GTCRN](https://github.com/Xiaobin-Rong/gtcrn/tree/502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73):
  MIT, Rong Xiaobin; attribution bundled in `GTCRN-LICENSE.txt`.
- [ONNX Runtime 1.20.0](https://github.com/microsoft/onnxruntime/tree/v1.20.0): MIT.
  The pinned Android dependency supplies all four ABIs; its license is bundled.
- The Tract GTCRN prototype was rejected after a loaded desktop run averaged
  19.106 ms per 16 ms frame. It remains evaluation-only. The final comparison
  uses the same ONNX Runtime version as Android.
- The wrapper preallocates tensors, caches, FFT workspace, and resampling
  buffers and warms inference before streaming. Runtime-internal allocations
  and scheduling are not proven absent. No allocation-free claim is made.

## Suppression tradeoff

GTCRN has no DeepFilterNet local-SNR output. Activity instead uses the ratio of
model-enhanced to model-removed spectral energy, an input noise estimate, and
rising energy history. This is uncertain evidence, not a speech probability.
A 16-frame hold lasts 256 ms and stores no audio. The next-frame attenuation
limit is smoothed between 18–20 dB during protected activity and 24–30 dB during
sustained noise; the default preference is 0.85.

The finite limit mixes a small amount of the same time-aligned input spectrum
into the enhanced spectrum before synthesis. This explicitly changes the former
no-residual-mixing policy. It is not a time-domain dry/wet mix or an error
fallback. Some ambience remains. Failed quality screens below mean this is a
listening/test build, not a fully validated replacement.

## Reproducible comparison

The runner shares production `GtcrnProcessor.h` and `HearingDsp.h`. Its baseline
uses the real pinned Rust DeepFilterNet bridge and frozen original DSP; the
neutral-gate comparison changes only the gate threshold. Fixture provenance,
hashes, split assignments, synthetic fan/RIR generation, and recorded truck
noise attribution are under `native/evaluation/`. Fixtures and private audio
are neither committed nor packaged.

The original four target speakers were used for model selection and are now
marked development. Reserved speakers 6930 (English) and 69449 (Bengali) were
then evaluated. The final unity-input-gain adjustment was rechecked on them;
these are reserved-set regression results, not an untouched final estimate.
More unseen speakers are needed for a release-quality decision.

The runner compensates 828 model/resampling samples plus 767 adapter samples:
1,595 samples, or 33.229 ms at 48 kHz. This excludes Android buffering and
Bluetooth transport. STOI/ESTOI use pystoi 0.4.1 (MIT). Segment projection and
noise-only energy are included in [numeric results](evaluation/automatic-voice-results.json).
Amplitude alone is not treated as intelligibility.

| Language | Condition | Old STOI | GTCRN STOI | Old ESTOI | GTCRN ESTOI |
|---|---|---:|---:|---:|---:|
| English | normal | 0.892 | 0.901 | 0.837 | 0.807 |
| English | quiet | 0.535 | 0.890 | 0.267 | 0.720 |
| English | very-quiet | 0.722 | 0.922 | 0.621 | 0.797 |
| English | reverberant | 0.853 | 0.810 | 0.685 | 0.604 |
| English | competing | 0.588 | 0.642 | 0.495 | 0.535 |
| English | changing-noise | 0.852 | 0.883 | 0.723 | 0.729 |
| Bengali | normal | 0.937 | 0.895 | 0.887 | 0.825 |
| Bengali | quiet | 0.595 | 0.865 | 0.377 | 0.653 |
| Bengali | very-quiet | 0.957 | 0.945 | 0.834 | 0.768 |
| Bengali | reverberant | 0.767 | 0.751 | 0.543 | 0.519 |
| Bengali | competing | 0.721 | 0.729 | 0.613 | 0.609 |
| Bengali | changing-noise | 0.845 | 0.902 | 0.715 | 0.716 |

Quiet-speech mean STOI improves, but the candidate fails the predefined normal
speech screen for the Bengali sample and reverberant screen for the English
sample. Bengali very-quiet ESTOI also falls. These failures are not relabeled
as passing because the user preferred GTCRN.

## Supplied recording

The M4A was decoded and processed only on this computer: 29.248 seconds.
User labels: around 7s, medium voice at 5–10 metres; around 10s, lighter voice at
the same distance; around 16s, keyboard typing beside the phone. These are user
descriptions, not measured distance tests.

The user preferred the official model-only GTCRN result over DeepFilterNet.
The final app adds causal resampling, bounded spectral residual protection,
optional EQ/gain, compression, volume, and the limiter. Its output is supplied
separately for listening. There is no clean reference, so no valid STOI/ESTOI or
isolated speech/noise improvement can be reported for this recording.

| Time | Label | Old pipeline RMS dBFS | Final app RMS dBFS |
|---|---|---:|---:|
| 7s | Medium distant voice | -21.2 | -25.9 |
| 10s | Lighter distant voice | -38.5 | -54.4 |
| 16s | Keyboard beside phone | -34.6 | -39.9 |

These one-second windows include voice and noise. Lower RMS is not proof of
better suppression or worse intelligibility. The lighter distant utterance
remains a concern; reliable recovery has not been established. Final app-path
listening remains outstanding.

The final recording stays below the limiter ceiling (peak 0.714687). The
preceding final-runtime timing run measured a mean 1.163 ms and maximum 4.101 ms
per 16 ms frame. A two-clock desktop microbenchmark measured about 42 ns per
pair. These are desktop results, not phone scheduling or Bluetooth measurements.

## Verification

- Rust: 5 tests passed with the locked Cargo resolution. All four Android
  bridge ABIs rebuilt; these evaluation libraries are excluded from the APK.
- Native: both DSP and GTCRN regression targets pass, including mailbox
  coherence, gain bounds, pauses, switching, silence, non-finite input,
  failure latching, and restart state.
- Android: 20 JVM tests passed; `testDebugUnitTest assembleDebug lintDebug`
  succeeded. Lint warnings remain, with no errors. Existing fatal lint issues
  in translations, a Spanish percent string, and a machine-specific Java path
  were repaired.
- APK inspection: GTCRN and ONNX Runtime packaged for all four ABIs; old
  model/runtime excluded; no INTERNET permission.
- No Android device was connected. Actual phone microphone selection with
  Bluetooth output, reconnection, comfortable listening, wired/USB comparison,
  live underruns, thermal/battery behavior, and sustained operation are pending.

Quality acceptance is incomplete. Investigate the measured regressions on
additional licensed speakers and compare model-only versus optional processing
before claiming that all requested speech conditions are good enough.

## Alternatives

[GTCRN](https://github.com/Xiaobin-Rong/gtcrn) provides a small streaming ONNX
model; upstream reports 48.2K parameters and 33 MMAC/s. These are upstream claims,
not measurements of this phone. [DTLN](https://github.com/breizhn/DTLN) provides
streaming ONNX/TFLite models under MIT; it was reviewed but not integrated or
benchmarked. GTCRN was actually evaluated locally and preferred by the user.
No private audio was uploaded.
