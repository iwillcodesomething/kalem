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
| **1.1** (dal `v1-1-bitisik`) | Bitişik yazı hataları: g/ğ halkası, ç, büyük harf süsleri; kör test aracı (gerçek ve üretilmiş satırlar karışık PDF, cevap anahtarı ayrı dosyada) | Bitişik ayar metinlerinde ≥ %94, denetim metninde ≥ %93, en zayıf yazı tipi ≥ %88 doğru bölünür; ayrık sayfa 142/142 korunur; Kotlin ve Python aynı sonuç. Dal `bitisik-sacramento` (K-28): ayar %95,0 ve denetim %93,2 tuttu; en zayıf Sacramento %87,9 (bir harf eksik) |
| **1.2** | Ekrem'in gerçek bitişik ve doğal yazı fotoğraflarıyla ölçüm ve düzeltme (fotoğraflar repoya girmez) | Gerçek bitişik sayfada harflerin ≥ %90'ı doğru bölünür; Ekrem'in kör testinde ≥ %40 karışma |
| **1.3** (dal `v1-3-bag`) | Kişiye özgü bağ biçimi: bağ çizgisinin açısı ve eğriliği yazarın kendi bağlarından öğrenilir | Bağ açısı ve eğriliğinde gerçek bağlara uzaklık en az %50 azalır; eski `.klm` profiller açılır. Dalda: açı farkı 28,6° → 9,7° (%66), eski profiller açılıyor (K-23). Dal `bag-egrilik` (K-30): eğrilik (uçlar arası dönüş) farkı 30,6° → 16,7° (%45); dal `bag-egrilik-2` (K-32): 14,0° (%54), hedef tuttu |
| **V4** (dal `v4-model`) | Yalnızca kişinin kendi harfleriyle telefonda eğitilen küçük model: örnekte olmayan yeni yazılışlar üretir. Hazır model ya da başkasının yazısı kullanılmaz | Model < 20 MB, bir satır < 1 sn, eğitim < 2 dk (S25+); üretilen yazılışlar yazarın kendi yazılışlarından yazar tanıma testinde ayırt edilemez. Dalda: model ≈ 4 KB, satır 15 ms, eğitim ≈ 3 sn (bilgisayarda; S25+'ta ölçülmedi), ayırt etme %46, yazar tanıma 6/6 (K-24) |
| **V5** (dal `v5-vurus`) | Vuruş sırası çıkarılır: SVG ve vektör PDF dışa aktarım, S Pen'le çiziliyormuş gibi animasyon | Harflerin ≥ %90'ında vuruş sırası doğru; vektör çıktı ile piksel çıktı arasında görsel fark < %5. Dalda: sıra %95,1 (sentetik); fark ≈ %23, hedef tutmuyor (K-25); sonra harf dolgularıyla %2,1, hedef tuttu (K-27, dal `vektor-kontur`) |
| **2.0.0** (dal `surum-2-0-0`) | İkinci kararlı sürüm: 1.1–1.3, B2, B3 ve V4 birleşik | Tüm testler, emülatör testleri ve Kotlin–Python eşliği yeşil; ön sürüm olmayan Release. Dalda hazır: sürüm notları ve emülatör testi; birleştirme ve `v2.0.0` etiketi Ekrem'in onayıyla (K-26) |
| **2.1** (dal `surum-2-1`) | 2.0.0 sonrası fotoğrafsız iyileştirmeler birleşik: dolu vektör harfler (K-27), bitişik nokta/uzantı (K-28), ölçek dayanıklı damga (K-29), bağ eğriliği (K-30, K-32), taranmış PDF (K-31), hız (K-33), büyük ekran (K-34), gerçek sayfada V4 (K-35), satır başı (K-36) | Tüm testler, emülatör testleri ve Kotlin–Python eşliği yeşil; birleştirme ve `v2.1.0` etiketi Ekrem'in onayıyla |
| **2.2.0** (dal `surum-2-2`) | Çıktı gerçekten kişinin yazısına benzesin: yazma davranışı, harf çeşitlemesi, bağ biçimi (aşağıdaki tablo) | Aşağıdaki "2.2.0" ölçütleri |

## 2.2.0: çıktı gerçekten kişinin yazısına benzesin

Ana soru: üretilen yazı, kişinin gerçek sayfasıyla yan yana konunca ondan ayırt edilebiliyor mu? Küçük cila yerine
bu benzerliği ölçülebilir biçimde artıran işler yapılır. Ölçüm Ekrem'in gerçek sayfasıyla (depoda değil) yapılır:
`./gradlew :core:benzerlik -Pfoto=...` ve kör test (`kor-test --ayni-sayfa`). Ölçütler işe başlamadan yazıldı
(26 Aralık 2026); başlangıç değerleri 2.1.0'da ölçüldü. İlk iki satırın ölçütü ilk ölçümden sonra değişti: tek sayfanın
göreli farkı gürültüyü ölçüyordu, yenilik ise harfleri bükerek "tutturulabiliyordu" (K-37). İşe başlamadan yazılan
ilk ölçütler ve sonuçları: yazma davranışı farkı "≤ %4 ve hiçbir özellik > %10" **tutmadı** (2.2: %5,8; satır başı
%14, satır eğimi %10); harf çeşitlemesi "yenilik gerçeğe ±0,015 içinde, okunurluk ≥ %85" **tutmadı** (yenilik 0,926,
gerçek 0,816; okunurluk %99 tuttu). Aşağıdaki tablo değiştirilmiş ölçütleri gösterir.

| Ölçüt | Nasıl ölçülür | 2.1.0 | Kabul |
|---|---|---|---|
| Yazma davranışı | Örnek sayfa metni 20 tohumla yazılır, yeniden ayrıştırılır; aralık, boşluk oynaması, taban, satır eğimi, satır aralığı, satır başı gerçek sayfayla karşılaştırılır. Gerçek değer tek sayfanın (10 satır) ölçümü olduğu için asıl ölçüt, gerçek değerin üretilen 20 sayfanın dağılımında nerede durduğu: z = (gerçek − ortalama) / sapma | göreli fark %7,0; harf boşluğu z = +2,7, öbürleri ≤ 0,6; ortalama \|z\| 0,79 | her özellikte \|z\| ≤ 1,5, ortalama \|z\| ≤ 1 |
| Harf çeşitlemesi | Sayfa yarıya bölünür; "Yeni yazılışlar"ın ürettiği harfler, hiç görülmemiş gerçek yazılışlarla karşılaştırılır (K-35). Biçim korunumu: üretilen harfin koyu mürekkebinin parça ve delik sayısı kaynağınkiyle aynı mı; okunurluk: en benzer harf aynı harf mi; artı gözle denetim. Yenilik (görülmüş yazılışa benzerlik) yalnızca raporlanır (K-37) | biçim %94, okunurluk %90, harflerde gözle görülen bükülme ve bulanıklık | biçim ≥ %97, okunurluk ≥ %95, gözle bozulma yok |
| Kişiye özgü bağ biçimi | Bitişik yazı tiplerinde bağ çizgisinin uçlar arası dönüş farkı (K-30, K-32); gerçek bitişik sayfa gelince onunla | 14,5° | ≤ 11° |
| Kör test | Ekrem'e gerçek ve üretilmiş satırlar karışık verilir (satır dışarıda bırakılarak üretilir); karışma = gerçek sanılan üretilmiş satır oranı | bekliyor (paket hazır) | ≥ %40 (yayın kararı Ekrem'in) |
| Gerileme yok | Bitişik denetim metni, gerçek sayfa harf kesimi, Kotlin–Python eşliği, emülatör | %93,2; 142/142; 20/20 | aynı ya da daha iyi |

2.2 (K-38 ve K-41 sonrası, 26 Aralık): yazma davranışı ortalama |z| 0,42, en büyük 1,2 (tuttu; göreli fark %5,8, K-38
sonrası %4,8 idi, K-41 bu değeri değiştirdi); harf çeşitlemesi biçim
%98, okunurluk %99, gözle bozulma yok (tuttu, K-37); bağ 14,5° (tutmadı); kör test bekliyor (paket hazır);
gerileme yok (%93,2; 142/142; 20/20; emülatör CI'da).

Bağ ölçütü üstüne (K-40, dal `surum-2-3`): aynı sayfanın kendi yazılışlarıyla bile harf ve yüksekliğe bakan tahmin
14,2°'nin altına inmiyor; 11° bu yöntemin gürültü tabanının altındaydı. 2.2.0 için bağ ölçütü tutmadı olarak kalır.
2.3 aday ölçütü (gerçek bitişik sayfa ölçülmeden önce sabitlendi): o sayfada tabana en çok 1° uzak. Çifte özgü bağ
belleği gerçek bitişik sayfayla denenecek (1.2).

## Yapay zekâ becerisi ve PDF (yan iz)

Ekrem'in isteği: Kalem yalnızca APK değil, GitHub'dan alınıp yapay zekâ ajanlarında kullanılabilen bir beceri
de olacak; PDF üstünde çalışacak. Beceri `beceri/kalem-el-yazisi/` klasöründedir (K-16).

| Adım | Hedef | Durum |
|---|---|---|
| **B1** | SKILL.md + saf Python çekirdek (Kotlin'le aynı algoritma, aynı `.klm`), PNG ve yeni PDF (çok sayfa), var olan PDF'te form alanına ve konuma yazma, imza alanı reddi, damga ayarı | 1.0'da |
| **B2** | PDF'te çizgili/kareli satırları ve tablo hücrelerini bulup yazıyı kendiliğinden oturtma | 10 farklı formda yazıların ≥ %95'i doğru satıra/hücreye, taşmadan oturur. Dal `b2-pdf-duzen`: 48/48 (K-22) |
| **B2.1** (dal `b2-taranmis`) | Taranmış (resim) PDF formlarında da çizgi ve hücre bulma | Aynı 10 form taranmış gibi (eğik, gürültülü, JPEG): 48/48 bulundu ve yerine oturdu (K-31); etiket okunamadığından imza yeri yapay zekâya bırakılır |
| **B3** | Kotlin–Python eşliği CI'da: her derlemede iki tarafın profil ve çizim karşılaştırma tablosu (`araclar/capraz.py`) | 1.1'de: 15/15 denetim, tablo CI özetinde |

Her sürümde değişmeyenler: internet yok, dış API yok, imza yok, damga varsayılan açık (ayardan kapanır, K-14).
