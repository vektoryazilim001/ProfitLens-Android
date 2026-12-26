# ProfitLens

Android için ProfitLens hesap girişli satış katkısı ve kârlılık analiz uygulaması. Ürün maliyeti, satış fiyatı, komisyon, kargo, diğer giderler ve satış başına iade payı üzerinden tahmini katkıyı ve hedef katkı marjı için gerekli fiyatı hesaplar.

## Kullanım

Ürün adını ve tutarları girin. Hesap anlık güncellenir. Hesabı kaydedebilir, kayıtlardan düzenleyebilir veya silebilirsiniz. Ayarlardan dili ve para birimini değiştirebilir, JSON yedeği alabilir, yedeği içe aktarabilir ve CSV dışa aktarabilirsiniz. Para birimi değişikliği kur dönüşümü yapmaz.

## Hesaplama

Katkı = satış fiyatı × (1 − komisyon / 100) − alış maliyeti − kargo − diğer giderler − iade payı.

Katkı marjı = katkı / satış fiyatı × 100.

Hedef fiyat = (alış maliyeti + kargo + diğer giderler + iade payı) / (1 − komisyon / 100 − hedef marj / 100).

Komisyon ve hedef marj toplamı %100 veya üzerindeyse hedef fiyat gösterilmez. Tutarlar aynı para biriminde ve aynı vergi bazında girilmelidir. Sonuçlar vergi, sabit işletme giderleri ve girilmeyen masrafları içermez. Bu bir muhasebe veya vergi hesaplama aracı değildir.

## Derleme

Android Studio, JDK 17, Android SDK Platform 36 ve Android SDK Build Tools 36 gereklidir. Proje Gradle 8.11.1 ve Android Gradle Plugin 8.10.1 kullanır. Android Studio'da bu klasörü açıp Gradle eşitlemesini tamamlayın. Gradle başlatma dosyaları mevcutsa Windows'ta `gradlew.bat :app:assembleDebug` ile test APK'sı ve `gradlew.bat :app:bundleRelease` ile imzasız yayın paketi oluşturulabilir.

Google Play için Android Studio içinden Build → Generate Signed Bundle / APK → Android App Bundle seçin. Kendi yükleme anahtarınızı oluşturup saklayın. Yayın kimliği olarak kullanılan `com.profitlens.app` örnektir. İlk yüklemeden önce benzersiz uygulama kimliğinizi seçin. Yayınlandıktan sonra uygulama kimliği değiştirilemez.

Test APK'sı geliştirme amaçlı imzalanmıştır. Google Play'e yüklenmez. İmzasız AAB dosyası yayıncıya ait yükleme anahtarıyla imzalanmalıdır. Android Studio'da kaynak projeden imzalı AAB üretmek en kolay yoldur. Test APK'sı ile yayın sürümünün imzaları farklı olacağı için geçişte yedek alıp test uygulamasını kaldırmak gerekebilir.

## Yayın öncesi

- Gerçek cihazda hesap, düzenleme, silme, yedekleme ve dil değişimini deneyin.
- Play Console'da uygulama açıklaması, ekran görüntüleri, içerik derecelendirmesi, veri güvenliği beyanı ve gizlilik politikası alanlarını tamamlayın.
- Yayıncı ve destek iletişim bilgilerinizi ekleyin. Taslak gizlilik metnini gerçek uygulama davranışına ve yayıncı bilgilerinize göre tamamlayıp herkese açık bir adreste yayınlayın.
- Hesap türünüze bağlı test koşullarını Play Console'dan kontrol edin. Google Play incelemesi ayrıca yapılır.

## Hesap ve veri kullanımı

Uygulama açılışta ProfitLens e-posta/şifre hesabıyla giriş ister. Web ve Android aynı ProfitLens Supabase Auth projesini kullanır; aynı hesapla iki platformda da oturum açılabilir. Hesap oluşturma sırasında e-posta doğrulaması istenirse gelen kutusundaki bağlantı tamamlanmalıdır. Android oturum anahtarları Android Keystore ile şifrelenir.

Hesap olmadan uygulama paneline erişilmez. Her hesabın yerel kayıtları cihazda ayrı bir alanda tutulur; hesap değiştirildiğinde başka kullanıcının kayıtları gösterilmez veya eşitlenmez. İlk oturum açılışında eski yerel kayıtlar ilk hesaba bir kez taşınır. Girişten sonra hesaplama kayıtları cihazda tutulmaya devam eder ve bulut eşitlemesiyle aynı hesaba bağlı web/Android cihazlarına aktarılır. İnternet kesilse de mevcut yerel hesaplama kayıtları kullanılabilir. Kullanıcı isterse Android dosya seçicisiyle JSON yedeğini seçtiği sağlayıcıya kaydedebilir. Uygulamanın kaldırılması yerel kayıtları siler.

## Backend integration (in progress)

The dedicated ProfitLens Supabase project now contains the marketplace monitoring schema with Row Level Security enabled. An authenticated Edge Function named `profitlens-products` has been deployed for listing, adding and deleting tracked product URLs. See `docs-integration.md` and `supabase/functions/profitlens-products/README.md` for the exact contract and current integration boundary.

The Android app uses the same Supabase Auth project as the web app. Email/password and Google sign-in are supported; Android access/refresh tokens are encrypted with Android Keystore. Calculator records are scoped to the signed-in user and synchronized with per-user RLS. Never add service-role credentials to the Android project.


## Cloud integration

ProfitLens requires a signed-in account to enter the app. Local calculations remain available offline after sign-in, and cloud sync keeps the same account's records available on web and Android. See `docs-integration.md` and `play/privacy-policy.html` for implementation and privacy details.
