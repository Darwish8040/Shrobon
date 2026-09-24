# Automatic voice enhancement plan

Current follow-up: [0.9.5 advanced speech tuning, gain rollback, Bluetooth and waveform changes](AUDIO_FEEDBACK_0_9_5.md).
The user subsequently requested Speech clarity Off to bypass noise cancellation;
this supersedes the earlier always-on denoising requirement below.

Status: implemented and built with GTCRN selected by the user. Full quality acceptance and device validation remain outstanding. See [results](AUTOMATIC_VOICE_ENHANCEMENT_RESULTS.md) and the [0.9.3 user-feedback follow-up](AUDIO_FEEDBACK_0_9_3.md). The original plan below remains the design record.

## Intended result

Preserve quiet and distant human speech, especially word beginnings, consonants,
and endings, while automatically adapting noise reduction and speech loudness.
The primary setup is the phone microphone with Bluetooth headphones or a hearing
device, as confirmed by the user. Prefer intelligibility when stronger suppression
would erase speech; some additional background ambience is an acceptable design
assumption to validate through listening.

Deliver this as one focused implementation phase. Work solo; Sol-Luna is disabled
at the user's request. Keep processing offline, never record microphone audio, and
retain headphone enforcement, feedback protection, fade-in, and the final hard
limiter at +/-0.85.

## Evidence and remaining uncertainty

| Finding | Evidence | Implication |
| --- | --- | --- |
| A second, amplitude-based gate attenuates the model output. | `NativeAudioEngine.cpp`, `HearingDspProcessor::processAfterEnhancement`: threshold 0.008, suppression 0.85, 5 ms envelope attack and 80 ms release. | The default gate adds approximately 8.8, 13.8, and 15.7 dB attenuation at envelope levels 0.004, 0.002, and 0.001. These are calculations from the code, not measured listening results. Quiet speech can be treated as noise after enhancement. |
| The model permits effectively unlimited attenuation. | Rust bridge: `with_atten_lim(100.0)`; the pinned upstream runtime represents this as no attenuation limit. | Learned masks can suppress uncertain speech strongly. A finite suppression limit is a candidate for preserving detail. |
| Lowering the existing local-SNR threshold is unlikely to help. | Bridge threshold is -30 dB. Bundled model configuration specifies local-SNR bounds -15 to +35 dB; the pinned model source scales a sigmoid into those bounds. | The normal model output is already above the hard-zero threshold. Investigate learned suppression and the downstream gate before changing this threshold. |
| Gain control depends mainly on amplitude. | Input boost responds to quiet input; output uses a default 4.5x makeup gain plus up to 2x additional low-level gain, followed by compression. | Noise can receive gain, and adding more fixed gain cannot reconstruct removed speech. |
| The model's per-frame SNR estimate is discarded. | `shrobon_df_process_frame` converts the result to a boolean. | Reuse existing inference metadata for automatic control. SNR is a noisy estimate, not a calibrated speech probability. |
| Live tuning changes access ordinary DSP fields across threads. | `setDspConfiguration` directly calls `mDspProcessor.setTuning`; the audio callback reads those fields. | Give the audio thread ownership of DSP state before adding adaptation. |
| Runtime behavior disagrees with evaluation documentation. | The callback bypasses model processing when `speechEqualizerEnabled` is false; `MODEL_EVALUATION.md` says denoising is mandatory and the switch controls optional enhancement. | Define and test switch behavior in this phase. |

These findings explain a credible mechanism for the reported symptom. They do not
prove which stage caused an individual dropout on the user's device. Inference
deadlines, Bluetooth routing, and feedback muting remain separate possibilities.

## Implementation sequence

### 1. Establish an audio baseline

Create a small offline evaluation runner around the real Rust bridge and the
production C++ DSP functions. Extract only the platform-independent DSP needed to
exercise the real processing chain; avoid maintaining a separate imitation.

Use public, appropriately licensed speech and noise fixtures with provenance.
Include Bengali and English speech where suitable licensed material is available,
different voices, soft consonants, phrase starts and ends, pauses, fan noise,
traffic, and competing speakers. Build deterministic mixtures at several input
levels and SNRs. Use room impulse responses for a distant-speech approximation;
attenuation alone does not represent distance. Split tuning and held-out fixtures.
No user microphone recordings are required or saved.

Compare the current full pipeline, the pipeline with only the downstream gate
neutralized, and the complete proposed candidate. This separates gate effects
from model suppression and gain-control effects. Account for algorithmic delay
and startup padding when comparing signals.

### 2. Preserve speech through noise reduction

Remove the fixed post-model amplitude gate from automatic processing. Start with
no second suppression stage: evaluate DeepFilterNet's output before deciding that
additional residual-noise processing is necessary. Low amplitude alone must never
be sufficient to classify a segment as noise.

Add a bounded automatic suppression controller inside the Rust bridge. Reuse the
model's local-SNR result, a running input noise estimate, and recent activity
history. Protect uncertain frames and rising speech onsets. Keep protection for
approximately 250 ms after activity falls, and smooth transitions so short pauses
and word endings do not cause abrupt suppression. Hold state must not buffer or
delay the audio. Align activity metadata with the processed output's model delay.

Evaluate a finite attenuation cap using the existing upstream runtime mechanism.
Initial search ranges are 18-24 dB during speech/uncertainty and 24-36 dB during
sustained noise. These are experimental tuning bounds, not validated final values.
Set the next frame's limit from causal history, starting conservatively so the
first word is protected. Avoid a binary speech detector that mutes low-confidence
frames.

Important implementation detail: upstream `set_atten_lim` mixes a bounded amount
of the time-aligned noisy spectrum into the enhanced spectrum. This deliberately
retains some ambience and changes the current documented no-residual-mixing
policy. Document that choice explicitly in `MODEL_EVALUATION.md`. All frames must
still execute successful model processing; initialization or inference failure
must retain the existing safe stop behavior. Do not add a time-domain dry/wet mix,
a model-error fallback, or a bypass around the output limiter. Retain this
candidate only if held-out tests demonstrate the intended speech/noise tradeoff.

### 3. Make voice level and clarity automatic

Replace the fixed large speech makeup behavior with bounded, smoothed gain control
that uses speech activity and output headroom. Raise quiet speech gradually, reduce
gain promptly for loud speech or transients, and hold or relax gain during noise
and silence. Prevent background noise from growing louder during pauses.

Keep input conditioning conservative and bounded. Do not use extra microphone
gain as a substitute for signal separation. Retain the existing speech-presence
EQ initially; tune its strength together with compression only if evaluation
shows clearer consonants without harshness, hiss, or excessive limiting. A new
model, multiband processor, or another neural voice detector is not required for
this first phase.

Apply parameter changes at audio block boundaries using a bounded nonblocking
handoff. The audio thread owns envelope, controller, and model state. New callback
code must avoid allocation, locks, file operations, and per-frame logging. Audit
the existing runtime separately; do not claim it is allocation-free.

### 4. Integrate automatic behavior and existing settings

Use the current Automatic Speech Enhancement switch for optional adaptive voice
level and clarity, enabled by default for fresh installations. Keep DeepFilterNet
and its speech-preserving denoising active during every hearing session, matching
the existing documented required-model policy. Preserve explicit user switch and
volume choices when upgrading.

Make the existing advanced controls optional bounded preferences for the automatic
controller; users should not need to tune them for each room. Retire the absolute
noise-gate control and migrate its stored value so an old aggressive threshold
cannot restore the cutoff. Map saved suppression and voice-boost preferences into
the new validated bounds, preserve hearing volume and per-ear settings, and update
reset behavior. Keep changes to UI labels and explanations focused; provide
matching localized strings and accessible descriptions.

Extend the Rust C ABI with version-consistent numeric metadata if C++ gain control
needs it. Update the C header and callers together, rebuild all four Android ABIs,
and keep Kotlin/JNI declarations consistent for any configuration changes. Clear
streaming and adaptive state on session restart or route change. Smooth optional
enhancement transitions without stopping inference or replaying stale samples.

### 5. Verify speech, safety, and Bluetooth behavior

Add focused regressions for soft onsets and endings, short pauses, changing noise,
input level steps, silence, non-finite samples, and startup/reset behavior. Test
controller hysteresis and gain bounds using deterministic signals. Test the real
model on speech fixtures; the existing constant-input finite-output test alone
cannot establish speech preservation.

Record numeric diagnostic counters for missing input frames, stream underruns,
model failures, feedback mutes, and inference/callback deadline overruns. Aggregate
outside the callback; never log audio, spectra, transcripts, or speech content.
Use bounded instrumentation and measure its overhead. Evaluate end-to-end route
latency separately from model processing time.

Exercise the phone microphone with the user's Bluetooth output, verify the actual
input device, and compare a wired/USB route when available. Check reconnection,
long pauses, enhancement switching, and sustained operation. Investigate feedback
false positives or underruns only when counters identify them; keep protections
active. Device listening tests must use comfortable levels and make no claim of
medical benefit or guaranteed pickup distance.

Run:

```powershell
cargo test --locked --manifest-path native/deepfilter-bridge/Cargo.toml
.\scripts\build-deepfilter-android.ps1 -NdkPath '<Android SDK>\ndk\26.1.10909125'
.\gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

Also run the new native DSP regression target and offline corpus comparison.
Run device instrumentation when a device is available. Treat unavailable device
checks as outstanding validation, not passing results.

## Acceptance conditions

- Quiet speech and word-edge retention improve on held-out fixtures versus the
  current pipeline, supported by aligned audio comparisons and listening checks.
- Report STOI/ESTOI where appropriate alongside segment attenuation and
  noise-only residual levels. Use available licensed implementations and state
  omissions. Neither loudness nor a single average score establishes intelligibility.
- Evaluate quiet, distant/reverberant, and noisy cases separately. Confirm normal
  speech does not regress and added ambience remains acceptable in listening.
- No obvious gain pumping during pauses, clicks during adaptation, or suppression
  triggered solely by a quiet word. Do not invent a universal numeric pass score
  before establishing the baseline; record decision thresholds before held-out use.
- Finite output remains within +/-0.85 on every channel. Headphone enforcement,
  feedback protection, fade-in, per-ear controls, and failure handling still pass.
- No added audio lookahead or sentence buffering. Report actual model-frame and
  callback timing and underruns on the tested device; do not infer Bluetooth
  performance from desktop tests or promise that transport latency disappears.
- Automatic defaults and upgraded installations work without slider adjustment.
- Native tests, Kotlin tests, and the debug build pass. Update evaluation notes
  with measured results, limitations, and any remaining device checks.

## Model-weight fine-tuning decision

This phase tunes DeepFilterNet inference and the surrounding signal processing.
It does not claim to retrain the neural network or change its learned weights.
The evidence currently points strongly enough to runtime behavior to address that
first while keeping the existing model artifact and integrity checks.

If held-out evaluation still shows the model removing recoverable speech after
these changes, propose a separate weight-training phase: licensed clean/noisy
speech pairs, quiet and reverberant examples, speaker-disjoint validation,
intelligibility-aware objectives, ONNX export, Android runtime compatibility, and
CPU/battery evaluation. Training would run on development hardware; the released
app would remain entirely offline. Do not start training or replace the model
asset as an unmeasured extension of this phase.
