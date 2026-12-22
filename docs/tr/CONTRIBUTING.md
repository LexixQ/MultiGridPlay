# MultiGridPlay'e Katkıda Bulunma

[![English](https://img.shields.io/badge/Language-English-2563EB?style=for-the-badge)](../../CONTRIBUTING.md)
[![Türkçe](https://img.shields.io/badge/Dil-T%C3%BCrk%C3%A7e-D71921?style=for-the-badge)](CONTRIBUTING.md)

Katkılarınız, hata bildirimleriniz, cihaz uyumluluk notlarınız ve çevirileriniz her zaman memnuniyetle karşılanır.

## Temel Tasarım İlkeleri

Her pull request aşağıdaki çekirdek kuralları korumalıdır:

1. **Tamamen Çevrimdışı:** MultiGridPlay'e asla `android.permission.INTERNET`, analitik, telemetri veya reklam SDK'sı eklenmemelidir.
2. **Kapsamlı Depolama İzni Yok:** Yerel dosyalar geniş depolama izinleri istemek yerine Android'in Storage Access Framework (`OpenDocument`, `OpenMultipleDocuments` veya Paylaş Intent'leri) yapısıyla açılmalıdır.
3. **Eşzamanlı Çoklu Ses:** Her `ExoPlayer` örneği `handleAudioFocus = false` ayarını korumalıdır; böylece aktif bölmeler birbirini durdurmaz veya sesini kısmaz.
4. **Test Edilebilir Saf Durum Mantığı:** Düzen hesapları, bölme durum geçişleri, ses sınırlandırma ve zaman biçimlendirme mantığı `dev.lexix.multigridplay.model` altında saf Kotlin sınıflarında tutulmalı ve JUnit 4 ile test edilmelidir.

## Geliştirme Akışı

1. Depoyu fork'layın ve `main` dalından yeni bir dal oluşturun (örneğin `feat/audio-solo` veya `fix/seekbar-sync`).
2. [Conventional Commits](https://www.conventionalcommits.org/) biçimini kullanın (`feat:`, `fix:`, `refactor:`, `docs:`, `test:`, `chore:`).
3. Pull request açmadan önce yerelde doğrulayın:
   ```bash
   ./gradlew testDebugUnitTest lintDebug assembleDebug
   ```
4. Değişikliğinizi ve nasıl test ettiğinizi açıklayan bir Pull Request açın; tüm CI kontrollerinin (testler, lint ve otomatik `aapt2` izin denetimi) yeşil geçtiğini doğrulayın.

## Hata Bildirme ve Özellik Önerme

- Hatalar için **Bug Report** şablonunu kullanın; Android sürümünü, cihaz/ROM bilgisini (ör. Nothing OS 3.2, Pixel Android 15), bölme düzenini ve varsa video çözünürlüğü/kodeğini belirtin.
- Yeni fikirler için **Feature Request** şablonunu kullanın veya [Yol Haritası](ROADMAP.md) içindeki maddelere yorum bırakın.

## Lisans

MultiGridPlay'e katkıda bulunarak katkılarınızın **GNU Genel Kamu Lisansı v3.0 (GPLv3)** altında lisanslanacağını kabul etmiş olursunuz (bkz. [LICENSE](../../LICENSE)).

---

[← Ana Sayfaya Dön (README)](README.md)
