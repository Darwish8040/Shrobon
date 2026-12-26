# Nira source implementation and verification

Nira is Shrobon's Quality speech-enhancement system. The Android audio path now uses repository C++ preprocessing, resampling, framing, recurrent-state handling, and postprocessing with the existing open-source ONNX Runtime 1.20 dependency. The APK contains a standard ONNX graph and plaintext learned parameters. It contains neither the earlier native Nira library nor a KEF archive.

## Runtime

- `NiraSourceResampler.h`: recovered 48↔32 kHz Kaiser/sinc resampling, coefficient generation, phase/carry handling, and reset.
- `NiraSourceDsp.h`: 960-point mixed-radix FFT, 480-sample hops at 32 kHz, energy scaling, features, complex five-tap filtering, strength blending, inverse FFT, and overlap-add.
- `NiraSourceModel.h`: standard ONNX Runtime C API, validated seven-input/seven-output shapes, fixed feature/state buffers, and checked finite outputs.
- `NiraSourceEngine.h`: 48 kHz/10 ms adapter, recovered startup framing, recurrent inference, and synthesis. The model's own ERB projection and normalization remain in the readable network definition.
- `NiraProcessor.h`: fixed queues, generation-based resets, worker inference, stale-frame rejection, aggregate counters, and silence on failure. Audio callbacks perform no new blocking operations or allocations.

Nira remains enabled for ARM64 Android processes on API 29 or later. It is the default for supported phones when no valid choice is saved. Other supported app processes use GTCRN. Manual choices remain saved; an unavailable Nira choice falls back to GTCRN without rewriting that preference. The picker labels Nira with a star, gold text, and Quality; GTCRN has a lightning bolt and Fast. Labels are translated and remain visible with large text, RTL, dark mode, and high contrast.

Nira exposes playback volume from 0% to 300% and noise-cancellation strength. Nira volume is saved independently of GTCRN's output profiles and initially retains the previous 300% playback level. Noise suppression defaults to 90% for fresh or reset settings; existing saved choices remain intact. The model picker is available on Home and Settings, with Quality/Fast beside the corresponding name. Other manual Nira tuning remains neutral: unity channel gains, centered balance, and no additional equalizer, GTCRN compressor, or makeup amplification.

Nira now applies bounded automatic leveling on its worker after enhancement. Quieter retained signal can receive up to 2× additional gain, with a 60 ms rise and 20 ms relaxation. An energy-weighted mask proxy over approximately 200–4000 Hz supplies context; it is neither a speech probability nor an exact estimate of the final complex-filtered/overlap-added output. Parallel pending-buffer energy sums follow the 480/320-sample adapter chunks, while actual output RMS/peak constrain the lift. Near-silence smoothly reduces the requested lift without gating samples. Loud blocks limit additional gain using headroom for the maximum 3× slider. Leveling resets on genuine worker-generation resets and malformed data; it does not alter model features, weights, suppression, or input sensitivity. See `docs/nira-leveling-evaluation.md` for measurements and limitations.

Volume still scales the enhanced signal, including residual sound. Explicit startup/route safety muting takes precedence. The final 0.85 limiter, feedback protection, startup fades, route checks, and failure silence remain active. GTCRN's tuning is retained when switching models.

## Reproduce the model

The checked-in `app/src/main/assets/nira_quality.onnx` is ready for normal Android builds. The original artifact importer is local only and is not required to build the app. To independently regenerate the model with access to that importer and the supplied artifacts, use Node.js 18 or later and the separate Python environment described in `native/nira-source/requirements.txt`:

```powershell
node scripts/import-nira.cjs --xapk "ORIGINAL_XAPK" --quality-model "ENCRYPTED_QUALITY_KEF" --dry-run
node scripts/import-nira.cjs --xapk "ORIGINAL_XAPK" --quality-model "ENCRYPTED_QUALITY_KEF"
python scripts/export-nira-source.py --model native/nira-artifacts/standalone/nira_quality.ort --parameters native/nira-artifacts/standalone/nira_quality.fpConfig.json --output-dir native/nira-artifacts/source/quality
python scripts/build-nira-onnx.py --source-dir native/nira-artifacts/source/quality --output app/src/main/assets/nira_quality.onnx --manifest native/nira-artifacts/source/quality/app-model.manifest.json --expected-sha256 cc74415984355cb27cd7bc3a9684d65631a92a1842fbf15e0cdc99045c455812
```

Optional `--fast-model "ENCRYPTED_FAST_KEF"` also decrypts the supplied Windows Fast artifact for inspection. That artifact is separate from the app's GTCRN/Fast choice. `--output-root` regenerates importer results in a separate directory. Dry-run writes nothing.

The importer now writes only ignored inspection artifacts under `native/nira-artifacts/standalone`, including original processing parameters, rebuilt KEFs, full plaintext ORT files, the source library, and an identity manifest. It does not install a runtime library or KEF into the application. ZIP paths never become output paths; pins, CRC/bounds checks, plaintext archive validation, and complete ciphertext round trips remain enforced. Key/IV constants are read from the pinned source ELF and are not logged or exported separately.

The source exporter emits every one of Quality's 457 nodes, all 247 initializer arrays, readable node calls, full metadata, and parameters. NumPy implements all 17 operator types. The ONNX builder decomposes fused Conv/Gemm activations and expresses compatible trailing negative transposed-convolution padding as output padding. It verifies the unchanged original tensor bytes and records conversion identity. No private operator or original SDK entry point is required at runtime.

## Identities and provenance

The learned parameters originate in the user-supplied Android 1.26.0 XAPK and Windows Quality `c8.f.m.528d1f-1.0.1_1.0.kef`. Source implementation does not establish new training authorship. No dataset, optimizer schedule, training run, or perceptual score has been invented.

- Original XAPK: `2086539afccf89d11710cf1363d4fdcc4bfae4146baa75c5a12ce7e2b6c5046d`
- ARM64 split: `faa23ab0e9907a050fb467a48a4c41ed40fca28a299bd7ca50cb608cd190686a`
- Original source library: `6d90112abf39aadf9a2efe929a2bf557c6ebdffb5b89ff681e2a6717dbf8fab5`
- Encrypted Quality: `12110c114a3c6c4e2a00c26b22d06463239d096da9f7b71a948fd3a7005b355d`
- Plaintext Quality ORT: `b2d59a791e44743efea469de84e3c183ad376a166eb1a80291626bea1b901854`
- Optional encrypted Fast: `57fa12b95e02c5f29f093d4f15aca28a09ccdbe2cc3ac8148a95755cac463635`
- Optional plaintext Fast ORT: `d08e5a88b6050b5d36283af779a4b2def6b86facac8fa2cac7da50b2eb5ab198`
- Standard Quality ONNX: **21,233,088 bytes**, SHA-256 `cc74415984355cb27cd7bc3a9684d65631a92a1842fbf15e0cdc99045c455812`

The source library's KEF loader selects AES-128-CBC with PKCS#7 padding: selection at `0x4d8210`, crypto call sequence at `0x4dd9cc..0x4dda8c`. Complete decrypted payloads re-encrypt byte-for-byte to the source ciphertext. Original artifact history and earlier packaged versions remain recorded in `docs/update-logs.md`.

## Agreement with the approved recording

The same supplied 29.248-second recording was processed at 0%, 85%, and 100% strength by the earlier ARM64 runtime, the Windows x64 source engine with ONNX Runtime 1.20, and the Android ARM64 source engine. Each comparison used **1,428,000 samples**, including the identical drain, at original indices with no shift, gain matching, or trimming.

For Android source versus the earlier runtime, relative RMS differences were **1.3781e-7**, **3.7178e-5**, and **4.3383e-5** respectively. At 100%, maximum absolute difference was **0.00014881**, with correlation **0.9999999991**. The source result therefore closely reproduces the approved output on this complete recording. Reports are generated by `native/nira-source/compare_recording.py`; this file agreement is not an intelligibility score or a real-time performance claim.

Synthetic noise checks independently verify attenuation at all three strengths, plus nonzero zero-strength output. DSP tests cover features, FFT/OLA identity, complex filter history, strength changes, finite-input handling, no per-frame allocations in the native DSP, and reset determinism. Separate resampling tests check passband gain/frequency, alias rejection, silence, and reset.

All user audio remains outside the repository. Debug-only file evaluation reads an explicitly supplied recording; the hearing service never records or persists microphone audio. No cloud inference, upload, telemetry, analytics, or Internet permission is introduced.

See `docs/update-logs.md` for exact build/test counts, APK identity, and verification limits. Physical vivo microphone/headphone operation, acoustic feedback response, live latency, distance intelligibility, thermals, and battery still require hardware testing.
