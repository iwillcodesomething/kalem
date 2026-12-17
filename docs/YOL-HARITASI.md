# Yol haritası

Her sürüm kendi dalında geliştirilir, taslak PR açılır; ana dala Ekrem'in onayıyla girer.

| Sürüm | Hedef | Ölçüt |
|---|---|---|
| **V0** (bu dal) | Örnek sayfadan harf bankası, Türkçe metni yazma, damga, imza engeli, APK | Yazar tanıma ≥ 5/6, damga JPEG 60'ta bulunur |
| **V1** | Gerçek fotoğraflarda sağlamlık: elle düzeltme ekranı (yanlış kesilen harfi sürükle/sil), harf başına birden çok örnek sayfa, kamera rehberi (kâğıt köşe tespiti, perspektif düzeltme) | S25+ ile 3 kişinin gerçek sayfasında harflerin ≥ %95'i doğru |
| **V2** | Kişiye özgü harf aralığı ve satır davranışı: aralık, eğim, satır kayması örnekten öğrenilir; sık harf çiftleri (ör. "ar", "le") ayrıca toplanır | Kör testte insanlar çıktıyı gerçeğinden ayıramıyor (≥ %40 karışma) |
| **V3** | Bitişik yazı: harfler arası bağ çizgilerinin vuruş olarak çıkarılıp yeniden çizilmesi | Bitişik örnekten satır üretimi |
| **V4** | Telefonda eğitilen küçük model: kişinin kendi harflerinden yeni varyant üretimi (örnekte olmayan biçimler) | Model < 20 MB, satır < 1 sn |
| **V5** | Kalem sürüşlü çıktı (S Pen ile çizim animasyonu, SVG/PDF dışa aktarım) | |

Her sürümde değişmeyenler: internet yok, dış API yok, imza yok, damga zorunlu.
