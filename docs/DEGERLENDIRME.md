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

Görünmez damga (eşik 7): ham 31,8; JPEG 85 → 28,1; JPEG 60 → 25,5; kırpılmış 32,0 (hepsi bulundu).
Yarı boyuta küçültülmüş 3,0 (bulunamadı). Damgasız görseller 3,0–3,4 (yanlış alarm yok).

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
öğrenilemedi):

| Özellik (x yüksekliği cinsinden) | Gerçek | V1 | V2 |
|---|---|---|---|
| Harfler arası boşluk (örnek sayfa) | 1,000 | 0,958 | 0,946 |
| Boşluk oynaması | 0,285 | 0,131 | 0,270 |
| Taban oynaması | 0,143 | 0,054 | 0,137 |
| Satır eğimi oynaması (°) | 0,776 | 0,455 | 0,675 |
| Satır aralığı | 3,402 | 3,204 | 3,281 |
| Satır başı oynaması | 1,115 | 0,154 | 0,977 |
| **Ortalama göreli fark** | | %42 | **%7** |

**Yazı tipi yazarları** (örnek sayfa + doğal yazı sayfası; "gerçek" bağımsız bir sayfadan; ayrıntı `olcum.md`):

| Yazar (harf boşluğu, satır eğimi) | V1 fark | V2 fark |
|---|---|---|
| Caveat (dar, ±1,2°) | %39 | %12 |
| Kalam (geniş, ±0,4°) | %56 | %16 |
| Patrick Hand (orta, ±2,0°) | %31 | %31 |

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
