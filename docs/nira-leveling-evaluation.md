# Nira quiet-voice leveling

## Change

Version 0.18.0 adds a Nira-only output leveler after inference on the existing worker. Source inspection confirmed that feature normalization does not normalize playback: synthesis preserves the original spectrum's amplitude. This can leave quieter speech quiet at the maximum manual volume.

The leveler can add at most 2× gain to quieter retained signal. It uses the energy-weighted neural mask over bins 6–120, approximately 200–4000 Hz at 32 kHz, as a confidence proxy. Numerators and denominators travel through the pending adapter buffer before aggregation. Five-tap complex filtering, overlap-add, and resampling mix neighboring material, so this proxy is context rather than exact output retention or speech classification. It can also respond to other retained sounds.

Actual enhanced-output RMS determines the requested gain toward 0.05 RMS. Rise and relaxation coefficients correspond to 60/20 ms at the fixed 10 ms block size, with linear gain interpolation inside each block. Near-silent RMS smoothly reduces confidence to zero between 0.000015 and 0.00015; audio samples are never gated. A block peak constraint reduces added gain for 3× manual playback before the existing final limiter. Emergency headroom reduction can override the slow rise. Already-loud baseline blocks retain the existing limiter behavior.

The user volume remains adjustable from 0% to 300%; zero still mutes final output. The leveler adds no control, delay buffer, callback blocking, or callback allocations. Its state resets with the worker generation. Model errors and missing/expired output still follow existing silence/reset behavior. No microphone audio is persisted.

## Local file evaluation

Evaluated at 90% suppression and 300% manual playback with the production C++ source engine and the same leveler class used by Android. All samples remained finite. The fixed 1,280-sample engine offset was removed equally; no fitted shift, loudness matching, or reference-dependent runtime processing was used. Model weights and core audio output were unchanged: baseline output on the supplied recording was byte-identical before and after adding the mask-context bookkeeping.

Reference frames use 10 ms RMS. Foreground is within 20 dB of the reference's loudest frame; quiet fragments are 20–40 dB below it; background is more than 55 dB below it. Reference labels are used only for evaluation, never inference. These are energy intervals, not intelligibility scores or proof of recovered distant speech.

- Earlier supplied recording, original level: quiet-fragment RMS +0.78 dB, foreground +0.01 dB, background +0.09 dB. Limiter occupancy remained 2.394% in both outputs.
- Same recording reduced to one-quarter amplitude: quiet fragments +5.27 dB, foreground +1.07 dB, background +0.14 dB. Neither output reached the limiter. Uniform attenuation does not simulate lower speech-to-noise ratio or room reverberation.
- Existing `198-209-0000-very-quiet` fixture: foreground +4.63 dB, quiet fragments +2.19 dB, background +0.11 dB; no limiter hits.
- Existing `008c6fc3cf-changing-noise` fixture: foreground +3.29 dB, quiet fragments +5.29 dB, background less than +0.01 dB; no limiter hits.

Generated files and input/reference hashes are in ignored `build/nira-leveling/<case>/report.json`. Files supplied by the user remain outside app assets.

## Reproduce

Build `native/nira-source/native` and its `nira_source_runner` target. The optional `level` argument enables production output leveling; omitting it preserves the source-reference engine output. The optional CSV contains mask context and gain only for explicit offline evaluation.

```powershell
python native/nira-source/evaluate_leveling.py --runner build/nira-source/Release/nira_source_runner.exe --model app/src/main/assets/nira_quality.onnx --input INPUT.f32 --reference REFERENCE.f32 --output-dir build/nira-leveling/local
```

Input is 48 kHz mono float32. References may also be decoded audio via the script's explicit FFmpeg path. Native regression tests exercise quiet signal gain, noise/silence, near-silence, invalid values, strong peaks, reset, and release behavior.

## Limits

The model cannot recover speech already removed by inference, missing microphone frames, or sounds below the microphone's useful capture level. Leveling can amplify residual background during retained speech. These local measurements do not establish perceptual quality, intelligibility across distance, acoustic feedback behavior, phone latency, or battery impact. Physical vivo listening remains necessary. No new training, microphone sensitivity change, or measured distance improvement is claimed.
