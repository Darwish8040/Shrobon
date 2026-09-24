# Shrobon 0.9.4 audio follow-up

Date: 2026-09-15. Version 0.9.4, version code 14. Listening/test build.
The original plan's full quality acceptance and device validation remain incomplete.

## Changes

- Output makeup increases from 2x to 4x, providing another 2x (+6.02 dB)
  amplification after compression. Headroom calculations use the new value.
  The selectable booster maximum remains 300%, and saved settings are preserved.
- At the user's explicit request, Speech clarity Off now bypasses Shrobon's
  model and input high-pass. On enables denoising, EQ and adaptive voice gain.
  Off retains volume, output makeup, compression, per-ear controls, feedback
  protection and the final +/-0.85 limiter. This replaces the earlier mandatory
  denoising rule. All 14 localized switch descriptions have been updated.
- Switching fades out for approximately 10 ms, resets model streaming and DSP
  history, and fades in over 50 ms. This avoids overlapping delayed model output
  with live input. No callback allocation or model reload was added. An enabled
  model failure still produces silence and an error, never an automatic raw fallback.
  Model initialization/warm-up remains at session startup even when starting Off;
  the Off audio path does not call inference. Streaming reset cannot clear a model
  failure. ONNX Runtime's internal allocations remain unaudited.
- Capture requests VoiceRecognition rather than VoiceCommunication preprocessing,
  including on Bluetooth routes, to avoid requesting platform call effects. The
  two-way communication route and output usage remain enabled for headset capture.
  Headset firmware or platform processing is outside Shrobon's switch control.

## Bluetooth microphone follow-up

The reported generic error can originate in route preparation, native input open,
or rejection of a mismatched actual route. No device log has been supplied, so
its exact cause is not established. This revision fixes concrete setup weaknesses:

- Prefer an exact Bluetooth address match over another endpoint with the same
  name but no address; retain rejection of contradictory or ambiguous identities.
- Match the requested output against the available two-way outputs, rather than
  relying solely on input-to-media-output naming. Keep the matching-headset rule.
- Wait for an owned route's asynchronous mode restoration before restarting;
  require four successive readiness checks (100 ms apart) before opening streams.
- On native stream-open failure, retry using the already prepared communication
  route without explicit device IDs. The service still checks the actual input
  and output IDs against the selected headset before applying audible gain.
- Record numeric route IDs/types, readiness, native startup results and mismatches
  in existing local diagnostics. Native stream-open errors also include Oboe's
  result in Android logcat. Device addresses, names and microphone audio are not logged.

These changes are implemented and compiled; Bluetooth capture, mode restoration,
reconnect and pause behavior have not been validated on a phone. ADB reports no
connected device. The user's phone/Android version, headset and recent diagnostic
lines are still needed if the error persists. No claim of an on-device fix is made.

## Local recording evidence

The production C++ runner uses ONNX Runtime 1.20.0 and the unchanged GTCRN model.
Compared with 0.9.3, the user's 6-9 s and 9-12 s distant-voice windows increase
by 6.014 and 6.021 dB. The 15-18 s keyboard window also increases by 5.751 dB.
Added gain does not remove residual noise or establish improved intelligibility.
There is no clean reference for this recording, so no STOI/ESTOI is reported.
Private audio remains local under ignored `build/voice-evaluation/`.

- Enhanced output: `user-volume-094.wav`; distant excerpt: `user-distant-volume-094.wav`.
- Off-path output: `user-bypass-094.wav`; no model delay or inference calls.
- All evaluated samples are finite and bounded by +/-0.85 (float32 0.850000024).
- Private limiter hits increase from 53 to 1,063 samples. The 36 public cases
  increase from 11 to 750 hits. Loud peaks therefore do not receive an exact 2x gain.

The public regression uses six previously seen speakers under six conditions.
It is not a fresh holdout. Mean changes relative to 0.9.3:

| Condition | Speech-window RMS change | STOI change | ESTOI change |
| --- | ---: | ---: | ---: |
| Normal | +5.976 dB | -0.00108 | -0.00080 |
| Quiet | +6.021 dB | 0.00000 | 0.00000 |
| Very quiet | +6.021 dB | 0.00000 | +0.00007 |
| Reverberant | +6.021 dB | 0.00000 | 0.00000 |
| Competing speaker | +6.021 dB | 0.00000 | 0.00000 |
| Changing noise | +6.020 dB | 0.00000 | 0.00000 |

Worst individual STOI change is -0.00221. These comparisons establish gain and
regression behavior only; earlier original-baseline quality failures remain.
Public numeric evidence is `docs/evaluation/audio-feedback-0.9.4.json`.

## Verification

- `gradlew.bat testDebugUnitTest assembleDebug lintDebug`: passes; 28 JVM tests,
  zero failures/errors, lint zero errors and 62 warnings.
- Native CTest: both targets pass, including repeated switch transitions, exact
  raw off-path samples with zero model calls, model-history reset, failure latch,
  output makeup, 300% booster, per-ear mute and final limiter checks.
- Production runner: all 36 enhanced public comparisons and the private recording
  complete. Private bypass completes with zero inference frames and zero model delay.
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 94,032,634 bytes, all four ABIs;
  GTCRN SHA-256 `b4718df6228e7bdf1a8a435cf98f838636eb2fd331acabf86ba87c5192ebcb87`.
  No old DeepFilterNet runtime/assets, private audio or INTERNET permission packaged.
- APK SHA-256: `b94c7ec56224b0bf77c003c8f8ea63b0dba6cf780f83d22173a0b6cf2cdec437`.
- `git diff --check`: passes with the existing Cargo.lock line-ending warning.
- No Rust code changed in this revision; Rust tests/builds were not repeated.

The prior 0.9.3 Discord delivery notification was already sent. This revision does
not repeat that notification. No microphone audio was uploaded.
