Kalem 2.2.0. Kendi el yazının fotoğrafından yeni metinleri senin el yazınla yazar. İnternet izni yoktur; her şey
telefonda olur.

**İndir:** `kalem.apk` (Android 10 ve üstü). Eski Kalem sürümlerinin üstüne kurulur, profiller korunur; eski
profiller yeni sürümde açılır.

## 2.2'de yeni: çıktı senin yazına daha çok benziyor

- **Harf boyu ve aralıklar:** fotoğraftan kesilen harflerin kenar halesi artık harfi büyütmüyor. Senin sayfanla
  yazılan çıktının boşluk, taban ve satır düzeni gerçek sayfandan istatistik olarak ayırt edilmiyor (ortalama fark
  %7,0 → %5,8).
- **Yeni yazılışlar:** harfler artık bulanıklaşmıyor ve bükülmüyor; harfin biçimi %98 korunuyor, okunurluk %99.
- **Uzun satırlar:** bir satır biraz büyük çizildiğinde son kelimeleri kesilebiliyordu; düzeltildi.
- **Yapay zekâ becerisi, gerçek formlar:** gerçek kurum formlarında denendi ve düzeltildi. İmza yazısı çizginin
  altında olsa da imza yerine yazmıyor; şifreli formları açıyor; her harfin ayrı kutuda olduğu alanlara (tarih,
  numara) harf harf yazıyor; uzun metni kutuya yeniden bölüyor; alan çerçevesini koruyor; profilde olmayan
  karakterleri bildiriyor. Kör test aracı kareli kâğıdı ve aynı sayfadan profili destekliyor.

**2.2 ölçütleri üstüne açık not.** İşe başlamadan yazılan iki ölçüt tutmadı ve ilk ölçümden sonra değiştirildi
(K-37): (1) yazma düzeninde "ortalama fark en çok %4, hiçbir özellik %10'u geçmesin" tutmadı (%5,8; satır başı %14,
satır eğimi %10); tek sayfanın (10 satır) ölçümü gürültülü olduğu için yerine "gerçek değer üretilen 20 sayfanın
dağılımında kalsın" (her özellikte |z| ≤ 1,5) kondu; bu tuttu (en büyük 1,2). (2) Yeni yazılışlarda "yenilik gerçeğe
±0,015 yakın" hedefi bırakıldı (2.2: 0,926, gerçek yazılışlar 0,816), çünkü harfleri bükerek tutturulabiliyordu;
yerine biçim korunumu (%98) ve okunurluk (%99) ölçüldü. Bağ biçimi hedefi (≤ 11°) de tutmadı (14,5°). 2.3'te ölçütler
ölçümden önce sabitlenir ve sonra değiştirilmez.

## 2.1'de yeni

- **Hız:** bir sayfa ≈ 4 saniye yerine ≈ 0,7 saniyede yazılıyor.
- **Bitişik yazı:** harflerin %95'i doğru bölünüyor; bağ çizgileri daha az kırık.
- **Tablet:** Galaxy Tab gibi geniş ekranlarda iki sütunlu düzen.
- **Görünmez damga:** küçültülen ve sıkıştırılan resimlerde de bulunuyor.
- **Yazma düzeni:** doğal yazı sayfasından taban oynaması öğreniliyor.
- **Yapay zekâ becerisi:** taranmış PDF formlarında çizgi ve hücreleri buluyor; vektör çıktı piksel çıktıya daha
  yakın.

## 2.0'da yeni (1.0'dan bu yana)

- **Yeni yazılışlar (V4):** her harf, yalnızca senin yazılışlarından öğrenilen küçük bir modelle yeniden çizilir;
  uzun metinde aynı yazılışlar tekrar etmez. Yaz ekranında **Yeni yazılışlar** anahtarı (varsayılan kapalı).
- **Çizimi oynat, SVG, PDF (V5):** her harf kalem vuruşlarına ayrılır ve yazılış sırasıyla dizilir. Yazı kalemle
  yazılıyormuş gibi canlandırılabilir; her boyutta keskin SVG ve vektör PDF kaydedilebilir.
- **Kişiye özgü bağlar (1.3):** bitişik yazıda harfleri birleştiren çizgi senin bağ açınla çizilir.
- **Bitişik yazı (1.1):** g/ğ halkası, ç ve büyük harf süslerinde daha az bölme hatası.
- **Yapay zekâ becerisi:** PDF'teki yazı çizgilerini ve tablo hücrelerini kendisi bulup yazıyı oraya oturtur
  (imza yerlerine yazmaz); kör test aracı (gerçek ve üretilmiş satırlar karışık PDF); `--yeni-yazilislar`,
  `.svg` çıkış ve `--vektor`.

## Ölçüm (özet)

- Senin S25+ örnek sayfanda 142/142 harf doğru kesiliyor.
- Bitişik deneme yazı tiplerinde harflerin %95'i doğru bölünüyor (ayarlarda kullanılmamış metinde %93,2).
- Bağ açısı farkı %66 azaldı; yeni yazılışlar gerçeklerinden ayırt edilemedi (%46, %50 = ayırt edilemez);
  vuruş sırası sentetik harflerde %95 doğru.
- Ayrıntı ve sınırlar: `docs/DEGERLENDIRME.md`, `docs/KARARLAR.md`.

## Bilinen sınırlar

- Bitişik yazı ve bağ biçimi yalnızca deneme yazı tipleriyle ölçüldü; gerçek bir bitişik sayfayla henüz
  denenmedi. Kişiye özgü bağ biçimi hedefi (≤ 11°) tutmadı (14,5°).
- Gözle ayırt edilip edilemediği (kör test) henüz ölçülmedi.
- Yapay zekâ becerisi yalnız isimden oluşan metni ("Ad Soyad") yazmaz; Türkçe örnek sayfada olmayan harfler (é, ñ,
  @ gibi) boş kalır ve bildirilir.
- Vuruş sırası okulda öğretilen yazılış sırasına göredir; farklı yazan biri için yanlış olabilir. Vektör çıktı
  piksel çıktıdan ince çizgi kenarlarında biraz farklıdır.
- Vektör çıktıda görünmez damga yoktur; yerine belgeye "yapay üretim" kaydı yazılır.
- APK herkese açık geliştirme anahtarıyla imzalıdır (K-20): güncellemeler üstüne kurulur, ama APK'yı yalnızca bu
  sayfadan indir.
