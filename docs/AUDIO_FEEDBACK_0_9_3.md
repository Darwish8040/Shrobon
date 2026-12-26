# Shrobon 0.9.3 audio follow-up

Current follow-up: [0.9.4 loudness, switch and Bluetooth changes](AUDIO_FEEDBACK_0_9_4.md).
The user subsequently requested Speech clarity Off to bypass noise cancellation;
this supersedes the earlier always-on denoising requirement below.

Date: 2026-09-15. Version name 0.9.3; version code 13. This is a listening/test
build. The original plan's full quality acceptance is still incomplete.

## Changes requested after device listening

The user reported low output volume, noise becoming louder during speech,
audible keyboard/mouse clicks, and a silent Bluetooth headset microphone.
They also explicitly requested a 300% booster maximum.

- Added 2x (+6.02 dB) output makeup after compression. It applies with Speech
  clarity on or off. Adaptive gain remains at its prior 800 ms rise and bounded
  1–4x maximum; the voice target remains 0.03–0.06 (0.045 default).
  Output headroom calculations include the new makeup and selected booster.
- The normal booster now has five levels: 115%, 130%, 150%, 200%, and 300%.
  Extended gain has seven levels: 115%, 130%, 150%, 175%, 200%, 250%, and 300%.
  Existing level mappings and saved hearing-volume values are preserved. Both
  modes reach 300%; extended mode offers finer intermediate steps. JNI accepts
  at most 3x booster gain. The final per-channel limiter remains +/-0.85.
- Removed speech-dependent relaxation of the residual spectral cap. The
  preference now selects 24–36 dB (34.2 dB by default), with 100 ms smoothing
  for preference changes. Speech does not open that residual path. Inference,
  failure handling, and the quiet-speech activity hold remain active.
- Speech clarity continues to control optional EQ/adaptive gain. Denoising
  remains mandatory, as specified by the original plan and the UI summary.
- Bluetooth microphone selection now requests the matching two-way headset
  output. Android 12+ uses `setCommunicationDevice`; Android 7–11 uses SCO
  activation and its connection broadcast. Setup waits asynchronously for up
  to eight seconds, with no audio-callback blocking. Stream usage/preset match
  communication routing, and shared mode supports headset conversion to the
  48 kHz processing stream. Generic native route fallback is disabled for this
  mode; a mismatched actual route is paused before audible gain is enabled.
- Pause, stop, route changes, disconnect, and destruction release owned headset
  routing and restore the previous audio mode. An existing communication mode
  is not taken over. Added the normal `MODIFY_AUDIO_SETTINGS` permission, not
  INTERNET. Route errors report microphone unavailability instead of asserting
  that another app necessarily owns the microphone; all 14 locales updated.

## Local audio evidence

The comparison uses production C++ code and ONNX Runtime 1.20.0, the prior
cached GTCRN output, and six existing speakers under six conditions. All 36
conditions have been used during development, so this is regression evidence,
not a new unseen holdout. The table shows mean changes from the preceding
GTCRN build. Noise columns measure the initial/trailing noise-only windows.

| Condition | STOI change | ESTOI change | Speech-window RMS change | Initial noise RMS change | Trailing noise RMS change |
| --- | ---: | ---: | ---: | ---: | ---: |
| Normal | -0.0071 | -0.0060 | +6.01 dB | -2.65 dB | +0.53 dB |
| Quiet | +0.0022 | +0.0096 | +5.93 dB | -1.69 dB | +0.79 dB |
| Very quiet | -0.0283 | -0.0362 | +5.72 dB | +3.76 dB | +4.54 dB |
| Reverberant | +0.0072 | +0.0097 | +5.88 dB | -2.60 dB | +0.60 dB |
| Competing speaker | -0.0158 | -0.0162 | +5.99 dB | +6.02 dB | +5.94 dB |
| Changing noise | -0.0007 | +0.0114 | +5.97 dB | +1.09 dB | +1.09 dB |

Louder output is demonstrated; universal suppression improvement is not.
The worst per-case STOI/ESTOI changes were -0.0443/-0.0623, and the prior
normal/reverberant acceptance failures remain unresolved. Stronger residual
suppression loses some very quiet detail. An even stronger 44.4 dB candidate
was rejected because it increased these regressions. Raising the adaptive
voice target was also reverted to avoid extra noise gain.

The user's private recording remains local. The 6–9 s and 9–12 s windows are
about 6.01 dB and 5.99 dB louder. The 15–18 s keyboard window is also 5.96 dB
louder: the model retains some of those transients. We cannot claim keyboard
or mouse clicks are removed. There is no clean reference, so no STOI/ESTOI or
speech/noise separation score is reported for this recording. A comparison
WAV is `build/voice-evaluation/user-feedback.wav` and its 6–12 s excerpt is
`user-distant-feedback.wav`; neither is committed or packaged.

All public and private output samples remain finite and within +/-0.85
(float32 representation is 0.850000024). Eleven samples hit the ceiling across
the 36 public cases; 53 did in the private recording. This does not establish
acoustic loudness or comfortable earphone volume. The private host run measured
1.339 ms mean and 5.518 ms maximum per 16 ms model frame, across 1,859 frames.
This is desktop timing, not phone/Bluetooth latency.

The reproducible comparison script is `native/evaluation/compare_revision.py`;
public numeric data is in `docs/evaluation/audio-feedback-0.9.3.json`.

## Verification and delivery

- `ctest --test-dir build/native-final -C Release --output-on-failure`: both
  targets pass. Includes 3x booster, per-ear zero/limiter checks, fixed-cap
  behavior across activity and suppression preference changes, model failure,
  restart, optional switching, and existing mailbox checks.
- `gradlew.bat testDebugUnitTest assembleDebug lintDebug`: passes. 26 JVM tests,
  zero failures/errors. Lint: zero errors, 62 warnings. New tests cover 300%
  configuration and unambiguous matching of Bluetooth endpoints.
- APK manifest verified: `com.shrobon`, 0.9.3, code 13. All four native ABIs,
  exact GTCRN hash, no old DeepFilterNet asset/runtime, no private audio, and no
  INTERNET permission. APK: `app/build/outputs/apk/debug/app-debug.apk`.
- APK size: 93,302,870 bytes. SHA-256:
  `b9ae1222434a9636e75147c3fc9692b46d5fe21768a4835e5c478fe19d3f8de3`.
- `git diff --check`: passes (existing Cargo.lock line-ending warning only).
- Rust was not changed in this follow-up; previous bridge tests/build results
  remain historical verification and were not rerun.

No Android device is connected through ADB. The Bluetooth fix is implemented
and compiled, but still needs the user's actual phone/earphones to verify
microphone capture, call-profile quality, reconnects, pauses, hardware volume,
and return to phone-microphone plus media playback. Device runtime counters,
long-running behavior, and final listening acceptance remain outstanding.
