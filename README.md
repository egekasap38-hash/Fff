# BlackMan Ad AI V0.9 – Embedded Wireless ADB

Android 11+ reklam kapatma asistanı. Uygulama telefonda bağımsız ve arka planda çalışan bir AccessibilityService olarak çalışır.

## Dahili Wireless ADB\n\n- Shizuku uyumlu Android 11+ Wireless Debugging pairing protokolü (SPAKE2/TLS) APK içinde çalışır.\n- `_adb-tls-pairing._tcp` ve `_adb-tls-connect._tcp` mDNS servisleri otomatik keşfedilir; keşif çalışmazsa port elle girilebilir.\n- ADB anahtarı Android Keystore ile korunan şifreli yerel tercihlerde saklanır.\n- TLS ADB bağlantısı kurulur; shell komutları uygulama içinden çalıştırılabilir.\n- BACK-first adımı, ADB bağlıysa `input keyevent 4` komutunu kullanır; hata olursa Accessibility BACK yedeğine döner.\n- İlk eşleştirme için Android Kablosuz hata ayıklama ayarını kullanıcı açar ve 6 haneli kodu girer.\n\n## Algılama zinciri

1. **Accessibility / node matcher:** O anda ön planda olan uygulamanın görünür ekran ağacında yazı, content-description, resource ID, SDK işaretleri ve buton alanı aranır. Uygulama seçmek gerekmez; ön plan değişince hedef otomatik değişir.
2. **Güvenli geri tuşu:** Reklam göstergesi ve kapatma adayı doğrulanınca önce Android BACK denenir. Ekrana 900 ms geçiş süresi verilir; aynı reklam hâlâ görünüyorsa gerçek kapatma butonuna geçilir.
3. **Yerel OCR:** ML Kit ile ekrandaki reklam etiketi, uygulama tanıtımı ve sayaç metni cihaz üzerinde okunur.
4. **Reklam kanıtı:** Görsel tıklama için reklam etiketi, seçilen uygulamadaki reklam SDK işareti veya aynı bölgede azalan geri sayım aranır. Tek bir rastgele X işareti yeterli değildir.
5. **YOLO11n + ncnn:** Küçük yerel skip-button modeliyle görsel buton aranır. Uygun gerçek GPU varsa Vulkan, değilse CPU/NEON kullanılır. Alt-orta marka/logoya benzeyen hedefler reddedilir.
6. **X şablonu + iki kare doğrulaması:** YOLO bulamazsa X şablonu devreye girer. Aynı hedef iki ayrı karede görülmeden dokunulmaz.
7. **Uygulamaya özel kurallar:** Resource ID, metin/açıklama ve isteğe bağlı normalize koordinat saklanabilir. Koordinat kuralı yalnız reklam göstergesi bulunduğunda kullanılabilir.

## Gizlilik ve sınırlar

- Reklam analizi cihaz üzerinde yapılır; ekran görüntüleri dosyaya kaydedilmez ve ağa gönderilmez.
- INTERNET izni yalnızca cihaz içindeki `127.0.0.1` ADB soketine bağlanmak için bulunur. Reklam analizi ve OCR yereldir; ekran görüntüleri ağa gönderilmez.
- Yalnız o anda ön planda olan üçüncü taraf uygulamada işlem yapar; arka plandaki uygulamalara dokunmaz. Sistem arayüzü, klavye, izin ekranları ve kendi kontrol paneli güvenlik için hariç tutulur.
- Şifre alanı görüldüğünde otomasyon durur.
- Yükle, indir, satın al gibi reklam CTA düğmeleri kapatma hedefi sayılmaz.
- FLAG_SECURE ekranlarda ekran görüntüsü alınamayabilir; o durumda Accessibility kuralları çalışmaya devam eder.
- Bu sürüm arm64-v8a ve Android 11+ içindir. Telefon yükünü azaltmak için boşta tarama aralığı uzatılır, erişilebilirlik olayları geldiğinde tarama öne alınır ve görsel işleme ekranın uzun kenarında en fazla 1280 piksele indirilir. VLM büyük modelini eklemedik; düşük RAM'li telefonlarda bellek ve gecikme yükü oluşturmaması için hafif OCR + YOLO tercih edildi.
- Yerel YOLO modeli ağırlıklı olarak açılış reklamlarının atla butonları üzerinde eğitilmiştir; tüm ara reklam/ödüllü reklam tasarımlarındaki gerçek dünya başarımı sistematik olarak doğrulanmış değildir. Diğer ekranlar için Accessibility/OCR yedekleri vardır; yine de her reklam SDK'sı veya tasarım garanti edilemez. İşlem kayıtları uygulama içinden görüntülenip paylaşılabilir.

## Derleme

GitHub Actions, Android NDK/CMake, Tencent ncnn Android Vulkan paketi ve sabitlenmiş YOLO model dosyalarını derleme sırasında indirir. APK, Actions > Android APK > Artifacts altında BlackMan-AdAI-v0.9-embedded-adb adıyla çıkar.

Yerel Android Studio/Gradle derlemesi için önce Android NDK 27.2.12479018 ve CMake 3.22.1 kurulu olmalı; ardından proje kökünde `bash scripts/prepare-yolo.sh` çalıştırıp `gradle assembleDebug` komutunu ver.

## Açık kaynak ve atıflar

Bu proje GPL-3.0 lisanslıdır. Üçüncü taraf atıfları ve lisans metinleri THIRD_PARTY_NOTICES.md ve THIRD_PARTY_LICENSES/ içindedir.
