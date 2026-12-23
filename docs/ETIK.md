# Kötüye kullanıma karşı kurallar

El yazısı taklidi; sahte belge, sahte not ve imza sahteciliği için kullanılabilir. Kalem bu yüzden şu
kuralları kodda uygular. Bu kurallar kaldırılarak yapılan çatallar (fork) bu projenin değildir.

## 1. Yalnızca izinli yazı

- Profil oluşturmadan önce uygulama kimin yazısı olduğunu sorar: **kendi yazım** ya da **izin veren biri**.
- "İzin veren biri" seçilirse kişinin adı yazılmadan devam edilmez; onay türü ve tarih profile kaydedilir.
- Örnek yazı tipleri yalnızca deneme profili içindir.

## 2. İmza yok

- "imza", "paraf", "signature", "imzalı" geçen metinler yazılmaz.
- Yalnızca 2–3 büyük harfle başlayan kelimeden oluşan kısa metinler ("Ayşe Yılmaz" gibi) imza ya da ad
  yerine kullanılabileceği için reddedilir.
- Kalem bitişik yazı ve imza biçimi üretmez.

## 3. Çıktılar varsayılan olarak işaretli

- **Görünmez damga:** sayfaya 64×64 piksellik, gözle görülmeyen (±4/255) bir desen eklenir. JPEG
  sıkıştırma (kalite 60'a kadar ölçüldü), kırpma ve yeniden boyutlandırmadan (üçte birine küçültmeden 1,5 kat
  büyütmeye kadar ölçüldü, K-29) sonra da bulunur. Daha çok küçültülmüş ya da çok sıkıştırılmış görselde
  kaybolabilir; damganın bilerek sökülmesine karşı koruma iddia edilmez (DEGERLENDIRME.md).
- **PNG kaydı:** dosyaya "Kalem ile yapay üretilmiştir" metin kaydı yazılır.
- **Damga denetle** ekranı, herhangi bir görselin Kalem çıktısı olup olmadığını söyler.
- Damga ve PNG kaydı varsayılan olarak açıktır. Ekrem'in kararıyla (KARARLAR K-14) bir ayardır: APK'da Yaz
  ekranındaki **Görünmez damga** anahtarı, becerideki `--damgasiz` bayrağı. Kapatan kişi, çıktının gerçek el
  yazısı sanılabileceğini bilerek kapatır; imza engeli ve izin adımı ise kapatılamaz.

## 4. Gizlilik

- Uygulamada internet izni yoktur (manifestten silinir, CI her derlemede denetler).
- Fotoğraflar ve profiller yalnızca telefonda, uygulamanın kendi klasöründe durur; yedeklemeye girmez.
- Depoya hiçbir gerçek kişinin el yazısı konmaz; örnekler açık lisanslı yazı tiplerinden üretilir.
