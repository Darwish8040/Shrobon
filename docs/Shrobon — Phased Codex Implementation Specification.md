# Shrobon

## Offline AI-Powered Android Hearing Aid / Hearing Assistance Prototype

**Application name:** Shrobon  
**Package / Application ID:** `com.shrobon`  
**Platform:** Android  
**Developer:** Mahmud Darwish  
**Country:** Bangladesh  
**Project type:** Open-source university project

---

# 1. YOUR ROLE

Act as a senior:

- Android engineer
- Kotlin engineer
- realtime audio/DSP engineer
- C++/NDK engineer where appropriate
- on-device ML engineer
- accessibility-focused UI/UX engineer

Your task is to build **Shrobon**, a real functional Android hearing-assistance prototype.

This must not be a UI mockup.

The final application must capture nearby sound from a microphone, improve human speech locally in realtime, suppress background noise, enhance speech frequencies, manage amplification safely, and send the processed result to the user's chosen audio output.

---

# 2. DEVELOPMENT METHOD — IMPORTANT

Build Shrobon **phase by phase**.

Do not attempt to build the entire application in one enormous change.

For every phase:

1. Inspect the existing repository first.
2. Preserve working functionality from previous phases.
3. Implement only the current phase and necessary supporting changes.
4. Compile the project.
5. Run relevant tests.
6. Fix compilation/runtime issues you can identify.
7. Summarize:
   - what was implemented;
   - files created;
   - files modified;
   - tests/build commands run;
   - known limitations.
8. Do not silently replace working architecture from earlier phases.
9. Do not use pseudocode for required functionality.
10. Do not leave core functionality as fake placeholder logic.

Prefer small, working milestones over enormous speculative implementations.

---

# 3. CORE PRODUCT VISION

Shrobon is designed primarily for:

- elderly people;
- people with partial hearing difficulty;
- people who struggle to understand conversations;
- people whose hearing becomes much clearer when audio is delivered through headphones or earphones;
- anyone who benefits from hearing assistance.

The fundamental experience should be:

> Connect an audio device → open Shrobon → tap one large button → hear speech more clearly.

No mandatory calibration.

No hearing test required.

No technical setup required.

---

# 4. CORE PRIORITIES

Prioritize approximately in this order:

1. Speech intelligibility
2. Strong realtime AI noise reduction
3. Maximum speech clarity
4. Natural-sounding speech
5. Ability to work on inexpensive modern Android phones
6. Battery efficiency
7. Broad headphone/earphone compatibility
8. Low latency

Latency is still important.

Aim approximately for:

- ideal internal processing latency: `<30 ms`
- good: `<50 ms`

Bluetooth transport latency is outside the application's full control and may increase perceived delay.

Do not add enormous buffers merely to obtain slightly cleaner neural processing.

---

# 5. PRIVACY REQUIREMENTS

Shrobon is offline-first and private.

V1 must have:

- no accounts;
- no login;
- no cloud AI;
- no microphone uploads;
- no conversation recordings;
- no analytics;
- no telemetry;
- no advertising;
- no tracking SDK;
- no remote configuration;
- no cloud crash-reporting service.

The hearing functionality must work in airplane mode.

Prefer having **no `android.permission.INTERNET` permission at all**.

Microphone data must exist only in memory long enough for realtime processing.

---

# 6. TECHNOLOGY

Use:

- Kotlin
- Jetpack Compose
- Material 3
- Gradle Kotlin DSL
- DataStore
- Android Studio
- Android foreground service
- Android NDK/C++ when useful
- CMake where native code is used
- Oboe for the realtime audio engine when appropriate

Use current stable Android libraries.

Use C++ primarily for performance-critical realtime audio/DSP if it provides meaningful advantages.

Do not over-engineer the rest of the app.

---

# 7. CODE STYLE

Keep source code understandable for a university demonstration.

Comments should be minimal.

Prefer comments such as:

```kotlin
// Audio Processing
```

```kotlin
// Device Routing
```

```cpp
// AI Inference
```

Do not comment every obvious statement.

Maintain clear separation between:

- UI
- settings
- service
- audio
- DSP
- AI inference
- routing
- diagnostics

---

# 8. AUDIO PIPELINE TARGET

The eventual conceptual pipeline is:

```text
Microphone
    ↓
Input conditioning
    ↓
AI speech/noise enhancement
    ↓
Optional dereverberation
    ↓
Automatic Speech EQ
    ↓
Automatic gain/compression
    ↓
Left/right adjustment
    ↓
Hearing volume
    ↓
Optional Volume Booster
    ↓
Hard output limiter
    ↓
Audio output
```

The exact order may be adjusted when technically justified.

---

# PHASE 1 — PROJECT FOUNDATION

## Objective

Create a clean, compilable Android Studio project and repository foundation.

Do **not** implement AI or realtime audio yet.

## Create

Use:

**App name:** `Shrobon`

**Package:** `com.shrobon`

Set up:

- Kotlin
- Jetpack Compose
- Material 3
- Gradle Kotlin DSL
- reasonable current minimum SDK
- current target SDK
- version catalog if useful
- DataStore dependency
- navigation
- native/NDK structure if it will be required later

Suggested repository:

```text
Shrobon/
├── app/
│   ├── src/main/java/com/shrobon/
│   │   ├── ui/
│   │   ├── audio/
│   │   ├── dsp/
│   │   ├── service/
│   │   ├── settings/
│   │   ├── diagnostics/
│   │   └── model/
│   ├── src/main/cpp/
│   │   ├── audio/
│   │   ├── dsp/
│   │   └── inference/
│   ├── src/main/assets/
│   │   └── models/
│   └── src/main/res/
├── docs/
├── AGENTS.md
├── README.md
├── THIRD_PARTY_LICENSES.md
├── LICENSE
└── .gitignore
```

Do not create meaningless empty modules merely to match this tree.

## Create AGENTS.md

Add project-level instructions summarizing:

- project purpose;
- offline requirement;
- no telemetry;
- package name;
- Kotlin/Compose conventions;
- minimal comments;
- build command;
- accessibility requirements;
- phase-based development;
- never fabricate benchmark results;
- never remove safety limiter;
- never upload microphone data.

## Branding

Set application name to:

**Shrobon**

Create a simple placeholder launcher icon based on:

- hearing/audio;
- subtle natural motif;
- calm green.

Do not leave default Android Studio branding.

## Credits foundation

Prepare constants/resources for:

**Developer:** Mahmud Darwish  
**Country:** Bangladesh  
**Made in Bangladesh**

## Validation

Run:

```bash
./gradlew clean
./gradlew assembleDebug
```

The phase is complete only when the base project compiles.

---

# PHASE 2 — DESIGN SYSTEM AND HOME UI

## Objective

Create the complete basic user interface before connecting realtime audio.

## Visual direction

Shrobon should feel:

- modern;
- calm;
- natural;
- readable;
- accessibility-first;
- distinctive;
- non-clinical;
- not excessively futuristic.

Use:

- soft neutral backgrounds;
- calm natural green accent;
- charcoal text;
- rounded cards;
- generous spacing;
- large typography;
- restrained animation.

Avoid:

- neon;
- excessive gradients;
- glassmorphism;
- tiny text;
- clutter;
- red/green state dependence.

OFF state:

**gray**

ON state:

**green**

Always display text as well.

---

## Home screen

Layout concept:

```text
Shrobon                         ⚙

🎧 Bluetooth Earbuds

┌────────────────────────────┐
│                            │
│     HEARING ASSISTANCE     │
│            OFF             │
│                            │
└────────────────────────────┘

        Listening…
      subtle audio meter

       −     75%     +

Microphone
Phone microphone             ▾

Audio Output
Bluetooth earbuds            ▾

Automatic Speech Enhancement ✓
```

Settings gear must be top-right.

Main Hearing Assistance control:

- large;
- rounded;
- single tap;
- obvious ON/OFF state.

No press-and-hold.

No repetitive confirmation dialogs.

---

## Hearing volume

Use:

**− 75% +**

No normal home-screen slider.

Volume represents the processed environmental feed, not global Android media volume.

---

## Activity meter

Create a subtle waveform/level visual.

For now it may use simulated UI state.

Actual microphone values will be connected in later phases.

---

## Accessibility

Implement:

- large controls;
- minimum accessible touch targets;
- TalkBack semantics;
- meaningful content descriptions;
- scalable text;
- no information encoded by color alone;
- logical focus order.

---

## Themes

Support:

- System
- Light
- Dark

Prepare High Contrast support for the settings phase.

## Validation

Compile and visually inspect:

- normal font size;
- large Android font scaling;
- dark mode;
- light mode.

---

# PHASE 3 — SETTINGS, ACCESSIBILITY AND LOCAL STATE

## Objective

Implement the Settings architecture and DataStore.

## Settings structure

### Hearing

- Hearing Volume
- Left/Right Balance
- Automatic Speech Enhancement

### Audio

- Microphone
- Audio Output
- Volume Booster

### Accessibility

- Text Size
- High Contrast
- Haptic Feedback
- Language

### Behavior

- Start when audio device connects
- background/battery guidance

### Advanced

- Enable Advanced Settings

When disabled, advanced DSP controls remain hidden.

When enabled, eventually expose:

- AI Noise Reduction
- Voice Focus
- Automatic Speech EQ
- Manual EQ
- Extended Gain
- Diagnostics
- Import/Export

### About

- Credits
- Licenses
- Privacy
- Reset Settings

---

## Text size

Options:

- Normal
- Large
- Extra Large

Also respect Android system font scaling.

---

## High Contrast

Increase:

- text/background contrast;
- borders;
- control visibility.

Do not rely on subtle gray differences.

---

## Haptics

Setting:

**Haptic Feedback**

Default:

**OFF**

No spoken application feedback.

---

## Localization architecture

Move every user-visible string into Android resources.

Prepare support for:

- English
- Bengali
- Hindi
- Simplified Chinese
- Italian
- Spanish
- Arabic
- Turkish

Support RTL layouts correctly.

Do not hardcode English strings in Compose components.

---

## Privacy footer

At the bottom of Settings:

**Processing happens locally on your phone.**

---

## Credits

Settings → Credits:

**Developer**  
Mahmud Darwish

**Country**  
Bangladesh

**Made in Bangladesh**

---

## Local state

Use DataStore for:

- theme;
- text size;
- high contrast;
- hearing volume;
- haptics;
- balance;
- preferred microphone;
- preferred output;
- advanced mode;
- language;
- device preferences;
- warning acknowledgements.

Implement:

**Reset All Settings**

with confirmation.

---

# PHASE 4 — REALTIME AUDIO PASSTHROUGH

## Objective

Build the first genuinely functional hearing loop.

Do **not** add the neural network yet.

The milestone is:

```text
Microphone → realtime engine → output
```

---

## Audio engine

Use Oboe/native audio where appropriate.

Prioritize:

- stable realtime callbacks;
- small buffers;
- correct lifecycle;
- no blocking operations inside callbacks;
- no unnecessary allocations;
- no disk access;
- no network access.

Use the device's native sample rate where practical.

Typically Android hardware will operate near 48 kHz, but detect rather than assume.

Mono microphone capture must always work.

---

## Foreground hearing service

When activated:

- start a microphone foreground service correctly;
- continue with screen locked;
- continue when user leaves the application.

Notification:

**Shrobon — Hearing Assistance ON**

Action:

**Pause**

Tapping notification opens Shrobon.

---

## Audio session states

Create an explicit state model such as:

- OFF
- STARTING
- ACTIVE
- PAUSED_MEDIA
- PAUSED_CALL
- PAUSED_MIC_CONFLICT
- PAUSED_THERMAL
- DEVICE_DISCONNECTED
- BASIC_FALLBACK
- ERROR

Avoid Boolean-state spaghetti.

---

## Startup fade

Every activation/resume must use a short smooth fade-in.

---

## Output safety

Even before DSP is implemented, include a hard digital limiter.

Never allow malformed PCM or uncontrolled gain to hit output.

---

## Validation

Verify using a physical Android device:

```text
Phone microphone → headphones
```

Speech must be heard live.

Also verify:

- screen locking;
- foreground notification;
- stopping service;
- no recording files created.

---

# PHASE 5 — AUDIO DEVICE ROUTING

## Objective

Implement microphone and output selection.

## Inputs

Support where Android exposes them:

- Phone microphone
- Wired headset microphone
- USB microphone
- Bluetooth microphone
- Other recognized inputs

Default:

**Automatic**

Make Phone Microphone an easy explicit choice.

---

## Outputs

Support where available:

- wired headphones;
- USB-C headphones;
- USB audio;
- Bluetooth earbuds;
- Bluetooth headphones;
- compatible Android hearing devices;
- phone speaker.

Headphones are preferred, but **phone speaker is allowed**.

---

## Independent selectors

Home screen contains:

**Microphone**

and:

**Audio Output**

Attempt separate selection where Android allows it.

Do not fake routing.

If Android prevents a combination:

**This microphone/output combination is not supported by your device.**

Gracefully fall back.

Display the **actual resulting route**, not merely what was requested.

---

## Remote microphone scenario

Explicitly support:

```text
Phone placed near speakers
        ↓
Phone microphone
        ↓
Shrobon processing
        ↓
Bluetooth earbuds worn by listener
```

This is a major Shrobon use case.

---

## Per-device preferences

Remember appropriate:

- volume;
- balance;
- booster preferences;

per output device where practical.

Never automatically transfer a high-gain headphone profile to the phone speaker.

---

## Device disconnection

If selected headphones disconnect:

1. stop the hearing feed immediately;
2. do not automatically blast through speaker;
3. show:

**Hearing Assistance stopped — audio device disconnected.**

---

## One earbud

If one earbud becomes unavailable, continue through the valid remaining output where possible.

---

## Bluetooth latency notice

Show once per relevant device when useful:

**Your current audio device may have noticeable delay. Hearing enhancement will still work.**

Button:

**Got it**

Do not constantly repeat it.

---

# PHASE 6 — CORE DSP AND HEARING PROCESSING

## Objective

Build a useful hearing-assistance pipeline before neural enhancement.

Implement:

```text
Input
 ↓
Speech EQ
 ↓
Automatic gain
 ↓
Compression
 ↓
Left/right adjustment
 ↓
Hearing volume
 ↓
Limiter
 ↓
Output
```

---

## Automatic speech EQ

Default:

**ON**

Prioritize speech intelligibility.

Do not simply boost treble excessively.

---

## Dynamic range compression

Goals:

- quiet speech becomes louder;
- normal conversation stays clear;
- loud speech does not become painfully louder;
- sudden peaks are controlled.

Implement reasonable:

- threshold;
- ratio;
- attack;
- release;
- makeup gain;

with conservative defaults.

Avoid audible pumping.

---

## Left/right controls

V1 requires:

- left volume;
- right volume;
- balance.

No audiogram system yet.

---

## Hard limiter

This cannot be disabled.

It remains active even in Advanced mode and Raw A/B mode.

Sanitize:

- NaN;
- Infinity;
- clipping;
- invalid model values.

---

# PHASE 7 — VOLUME BOOSTER AND SPEAKER SAFETY

## Objective

Add controlled high-gain functionality.

## Volume Booster

Location:

**Settings → Audio → Volume Booster**

Default:

**OFF**

Before enabling, allow a preview.

Preview sentence:

> “This is a preview of your hearing volume.”

Start at a low level.

Use large −/+ controls.

---

## Recommended gain

Provide a conservative normal maximum.

Do not claim a specific dB SPL is universally safe because Shrobon cannot know:

- headphone sensitivity;
- impedance;
- hardware amplification;
- fit;
- Bluetooth processing.

---

## Extended Gain

Location:

**Settings → Advanced → Extended Gain**

Default:

**OFF**

Require warning:

**Higher volume can damage your hearing and may damage headphones or speakers. Use the lowest level that allows you to hear comfortably.**

Actions:

- Cancel
- I Understand

Extended Gain still has:

- finite gain maximum;
- hard limiter;
- startup fade;
- numeric sanity checks.

Never implement unlimited amplification.

---

## Speaker feedback protection

Phone speaker remains a valid output.

When used:

- reduce default gain;
- use Acoustic Echo Canceler where available and beneficial;
- monitor for runaway feedback;
- reduce/mute rapidly when feedback is detected.

Message:

**Feedback detected. Move the phone farther away or lower the hearing volume.**

Never wait for the user while sustained feedback continues.

---

# PHASE 8 — OFFLINE AI SPEECH ENHANCEMENT

## Objective

Research, benchmark, select, and integrate the realtime AI noise-reduction model.

Do not choose a model purely because it has the highest desktop benchmark.

Candidate families can include:

- RNNoise
- DTLN
- DeepFilterNet / lightweight variant
- another suitable open-source realtime model

---

## Requirements

Model must be:

- fully offline;
- realtime/streaming;
- lightweight enough for Android;
- compatible with ARM/mobile;
- permissively licensed;
- distributable with the project;
- suitable for live speech enhancement.

Check licenses for:

- source code;
- pretrained weights;
- runtime.

Prefer:

- MIT
- BSD
- Apache-2.0
- similarly permissive licensing.

---

## Evaluation

Create:

`docs/MODEL_EVALUATION.md`

Use a table like:

| Model | License | Size | Android Integration | Latency | Compute | Quality | Result |
|---|---|---:|---|---|---|---|---|

Never fabricate benchmark values.

If not measured:

**Not measured**

---

## AI pipeline

Integrate the selected model into:

```text
Microphone
 ↓
Input conditioning
 ↓
AI Noise Reduction / Speech Enhancement
 ↓
Speech EQ
 ↓
Compression / Gain
 ↓
Limiter
 ↓
Output
```

Use short streaming frames.

Never buffer full sentences.

---

## Automatic processing

Ordinary users see:

**Automatic Speech Enhancement**

They do not choose:

- model;
- thread count;
- CPU/GPU;
- quality level;
- delegate.

Shrobon chooses automatically.

---

## Low-end devices

If the best model cannot maintain realtime:

automatically select:

- lighter inference;
- fewer optional DSP stages;
- fallback processing.

If AI cannot operate:

continue with the DSP pipeline and show subtle:

**Basic enhancement active**

Do not make the application useless.

---

## Noise reduction

Default:

**Automatic**

Advanced mode may expose:

**Noise Reduction Strength**

Manual slider:

**Gentle ←→ Strong**

Only if the model genuinely supports meaningful control.

Do not create fake sliders.

---

## Speech objective

Primary objective:

**all nearby human speech**

not one identified speaker.

Speech enhancement should be language-independent.

Do not perform speech recognition.

---

# PHASE 9 — ANDROID INTERRUPTION AND LIFECYCLE HANDLING

## Objective

Make Shrobon behave predictably during ordinary smartphone use.

---

## Media playback

When YouTube, Spotify, TikTok, games, etc. take appropriate audio focus:

pause Shrobon.

When media finishes:

resume only if Shrobon was previously active.

Apply fade-in.

---

## Calls

During:

- phone calls;
- WhatsApp calls;
- Messenger calls;
- similar communication sessions;

pause environmental hearing assistance.

Resume afterward only if it had previously been ON.

---

## Microphone conflicts

If another app takes microphone access:

show:

**Paused while microphone is in use**

Resume when possible.

Do not assume all apps can capture simultaneously.

---

## Battery Saver

When enabled:

reduce optional processing complexity if useful.

Preserve core hearing assistance.

---

## Thermal state

Minor thermal/performance issues:

degrade processing gracefully.

If genuinely excessive:

pause and display:

**Your phone is too warm. Hearing assistance has been paused until it cools down.**

---

## Reboot

After phone reboot:

Shrobon remains OFF.

Never automatically begin microphone capture at boot.

---

## Optional device auto-start

Setting:

**Start hearing assistance when my audio device connects**

Default:

**OFF**

Normal behavior:

device connects → Shrobon becomes ready → user taps ON.

---

# PHASE 10 — ADVANCED SETTINGS

## Objective

Complete expert controls without complicating normal use.

Advanced controls only appear after:

**Enable Advanced Settings**

Available settings may include:

### AI Noise Reduction

- Automatic
- Manual slider

### Voice Focus

- Wide
- Front
- Focused

Default:

**Wide**

Only implement directional modes when microphone hardware actually permits meaningful directional processing.

If unsupported:

fall back to Wide.

### Automatic Speech EQ

Default ON.

### Manual EQ

Advanced-only.

Potential:

- Bass
- Voice Clarity
- Treble
- multiband EQ

### Extended Gain

As defined previously.

### Import / Export Settings

Export local configuration to JSON.

Never export audio.

---

# PHASE 11 — DIAGNOSTICS AND UNIVERSITY DEMO FEATURES

## Objective

Create tools useful for debugging and presentation.

Location:

**Settings → Advanced → Diagnostics**

Display useful items such as:

- Actual microphone
- Actual output
- AI enhancement status
- Selected model
- sample rate
- fallback status
- estimated internal latency where reliable
- audio underruns/errors
- thermal state
- active effects

Do not create an unnecessarily elaborate CPU/RAM dashboard.

---

## Microphone test

Add:

**Microphone Test**

Text:

**Speak normally**

Display a live level meter.

Do not record audio.

---

## Raw vs Enhanced

Provide:

**Audio Comparison**

Options:

- Raw
- Enhanced

This is for demonstrating how the processing improves speech.

Switch using a short crossfade to avoid clicks.

Raw mode still passes through:

- protection limiter;
- necessary output safety controls.

No audio recording.

---

# PHASE 12 — POLISH, LICENSING AND DOCUMENTATION

## Objective

Make the repository university/GitHub ready.

---

## README.md

Include:

# Shrobon

## What It Does

## Motivation

## Features

## How It Works

Diagram:

```text
Microphone
   ↓
Realtime Input
   ↓
AI Noise Reduction
   ↓
Speech Enhancement EQ
   ↓
Compression / Gain
   ↓
Safety Limiter
   ↓
Earphones / Headphones / Speaker
```

## Offline Privacy

## Android Architecture

## AI Model

## Building Shrobon

## Running on a Phone

## Supported Audio Devices

## Android Limitations

## Safety Notes

## University Project

## Developer

**Mahmud Darwish — Bangladesh**

**Made in Bangladesh**

## License

---

## Architecture document

Create:

`docs/ARCHITECTURE.md`

Explain:

- Compose UI
- DataStore
- foreground service
- device routing
- native engine
- DSP
- AI model
- state machine

Use diagrams where helpful.

---

## Licenses

Create:

- `LICENSE`
- `THIRD_PARTY_LICENSES.md`

Verify actual licenses.

Do not invent attribution.

---

## Prototype notice

About page should include:

**Shrobon is an experimental university hearing-assistance prototype and is not a certified medical device. It does not replace professional hearing assessment or prescribed hearing care.**

Do not display this constantly on the home screen.

---

# PHASE 13 — TESTING

## Test scenarios

Evaluate:

1. Quiet conversation
2. Fan noise
3. Air-conditioner noise
4. TV in background
5. Multiple speakers
6. Traffic
7. Café/crowd noise
8. Distant speaker
9. Quiet speaker
10. Sudden loud noise
11. Wired headphones
12. Bluetooth earbuds
13. Bluetooth headphones
14. USB-C audio
15. Phone speaker
16. Phone microphone → Bluetooth earbuds
17. Headset microphone
18. Locked screen
19. Background app
20. Phone call
21. VoIP call
22. Media playback
23. Microphone conflict
24. Headphone disconnection
25. One earbud removed
26. Battery Saver
27. Elevated thermal state
28. AI failure
29. Slow AI inference
30. Large text
31. TalkBack
32. Dark mode
33. High contrast
34. Arabic RTL
35. Airplane mode

---

## Unit tests

Prioritize meaningful tests:

- gain calculations;
- balance;
- limiter;
- compressor;
- state machine;
- settings serialization;
- device selection;
- ViewModel state.

Do not create useless mocks just to inflate test count.

---

## Safety tests

Explicitly test:

- startup after previously high volume;
- output-device switching;
- high gain → speaker;
- feedback;
- sudden microphone impulse;
- NaN model output;
- AI crash;
- output disconnect;
- Extended Gain;
- Raw/Enhanced switching;
- interruption/resume behavior.

---

# PHASE 14 — FINAL BUILD AND APK

## Objective

Produce the final demonstrable V1.

Run at minimum:

```bash
./gradlew clean
./gradlew test
./gradlew assembleDebug
```

Fix:

- Kotlin compilation;
- Compose errors;
- manifest errors;
- resource errors;
- JNI problems;
- CMake errors;
- missing native libraries;
- dependency conflicts.

Generate a working APK when the environment contains the Android SDK.

Do not claim an APK exists unless it was actually generated.

Record its location.

---

# PHASE 15 — UNIVERSITY PRESENTATION MATERIAL

Create:

`docs/PRESENTATION.md`

Use approximately 8 slides.

## Slide 1 — Shrobon

Offline AI-powered hearing assistance.

## Slide 2 — The Problem

Difficulty understanding speech in everyday environments.

## Slide 3 — Core Idea

Phone microphone → realtime processing → headphones.

## Slide 4 — AI Speech Enhancement

Explain neural noise suppression without excessive mathematics.

## Slide 5 — DSP Pipeline

Explain:

- EQ
- automatic gain
- compression
- limiter
- feedback protection

## Slide 6 — Android Architecture

Explain:

- Compose
- service
- Oboe/native engine
- AI model
- routing

## Slide 7 — Privacy and Accessibility

Explain:

- fully local;
- no recording;
- no telemetry;
- large readable controls;
- localization.

## Slide 8 — Live Demo

Demonstrate:

**Raw → Enhanced**

and discuss results.

---

# FINAL V1 NON-GOALS

Do not add unless explicitly requested later:

- hearing test;
- audiogram;
- medical diagnosis;
- transcription;
- captions;
- recording;
- accounts;
- cloud sync;
- cloud AI;
- smartwatch support;
- environmental alarm classification;
- subscriptions;
- ads;
- social features.

---

# FINAL ACCEPTANCE TEST

A nontechnical person should be able to:

1. Connect earphones.
2. Open Shrobon.
3. Tap **HEARING ASSISTANCE** once.
4. Hear nearby speech more clearly.

Nothing else should be necessary.

An advanced user may optionally change:

- microphone;
- output;
- balance;
- noise reduction;
- EQ;
- Voice Focus;
- Volume Booster;
- Extended Gain;
- accessibility;
- language.

---

# FINAL PRINCIPLE

Before adding complexity, ask:

> Does this meaningfully improve speech understanding without making Shrobon harder to use?

If not, it probably does not belong in V1.