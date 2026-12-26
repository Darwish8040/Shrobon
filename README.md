<img src="shrobon-icon.png" width="80" alt="Shrobon app icon" align="left">

# Shrobon (শ্রবণ)

Offline hearing assistance for Android by Darwish.

<br clear="left">

Shrobon uses your phone’s microphone to pick up a conversation, reduce background noise and play the result through your headphones. Audio stays in memory. The app has no internet permission and never saves microphone recordings.

<p>
  <img src="docs/screenshots/home.png" width="47%" alt="Shrobon home screen with Nira selected in light mode">
  <img src="docs/screenshots/night.png" width="47%" alt="Shrobon home screen with Nira selected in dark mode">
</p>

## Nira

**The voice across the table should be louder than the room.**

Nira is Shrobon’s flagship custom noise cancellation model, built for low-latency listening and rich, natural speech. It softens the clatter of a busy café and brings quieter words forward as the conversation changes. You choose how much of the world around you stays in the mix.

All of it runs on your phone, even in airplane mode.

[Download Shrobon 1.0.0](https://github.com/Darwish8040/Shrobon/releases/download/v1.0.0/Shrobon-v1.0.0.apk) · [Release notes](docs/releases/1.0.0.md)

## Listening

Connect headphones, start at low volume and grant microphone access when prompted. Use **Noise reduction preference** to adjust the background sound, then set the listening volume. Both modes use feedback protection and a final output limiter.

- **Nira (Quality)** is the default on ARM64 devices running Android 10 or later.
- **GTCRN (Fast)** is the lighter option and runs on devices where Nira is unavailable.

## Build

Use JDK 21 and the Android SDK with platform 36.1, NDK 26.1.10909125 and CMake 3.22.1. Both models ship with the project.

```sh
./gradlew testDebugUnitTest assembleDebug
```

On Windows, run `.\gradlew.bat testDebugUnitTest assembleDebug`. The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. The app requires Android 7.0 or later.

## Translations

[বাংলা](docs/i18n/README_bn.md) · [हिन्दी](docs/i18n/README_hi.md) · [العربية](docs/i18n/README_ar.md) · [简体中文](docs/i18n/README_zh-CN.md) · [繁體中文](docs/i18n/README_zh-TW.md) · [日本語](docs/i18n/README_ja.md) · [한국어](docs/i18n/README_ko.md) · [Español](docs/i18n/README_es.md) · [Italiano](docs/i18n/README_it.md) · [Türkçe](docs/i18n/README_tr.md) · [Afrikaans](docs/i18n/README_af.md) · [Русский](docs/i18n/README_ru.md)

[MIT license](LICENSE) · [Third-party notices](THIRD_PARTY_LICENSES.md) · [Change history](docs/update-logs.md)
