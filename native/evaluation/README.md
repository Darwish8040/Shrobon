# Offline audio evaluation

All generated fixtures, diagnostics, and audio stay under `build/voice-evaluation`
(ignored by Git). The app never records audio. Explicitly supplied local recordings
can be processed by the host runner; they must not be uploaded or committed.

## Build

```powershell
cargo build --release --locked --manifest-path native/deepfilter-bridge/Cargo.toml
G:/AndroidSDK/cmake/3.22.1/bin/cmake.exe -S native/tests -B build/native-final -G "Visual Studio 17 2022" -A x64
G:/AndroidSDK/cmake/3.22.1/bin/cmake.exe --build build/native-final --config Release
G:/AndroidSDK/cmake/3.22.1/bin/ctest.exe --test-dir build/native-final -C Release --output-on-failure
python -m venv build/voice-evaluation/venv
build/voice-evaluation/venv/Scripts/python.exe -m pip install -r native/evaluation/requirements.txt
```

Keep host builds, runner execution, and Android Rust builds sequential; Cargo
shares its target lock, and Windows prevents replacing a running executable/DLL.
The runner accepts mono 48 kHz little-endian float samples, emits the same format,
and fails on any model error. A timing JSON object goes to stdout. Only this
explicit host evaluation tool writes sample-level diagnostic CSV files; the
Android app exports aggregate numeric counters only.

## Fixtures and comparison

Place the exact files listed in `fixtures.json` under `build/voice-evaluation`.
The three LibriSpeech OGG files are downloadable from
https://librosa.org/data/audio/ (including attribution text with the same basename).
The Bengali FLAC members are in OpenSLR 53 `asr_bengali_0.zip`. They are
speaker-disjoint between tuning and held-out sets. The listed archive ranges in
`fetch_fixtures.py` avoid fetching the complete 920 MB archive.

```powershell
build/voice-evaluation/venv/Scripts/python.exe native/evaluation/fetch_fixtures.py
build/voice-evaluation/venv/Scripts/python.exe native/evaluation/evaluate.py --split tuning
build/voice-evaluation/venv/Scripts/python.exe native/evaluation/evaluate.py --split held-out
build/voice-evaluation/venv/Scripts/python.exe native/evaluation/evaluate.py --user build/voice-evaluation/user-raw.wav
```

Read PROTOCOL.md before held-out use. `evaluate.py` writes aligned WAV comparisons
for the frozen baseline, gate-neutral baseline, and production candidate, plus
JSON metrics. It uses pystoi 0.4.1 (MIT) for STOI/ESTOI. The room impulse response
and fan signal are synthetic, deterministic fixtures defined in that script.
They do not claim to represent a particular physical room or fan recording.
The truck/engine recording is ESC-50 1-18527-A-44.wav, derived from
Corsica_S's `garbage_truck.wav` (Freesound 18527, CC-BY); ESC-50 is distributed
under CC-BY-NC 3.0 for noncommercial research. Rain is ESC-10 1-17367-A-10.wav,
derived from cognito perceptu (Freesound 17367, CC0; ESC-10 distributed CC-BY).

No STOI/ESTOI is reported for the user recording: it has no clean reference.
Distance labels are user-provided context, not measured acoustics. Waveform
levels and limiter counts alone cannot establish intelligibility or medical benefit.

The final candidate uses GtcrnProcessor.h (ONNX Runtime 1.20.0), shared directly
with Android. Download the official ONNX Runtime Windows x64 1.20.0 release and
place its DLL at `build/voice-evaluation/onnxruntime-1.20.0.dll` before CMake builds.
The Android dependency is pinned in gradle/libs.versions.toml. GTCRN uses 16 kHz,
256-sample hops behind fixed 63-tap down/up sampling filters on the 48 kHz stream.
The runner uses 768-sample frames and compensates 828 model/resampling samples
plus 767 adapter samples (33.23 ms total algorithmic delay). This is not Bluetooth
or end-to-end device latency. The former DeepFilterNet asset remains in source
for baseline tests but is excluded from APK assets; its native library is also
excluded. The Rust GTCRN prototype is evaluation-only and rejected for latency.

The first held-out speakers were used during model selection; they are now
labeled tuning/development. The final reserved speakers are 6930 (English) and
69449 (Bengali). Record failures honestly; do not retune on them while describing
them as unseen. GTCRN was selected by the user after local listening. Some
objective quality screens still fail; this build is not universally validated.


## Comparing 0.9.3 with the preceding GTCRN build

`compare_revision.py` reads the cached mixture/reference WAV and previous
candidate output for each fixture, runs the current C++ app path, and writes
`feedback-comparison.json`. It does not overwrite the previous candidate WAVs.
For the private recording, it expects `user.f32` and a copy of the preceding
`user-gtcrn-app.wav` under `build/voice-evaluation/before-feedback/`. These are
local inputs from the earlier evaluation, not distributed fixtures. Keep that
snapshot before running the comparison. All 36 public conditions have now been
used in development and are regression evidence, not an untouched holdout.

## Subsequent app revisions

`compare_revision.py --previous-suffix feedback --output-suffix volume-094
--previous-user user-feedback.wav` compares 0.9.4 with cached 0.9.3 output.
Run it as one command using the environment above. It preserves previous files.
All six speakers have been used during development; this is regression evidence.
The runner also accepts `bypass` in place of `candidate` to exercise Speech clarity
Off through the production switch and DSP. This mode runs no model inference,
bypasses the input high-pass, and retains volume, compression and the limiter.
See `docs/AUDIO_FEEDBACK_0_9_4.md` for the current switch and Bluetooth behavior.

## Advanced speech tuning comparison

The host runner accepts six optional parameters after its four existing arguments:
`suppression presenceDb presenceHz lowMidCutDb lowMidHz outputDb`.
Suppression is 0–1; gains are dB, and frequencies are Hz. Low-mid cut is a positive
attenuation magnitude. Output gain is relative to the retained 2x makeup gain.
Only candidate/bypass modes accept these parameters. For example:

```powershell
build/native-final/Release/voice_evaluation.exe candidate app/src/main/assets/gtcrn_502ebfab.onnx build/voice-evaluation/user.f32 build/voice-evaluation/user-tuned.f32 0.70 4.5 3000 2.5 350 0
```

This example is a listening comparison, not a new default or a measured improvement
in intelligibility. Private recordings remain local. Without optional arguments,
the runner retains its historical defaults.
