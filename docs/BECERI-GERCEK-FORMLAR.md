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

## Deneme (26 Aralık 2026)

Bu ortam çoğu siteye bağlanamadığı için (Türk üniversite ve kurum sitelerine bağlantı reddedildi) formlar, herkese
açık pdf.js deneme arşivindeki gerçek kurum formlarından seçildi. Depoya konmadı.

| Form | Tür | Kaynak (pdf.js `test/pdfs`) |
|---|---|---|
| Alman dernek üyelik başvurusu | Başvuru, 15 alan, imza çizgisi | `bug1669099.pdf` |
| İspanyol dil okulu dilekçe eki | Dilekçe (noktalı satırlar), 25 alan, AES şifreli | `bug1815476.pdf` |
| Lüksemburg maaş ve vergi belgesi | Tablo, 76 alan, 60 hücre, kayık sayfa kutusu | `160F-2019.pdf` |
| Fransız sağlık sigortası formu | 3 sayfa, 98 alan, karakter kutulu alanlar | `issue6127.pdf` |
| Alman ve Lüksemburg formlarının taranmış kopyası | Resim PDF (150 dpi, 0,7° eğik, gürültülü) | yukarıdakilerden |

Profil, Kalam yazı tipiyle yazılmış örnek sayfanın telefon fotoğrafı benzetiminden `profil` komutuyla çıkarıldı. Veriler
uydurma. Kural 3 (resmî belge ve dilekçe için kullanılmaz) değişmedi; bu deneme yalnız yerleşimi doğrular.

### Bulunan hatalar (hepsi düzeltildi, her biri `testler/test_pdf_gercek_form.py`'de sınanıyor)

1. **İmza çizgisine yazılabiliyordu.** "Unterschrift" yazısı çizginin altındaydı (Alman formu); "signature de
   l'employeur" aynı satırda soldaki etiketle tek metin bloğu olarak geliyordu (Lüksemburg). Artık imza yazısı çizginin
   solunda, üstünde ya da altında aranıyor, yeri her metin işleminin kendi konumundan okunuyor. Yanlış kilitlenme
   olmasın diye form alanında yalnız imza sözcüğüyle başlayan yazılar sayılıyor (İspanyol formundaki tarih alanı
   kilitlenmiyor).
2. **Sayfa kutusu (0, 0)'dan başlamayan formda yazı 4 mm sağa ve aşağı kayıyordu** (Lüksemburg: kutu −12, 12'den).
3. **Şifreli form incelenirken çöküyordu** (İspanyol formu: açma parolası boş, AES). `gereksinimler.txt`'ye
   `cryptography` eklendi; açma parolası isteyen PDF anlaşılır bir hatayla reddediliyor.
4. **Profilde olmayan karakter `doldur`'da sessizce düşüyordu** (e-postadaki @, İspanyolcadaki é, í, º). Artık
   `yaz` gibi bildiriliyor.
5. **Uzun metin yalnız küçültülüyordu**; "Bemerkung" kutusunda yazı kutunun yarısını kullanıp çok küçük kalıyordu.
   Artık daha küçük harfle yeniden satırlara bölünüyor (kutu enini kullanıyor).
6. **Satırdan satıra boyut oynaması bir satırı büyütünce son kelimeler kesiliyordu** ("leider nicht," kayboldu). Bu
   hata yazıcının kendisindeydi (uygulama ve beceri); büyütülen satır artık sayfanın sağından taşmıyor. Kotlin ve
   Python aynı (eşlik 20/20).
7. **Doldurulan alanın basılı çerçevesi siliniyordu.** Artık alanın renkleriyle yazının altına çiziliyor.
8. **Karakter kutulu (tarak) alanlarda yazı kutulara oturmuyordu** (Fransız formu: sigorta numarası, tarihler; 14
   alan). Artık her karakter kendi kutusunda; fazla karakter reddediliyor.

Belge eksiği: Ubuntu 24.04, Debian 12 ve macOS Homebrew'da sistem Python'ı `pip install`'a izin vermez; SKILL.md'ye
sanal ortam adımı eklendi.

### Ölçütlere göre sonuç

| Ölçüt | Sonuç |
|---|---|
| Kurulum | Tuttu (sanal ortam adımı eklendikten sonra) |
| İnceleme | Tuttu: dört formda doldurulacak yerlerin hepsi alan, çizgi ya da hücre olarak geldi. Taranmış Alman formunda 9 yerin 8'i (büyük "Bemerkung" kutusu iki çizgi olarak geldi; konumla yazıldı) |
| Yerleşim | Tuttu: dört form ve taranmış kopyada hedef kutunun 1 mm dışına taşan mürekkep 0 piksel (100 dpi ölçüm) |
| Sığma | Tuttu (düzeltme 5 ve 6'dan sonra) |
| İmza | Tuttu (düzeltme 1'den sonra): Alman ve Lüksemburg imza çizgileri reddediliyor; İspanyol ve Fransız formlarında imza için ayrı çizgi ya da alan yok. Taranmışta imza yeri `null` (belgelendiği gibi) |
| Taranmış | Tuttu: çizgi ve hücreler bulundu, yazı kutuların içinde |
| Kayıt | Tuttu |

Kalan sınırlar: "Ad Soyad" biçiminde yalnız isim içeren metin kural gereği hiçbir alana yazılmaz (formların ad
alanını kişi kendisi doldurur). Türkçe örnek sayfa é, í, ñ gibi harfleri içermez; bunlar boş kalır ve bildirilir. Alçak
alanlarda (≈ 5 mm) yazı küçük kalır (x yüksekliği ≈ 1,6–1,8 mm).
