# Offline speech-enhancement model evaluation

Current follow-up: [0.9.5 advanced speech tuning, gain rollback, Bluetooth and waveform changes](AUDIO_FEEDBACK_0_9_5.md).
The user subsequently requested Speech clarity Off to bypass noise cancellation;
this supersedes the earlier always-on denoising requirement below.

## Current production choice

As of 2026-09-15, Shrobon uses **GTCRN** with **ONNX Runtime 1.20.0**.
The user selected GTCRN after listening to local comparisons of their supplied
recording. This supersedes the former DeepFilterNet3 production decision.

See [implementation and measured results](AUTOMATIC_VOICE_ENHANCEMENT_RESULTS.md)
for scores, timing, migration, and limitations. See [the 0.9.3 follow-up](AUDIO_FEEDBACK_0_9_3.md) for the latest measurements and Bluetooth route changes. The debug build and automated
tests pass. Full quality acceptance does not: some normal and reverberant
conditions regress, and no connected Android device was available.

## Artifact

- Source: GTCRN commit 502ebfab64da7c4a9af78dcb9c6ceef1ebb01c73.
- Original: stream/onnx_models/gtcrn_simple.onnx.
- Bundled: app/src/main/assets/gtcrn_502ebfab.onnx, 535,190 bytes.
- SHA-256: b4718df6228e7bdf1a8a435cf98f838636eb2fd331acabf86ba87c5192ebcb87.
- MIT license, Rong Xiaobin. GTCRN and ONNX Runtime licenses are bundled.
- GtcrnModelAssetTest verifies the selected model hash and size.
- Model: 16 kHz, 512-sample window, 256-sample hop. Fixed filters convert the
  48 kHz stream; the adapter processes 768 samples per model frame.
- ONNX Runtime 1.20.0 is pinned in the version catalog and packaged for all
  four Android ABIs. The wrapper preallocates tensors and warms inference.
  Runtime-internal allocations are not claimed to be absent.

## Required-model policy

Each session initializes GTCRN before streaming. Every frame executes the model
whether Automatic Speech Enhancement is on or off. That switch smoothly controls
optional voice gain and presence EQ. Missing assets or initialization failure
prevent startup; runtime errors latch silence and stop the session. Route
recovery never enables a raw microphone fallback.

Pipeline: microphone sanitization and 100 Hz high-pass, fixed 48-to-16 kHz
resampling, GTCRN, bounded aligned spectral residual protection, overlap-add,
fixed 16-to-48 kHz resampling, optional voice gain/EQ, compression, 2x output makeup, hearing and
per-ear controls, fade/feedback protection, final hard limiter at +/-0.85,
verified headphones.

No recording, cloud processing, telemetry, or INTERNET permission is added.
Supplied recordings are processed only by explicit local evaluation tools.

## Deliberate residual policy change

The former no-residual-mixing policy is superseded. A small bounded part of the
same time-aligned input spectrum is retained inside successful enhancement to
protect uncertain speech, at the cost of ambience. This is not a time-domain
dry/wet mix, error fallback, or limiter bypass. Activity uses enhanced-versus-
removed spectral energy and noise history, not a calibrated speech probability.
The 256 ms hold stores no audio. In 0.9.3 the residual cap is 24–36 dB (34.2 dB by default), smoothed only when the preference changes. Speech activity no longer relaxes suppression. Some quality screens fail, so this tradeoff
requires further listening and device validation.

## Historical baseline

DeepFilterNet3 remains in source for reproducible evaluation: the original
7,983,136-byte deepfilternet3_onnx_d375b2d8.dfmodel has SHA-256
c94d91f70911001c946e0fabb4aa9adc37045f45a03b56008cb0c8244cb63616.
Its integrity test remains. The pinned Rust bridge supports original,
gate-neutral, and bounded-suppression comparisons and is excluded from the APK.
A GTCRN Tract prototype was rejected for host processing time. The final app
uses ONNX Runtime. RNNoise was previously rejected after user phone observations;
DTLN was reviewed but not integrated or benchmarked here. No weights were trained.

## Outstanding checks

Phone inference/callback timing, Bluetooth route identity, end-to-end latency,
reconnects, live switching, sustained use, battery, thermal behavior, and final
app-path listening remain unmeasured. ADB reported no connected device. Desktop
results do not establish phone latency or guaranteed pickup distance.
