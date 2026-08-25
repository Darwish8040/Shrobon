# Shrobon (청각 지원)

> **실시간, 100% 오프라인 AI 청각 지원 Android 앱**  
> 개발자: **Mahmud Darwish**, 🇧🇩 **방글라데시**.

---

### 🌐 다른 언어로 읽기 (Readme in other languages)
[ 🇺🇸 English ](README.md) • [ 🇧🇩 বাংলা ](README_bn.md) • [ 🇮🇳 हिन्दी ](README_hi.md) • [ 🇨🇳 简体中文 ](README_zh-CN.md) • [ 🇹🇼 繁體中文 ](README_zh-TW.md) • [ 🇮🇹 Italiano ](README_it.md) • [ 🇪🇸 Español ](README_es.md) • [ 🇸🇦 العربية ](README_ar.md) • [ 🇹🇷 Türkçe ](README_tr.md) • [ 🇿🇦 Afrikaans ](README_af.md) • [ 🇯🇵 日本語 ](README_ja.md) • [ 🇰🇷 한국어 ](README_ko.md) • [ 🇷🇺 Русский ](README_ru.md)

---

## 🌟 개요

**Shrobon**은 청각에 불편함을 겪는 분들이 일상 대화를 더욱 선명하고 크며 명확하게 들을 수 있도록 개발된 100% 오프라인 Android 청각 지원 애플리케이션입니다.

클라우드 의존성 없이 기기 자체에서 초저지연 디지털 신호 처리(DSP) 및 딥러닝 음성 향상을 수행합니다.

---

## ✨ 주요 기능

- 🧠 **온디바이스 신경망 음성 향상 (DeepFilterNet3)**  
  Tract 엔진을 통해 10ms 미만의 지연 시간으로 배경 소음을 제거하고 음성을 또렷하게 만듭니다.
- ⚡ **초저지연 네이티브 오디오 엔진**  
  C++ 및 Google Oboe (AAudio / OpenSL ES) 기반의 실시간 마이크-이어폰 스트리밍.
- 🎛️ **고급 노이즈 캔슬링 미세 조정**  
  소음 억제 하한선, 약 5m 거리의 작은 목소리 감도 증폭, 노이즈 게이트 및 음성 명료도 부스트 조절.
- 🛡️ **청각 안전 보호 및 필수 리미터**  
  비활성화할 수 없는 디지털 출력 리미터, 하울링(피드백) 방지 기능 및 안전 페이드인.
- 🔒 **완벽한 개인정보 보호 및 데이터 무단 수집 제로**  
  `INTERNET` 권한이 전혀 없습니다. 음성은 휘발성 RAM에서만 처리되고 즉시 파기되며 저장되거나 업로드되지 않습니다.
- 🎨 **모던 Material 3 인터페이스**  
  120 FPS 부드러운 전환을 지원하는 주간/야간 테마, 고대비 모드, 글꼴 크기 조절 및 RTL 언어 지원.
- 🌍 **12개 이상의 언어 지원**  
  한국어, 영어, 벵골어, 힌디어, 중국어(간체/번체), 이탈리아어, 스페인어, 아랍어, 튀르키예어, 아프리칸스어, 일본어, 러시아어.

---

## 🛠️ 빌드 및 설치

```bash
# Linux / macOS
./gradlew test assembleDebug

# Windows
.\gradlew.bat test assembleDebug
```

---

## 📜 라이선스 및 크레딧

Shrobon은 **Apache License 2.0**에 따라 배포됩니다.  
개발자: **Mahmud Darwish**, 🇧🇩 **방글라데시**.
