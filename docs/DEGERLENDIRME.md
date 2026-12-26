# Ölçüm

`./gradlew :core:degerlendir` her derlemede çalışır; sonuç GitHub Actions özetine ve Release'e
(`olcum.md`) konur. Aşağıdaki sayılar V0 dalındaki ölçümdür.

## Yöntem

Gerçek kişilerin yazısını depoya koymamak için 6 açık lisanslı el yazısı yazı tipi "yazar" sayıldı:
Caveat, Kalam, Patrick Hand, Indie Flower, Architects Daughter, Shadows Into Light.

1. Her yazar için örnek sayfa çizilir; her harf ayrı ayrı rastgele eğim, ölçek ve kaymayla basılır.
2. Sayfaya fotoğraf bozulması eklenir: **hafif** (1,2° eğim, gölge, gürültü) ve **kaba** (3° eğim, koyu gölge,
   güçlü gürültü, bulanıklık), sonra JPEG olarak sıkıştırılır.
3. Kalem sayfadan harf bankasını çıkarır, yeni bir Türkçe metni yazar.
4. Üretilen yazı **yeniden ayrıştırılır** ve harfleri, aynı yazarın bağımsız ikinci örnek sayfasıyla ve diğer
   5 yazarla karşılaştırılır (32×32 harf görüntülerinin normalleştirilmiş çapraz ilintisi).
5. En yüksek benzerlik hangi yazardaysa çıktı o yazara atanır.

## Sonuçlar

Harf çıkarma:

| Bozulma | Eşlenen satır | Kesilen harf | Doğru karaktere atanan |
|---|---|---|---|
| Yok | 60 / 60 | 852 / 852 | %99,8 |
| Hafif | 59 / 60 | 842 / 852 | %99,6 |
| Kaba | 59 / 60 | 842 / 852 | %91,6 |
| Telefon: masada eğik çekim, lamba | 59 / 60 | 842 / 852 | %96,0 |
| Telefon: aynısı, loş oda | 59 / 60 | 842 / 852 | %91,7 |
| Kareli defter: spiral delik, kablo, soluk kalem | 60 / 60 | 852 / 852 | %99,5 |

"Kaba" ve "loş oda" satırları histerezis eşiği (K-15) eklenince yaklaşık 2 puan düştü; karşılığında soluk
kalem çizgileri artık kopmuyor ve kareli defter durumu %99,5'e çıktı.

"Telefon" satırlarında sayfa koyu bir masanın üstüne yamuk açıyla, köşesi kararan lamba ışığıyla ve sıcak
renkle yerleştirilip JPEG yapılır; Kalem önce kâğıdı bulur, perspektifi düzeltir, sonra harfleri keser.
Emülatörde aynı yol gerçek Android çözücüsüyle de sınanır (EXIF yönü, HDR fotoğraf, siyah kare).

Yazar tanıma: **6 / 6**. Ortalama benzerlik: kendi yazarıyla 0,969, en yakın başka yazarla 0,721.

Görünmez damga (eşik 7): ham 31,9; JPEG 85 → 28,1; JPEG 60 → 25,4; kırpılmış 31,9 (hepsi bulundu).
Yeniden boyutlandırma (K-29'dan sonra; önce yarı boyutta 3,0, bulunamıyordu): yarı boyut 22,0 (ölçek 0,500);
0,7'ye küçültülüp JPEG 80 → 18,9; üçte biri 20,1; 1,5 kat büyütülmüş 29,2 (hepsi bulundu, ölçek doğru kestirildi).
Damgasız görseller 3,7–4,2, damgasız yarı boyut 3,8 (yanlış alarm yok). `./gradlew :core:degerlendir`.

## Gerçek fotoğraf: Ekrem'in S25+ örnek sayfası (17 Aralık 2026)

Kareli spiral defter, kâğıdın üstünde kablo, kâğıt kadrajın kenarına değiyor, bazı harfler soluk. Fotoğraf
depoya konmadı; yerelde `./gradlew :core:tani` ile ölçüldü (142 harf bekleniyor):

| Sürüm | Eşlenen satır | Doğru karaktere atanan harf |
|---|---|---|
| 0.1.4 | 6 / 10 | 71 / 142 (rakam satırı noktalama sanıldı, 4 satır bulunamadı) |
| K-15 sonrası | 10 / 10 | 142 / 142 (2 "ö" harfinde iki noktadan biri eksik) |

"Doğru" sayımı kesilen harflerin tek tek gözle denetlenmesiyle yapıldı.

## Yazma davranışı (V2)

Yöntem: profille yazılan sayfa, gerçek fotoğraf gibi yeniden ayrıştırılır; ölçülen aralık, taban oynaması,
satır eğimi ve satır aralığı gerçek sayfanınkiyle karşılaştırılır (5 tohum ortalaması). Göreli fark
|üretilen − gerçek| / max(gerçek, 0,1); 0,1 x yüksekliğinden küçük farklar gözle seçilmez.

**Ekrem'in sayfası** (yalnızca örnek sayfa; doğal yazı sayfası henüz yok, bu yüzden kelime içi harf aralığı
öğrenilemedi). 20 tohumun ortalaması: 5 tohumluk ölçüm ±%3 oynuyor (aynı profilde %6 ile %13 arası görüldü);
V2 ilk yayımlandığında verilen %7, 5 tohumluk iyi bir ölçümdü.

| Özellik (x yüksekliği cinsinden) | Gerçek | V1 | V2.1 |
|---|---|---|---|
| Harfler arası boşluk (örnek sayfa) | 1,000 | 0,947 | 0,913 |
| Boşluk oynaması | 0,285 | 0,134 | 0,271 |
| Taban oynaması | 0,143 | 0,056 | 0,131 |
| Satır eğimi oynaması (°) | 0,776 | 0,546 | 0,868 |
| Satır aralığı | 3,402 | 3,216 | 3,316 |
| Satır başı oynaması | 1,115 | 0,180 | 0,925 |
| **Ortalama göreli fark** | | %40 | **%9** |

**Yazı tipi yazarları** (örnek sayfa + doğal yazı sayfası; "gerçek" bağımsız bir sayfadan; ayrıntı `olcum.md`):

| Yazar (harf boşluğu, satır eğimi) | V1 fark | V2 fark | K-36 sonrası |
|---|---|---|---|
| Caveat (dar, ±1,2°) | %35 | %11 | %12 |
| Kalam (geniş, ±0,4°) | %39 | %15 | **%9** |
| Patrick Hand (orta, ±2,0°) | %28 | %28 | %28 |

K-36: satır başı oynaması, kelimeli (doğal yazı) satır varsa yalnızca onlardan öğrenilir (Kalam satır başı:
gerçek 0,198, önce 0,307, sonra 0,167). Patrick Hand'deki kalan fark yazı tipi yapaylığı: deneme sayfalarında
satır başı hiç oynamıyor, ölçülen oynama yalnızca ilk harfin yazı tipindeki sol boşluğu (B, A, Y, P… harften
harfe farklı); gerçek bir yazarda satır başı gerçekten oynar. Ekrem'in sayfasında (yalnızca örnek sayfa,
kelimeli satır yok) değişiklik yok.

Kelime içi harf aralığı V2'de gerçeğe %5–15 yakın (Kalam: gerçek 1,00, V1 0,21, V2 0,97). Patrick Hand'de
bütün özellikler iyileşti; yalnız satır başı oynaması (gerçek 0,08, V2 0,30) fazla tahmin edildi, çünkü
örnek sayfada satır başındaki ilk harfin sol boşluğu harften harfe değişiyor.

Ölçmediklerimiz: kör insan testi (yol haritasındaki ≥ %40 karışma ölçütü) henüz yapılmadı.

## Bu ölçüm neyi göstermez

- **İyimser.** Yazı tipinde aynı harf hep aynı biçimdedir; gerçek el yazısında her yazılış farklıdır ve
  harfler birbirine daha çok değer. Gerçek sayfalarda harf çıkarma oranı düşük olabilir.
- **Gerçek kamera ölçülmedi.** Perspektif benzetimle ölçüldü; gerçek kamera, parlama, çizgili defter ve kurşun kalem
  denenmedi. Bunlar S25+ denemesinde ölçülecek (S25-DENEME.md).
- **İnsan algısı ölçülmedi.** Benzerlik sayısı, çıktının bir insana "onun yazısı" gibi görünüp görünmediğini
  söylemez. V2'de kör test planlandı.

## Harf yazılışlarının kalitesi (V2.1)

Bir harfin en az üç yazılışı varsa kardeşlerinden açıkça ayrılan yazılış çıktıda kullanılmaz (K-18).

- **Temiz sentetik sayfalar** (6 yazar, hafif bozulma): ayrılan yazılış ≤ %3 (test: `kaliteBozukYazilisi…`).
- **Bozuk yazılış** (noktası silinmiş i, yarı boyda a, satırdan kaymış e): üçü de ayrılır, başka sorun eklenmez.
- **Örnek + doğal sayfalı Kalam profili:** 351 yazılıştan 20'si ayrıldı; bakıldığında bunlar doğal sayfada yanlış
  harfe atanmış kesimlerdi (benzerlik 0,02–0,55). Yani bu denetim doğal sayfadaki kesme hatalarını da süzüyor.
- **Ekrem'in sayfası:** 142 yazılıştan 2'si otomatik ayrıldı: noktası kesilmemiş bir `j` ve ötekilerden belirgin
  küçük bir `n` (`./gradlew :core:kalite -Pfoto=…`).
- **Sınır:** Ekrem'in "kötü yazdım" dediği `l` (alttan çaprazlanan ikinci yazılış) otomatik yakalanmadı. Üç
  yazılışta biçim karşılaştırması hangisinin kötü olduğunu güvenilir söyleyemiyor (o yazılış kardeşlerine en çok
  benzeyenlerden biriydi). Bu yüzden kullanıcı "Harflerim" ekranında (becerede `harfler` / `cikar`) bir
  yazılışı kendisi çıkarabilir. Bir harften ne kadar çok yazılış olursa (doğal sayfa, ek sayfalar) otomatik
  seçim o kadar güvenilir olur; beş ve üstünde biçim farkı da hesaba katılır.

## Bitişik yazı (V3)

Gerçek bitişik el yazısı örneğimiz henüz yok; ölçüm 6 açık lisanslı bitişik yazı tipiyle çizilmiş, gölgeli ve
gürültülü sayfalarla yapıldı (`./gradlew :core:bitisik`, yöntem ve doğru sayılma ölçütü K-19'da). V2.1'de bu
sayfalarda doğru bölünen harf **%27,5** idi; gerçekten bitişik yazı tiplerinde %0. Tablo 1.1 sonrasıdır ve üç ayar metniyle ölçülür (K-21). Aynı üç metinle 1.0'da toplam %92,7, denetim %91,8, g/ğ %99, ç %82, büyük harf %94 (denetimde %87) idi; V3'te iki metinle %92,4 / %91,2.

| Yazı tipi | Doğru bölünen harf | Bağ payı olmadan | Eşlenen satır |
|---|---|---|---|
| DancingScript | 500/520 (96%) | 94% | 13/13 |
| GreatVibes | 475/520 (91%) | 89% | 13/13 |
| Allura | 505/520 (97%) | 94% | 13/13 |
| Sacramento | 457/520 (88%) | 64% | 13/13 |
| KaushanScript | 507/520 (98%) | 98% | 13/13 |
| Courgette | 520/520 (100%) | 100% | 13/13 |
| **Toplam** | 2964/3120 (95.0%) | 89.9% | |

Denetim metni (yöntem ayarlanırken hiç kullanılmadı):

| Yazı tipi | Doğru bölünen harf |
|---|---|
| DancingScript | 212/225 (94%) |
| GreatVibes | 195/225 (87%) |
| Allura | 222/225 (99%) |
| Sacramento | 189/225 (84%) |
| KaushanScript | 215/225 (96%) |
| Courgette | 225/225 (100%) |
| **Toplam** | 1258/1350 (93.2%) |

Harf sınıflarına göre doğru bölünen (tüm yazı tipleri):

| Sınıf | Ayar metinleri | Denetim metni |
|---|---|---|
| g, ğ | 132/132 (100%) | 35/36 (97%) |
| ç, Ç | 69/78 (88%) | 29/36 (81%) |
| Büyük harf | 114/114 (100%) | 27/30 (90%) |

- K-28'den önce (nokta/virgül ve uzantı uyumu yokken): ayar %93,7, denetim %92,4; Sacramento %84,8 / %82,2;
  ç %85 / %81. Sacramento ayar metninde hedefin (≥ %88) bir harf altında kaldı (457/520); denetimde %84.

- "Bağ payı olmadan" sütunu, iki harf arasındaki bağ çizgisinin hangi harfe verildiğini de hata sayan katı ölçüdür.
- Kaushan Script ve Courgette'te harflerin çoğu zaten ayrık. Gerçekten bitişik dört yazı tipinin ortalaması ayar
  metninde ≈ %93, denetim metninde ≈ %91.
- Ekrem'in (ayrık yazılmış) S25+ sayfası V3'te de 142/142; V2.1 ile aynı.
- Bağlı yazma: DancingScript sayfasından çıkarılan profilde 341 yazılıştan ~310'u bağ noktası taşıyor; aynı profil
  bağ noktaları silinerek yazıldığında harfler ayrı ayrı, V3'te bağ çizgileriyle birleşik çıkıyor
  ([örnek](ornekler/v3-bitisik.jpg)). Bu, gerçek bir kişinin bitişik yazısıyla kör test değildir.

## Bağ yönü (1.3)

Profil üç ayar metninden çıkarılır; denetim metnindeki gerçek bağların açısıyla, profille çizilen bağın açısı
karşılaştırılır (`KALEM_BAG=1 ./gradlew :core:bitisik`, yöntem K-23). Yalnızca gerçekten bitişik 4 yazı tipi.

| Yazı tipi | Bağ sayısı | Yatay çizimde ortalama açı farkı | Öğrenilmiş yönle | İyileşme |
|---|---|---|---|---|
| DancingScript | 166 | 26.1° | 8.3° | %68 |
| GreatVibes | 144 | 30.4° | 11.7° | %62 |
| Allura | 127 | 28.3° | 8.0° | %72 |
| Sacramento | 167 | 29.1° | 10.6° | %63 |
| **Toplam** | 604 | 28.4° | 9.7° | %66 |

| DancingScript | 166 | 25.8° | 10.6° | %59 |
| GreatVibes | 143 | 29.1° | 10.9° | %62 |
| Allura | 127 | 26.7° | 10.7° | %60 |
| Sacramento | 167 | 29.5° | 12.4° | %58 |
| **Toplam** | 603 | 27.8° | 11.2° | %60 |

Dönüş (eğrilik):

| Yazı tipi | Bağ | Düz çizimde dönüş farkı | Harf ortancası yönüyle | Karşı uca göre yönle (K-32) | İyileşme |
|---|---|---|---|---|---|
| DancingScript | 106 | 30.7° | 18.6° | 12.7° | %58 |
| GreatVibes | 27 | 35.0° | 19.5° | 19.4° | %45 |
| Allura | 62 | 17.6° | 17.3° | 16.1° | %9 |
| Sacramento | 137 | 35.5° | 14.5° | 12.9° | %64 |
| **Toplam** | 332 | 30.6° | 16.7° | 14.0° | %54 |

- K-30'dan sonra (yön her harfin kendi mürekkebinden, tek yandan): uçlardaki açı farkı yatay çizime göre %60 az
  (önceki iki yanlı ölçüyle %66; iki ölçünün "gerçek" değeri farklı olduğundan doğrudan karşılaştırılamaz).
- Dönüş: bağın sağ ucundaki yön ile sol ucundaki yön arasındaki fark (eğriliğin ölçüsü), gerçeği her iki harfin
  kendi mürekkebinden ölçülür. 1.3'teki iki yanlı yönle 29,2°, düz çizimde 30,6° idi (%4); K-30'la 16,7° (%45);
  K-32'yle (yön karşı ucun yüksekliğine göre seçilir) **14,0° (%54)**, hedef (%50) tuttu. Allura'da bağlar zaten
  az kıvrık (%9).

- Ayrık sayfa (Ekrem'in S25+ sayfası) 142/142; bölme sonuçları değişmedi, bağ yönü yalnızca ek bilgi.
- Gerçek bir kişinin bağlarıyla ölçülmedi.

## Yeni yazılışlar (V4)

Her yazar için eğitim sayfası (B1) ve hiç görülmemiş ikinci sayfa (B2). B2'deki her yazılış için B1'den bir
yazılış ya olduğu gibi alınır (kopya, eski davranış) ya da modelle yeniden üretilir (`./gradlew :core:yazilisModeli`,
yöntem K-24, kat 0,5).

- **Yenilik:** yazılışın B1'deki en benzer yazılışa benzerliği. Kopya 1'dir; gerçek B2 yazılışları ≈ 0,976.
- **Ayırt etme:** gerçek (B2) ve aday yazılışlar karıştırılır, her birinin türü en yakın komşusunun türüyle
  tahmin edilir. %50 = ayırt edilemez.
- **Rastgele bükme:** aynı toplam büyüklükte ama öğrenilmemiş (her düğüm bağımsız) bükme; öğrenilen yapının
  katkısını görmek için.

| Yazar | Çift | Bileşen | Eğitim | Gerçek yenilik | Kopya | Üretilmiş yenilik | Ayırt etme (kopya) | Ayırt etme (üretilmiş) | Ayırt etme (rastgele bükme) | Tanınan yazar |
|---|---|---|---|---|---|---|---|---|---|---|
| Caveat | 87 | 10 | 871 ms | 0.975 | 1.000 | 0.975 | 60% | 48% | 45% | Caveat |
| Kalam | 87 | 10 | 602 ms | 0.982 | 1.000 | 0.981 | 55% | 49% | 46% | Kalam |
| PatrickHand | 87 | 10 | 749 ms | 0.979 | 1.000 | 0.984 | 60% | 47% | 45% | PatrickHand |
| IndieFlower | 87 | 10 | 796 ms | 0.971 | 1.000 | 0.973 | 58% | 45% | 52% | IndieFlower |
| ArchitectsDaughter | 87 | 10 | 592 ms | 0.974 | 1.000 | 0.977 | 60% | 41% | 48% | ArchitectsDaughter |
| ShadowsIntoLight | 87 | 10 | 656 ms | 0.977 | 1.000 | 0.977 | 58% | 44% | 51% | ShadowsIntoLight |
| **Toplam** | | | | 0.976 | 1.000 | 0.978 | 59% | 46% | 48% | 6/6 |

Bir satır (41 karakter, Caveat): modelle 15 ms, modelsiz 9 ms (model önbellekte).

- Ekrem'in gerçek sayfasında (depoda değil) model kuruluyor: 142 harf, 83 çift, 10 bileşen, eğitim 2,8 sn (K-33 öncesi; hızlı hizalamayla yaklaşık 0,5 sn).
- Rastgele bükme de ayırt edilemiyor (%48): deneme yazarlarının yazılışları arasındaki fark yapay olduğu için
  bu veri öğrenilen yapıyı sınamaya yetmiyor. Gerçek bir kişinin iki sayfasıyla ölçülmeli.

### Gerçek sayfada doğrulama (K-35)

Ekrem'in gerçek sayfası (depoda değil) kendi içinde bölündü: her harfin yazılışları rastgele iki yarıya ayrıldı,
model yalnızca A yarısından öğrendi, B yarısı hiç görülmemiş gerçek yazılışlar (20 bölme, 580 karşılaştırma,
`KALEM_FOTO=... ./gradlew :core:yazilisModeli`). Harf başına 2–3 yazılış olduğu için 1-NN ayırt etme kurulamıyor;
iki ölçüt: **yenilik** (adayın A'daki en benzer yazılışa benzerliği; gerçek B ne kadarsa o kadar olmalı) ve
**okunurluk** (A'nın tüm harfleri içinde en benzeri aynı harf mi).

| Aday | Yenilik | Okunurluk |
|---|---|---|
| Gerçek B yazılışları | 0.816 | 82% |
| Kopya (eski davranış) | 1.000 | 100% |
| Model, önceki ayar (sınır %30, kat 0,5) | 0.930 | 100% |
| **Model, yeni ayar (sınır %60, kat 1,0)** | **0.853** | **93%** |
| Model, sınır %60, kat 2,0 | 0.820 | 85% |
| Rastgele bükme, kat 2,0 | 0.845 | 90% |

- Önceki ayarda üretilen yazılışlar gerçek oynamanın yalnızca üçte birini veriyordu (kat büyütülse de 0,92'nin
  altına inmiyordu: katlanma sınırı bükülmeyi kesiyordu). Yeni ayar farkın ⅔'ünü kapatıyor, okunurluk gerçekten
  yüksek kalıyor.
- Yazı tiplerinde (yukarıdaki tablo, kat 1,0, sınır %60) ayırt etme %46: yeni ayar orada da ayırt edilemiyor.
- Aynı yenilikte öğrenilen bükme ile rastgele bükme benzer okunurluk veriyor: tek sayfadaki ≈27 çift, öğrenilen
  yapının üstünlüğünü göstermeye yetmiyor. Bunu ancak ikinci bir gerçek sayfa ve kör test (1.2) gösterir.

## Vuruşlar ve vektör çıktı (V5)

Yöntem K-25'te (`./gradlew :core:vurus`).

### Vuruş sırası (sentetik, 74 karakter × 5)

| Yöntem | Doğru |
|---|---|
| Harf şablonuyla | 352/370 (95.1%) |
| Şablonsuz kural (alt sınır) | 230/370 (62.2%) |

Hatalı harfler: 8×3, Q×5, f×4, i×1, t×2, Ö×1, Ü×2

### Vektör çizim ile özgün harf farkı

Fark: iki görüntü 1 piksel bulanıklaştırılıp mürekkep yoğunluğu farkının toplamı / özgün mürekkep toplamı.

| Yazar | Harf | Ortalama fark | Bulanıklaştırmadan |
|---|---|---|---|
| Caveat | 142 | 21.7% | 28.2% |
| Kalam | 142 | 18.3% | 23.1% |
| PatrickHand | 142 | 18.4% | 23.3% |
| IndieFlower | 142 | 20.5% | 27.8% |
| ArchitectsDaughter | 142 | 19.9% | 25.5% |
| ShadowsIntoLight | 142 | 22.3% | 29.3% |
| **Toplam** | 852 | 20.2% | 26.2% |

### Sayfa: piksel çıktı ile vektör çıktı farkı

| Yazar | Vuruş | SVG boyutu | Fark (bulanık) | Fark (ham) |
|---|---|---|---|---|
| Caveat | 258 | 366 KB | 2.1% | 4.0% |
| Kalam | 252 | 431 KB | 1.8% | 3.2% |
| PatrickHand | 240 | 377 KB | 1.9% | 3.3% |
| IndieFlower | 308 | 423 KB | 2.4% | 4.1% |
| ArchitectsDaughter | 265 | 393 KB | 2.1% | 3.5% |
| ShadowsIntoLight | 311 | 389 KB | 2.5% | 4.0% |
| **Ortalama** | | | 2.1% | 3.7% |

- K-27'den sonra: SVG/PDF'te harfler, mürekkep tonlarının 4 düzeyli eş-değer dolgularıyla çizilir (vuruşlar
  yalnızca canlandırma ve bağ çizgileri için). Önceki vuruş çizimiyle ortalama %22,9 / %29,6 idi.
- Bağımsız denetim (Caveat sayfası, PDF başka çiziciyle 1600 piksele çizilip aynı ölçü): Cairo ile %4,1 bulanık /
  %5,3 ham, Poppler ile %7,3 / %8,2. Fark büyük ölçüde çizicilerin kenar yumuşatmasından; Poppler kenarları biraz
  kalın çiziyor.
- Bedeli dosya boyutu: SVG sayfa başına ≈ 370–430 KB (vuruşlarla 85–130 KB).
- Harf düzeyindeki yukarıdaki tablo vuruş çiziminindir (canlandırmanın ölçüsü); değişmedi.

- Ekrem'in gerçek sayfasından (depoda değil) çıkarılan profille vektör PDF yazılabiliyor; sırası gerçek kalem
  verisiyle ölçülmedi.

![Vuruşlar sırayla renkli; her vuruşun başı koyu, sonu açık](ornekler/v5-vurus-sirasi.png)

## Hız (K-33)

`./gradlew :core:hiz` (isteğe bağlı `-Pfoto=...`). Bilgisayarda (JVM, tek iş parçacığı) 3 tekrarın ortalaması;
telefonda birkaç kat yavaş olması beklenir. Metin: deneme metninin 4 katı, 603 karakter.

| Adım | Önce | Sonra |
|---|---|---|
| Ayrıştırma: gerçek fotoğraf (1932×2576, depoda değil) | 878 ms | 977 ms (değişmedi, ölçüm oynaması) |
| Ayrıştırma: örnek sayfa (2400×1583) | 675 ms | 670 ms |
| Ayrıştırma: bitişik sayfa (1900×1038) | 614 ms | 897 ms (değişmedi, ölçüm oynaması) |
| Yazma: ayrık profil | 142 ms | 153 ms |
| Yazma: bitişik profil | 133 ms | 132 ms |
| Yazma: vektörlü (SVG/PDF) | 222 ms | 211 ms |
| Yazma: yeni yazılışlar (model önbellekte) | 159 ms | 181 ms |
| **Model eğitimi (V4)** | **3977 ms** | **638–798 ms** |
| Damga denetimi (1600×3746) | 190 ms | 170 ms |

Tek darboğaz modelin eğitimiydi (ayrıştırma ve yazma zaten bir saniyenin altında). Hizalama artık yalnızca oynayan
düğümün bölgesini yeniden büküyor; çıkan model önceki ile bit bit aynı (`:core:capraz` "Yazılış modeli (V4)":
177 çift, 10 bileşen, Kotlin = Python). Python'da aynı yöntem ≈1,5 kat hızlandırıyor (numpy küçük dilimlerde
pahalı).

## 2.2.0 benzerlik: Ekrem'in gerçek sayfası (K-37, K-38)

`./gradlew :core:benzerlik -Pfoto=gercek-ornekler/ekrem-1.jpg` (fotoğraf depoda değil). Yazma davranışı, 20 tohum.
z = (gerçek − üretilen ortalaması) / üretilen sayfalar arası sapma; |z| ≤ 1,5 gerçek değerin üretilenlerin
dağılımında durduğunu gösterir.

| Özellik (x yüksekliği cinsinden) | Gerçek | 2.1 (z) | 2.2: ortalama ± sapma | Göreli fark | z |
|---|---|---|---|---|---|
| Kelime/harf boşluğu | 1.000 | 0.907 (+2.7) | 1.012 ± 0.032 | 1% | -0.4 |
| Boşluk oynaması | 0.285 | 0.274 (+0.5) | 0.294 ± 0.023 | 3% | -0.4 |
| Taban oynaması | 0.143 | 0.132 (+0.5) | 0.144 ± 0.017 | 1% | -0.1 |
| Satır eğimi oynaması (°) | 0.776 | 0.776 (+0.0) | 0.838 ± 0.298 | 8% | -0.2 |
| Satır aralığı | 3.402 | 3.313 (+0.5) | 3.597 ± 0.139 | 6% | -1.4 |
| Satır başı oynaması | 1.115 | 0.909 (+0.5) | 1.008 ± 0.410 | 10% | +0.3 |
| **Ortalama** | | %7,0 (0,79) | | **%4,8** | **0,46** |

Harf çeşitlemesi ("Yeni yazılışlar", sayfa kendi içinde yarıya bölünerek, 580 karşılaştırma):

| Aday | Yenilik | Okunurluk | Biçim korunur |
|---|---|---|---|
| Gerçek (hiç görülmemiş) yazılışlar | 0.816 | 82% | |
| Kopya | 1.000 | 100% | 100% |
| 2.1 ayarı (sınır %60, kat 1,0) | 0.839 | 90% | 94% |
| 2.2 ayarı (sınır %30, kat 0,5, ton eşleme) | 0.926 | 99% | 98% |

K-41 (dal `surum-2-3`, hale ölçümünde 1 piksel kenar payı) ile aynı ölçüm: harf boşluğu 0,963 ± 0,032 (z +1,2),
boşluk oynaması 0,285 (0,0), taban 0,136 (+0,3), eğim 0,850 (−0,2), satır aralığı 3,471 ± 0,180 (−0,4), satır başı
0,958 (+0,4); ortalama |z| 0,42, göreli fark %5,8. Yazı tipleri 2.1 değerlerinde (Kalam %13,6).

2.1 ayarı yenilikte gerçeğe yakın görünse de harfleri gözle görülür biçimde büküyordu; 2.2 ayarı harfin biçimini
koruyor. Bağ dönüş farkı (bitişik yazı tipleri) 14,5°. Gözle ayırt edilip edilemediği Ekrem'in kör testiyle
ölçülecek.
