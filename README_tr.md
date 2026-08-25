# Shrobon

> **Android İçin Gerçek Zamanlı, %100 Çevrimdışı Yapay Zekâ İşitme Desteği**  
> Geliştirici: **Mahmud Darwish**, 🇧🇩 **Bangladeş**.

---

### 🌐 Diğer Dillerde Oku (Readme in other languages)
[ 🇺🇸 English ](README.md) • [ 🇧🇩 বাংলা ](README_bn.md) • [ 🇮🇳 हिन्दी ](README_hi.md) • [ 🇨🇳 简体中文 ](README_zh-CN.md) • [ 🇹🇼 繁體中文 ](README_zh-TW.md) • [ 🇮🇹 Italiano ](README_it.md) • [ 🇪🇸 Español ](README_es.md) • [ 🇸🇦 العربية ](README_ar.md) • [ 🇹🇷 Türkçe ](README_tr.md) • [ 🇿🇦 Afrikaans ](README_af.md) • [ 🇯🇵 日本語 ](README_ja.md) • [ 🇰🇷 한국어 ](README_ko.md) • [ 🇷🇺 Русский ](README_ru.md)

---

## 🌟 Genel Bakış

**Shrobon**, işitme güçlüğü çeken bireyler için günlük konuşmaları daha net, anlaşılır ve duyulabilir hale getirmek üzere tasarlanmış, tamamen çevrimdışı bir Android işitme destek uygulamasıdır.

Bulut bağımlılığı olmadan, tüm dijital sinyal işleme (DSP) ve derin öğrenme tabanlı konuşma netleştirme işlemlerini doğrudan cihazınızda ultra düşük gecikmeyle yürütür.

---

## ✨ Temel Özellikler

- 🧠 **Cihaz İçi Yapay Zekâ Konuşma İyileştirme (DeepFilterNet3)**  
  Tract motoru sayesinde 10 ms\'nin altında gecikmeyle ortam gürültüsünü giderir ve konuşmaları netleştirir.
- ⚡ **Ultra Düşük Gecikmeli Yerel Ses Motoru**  
  C++ ve Google Oboe (AAudio / OpenSL ES) ile mikrofondan kulaklığa anlık ses aktarımı.
- 🎛️ **Gelişmiş Gürültü Engelleme İnce Ayarı**  
  Gürültü baskılama tabanı, uzak ses hassasiyeti (~5 metre), gürültü kapısı (Noise Gate) ve konuşma netlik takviyesi ayarları.
- 🛡️ **İşitme Güvenliği ve Zorunlu Sınırlayıcı**  
  Devre dışı bırakılamayan donanımsal dijital sınırlayıcı, akustik geri besleme (yankı/ötme) engelleme ve yumuşak açılış geçişi.
- 🔒 **Tam Gizlilik ve Sıfır Veri Toplama**  
  `INTERNET` izni içermez. Ses verileri yalnızca geçici RAM bellekte işlenir; kaydedilmez ve asla sunuculara yüklenmez.
- 🎨 **Modern Material 3 Tasarımı**  
  120 FPS akıcı geçişli Gece ve Gündüz temaları, yüksek kontrast ve RTL desteği.
- 🌍 **12+ Dilde Tam Destek**  
  Türkçe, İngilizce, Bengalce, Hintçe, Çince, İtalyanca, İspanyolca, Arapça, Afrikanca, Japonca, Korece ve Rusça.

---

## 🛠️ Derleme ve Kurulum

```bash
# Linux / macOS
./gradlew test assembleDebug

# Windows
.\gradlew.bat test assembleDebug
```

---

## 📜 Lisans ve Teşekkür

Shrobon, **Apache License 2.0** kapsamında sunulmaktadır.  
Geliştirici: **Mahmud Darwish**, 🇧🇩 **Bangladeş**.
