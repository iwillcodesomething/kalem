Kalem 2.0.0. Kendi el yazının fotoğrafından yeni metinleri senin el yazınla yazar. İnternet izni yoktur; her şey
telefonda olur.

**İndir:** `kalem.apk` (Android 10 ve üstü). Eski Kalem sürümlerinin üstüne kurulur, profiller korunur; eski
profiller yeni sürümde açılır.

## 1.0'dan bu yana yeni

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
- Bitişik deneme yazı tiplerinde harflerin %93,7'si doğru bölünüyor (ayarlarda kullanılmamış metinde %92,4).
- Bağ açısı farkı %66 azaldı; yeni yazılışlar gerçeklerinden ayırt edilemedi (%46, %50 = ayırt edilemez);
  vuruş sırası sentetik harflerde %95 doğru.
- Ayrıntı ve sınırlar: `docs/DEGERLENDIRME.md`, `docs/KARARLAR.md`.

## Bilinen sınırlar

- Bitişik yazı ve yeni yazılışlar yalnızca deneme yazı tipleriyle ölçüldü; gerçek bir kişinin bitişik sayfasında
  ve iki sayfasıyla henüz denenmedi.
- Vuruş sırası okulda öğretilen yazılış sırasına göredir; farklı yazan biri için yanlış olabilir. Vektör çıktı
  piksel çıktıdan ince çizgi kenarlarında biraz farklıdır.
- Vektör çıktıda görünmez damga yoktur; yerine belgeye "yapay üretim" kaydı yazılır.
- APK herkese açık geliştirme anahtarıyla imzalıdır (K-20): güncellemeler üstüne kurulur, ama APK'yı yalnızca bu
  sayfadan indir.
