# Shrobon Development Instructions

Shrobon is an offline Android hearing-assistance university project.

## Core rules

- App name: Shrobon
- Package: com.shrobon
- Use Kotlin, Jetpack Compose, Material 3, and Gradle Kotlin DSL.
- Use NDK/C++/Oboe where realtime audio benefits.
- No cloud AI.
- Keep all processing offline; add no analytics or telemetry.
- No recording microphone audio.
- Never upload microphone data.
- Do not add INTERNET permission unless explicitly justified.
- Prioritize speech intelligibility.
- Never remove or bypass the hard output limiter once it is introduced.
- Never fabricate performance measurements.
- Keep comments minimal and use section comments.
- Preserve Android accessibility: readable contrast, scalable text, meaningful labels,
  and controls that do not rely on color alone.
- Build with `./gradlew assembleDebug` after significant changes.
- Fix compilation errors before declaring a phase complete.
- Implement one requested phase at a time.

## Repository navigation

- Start with `.codesight/wiki/index.md` when present; read only relevant articles.
  Generated maps are navigation aids. Verify behavior against source code.
- `app/src/main/java/com/shrobon/`: Android application and activity entry points.
- `app/src/main/java/com/shrobon/ui/`: Compose screens, navigation, localization,
  reusable components, and theme.
- `app/src/main/java/com/shrobon/audio/`: foreground hearing service, session state,
  routing and safety policies, DSP configuration, and Kotlin JNI wrapper.
- `app/src/main/java/com/shrobon/data/`: settings models, output device profiles,
  and Preferences DataStore persistence.
- `app/src/main/cpp/NativeAudioEngine.cpp`: Oboe audio engine, native DSP, and JNI.
- `native/deepfilter-bridge/`: Rust DeepFilterNet bridge using the Tract runtime;
  its C interface is declared in `deepfilter_bridge.h`.
- `app/src/main/assets/`: bundled offline speech enhancement model.
- `app/src/test/`: JVM tests for audio policies, configuration, device profiles,
  and model asset integrity. `app/src/androidTest/`: device instrumentation tests.
- `docs/`: implementation phases, UI specifications, and model evaluation notes.
  Consult the document relevant to the requested phase.
- `docs/update-logs.md`: cumulative change history, version changes, and verification
  results. Read the latest entry before starting a change iteration.

## Build and verification

Use the checked-in Gradle wrapper from the repository root. On Windows PowerShell:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

On Linux or macOS:

```sh
./gradlew testDebugUnitTest assembleDebug
```

- The Gradle daemon toolchain is JDK 21. Android configuration currently pins
  compile SDK 36.1, target SDK 36, minimum SDK 24, NDK 26.1.10909125,
  and CMake 3.22.1. Check `app/build.gradle.kts` before changing tooling.
- Dependency and plugin versions live in `gradle/libs.versions.toml`.
- Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.
- Run relevant existing JVM tests for changes to audio policies or settings.
  Use `lintDebug` for Android lint and `connectedDebugAndroidTest` when device
  instrumentation is needed; the latter requires an emulator or connected device.
- Documentation-only edits do not require an Android build. Report exactly which
  checks ran and any tooling failures; never imply a skipped check passed.
- When an iteration changes version metadata, run `assembleDebug` to verify the
  resulting APK, even if the other edits are documentation-only.

## Update logs and versioning

- Update `docs/update-logs.md` for every completed change iteration, including
  follow-up fixes and documentation changes. Add a dated entry at the top; preserve
  previous entries. Record the changes, versionName/versionCode, checks actually
  run, their results, and any remaining verification gaps.
- Bump `versionName` in `app/build.gradle.kts` once per completed iteration according
  to its overall scope:
  - Small fixes, polish, or documentation: increase the patch component by 1
    (`+0.0.1`, for example `0.9.5` to `0.9.6`).
  - Moderate features or improvements: increase the middle component by 1 and reset
    the patch component (`+0.1.0`, for example `0.9.6` to `0.10.0`).
  - Major changes or substantial redesigns: increase the middle component by 5 and
    reset the patch component (`+0.5.0`, for example `0.9.6` to `0.14.0`).
  - A full release milestone or breaking overhaul: increase the first component by
    1 and reset the remaining components (for example `0.14.2` to `1.0.0`).
- Treat versions as three integer components, not decimal numbers. Use the largest
  applicable scope when an iteration contains several changes, and explain the
  chosen increment in the log.
- Increase Android `versionCode` by at least 1 with every versionName bump. Keep it
  strictly increasing so the new APK can update an existing installation.
- Keep the version metadata and the iteration's log entry synchronized. Do not
  rewrite historical artifact versions, hashes, or verification results.

## Native speech enhancement setup

CMake imports `app/src/main/jniLibs/<ABI>/libshrobon_deepfilter.so`. These generated
libraries are ignored by Git, so a fresh checkout may need to build them first.
Install Rust, rustup, and cargo-ndk, then run from Windows PowerShell:

```powershell
.\scripts\build-deepfilter-android.ps1 -NdkPath '<Android SDK>\ndk\26.1.10909125'
```

The script builds armeabi-v7a, arm64-v8a, x86, and x86_64 with the locked Cargo
resolution. It also accepts `ANDROID_NDK_HOME`, or derives the pinned NDK path
from `ANDROID_HOME` when `-NdkPath` is omitted. Rebuild the bridge after Rust
changes before assembling the APK. Keep the Rust C interface, C++ calls, and
Kotlin JNI declarations consistent when changing the native boundary.

## Change discipline

- Preserve the final hard limiter, feedback protection, and safe session/route
  transitions when modifying the audio pipeline.
- Keep microphone buffers in memory. Diagnostics must never persist audio.
- Preserve offline model loading. Model changes must include deliberate updates
  to the bundled model integrity test and supporting evaluation documentation.
- Keep real-time audio callbacks free of new blocking operations or allocations.
- Follow existing localization and theme patterns when editing UI; preserve RTL
  support and accessibility alongside the core rules above.
- Do not commit generated APKs, native libraries, build directories, local SDK
  paths, signing material, or secrets. Preserve unrelated working-tree changes.
