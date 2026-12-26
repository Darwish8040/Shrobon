# Nira source implementation

This directory contains inspectable network execution, audio DSP, model conversion, and comparison tools for Shrobon's Nira system. Android now uses the source C++ implementation under `app/src/main/cpp/NiraSource*.h`. No training history or new ownership of learned parameters is asserted.

## What is implemented

- `scripts/export-nira-source.py` decodes the complete pinned plaintext ORT model into readable node calls, graph metadata, and exact initializer arrays. Quality contains 457 nodes, 247 initializers, and 17 operator types.
- `nira_reference.py` executes those operators in NumPy, including grouped/dilated convolutions, recurrent gate arithmetic, fused activations, and trailing negative transposed-convolution padding. Network execution does not call the Android library or ONNX Runtime.
- `nira_audio.py` implements feature extraction, energy scaling, recurrent-state handling, complex five-tap filtering, strength blending, and windowed overlap-add. It accepts normalized mono samples at 32 kHz, in hops of 480 samples.
- `enhance_wav.py` runs the source pipeline on a supplied 32 kHz mono PCM16 WAV. It drains one overlap hop, removes the identity-path delay, and applies a 0.85 output ceiling.
- `scripts/build-nira-onnx.py` expresses the complete network as standard ONNX operators for the existing open-source runtime. It preserves all original initializer bytes, validates the model, and produces a conversion manifest and pinned hash.
- `native/Runner.cpp` runs the exact production C++ 48 kHz source engine on supplied float32 files. `compare_recording.py` compares its complete output with prior runtime output at unchanged sample indices.
- `compare_onnx.py` independently expresses the decoded graph as standard ONNX operators for tensor comparison. Fused operators are decomposed and compatible trailing negative padding is expressed as output padding.

## Generate and verify

Use a separate Python environment with `requirements.txt`. First reproduce the plaintext Quality model using `docs/nira-integration.md`. From the repository root:

```powershell
python scripts/export-nira-source.py --model native/nira-artifacts/standalone/nira_quality.ort --parameters native/nira-artifacts/standalone/nira_quality.fpConfig.json --output-dir native/nira-artifacts/source/quality
python -m unittest discover -s native/nira-source -p "test_*.py"
python native/nira-source/compare_onnx.py --source-dir native/nira-artifacts/source/quality --output native/nira-artifacts/source/quality/comparison.json
python scripts/build-nira-onnx.py --source-dir native/nira-artifacts/source/quality --output app/src/main/assets/nira_quality.onnx --manifest native/nira-artifacts/source/quality/app-model.manifest.json --expected-sha256 cc74415984355cb27cd7bc3a9684d65631a92a1842fbf15e0cdc99045c455812
python native/nira-source/enhance_wav.py --source-dir native/nira-artifacts/source/quality --input input-32k-mono.wav --output nira-source.wav --strength 100
```

Generated files stay under ignored `native/nira-artifacts/source/quality`: `model.py`, `graph.json`, `weights.npz`, and `parameters.json`. Exact tensor bytes, dimensions, dtypes, attributes, source identity, and metadata are retained. Unsupported representations fail explicitly. Learned parameters remain data rather than invented training source.

## Evidence and limits

The three-frame comparison checks all seven outputs per frame, including recurrent states. Maximum gain-mask absolute difference was `1.677871e-5`; filter-coefficient difference was `8.925796e-6`. State tolerances accommodate float32 accumulation differences; full per-output errors and tolerances are in generated `comparison.json`. This comparison validates tensor execution against the normalized ONNX expression, not waveform equivalence to the Android runtime.

DSP tests cover known window/FFT features, gain scaling, identity overlap-add, complex filtering history, resets, and invalid inputs. Recovered routine addresses and unresolved behavior are documented in `nira_audio.py`.

The Android app uses `NiraSourceEngine`, `NiraSourceDsp`, `NiraSourceResampler`, and `NiraSourceModel` on its worker. Original runtime symbols, JNI session handling, and packaged KEF files have been removed. The C++ engine includes recovered 48↔32 kHz resampling and exact startup framing. The secondary statistics branch is unused by Shrobon and is not implemented.

The complete approved recording agrees closely with the earlier runtime at 0/85/100% strength: Android source maximum relative RMS error is `4.3383e-5`. Comparisons do not shift, trim, or normalize samples. These finite numerical differences mean the implementation is not claimed bit-identical. File agreement does not establish physical-phone latency or perceptual quality. Full training code, dataset provenance, and original optimizer settings cannot be recovered from weights alone.

## Native verification

Configure `native/nira-source/native` with CMake and a C++17 compiler. Windows supports the Visual Studio 2022 x64 generator; put the official ONNX Runtime 1.20 `onnxruntime.dll` beside `nira_source_runner.exe`. Other hosts need the matching shared runtime discoverable by the loader.

```powershell
cmake -S native/nira-source/native -B build/nira-source -G "Visual Studio 17 2022" -A x64
cmake --build build/nira-source --config Release
$env:CMAKE_EXECUTABLE = (Get-Command cmake).Source
$env:NIRA_RESAMPLER_PROBE = (Resolve-Path build/nira-source/Release/nira_resampler_probe.exe).Path
python -m unittest discover -s native/nira-source -p "test_*.py"
```

The native DSP harness uses a temporary build directory and checks allocations, reset behavior, and Python feature/output agreement. The resampler probe checks independent frequency and level properties. Converter tests reject altered tensors and unsupported transformations. The full suite contains 64 checks when generated Quality artifacts and both native toolchains are available; skipped prerequisites are reported rather than counted as passes.

Native evidence addresses: float scaling `0x4ab588..0x4ab6fc`; window `0x4c7714`; energy scaler `0x4c15b8`, `0x4c0f14`, `0x4c126c`; features `0x4c16a8`; postfilter `0x4c7d48`, `0x4c830c`; inverse FFT `0x4c5428`; overlap-add `0x4ad198..0x4ad214`; framing delay `0x4aece0`; resampling wrapper `0x4fd578..0x4fd9e0`; filter generation/conversion `0xa5d4f0..0xa5e2b4`.
