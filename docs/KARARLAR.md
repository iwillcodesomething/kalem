# Kararlar

Her karar numarayla yazılır. Değişen karar silinmez; yeni numarayla "K-xx'in yerine" diye eklenir.

## K-01 — V0 yolu: harf bankası (glif çıkarma), model yok

**Seçenekler** (araştırma: [ARASTIRMA.md](ARASTIRMA.md)):

1. **Harf bankası:** örnek sayfadan her harfi kesip saklamak, yazarken kişinin kendi harflerini doğal
   oynamalarla dizmek.
2. **Az örnekli üretim modelleri** (Handwriting Transformers, VATr, One-DM, DiffusionPen, WordStylist):
   bir kelime görüntüsünden yazı stilini öğrenip yeni kelime üretir.
3. **Çizgi (vuruş) tabanlı modeller** (Graves RNN, SDT, DiffInk): kalem hareketini üretir, akıcı bitişik yazı verir.

**Seçilen: 1.** Gerekçe:

- **Türkçe:** 2 ve 3'teki hazır modeller İngilizce IAM verisiyle eğitilmiş; ç, ğ, ı, İ, ö, ş, ü üretemezler.
  Harf bankası kişinin yazdığı her karakteri doğrudan kullanır.
- **Lisans:** modellerin kodu çoğunlukla MIT, ama ağırlıkları IAM verisinden eğitilmiş ve IAM yalnızca
  ticari olmayan araştırmaya izin veriyor. Açık bir uygulamaya bu ağırlıkları koymak lisans riski taşır.
- **Cihazda çalışma:** difüzyon modelleri telefonda bir sayfa için dakikalar ister; harf bankası
  bir sayfayı bir saniyenin altında yazar.
- **Benzerlik:** çıktıdaki her harf, kişinin gerçekten yazdığı bir harftir. Modeller kişinin harflerini
  "yorumlar"; birkaç kelimelik örnekle benzerlik daha düşük kalır.
- **Dış API yok** ilkesiyle tam uyumlu.

Bedeli: bitişik yazı ve harf bağları yok (K-07, yol haritası V2–V3).

## K-02 — Görüntü işleme kütüphanesiz, saf Kotlin

OpenCV eklenmez. Gereken işlemler (ışık düzeltme, Sauvola, bileşen bulma, eğim düzeltme, döndürme)
`core` modülünde saf Kotlin ile yazıldı. Gerekçe: APK küçük kalır, aynı kod telefonda ve JVM testinde
birebir çalışır, yerel kütüphane mimari sorunu yok.

## K-03 — Örnek sayfa düzeni

10 satır: küçük harfler (3 kez), büyük harfler, rakamlar, noktalama, q/w/x. Küçük harflerin 3 kez
yazılması, çıktıda aynı harfin hep aynı görünmesini önler. Izgara ya da basılı form yok; Ekrem'in
yazıcıya ihtiyaç duymaması için düz kâğıt yeterli. Satır düzeni metinle eşlendiği için her satır
kâğıtta da ayrı satır olmalı.

## K-04 — Serbest metin modu

Kullanıcı elindeki bir el yazısının fotoğrafını ve içinde yazanı girerse aynı hat çalışır
(örnek sayfa, bu modun özel hâlidir). Bu, "yüklenen yazının el yazısına benzeyen çıktı" isteğini
karşılar; şartı harflerin ayrık olmasıdır.

## K-05 — Rıza adımı

Profil kaydından önce kullanıcı yazının kendisine ait olduğunu ya da sahibinin açık izin verdiğini
(kişinin adıyla) beyan eder ve imza/belge taklidi yapmayacağını onaylar. Onay profil dosyasında saklanır.
Uygulama bunu doğrulayamaz; amaç farkındalık ve kayıt.

## K-06 — İmza yasağı

`Korumalar.metinUygunMu`: "imza", "paraf", "signature" içeren metinler ve 2–3 sözcüklük "Ad Soyad"
biçimindeki metinler reddedilir. Çıktı her zaman kenar boşluklu bir kâğıt sayfasıdır; tek kelimelik
saydam kesit üretilmez. Yanlış pozitif (ör. "İyi Bayramlar") bilerek kabul edildi.

## K-07 — Bitişik yazı V0'da yok

Bağlı harfleri bölmek için harf tanıma (HTR) ya da vuruş kestirimi gerekir. V0 ayrık harfle sınırlı;
eşleşmeyen satır kullanıcıya gösterilir, sessizce yanlış harf kaydedilmez.

## K-08 — Görünmez damga ve PNG kaydı

Her çıktıya 64×64 piksellik, 2×2 hücreli ±4/255 genlikli tekrar eden desen eklenir; ayrıca PNG'ye
`tEXt` "Kalem" kaydı yazılır. Desen kırpmaya ve JPEG'e dayanıklı, ölçek değişimine dayanıksız
(ölçüm: DEGERLENDIRME.md). Desen anahtarı açık kaynakta görünür; amaç gizli takip değil, "bu yapay"
demenin kolay yolu. Damganın sökülmesine karşı koruma iddia edilmez (ETIK.md).

## K-09 — İmza anahtarı

Geliştirme sürümleri repodaki herkese açık anahtarla imzalanır (`app/imza/`), böylece her yeni APK
eskisinin üstüne kurulur. Kalıcı yayın anahtarı repoya girmez; CI'da `KALEM_KEYSTORE_*` gizli
değişkenleriyle verilir. Diğer repolardaki (Ayna) düzenle aynı.

## K-10 — Lisans: AGPL-3.0

Kod AGPL-3.0. Gerekçe: Kalem'den türetilen sürümlerin (damgayı ya da kuralları kaldıran bir sürüm dahil)
kaynağının açık kalması zorunlu olur. Yazı tipleri OFL 1.1 ile kendi lisans dosyalarıyla gelir.

## K-11 — Ölçüm yöntemi

Gerçek kişi verisi repoya girmez. 6 OFL el yazısı yazı tipi "yazar" sayılır; harfler rastgele eğim,
ölçek ve kaymayla tek tek çizilir, fotoğraf bozulmaları eklenir. Çıktı yeniden ayrıştırılır ve aynı
yazarın bağımsız ikinci sayfasıyla karşılaştırılır (yazar tanıma). Yazı tipleri gerçek el yazısından
tutarlı olduğu için ölçümün iyimser olduğu her raporda yazılır.

## K-12 — Dal ve yayın düzeni

Her sürüm kendi dalında (`v0-temel`, …) ve taslak PR olarak gelir. Ekrem "birleştir" demeden `main`'e
bir şey girmez. Her gönderimde CI testleri, ölçümü, APK'yı ve emülatör testini çalıştırır; geçerse
Releases'a koyar.

## K-13 — Fotoğraf ayrıştırmadan önce denetlenir ve kâğıt kesilir (17 Aralık 2026)

İlk S25+ denemesinde fotoğraf önizlemesi tamamen siyah geldi ve uygulama buna rağmen harf aramaya devam etti.
Bundan sonra:

- Fotoğraf iki yolla okunur (ImageDecoder, olmazsa BitmapFactory + EXIF), sRGB 8 bite çevrilir; biri siyah
  gelirse diğeri denenir. Kamera dosyası boşsa ya da yazılmaya devam ediyorsa beklenir, boş kalırsa açıkça söylenir.
- Karanlık (en açık bölgesi bile koyu) ya da tek renk fotoğraf reddedilir; ekranda nedeni ve ölçülen parlaklık yazar.
- Kâğıt arka plandan ayrışıyorsa dört köşesi bulunur, perspektif düzeltilir, yalnızca kâğıt ayrıştırılır.
  Önizlemede artık bu düzeltilmiş kâğıt gösterilir.

## K-14 — Görünmez damga bir ayardır, varsayılan açık (17 Aralık 2026)

V0'da damga ve "yapay üretim" PNG kaydı kapatılamıyordu; bu Ekrem'e sorulmadan eklenmişti. Ekrem'in
kararı: "Ayar olarak kalsın." Bundan sonra:

- APK'da Yaz ekranında **Görünmez damga** anahtarı vardır; varsayılan açıktır, seçim telefonda hatırlanır.
  Kapalıyken ne desen ne PNG kaydı eklenir ve ekranda "Damga kapalı" yazar.
- Beceride (`beceri/`) aynı ayar `--damgasiz` bayrağıdır; verilmezse damga eklenir.
- İmza engeli ve izin adımı ayar değildir; değişmez.

## K-15 — Kareli kâğıt, kablo ve soluk kalem (17 Aralık 2026)

İkinci S25+ denemesinde (kareli, spiral defter, üstünde kablo, kâğıt kadrajın kenarına değiyor) harfler
yanlış karakterlere atandı. Nedenler ve çözümler:

- Kâğıt kadrajın kenarına değiyorsa köşeler güvenilmez; perspektif düzeltmesi yapılmaz (yanlış köşeler
  satırları büküyordu).
- Ayrıştırmadan önce yazı bloğu bulunur: kalın dolu lekeler (kablo, spiral deliği, gölge) atılır, harf
  boyundaki parçaların yakınlık kümeleri alınır; satır aralığı geniş sayfada satırlar ayrı kümeler olarak
  bloğa katılır. Eğim yalnızca yazı bloğundan ölçülür.
- Mürekkep Sauvola + histerezisle bulunur: güçlü bir çizgiye bağlı, kâğıttan belirgin koyu soluk pikseller de
  alınır; kareli kâğıdın açık çizgileri bu eşiğin altında kalır. Geniş koyu alanlarda yalnızca güçlü pikseller kalır.
- Üst üste iki büyük parça (":", ";") tek harf sayılır; satır başındaki tek nokta atılmaz; minik şapka ve
  noktalar (ö, ü, i) blok içindeyse eklenir.
- Mürekkep koyuluğu yalnızca yazı parçalarından ölçülür (kablo harfleri soluk gösteriyordu).
- Tabana oturan harfler (ve ".", ":") kendi alt ucunu taban sayar; diğerleri (g, y, virgül, parantez…) satıra
  uydurulan eğik taban çizgisini kullanır. Önceden satırın tek ortanca tabanı kullanılıyordu; elle yazılmış satır
  kaydığında bazı harfler çıktıda havada duruyordu, noktalama satırında virgül ve iki nokta yukarıda kalıyordu.

Ekrem'in fotoğrafı depoya konmaz (`gercek-ornekler/` git dışıdır); sonuç DEGERLENDIRME.md'de sayı olarak yazılır.
CI'da aynı durumun açık lisanslı benzeri ("kareli defter" testi) çalışır.

## K-16 — Yapay zekâ becerisi: saf Python aktarım, PDF pypdf + reportlab ile (17 Aralık 2026)

- Beceri `beceri/kalem-el-yazisi/` klasöründedir: `SKILL.md` (ajan için talimat) ve `betikler/` (Python).
- Python kodu `core/` çekirdeğinin aynı algoritmalarla aktarımıdır (fotoğraf denetimi, kâğıt düzeltme,
  mürekkep ayırma, satır eşleme, harf bankası, yazıcı, damga, korumalar). Gerekçe: ajanların çoğu Python
  çalıştırır, JVM gerektirmek kurulumu zorlaştırırdı. `.klm` profil biçimi iki tarafta bayt bayt aynıdır;
  damga iki yönde de bulunur. İki taraftan biri değişince öteki de değişir.
- Yalnızca yerel kütüphaneler: numpy, Pillow, pypdf, reportlab. İnternet, model indirme, dış API yok.
- Yeni PDF: metin A4 sayfa genişliğinde yazılır, boş satır aralarından sayfalara bölünür, her sayfa PNG
  olarak gömülür (damga sayfa görüntüsünde kalır).
- Var olan PDF: yazı ayrı bir katman olarak sayfaya eklenir. Doldurulan form alanının kutusu ve alan kaydı
  kaldırılır, çünkü kutunun görünümü yazının üstünü örtüyordu; alan artık doldurulabilir değildir.
- İmza alanları (`/Sig` türü ya da adında imza, signature, sign, paraf, unterschrift, firma geçenler)
  reddedilir. Metin korumaları (imza sözcüğü, yalnız ad-soyad, 3000 karakter sınırı) uygulamayla aynıdır.
  Büyük harfle yazılan "IMZA", "SIGNATURE" da reddedilir (Türkçe küçük harfe çevirmede I→ı açığı kapatıldı).
- Damga: PNG ve yeni PDF sayfalarında görünmez desen ve üretim kaydı; var olan PDF'te üretim kaydı
  (`/KalemUretimi`). `--damgasiz` yalnızca kullanıcı açıkça isterse (K-14).
- CI, Python testlerini (sentetik OFL sayfaları; gerçek kişi verisi yok) çalıştırır ve `kalem-beceri.zip`
  paketini (testler hariç) APK'yla aynı Release'e koyar.

## K-17 — V2: yazma davranışı örnekten öğrenilir (18 Aralık 2026)

- Harflerin biçimi zaten kişinin kendi yazılışlarından geliyordu (V0–V1). V2'de harflerin **nasıl dizildiği**
  de ölçülür ve profilde (`Stil`) saklanır: kelime içi harf aralığı ve oynaması, harfe özgü sol/sağ boşluk,
  kelime aralığı ve oynaması, taban oynaması, satır eğimi oynaması, satır başı oynaması, satırlar arası boyut
  değişimi, satır aralığı. Uzunluklar x yüksekliği cinsinden; istatistikler aykırı değere dayanıklıdır
  (ortanca, 1,4826 × ortanca mutlak sapma).
- Örnek sayfada harfler kasten ayrı ayrı yazıldığı için kelime içi aralık oradan öğrenilemez. Bunun için
  isteğe bağlı ikinci sayfa eklendi: **doğal yazı sayfası** (`OrnekMetin.DOGAL`, 6 kısa Türkçe cümle).
  Tek harflik "kelimeler" arasındaki boşluk, doğal yazıdan yeterli kelime boşluğu yoksa kelime aralığı yerine
  kullanılır.
- Harfe özgü boşluk: kelime içi boşluk ≈ ortalama + sağ[önceki] + sol[sonraki]; az örnekli harfte aşırı
  uydurmamak için büzme (3 sanal gözlem) ve ±0,3 sınırı.
- Yazıcı, stil varsa bu değerleri varsayılan sabitlerin yerine kullanır; yapay eğim/ölçek oynaması azaltılır
  (her yazılış zaten kendi eğimini taşır). Aralıklar koyu mürekkepten ölçüldüğü için dizerken de koyu mürekkep
  aralığı (`Glif.koyuAralik`) kullanılır. Kelimeler birbirine yapışmasın diye kelime aralığı öğrenilenin
  %55'inin altına inmez. Uygulamada "Yazma stilim" anahtarıyla, becerede `--stilsiz` ile kapatılır.
- "!" ve "?" artık kendi alt uçlarına oturur (V1'de satır çizgisine göre yerleşip sarkıyordu).
- Profil dosyası sürüm 2: sürüm 1 gövdesinin ardından stil bloğu. Stilsiz profil hâlâ sürüm 1 yazılır; eski
  profiller açılır ve V1 gibi yazılır. Kotlin ve Python aynı stili bit bit aynı hesaplar.
- Ölçüm: profille yazılan sayfa gerçek fotoğraf gibi yeniden ayrıştırılır, ölçülen stil gerçek sayfanınkiyle
  özellik özellik karşılaştırılır (`DEGERLENDIRME.md` bölüm 4).

## K-18 — V2.1: en iyi yazılışlar ve elle çıkarma (18 Aralık 2026)

- İstek (Ekrem): çıktıda seçilen `l`, kendisinin kötü yazdığı bir yazılıştı; en iyi yazılış seçilmeli.
- Otomatik seçim (`Kalite`): bir harfin en az üç yazılışı varsa her biri kardeşleriyle karşılaştırılır ve şu
  durumlarda kullanılmaz:
  - **Parça eksik:** noktalı karakterde (`ijöüİÖÜ!?:;`) tek parça kalmış, yani nokta kesilmemiş. `ğ` ve
    çengelli harfler sayılmaz: işaret çoğu kişide gövdeye değer.
  - **Parça fazla:** noktasız harfte kardeşlerinin çoğundan çok parça (kırık çizgi, leke).
  - **Boy:** kardeşlerinin ortancasından 1,5 kattan çok büyük ya da küçük; kardeşleri kendi aralarında
    tutarlıysa (yoksa hangisinin ayrıksı olduğu belli değildir).
  - **Taban:** harfin hem üstü hem altı aynı yöne 0,35 x yüksekliğinden çok kaymış. Yalnızca alt uç
    oynaması (ör. `y` kuyruğunun uzunluğu) doğal farktır, sorun sayılmaz.
  - **Biçim** (yalnızca 5+ yazılışta): kardeşlerine ortalama benzerliği ortancadan 0,15 düşük ve 0,60'ın altında.
  Harfin en az bir yazılışı her zaman kalır. Uygulamada "En iyi yazılışlarım" anahtarı, becerede
  `--tum-yazilislar` ile kapatılır.
- Yazı tiplerinden çizilmiş başvuru harfleriyle "okunaklılık" puanı denendi ve bırakıldı: 32×32 piksel
  benzerliği gerçek harflerin çoğunu başka harfe daha yakın buluyordu; karar vermeye yetecek kadar güvenilir değil.
- "Bunu kötü yazmışım" yargısını ancak yazan verebilir. Bu yüzden uygulamada **Harflerim** ekranı eklendi:
  profildeki her yazılış görünür, otomatik ayrılanlar soluk ve nedeni altında yazılıdır; bir yazılışa dokunup
  profilden çıkarılabilir. Becerede: `harfler PROFIL.klm --cikti harfler.png` ile numaralı tablo,
  `cikar PROFIL.klm l:2` ile çıkarma. Bir harfin son yazılışı çıkarılamaz.
- Profil biçimi değişmedi: otomatik seçim her yazışta yeniden hesaplanır, elle çıkarılan yazılış dosyadan silinir.
- Yan düzeltme: satır başı oynaması artık her sayfanın kendi ortancasına göre ölçülür (iki sayfanın kenar
  boşluğu farklıysa bu, oynama sayılmamalı). Tek sayfalı profilde sonuç değişmez.
- Kotlin ve Python aynı kararları verir (çapraz denetim: 844 yazılışta farklı karar 0, benzerlik bit bit aynı).

## K-19 — V3: bitişik yazıyı harflere bölme ve bağlı yazma (18 Aralık 2026)

- İstek (Ekrem): bitişik yazıdan da okusun, çıktı bitişik yazılabilsin.
- **Ne zaman devreye girer:** bir satırda bulunan ayrık parça sayısı o satırın harf sayısından azsa satır bitişik
  sayılır ve `Bitisik` ile bölünür; değilse V2.1'in yolu aynen çalışır (ayrık yazılmış sayfaların sonucu değişmez).
- **Yöntem (model yok, kural ve dinamik programlama):**
  - Satırın yazı bandı (küçük harf gövdesi) satır yoğunluğundan, yatıklığı sütunlardaki kesintisiz dikey çizgi
    uzunluklarını en çoğa çıkaran kaydırmadan bulunur. Kesimler bu eğik eksende yapılır.
  - Her kelime parçasında aday kesim yerleri: sütundaki mürekkebin az olduğu (bağ çizgisi), tek koşulu ve bant
    içinde kalan yerler; ayrıca düzenli yedek adaylar.
  - Harf genişliği önbilgisi: 12 açık lisanslı yazı tipinden her harfin ortanca göreli genişliği. Satırda önce bu
    önbilgiyle bölünür, sonra yazarın kendi harf genişlikleri öğrenilip (0,6–1,6 kat sınırıyla) bir tur daha bölünür.
  - `i j ö ü ğ İ Ö Ü Ğ` noktaları ve `ç ş` çengelleri çapa olarak kullanılır: işaretli harf, ayrı küçük parçanın
    altına/üstüne denk gelmeli.
  - Satırın tamamı tek bir dinamik programlamayla çözülür (parça atlama, bir parçadan birkaç harf, kopuk yazılmış
    bir harfin birkaç parçası).
  - Eğik kesim bir harfin kuyruğunu komşusuna verebileceği için kesim yerindeki bağ koşusu silinir, kalan mürekkebin
    bağlı parçaları en çok hangi harfteyse oraya verilir.
- **Bağ noktaları:** silinen bağ koşusunun ortası, soldaki harfin çıkışı ve sağdakinin girişidir; kalınlığıyla
  birlikte yazılışa kaydedilir. Harfin kutusu dışına düşen ya da tek piksellik (güvenilmez) noktalar yok sayılır.
- **Profil sürüm 3:** bağ noktası taşıyan yazılış varsa `.klm` sürüm 3 yazılır (harfler, stil var mı + stil, sonra her
  yazılışın giriş/çıkış noktası). Bağ noktası yoksa eskisi gibi sürüm 1/2 yazılır; yeni uygulama eski profilleri okur.
- **Bağlı yazma:** bir kelimede önceki harfin bağı hangi yükseklikte çıkıyorsa girişi o yüksekliğe en yakın yazılış
  seçilir, harf oraya dizilir ve aradaki boşluk yumuşak, harfle aynı kalınlık ve tonda kısa bir çizgiyle kapanır.
  Yükseklik farkı 0,45 x yüksekliğinden büyükse bağlanmaz. Noktalama hiç bağlanmaz. Ayrık yazılmış profillerin
  çıktısı bayt bayt aynı kalır.
- **Ölçüm:** gerçek bitişik el yazısı örneğimiz olmadığı için deneme 6 açık lisanslı bitişik yazı tipiyle çizilmiş,
  gölgeli ve gürültülü sayfalarla yapıldı (`./gradlew :core:bitisik`). Doğru sayılma: harfin kesilen pikselleri
  gerçek pikselleriyle en az %70 örtüşüyor (IoU). Bağ çizgisinin iki harfe de ait sayılabileceği, aynı parçada komşu
  harfe 0,25 x yüksekliğinden yakın pikseller ölçüme katılmaz; bu pay olmadan da sonuç verilir. Yöntem ayarlanırken
  hiç kullanılmamış ayrı bir denetim metniyle de ölçüldü. Sonuçlar DEGERLENDIRME.md'de.
- **Dürüst not:** Kaushan Script ve Courgette'te harflerin çoğu zaten ayrık; gerçekten bitişik dört yazı tipinin
  ortalaması ayar metninde ≈ %89,5, denetim metninde ≈ %88. Bilinen hatalar: `t` çizgisi, büyük harf süsleri (Y, A),
  `g/ğ` halkası, çok ince yazıda dar `i/l` kayması. Gerçek bir kişinin bitişik sayfasında henüz denenmedi.
- Python becerisi aynı algoritmayı taşır; çapraz denetimde bitişik deneme sayfasının profili iki tarafta bayt bayt aynı
  (209/209 kesim), çizimler en çok 1 ton farklı.

## K-20 — Kararlı sürüm düzeni ve 1.0.0 (19 Aralık 2026)

- İstek (Ekrem): ön sürüm değil, gerçek ve çalışan bir sürüm. Taslak PR'lerin (#1–#4) main'e birleştirilmesini
  19 Aralık'ta kendisi onayladı.
- **Sürüm düzeni:** `v1.0.0` gibi bir etiket itilince CI kararlı sürüm yayınlar: ön sürüm değildir, "latest"
  olur, sabit indirme bağlantısı (`releases/latest/download/kalem.apk`) ona gider; notları `docs/SURUM-NOTLARI.md`.
  Dal derlemeleri artık **ön sürüm** olarak yayınlanır ve sabit bağlantıyı değiştirmez (adları
  "Kalem geliştirme derlemesi N"). Uygulamanın sürüm adı etiketten gelir (`1.0.0`); sürüm kodu CI çalıştırma
  numarasıdır, hep artar.
- **İmza anahtarı:** 1.0.0 de K-09'daki herkese açık geliştirme anahtarıyla imzalanır. Neden: Ekrem'in telefonundaki
  Kalem bu anahtarla kurulu; özel bir anahtara geçmek, uygulamanın bir kez silinip yeniden kurulmasını (ve
  dışa aktarılmamış profillerin kaybolmasını) gerektirir. Bedeli: başkası da aynı anahtarla "Kalem" imzalı bir APK
  üretebilir; bu yüzden APK yalnızca bu reponun Release sayfasından indirilmelidir. Özel anahtara geçiş istenirse
  CI'a `KALEM_KEYSTORE_*` gizli değişkenleri eklenir (altyapı hazır), kullanıcı önce profillerini dışa aktarır.
- **1.0 için eklenenler:** var olan profile sayfa ekleme (stil ölçümü eski sayfayla örnek sayısına göre
  karıştırılır, `Stil.karistir`), profili `.klm` olarak dışa/içe aktarma (bozuk dosya reddedilir, mevcut profiller
  etkilenmez), bitişik yazıyı da anlatan arayüz metinleri, emülatörde bitişik hat / aktarma / sayfa ekleme /
  büyük fotoğraf testleri.
- **Bitişik yazıda t çizgisi:** bandın üst kenarındaki ince yatay koşular kesim maliyetinde tam ek koşu sayılmaz
  (t çizgisi çoğu zaman iki t'yi birden keser). Doğru bölünen harf %92,4 → %92,9, denetim metninde %91,2 → %91,8.

## K-21 — 1.1: bitişik yazı ince ayarı, kör test aracı, Kotlin–Python eşliği CI'da (22 Aralık 2026)

- İstek (Ekrem, 22 Aralık): açık işler için ayrıntılı yol haritası ve işe başlama. Yol haritası YOL-HARITASI.md'de.
- **Büyük harf süsleri:** büyük harfin genişlik önbilgisi gevşetildi (sapma 0,45 yerine 1,2; en çok 3,2 yerine 4,5 kat).
  Süslü büyük harf (baştaki uzun giriş çizgisi) önbilgiye sığmayınca kesim bütün kelime boyunca kayıyordu.
- **Harf tepesinden kesim:** bandın üst çeyreğindeki tek ince koşu (c, e, a'nın üst kavisi) kesim için 1 birim daha
  pahalı. c'nin açık sağ tarafı ucuz bir kesim yeri gibi görünüyor, ç'nin sağı sonraki harfe gidiyordu.
- **Ölçüm üç ayar metniyle:** g/ğ, ç ve büyük harf ağırlıklı üçüncü bir ayar metni eklendi (`SahteBitisik.AYAR3`);
  denetim metni yine hiç kullanılmadı. Sınıf tablosu (g/ğ, ç, büyük harf) DEGERLENDIRME'de.
- **Denenip bırakılanlar:** daha sık aday kesim, genişlik sapmasını değiştirmek (0,35 ve 0,55), ikinci öğrenme turu,
  ç çengelinin dilim ortasına yakınlığı (Dancing Script'te çengel harfe bağlı olduğu için hiçbir şey değiştirmedi):
  hiçbiri ölçümü iyileştirmedi.
- **Kabul ölçütü henüz tutmuyor:** ayar %93,7 (hedef ≥ %94), denetim %92,4 (hedef ≥ %93), en zayıf yazı tipi
  Sacramento %84,8 / denetimde %82,2 (hedef ≥ %88). Sacramento'nun çok ince tek çizgili yazısında kayma hataları
  ve ç kalıyor. Gerçek bir kişinin bitişik sayfası (1.2) gelmeden yazı tiplerine daha çok uydurmak yerine o sayfayla
  ölçmek daha doğru.
- **Kör test aracı (beceri):** `kor-test` gerçek sayfanın fotoğrafındaki satırları keser, aynı satırları profille yazar,
  ikisini de aynı biçime getirir (beyaz zemin, aynı mürekkep tonu, aynı yükseklik) ve karışık sırayla numaralı bir
  PDF'e koyar; hangisinin gerçek olduğu ayrı bir JSON cevap anahtarındadır. `kor-test-puanla` "üretilmiş" sanılan
  numaralardan doğruluğu ve karışmayı (gerçek sanılan üretilmiş satır oranı) hesaplar.
- **Kotlin–Python eşliği CI'da (B3):** `araclar/capraz.py` repoya alındı; CI'da ayrı bir iş olarak çalışır, tabloyu
  derleme özetine yazar, bir denetim tutmazsa sürüm yayınlanmaz. İkinci bitişik sayfa (Sacramento) eklendi: 15 denetim.

## K-22 — B2: PDF'te yazı çizgisi ve tablo hücresi bulma (22 Aralık 2026)

- Amaç: yapay zekâ becerisi bir formu doldururken koordinat tahmin etmesin; "şu çizgiye", "şu hücreye" diyebilsin.
- **Yöntem:** PDF sayfasının çizim komutları okunur (çizgi `m/l`, dikdörtgen `re`, `q/Q/cm` dönüşümleri, form
  XObject'leri). Çok ince dikdörtgenler çizgi sayılır (birçok PDF üreticisi çizgiyi böyle çizer); dolgulu geniş
  dikdörtgenler arka plan sayılır, kenar sayılmaz. Aynı hizadaki parçalar birleştirilir. Dört kenarı da çizili en
  küçük dikdörtgenler hücredir (birleşik hücreler dahil); tablonun dış çerçevesi atılır. Hücre kenarı olmayan,
  15 mm'den uzun yatay çizgiler yazı çizgisidir.
- **Yerleştirme:** yazı çizginin hemen üstüne, çizginin ucuna kadar; hücrede kenarlardan 1,2 mm içeride, dikeyde
  ortalı. Hücrede etiket varsa yazı etiketin sağına, yer yoksa altına konur.
- **İmza:** çizginin solunda ya da üstünde, hücrenin içinde "imza", "paraf", "signature" gibi bir etiket varsa o yer
  imza yeri sayılır ve yazılmaz.
- **Ölçüm:** 10 farklı sahte formda (etiketli alt çizgiler, ince dolgulu dikdörtgen çizgiler, ızgara tablo, ayrı
  çizilmiş kutular, birleşik başlıklı tablo, ölçek/kaydırma dönüşümü, form XObject, etiketli kutular, imza çizgili
  karışık form, çizgili defter sayfası) 48 hedefin 48'i bulundu ve yazı 48'inde de yerine oturdu; imza çizgisi
  reddedildi (`testler/test_pdf_duzen.py`). Kabul ölçütü (≥ %95) tutuyor.
- **Sınır:** taranmış (resim) PDF'te çizgi bulunmaz; eğri ya da döndürülmüş tablolar desteklenmez. Gerçek bir
  resmî form üzerinde denenmedi.

## K-23 — 1.3: kişiye özgü bağ yönü (22 Aralık 2026)

- Amaç: bitişik yazıda harfleri birleştiren çizgi her yazarda farklı açıyla çıkar (kimi yatay, kimi yukarı
  doğru). V3'te bağ hep yatay teğetle çiziliyordu.
- **Öğrenme:** sayfa bölünürken her kesim noktasında bağ çizgisi sütun sütun iki yana izlenir (0,3 x yüksekliği
  kadar; her sütunda bir öncekine en yakın mürekkep koşusunun ortası, sıçrama 0,15 x yüksekliğini geçerse durur).
  En az 4 noktaya en küçük kareler doğrusu oturtulur; açısı bağ noktasıyla birlikte kaydedilir (radyan, sağa doğru
  yükselen artı). Önce denenen, çevredeki mürekkebin ana eksenini alan yöntem harfin gövdesine kapıldığı için yalnız
  %15 iyileştirdi; izleme yöntemi tutuldu.
- **Yazma:** bağ çizgisinin iki ucundaki teğet, soldaki harfin çıkış yönü ve sağdaki harfin giriş yönüdür (glifin
  kendi dönmesi de katılır). Dike yakın yönler bağ değil gövde olduğundan en çok 70°'ye kırpılır. Yönü bilinmeyen
  bağ (eski profil, tahmini bağ) eskisi gibi yatay çizilir.
- **Dosya biçimi:** `.klm` sürüm 4 = sürüm 3 + her bağ noktasının ardından yön. Yönü olan bağ yoksa sürüm 3 ve
  öncesi yazılır; sürüm 1–3 profiller açılmaya ve yazmaya devam eder (Kotlin ve Python testlerinde).
- **Ölçüm** (`KALEM_BAG=1 ./gradlew :core:bitisik`): profil üç ayar metninden çıkarılır, denetim metnindeki
  gerçek bağların açısıyla karşılaştırılır. 4 gerçekten bitişik yazı tipinde 603 bağda ortalama açı farkı yatay
  çizimle 28,6°, öğrenilmiş yönle 9,7°: **%66 azalma** (hedef ≥ %50). Eğrilik ayrı bir ölçü olarak ölçülmedi;
  eğri, iki uç teğetiyle belirlendiği için açıyla birlikte değişir.
- Kotlin ve Python aynı yönü hesaplar: bitişik profil bayt bayt aynı (15/15 denetim).
- **Sınır:** yazı tipleriyle ölçüldü; gerçek bir kişinin bağlarıyla (1.2 fotoğrafları) denenmedi. Görsel fark
  küçük: bağ çizgileri harflerin içine daha doğal girer, harf seçimi değişmez.

## K-24 — V4: kişinin kendi yazılışlarından öğrenilen yazılış modeli (22 Aralık 2026)

- Amaç: örnekte her harfin 1–3 yazılışı var; uzun bir metinde aynı yazılışlar tekrar eder. V4, örnekte olmayan
  ama kişinin elinden çıkmış gibi duran yeni yazılışlar üretir.
- **Neden sinir ağı değil:** telefonda, internetsiz ve hazır model kullanmadan, tek bir sayfadaki ≈ 140 harften
  eğitilebilmesi gerekiyor. Bu kadar veriyle eğitilen bir üretici ağ ya ezberler ya bozuk harf üretir; başkasının
  yazısıyla önceden eğitilmiş ağ ise ilkemize (yalnızca kişinin kendi yazısı) aykırı. Bunun yerine küçük, açık
  bir istatistik model seçildi.
- **Model:** her harf 40×40'lık kanonik bir kareye konur (x yüksekliği 14 piksel, taban sabit). Aynı harfin iki
  yazılışı, 5×5 düğümlü esnek bir ızgarayla biri ötekine bükülerek hizalanır (düğümler çeyrek piksel adımlarla
  aranır; az kayma ödüllendirilir). Hizalandıktan sonra benzerliği 0,7'nin altında kalan çift ayrı biçim sayılır
  (ör. iki farklı "a" yazılışı) ve alınmaz. Her çiftin 50 sayılık bükülmesi, kişinin bir harfi iki kez yazarken
  ne kadar ve hangi yönde oynadığıdır. Tüm harflerin çiftlerinden ana bileşenler (Jacobi yöntemiyle özvektörler)
  çıkarılır; varyansın %95'ini açıklayan en çok 10 bileşen tutulur. Model ≈ 4 KB'tır, profilden her açılışta
  yeniden kurulur (dosya biçimi değişmedi) ve bellekte saklanır.
- **Üretim:** yazarken seçilen yazılış, bileşenlerden örneklenen bir bükülmeyle değiştirilir. Bükülmenin
  büyüklüğü, iki gerçek yazılış arasındaki farkın yarısı (kat 0,5): bu katta üretilen yazılışların eğitim
  yazılışlarına benzerliği, hiç görülmemiş gerçek yazılışlarınkiyle aynı (0,978 / 0,976); kat 1,0'da gerçekten
  uzaklaşıyor (0,971). Komşu düğümlerin farkı sınırlanır ki çizgi kendi üstüne katlanmasın. Bağ noktaları da
  bükülmeyle taşınır.
- **Ölçüm** (`./gradlew :core:yazilisModeli`, DEGERLENDIRME.md): 6 yazar, eğitim için bir sayfa, karşılaştırma
  için hiç görülmemiş ikinci bir sayfa. Gerçek ve üretilmiş yazılışlar karıştırılıp her birinin türü en yakın
  komşusuyla tahmin edildiğinde doğruluk %46 (%50 = ayırt edilemez); eski davranışta (yazılışı olduğu gibi
  kullanma) %59. Üretilmiş yazılışlar 6 yazarın 6'sında doğru yazara atandı. Eğitim ≈ 3 sn, bir satır 15 ms
  (bilgisayarda JVM; S25+'ta ölçülmedi). Ekrem'in gerçek sayfasında model kuruluyor (83 çift, 2,8 sn).
- **Sınır:** deneme yazarları yazı tipi olduğu için onların yazılışları arasındaki fark yapaydır (rastgele
  eğim, ölçek, kayma). Bu testte rastgele (yapısız) bükme de %48 verdi; yani öğrenilen yapının katkısı bu
  veriyle gösterilemiyor, ancak gerçek bir kişinin yazısıyla (1.2) ölçülebilir. Bu yüzden ayar varsayılan
  kapalı; Ekrem açıp kendi yazısında denediğinde karar verilir.
- Kotlin ve Python aynı modeli bit bit kurar (hizalama tamsayı aritmetiğiyle); çizim en çok 1 ton farklı.
  Python'da eğitim daha yavaş (bir sayfa ≈ 23 sn).

## K-25 — V5: vuruş sırası, SVG ve vektör PDF, çizim canlandırma (22 Aralık 2026)

- Amaç: harfleri piksel olarak değil kalem vuruşları olarak da elde etmek: her boyutta keskin SVG ve vektör PDF,
  ve yazının kalemle yazılıyormuş gibi canlandırılması.
- **Vuruş çıkarma:** mürekkep (en koyunun 2/5'i eşik) Zhang–Suen yöntemiyle tek piksellik iskelete inceltilir;
  merdiven köşelerinde sahte kavşak oluşmasın diye köşegen komşu yalnızca ortak yan komşular boşsa sayılır. İskelet
  uç ve kavşak noktalarından kenarlara bölünür, kavşaktan çıkan kısa çıkıntılar (kalem kenarı tırtığı) budanır.
  Kalınlık 3-4 pah uzaklık dönüşümünden okunur. İnceltme uçları kalem yarıçapı kadar kısalttığı için uçlar
  mürekkebin bittiği yere uzatılır; sivri köşelerde kalan, mürekkebi zaten örtülmüş kısa kollar atılır.
  Son olarak kalınlık ve koyuluk, yeniden çizilen harfin mürekkep toplamı özgün harfinkine eşit olacak biçimde
  ayarlanır.
- **Sıra:** her harf için okulda öğretilen (dik temel harf) yazılışın kaba bir şablonu var (74 karakter: Türkçe
  küçük ve büyük harfler, q w x, rakamlar). Şablon, yazının yatıklığına uydurulur (-0,4..0,4 arası en iyi
  oturan), iskeletin her pikseli en yakın şablon vuruşuna etiketlenir (±3 piksel pencerede), kenarlar etiket
  değişen yerlerden bölünür ve şablon sırasıyla, şablon yönünde dizilir. Birbirine değen ardışık parçalar tek
  vuruş olur; değmiyorsa kalem kalkar. Şablonu olmayan işaretlerde soldan sağa, en üst-sol uçtan başlayıp
  kavşakta en az dönen kenarla süren bir kural kullanılır.
- **Ölçüm** (`./gradlew :core:vurus`): sırası bilinen vuruşlarla "elle" çizilmiş harfler (şablon noktaları
  rastgele ölçek, yatıklık, titreme ve kalınlıkla yumuşak eğri olarak; 74 karakter × 5). Her gerçek vuruş, onu
  en çok örten çıkarılan vuruşla karşılaştırılır; çizim zamanı gerçek vuruş boyunca artıyorsa yön, vuruşların
  ortanca zamanları gerçek sırayla artıyorsa sıra doğrudur. Şablonla **%95,1** (hedef ≥ %90), şablonsuz
  kuralla %62,2. Hatalar çoğunlukla 8, Q ve f'de.
  Bu test şablonlardan üretildiği için iyimserdir: kişi harfi okuldaki sıradan farklı yazıyorsa (ör. solak, kendi
  alışkanlığı) sıra yanlış çıkar. Gerçek kalem verisiyle (S Pen) ölçülmedi.
- **Vektör çıktı:** sayfadaki her vuruş Douglas–Peucker ile sadeleştirilip kalınlığı %15'ten çok değişmeyen,
  yuvarlak uçlu parçalara bölünür. SVG ve tek sayfalık PDF (A4 genişliğinde) çekirdekte, dış kütüphanesiz yazılır;
  mürekkep yoğunluğu rengin beyazla karışımıyla verilir (saydamlık gerekmez). Bağ çizgileri de vuruştur.
- **Damga:** görünmez damga piksel desenidir, vektör çıktıya konamaz. Damga açıkken SVG'ye ve PDF bilgisine
  "yapay üretim, el yazısı taklidi" kaydı yazılır; beceri bunu kullanıcıya söyler.
- **Fark ölçümü:** aynı metnin piksel çıktısı ile dışa aktarılan vektör çiziminin mürekkep farkı (iki görüntü
  1 piksel bulanıklaştırılıp |fark| toplamı / mürekkep toplamı) ≈ **%23** (harf düzeyinde %20). Hedef (< %5)
  tutmuyor. Yazılar aynı ve aynı yerde (kayma yok), fark ince çizgilerin kenarında: piksel çıktının yumuşak
  kenarları, kalınlıktaki yarım piksellik oynamalar ve yumuşatma. Bu ölçü ince çizgilerde çok katıdır; daha
  uygun bir görsel ölçü (ör. insan karşılaştırması) gerekiyor.
- **Uygulama:** Yaz ekranında "Çizimi oynat" (vuruşlar sırayla, sabit hızla, kalem kalkarken kısa duraklamayla),
  "SVG" ve "PDF" düğmeleri. Beceride `yaz --cikis yazi.svg` ve `yaz --cikis yazi.pdf --vektor`.
- Kotlin ve Python aynı vuruşları çıkarır (257 vuruş, nokta nokta en çok 0,001 piksel fark).

## K-26 — 2.0.0 hazırlığı (22 Aralık 2026)

- 2.0.0 = 1.1 (PR #5), B2 (#6), 1.3 (#7), V4 (#8), V5 (#9) ve bu dal. PR'lar zincir hâlinde birbirinin üstüne
  açıldı; main'e sırayla (#5 → #6 → #7 → #8 → #9 → 2.0.0) birleştirilir. Birleştirme Ekrem'in onayıyla.
- `docs/SURUM-NOTLARI.md` 2.0.0 için yazıldı; `v2.0.0` etiketi main'de oluşturulunca CI bu notla ön sürüm
  olmayan Release'i yayınlar. Etiketi bu ortamdan atamıyorum (K-20); Ekrem GitHub'da oluşturur. 1.0.0 etiketi
  henüz atılmadıysa önce main'in şimdiki hâlinde `v1.0.0` atılabilir.
- Emülatörde yeni test (SurumIkiTest): bağ yönlü profilin kaydedilip açılması, modelin telefonda eğitilmesi
  (süre günlüğe yazılır), yeni yazılışlarla vektörlü yazım, SVG ve PDF.
- 1.2 (gerçek bitişik sayfa ve doğal yazı sayfası fotoğrafları) 2.0.0'a girmedi; fotoğraflar gelince ayrı sürüm.

## K-27 — Vektör çıktıda harfler dolu katmanlarla (23 Aralık 2026)

- Sorun: V5'te SVG/PDF harfleri kalem vuruşlarıyla çiziyordu; piksel çıktıdan farkı ≈ %23 (hedef < %5, K-25).
  Fark iki yerden geliyordu: vuruşun sabit koyuluğu ve kalınlığı, mürekkebin yumuşak kenarlarını ve harf içindeki
  ton değişimini taşıyamıyor.
- Karar: dışa aktarımda her harf, kendi alfa görüntüsünün eş-değer eğrileriyle (kare yürüyüşü, kapalı çokgen,
  Douglas–Peucker 0,1 piksel) **dolu** çizilir. Tek eşik %21 fark bırakıyordu; harfin mürekkep değerleri 4 düzeye
  en iyi biçimde nicemlenir (Lloyd–Max, 256'lık histogram, 30 adım), her düzey bir katman olur: eşik komşu tonların
  ortası, en açık katmanın eşiği en açık tonun yarısı. Katmanlar açıktan koyuya, saydamlıksız üst üste boyanır
  (SVG `fill-rule="evenodd"`, PDF `f*`). Baskı farkı tona çarpılır; tonu %2'nin altında kalan katman atılır.
- Vuruşlar kalır: canlandırma ("Çizimi oynat") ve harfler arası bağ çizgileri hâlâ vuruşla çizilir.
- Ölçü (`./gradlew :core:vurus`, 6 yazı tipi, aynı K-25 ölçüsü): sayfa farkı **%22,9 → %2,1** (bulanık),
  %29,6 → %3,7 (ham). Hedef tuttu. PDF'i Cairo ile çizip ölçünce %4,1, Poppler ile %7,3 (kenar yumuşatma farkı).
- Katman sayısı denemesi (harf düzeyi, ham): 1 → %21, 2 → %10,5, 3 → %7,9, 4 → %5,7, 6 → %5,5. 4 seçildi: 6 katman
  dosyayı %50 büyütüyor, fark çok az iniyor. Bedeli SVG'de sayfa başına ≈ 400 KB (vuruşlarla ≈ 110 KB); noktalar
  0,1 piksel duyarlıkla yazılır.
- Görünmez damga yine yok (piksel deseni vektöre girmez); "yapay üretim" kaydı aynen yazılır.
- Python aynı katmanları çıkarır (528 katman, köşe köşe en çok 0,001 piksel fark; capraz denetimi 19/19).

## K-28 — Bitişik bölmede nokta/virgül ve uzantı uyumu (23 Aralık 2026)

- Sorun: en zayıf bitişik yazı tipi Sacramento %84,8 (denetim %82,2), ç %85; hedef ≥ %88 (1.1 kabulü). Hataların
  iki kaynağı: (1) satır sonundaki nokta hiç kesilmiyor ya da önceki harfin kuyruğu noktaya veriliyordu (Sacramento
  6 noktanın 6'sı); (2) dar harf dizilerinde ("attı", "kitabımı") kesimler bir harf kayıyordu: çıkıntılı harfin
  (t, l, b) ilmeği komşu çıkıntısız harfe (a, ı) gidiyordu.
- Karar 1 — noktalama: nokta ve virgülün eni kalem kalınlığına bağlı, yazı tipine göre çok değişir; genişlik
  cezası büyük harfler gibi gevşek (σ 1,2). Tabanda duran ayrı küçük parça noktalama için alt işaret cezası
  doğurmaz.
- Karar 2 — uzantı uyumu: her dilimde yazı bandının 0,45 x yüksekliğinden fazla üstüne çıkan (çıkıntı) ve altına
  inen (kuyruk) mürekkep sayılır; ayrı küçük parçalar (nokta, şapka) sayılmaz. Küçük harflerde: b d f h k l t
  diliminde çıkıntı yoksa, öteki harflerin diliminde çıkıntı varsa ceza (en çok 2); g ğ j p q y diliminde kuyruk
  yoksa, öteki harflerde kuyruk varsa ceza (f, z, ç, ş serbest; bazı yazı tiplerinde iner). Büyük harf, rakam ve
  noktalama bu cezayı almaz.
- Ceza ve pay denemesi (ayar / denetim, Sacramento): ceza 1 → %87,5 / %84,4; 2 → %87,9 / %84,0; 3 → %88,3 / %82,7;
  pay 0,3 → aynı Sacramento, toplamda biraz iyi ama denetimde aynı; 0,8 → zayıf. Ceza 2, pay 0,45 seçildi: 3 ayar
  metninde hedefi geçiyor ama denetimde düşürüyor (ayara uydurma).
- Denenip bırakılan: t'nin ayrı çizgisini üst işaret saymamak, geniş parçaları işaretten çıkarmak (etkisiz);
  ç çengelini dik izdüşümle ç'ye vermek (+1 harf, değmedi).
- Sonuç (6 yazı tipi): ayar %93,7 → **%95,0**, denetim %92,4 → **%93,2**; Sacramento %84,8 → %87,9 (denetim
  %82,2 → %84,0); ç %85 → %88 (denetim %81, değişmedi); büyük harf %98 → %100. Ekrem'in ayrık sayfası 142/142.
  Sacramento'nun kalan hataları: çok dar kelime aralığında iki kelimenin birleşmesi ("parkta top"), t çizgisinin
  iki harfe yayılması, büyük harf süsünden başlayan kaymalar. Yazı tipiyle daha fazla ayar yerine 1.2'de gerçek
  bitişik sayfayla ölçmek doğru olur.
- Python aynı kesimleri verir (capraz: Dancing Script 209 kesim farklı 0, Sacramento profili bayt bayt aynı).

## K-29 — Görünmez damga küçültülmüş görselde de bulunur (23 Aralık 2026)

- Sorun: damga desenin 64 piksellik dönemine katlanarak aranıyordu; görsel küçültülünce dönem değişir, damga
  bulunamıyordu (yarı boyutta güç 3,0, eşik 7). Paylaşılan görseller çoğu zaman küçültülür.
- Karar: damganın kendisi değişmedi (eski çıktılar aynen bulunur); yalnızca denetleme genişledi. Özgün boyutta
  bulunamazsa desenin görseldeki dönemi, ortadaki en çok 1024×1024'lük bölgenin ince ayrıntısının yatay ve dikey
  öz-ilintisinden kestirilir (12–199 piksel arası tepe, parabolle ondalığa). Tepe dönemin bir katı olabileceğinden
  1..8'de birleri, her birinin ±0,003 çevresi 0,001 adımla denenir (0,25–2 ölçek). Her denemede piksel merkezi
  özgün koordinata ((x+0,5)/ölçek) taşınıp 64'lük ızgaraya katlanır; ilinti 64×64 FFT ile. En yüksek güç alınır.
- Eşik aynı (7). Damgasız 8 görselde ve onların 0,5 ve 0,7 küçültmelerinde tüm ölçekler denenince en yüksek güç
  4,4; damgalı görselde 0,33–1,5 arası her ölçekte 14–29.
- Denetim ekranı ve beceri, damga küçültülmüş görselde bulunursa ölçeği de söyler.
- Python aynı gücü ve ölçeği bulur (capraz: yarı boyutta 22,96 / 22,96, ölçek 0,501).
- Sınır: döndürülmüş ya da perspektifli (ekrandan fotoğrafı çekilmiş) görsel denenmedi; damganın bilerek
  sökülmesine karşı koruma iddia edilmez.

## K-30 — Bağ yönü her harfin kendi mürekkebinden (23 Aralık 2026)

- Sorun: 1.3'te (K-23) bağ yönü kesim noktasında, iki harfin ortak bağ çizgisinden ölçülüyordu; soldaki harfin
  çıkışı ile sağdakinin girişi aynı yönü taşıyordu. Bağ eğrisi iki ucunda bu yöne teğet çizildiği için eğrilik
  öğrenilmiyordu: uçlar arası dönüşün gerçeğe uzaklığı 29,2°, düz çizimde 30,6° (%4 iyileşme). 1.3'ün eğrilik
  ölçütü ölçülmemişti.
- Karar: harf kesildikten sonra bağ noktasının yönü o harfin kendi mürekkebinden (vuruş maskesi: en koyunun
  2/5'i üstü) aynı izleme yöntemiyle yeniden ölçülür. Soldaki harfin çıkışı kendi çizgisinin bittiği yönü,
  sağdakinin girişi kendi çizgisinin başladığı yönü taşır. Ölçülemezse (çok kısa çizgi) iki yanlı yön kalır.
  Kesimler değişmez (bölme oranları aynı); `.klm` biçimi aynı (sürüm 4), yalnızca değer daha doğru. Eski profiller
  aynen açılır ve eski yönle çizilir.
- Ölçü (`KALEM_BAG=1 ./gradlew :core:bitisik`, 4 bitişik yazı tipi, denetim metni): dönüş farkı 30,6° (düz) →
  **16,7°** (%45). Uçlardaki açı farkı yatay çizime göre %60 az. Hedef (%50) dönüşte tutmadı.
- Python aynı yönleri verir (capraz: Dancing Script profili bayt bayt aynı).
- `KALEM_IKI_YANLI=1` yalnızca ölçüm için eski davranışı açar.

## K-31 — B2.1: taranmış PDF formunda çizgi ve hücre bulma (23 Aralık 2026)

- Sorun: B2 (K-22) çizgi ve hücreleri yalnızca PDF'in çizim komutlarından buluyordu; taranmış (sayfa resmi olan)
  formlarda liste boş geliyordu. Gerçek formların çoğu taranmış.
- Karar: sayfada hiç çizim yoksa ve sayfanın en az yarısını kaplayan bir resim varsa çizgiler resmin
  piksellerinden bulunur. Koyu: zeminden (90. yüzdelik) belirgin koyu (zeminin %12'si, en az 30 ton) her piksel;
  böylece açık renkli defter satırları da sayılır. Eğiklik −2°..2° arasında 0,05° adımla, yatay izdüşümü en keskin
  yapan açıdan bulunur, resim düzeltilir. Her satırda 0,5 mm'lik boşlukları kapatılmış koyu koşular, komşu
  satırlarda üst üste binenler birleştirilerek (merdivenleşmiş hafif eğik çizgi dahil) parça olur; 1,5 mm'den ince
  ve 5 mm'den uzun parçalar çizgidir. Dikey çizgiler aynı yöntemle devrik resimde. Sonra hücre ve yazı çizgisi
  bulma B2'deki gibi (düzeltilmiş çerçevede); her çizgi ve hücre merkezinden özgün (eğik) yerine kaydırılır.
- Taramada etiket okunamaz: `imza_alani` bilinmiyor (`null`) olarak döner; beceri yapay zekâya sayfanın
  görüntüsüne bakıp imza yerine yazmamasını söyler. Yalnız bir isimden oluşan imza benzeri metin zaten reddedilir.
- Ölçüm: B2'nin 10 formu 200 dpi resim olarak çizilip −0,5°/0,3°/0,6° eğildi, gürültü (σ 6) ve JPEG 75 eklendi, tam
  sayfa resim PDF'i yapıldı: 48 hedefin **48'i** bulundu ve yazı 48'inde de yerine oturdu; fazladan bulunan 1
  (`testler/test_pdf_duzen.py`). Sayfa başına ≈ 2 sn.
- Sınır: 90° döndürülmüş resim, eğri ya da perspektifli (telefonla çekilmiş) sayfa, çok soluk çizgi denenmedi.

## K-32 — Bağ yönü karşı ucun yüksekliğine göre (23 Aralık 2026)

- Sorun: K-30'dan sonra bağın her ucu kendi yazılışının yönüyle çiziliyordu; aynı harfin girişi soldaki harfe
  göre değişir ("o"dan sonra yüksekten, "a"dan sonra tabandan gelir). Dönüş farkı 16,7° (%45), hedef %50.
- Karar: yazarken bağ kurulunca sağdaki harfin giriş yönü, o harfin (kullanılan) yazılışları arasından giriş
  noktası soldaki harfin çıkış yüksekliğine en yakın 5 yazılışın yön ortancasıdır; soldakinin çıkış yönü de
  simetrik olarak sağdakinin giriş yüksekliğine göre. Yükseklik taban çizgisinden, x yüksekliği cinsinden. Yön
  bilinen yazılış yoksa yazılışın kendi yönü kalır. Seçilen yazılış ve bağ noktasının yeri değişmez.
- Komşu sayısı denemesi (dönüş farkı): 1 → 17,9°, 3 → 15,2°, 5 → **14,0°**, 7 → 14,0°, 10 → 14,3°. 5 seçildi.
- Sonuç: dönüş farkı 30,6° (düz) → 14,0° (%54); uçlardaki açı farkı değişmedi (%60). Bölme oranları ve Ekrem'in
  sayfası (142/142) değişmedi. Python aynı çizer (capraz 18/18).

## K-33 — Hız ölçümü ve hızlı hizalama (23 Aralık 2026)

**Karar:** `:core:hiz` ölçüm görevi eklendi. V4 modelinin eğitimindeki esnek hizalama, bir düğümü oynatınca
tüm 40×40 görüntüyü yeniden bükmek yerine yalnızca o düğümün etkilediği en çok 2×2 hücreyi (≤20×20 piksel)
yeniden büküp enerji farkını orada hesaplar.

**Neden:** ölçümde tek yavaş adım modelin eğitimiydi (≈4 sn bilgisayarda, telefonda daha uzun); ayrıştırma ve
yazma birer saniyenin altında. Enerji tamsayı toplamı olduğundan bölgesel fark tam hesapla birebir aynıdır:
model bit bit değişmez, eski profiller ve Python becerisi etkilenmez.

**Sonuç:** eğitim 3977 ms → ≈0,7 sn (≈6 kat); diğer adımlar değişmedi.

## K-34 — Büyük ekran düzeni (23 Aralık 2026)

**Karar:** Tüm ekranların içeriği en çok 720 dp genişlikte ortalanır. 840 dp'den geniş ekranlarda (Galaxy Tab
S10+, yatay telefon değil) "Yaz" ekranı iki sütundur: solda metin ve ayarlar, sağda üretilen yazı ve kaydetme
düğmeleri; iki sütun ayrı kayar. Telefon düzeni değişmedi.

**Neden:** tablette düğmeler ve metin kutusu ekran boyu uzuyor, çıktıyı görmek için her seferinde aşağı kaymak
gerekiyordu. 840 dp, Android'in "geniş pencere" sınırı.

**Sınama:** emülatörde `GenisEkranTest`: 1280×800 dp'de iki sütun var ve "Yaz" sonrası yazı sağ sütunda;
400×800 dp'de tek sütun. Gerçek Tab S10+'ta denenmedi.

## K-35 — V4'ün gerçek sayfada doğrulanması ve daha geniş bükme (23 Aralık 2026)

**Karar:** yazılış modelinde komşu düğüm kayma sınırı düğüm aralığının %30'undan %60'ına, yazarken kullanılan
kat 0,5'ten 1,0'a çıktı (Kotlin ve Python aynı). `:core:yazilisModeli`, `KALEM_FOTO` verilince gerçek sayfayı kendi
içinde yarıya bölüp yenilik ve okunurluk ölçüyor (sayfa ve görseller depoya girmez).

**Neden:** V4 yalnızca yazı tiplerinde ölçülmüştü. Gerçek sayfada gerçek iki yazılış arasındaki fark (yenilik
0,816), modelin ürettiğinden (0,930) çok büyük çıktı; sınır %30'da kat ne olursa olsun 0,92'nin altına inilemiyordu.
%60'ta ve kat 1,0'da yenilik 0,853, okunurluk %93 (gerçek %82); yazı tiplerinde ayırt etme %46 kaldı. %60'ta çizgi
kendi üstüne katlanmıyor (katlanma, fark düğüm aralığını geçince başlar).

**Sınır:** tek gerçek sayfayla öğrenilen bükmenin rastgele bükmeden üstün olduğu gösterilemedi; "Yeni yazılışlar"
anahtarı varsayılan olarak kapalı kalıyor. Kesin karar ikinci gerçek sayfa ve kör testle (1.2).

## K-36 — Satır başı oynaması doğal yazıdan (23 Aralık 2026)

**Karar:** profilde en az üç kelimeli satır (doğal yazı sayfası) varsa satır başının oynaması yalnızca o
satırlardan öğrenilir; yoksa eskisi gibi tüm satırlardan (Kotlin ve Python aynı).

**Neden:** örnek sayfanın satırları a, ö, A, Ö, 0 ve "." ile başlıyor; ilk karakterin mürekkep başlangıcı
karakterden karaktere değiştiği için satır başı olduğundan oynak ölçülüyordu (Kalam'da 0,307; gerçek 0,198).

**Sonuç:** Kalam yazma davranışı farkı %15 → %9; Caveat %11 → %12 (ölçüm oynaması), Patrick Hand değişmedi.
Kotlin–Python eşliği 18/18 (eşlik denetimi Python tarafında bir değişken çakışmasını yakaladı, düzeltildi).

## K-37 — Yeni yazılışlarda bulanıklık ve fazla bükme; 2.2.0 benzerlik ölçümü (26 Aralık 2026)

- Ölçüm: `./gradlew :core:benzerlik -Pfoto=...` Ekrem'in gerçek sayfasında yazma davranışını (20 tohum) ve harf
  çeşitlemesini (K-35 yarı bölmesi) ölçer.
- Sorun 1 — bulanıklık: bükülen harf iki kez ara değerleniyor (bükme, sonra çizim); kenarlar yumuşuyor, çizgi
  kalınlaşıyor, harf sayfada "hayalet" gibi duruyordu. Karar: bükülmüş görüntünün tonları kaynak harfin ton
  dağılımına sıra eşlemesiyle getirilir (en koyu piksel en koyu tona; kaynakta kaç piksel mürekkepse çıktıda da o
  kadar). Yalnızca tamsayı sayım; Python aynı (`ton_esle`).
- Sorun 2 — fazla bükme: K-35'teki ayar (sınır %60, kat 1,0) ölçüt tablosunda iyi görünüyordu (yenilik 0,853,
  okunurluk %92) ama Ekrem'in sayfasıyla yazınca harfler gözle görülür biçimde büküldü (b kırıldı, d ve m eğrildi).
  Yenilik ölçütü, gerçek iki yazılış arasındaki farkın bükme dışı (çizgi, harf biçimi) kısmını bükmeyle
  "tutturmayı" ödüllendiriyordu. Karar: 2.0'daki ayara dönüldü (sınır %30, kat 0,5); "biçim korunumu" ölçütü
  eklendi (koyu mürekkebin parça ve delik sayısı kaynağınkiyle aynı mı). Sonuç: biçim %94 → %98, okunurluk %90 →
  %99; yazı tiplerinde ayırt etme %44 (%50 = ayırt edilemez). Yenilik 0,926 (gerçek 0,816): kalan fark bükmeyle
  kapatılmamalı.
- Ölçüt değişikliği: yazma davranışında tek gerçek sayfanın değeri de oynak (10 satır); göreli fark ortalaması
  gürültüyü ölçüyordu. Asıl ölçüt gerçek değerin üretilen sayfaların dağılımındaki yeri (z). Ekrem'in sayfasında
  yalnız harf boşluğu ayırt ediliyor (z = +2,7; üretilen %9 dar); öbürleri |z| ≤ 0,6.
- Denendi, geri alındı: aralıkları bağlı mürekkep parçasının sınırı yerine harfin koyu mürekkebinden ölçmek
  (yazıcının harfleri dizdiği temel). Ekrem'in sayfasında harf boşluğu z'si +2,0'a indi ama yazı tiplerinde Kalam
  %9 → %15 kötüleşti. Kalan farkın büyük kısmı ölçümün kendisinden: temiz çizimde harf kutuları fotoğraftakinden
  %5–7 yüksek ölçülüyor, aralık x yüksekliğine bölündüğü için dar görünüyor.

## K-38 — Harf boyu kenar halesine göre (26 Aralık 2026)

- Sorun: Ekrem'in sayfasıyla yazılan çıktıda yalnızca harf boşluğu istatistik olarak ayırt ediliyordu (z = +2,7;
  üretilen %9 dar); taban ve satır aralığı da hep aynı yönde, daha küçük farklarla sapıyordu. Neden: x yüksekliği
  fotoğrafta bağlı mürekkep parçasının boyundan ölçülüyor, kesilen harf ise kenar halesini de taşıyor (x harflerinin
  halesiyle boyu x yüksekliğinin ≈ 1,10 katı). Harf x yüksekliğine göre büyütülünce hale de büyüyor; harfler
  aralıklara ve satıra göre ≈ %7 iri çiziliyordu.
- Karar: harfler, x harflerinin hale dahil boyunun (ayrıştırıcının temiz çizimde mürekkep saydığı en açık ton, alfa
  > 27) x yüksekliğine oranının ortancasına bölünür (1–1,15 arası). Kotlin ve Python aynı.
- Sonuç (Ekrem'in sayfası, 20 tohum): yazma davranışı farkı %7,0 → %4,8; harf boşluğu z +2,7 → −0,4, taban +0,5 →
  −0,1; en büyük |z| satır aralığında 1,4; ortalama |z| 0,79 → 0,46 (2.2.0 ölçütü tuttu). Yazı tiplerinin keskin
  sayfalarında hale küçük (1,03–1,05): Caveat %12 → %11, Patrick Hand %28 → %27, Kalam %14 → %17 (geriledi).
- Bağ biçimi (aynı sürümde denendi): bağın iki ucunun yönünü küçültmek (λ) ya da başka komşu sayıları dönüş farkını
  14,5°'nin altına indirmedi; ölçüt (≤ 11°) tutmadı. Gerçek bitişik sayfa gelince yeniden ölçülecek.

## K-39 — Kör testte gerçek satırlar bir kez gösterilir (26 Aralık 2026)

- 2.1 ve 2.2 kör test paketleri aynı sayfanın aynı gerçek satırlarını kullandı; iki PDF yan yana konunca aynı
  görüntüler gerçek satırları ele veriyordu. Ekrem'e yalnız 2.2 paketine bakması söylendi.
- Karar: bir kişiye gösterilmiş gerçek satır yeni bir kör testte yeniden kullanılmaz. Her yeni test yeni bir sayfa
  fotoğrafından ya da o sayfanın hiç gösterilmemiş satırlarından kurulur (SKILL.md, kör test). Ekrem'in sayfası
  için gösterilenler: 1, 7, 8, 9, 10. Bir sonraki kör test yeni fotoğraf sayfasıyla yapılır.

## K-40 — Bağ dönüşünün gürültü tabanı (26 Aralık 2026)

- Soru: 2.2.0'daki bağ ölçütü (dönüş farkı ≤ 11°) neden tutmadı? `KALEM_BAG=1 :core:bitisik` artık iki taban da
  ölçüyor. (1) Aynı denetim sayfasının kendi yazılışlarından tahmin (bağın kendi harfleri dışarıda, karşı ucun
  yüksekliğine göre): 14,2°. Bizim profilden tahminimiz 14,5°; harfe ve yüksekliğe bakan bir tahminle ulaşılabilecek
  en iyinin 0,3° yakınındayız. 11°, bu tür tahminin gürültü tabanının altında; ölçüt yanlış konmuştu.
- (2) Aynı harf çiftinin sayfadaki başka örneklerinin ortancası (çift ≥ 2 kez geçiyorsa): Great Vibes 18,6° → 12,7°,
  Allura 18,9° → 11,0° iyileşiyor; Dancing Script 11,5° → 15,7°, Sacramento 10,4° → 16,3° kötüleşiyor. Çifte özgü
  bağ belleği yalnız bağları tutarsız yazarlarda işe yarıyor ve profil biçimine komşu harfi eklemeyi gerektiriyor.
- Karar: kod değişmedi. 2.2.0'ın 11° hedefi "tutmadı" olarak kalır (sonuç görüldükten sonra ölçüt değiştirilmez).
  2.3 için aday ölçüt, Ekrem'in gerçek bitişik sayfası ölçülmeden önce sabitlendi: o sayfada bağ dönüş farkı, aynı
  sayfanın harf + yükseklik tabanına en çok 1° uzak. Çifte özgü bellek Ekrem'in gerçek bitişik sayfası gelince onunla denenecek: gerçek
  bir kişinin bağları hangi gruba benziyor, o sayfa gösterir.

## K-41 — Hale ölçümünde keskin kenar payı (26 Aralık 2026)

- Sorun: K-38'den sonra Kalam yazı tipinin yazma davranışı farkı %13,6 → %16,6'ya çıktı. Nedeni: yazı tiplerinin
  keskin sayfalarında kenar yumuşatması (≈ 1 piksel) hale sayılıyor, oran 1,03–1,04 çıkıyordu. Harfler küçülünce
  bütün aralıklar x yüksekliğine göre ≈ %3,5 açılıyordu (Kalam'da satır aralığı 3,63 → 3,76, gerçek 3,60). Ekrem'in
  sayfasında da satır aralığı aynı nedenle 3,60'a çıkıp z = −1,4 olmuştu.
- Karar: hale boyundan 1 piksel düşülür (keskin kenarın kendi yumuşatması). Yazı tiplerinde oran 1'e iner;
  Ekrem'in fotoğraf halesi kalır. Kotlin ve Python aynı.
- Sonuç: yazı tipleri 2.1 değerlerine döndü (Caveat %12,2, Kalam %13,6, Patrick Hand %28,3). Ekrem'in sayfası (20
  tohum): ortalama |z| 0,46 → 0,42, en büyük |z| 1,4 → 1,2 (harf boşluğu); satır aralığı z −1,4 → −0,4. Göreli
  farkların ortalaması %4,8 → %5,8 (harf boşluğu %1 → %4, satır başı %10 → %14; ikisi de sapma içinde). 2.2.0
  ölçütleri tutmaya devam ediyor.

## K-42 — Yazı tiplerinde satır başı oynaması ölçüm gürültüsü (26 Aralık 2026)

- Soru: Patrick Hand'in yazma davranışı farkı neden %28 (öbürleri %12–14)? Farkın çoğu tek özellikten: satır başı
  oynaması (gerçek 0,075, öğrenilen 0,35, üretilen 0,27).
- Bulgu: sahte yazarların hepsinde satır başı aynı biçimde oynar (110 + U(0, 20) piksel, sapması ≈ 0,15–0,2 x
  yüksekliği). Ölçülen değerler 6–12 satırdan çıktığı için 0,07 ile 0,37 arasında dağılıyor; Patrick'in doğal yazı
  sayfasında 4. ve 5. satırlar rastlantıyla sağa düşmüş. Yazı tipinin sol boşluğunu düzeltmek de (denendi, geri
  alındı) bu dağılımı değiştirmedi; ölçümleri yalnızca karıştırdı (Kalam %14 → %10, Patrick %28 → %41).
- Karar: kodda değişiklik yok. Yazı tiplerinin V2 tablosundaki satır başı satırı tek sayfalık ve gürültülü; benzerlik
  kararları Ekrem'in sayfasındaki 20 tohumlu z ölçümüyle verilir (orada satır başı z +0,4).

## K-43 — Gerçek boş formlarda beceri (26 Aralık 2026)

- Beceri ilk kez kurumların gerçek boş formlarında (Alman, İspanyol, Lüksemburg, Fransız; taranmış kopyalar dahil),
  sıfırdan kurulup yalnız SKILL.md'yle denendi. Kabul ölçütleri denemeden önce yazıldı (docs/BECERI-GERCEK-FORMLAR.md).
- Sekiz gerçek hata bulundu ve testleriyle düzeltildi: imza çizgisi (yazı altta ya da uzakta), kayık sayfa kutusunda
  kayma, şifreli PDF, eksik karakterin bildirilmemesi, uzun metnin yeniden bölünmemesi, büyütülen satırın kesilmesi
  (yazıcıda, Kotlin ve Python), silinen alan çerçevesi, karakter kutulu alanlar. Kurulum belgesine sanal ortam eklendi.
- Kurallar gevşetilmedi: imza yerleri ve yalnız isimden oluşan metin yine reddedilir.
