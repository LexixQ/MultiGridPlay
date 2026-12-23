# MultiGridPlay

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](../../README.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](README.md)

[![CI](https://github.com/LexixQ/MultiGridPlay/actions/workflows/ci.yml/badge.svg)](https://github.com/LexixQ/MultiGridPlay/actions/workflows/ci.yml)
[![Lisans: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](../../LICENSE)
[![Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84.svg)](https://developer.android.com/)
[![Tamamen Çevrimdışı](https://img.shields.io/badge/A%C4%9F-100%25%20%C3%87evrimd%C4%B1%C5%9F%C4%B1-22C55E.svg)](#gizlilik-ve-mimari)

**Android'de 1, 2, 3, 4, 6 veya 9 yerel videoyu sesleri aynı anda karışarak oynatın — tamamen çevrimdışı, reklamsız ve açık kaynak.**

Yerleşik çoklu ses (Multi Sound) özelliği sunmayan Android cihazlar (örneğin **Nothing OS**, Google Pixel ve stok AOSP tabanlı ROM'lar) için geliştirilmiştir; Android 8.0'dan Android 15 ve üzerine kadar sorunsuz çalışır.

---

## Ekran Görüntüleri

<p align="center">
  <img src="../screenshots/01-dual-controls.png" alt="Bölme başına kontrollerle ikili görünüm" width="220" />
  <img src="../screenshots/02-triple-asymmetric-focus.png" alt="Üçlü asimetrik 1+2 odaklı düzen" width="220" />
  <img src="../screenshots/03-quad-grid.png" alt="Sürüklenebilir ayırıcılı 2x2 dörtlü ızgara" width="220" />
</p>
<p align="center">
  <em>Bölme başına kontrollerle ikili görünüm &bull; Üçlü asimetrik odak (1+2) &bull; 2&times;2 dörtlü ızgara</em>
</p>

<p align="center">
  <img src="../screenshots/04-triple-landscape.png" alt="Yatay modda yan yana üçlü görünüm" width="668" />
</p>
<p align="center">
  <em>Yatay modda sürüklenebilir ayırıcılarla yan yana üçlü görünüm</em>
</p>

---

## Neden MultiGridPlay?

Stok Android ve Nothing OS'ta ikinci bir video başlatıldığında Android'in **Audio Focus (Ses Odağı)** politikası devreye girer ve ilk videoyu otomatik olarak duraklatır ya da sesini keser. Android 15 ile birlikte eski `appops TAKE_AUDIO_FOCUS` geçici çözümleri de `AudioService` sertleştirmesi yüzünden güvenilmez hale gelmiştir.

**MultiGridPlay**, bu sorunu tek bir hafif uygulama içinde doğal olarak çözer:
- Her bölme kendi bağımsız **Jetpack Media3 (ExoPlayer)** örneğini `handleAudioFocus = false` ile çalıştırır; böylece Android'in `AudioFlinger` ses karıştırıcısı 9 videoya kadar sesi birbirini kesmeden aynı anda oynatır.
- Videolar yalnızca Android'in **Storage Access Framework** (`OpenDocument` / `OpenMultipleDocuments`) sistem dosya seçicisiyle açılır; internet izni veya geniş galeri tarama izni kullanılmaz.

---

## Özellikler (`v0.2.2`)

- **Esnek, Asimetrik, Geniş Izgara ve Karşılaştırma Modları (`1` / `2` / `3` / `4` / `6` / `9`):**
  - `1` — Tek tam ekran bölme
  - `2` — İkili bölme (üst-alt veya yan-yana)
  - `3` — Üçlü eşit bölme **veya** asimetrik **1 büyük + 2 küçük** odaklı düzen
  - `4` — 2×2 dörtlü ızgara **veya** asimetrik **1 büyük + 3 küçük** odaklı düzen
  - `6` — 2×3 dikey / 3×2 yatay ızgara (ekran döndürmeye otomatik uyumlu)
  - `9` — Tablet ve güçlü cihazlar için 3×3 dokuzlu ızgara
  - **Perde Karşılaştırma Modu (Split-Wipe):** Bölme 1 ve Bölme 2'yi üst üste bindirip sürüklenebilir dikey perdeyle piksel piksel öncesi/sonrası kıyaslama.
  - Tüm düzenlerde canlı **sürüklenebilir bölme ayırıcıları** (çift dokunmayla sıfırlama) ve **kesintisiz bölme takası** (`⇄` veya uzun basma) çalışır.
- **Bölme Başına Bağımsız Görüntü, Ses ve Oynatma Listesi Kontrolleri (videoya dokunarak aç/kapat):**
  - Oynat / Duraklat, zaman çubuğu, **kare kare ilerleme** (`-1f` / `+1f`) ve **A–B aralığı döngüsü**
  - **Ayarlanabilir çift dokunma jestleri** (`±5s` / `±10s` / `±15s`), **parmakla yakınlaştırma (`1x`–`4x`) ve kaydırma**, **90° döndürme** ve **yatay/dikey ayna çevirme**
  - Bağımsız ses sürgüsü (`%0`–`%200`, `+12 dB` yazılımsal **Ses Yükseltici**), **Bölme Başına Stereo L/R Denge / Yönlendirme** (kulaklıkta sol/sağ kulağa bağımsız ses yönlendirme), Sessiz hafızası, **tek tık Ses Odaklama (`🎧`)**, **isteğe bağlı Akıllı Ses Önceliği (Audio Ducking)**, **çoklu ses izi seçimi** ve **canlı `±ms` ses senkron gecikmesi** (`-2000ms`..`+2000ms`)
  - **Bölme başına oynatma listesi** (otomatik sonraki video, karışık/shuffle, önceki/sonraki ve kuyruk yönetimi)
  - **Bölme başına altyazı (`CC`):** ayarlanabilir yazı boyutuyla gömülü izler veya harici `.srt`, `.ass`, `.ssa`, `.vtt`, `.ttml` dosyaları
  - Döngü tuşu, genişletilmiş hız aralığı (`0.25x`–`4x`), Sığdır/Doldur, Solo tam ekran, değiştir ve kapat
- **Özelleştirilebilir Üst Çubuk, `⋯ Araçlar` Menüsü ve Toplu Çubuk:**
  - Sadeleştirilmiş üst çubuk, tek noktada **`⋯ Araçlar` menüsü** ve **Ayarlar** içinden kısayol sabitleme ile **üst çubuk düğme sırasını özelleştirme** (`▲` / `▼` ve varsayılana sıfırlama)
  - Çoklu video seçici, **Klasörden Otomatik Doldurma** (`OpenDocumentTree` sıralı/karışık) ve **Android Paylaş menüsü desteği** (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
  - Hepsini Oynat, Hepsini Duraklat, Hepsini Başa Sar (`00:00`), **Ana Sustur ve Ana Ses Çubuğu (`%0`–`%100`)**, **Toplu Hız Eşitleme (`0.25x`–`4x`)**
  - Açılır/kapanır **Toplu Zaman Çubuğu** (`±5s` / `±10s`), **Çoklu Kamera Ofset Kilidi** (`±0.2s` / `±1s`) ve **Zaman İşaretleri (Bookmarks)**
  - **Uyku Zamanlayıcı** (`15` / `30` / `45` / `60 dk` veya özel süre), canlı geri sayım rozeti ve son **10 saniyede yumuşak ses kısılması**, ayrıca **Uygulama İçi Ekran Yönü Kilidi** (`Otomatik` / `Dikey` / `Yatay`)
  - **Son Oturumu Otomatik Geri Yükleme ve Kaldığı Yerden Devam**, **Çevrimdışı Yedekle / Geri Yükle** (ayarlar, üst çubuk düzeni, zaman işaretleri, kaldığı konumlar ve son oturum SAF dosyasına aktarılır), **Dokunma Kilidi**, **isteğe bağlı Kulaklık Kopunca Duraklatma ve Medya Tuşları**, **isteğe bağlı Arka Plan Sesi**, **çevrimdışı kolaj MP4 dışa aktarma** ve **Uygulama İçi Ayarlar** (Nothing Kırmızı, Monokrom, Mavi, Zümrüt, Material You canlı tema vurguları)
- **Performans, Katlanabilir Cihazlar, Klavye ve 8 Uygulama Dili:** R8 kod/kaynak küçültme, gizli duraklatılmış bölmeler için güvenli `onTrimMemory` bellek koruması, katlanabilir ekran menteşe hizalamalı bölme (`Jetpack WindowManager`), donanım klavye/D-Pad kısayolları, otomatik donanım→yazılım çözücü geçişi, F-Droid / IzzyOnDroid Fastlane meta verileri ve **8 uygulama arayüz dili** (İngilizce, Türkçe, Almanca, İspanyolca, Fransızca, Rusça, Brezilya Portekizcesi, Japonca — Android 13+ uygulama bazlı dil seçici desteğiyle).

---

## Gizlilik ve Mimari

MultiGridPlay en az izin ve **tamamen çevrimdışı** tasarım ilkesiyle geliştirilmiştir:

- **`INTERNET` izni yok:** Manifest birleştirme aşamasında açıkça kaldırılmıştır ve her commit'te CI üzerinde `aapt2 dump permissions` ile doğrulanır.
- **Yalnızca seçili dosyalara erişim:** Geniş depolama/galeri izni istemek yerine Android'in kendi sistem dosya seçicisini kullanır.
- **Reklam, takipçi ve bulut yedeği yok:** `android:allowBackup="false"` etkindir; Release APK'larından Google Play bağımlılık bloğu (`dependenciesInfo`) ve VCS meta verileri (`vcsInfo`) çıkarılmıştır.
- **Tekrarlanabilir CI Sürümleri:** İmzalı Release APK'ları GitHub Actions üzerinde sıfırdan derlenir; her sürüm `SHA256SUMS.txt` ve canlı `aapt2` izin çıktısıyla birlikte yayınlanır.

`aapt2 dump permissions` beklenen çıktısı:
```text
package: dev.lexix.multigridplay
uses-permission: name='android.permission.FOREGROUND_SERVICE'
uses-permission: name='android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK'
uses-permission: name='android.permission.ACCESS_NETWORK_STATE'
permission: dev.lexix.multigridplay.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
uses-permission: name='dev.lexix.multigridplay.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
```
*(Not: `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` yalnızca Arka Plan Sesi seçeneğini kendiniz açtığınızda kullanılır; `ACCESS_NETWORK_STATE`, AndroidX Media3'ün bant genişliği izleyicisi tarafından eklenir ve `INTERNET` izni olmadan soket açamaz veya veri gönderemez; `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` ise AndroidX'in dahili imza-düzeyi yerel yayın iznidir.)*

---

## İndirme ve Kurulum

1. En güncel imzalı APK'yı [**GitHub Releases**](https://github.com/LexixQ/MultiGridPlay/releases) sayfasından indirin.
2. İsterseniz sürüm ekindeki `SHA256SUMS.txt` ile dosya bütünlüğünü doğrulayın.
3. Android 8.0+ cihazınıza kurun — veya **Obtainium** uygulamasına `https://github.com/LexixQ/MultiGridPlay` adresini ekleyerek güncellemeleri otomatik takip edin.

---

## Kaynak Koddan Derleme

### Gereksinimler
- JDK 21 (veya JDK 17+)
- Android SDK Platform 35 (`compileSdk = 35`, `minSdk = 26`)

### Komutlar
```bash
# Birim testlerini çalıştır
./gradlew testDebugUnitTest

# Android Lint denetimini çalıştır
./gradlew lintDebug

# Debug APK derle
./gradlew assembleDebug
```

İmzalı release derlemesi için imzalama bilgilerini ortam değişkenleri (`SIGNING_STORE_FILE`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`) veya git'te takip edilmeyen `.local-keystore/keystore.properties` dosyası ile verip şunu çalıştırın:
```bash
./gradlew assembleRelease
```

---

## Dokümantasyon

- [**Yol Haritası (Roadmap)**](ROADMAP.md) — Planlanan sürümler ve gelecek özellikler
- [**Değişiklik Günlüğü (Changelog)**](CHANGELOG.md) — Sürüm geçmişi
- [**Katkı Rehberi (Contributing)**](CONTRIBUTING.md) — Geliştirme süreci ve kurallar
- [**Güvenlik Politikası (Security)**](SECURITY.md) — Gizlilik modeli ve güvenlik bildirimi

---

## Lisans

Telif Hakkı (C) 2026 **Lexix**.

MultiGridPlay, **GNU Genel Kamu Lisansı v3.0 (GPLv3)** altında özgür yazılımdır. Tam metin için [LICENSE](../../LICENSE) dosyasına bakın.
