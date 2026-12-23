# Değişiklik Günlüğü (Changelog)

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](../../CHANGELOG.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](CHANGELOG.md)

**MultiGridPlay** üzerindeki tüm önemli değişiklikler bu dosyada kayıt altına alınır.

Biçim [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) standardını izler ve proje [Semantik Sürümleme (SemVer)](https://semver.org/lang/tr/) uygular.

## [0.2.2] - 2026-12-24

### Eklenenler
- **Bölme Başına Stereo L/R Denge / Yönlendirme:** `AudioTuneDialog` içinde her bölmenin sesini Sol (`L`), Orta (`C`), Sağ (`R`) veya ara bir konuma yönlendirme; `VolumeBoostAudioProcessor` içinde canlı işlenir, orta konumda ve `%100` altında kayıpsız geçiş (pass-through) korur.
- **10 Saniye Yumuşak Kısılmalı Uyku Zamanlayıcı:** `15` / `30` / `45` / `60 dk` veya özel süre (`1–480 dk`) ile (`SleepTimerDialog`, `SleepTimerState`) üst çubukta canlı geri sayım, son 10 saniyede doğrusal ses kısılması (ekran kapalı Arka Plan Sesi dahil) ve süre bitince tüm videoları otomatik duraklatma.
- **Uygulama İçi Ekran Yönü Kilidi:** Sistemin otomatik döndürme ayarını değiştirmeden Ayarlar, `⋯ Araçlar` veya üst çubuk kısayolundan `Otomatik` / `Dikey` / `Yatay` kilidi.
- **Son Oturumu Otomatik Geri Yükleme:** Çıkışta aktif ızgara, oranlar, ses dengesi, senkron kilidi, oynatma listeleri ve saniyeler otomatik kaydedilir (`LastSessionStore`); bir sonraki açılışta erişilebilir videolar duraklatılmış halde geri yüklenir (Ayarlar'dan kapatılabilir veya temizlenebilir).
- **Sıralanabilir Üst Çubuk Kısayolları:** Ayarlar içinden üst çubukta hem hangi düğmelerin görüneceğini hem de `▲` / `▼` oklarıyla soldan sağa sırasını özelleştirme ve varsayılana sıfırlama.
- **Çevrimdışı Yedekle / Geri Yükle:** Ayarlar, üst çubuk düzeni, zaman işaretleri, kaldığı konumlar ve son oturumu Android SAF ile tek bir yerel UTF-8 dosyasına dışa/içe aktarma (`AppBackupCodec`).
- **R8 Kod/Kaynak Küçültme ve Güvenli Bellek Koruması:** Özel `proguard-rules.pro` kurallarıyla `isMinifyEnabled = true` ve `isShrinkResources = true` etkinleştirildi; ayrıca yalnızca gizli ve duraklatılmış bölmelerin kod çözücülerini güvenle serbest bırakan `onTrimMemory` koruması eklendi.
- **6 Yeni Uygulama İçi Arayüz Dili (Toplam 8 Dil):** İngilizce ve Türkçeye ek olarak Almanca (`de`), İspanyolca (`es`), Fransızca (`fr`), Rusça (`ru`), Brezilya Portekizcesi (`pt-rBR`) ve Japonca (`ja`) çevirileri ile Android 13+ uygulama bazlı dil seçici (`locales_config.xml`) desteği eklendi.
- Birim test paketi 39 teste çıkarıldı (`V022FeaturesTest`: stereo PCM16 kanal ayrımı, uyku zamanlayıcı kısılma eğrisi, ekran yönü/çubuk sıralama ve çevrimdışı yedekleme testi).

### Değiştirilenler
- Elle isimlendirilen Oturum Kayıtları (Preset) penceresi kaldırılarak yerine otomatik Son Oturum Geri Yükleme getirildi; oturum ve kaldığı yerden devam kontrolleri Ayarlar içinde birleştirildi.

## [0.2.1] - 2026-12-23

### Eklenenler
- **Özelleştirilebilir Sade Üst Çubuk ve `⋯ Araçlar` Menüsü:** İkincil araçlar etiketli `⋯ Araçlar` menüsünde (`ToolsDrawerDialog`) toplandı; Ayarlar içinden üst çubukta hangi kısayolların sabit kalacağı seçilebiliyor.
- **Uygulama İçi Ayarlar ve Canlı Tema Vurguları:** Çift dokunma sarma süresi (`5s` / `10s` / `15s`), açılış düzeni (`1`–`9`), altyazı boyutu (`Küçük`–`Çok Büyük`), varsayılan döngü ve canlı tema vurgu rengi (`Nothing Kırmızı`, `Monokrom`, `Mavi`, `Zümrüt`, `Material You`) videoyu kesmeden uygulanır (`AppSettingsStore`, `SettingsDialog`, `ThemeAccentHelper`).
- **İsteğe Bağlı Kulaklık Duraklatma ve Medya Tuşları:** Ayarlar'dan açılıp kapanabilen kulaklık kopunca otomatik duraklatma (`ACTION_AUDIO_BECOMING_NOISY`) ve `MediaSession` kulaklık/kilit ekranı medya tuşu kontrolü (`MediaButtonController`).
- **İsteğe Bağlı Akıllı Ses Önceliği (Smart Audio Ducking):** Herhangi bir bölme Ses penceresinden Ana Ses seçildiğinde, canlı PCM RMS ölçümüyle (`VolumeBoostAudioProcessor`) konuşma anında diğer bölmelerin sesi yumuşakça `%25`'e indirilir ve sessizleşince geri açılır (`AudioDuckingEnvelope`).
- **Perde Karşılaştırma Modu (Split-Wipe):** Bölme 1 ve Bölme 2'yi üst üste koyup sürüklenebilir dikey perdeyle (`dividerWipe` + `clipBounds`) piksel piksel öncesi/sonrası kıyaslama.
- **Klasörden Otomatik Doldurma (`OpenDocumentTree`) ve Zaman İşaretleri (Bookmarks):** Android SAF üzerinden klasör seçip videoları sıralı veya karışık yükleme (`FolderVideoScanner`) ve çoklu bölme zaman işaretleri kaydetme/zıplama (`BookmarkStore`, `BookmarksDialog`).
- **Genişletilmiş Hız Aralığı (`0.25x`–`4x`):** Hem bölme başına hem Toplu Hız Eşitleme için `0.25x`, `0.75x`, `3x` ve `4x` adımları eklendi.
- **Katlanabilir Ekran Menteşe Desteği ve Klavye Kısayolları:** `androidx.window:window:1.3.0` ile katlanabilir ekranlarda menteşeye otomatik hizalama (`FoldableHingeCalculator`) ve donanım klavye/D-Pad kısayolları (`Space`, `←`/`→`, `Shift+←`/`→`, `M`, `F`, `L`, `C`, `S`, `R`, `[`/`]`, `1/2/3/4/6/9`).
- **F-Droid / IzzyOnDroid Fastlane Meta Verileri:** `fastlane/metadata/android/en-US` ve `tr-TR` açıklamaları, sürüm notları ve ekran görüntüleri eklendi.
- Birim test paketi 35 teste çıkarıldı (`MultiPlayerStateTest`, `SyncAndAudioFeaturesTest`, `V020FeaturesTest`, `V021FeaturesTest`).

## [0.2.0] - 2026-12-23

### Eklenenler
- **Parmakla Yakınlaştırma/Kaydırma + 90° Döndürme ve Ayna:** Bölme başına `1.0x`–`4.0x` parmakla yakınlaştırma, sınırlı sürükleme, 90° döndürme, yatay/dikey ayna çevirme ve tek tık sıfırlama (`VideoTransformState`).
- **6'lı ve 9'lu Izgara Düzenleri:** Kalıcı bölme motoru 9 bölmeye genişletildi; ekran döndürmeye otomatik uyumlu `6` (`2×3` / `3×2`) ve `9` (`3×3`) düzenleri sürüklenebilir ayırıcılar ve kesintisiz takasla eklendi.
- **Ana Sustur, Ana Ses Çubuğu ve Toplu Hız Eşitleme:** Üst çubukta Ana Sustur, toplu çubukta `%0`–`%100` Ana Ses sürgüsü ve tüm görünür bölmeleri tek tıkla eşitleyen Toplu Hız tuşu.
- **Çoklu Ses İzi Seçimi ve Canlı `±ms` Ses Gecikmesi:** Bölme başına ses izi seçici (`TrackSelectionOverride`) ve özel `MediaCodecVideoRenderer` zamanlama ofsetiyle canlı `-2000ms`..`+2000ms` ses senkron ayarı (`AudioTuneDialog`).
- **Kare Kare İlerleme ve A–B Döngüsü:** Hassas `-1f` / `+1f` kare adımlama (`SeekParameters.EXACT`) ve bölme başına 3 durumlu A–B aralığı tekrarı.
- **Çift Dokunma Jestleri ve Dokunma Kilidi:** Videonun soluna/sağına çift dokunarak `±5s` sarma (canlı göstergeyle), ortaya çift dokunarak oynat/duraklat veya yakınlaştırma sıfırlama ve basılı tutarak/çift dokunarak açılan tam ekran Dokunma Kilidi.
- **Android Paylaş Menüsü Entegrasyonu:** Galeri ve dosya yöneticilerinden `ACTION_SEND`, `ACTION_SEND_MULTIPLE` ve `ACTION_VIEW` ile 1–9 videoyu doğrudan açma.
- **Bölme Başına Oynatma Listesi ve Karışık (Shuffle):** Her bölmeye birden fazla video kuyruklama, otomatik sıradaki videoya geçme, karışık mod ve kuyruk düzenleme (`PlaylistDialog`).
- **Oturum Kayıtları (Preset) ve Kaldığı Yerden Devam (Resume):** Kalıcı SAF URI izinleriyle tüm oturumu (düzen, oranlar, listeler, sesler, dönüşümler, ofsetler, saniyeler) kaydetme/yükleme (`WorkspacePresetStore`) ve video başına kaldığı saniyeden devam etme (`PlaybackResumeStore`).
- **İsteğe Bağlı Arka Planda / Ekran Kapalı Ses Çalma:** Açıldığında uygulama arka plandayken veya ekran kapalıyken çoklu ses oynatımını sürdüren `mediaPlayback` ön plan servisi (`BackgroundAudioService`).
- **Çevrimdışı Kolaj MP4 Dışa Aktarma:** Jetpack Media3 `Transformer` ve `VideoCompositorSettings` ile izlenen ızgarayı donanım kodlayıcıyla tek MP4 dosyasına birleştirip SAF üzerinden kaydetme (`CollageExporter`).
- Birim test paketi 28 teste çıkarıldı (`MultiPlayerStateTest`, `SyncAndAudioFeaturesTest`, `V020FeaturesTest`).

## [0.1.2] - 2026-12-23

### Eklenenler
- **Tek tık Ses Odaklama (Audio Solo):** Herhangi bir bölmenin üstündeki kulaklık simgesine dokunarak diğer bölmelerin kayıtlı ses ve sessiz durumunu kaybetmeden yalnızca o bölmeyi dinleme; tekrar basarak veya üst çubuktaki rozetten tek tıkla eski seviyelere dönme. Bölme takaslarını takip eder, bölme gizlendiğinde veya kapatıldığında otomatik temizlenir.
- **Bölme başına Yazılımsal Ses Yükseltici (`%100`–`%200`):** Her bölmenin `DefaultAudioSink` hattına bağlanan özel Media3 `VolumeBoostAudioProcessor` (`BaseAudioProcessor`) ile `+12 dB`'ye kadar kazanç ve sert kırpılmayı önleyen yumuşak sınırlayıcı. `%100` üzerinde amber renkli görsel uyarı ve `%100` noktasında hafif hizalama içerir.
- **Toplu Zaman Çubuğu ve Senkron Zıplama (Master Seek):** Görünür tüm yüklü videoları tek çubuktan sarma ve `-10s`, `-5s`, `+5s`, `+10s` tuşlarıyla senkron zıplama sağlayan açılır/kapanır alt kontrol çubuğu.
- **Çoklu Kamera Referans Ofset Kilidi (Multi-Cam Sync):** 2–4 videonun canlı zaman farklarını referans bölmeye göre kilitleme, `±0.2s` / `±1.0s` ince ayar penceresiyle (`SyncOffsetDialog`) anlık hizalama, kilitli oynat/duraklat/sar/senkron başa sarma ve kayma koruması.
- Birim test paketi 20 teste çıkarıldı (`MultiPlayerStateTest` + `SyncAndAudioFeaturesTest`).

## [0.1.1] - 2026-12-22

### Eklenenler
- **Asimetrik odaklı düzenler:** Düzen değiştirme tuşuyla erişilen, ekran döndürmeye otomatik uyumlu `1 büyük + 2 küçük` ve `1 büyük + 3 küçük` düzenleri.
- **Sürüklenebilir bölme ayırıcıları:** Tüm 2, 3 ve 4 bölmeli düzenlerde güvenli oran sınırlamalı canlı sürükleme ve çift dokunmayla varsayılan orana sıfırlama.
- **Kesintisiz bölme yer değiştirme (Swap):** Bölme üstündeki `⇄` tuşu veya uzun basmayla iki bölme arasında anlık takas; aktif `ExoPlayer` örnekleri duraklamadan ve kalınan saniye/ses/altyazı kaybolmadan yer değiştirir.
- **Bölme başına bağımsız altyazı (`CC`):** Her bölme için gömülü altyazı izlerini seçme veya Android dosya seçicisi üzerinden harici `.srt`, `.ass`, `.ssa`, `.vtt` ve `.ttml` dosyalarını kaldığı saniyeyi kaybetmeden yükleme.
- Birim testleri asimetrik düzen geçişleri, ayırıcı sınırlama/sıfırlama, takas ve altyazı MIME çözümlemesini kapsayacak şekilde 13 teste çıkarıldı.

## [0.1.0] - 2026-12-22

### Eklenenler
- Tek bir kalıcı `ConstraintLayout` içinde **1**, **2** (üst-alt / yan-yana), **3** (üst-alt / yan-yana) ve **4** (2×2) bölmeli yerel video oynatma desteği.
- Bağımsız Jetpack Media3 `ExoPlayer` örnekleri ve `handleAudioFocus = false` ile tüm aktif bölmelerde eşzamanlı çoklu ses miksajı.
- Bölme başına dokunarak açılan kontrol katmanı: oynat/duraklat, zaman çubuğu, bağımsız ses sürgüsü (`%0`–`%100`), eski sesi hatırlayan sessiz tuşu, döngü, oynatma hızı (`0.5x`–`2x`), sığdır/doldur, tek ekrana büyütme (Solo), değiştir ve kapat.
- Üst kontrol çubuğu: düzen seçici, `2` ve `3` bölmeli modlar için yön çevirme, çoklu dosya seçici (`OpenMultipleDocuments`), Hepsini Oynat, Hepsini Duraklat, Hepsini Başa Sar (`00:00`), Tam Ekran (Immersive) modu ve gizlilik özeti.
- Eşzamanlı yüksek çözünürlüklü oynatmalarda donanımdan yazılıma otomatik kod çözücü geçişi (`DefaultRenderersFactory.setEnableDecoderFallback(true)`).
- `INTERNET` ve geniş depolama izni içermeyen çevrimdışı manifest + otomatik CI `aapt2` doğrulaması.
- İngilizce (varsayılan) ve Türkçe (`tr`) dil desteği.
- Düzen geçişleri, Solo odaklama, çoklu dosya atama, ses/sessiz sınırlandırma, hız döngüsü ve zaman biçimlendirmesini kapsayan JUnit 4 birim test paketi.

---

[← Ana Sayfaya Dön (README)](README.md)
