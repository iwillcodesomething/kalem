# Araştırma notu (V0 öncesi, Aralık 2026)

Soru: Birkaç örnek el yazısından, o kişinin yazısına çok benzeyen yeni metni **telefonda, dış API olmadan**
ve **açık lisansla** nasıl üretebiliriz?

## Bakılan açık çalışmalar

| Çalışma | Yöntem | Kod lisansı | Not |
|---|---|---|---|
| Handwriting-Transformers (HWT, 2021) | GAN + transformer, birkaç kelimeden stil | MIT | IAM ile eğitilmiş, yalnızca İngilizce karakterler |
| VATr / VATr++ (2023) | Görsel arketipli transformer, az örnekle stil | MIT | IAM; Türkçe harf yok |
| One-DM (2024) | Tek örnekten difüzyon | MIT | Ağır; telefonda yavaş |
| DiffusionPen (2024) | Az örnekli difüzyon | MIT | IAM; GPU ister |
| WordStylist (2023) | Kelime düzeyinde difüzyon | MIT | Yazar kimliği eğitimde sabit |
| SDT (2023), DiffInk | Kalem izi (vuruş) üretimi | MIT | Çevrimiçi (dokunmatik) örnek ister |
| Graves 2013 tekrar uygulamaları (Grzego, X-rayLaser) | RNN + karışım yoğunluğu, vuruş | MIT | IAM-OnDB ile eğitilmiş |
| sjvasquez/handwriting-synthesis | Graves | Lisans yok | Kullanılamaz |

## Engeller

1. **Veri lisansı.** Bu modellerin neredeyse hepsi IAM veri tabanıyla eğitildi. IAM'in kullanım koşulu
   "yalnızca ticari olmayan araştırma" (fki.tic.heia-fr.ch). Bu ağırlıklarla dağıtılan bir uygulama açık
   kaynak olsa bile serbestçe kullanılamaz.
2. **Türkçe.** Eğitim verisinde ç, ğ, ı, İ, ö, ş, ü yok; model bu harfleri üretemez.
3. **Telefon.** Difüzyon modelleri bir satır için GPU'da saniyeler alır; telefonda dakikalar ve yüzlerce MB demektir.
4. **Kişiye benzerlik.** Az örnekli modeller "benzer havada" yazı üretir; harf biçimini kişiden birebir
   almaz. Ölçülen yazar tanıma başarıları sınırlıdır.

## Sonuç

V0 için **harf bankası** yolu seçildi (ayrıntı: KARARLAR K-01): kişinin kendi harfleri kesilip yeni metinde
doğal oynamalarla yeniden dizilir. Model ve veri lisansı sorunu yok, Türkçe tam, telefonda anında çalışır,
harf biçimi doğrudan kişiden gelir. Bitişik yazı ve harf bağları ileriki sürümlere kaldı (YOL-HARITASI.md).

Öğrenen model, ancak kişinin kendi verisiyle telefonda eğitilebilecek ya da lisansı temiz bir veriyle
(ör. gönüllülerden izinli toplanmış Türkçe el yazısı) eğitilebilecek hâle gelince değerlendirilecek.
