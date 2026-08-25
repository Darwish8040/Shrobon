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
- Before committing product changes, increment both `versionCode` and `versionName`.
  Use `0.0.1` for small fixes, `0.1.0` for substantial backward-compatible features,
  and `1.0.0` for breaking releases or major product milestones.
