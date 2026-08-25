# Shrobon

> **Assistenza acustica AI in tempo reale, 100% offline per Android**  
> Sviluppato da **Mahmud Darwish** in 🇧🇩 **Bangladesh**.

---

### 🌐 Leggi in altre lingue (Readme in other languages)
[ 🇺🇸 English ](README.md) • [ 🇧🇩 বাংলা ](README_bn.md) • [ 🇮🇳 हिन्दी ](README_hi.md) • [ 🇨🇳 简体中文 ](README_zh-CN.md) • [ 🇹🇼 繁體中文 ](README_zh-TW.md) • [ 🇮🇹 Italiano ](README_it.md) • [ 🇪🇸 Español ](README_es.md) • [ 🇸🇦 العربية ](README_ar.md) • [ 🇹🇷 Türkçe ](README_tr.md) • [ 🇿🇦 Afrikaans ](README_af.md) • [ 🇯🇵 日本語 ](README_ja.md) • [ 🇰🇷 한국어 ](README_ko.md) • [ 🇷🇺 Русский ](README_ru.md)

---

## 🌟 Panoramica

**Shrobon** è un\'applicazione di assistenza all\'udito per Android completamente offline, progettata per rendere le conversazioni quotidiane più chiare, forti e comprensibili per le persone con difficoltà uditive.

Senza alcuna dipendenza dal cloud, Shrobon elabora il segnale digitale (DSP) e la cancellazione del rumore tramite intelligenza artificiale direttamente sul dispositivo a bassissima latenza.

---

## ✨ Caratteristiche principali

- 🧠 **Miglioramento vocale neurale on-device (DeepFilterNet3)**  
  Soppressione del rumore e chiarezza della voce basate su deep learning in meno di 10 ms tramite motore Tract.
- ⚡ **Motore audio nativo a bassissima latenza**  
  Sviluppato in C++ con Google Oboe (AAudio / OpenSL ES) per uno streaming full-duplex immediato.
- 🎛️ **Regolazione avanzata della riduzione del rumore**  
  Slider in tempo reale per soglia di soppressione del rumore, sensibilità alla voce distante (~5 m), noise gate e guadagno vocale.
- 🛡️ **Protezione dell\'udito e limitatore obbligatorio**  
  Limitatore hardware digitale continuo, soppressione del feedback acustico (fischio) e dissolvenza iniziale protettiva.
- 🔒 **Privacy totale e zero telemetria**  
  Nessun permesso `INTERNET` richiesto. L\'audio risiede solo nella memoria RAM volatile e viene sovrascritto immediatamente.
- 🎨 **Interfaccia moderna Material 3**  
  Temi Giorno e Notte con transizioni fluide a 120 FPS, contrasto elevato, font scalabili e supporto RTL.
- 🌍 **Localizzato in oltre 12 lingue**  
  Italiano, Inglese, Bengalese, Hindi, Cinese, Spagnolo, Arabo, Turco, Afrikaans, Giapponese, Coreano e Russo.

---

## 🛠️ Compilazione e installazione

```bash
# Linux / macOS
./gradlew test assembleDebug

# Windows
.\gradlew.bat test assembleDebug
```

---

## 📜 Licenza e crediti

Shrobon è distribuito sotto licenza **Apache License 2.0**.  
Creato da **Mahmud Darwish**, 🇧🇩 **Bangladesh**.
