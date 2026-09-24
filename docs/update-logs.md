# Shrobon update logs

## 2026-09-24 — Hearing button alignment and translucency — 0.9.8 (18)

- Raised the hearing button and following content by 40 dp by reducing the hearing stage's minimum height and top spacing. The button retains its full touch area and scalable layout.
- Applied an 82%-opaque background to the hearing button so the sky shows subtly through it. Icon and text remain opaque; high-contrast mode retains a solid background.
- Moved the button shadow to an exterior-only layer so its interior geometry cannot show through the translucent fill.
- Increased `versionName` from `0.9.7` to `0.9.8` and `versionCode` from `17` to `18`: patch increment for layout and visual polish.
- Verification: `gradlew.bat assembleDebug assembleDebugAndroidTest --no-daemon` passed. Three existing targeted emulator tests passed on the final APK: high-contrast active/starting icon visibility, large-text/localized control reachability, and hearing start/stop/retry interaction. Inspected light and dark screenshots; confirmed raised placement and clean translucent fill after correcting an interior shadow artifact. `git diff --check` passed. JVM tests and lint were not rerun for this visual-only iteration.
- Installed `0.9.8 (18)` on the API 36 emulator. APK: `app/build/outputs/apk/debug/app-debug.apk`, **95,314,954 bytes**; SHA-256: `4898d4a81cb55901c71bb173ad8ef91e3d85c6d9832276ce1925accbbb963007`.

## 2026-09-24 — Theme smoothness, contrast, and microphone switching — 0.9.7 (17)

- Isolated playback color updates from application state collection/navigation. Replaced static theme locals with tracked locals, cached palettes and fallback typography, and limited system-bar updates to light/dark crossings.
- Changed Home to a lazy list so offscreen cards are not recomposed during every color update. All MediaPlayer preparation, playback-position queries, and cleanup share a dedicated worker looper; generation-checked callbacks update the UI.
- Prepared the next full-resolution sky video while Home is idle, retained its TextureView between toggles, and decoded both original stills off the main thread. Replaced the offscreen alpha mask with an equivalent background-colored fade. Source media quality is unchanged.
- Fixed the hearing icon in active and starting high-contrast states by using the contrasting foreground color.
- Delayed microphone reopening until Bluetooth capture is released, audio mode is restored, and requested devices are stable. Rematched device IDs after profile changes. Changing devices now retries a microphone-conflict pause, while call/user/thermal pauses remain respected.
- Increased `versionName` from `0.9.6` to `0.9.7` and `versionCode` from `16` to `17`: a patch iteration repairing existing behavior.
- Baseline emulator measurement over six theme toggles: 353 rendered frames, 88 janky frames (24.93%), p90 101 ms, p95 150 ms. The initial tracked-local/preload changes alone measured 24.72% jank/p90 93 ms; adding lazy composition measured 24.71%/117 ms. Moving all player operations to a worker then measured 352 frames, 73 janky frames (20.74%), p90 69 ms, p95 105 ms, with missed vsyncs down from 41 to 20. Emulator results are variable, still show stutter, and do not establish physical-device performance.
- Source stills and videos are SHA-256 identical to the preview assets. Inspected both transition directions and high-contrast active/starting screenshots; no previous-palette reversal appeared in the captured transitions.
- Final verification: `gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug --no-daemon` passed: **46 JVM tests**, no failures; lint **0 errors / 101 warnings**. Direct ADB instrumentation on the installed final APK passed **6 tests**, including high-contrast active/starting pixel assertions, rapid/reduced-motion toggles, transition navigation, and lazy-list control reachability. `git diff --check` passed. Windows read-only generated lint outputs caused two earlier `AccessDeniedException` failures; clearing their attributes and regenerating the affected outputs resolved them.
- Installed and verified `0.9.7 (17)` on the API 36 emulator. APK: `app/build/outputs/apk/debug/app-debug.apk`, **95,313,245 bytes**; SHA-256: `1d1395441371f3645613860edbd5c8fcf83feb9f6b2a95ab82b7c1af4eee77c6`.
- Remaining hardware verification: switch Bluetooth headset microphone → phone microphone → headset repeatedly while hearing is active, confirm live capture/output and route recovery. The emulator exposes no headphone output, so it cannot validate this acoustic handoff or Bluetooth latency.

## 2026-09-24 — Update history and versioning policy — 0.9.6 (16)

- Renamed the UI recovery report to `docs/update-logs.md` and retained the original verification record below.
- Updated `AGENTS.md` to require a log entry and a scope-based version bump for every completed change iteration.
- Increased `versionName` from `0.9.5` to `0.9.6` and `versionCode` from `15` to `16`. This iteration is a small documentation/workflow change, so it uses the `+0.0.1` increment.
- Verification: `assembleDebug --no-daemon` and `git diff --check` passed. The previous UI recovery results below describe the earlier APK.

## 2026-09-24 — UI recovery verification — 0.9.5 (15)

### Changes

- Rebuilt the Home sky layout from `HTML-PREVIEW/index.src.html`, placing the artwork behind the header and hearing control instead of over the header. Removed the tagline below “Shrobon” as requested.
- Matched the preview's cards, icon tiles, sliders, typography, grouped settings, and light/dark palettes. Generated real Nunito weights; the previous variable font defaulted to weight 200. Arabic, Bengali, Hindi, Japanese, Korean, and Chinese use system font fallback.
- Removed fixed tuning-row heights, retained scalable text and RTL navigation, and repaired high-contrast control colors and outlines.
- Replaced the broken theme player lifecycle. Playback progress cannot run backward, completion cannot publish a reset playback position, the first frame waits for a texture update, and the last frame stays visible through the still-image handoff. Rapid toggles cancel cleanly. Reduced motion and high contrast skip video. Navigation clears transitional colors.
- Made the hearing start state immediate, preserved cancellation while permissions are pending, and handled service-start failures. Route changes while paused are stored for the next start. Reconnection reacquires audio focus, and a failed reconnect no longer creates a state-triggered retry loop.
- Preserved all physical audio routes for actual-route lookup while keeping the simplified device picker. A Bluetooth SCO route can now resolve even when the picker represents that headset using its A2DP route.
- Generated legacy, adaptive, round, and monochrome launcher resources from `shrobon-icon.png`. Regeneration scripts are in `scripts/generate-launcher-icons.py` and `scripts/generate-nunito-fonts.py`.

### Checks

- `gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest --no-daemon`: passed. **42 JVM tests**, zero failures or errors.
- `gradlew.bat lintDebug --no-daemon`: passed. **0 errors, 102 warnings** remain, including unused resources and existing project warnings.
- Instrumentation installed and run on the Pixel 6 Pro API 36 x86_64 emulator using `adb shell am instrument -w com.shrobon.test/androidx.test.runner.AndroidJUnitRunner`: **5 tests passed**. Tests cover start/stop/retry UI callbacks, volume persistence, navigation during a theme transition, the no-headphones guard, reduced motion, rapid theme taps, and localized/high-contrast control reachability.
- Captured and inspected Home and Settings in light, dark, both high-contrast palettes, Arabic RTL, Bengali, and Japanese at the app's Extra large text setting. Inspected the installed launcher icon.
- Recorded both theme directions and inspected frame brightness. The earlier recording contains a one-frame background return to the previous palette. That reversal is absent from the final emulator recording. This does not establish frame-perfect performance on other devices.
- Verified SHA-256 equality of both bundled sky stills and both videos against the preview assets. Videos retain their BT.709 limited-range metadata and approximately 1.033-second source duration.
- `git diff --check`: passed.

Initial builds encountered Windows read-only/incremental-output deletion errors. Clearing the affected generated outputs and their read-only directory attributes allowed verification to complete. The first instrumentation failure was an ambiguous assertion matching both the status message and device-row message; the corrected tests passed. An initial Compose lint error was fixed by providing and reading the localized `LocalConfiguration`.

### Artifact and remaining hardware check

- APK: `app/build/outputs/apk/debug/app-debug.apk`, **95,327,387 bytes (90.91 MiB)**.
- Increase relative to the APK present at the start of this repair: **517,231 bytes**. That earlier APK already included the preview media.
- SHA-256: `41C936EC981A3F7237EF4FB6ADC37B567F9B83744706758F90E0C92E3E17D869`.

The emulator exposes no headphone output. Its legacy headphone-switch event did not create an audio route. Real microphone-to-headphone start/stop, Bluetooth reconnection, sound quality, latency, and feedback behavior therefore still require a physical device with headphones. The UI tests exercise state callbacks and the actual no-headphones guard; they do not claim to validate live hearing audio. No microphone audio was recorded or persisted during verification.
