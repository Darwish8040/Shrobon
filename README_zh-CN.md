# Shrobon (听力助手)

> **实时、100% 离线 Android 人工智能听力辅助应用**  
> 开发者：**Mahmud Darwish**，来自 🇧🇩 **孟加拉国**。

---

### 🌐 其他语言说明文档 (Readme in other languages)
[ 🇺🇸 English ](README.md) • [ 🇧🇩 বাংলা ](README_bn.md) • [ 🇮🇳 हिन्दी ](README_hi.md) • [ 🇨🇳 简体中文 ](README_zh-CN.md) • [ 🇹🇼 繁體中文 ](README_zh-TW.md) • [ 🇮🇹 Italiano ](README_it.md) • [ 🇪🇸 Español ](README_es.md) • [ 🇸🇦 العربية ](README_ar.md) • [ 🇹🇷 Türkçe ](README_tr.md) • [ 🇿🇦 Afrikaans ](README_af.md) • [ 🇯🇵 日本語 ](README_ja.md) • [ 🇰🇷 한국어 ](README_ko.md) • [ 🇷🇺 Русский ](README_ru.md)

---

## 🌟 项目简介

**Shrobon** 是一款完全离线运行的 Android 听力辅助应用，旨在帮助听障人士更加清晰、响亮、轻松地聆听日常对话。

Shrobon 不依赖任何云端服务，在手机本地以极低的延迟完成所有数字信号处理（DSP）与深度学习语音增强运算。

---

## ✨ 核心特性

- 🧠 **端侧神经语音增强 (DeepFilterNet3)**  
  基于 Tract 神经网络引擎，在 10 毫秒以内完成深度学习降噪与人声清晰化，完全离线运行。
- ⚡ **超低延迟原生音频引擎**  
  采用 C++ 与 Google Oboe (AAudio / OpenSL ES) 打造的全双工实时音频流传输。
- 🎛️ **高级降噪微调控制**  
  支持实时调整环境降噪底线、约 5 米远距离微弱语音拾取灵敏度、静音闸门阈值及人声补偿增益。
- 🛡️ **强制听力安全保护与限幅器**  
  内置不可绕过的硬件级数字输出限幅器、自激啸叫抑制和渐进式平滑淡入保护。
- 🔒 **绝对隐私保护与零数据收集**  
  未在 AndroidManifest 中申请 `INTERNET` 网络权限。麦克风音频仅在易失性内存中实时流转，播放后立即销毁，绝不保存或上传任何音频。
- 🎨 **自适应 Material 3 现代化界面**  
  支持日间/夜间模式 120 FPS 平滑过渡、高对比度显示模式、可缩放字体及原生 RTL 布局。
- 🌍 **支持 12+ 种主流语言**  
  内置英语、孟加拉语、印地语、简体中文、繁体中文、意大利语、西班牙语、阿拉伯语、土耳其语、南非荷兰语、日语、韩语及俄语。

---

## 🛠️ 编译与安装

```bash
# Linux / macOS
./gradlew test assembleDebug

# Windows
.\gradlew.bat test assembleDebug
```

生成安装包位置：
```
app/build/outputs/apk/debug/app-debug.apk
```

---

## 📜 开源许可与致谢

Shrobon 遵循 **Apache License 2.0** 开源许可协议。  
开发者：**Mahmud Darwish**，🇧🇩 **孟加拉国**。
