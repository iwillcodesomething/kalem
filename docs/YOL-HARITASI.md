# Yol haritası

Her sürüm kendi dalında geliştirilir, taslak PR açılır; ana dala Ekrem'in onayıyla girer.

| Sürüm | Hedef | Ölçüt |
|---|---|---|
| **V0** (bu dal) | Örnek sayfadan harf bankası, Türkçe metni yazma, damga, imza engeli, APK | Yazar tanıma ≥ 5/6, damga JPEG 60'ta bulunur |
| **V1** | Gerçek fotoğraflarda sağlamlık: elle düzeltme ekranı (yanlış kesilen harfi sürükle/sil), harf başına birden çok örnek sayfa, kamera rehberi (kâğıt köşe tespiti, perspektif düzeltme) | S25+ ile 3 kişinin gerçek sayfasında harflerin ≥ %95'i doğru |
| **V2** (dal `v2-stil`) | Kişiye özgü yazma davranışı örnekten öğrenilir: kelime içi harf aralığı ve harfe özgü boşluklar (isteğe bağlı doğal yazı sayfasından), kelime aralığı, taban oynaması, satır eğimi, satır başı ve satırlar arası boyut değişimi, satır aralığı | Üretilen yazının bu ölçülerde gerçek yazıdan ortalama göreli farkı V1'in en az yarısı kadar düşük; kör testte ≥ %40 karışma |
| **V2.1** (dal `v2-1-harf-secimi`) | En iyi yazılışlar: bozuk yazılışlar (noktası kesilmiş, boyu ya da yeri çok farklı) otomatik kullanılmaz; "Harflerim" ekranında (becerede `harfler`/`cikar`) kötü yazılan bir yazılış elle çıkarılır | Temiz sayfalarda ayrılan ≤ %3; bozuk yazılışlar ayrılır; Kotlin ve Python aynı kararı verir |
| **V3** (dal `v3-bitisik`) | Bitişik yazıdan okuma ve bitişik yazma: kişinin elle yazdığı herhangi bir sayfadan (yalnızca örnek sayfa değil) öğrenme; birbirine bağlı harflerin ayrılması, harfler arası bağ çizgilerinin vuruş olarak çıkarılıp öğrenilmesi ve yeniden çizilmesi | Bitişik yazılmış serbest bir sayfadan profil çıkarılıyor; harflerin ≥ %90'ı doğru ayrılıyor; çıktı bitişik yazılabiliyor |
| **1.0.0** (main, etiket `v1.0.0`) | İlk kararlı sürüm: V0–V3 birleşik; var olan profile sayfa ekleme, profili dışa/içe aktarma; dal derlemeleri ön sürüm | Tüm testler ve emülatör testleri yeşil; ön sürüm olmayan Release |
| **V4** | Telefonda eğitilen küçük model: kişinin kendi harflerinden yeni varyant üretimi (örnekte olmayan biçimler) | Model < 20 MB, satır < 1 sn |
| **V5** | Kalem sürüşlü çıktı (S Pen ile çizim animasyonu, SVG/PDF dışa aktarım) | |

## Yapay zekâ becerisi ve PDF (yan iz)

Ekrem'in isteği: Kalem yalnızca APK değil, GitHub'dan alınıp yapay zekâ ajanlarında kullanılabilen bir beceri
de olacak; PDF üstünde çalışacak. Beceri `beceri/kalem-el-yazisi/` klasöründedir (K-16).

| Adım | Hedef | Durum |
|---|---|---|
| **B1** | SKILL.md + saf Python çekirdek (Kotlin'le aynı algoritma, aynı `.klm`), PNG ve yeni PDF (çok sayfa), var olan PDF'te form alanına ve konuma yazma, imza alanı reddi, damga ayarı | Bu dalda |
| **B2** | PDF'te çizgili/kareli satırları bulup yazıyı satıra kendiliğinden oturtma; tablo hücreleri | Sırada |
| **B3** | V2 iyileştirmeleri (aralık, eğim, boyut) beceriye de geçer; iki taraf aynı ölçüm tablosuyla sınanır | V2 ile |

Her sürümde değişmeyenler: internet yok, dış API yok, imza yok, damga varsayılan açık (ayardan kapanır, K-14).
