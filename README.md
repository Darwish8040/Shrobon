# Shrobon (শ্রবণ)

> **Real-Time, 100% Offline AI Hearing Assistance for Android**  
> Engineered by **Mahmud Darwish** in 🇧🇩 **Bangladesh**.

---

### 🌐 Readme in other languages
[ 🇺🇸 English ](README.md) • [ 🇧🇩 বাংলা ](README_bn.md) • [ 🇮🇳 हिन्दी ](README_hi.md) • [ 🇨🇳 简体中文 ](README_zh-CN.md) • [ 🇹🇼 繁體中文 ](README_zh-TW.md) • [ 🇮🇹 Italiano ](README_it.md) • [ 🇪🇸 Español ](README_es.md) • [ 🇸🇦 العربية ](README_ar.md) • [ 🇹🇷 Türkçe ](README_tr.md) • [ 🇿🇦 Afrikaans ](README_af.md) • [ 🇯🇵 日本語 ](README_ja.md) • [ 🇰🇷 한국어 ](README_ko.md) • [ 🇷🇺 Русский ](README_ru.md)

---

## 🌟 Overview

**Shrobon** is an offline Android hearing-assistance application designed to make everyday conversations clearer, louder, and more intelligible for individuals with hearing impairment. 

Built with zero cloud dependencies, Shrobon executes all digital signal processing (DSP) and deep-learning speech enhancement directly on your device with ultra-low latency.

---

## ✨ Key Features

- 🧠 **On-Device Neural Speech Enhancement (DeepFilterNet3)**  
  Sub-10ms deep-learning noise suppression and speech clarity enhancement executing 100% offline via Tract neural runtime.
- ⚡ **Ultra-Low Latency Native Audio Engine**  
  Powered by C++ and Google Oboe (AAudio / OpenSL ES) for immediate full-duplex microphone-to-headphone streaming.
- 🎛️ **Advanced Noise Cancellation Tuning**  
  Real-time sliders for noise suppression floor, distant voice sensitivity (~5m capture pre-gain), noise gate threshold, and speech clarity boost.
- 🛡️ **Mandatory Hearing Safety & Limiter**  
  Equipped with a non-bypassable digital output limiter, runaway acoustic feedback (howling) suppression, and gradual activation fade-in.
- 🔒 **Absolute Privacy & Zero Telemetry**  
  No `INTERNET` permission declared in AndroidManifest. Audio buffers exist strictly in volatile RAM and are overwritten immediately after playback. No audio is ever recorded, cached, or uploaded.
- 🎨 **Adaptive Glassmorphic Material 3 Interface**  
  Dynamic Day and Night themes with 120 FPS hardware-accelerated transitions, high-contrast support, scalable text sizes, and native RTL support.
- 🌍 **Fully Localized in 12+ Languages**  
  Available in English, Bengali, Hindi, Simplified Chinese, Traditional Chinese, Italian, Spanish, Arabic, Turkish, Afrikaans, Japanese, Korean, and Russian.

---

## 🏗️ Architecture & Technology Stack

| Layer | Technologies |
|---|---|
| **User Interface** | Kotlin, Jetpack Compose, Material 3, Navigation Compose |
| **State & Persistence** | Kotlin Coroutines, StateFlow, Preferences DataStore |
| **Audio Pipeline** | Android Foreground Service, Android AudioFocus Manager, Bluetooth Headset Manager |
| **Native DSP** | C++17, Google Oboe, CMake, Android NDK |
| **Neural Inference** | DeepFilterNet3, Tract Neural Engine |

---

## 🔒 Privacy & Safety Principles

1. **Volatile RAM Processing Only**: Microphone audio is processed entirely in memory buffers. It is never written to disk, SQLite databases, or local flash storage.
2. **Zero Network Egress**: The application contains no network sockets, tracking SDKs, cloud analytics, or advertising libraries.
3. **Strict Permissions**: Only requests `RECORD_AUDIO` for physical microphone input and `BLUETOOTH_CONNECT` to read battery levels of connected hearing devices.
4. **Mandatory Output Limiter**: Output volume is strictly clamped to prevent accidental acoustic shock and hearing fatigue.

---

## 🛠️ Building & Installation

### Prerequisites
- Android Studio Ladybug (2024.2+) or later
- JDK 17 or JDK 21+
- Android SDK (API Level 24 minimum, API Level 36 target)
- Android NDK (r25+ or r27+) & CMake 3.22.1+

### Build Steps

Clone the repository and build the debug APK using Gradle:

```bash
# Linux / macOS
./gradlew test assembleDebug

# Windows (Command Prompt / PowerShell)
.\gradlew.bat test assembleDebug
```

The compiled APK will be located at:
```
app/build/outputs/apk/debug/app-debug.apk
```

---

## 📜 Open-Source Licenses & Credits

Shrobon is distributed under the **Apache License 2.0**.

Crafted with care by **Mahmud Darwish**  
Made in 🇧🇩 **Bangladesh**.
