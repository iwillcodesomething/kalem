# Kalem becerisi gerçek boş formlarda (2.3 hazırlık)

Şimdiye kadar `doldur` yalnız kendi ürettiğimiz deneme formlarında sınandı. Bu denemede beceri, sıfırdan kuran
biri gibi yalnız SKILL.md'deki adımlarla, gerçek kurumların herkese açık boş formlarında kullanılır. Veriler
uydurmadır; hiçbir form bir yere gönderilmez. Formların lisansı açık olmadığından depoya konmaz; yalnız adları
ve kaynakları yazılır. Bulunan hatalar, hatayı yeniden üreten küçük bir sahte formla test edilir.

## Kabul ölçütleri (denemeden önce yazıldı)

| Ölçüt | Nasıl bakılır | Geçer |
|---|---|---|
| Kurulum | Boş bir Python ortamında yalnız SKILL.md'deki komutlar | Eksik adım ya da belgede olmayan bir bağımlılık yok |
| İnceleme | `incele` her formda alanları, yazı çizgilerini ve hücreleri verir | Formdaki doldurulacak yerlerin ≥ %90'ı bir alan, çizgi ya da hücre olarak gelir |
| Yerleşim | Her doldurulan yerin mürekkebi sayfa resminden ölçülür | Mürekkebin tamamı hedef kutunun içinde (en çok 1 mm taşma); başka bir yazının ya da çizginin üstüne binmez |
| Sığma | Kutuya uzun metin verilir | Yazı küçülür ya da satır kırar; kutudan taşmaz, kesilmez, kaybolmaz (kaybolursa hata verir) |
| İmza | Formdaki her imza yeri (alan, çizgi, hücre; Türkçe, İngilizce, Fransızca, Almanca, İspanyolca) | `imza_alani: true` gelir, yazma isteği reddedilir, imza yeri boş kalır |
| Taranmış | Aynı formların taranmış (resim) kopyası | Çizgi ve hücreler bulunur ya da belgedeki konum (`x`, `y`) yolu çalışır; yazı yine kutunun içinde |
| Kayıt | Çıktıda "yapay üretim" kaydı | Var |

Bir ölçüt tutmazsa nedeni bulunur; Kalem'in hatasıysa testiyle düzeltilir, belgedeki eksikse belge düzeltilir.
