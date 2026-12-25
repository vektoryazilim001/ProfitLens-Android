# ProfitLens yayın kontrolü

## Tamamlanan

- Android hedef API 36 ile test APK ve imzasız AAB derlemesi.
- Hesaplama formüllerinin Java testleri.
- Android lint incelemesi ve yerel kayıt, CSV, JSON özellikleri için kaynak incelemesi.
- Mağaza metinleri, 512 × 512 simge ve 1024 × 500 tanıtım görseli.
- Yeni bir yükleme anahtarıyla imzalanmış AAB ve imza doğrulaması. Anahtar kaynak paketine dahil değildir.

## Yayıncı tarafından tamamlanacak

1. Yayıncı bilgileri politika metnine ve uygulamaya eklendi. Yayıncı Abdussamed Talha ASLAN, iletişim vektoryazilimtasarim@gmail.com.
2. `privacy-policy.html` dosyasını veya hazırlanan site paketindeki `index.html` dosyasını herkese açık bir web sayfasında yayımlayın. Play Console'a adresini ekleyin.
3. `com.profitlens.app` kimliğinin yayıncıya uygun ve kullanılabilir olduğunu doğrulayın. Gerekirse ilk yüklemeden önce proje kimliğini değiştirip yeniden derleyin.
4. İmzalı AAB'nin yükleme anahtarını yayıncı kontrolünde saklayın. Aynı uygulama daha önce yayımlandıysa mevcut yükleme anahtarının kullanılması gerekir.
5. Fiziksel cihazda test APK'sını deneyin. Aşağıdaki senaryoları kontrol edin.
6. Play Console'da ekran görüntülerini, destek iletişimini, içerik derecelendirmesini, hedef kitleyi, reklam ve veri güvenliği beyanlarını tamamlayın. Beyanları son uygulama davranışıyla karşılaştırın.
7. Hesap için geçerli kapalı test koşullarını kontrol edin ve yayın incelemesine gönderin.

## Cihaz testi

- 1.000 satış, 450 maliyet, %15 komisyon, 75 kargo, 50 diğer gider için katkı 275 olmalı.
- %25 hedef marj için fiyat yaklaşık 958,33 olmalı.
- Maliyet satıştan yüksekse negatif katkı görünmeli.
- Komisyon ve hedef marj toplamı %100 olduğunda hedef fiyat hesaplanmamalı.
- Ürün kaydedilmeli, yeniden açılışta görünmeli, düzenlenebilmeli ve silinebilmeli.
- JSON yedeği dışa ve içe aktarılabilmeli. CSV dosyası açılabilmeli.
- Türkçe ve İngilizce ile para birimi seçimi kontrol edilmeli.

## Veri güvenliği beyanı için not

Mevcut sürüm hesap, reklam, analiz veya uygulamaya ait sunucu içermez. Kullanıcının girdiği hesaplar cihazda tutulur. Dosya dışa aktarma kullanıcı tarafından başlatılır ve konum Android dosya seçicisinde seçilir. Play Console beyanını yayınlanan son paket ve kullanılan hizmetler üzerinden değerlendirin.

Google'ın güncel koşulları

- https://support.google.com/googleplay/android-developer/answer/9859455
- https://support.google.com/googleplay/android-developer/answer/14151465
