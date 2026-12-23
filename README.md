# Kalem

Kendi el yazının fotoğrafından, yeni metinleri senin el yazınla yazan açık kaynak Android uygulaması.
İnternete çıkmaz, dış API ya da bulut kullanmaz; her şey telefonda olur.

**APK (kararlı sürüm):** https://github.com/iwillcodesomething/kalem/releases/latest/download/kalem.apk
**Yapay zekâ becerisi (PDF dahil):** https://github.com/iwillcodesomething/kalem/releases/latest/download/kalem-beceri.zip

| Örnek sayfa (girdi) | Kalem'in yazdığı yeni metin (çıktı) |
|---|---|
| ![örnek sayfa](docs/ornekler/ornek-sayfa-Kalam.jpg) | ![çıktı](docs/ornekler/cikti-cizgili-Kalam.jpg) |

Görsellerdeki "el yazısı", gerçek bir kişinin değil, açık lisanslı Kalam yazı tipinin harf harf
oynatılmış hâlidir (ölçüm yöntemi: [docs/DEGERLENDIRME.md](docs/DEGERLENDIRME.md)).

## Kurulum

1. Telefonda yukarıdaki APK bağlantısını aç ve dosyayı indir (Android 10 ve üstü).
2. İndirilenlerden `kalem.apk`'ya dokun. Telefon "bilinmeyen kaynak" izni isterse yalnızca tarayıcın ya da
   dosya yöneticin için izin ver.
3. Güncelleme: yeni APK'yı aynı yoldan kurman yeterli; eskisinin üstüne kurulur, profillerin silinmez.

Uygulamanın internet izni yoktur; kurulumdan sonra hiçbir şey göndermez.

## Nasıl kullanılır

1. **Yeni el yazısı profili** → kimin yazısı olduğunu belirt (kendin ya da izin veren biri).
2. Uygulamanın gösterdiği **örnek sayfayı** kâğıda yaz, her satır ayrı satırda. Ayrık ya da bitişik
   yazabilirsin; bitişik satırlar kendiliğinden harflere bölünür. Ya da elindeki bir yazının fotoğrafını seç
   ve **Kendi metnim** ile fotoğrafta yazanı aynen yaz.
3. Fotoğrafını çek ya da galeriden seç. Kalem her harfi keser, hangi harflerin eksik kaldığını gösterir.
4. Çıktının sana daha çok benzemesi için **Doğal yazı sayfası**nı da ekle: kelime içindeki harf aralığını
   öğretir. Bunu profil oluştururken ikinci sayfa olarak ya da sonradan profilin **Sayfa ekle** düğmesiyle
   yapabilirsin.
5. İstersen **Harflerim** ekranında her yazılışa bak; kötü yazdığını düşündüğün birine dokunup çıkar.
6. **Yaz** ekranında istediğin metni yaz; mavi/siyah mürekkep, düz/çizgili kâğıt, boyut ve doğallık seç.
7. Çıktıyı galeriye kaydet ya da paylaş.

Kâğıda yazmadan denemek için ana ekranda **Örnekle dene** var: uygulama örnek sayfayı Kalam yazı tipiyle
kendisi yazar ve aynı hattan geçirir.

### Profili taşıma ve yedekleme

Profiller yalnızca telefonda durur ve uygulama silinirse onlar da silinir. Bir profili korumak ya da
başka yerde kullanmak için profilin **Dışa aktar** düğmesiyle `.klm` dosyası olarak kaydet. Bu dosya:

- başka bir telefondaki Kalem'de **Profil dosyası içe aktar** ile açılır,
- yapay zekâ becerisinde `--profil profil.klm` olarak kullanılır (PDF doldurma dahil).

Profil dosyası senin el yazını taşır; herkese açık bir yere koyma.

## Yapay zekâ becerisi (PDF dahil)

`beceri/kalem-el-yazisi/` klasörü, Claude gibi beceri destekleyen yapay zekâ ajanlarının kullanabileceği bir
beceridir. Aynı yerel algoritmayla örnek sayfa fotoğrafından profil (`.klm`, uygulamayla ortak) çıkarır,
metni el yazısıyla PNG'ye ya da yeni bir PDF'e yazar, var olan bir PDF'te form alanlarını, yazı çizgilerini,
tablo hücrelerini ve verilen konumları doldurur; taranmış (resim) formlarda da çizgi ve hücreleri bulur. İmza
alanına yazmaz. İnternet ya da dış API kullanmaz.

Becerinin **kör test** aracı (`kor-test`), gerçek ve üretilmiş satırları karışık bir PDF'e koyar; cevap anahtarı
ayrı dosyadadır. Böylece Kalem'in yazısının senin yazından ayırt edilip edilemediğini kendin sınayabilirsin.

**Beceri paketi:** https://github.com/iwillcodesomething/kalem/releases/latest/download/kalem-beceri.zip
(kurulum ve komutlar: [beceri/README.md](beceri/README.md), [SKILL.md](beceri/kalem-el-yazisi/SKILL.md)).

## Nasıl çalışır

Yapay zekâ modeli yok; cihazda çalışan klasik görüntü işleme var (ayrıntı: [docs/KARARLAR.md](docs/KARARLAR.md)).
Harflerin biçimi kişinin kendi yazılışlarından gelir. V2'den beri harflerin dizilişi de öğrenilir: harf ve
kelime aralığı, taban oynaması, satır eğimi, satır aralığı. İsteğe bağlı **doğal yazı sayfası** kelime içi harf
aralığını öğretir.

1. Kâğıdın ışık farkı düzeltilir, mürekkep Sauvola eşiklemesiyle ayrılır, satır eğimi düzeltilir.
2. Değen pikseller parça olur; i, ö, ğ, ş gibi harflerin nokta ve işaretleri ana gövdeye eklenir.
3. Parçalar satırlara, satırlar metne eşlenir; sayı tutmazsa yakın parçalar birleştirilir ya da geniş parça bölünür.
   Satır bitişik yazılmışsa (parça sayısı harf sayısından azsa) kelimeler yatıklığa göre eğik kesimlerle harflere
   bölünür; harfler arası bağın kesildiği noktalar saklanır (V3).
4. Her harf, kenar yumuşaklığı korunarak kesilir ve taban çizgisine göre konumu saklanır.
5. Yazarken her harf için senin yazılışlarından biri seçilir (aynısı art arda gelmez). Noktası kesilmiş, boyu ya
   da yeri kardeşlerinden çok farklı yazılışlar kullanılmaz (V2.1). Boyut, eğim,
   taban çizgisi ve mürekkep baskısında küçük doğal oynamalar eklenir. Profil bitişik yazıdan çıktıysa harfler
   bağ noktalarından kısa bir bağ çizgisiyle, yazarın kendi bağ açısıyla birleştirilir (V3, 1.3).
6. **Yeni yazılışlar** açıksa (V4, varsayılan kapalı; beceride `--yeni-yazilislar`) her harf, yalnızca senin
   yazılışlarından öğrenilen küçük bir modelle yeniden çizilir: aynı harfin iki yazılışı arasındaki oynamanın
   sana özgü biçimi öğrenilir ve her harf bu oynamayla hafifçe bükülür. Böylece örnekte olmayan, ama senin
   elinden çıkmış gibi duran yazılışlar elde edilir. Hazır bir model ya da başkasının yazısı kullanılmaz.
7. Her harf kalem vuruşlarına da ayrılır (V5): mürekkep inceltilip iskelete indirgenir, vuruşlar harfin okulda
   öğretilen yazılış sırasıyla dizilir. Yaz ekranındaki **Çizimi oynat** yazıyı kalemle yazılıyormuş gibi
   gösterir; **SVG** ve **PDF** her boyutta keskin vektör çıktı verir (beceride `--cikis yazi.svg` ya da
   `--cikis yazi.pdf --vektor`). Vektörde harfler mürekkep tonlarıyla dolu çizilir, bağlar vuruş olarak.
   Vektör çıktıda görünmez damga yoktur; yerine belgeye "yapay üretim" kaydı yazılır.

## Kurallar

Kötüye kullanım riskine karşı ([docs/ETIK.md](docs/ETIK.md)):

- Profil yalnızca kişinin kendi yazısından ya da açıkça izin vermiş birinin yazısından oluşturulur; uygulama bunu sorar.
- **İmza üretilmez.** "imza", "paraf" içeren ve "Ad Soyad" biçimindeki kısa metinler reddedilir.
- Çıktılarda varsayılan olarak **görünmez damga** ve PNG içinde "yapay üretim" kaydı vardır; Yaz ekranındaki
  anahtarla (beceride `--damgasiz`) kapatılabilir. Uygulamadaki **Damga denetle** ekranı bir görselin Kalem
  çıktısı olup olmadığını söyler.

## Ölçüm (özet)

6 açık lisanslı el yazısı yazı tipi "yazar" sayıldı, tüm hat uçtan uca çalıştırıldı
([docs/DEGERLENDIRME.md](docs/DEGERLENDIRME.md)):

- Örnek sayfadan harf çıkarma: hafif fotoğraf bozulmasında satırların %98'i eşlendi, harflerin %99'u doğru karaktere atandı.
- Üretilen yazı, yazar tanıma testinde **6 yazarın 6'sında** doğru yazara atandı (ortalama benzerlik 0,96; en yakın başka yazar 0,71).
- Damga ham PNG'de, JPEG (kalite 60–85) ve kırpmada bulundu; yarı boyuta küçültmede kayboldu.
- Bitişik yazı (V3, 6 bitişik yazı tipi): harflerin %95'i doğru bölündü, ayarlarda hiç kullanılmamış metinde %93,2
  (V2.1'de %27). Gerçekten bitişik dört yazı tipinde ≈ %93 (denetimde ≈ %91).

- Damga ham PNG'de, JPEG (kalite 60–85), kırpmada ve yeniden boyutlandırmada (üçte birden 1,5 kata) bulundu.
- Bitişik yazı (V3, 6 bitişik yazı tipi): harflerin %93,7'si doğru bölündü, ayarlarda hiç kullanılmamış metinde %92,4
  (V2.1'de %27). Gerçekten bitişik dört yazı tipinde ≈ %88–90.
- Yeni yazılışlar (V4): üretilen ve gerçek yazılışlar karıştırıldığında en yakın komşu yöntemi %46 oranında
  doğru ayırdı (%50 = ayırt edilemez); üretilen yazılışlar 6 yazarın 6'sında doğru yazara atandı. Eğitim
  ≈ 3 sn, model ≈ 4 KB.
- Vuruş sırası (V5): sırası bilinen vuruşlarla çizilmiş 74 karakterde %95 doğru. Vektör çıktının (SVG/PDF) piksel
  çıktıdan mürekkep farkı ≈ %2 (harfler dolu katmanlarla çiziliyor, K-27).

Gerçek el yazısında harfler her seferinde daha farklıdır; bu ölçüm iyimserdir. Gerçek kâğıt ve telefon
kamerasıyla sonuç henüz ölçülmedi ([docs/S25-DENEME.md](docs/S25-DENEME.md)).

## Sınırlar

- Ayrık yazılmış sayfa en güvenilir sonucu verir. Bitişik yazıda harflerin ≈ %90'ı doğru bölünür; kalan
  hatalı kesimleri **Harflerim**'den çıkarabilirsin.
- Bitişik yazı yalnızca deneme yazı tipleriyle ölçüldü; gerçek bir kişinin bitişik sayfasında henüz denenmedi.
  `t` çizgisi, büyük harf süsleri ve `g/ğ` halkası en sık bölme hataları.
- Bağ çizgisi öğrenilen noktalar arasında yazarın bağ açısıyla çizilen bir eğridir; döngülü bağlar taklit edilmiyor.
- Profilde olmayan karakterler benzeriyle (Ğ yerine G gibi) yazılır ya da boş bırakılır; uygulama bunu söyler.

Sonraki adımlar: [docs/YOL-HARITASI.md](docs/YOL-HARITASI.md).

## Derleme

```bash
./gradlew :core:test            # telefonsuz testler
./gradlew :core:degerlendir     # benzerlik ölçümü, çıktı: core/build/degerlendirme/
./gradlew :app:assembleRelease  # APK
```

Android SDK'sı olmayan makinede yalnızca çekirdek: `KALEM_SADECE_CEKIRDEK=1 gradle :core:test`.
APK'yı GitHub Actions derler, emülatörde sınar ve Releases'a koyar (`.github/workflows/derle.yml`).

## Lisans

Kod: GNU AGPL-3.0 ([LICENSE](LICENSE)). Yazı tipleri (Kalam, Caveat, Patrick Hand, Indie Flower,
Architects Daughter, Shadows Into Light; bitişik yazı ölçümü için Dancing Script, Great Vibes, Allura,
Sacramento, Kaushan Script, Courgette): SIL Open Font License 1.1, lisans metinleri yanlarında.
