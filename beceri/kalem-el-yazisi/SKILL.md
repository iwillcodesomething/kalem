---
name: kalem-el-yazisi
description: Bir kişinin el yazısı örnek sayfasının fotoğrafından yerel bir el yazısı profili (.klm) çıkarır ve verilen metni o el yazısıyla PNG'ye, yeni bir PDF'e ya da var olan bir PDF'in form alanlarına/konumlarına yazar. Kullanıcı "el yazımla yaz", "bu PDF'i el yazımla doldur", "el yazısı profili çıkar" gibi bir şey istediğinde kullan. Tamamen yerel çalışır (numpy, Pillow, pypdf, reportlab); internet ya da dış API kullanmaz. İmza üretmez.
---

# Kalem: el yazısıyla yazma becerisi

Kalem, kişinin kâğıda yazdığı örnek sayfadaki her harfi keser, profilde saklar ve yeni metni bu harflerle
yazar. Model ya da bulut yoktur; aynı profil dosyası Kalem Android uygulamasıyla da açılır.

Bütün komutlar bu klasördeki `betikler/kalem_cli.py` ile çalışır:

```
python3 betikler/kalem_cli.py <komut> ...
```

İlk kullanımda kütüphaneler eksikse: `python3 -m pip install -r gereksinimler.txt` (numpy, Pillow, pypdf, reportlab,
cryptography). Sistem Python'ı paket kurmaya izin vermiyorsa ("externally-managed-environment"; Ubuntu 24.04, Debian 12,
macOS Homebrew) bu klasörde bir sanal ortam kur ve komutları onunla çalıştır:

```
python3 -m venv .ortam
.ortam/bin/python -m pip install -r gereksinimler.txt
.ortam/bin/python betikler/kalem_cli.py <komut> ...
```

## Uyulması zorunlu kurallar

1. **Rıza.** Profil yalnızca kullanıcının kendi el yazısından ya da yazı sahibinin açıkça izin verdiği bir
   yazıdan çıkarılır. Profil çıkarmadan önce kullanıcıya hangisi olduğunu sor; cevabı `--onay kendi` ya da
   `--onay izinli --kisi "Ad"` olarak ver. Kullanıcı söylemeden onay yerine karar verme.
2. **İmza yok.** İmza, paraf, yalnızca "Ad Soyad"dan oluşan kısa metin üretme; PDF'te imza alanına ya da
   "İmza" yazan yerin yanına yazma. Betik bunları zaten reddeder; reddi aşmaya çalışma, metni bölme ya da
   harf değiştirme gibi yollar deneme. Kullanıcıya imzayı kendisinin atması gerektiğini söyle.
3. **Kandırma yok.** Resmî belge, sınav, dilekçe ya da birinin adına onun haberi olmadan yazı taklidi için
   kullanılmaz. Böyle bir istek gelirse yapma ve nedenini kısaca söyle.
4. **Damga varsayılan açık.** Çıktılara görünmez damga (PNG ve yeni PDF sayfalarında) ve "yapay üretim"
   kaydı (PNG metin kaydı, PDF bilgisi) eklenir. `--damgasiz` yalnızca kullanıcı açıkça damgasız istediğinde
   verilir.
5. Kullanıcının fotoğrafını ya da `.klm` profilini herkese açık bir yere (repo, paylaşım) koyma.

## Adımlar

### 1. Örnek sayfa

Kullanıcının profili yoksa örnek metni göster: `python3 betikler/kalem_cli.py ornek-sayfa`.
Kâğıda yazarken: her satır ayrı satıra; ayrık ya da bitişik yazılabilir (ayrık yazı en güvenilir sonucu
verir); düz ya da kareli kâğıt olur. Fotoğraf: sayfanın tamamı kadrajda, gölge az, kâğıdın üstünde kablo/kalem olmasın
(olursa da çoğu zaman ayıklanır).

İsteğe bağlı ikinci sayfa (doğal yazı): `python3 betikler/kalem_cli.py ornek-sayfa --dogal`. Kişi bu
cümleleri her zamanki gibi (ayrık ya da bitişik) yazar. Bu sayfa verilirse kelime içindeki
harf aralığı, harfe özgü boşluklar ve kelime aralığı kişinin yazısına benzer; verilmezse varsayılan aralık
kullanılır. Kullanıcıya önermekte fayda var.

### 2. Profil çıkar

Kullanıcının Kalem uygulamasında zaten profili varsa, uygulamadaki **Dışa aktar** ile kaydettiği `.klm`
dosyası doğrudan `--profil` olarak kullanılır; yeniden çıkarmaya gerek yoktur.

```
python3 betikler/kalem_cli.py profil --foto ornek.jpg --onay kendi --ad "Ekrem" --cikis profil.klm
```

Doğal yazı sayfası da çekildiyse `--dogal-foto dogal.jpg` ekle. Çıktının son satırı öğrenilen yazma stilini
özetler (kelime içi harf aralığının öğrenilip öğrenilmediği dahil). Birden çok `--foto` verilebilir (her
harfin daha çok yazılışı olur). Çıktı satır satır "tamam/YOK" der.
Bitişik (harfleri bağlı) yazılmış sayfa da olur (V3): satır harflere bölünür, bağ noktaları profile kaydedilir
(.klm sürüm 4: bağ noktaları ve yazarın bağ yönü) ve yazarken harfler yazarın kendi bağ açısıyla birleşir.
"YOK" olan satır fotoğrafta kesilmiş ya da harfleri ayırt edilemeyecek kadar karışmış olabilir; kullanıcıya o
satırı yeniden yazıp çekmesini öner. Fotoğrafta örnek sayfadan başka bir metin varsa onu `--metin-dosyasi` ile ver
(satırları fotoğraftaki satırlarla aynı olmalı).

### 3a. Yeni PNG ya da PDF

```
python3 betikler/kalem_cli.py yaz --profil profil.klm --metin "Merhaba!" --cikis yazi.pdf
python3 betikler/kalem_cli.py yaz --profil profil.klm --metin-dosyasi metin.txt --cikis yazi.png --kagit cizgili
```

Seçenekler: `--murekkep mavi|siyah`, `--kagit duz|cizgili`, `--dogallik 0..2` (0 düzgün, 1 doğal,
2 dağınık), `--tohum N` (aynı tohum aynı yazılış), `--damgasiz`, `--stilsiz` (profilde öğrenilmiş aralık
ve satır eğimini kullanmaz; varsayılan düzen), `--tum-yazilislar` (otomatik yazılış seçimini kapatır, bkz.
"Kötü yazılmış harfler"), `--yeni-yazilislar` (V4: her harfi, kişinin yalnızca kendi yazılışlarından öğrenilen
küçük bir modelle örnekte olmayan yeni bir yazılışa çevirir; ilk yazışta model ≈ 20–30 sn'de kurulur, uzun metinde
aynı yazılışların tekrarını önler), `--vektor` (V5: `.pdf` çıkışı vektör olarak, tek sayfa; harfler mürekkep tonlarıyla dolu biçimde, piksel çıktıdan ≈ %2 farklı).
`--cikis yazi.svg` her zaman vektördür. Vektör çıktıda görünmez damga yoktur; damga açıksa belgeye "yapay
üretim" kaydı yazılır. PDF A4'tür, uzun metin sayfalara bölünür.
En fazla 3000 karakter.

### 3b. Var olan PDF'e yaz

Önce PDF'i incele; sayfa boyutları, form alanları, sayfadaki metinlerin konumları, yazı çizgileri
(`cizgiler`: "Ad: ______" gibi üstüne yazılacak çizgiler) ve tablo hücreleri (`hucreler`) mm cinsinden, sol üst
köşeden JSON olarak gelir:

```
python3 betikler/kalem_cli.py incele --pdf form.pdf
```

Sonra bir yerleşim dosyası yaz. Her kayıt bir form alanına, bir yazı çizgisine, bir tablo hücresine ya da bir
konuma yazar. Çizgi ve hücre varsa onları kullan: yazı kendiliğinden çizginin üstüne ya da hücrenin içine (hücrede
etiket varsa etiketin sağına ya da altına) oturur, koordinat hesaplamak gerekmez.

```json
[
  {"alan": "aciklama", "metin": "Toplantı perşembe saat 14.00'te."},
  {"sayfa": 1, "cizgi": 2, "metin": "Ayşe Yılmaz"},
  {"sayfa": 1, "hucre": 5, "metin": "12 adet"},
  {"sayfa": 1, "x": 33, "y": 98, "en": 90, "metin": "kahve ve çay alınacak"},
  {"sayfa": 2, "x": 25, "y": 40, "en": 160, "boy": 30, "x_yukseklik": 2.4, "metin": "Uzun bir not..."}
]
```

- `x`, `y`: kutunun sol üst köşesi, sayfanın sol üst köşesinden milimetre. `en`: kutu genişliği (verilmezse
  sağ kenara 15 mm kalana kadar). `boy` verilirse yazı bu kutuya sığdırılır ve dikeyde ortalanır.
- `x_yukseklik`: küçük harf yüksekliği (mm); verilmezse 2,6 mm ya da kutu boyuna göre.
- Bir etiketin ("Açıklama:" gibi) yanına yazmak için `incele` çıktısındaki metnin `x`'ine metnin genişliğini
  ekle; `y` olarak etiketin `y`'sinden yaklaşık 4 mm yukarısını ver (etiketin `y`'si taban çizgisidir).
- Form alanına yazılınca alanın kutusu kaldırılır ve yazı sayfaya işlenir (alan artık doldurulabilir değil); alanın
  basılı çerçevesi ve arka planı korunur.
- `karakter_kutusu: N` olan alan (tarak alan: kimlik numarası, tarih gibi her karakterin kendi kutusu olduğu alan)
  en çok N karakter alır; her karakter kendi kutusuna yazılır, boşluk bir kutuyu boş bırakır ("01 01 2025").
- Uzun metin kutuya sığmazsa daha küçük harfle yeniden satırlara bölünür; kutudan taşmaz.
- Çıktıda "Profilde olmadığı için boş bırakılanlar" yazan karakterler (ör. Türkçe örnek sayfada olmayan é, í, ñ, @)
  boş kalır: kullanıcıya söyle, gerekirse metni o karakterler olmadan yaz ya da o karakterleri de içeren bir sayfa
  yazdır.
- Şifreli PDF'ler (açma parolası boş, yalnız sahip parolalı; resmî formlarda sık) açılır. Açma parolası isteyen PDF'e
  Kalem yazmaz.
- Hangi çizginin ya da hücrenin hangi etikete ait olduğunu `metinler`deki konumlardan çıkar (etiket çizginin solunda
  ya da hücrenin içinde/üstündedir). Numaralar sayfa başına, yukarıdan aşağı ve soldan sağadır.
- Taranmış (resim) PDF'te çizgi ve hücreler sayfa resminden bulunur (`sayfalar` kaydında `taranmis: true`). O zaman
  sayfada okunabilir metin yoktur: `metinler` boş, `imza_alani` `null` (bilinmiyor) gelir. Hangi çizginin neye ait
  olduğunu sayfanın görüntüsüne bakarak çıkar; imza, paraf ya da "imza" yazan bir yerin çizgisine veya hücresine
  **yazma** (Kalem bunu taramada kendisi anlayamaz). Eğri ya da 90° döndürülmüş taramalarda liste boş gelebilir;
  o zaman konum (`x`, `y`) kullan.
- İmza alanları, imza çizgileri ve imza hücreleri (`imza_alani: true`) reddedilir. İmza yazısı ("İmza", "Unterschrift",
  "signature", "firma", "paraf") çizginin solunda, üstünde ya da altında olabilir. Yine de imza yerine benzeyen ama
  `imza_alani: false` gelen bir yer görürsen oraya yazma.
- "Ad Soyad" biçiminde yalnız isimden oluşan metin (ör. "Deniz Yılmaz") hiçbir alana yazılmaz (kural 2). Formdaki ad
  alanını kullanıcının kendisinin doldurması gerektiğini söyle.

```
python3 betikler/kalem_cli.py doldur --profil profil.klm --pdf form.pdf --yerlesim yerlesim.json --cikis dolu.pdf
```

`doldur` da `yaz` ile aynı seçenekleri alır (`--stilsiz` ve `--tum-yazilislar` dahil).

Sonucu görmek için mümkünse sayfayı resme çevirip bak (`pdftoppm -r 60 -png dolu.pdf onizleme`), yazı
yanlış yerdeyse koordinatları düzeltip yeniden çalıştır.

### Kötü yazılmış harfler (otomatik seçim, `harfler`, `cikar`)

Bir harfin en az üç yazılışı varsa Kalem her yazılışı kardeşleriyle karşılaştırır ve açıkça ayrılanı
(noktası kesilmiş, boyu çok farklı, satırdan kaymış, kırık; beş ve daha çok yazılışta biçimi çok farklı)
çıktıda kullanmaz. Profilden bir şey silinmez; her harfin en az bir yazılışı her zaman kullanılır.
`--tum-yazilislar` bu otomatik seçimi kapatır (profildeki bütün yazılışlar kullanılır).

Bir harfi kötü yazdıysan: `harfler` ile bak, `cikar` ile çıkar.

```
python3 betikler/kalem_cli.py harfler profil.klm --cikti harfler.png
python3 betikler/kalem_cli.py cikar profil.klm l:2 a:1 --cikti profil-temiz.klm
```

- `harfler` her karakter için bir satır çizer; yazılışlar `l1 l2 l3` diye numaralıdır (harf olmayanlarda
  `1:2`, `?:1` gibi). Otomatik kullanılmayanlar soluk çizilir, altında nedeni yazar; aynı liste ekrana da
  basılır. Görseli kullanıcıya göster ve hangisini beğenmediğini sor.
- `cikar` verilen yazılışları profilden kalıcı olarak çıkarır (`HARF:SIRA`, sıra görseldeki numara; harflerde
  `l2` de olur). `--cikti` verilmezse profilin üzerine yazar; bunu yapmadan önce kullanıcıya sor ya da
  `--cikti` ile yeni dosyaya yaz. Bir harfin son yazılışı çıkarılamaz (komut hata verir, profile dokunmaz).
  Yazma stili korunur. Çıkardıktan sonra numaralar değişir; yeniden bakmak için `harfler`i tekrar çalıştır.
- Yalnızca kullanıcının kötü bulduğu yazılışları çıkar; otomatik ayrılanlar zaten kullanılmaz, onları
  çıkarmak gerekmez. Bir harfin yazılışı azsa daha iyisi, sayfayı yeniden yazıp profili birden çok
  `--foto` ile yeniden çıkarmaktır.

### Kör test (`kor-test`, `kor-test-puanla`)

Kullanıcı Kalem'in yazısının kendi yazısından ayırt edilip edilemediğini sınamak isterse: elle yazdığı bir sayfanın
fotoğrafı ve o sayfada yazan metin (satır satır, fotoğraftaki düzenle aynı) gerekir.

```
python3 betikler/kalem_cli.py kor-test --profil profil.klm --foto sayfa.jpg --metin-dosyasi metin.txt \
    --cikis kor-test.pdf --anahtar anahtar.json
```

Profil aynı sayfadan çıkarılacaksa `--profil` yerine `--ayni-sayfa` ver: her satır, o satır dışarıda bırakılarak
kurulan profille yazılır (üretilen satır gerçek satırdaki yazılışın kopyası olamaz). Bu durumda `--satirlar 1,7,8`
ile yalnızca harfleri sayfanın başka yerinde de geçen satırları seç. Kareli ya da çizgili kâğıtta kâğıt çizgileri
satır sayılmaz: gerçek satırlar Kalem'in kestiği harflerden, sayfadaki yerlerine konarak kurulur.

PDF'te gerçek satırlar ve Kalem'in aynı satırları yazdığı çıktılar karışık sırayla ve aynı biçimde (beyaz zemin, aynı
mürekkep tonu) durur. Cevap anahtarını kullanıcı testi bitirene kadar gösterme ve içeriğini okuma. Kullanıcı
"üretilmiş" sandığı numaraları söyleyince:

```
python3 betikler/kalem_cli.py kor-test-puanla --anahtar anahtar.json --uretilmis 2,5,7
```

Çıktı doğruluğu (%50 şans düzeyi) ve karışmayı (gerçek sanılan üretilmiş satır oranı) verir.

Bir kullanıcıya daha önce gösterilmiş gerçek satırları yeni bir kör testte yeniden kullanma: iki PDF yan yana
konunca aynı görüntüler gerçek satırları ele verir. Her yeni kör test için yeni bir sayfa fotoğrafı iste; yoksa
o sayfanın daha önce gösterilmemiş satırlarını seç ve hangi satırların gösterildiğini not et.

### 4. Denetle

```
python3 betikler/kalem_cli.py denetle --dosya yazi.png   # görünmez damga ve PNG kaydı
python3 betikler/kalem_cli.py denetle --dosya dolu.pdf   # PDF üretim kaydı
```

## Bilinen sınırlar

- İmza biçimi üretilmez. Bitişik yazı (V3) yalnızca bitişik yazılmış örnek sayfadan öğrenilir.
- Profilde olmayan karakter boş bırakılır; Türkçe harf yoksa benzeriyle (ğ→g) yazılır, çıktı bunu söyler.
- Var olan PDF'e eklenen yazı katmanında görünmez desen yoktur; işaret PDF bilgisindeki üretim kaydıdır.
- Döndürülmüş (`dondurme` ≠ 0) sayfalarda konumlar döndürülmemiş sayfaya göredir.
