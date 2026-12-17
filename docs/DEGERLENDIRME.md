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
| Yok | 59 / 60 | 842 / 852 | %99,8 |
| Hafif | 59 / 60 | 842 / 852 | %99,0 |
| Kaba | 60 / 60 | 852 / 852 | %93,5 |
| Telefon: masada eğik çekim, lamba | 59 / 60 | 842 / 852 | %95,8 |
| Telefon: aynısı, loş oda | 59 / 60 | 842 / 852 | %93,8 |

"Telefon" satırlarında sayfa koyu bir masanın üstüne yamuk açıyla, köşesi kararan lamba ışığıyla ve sıcak
renkle yerleştirilip JPEG yapılır; Kalem önce kâğıdı bulur, perspektifi düzeltir, sonra harfleri keser.
Emülatörde aynı yol gerçek Android çözücüsüyle de sınanır (EXIF yönü, HDR fotoğraf, siyah kare).

Yazar tanıma: **6 / 6**. Ortalama benzerlik: kendi yazarıyla 0,962, en yakın başka yazarla 0,713.

Görünmez damga (eşik 7): ham 31,8; JPEG 85 → 28,1; JPEG 60 → 25,5; kırpılmış 32,0 (hepsi bulundu).
Yarı boyuta küçültülmüş 3,0 (bulunamadı). Damgasız görseller 3,0–3,4 (yanlış alarm yok).

## Bu ölçüm neyi göstermez

- **İyimser.** Yazı tipinde aynı harf hep aynı biçimdedir; gerçek el yazısında her yazılış farklıdır ve
  harfler birbirine daha çok değer. Gerçek sayfalarda harf çıkarma oranı düşük olabilir.
- **Gerçek kamera ölçülmedi.** Perspektif benzetimle ölçüldü; gerçek kamera, parlama, çizgili defter ve kurşun kalem
  denenmedi. Bunlar S25+ denemesinde ölçülecek (S25-DENEME.md).
- **İnsan algısı ölçülmedi.** Benzerlik sayısı, çıktının bir insana "onun yazısı" gibi görünüp görünmediğini
  söylemez. V2'de kör test planlandı.
