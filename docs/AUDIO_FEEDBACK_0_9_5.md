# Shrobon 0.9.5 audio follow-up

Date: 2026-09-15. Version 0.9.5, version code 15. Debug listening/test build.
The original plan's full speech-quality acceptance and physical-device validation
remain outstanding.

## Advanced speech tuning

Open **Settings â†’ Advanced speech tuning**, below the hearing controls.
Changes save automatically and apply during playback without restarting the route.
Each control includes a short explanation of its tradeoffs. All 14 locales include
the new labels and descriptions; slider values and names have accessibility labels.
Long labels stack above values to accommodate larger text and RTL layouts.

| Control | Range | Default |
| --- | --- | --- |
| Noise suppression strength | 0â€“100%, in 5% steps | Existing saved value, otherwise 85% |
| Presence boost | 0â€“6 dB, in 0.5 dB steps | +3.5 dB |
| Presence frequency | 2000â€“4000 Hz, in 100 Hz steps | 2400 Hz |
| Low-mid cut | 0â€“6 dB attenuation, in 0.5 dB steps | 0 dB |
| Low-mid frequency | 200â€“500 Hz, in 25 Hz steps | 350 Hz |
| Output gain | âˆ’12 to +6 dB, in 0.5 dB steps | 0 dB relative to existing output |

Presence reuses the existing Q=0.9 peaking filter. Low-mid cut adds a Q=0.9 peaking
filter with negative gain and defaults to an identity response. Output gain is a
trim after compression; its default preserves the current 2x fixed makeup gain.
This does not restore the additional 2x amplification from 0.9.4.

Suppression reuses the existing preference and GTCRN attenuation cap, including its
approximately 100 ms smoothing. Zero percent still runs GTCRN with its least
aggressive available cap; **Speech clarity Off** is the complete app denoising
bypass. It bypasses the model and input high-pass, and disables optional EQ and
adaptive voice gain. Output trim, compression, booster, per-ear volume, feedback
protection and the final Â±0.85 limiter remain active. Firmware/platform processing
is outside the app's control.

**Reset to default settings** in this section resets these six controls in one
DataStore edit. It leaves the speech-clarity switch, distant-voice settings,
hearing volume, per-ear volume, booster, routing and accessibility settings intact.
New preference keys use defaults when absent; existing choices are not overwritten.

## Smooth updates and safety

The Kotlin configuration, service intent, JNI start/update calls and atomic DSP
mailbox all carry the new values. Native code clamps finite values and supplies
safe defaults for invalid values. The audio thread owns filter and gain state.

EQ coefficients ramp over 50 ms while retaining filter history; changing a slider
again retargets the current ramp. Unchanged settings do not restart it. Output
trim uses a 50 ms exponential time constant. No new callback allocation, lock,
model reload or route restart was introduced. The native headroom calculation
includes output trim. Existing model-error silence, headphone enforcement, safe
switch fades and actual-route validation remain intact.

## Other changes included in this build

- Reverts fixed output makeup from 4x to 2x as requested. The 300% booster remains.
- Uses the selected Bluetooth microphone's unambiguous paired SCO output when
  playback selection refers to an A2DP endpoint. The supplied vivo V2352A/API 36
  log showed a paired route being rejected before communication audio was opened.
  Cross-profile identity checks caused that rejection. Explicit two-way choices,
  ambiguity rejection and native actual-device checks remain enforced. Synthetic
  regression fixtures use the reported IDs, not inferred device identities.
- Makes the seven-bar listening meter respond to quieter real input, using a
  âˆ’80 to âˆ’20 dBFS display range, a 0.0001 amplitude floor and a 32 ms linear tween.
  Removes the telemetry deadband that hid quiet variations. This changes only
  the meter, not audible amplification.

## Verification

- `gradlew.bat testDebugUnitTest assembleDebug lintDebug`: successful.
- 39 JVM tests, zero failures/errors. Includes persisted tuning after reopening
  a real preference file, backward-compatible defaults, bounded values, reset
  scope, native-unit mapping, Bluetooth route selection and quiet meter updates.
- Windows JVM tests use DataStore's portable Okio storage: Android SDK stubs take
  the legacy File.renameTo branch, which cannot replace existing Windows files.
  Production Android persistence remains unchanged.
- Both native CTest targets pass with assertions enabled. Added checks cover
  actual DSP EQ gain, filter center response, rapid retargeting at five sample
  rates, smooth output gain, clarity-off EQ bypass, invalid values, maximum gain
  with the limiter, and coherent handoff of all 14 mailbox fields.
- Android lint: zero errors, 62 warnings.
- All four ABIs packaged; GTCRN model hash unchanged. No private WAV/M4A,
  DeepFilterNet runtime or INTERNET permission is packaged.
- No Android device is connected. Live touch interaction, perceptual click testing,
  acoustic quality, Bluetooth capture and device performance remain unverified.

## Local recording comparison

The production host runner processed the supplied recording locally. With default
tuning, output is **bit-identical** to the saved 0.9.5 output before this feature:
maximum absolute sample difference 0.0. There are 53 limiter-hit samples.

An optional comparison uses 70% suppression, +4.5 dB at 3000 Hz, 2.5 dB cut at
350 Hz and 0 dB output trim. It produces 43 limiter-hit samples. Both outputs
contain only finite samples, bounded by Â±0.85 (float32 representation).
These numbers establish default preservation and bounded output, not improved
intelligibility. The private recording has no clean reference; no STOI/ESTOI is
reported and the example is not installed as a default.

Local comparison files, excluded from version control:

- `build/voice-evaluation/user-advanced-default.wav`
- `build/voice-evaluation/user-advanced-example.wav`
- `build/voice-evaluation/user-advanced-example-distant.wav` (6â€“12 seconds)
- `build/voice-evaluation/advanced-recording-analysis.json`

## Artifact

APK: `app/build/outputs/apk/debug/app-debug.apk`

Verified size: 94,093,310 bytes.

SHA-256: `06b6b1f187b568b3844c5d2d5066379b2d7f2a6acde62c50b6455fe51aa03e58`.

`git diff --check` passes; Git reports only the existing Cargo.lock line-ending warning.
