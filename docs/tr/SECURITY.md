# Güvenlik ve Gizlilik Politikası

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](../../SECURITY.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](SECURITY.md)

## Güvenlik ve Gizlilik Modeli

MultiGridPlay, en az izin prensibiyle tasarlanmış **%100 çevrimdışı** bir yerel video oynatıcıdır:

- **Sıfır ağ yeteneği:** `android.permission.INTERNET` birleştirilmiş manifestte açıkça bulunmaz ve her CI derlemesinde ve sürüm yayınında `aapt2 dump permissions` ile otomatik olarak doğrulanır.
- **Yalnızca seçilen dosyalara salt okunur erişim:** Dosyalar yalnızca kullanıcı Android'in sistem dosya seçicisinden (Storage Access Framework) açıkça seçtiğinde açılır; geniş galeri veya harici depolama izni istenmez.
- **Bulut yedeği kapalı:** `android:allowBackup="false"` ile uygulama verilerinin otomatik yedeklenmesi engellenir.
- **Temiz sürüm paketleri:** Release APK'ları Google Play bağımlılık meta verisi (`dependenciesInfo.includeInApk = false`) ve VCS meta verisi (`vcsInfo.include = false`) içermez; her sürüm `SHA256SUMS.txt` ile birlikte yayınlanır.

## Desteklenen Sürümler

Güvenlik ve kararlılık düzeltmeleri `main` dalındaki en güncel sürüme uygulanır.

## Güvenlik Açığı Bildirimi

Bir güvenlik açığı, beklenmeyen izin eklenmesi veya çökme zafiyeti tespit ederseniz:

1. İstismar ayrıntılarıyla herkese açık bir Issue **açmayın**.
2. `LexixQ/MultiGridPlay` reposunda **GitHub Security Advisories** (`Security > Advisories > Report a vulnerability`) üzerinden gizli olarak bildirin.
3. Yeniden üretme adımlarını, Android sürümünü ve etkilenen uygulama sürümünü ekleyin.

---

[← Ana Sayfaya Dön (README)](README.md)
