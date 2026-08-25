# Shrobon (聽力助手)

> **即時、100% 離線 Android 人工智慧聽力輔助應用程式**  
> 開發者：**Mahmud Darwish**，來自 🇧🇩 **孟加拉**。

---

### 🌐 其他語言說明文件 (Readme in other languages)
[ 🇺🇸 English ](README.md) • [ 🇧🇩 বাংলা ](README_bn.md) • [ 🇮🇳 हिन्दी ](README_hi.md) • [ 🇨🇳 简体中文 ](README_zh-CN.md) • [ 🇹🇼 繁體中文 ](README_zh-TW.md) • [ 🇮🇹 Italiano ](README_it.md) • [ 🇪🇸 Español ](README_es.md) • [ 🇸🇦 العربية ](README_ar.md) • [ 🇹🇷 Türkçe ](README_tr.md) • [ 🇿🇦 Afrikaans ](README_af.md) • [ 🇯🇵 日本語 ](README_ja.md) • [ 🇰🇷 한국어 ](README_ko.md) • [ 🇷🇺 Русский ](README_ru.md)

---

## 🌟 專案簡介

**Shrobon** 是一款完全離線運作的 Android 聽力輔助應用程式，專為聽障朋友設計，能讓日常對話更加清晰、響亮且易於理解。

Shrobon 不依賴任何雲端服務，在手機本機端以極低的延遲完成所有數位訊號處理（DSP）與深度學習語音增強運算。

---

## ✨ 核心特色

- 🧠 **裝置端神經網路語音增強 (DeepFilterNet3)**  
  透過 Tract 引擎在 10 毫秒以內完成深度學習降噪與人聲清晰化，完全離線處理。
- ⚡ **超低延遲原生音訊引擎**  
  採用 C++ 與 Google Oboe (AAudio / OpenSL ES) 建構的全雙工即時音訊串流。
- 🎛️ **進階降噪微調控制**  
  即時調整環境抑制底線、約 5 公尺遠距微弱語音前級增益、雜音閘門閾值及人聲增強補償。
- 🛡️ **強制聽力保護與輸出限幅器**  
  內建不可繞過的數位輸出硬體限幅器、音訊嘯叫抑制以及漸進式平滑淡入啟動。
- 🔒 **絕對隱私與零資料收集**  
  未宣告 `INTERNET` 網路權限。麥克風音訊僅在揮發性記憶體中即時流轉，播放後立即覆寫抹除，絕不錄製或上傳。
- 🎨 **自適應 Material 3 現代化介面**  
  支援日間/夜間模式 120 FPS 平滑過渡、高對比度顯示、字體縮放及原生 RTL 佈局。
- 🌍 **完整支援 12+ 種語言**  
  包含繁體中文、簡體中文、英文、孟加拉文、印地文、義大利文、西班牙文、阿拉伯文、土耳其文、南非荷蘭文、日文、韓文及俄文。

---

## 🛠️ 編譯與安裝

```bash
# Linux / macOS
./gradlew test assembleDebug

# Windows
.\gradlew.bat test assembleDebug
```

---

## 📜 開源授權與銘謝

Shrobon 採用 **Apache License 2.0** 授權條款。  
開發者：**Mahmud Darwish**，🇧🇩 **孟加拉**。
