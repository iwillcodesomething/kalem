Kalem'in ilk kararlı sürümü. Kendi el yazının fotoğrafından yeni metinleri senin el yazınla yazar. İnternet izni
yoktur; her şey telefonda olur.

**İndir:** `kalem.apk` (Android 10 ve üstü). Eski Kalem sürümlerinin üstüne kurulur, profiller korunur.

## Neler var

- **Örnek sayfadan profil:** kâğıda yazdığın sayfanın fotoğrafından her harf kesilir; kareli kâğıt, gölge ve
  kâğıt üstündeki nesneler ayıklanır, sayfa köşelerinden perspektif düzeltilir.
- **Bitişik yazı:** bitişik yazılmış satırlar harflere bölünür ve çıktıda harfler bağ çizgisiyle birleşir.
- **Senin yazma biçimin:** harf ve kelime aralığı, satır eğimi, taban oynaması ve satır aralığı sayfandan
  öğrenilir (doğal yazı sayfasıyla kelime içi harf aralığı da).
- **En iyi yazılışlar:** noktası kesilmiş, boyu ya da yeri çok farklı yazılışlar kendiliğinden kullanılmaz;
  **Harflerim** ekranında istediğin yazılışı çıkarabilirsin.
- **Profil yönetimi:** var olan profile sayfa ekleme, `.klm` olarak dışa/içe aktarma (yedek, başka telefon,
  yapay zekâ becerisi).
- **Yapay zekâ becerisi:** `kalem-beceri.zip`, aynı algoritmayla PNG'ye, yeni PDF'e ve var olan PDF'in form
  alanlarına el yazısıyla yazar. Yerel Python; dış API yok.
- **Kurallar:** profil yalnızca kendi ya da izin veren birinin yazısından; imza ve paraf üretilmez; çıktılarda
  görünmez damga varsayılan açıktır (Yaz ekranından kapatılabilir).

## Ölçüm (özet)

- Senin S25+ örnek sayfanda 142/142 harf doğru kesildi.
- Bitişik deneme yazı tiplerinde harflerin %92,9'u doğru bölündü (ayarlarda kullanılmamış metinde %91,8).
- Ayrıntı ve sınırlar: `docs/DEGERLENDIRME.md`, `docs/KARARLAR.md`.

## Bilinen sınırlar

- Bitişik yazı yalnızca deneme yazı tipleriyle ölçüldü; gerçek bir kişinin bitişik sayfasında denenmedi.
- Bağ çizgisi basit bir eğridir; kişiye özgü bağ biçimi taklit edilmez.
- APK herkese açık geliştirme anahtarıyla imzalıdır (K-20): güncellemeler üstüne kurulur, ama APK'yı yalnızca bu
  sayfadan indir.
