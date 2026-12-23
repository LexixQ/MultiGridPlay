# MultiGridPlay Yol Haritası

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](../../ROADMAP.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](ROADMAP.md)

MultiGridPlay küçük ve odaklı paketler halinde gelişir. Ara sürümler (`v0.1.1`, `v0.1.2`, ...) her seferinde birbiriyle uyumlu 3–4 iyileştirmeyi bir araya getirir; büyük özellik setleri biriktiğinde `v0.2.0` ve sonraki ana sürümlere geçilir.

Aşağıdaki tüm planlanan özellikler GitHub Issues ve Milestones üzerinden şeffaf şekilde takip edilir.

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

## Planlanan Özellik Havuzu (`v0.1.x` → `v0.2.0`)

Sonraki sürümlerde eklenecek öncelikler bu listeden seçilip GitHub Milestones ile planlanacaktır.

### Ekran Düzeni ve Görüntü
- [ ] Bölme başına parmakla yakınlaştırma ve kaydırma (Pinch-to-Zoom & Pan)
- [ ] Bölme başına 90° döndürme ve yatay/dikey ayna çevirme
- [ ] Tablet ve yüksek performanslı cihazlar için 6'lı / 9'lu (3×3) ızgara

### Ses Yönetimi
- [ ] Ana Sustur (Master Mute) ve Ana Ses Çubuğu (Master Volume)
- [ ] Çoklu ses izi seçimi ve ses senkron gecikmesi (`±ms`)

### Oynatma, Jestler ve Senkronizasyon
- [ ] Kare kare ilerleme (`-1` / `+1` frame)
- [ ] A–B aralığı döngüsü (A–B Repeat)
- [ ] Toplu oynatma hızı eşitleme
- [ ] Dokunma jestleri (sola/sağa çift dokunma ile sarma) ve Dokunma Kilidi (Touch Lock)

### Dosyalar, Oturumlar ve Kullanım Kolaylığı
- [ ] Android Paylaş menüsünden doğrudan açma (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`)
- [ ] Bölme başına oynatma listesi kuyruğu ve rastgele (shuffle) modu
- [ ] Ses seviyeleri ve kalınan saniyelerle ızgara oturumu kaydetme / geri yükleme (kalıcı SAF URI izniyle)
- [ ] Video başına kalınan yerden devam etme

### Altyazı, Araçlar ve Tanılama
- [ ] Tek bölme veya tüm ızgara için anlık kare görüntüsü (Snapshot) kaydetme
- [ ] İsteğe bağlı bölme parlaklık / görsel ayar
- [ ] İsteğe bağlı arka planda ses oynatma anahtarı
- [ ] İsteğe bağlı çevrimdışı yan-yana MP4 kolaj dışa aktarma (Media3 Transformer)
- [ ] İsteğe bağlı teknik bilgi katmanı (çözünürlük, FPS, donanım/yazılım kod çözücü göstergesi)

---

[← Ana Sayfaya Dön (README)](README.md)
