# Shrobon

> **Asistencia auditiva con IA en tiempo real, 100% sin conexión para Android**  
> Desarrollado por **Mahmud Darwish** en 🇧🇩 **Bangladesh**.

---

### 🌐 Léelo en otros idiomas (Readme in other languages)
[ 🇺🇸 English ](README.md) • [ 🇧🇩 বাংলা ](README_bn.md) • [ 🇮🇳 हिन्दी ](README_hi.md) • [ 🇨🇳 简体中文 ](README_zh-CN.md) • [ 🇹🇼 繁體中文 ](README_zh-TW.md) • [ 🇮🇹 Italiano ](README_it.md) • [ 🇪🇸 Español ](README_es.md) • [ 🇸🇦 العربية ](README_ar.md) • [ 🇹🇷 Türkçe ](README_tr.md) • [ 🇿🇦 Afrikaans ](README_af.md) • [ 🇯🇵 日本語 ](README_ja.md) • [ 🇰🇷 한국어 ](README_ko.md) • [ 🇷🇺 Русский ](README_ru.md)

---

## 🌟 Descripción general

**Shrobon** es una aplicación de ayuda auditiva para Android totalmente fuera de línea, diseñada para hacer que las conversaciones cotidianas sean más claras, audibles y fáciles de entender para personas con pérdida auditiva.

Sin depender de la nube, Shrobon realiza todo el procesamiento digital de señales (DSP) y la mejora de voz mediante aprendizaje profundo directamente en el dispositivo con una latencia ultra baja.

---

## ✨ Características principales

- 🧠 **Mejora de voz neuronal en el dispositivo (DeepFilterNet3)**  
  Supresión de ruido y claridad de voz en menos de 10 ms mediante el motor neuronal Tract, 100% offline.
- ⚡ **Motor de audio nativo de ultra baja latencia**  
  Desarrollado en C++ con Google Oboe (AAudio / OpenSL ES) para transmisión inmediata de micrófono a auriculares.
- 🎛️ **Ajuste avanzado de cancelación de ruido**  
  Control en tiempo real del nivel de supresión de ruido, sensibilidad para voz distante (~5 m), umbral de puerta de ruido (Noise Gate) y realce de voz.
- 🛡️ **Protección auditiva y limitador obligatorio**  
  Limitador de salida digital no desactivable, supresión de retroalimentación acústica (acoples) e inicio suave con fundido.
- 🔒 **Privacidad absoluta y cero telemetría**  
  Sin permiso `INTERNET` en AndroidManifest. El audio solo se procesa en memoria RAM volátil y nunca se guarda ni se sube a internet.
- 🎨 **Interfaz adaptable Material 3**  
  Temas Claro y Oscuro con transiciones a 120 FPS, modo de alto contraste y compatibilidad con diseños RTL.
- 🌍 **Localizado en más de 12 idiomas**  
  Español, Inglés, Bengalí, Hindi, Chino, Italiano, Árabe, Turco, Afrikáans, Japonés, Coreano y Ruso.

---

## 🛠️ Compilación e instalación

```bash
# Linux / macOS
./gradlew test assembleDebug

# Windows
.\gradlew.bat test assembleDebug
```

---

## 📜 Licencia y créditos

Shrobon se distribuye bajo la licencia **Apache License 2.0**.  
Creado por **Mahmud Darwish**, 🇧🇩 **Bangladesh**.
