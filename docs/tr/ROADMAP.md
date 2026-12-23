# MultiGridPlay Yol Haritası

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](../../ROADMAP.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](ROADMAP.md)

MultiGridPlay küçük ve odaklı paketler halinde gelişir. Ara sürümler (`v0.1.1`, `v0.1.2`, ...) her seferinde birbiriyle uyumlu 3–4 iyileştirmeyi bir araya getirir; büyük özellik setleri biriktiğinde `v0.2.0` ve sonraki ana sürümlere geçilir.

Aşağıdaki tüm planlanan özellikler GitHub Issues ve Milestones üzerinden şeffaf şekilde takip edilir.

---

## `v0.2.2` — Stereo L/R Denge, Uyku Zamanlayıcı, Ekran Yönü Kilidi, Otomatik Oturum, R8, Çevrimdışı Yedek ve 8 Dil (Yayınlandı)
- [x] `VolumeBoostAudioProcessor` içinde bölme başına **Stereo L/R Denge / Yönlendirme** (`L` / `C` / `R` kısayolları + sürgü)
- [x] Canlı geri sayım rozetli ve son **10 saniyede yumuşak ses kısılmalı Uyku Zamanlayıcı** (`15` / `30` / `45` / `60 dk` + özel süre)
- [x] Ayarlar, `⋯ Araçlar` veya üst çubuktan tek tıkla **Uygulama İçi Ekran Yönü Kilidi** (`Otomatik` / `Dikey` / `Yatay`)
- [x] Elle oturum kaydı yerine **Son Oturumu Otomatik Geri Yükleme** (çıkışta otomatik kaydeder, açılışta duraklatılmış olarak geri yükler)
- [x] Ayarlar içinden **Üst Çubuk Düğme Sırasını Özelleştirme** (`▲` / `▼` sıralama + sabitleme + varsayılana sıfırlama)
- [x] **R8 Kod ve Kaynak Küçültme** (`isMinifyEnabled = true`, `isShrinkResources = true`) ve gizli duraklatılmış bölmeler için güvenli `onTrimMemory` bellek koruması
- [x] Android SAF üzerinden **Çevrimdışı Yedekle / Geri Yükle** (`AppBackupCodec`: ayarlar, çubuk sırası, zaman işaretleri, kaldığı yerler ve son oturum)
- [x] **8 Uygulama İçi Arayüz Dili** (`en`, `tr`, `de`, `es`, `fr`, `ru`, `pt-rBR`, `ja`) ve Android 13+ `locales_config.xml` desteği

---

## `v0.2.1` — Sade Üst Çubuk, Ayarlar, Akıllı Ses Önceliği, Perde Kıyaslama, Katlanabilir Ekran ve Fastlane (Yayınlandı)
- [x] Tek noktada `⋯ Araçlar` menüsü ve Ayarlar'dan özelleştirilebilir sabit üst çubuk kısayolları
- [x] Uygulama içi Ayarlar penceresi (Material You dahil canlı tema vurguları, çift dokunma süresi, açılış düzeni, altyazı boyutu, varsayılan döngü)
- [x] İsteğe bağlı kulaklık çıkınca otomatik duraklatma (`ACTION_AUDIO_BECOMING_NOISY`) ve kulaklık/kilit ekranı medya tuşları (`MediaSession`)
- [x] İsteğe bağlı Akıllı Ses Önceliği (Smart Audio Ducking: seçili ana bölme konuşurken diğerlerini yumuşakça kısma)
- [x] Bölme 1 ve Bölme 2 için sürüklenebilir Perde Karşılaştırma (Split-Wipe) öncesi/sonrası modu
- [x] SAF klasör seçerek otomatik doldurma (`OpenDocumentTree`, sıralı veya karışık), Zaman İşaretleri (Bookmarks) ve genişletilmiş `0.25x`–`4x` hız aralığı
- [x] Katlanabilir ekran menteşe hizalamalı bölme (`Jetpack WindowManager`) ve donanım klavye / D-Pad kısayolları
- [x] F-Droid / IzzyOnDroid yayın hazırlığı için Fastlane meta verileri (`en-US` ve `tr-TR` açıklamalar, sürüm notları ve ekran görüntüleri)

---

## `v0.2.0` — Geniş Izgara, Jestler, Oynatma Listesi, Oturum Kaydı, Arka Plan Sesi ve Kolaj Dışa Aktarma (Yayınlandı)
- [x] Bölme başına parmakla yakınlaştırma (`1x`–`4x`) ve kaydırma, 90° döndürme ve yatay/dikey ayna çevirme
- [x] Sürüklenebilir ayırıcılı 6'lı (`2×3` / `3×2`) ve 9'lu (`3×3`) ızgara düzenleri
- [x] Ana Sustur / Ana Ses Çubuğu (`%0`–`%100`) ve tüm görünür bölmeler için Toplu Hız Eşitleme
- [x] Çoklu ses izi seçimi ve gerçek zamanlı `±ms` ses senkron gecikmesi (`-2000ms`..`+2000ms`)
- [x] Kare kare ilerleme (`-1f` / `+1f`), A–B döngüsü, sola/sağa çift dokunma `±5s` jestleri ve Dokunma Kilidi (Touch Lock)
- [x] Android Paylaş menüsünden doğrudan açma (`ACTION_SEND` / `ACTION_SEND_MULTIPLE` / `ACTION_VIEW`)
- [x] Otomatik ilerleme, karışık (shuffle) ve kuyruk yönetimiyle bölme başına oynatma listesi
- [x] Oturum Kayıtları (Workspace Preset) ve video başına Kaldığı Yerden Devam (Resume)
- [x] İsteğe bağlı Arka Planda / Ekran Kapalı Ses Çalma (`mediaPlayback` ön plan servisi)
- [x] Jetpack Media3 Transformer (`VideoCompositorSettings`) ile çevrimdışı kolaj MP4 dışa aktarma

---

## `v0.1.2` — Ses Odaklama, Ses Yükseltici, Toplu Zaman Çubuğu ve Çoklu Kamera Senkronu (Yayınlandı)
- [x] Tek tık **Ses Odaklama (Audio Solo)** (diğer bölmelerin kayıtlı ses/sessiz durumunu bozmadan yalnızca seçili bölmeyi dinleme ve üst çubuktan tek tıkla çıkma)
- [x] Özel Media3 `BaseAudioProcessor` ile bölme başına yazılımsal **Ses Yükseltici (`%100`–`%200`)** (`+12 dB` yumuşak sınırlamalı, `%100` ve altında kayıpsız geçiş)
- [x] Açılır/kapanır **Toplu Zaman Çubuğu (Master Seek)** ve tüm görünür bölmeler için senkron `±5 sn` / `±10 sn` zıplama
- [x] **Çoklu Kamera Referans Ofset Kilidi** (canlı saniye farklarını yakalama, `±0.2 sn` / `±1 sn` ince ayar, kilitli oynat/duraklat/sar/başa sar ve kayma koruması)

---

## `v0.1.1` — Odaklı Düzenler, Sürükleme, Takas ve Altyazı (Yayınlandı)
- [x] Asimetrik odaklı düzenler (`1 büyük + 2 küçük` ve `1 büyük + 3 küçük`, ekran döndürmeye otomatik uyumlu)
- [x] Özel oranlar için sürüklenebilir bölme ayırıcıları (ör. `%70 / %30`) ve çift dokunmayla sıfırlama
- [x] Üst çubuk `⇄` tuşu veya uzun basmayla kesintisiz bölme yer değiştirme (Swap)
- [x] Bölme başına bağımsız altyazı desteği (gömülü izler + SAF üzerinden harici `.srt`, `.ass`, `.ssa`, `.vtt`, `.ttml`)

---

## `v0.1.0` — İlk Yayın (Yayınlandı)
- [x] Simetrik bölme düzenleri: `1`, `2` (üst-alt / yan-yana), `3` (üst-alt / yan-yana) ve `4` (2×2)
- [x] `2` ve `3` bölmeli modlarda ekran döndürmeye otomatik uyum ve elle yön çevirme
- [x] Ses odağı çakışmadan eşzamanlı çoklu sesli video oynatma (`handleAudioFocus = false`)
- [x] Bölme başına bağımsız oynat/duraklat, zaman çubuğu, ses sürgüsü (`%0`–`%100`), sessiz hafızası, döngü, hız (`0.5x`–`2x`), sığdır/doldur ve tek ekrana büyütme (Solo)
- [x] Üst çubukta Hepsini Oynat, Hepsini Duraklat, Hepsini Başa Sar (`00:00`), Çoklu Seçici ve Tam Ekran (Immersive) modu
- [x] Yüksek çözünürlüklü eşzamanlı oynatmada donanımdan yazılıma otomatik kod çözücü geçişi
- [x] Tamamen çevrimdışı mimari (`INTERNET` ve geniş depolama izni yok) + otomatik CI doğrulaması
- [x] İngilizce (varsayılan) ve Türkçe (`tr`) dil desteği

---

## Planlanan Özellik Havuzu (`v0.2.x` → `v0.3.0`)

Sonraki sürümlerde eklenecek öncelikler bu listeden seçilip GitHub Milestones ile planlanacaktır.

### Topluluk ve Dağıtım
- [ ] Jestler ve çoklu ses kontrolleri için isteğe bağlı ilk açılış mini ipucu kartı
- [ ] F-Droid / IzzyOnDroid topluluk başvurusu ve tekrarlanabilir derleme doğrulaması

---

[← Ana Sayfaya Dön (README)](README.md)
