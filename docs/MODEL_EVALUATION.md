# Offline speech-enhancement model evaluation

## Current decision

Shrobon now uses the official **DeepFilterNet3** ONNX model and Rust/Tract runtime pinned
to DeepFilterNet commit
[`d375b2d8`](https://github.com/Rikorose/DeepFilterNet/tree/d375b2d8309e0935d165700c91da9de862a99c31).
The earlier RNNoise little integration was replaced after phone testing found that its
suppression did not meet the project's practical background-noise requirement. That is a
field observation, not a controlled quality score.

Research was performed from the official repositories and papers:

- [RNNoise source](https://github.com/xiph/rnnoise) and
  [paper](https://arxiv.org/abs/1709.08243);
- [DTLN reference implementation](https://github.com/breizhn/DTLN) and
  [paper](https://arxiv.org/abs/2005.07551);
- [DeepFilterNet reference implementation](https://github.com/Rikorose/DeepFilterNet)
  and [DeepFilterNet3 paper](https://arxiv.org/abs/2305.08227).

## Comparison

Artifact sizes were measured from official files. Android inference time, end-to-end
latency, objective quality, and battery impact have not been measured on a controlled
device matrix and are deliberately reported as **Not measured**.

| Model | License | Official artifact measured | Android integration | Device performance | Result |
|---|---|---:|---|---|---|
| RNNoise little | BSD-3-Clause | 5,682,880-byte generated weight blob | Compact native C, 480-sample frames | **Not measured** | Replaced after the user's phone test reported insufficient suppression |
| DTLN quantized | MIT; LiteRT would add Apache-2.0 | 1,027,232 bytes across two TFLite files | Two stateful graphs plus FFT/iFFT and state transfer | **Not measured** | Not selected |
| DTLN float | MIT; LiteRT would add Apache-2.0 | 3,975,748 bytes across two TFLite files | Same two-graph integration | **Not measured** | Not selected |
| DeepFilterNet3 | MIT or Apache-2.0 | 7,983,136-byte ONNX tar.gz | Official Rust preprocessing, postprocessing, and Tract inference behind a C ABI | Per-device startup gate; recorded phone value **Not measured** | **Selected and integrated** |

DTLN was pinned at
[`1de1f15a`](https://github.com/breizhn/DTLN/tree/1de1f15a8b5b7e1c44905618ff2ef70ca8277fbc).

## Integrated artifact and runtime

- Asset: `app/src/main/assets/deepfilternet3_onnx_d375b2d8.dfmodel`.
- Original upstream filename: `models/DeepFilterNet3_onnx.tar.gz`.
- Size: 7,983,136 bytes.
- SHA-256: `c94d91f70911001c946e0fabb4aa9adc37045f45a03b56008cb0c8244cb63616`.
- Contents verified by JVM test: `enc.onnx`, `erb_dec.onnx`, `df_dec.onnx`, and
  `config.ini`, including their exact uncompressed sizes.
- Runtime bridge: `native/deepfilter-bridge`, compiled for armeabi-v7a, arm64-v8a,
  x86, and x86_64.
- Dependency versions are locked in `native/deepfilter-bridge/Cargo.lock`; Tract is
  pinned to the upstream-compatible 0.21.4 release.
- Reproducible native build command:
  `scripts/build-deepfilter-android.ps1 -NdkPath <android-ndk-path>`.

The bridge catches initialization and inference failures at the FFI boundary and returns
failure to the C++ audio engine. It does not expose exceptions across JNI or terminate the
hearing service.

## Required-model runtime policy

Each hearing session:

1. loads and validates the model outside active audio streaming;
2. explicitly requests a 48 kHz stream and validates the 480-sample model frame;
3. starts microphone passthrough only after DeepFilterNet3 initializes; and
4. routes every microphone frame through DeepFilterNet3, independently of the optional
   speech-presence EQ setting.

There is no unenhanced DSP fallback. Missing or corrupt assets, unsupported sample rate,
or initialization failure prevents the hearing stream from starting. A runtime inference
failure outputs silence and stops the hearing session instead of passing raw microphone
audio. Compatible/shared stream mode and device-route recovery remain allowed, but neither
bypasses DeepFilterNet3.

## Integrated pipeline

```text
Microphone
 ↓
Input sanitization and high-pass conditioning
 ↓
DeepFilterNet3 (480-sample frames at 48 kHz)
 ↓
Speech-presence EQ
 ↓
Fixed speech makeup gain, compression, hearing/booster gain, per-ear adjustment, and balance
 ↓
Hard limiter (±0.85, never bypassed)
 ↓
Verified headphone output
```

No sentence buffering, recording, speech recognition, cloud processing, telemetry, or
Internet permission is present. The **Automatic Speech Enhancement** setting controls
the optional speech-focused EQ; DeepFilterNet3 remains mandatory while Hearing Assistance
is on. Headphone enforcement, feedback protection, finite gain bounds, fade-in, and the
hard limiter remain active after model processing.

The realtime runtime uses a `-30 dB` minimum local-SNR decoder threshold instead of the
upstream CLI default of `-15 dB`. This keeps weak or distant speech in the model decoder
rather than applying DeepFilterNet3's hard zero mask. Noise suppression remains fully
model-based; no raw microphone fallback is mixed into the output.

## Still unmeasured

- Android device inference time and end-to-end microphone-to-headphone latency;
- objective speech metrics on a controlled noisy-speech corpus;
- human intelligibility/listening scores;
- battery and thermal impact over long sessions.

These require a reproducible device matrix and evaluation corpus. No statement in this
document is a medical or universal safety-performance claim.
