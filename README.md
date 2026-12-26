# ProfitLens

ProfitLens, Android ve web üzerinde aynı hesapla kullanılabilen satış katkısı ve kârlılık analiz uygulamasıdır. Ürün maliyeti, satış fiyatı, komisyon, kargo, reklam, vergi, diğer giderler ve iade payı üzerinden tahmini katkıyı ve hedef marj için gerekli satış fiyatını hesaplar.

## Kullanım

Ürün adını ve tutarları girin. Hesap anlık güncellenir. Hesabı kaydedebilir, düzenleyebilir veya silebilirsiniz. Ayarlardan dili ve para birimini değiştirebilir, JSON yedeği alabilir, yedeği içe aktarabilir ve CSV dışa aktarabilirsiniz. Para birimi değişikliği kur dönüşümü yapmaz.

## Hesaplama

Katkı = satış fiyatı × (1 − komisyon / 100 − vergi / 100) − alış maliyeti − kargo − reklam − diğer giderler − iade payı.

Katkı marjı = katkı / satış fiyatı × 100.

Hedef fiyat = sabit giderler / (1 − komisyon / 100 − vergi / 100 − hedef marj / 100).

Komisyon, vergi ve hedef marj toplamı %100 veya üzerindeyse hedef fiyat gösterilmez. Tutarlar aynı para biriminde ve aynı vergi bazında girilmelidir. Sonuçlar girilmeyen masrafları içermez; bu bir muhasebe veya vergi hesaplama aracı değildir.

## Android derleme

Android Studio, JDK 17, Android SDK Platform 36 ve Android SDK Build Tools 36 gereklidir. Proje Gradle 8.11.1 ve Android Gradle Plugin 8.10.1 kullanır. Android Studio'da bu klasörü açıp Gradle eşitlemesini tamamlayın.

Windows test APK'sı:
```powershell
.\gradlew.bat :app:assembleDebug
```

İmzalı yayın APK'sı ve Google Play AAB dosyası için GitHub Actions iş akışı hazırlandı. Bu iş akışı, PR #3 → PR #2 → PR #1 zinciri birleştirilip `main` dalına ulaştıktan sonra Actions bölümünde görünür. Yükleme anahtarı ve GitHub Actions secret'ları bir defa tanımlanmalıdır. Ayrıntılar: [docs/release-signing.md](docs/release-signing.md).

Uygulama kimliği `com.profitlens.app`, mevcut sürüm `1.1.0` / `versionCode 2` olarak korunur. Gelecek sürümlerde uygulama kimliği ve imzalama anahtarı değiştirilmemelidir; her mağaza sürümünde versionCode artırılmalıdır.

## Hesap ve veri kullanımı

Uygulama açılışta ProfitLens hesabıyla giriş ister. Web ve Android aynı Supabase Auth projesini kullanır. Android oturum anahtarları Android Keystore ile şifrelenir. Her hesabın yerel kayıtları cihazda ayrı alanda tutulur; hesap değiştirildiğinde başka kullanıcının kayıtları gösterilmez veya eşitlenmez. Girişten sonra hesaplama kayıtları yerel olarak saklanır ve aynı hesaba bağlı web/Android cihazları arasında bulutla eşitlenir. İnternet kesilse de daha önce indirilmiş yerel kayıtlar kullanılabilir.

## Web yayını

Canlı web adresi: [profitlens-web-public.vercel.app](https://profitlens-web-public.vercel.app). GitHub Actions üzerinden onay kapılı Vercel dağıtım iş akışı hazırlandı; Vercel token ve GitHub `production` ortamı onaylayıcısı tanımlandıktan, PR #3 → PR #2 → PR #1 zinciri `main` dalına ulaştıktan sonra web değişiklikleri otomatik yayınlanabilir. Ayrıntılar: [docs/vercel-deploy.md](docs/vercel-deploy.md).

## Backend durumu

Supabase projesi `viiyfnexmxdacoywwedc` aktif. Üretim veritabanına aşağıdaki eklemeler uygulandı:
- RLS/ayrıcalık sertleştirmesi ve `rls_auto_enable()` fonksiyonunun API rollerinden çağrılmasının engellenmesi.
- Hesaplama senkronizasyonu için `calculation_records.deleted_at` tombstone alanı.
- Trendyol bağlantı kimlik bilgilerinin sunucu tarafında şifreli saklanması için `marketplace_connections`.
- Kullanıcıya özel AI raporları ve rakip fiyat gözlemleri için tablolar ve RLS politikaları.

Aktif Edge Functions:
- `profitlens-products`: desteklenen pazaryerlerinden ürün bağlantısı ekleme, listeleme ve silme.
- `profitlens-ai-research`: kullanıcının sağladığı ürün ve rakip gözlemlerini AI ile analiz etme.
- `profitlens-product-radar`: ürün fikri/kategori araştırması. Varsayılan olarak ücretli API anahtarı gerektirmeyen Bing, Google RSS ve DuckDuckGo aramalarını kullanır; Google/Bing otomatik tamamlama ile anahtar kelime fikirleri ve beş Türkiye pazaryerinde indekslenmiş bağlantı taraması sunar. İndeks bağlantısı sayıları satış, talep veya gerçek rakip sayısı değildir. İsteğe bağlı OpenAI modu yalnızca istek açıkça `provider: openai` gönderirse çalışır.
- `profitlens-trendyol`: Trendyol satıcı hesabı bağlantısı, ürün ve sipariş verisi alma.

**Sunucu yapılandırması tamamlanması gerekenler:**
- Product Radar ücretsiz modu için API anahtarı gerekmez. Diğer AI raporları ve isteğe bağlı OpenAI Product Radar modu için Supabase Edge Function secret `OPENAI_API_KEY` gerekir. OpenAI modu ücretli olabilir; Product Radar'da varsayılan olarak çağrılmaz.
- Trendyol API anahtarı ve parolası sunucu tarafında AES-GCM ile şifrelenir. Bunun için 32 baytlık Base64 anahtarın `TRENDYOL_CREDENTIALS_ENCRYPTION_KEY` adıyla Edge Function secret olarak tanımlanması gerekir.
- Google ile giriş akışı uygulamada hazırdır; Supabase Auth içindeki Google sağlayıcısının OAuth Client ID ve Client Secret bilgileri ayrıca yapılandırılmalıdır.
- Supabase Auth URL Configuration içinde web adresi `https://profitlens-web-public.vercel.app` ve Android geri dönüş adresleri `profitlens://auth/callback`, `profitlens://auth/reset` izinli yönlendirmeler olarak korunmalıdır. Web için `https://profitlens-web-public.vercel.app/**` de eklenmelidir.

AI araştırması şu an kullanıcının eklediği ürün bağlamı ve manuel rakip fiyat gözlemlerini analiz eder; günlük otomatik pazaryeri taraması henüz etkin değildir. Pazaryeri taraması için resmi API erişimi, zamanlayıcı ve ilgili sağlayıcı izinleri ayrıca tamamlanmalıdır.

## Yayın öncesi kontrol

- Gerçek Android cihazda kayıt, e-posta doğrulama, giriş, Google OAuth ve şifre sıfırlamayı deneyin.
- İki farklı hesapla yerel kayıt ayrımını ve bulut senkronizasyonunu doğrulayın.
- Trendyol API bilgileri ve AI API anahtarı tanımlandıktan sonra bağlantı/rapor testlerini çalıştırın.
- Supabase Auth leaked-password protection ayarı şu anda kapalı; yayına çıkmadan önce Dashboard'dan etkinleştirilmelidir.
- Play Console'da açıklama, ekran görüntüleri, içerik derecelendirmesi, veri güvenliği beyanı ve gizlilik politikası alanlarını tamamlayın.
