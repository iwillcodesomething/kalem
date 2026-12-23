package kalem.cekirdek

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Uçtan uca ölçüm. Çalıştırma: ./gradlew :core:degerlendir
 *
 * Her yazar (açık lisanslı el yazısı yazı tipi) için:
 *  1. Örnek sayfa (hafif fotoğraf bozulmasıyla) -> harf bankası B1
 *  2. Aynı yazarın ikinci, bağımsız örnek sayfası -> başvuru bankası B2
 *  3. B1 ile örnek sayfada geçmeyen tümceler yazılır -> çıktı
 *  4. Çıktı yeniden ayrıştırılır -> G; G'nin hangi yazarın B2'sine en çok benzediğine bakılır
 */
fun main(args: Array<String>) {
    val dizin = File(args.firstOrNull() ?: "build/degerlendirme")
    dizin.mkdirs()
    val rapor = StringBuilder()
    rapor.appendLine("# Kalem ölçüm sonuçları (otomatik)\n")
    rapor.appendLine("Yazarlar: ${Sahte.YAZARLAR.joinToString()} (OFL el yazısı yazı tipleri, harfler tek tek rastgele eğim/ölçek/kaymayla çizilir).\n")

    // --- Sağlamlık: bozulma düzeyine göre satır eşleme oranı ---
    rapor.appendLine("## 1. Örnek sayfadan harf çıkarma\n")
    rapor.appendLine("| Bozulma | Eşlenen satır | Kesilen harf | Doğru karaktere atanan |")
    rapor.appendLine("|---|---|---|---|")
    val toplamSatir = OrnekMetin.SATIRLAR.size
    fun duz(boz: Sahte.Bozulma): (String, Int) -> AyristirmaSonucu = { y, wi ->
        Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 100L + wi, boz), OrnekMetin.METIN).second
    }
    fun telefon(karanlik: Float): (String, Int) -> AyristirmaSonucu = { y, wi ->
        val foto = Sahte.telefonFotografi(Sahte.sayfa(y, OrnekMetin.METIN, 100L + wi), 400L + wi, karanlik)
        val h = Fotograf.hazirla(foto.width, foto.height, Sahte.argb(foto))
        if (wi == 0 && karanlik == 0f) {
            ImageIO.write(foto, "png", File(dizin, "telefon-fotografi-$y.png"))
            ImageIO.write(griResim(h.goruntu), "png", File(dizin, "telefon-duzeltilmis-$y.png"))
        }
        if (h.rapor.hata != null) AyristirmaSonucu(emptyList(), emptyList(), 0f, listOf(h.rapor.hata!!))
        else Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
    }
    val ayristirmaDurumlari = listOf(
        "Yok" to duz(Sahte.Bozulma.YOK),
        "Hafif" to duz(Sahte.Bozulma.HAFIF),
        "Kaba" to duz(Sahte.Bozulma.KABA),
        "Telefon: masada eğik çekim, lamba" to telefon(0f),
        "Telefon: aynısı, loş oda" to telefon(0.55f),
        "Kareli defter: spiral delik, kablo, soluk kalem" to { y: String, wi: Int ->
            val foto = Sahte.kareliDefterFotografi(Sahte.sayfa(y, OrnekMetin.METIN, 100L + wi), 700L + wi)
            val h = Fotograf.hazirla(foto.width, foto.height, Sahte.argb(foto))
            if (wi == 0) ImageIO.write(foto, "png", File(dizin, "kareli-defter-$y.png"))
            if (h.rapor.hata != null) AyristirmaSonucu(emptyList(), emptyList(), 0f, listOf(h.rapor.hata!!))
            else Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
        },
    )
    for ((ad, uret) in ayristirmaDurumlari) {
        var satir = 0
        var harf = 0
        var dogru = 0
        for ((wi, y) in Sahte.YAZARLAR.withIndex()) {
            val s = uret(y, wi)
            satir += s.basariliSatir
            harf += s.glifler.size
            dogru += dogruAtanan(y, s.glifler)
        }
        val beklenenHarf = OrnekMetin.METIN.count { !it.isWhitespace() } * Sahte.YAZARLAR.size
        rapor.appendLine(
            "| $ad | $satir / ${toplamSatir * Sahte.YAZARLAR.size} | $harf / $beklenenHarf | " +
                "%.1f%% |".format(100.0 * dogru / maxOf(1, harf))
        )
        println("bozulma=$ad satir=$satir harf=$harf dogru=$dogru")
    }

    // --- Benzerlik ve yazar tanıma ---
    rapor.appendLine("\n## 2. Üretilen yazının benzerliği ve yazar tanıma\n")
    rapor.appendLine("Benzerlik: harf biçimlerinin normalleştirilmiş çapraz ilintisi (1 = aynı). \"Kendi\" = üretilen yazı ile aynı yazarın bağımsız ikinci örnek sayfası; \"En yakın başka\" = diğer 5 yazar içinde en yüksek.\n")
    rapor.appendLine("| Yazar | Çıktı yeniden ayrışan satır | Kendi | En yakın başka | Tanınan yazar |")
    rapor.appendLine("|---|---|---|---|---|")
    val b1 = HashMap<String, HarfBankasi>()
    val b2 = HashMap<String, HarfBankasi>()
    for ((wi, y) in Sahte.YAZARLAR.withIndex()) {
        b1[y] = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 200L + wi, Sahte.Bozulma.HAFIF), OrnekMetin.METIN).first
        b2[y] = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 300L + wi, Sahte.Bozulma.HAFIF), OrnekMetin.METIN).first
    }
    var dogruTanima = 0
    var kendiToplam = 0.0
    var baskaToplam = 0.0
    for ((wi, y) in Sahte.YAZARLAR.withIndex()) {
        val cikti = Yazici.yaz(b1[y]!!, OrnekMetin.DENEME_METNI, YaziAyari(sayfaEni = 1800, xYukseklik = 34f, tohum = 7L + wi, harfAraligi = 0.22f))
        val img = Sahte.bufferedImage(cikti.goruntu)
        if (wi < 2) ImageIO.write(img, "png", File(dizin, "cikti-$y.png"))
        val metin = cikti.satirMetinleri.joinToString("\n")
        val (g, s) = Sahte.banka(y, img, metin)
        val puanlar = Sahte.YAZARLAR.associateWith { Benzerlik.bankaBenzerligi(g, b2[it]!!) }
        val enIyi = puanlar.maxBy { it.value }.key
        val kendi = puanlar[y]!!
        val baska = puanlar.filterKeys { it != y }.values.max()
        if (enIyi == y) dogruTanima++
        kendiToplam += kendi
        baskaToplam += baska
        rapor.appendLine("| $y | ${s.basariliSatir} / ${s.satirlar.size} | %.3f | %.3f | $enIyi |".format(kendi, baska))
        println("yazar=$y satir=${s.basariliSatir}/${s.satirlar.size} kendi=$kendi baska=$baska tanınan=$enIyi")
    }
    val n = Sahte.YAZARLAR.size
    rapor.appendLine("\nYazar tanıma doğruluğu: **$dogruTanima / $n**. Ortalama benzerlik: kendi %.3f, en yakın başka %.3f.".format(kendiToplam / n, baskaToplam / n))

    // --- Damga ---
    rapor.appendLine("\n## 3. Görünmez damga\n")
    rapor.appendLine("Eşik: güç ≥ ${Damga.ESIK}.\n")
    rapor.appendLine("| Durum | Güç | Bulundu | Ölçek |")
    rapor.appendLine("|---|---|---|---|")
    val cikti = Yazici.yaz(b1["Kalam"]!!, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 3L, kagit = Kagit.CIZGILI))
    val img = Sahte.bufferedImage(cikti.goruntu)
    ImageIO.write(img, "png", File(dizin, "cikti-cizgili-Kalam.png"))
    val ornekSayfa = Sahte.sayfa("Kalam", OrnekMetin.METIN, 5L, Sahte.Bozulma.HAFIF)
    ImageIO.write(ornekSayfa, "png", File(dizin, "ornek-sayfa-Kalam.png"))
    val durumlar = listOf(
        "Ham PNG" to img,
        "JPEG kalite 85" to Sahte.jpeg(img, 0.85f),
        "JPEG kalite 60" to Sahte.jpeg(img, 0.60f),
        "Kırpılmış (sol üst 37×51 px kesik)" to img.getSubimage(37, 51, img.width - 80, img.height - 90),
        "Yarı boyuta küçültülmüş" to kucult(img, 0.5),
        "0,7'ye küçültülmüş + JPEG 80" to Sahte.jpeg(kucult(img, 0.7), 0.8f),
        "Üçte birine küçültülmüş" to kucult(img, 1.0 / 3),
        "1,5 kat büyütülmüş" to kucult(img, 1.5),
        "Damgasız, yarı boyut" to kucult(ornekSayfa, 0.5),
        "Damgasız (örnek sayfa fotoğrafı)" to ornekSayfa,
        "Damgasız (damga kapalı üretim)" to Sahte.bufferedImage(Yazici.yaz(b1["Kalam"]!!, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 3L, damga = false)).goruntu),
    )
    for ((ad, im) in durumlar) {
        val d = Damga.denetle(im.width, im.height, Sahte.argb(im))
        rapor.appendLine("| $ad | %.1f | ${if (d.bulundu) "evet" else "hayır"} | ${if (d.bulundu) "%.3f".format(d.olcek) else "–"} |".format(d.guc))
        println("damga $ad guc=${d.guc} bulundu=${d.bulundu}")
    }

    // --- V2: yazma davranışı ---
    rapor.appendLine("\n## 4. Yazma davranışı (V2)\n")
    rapor.appendLine("Her yazara ayrı bir harf aralığı ve satır eğimi verildi. Profil: örnek sayfa + doğal yazı sayfası. " +
        "\"Gerçek\": aynı yazarın bağımsız üçüncü (doğal yazı) sayfasından ölçülen. V1/V2: profille yazılan deneme metni " +
        "yeniden ayrıştırılıp ölçülür (5 tohum ortalaması). Değerler x yüksekliği cinsinden. Göreli fark |üretilen − gerçek| / max(gerçek, 0,1); 0,1 x yüksekliğinden küçük farklar gözle seçilmez.\n")
    for ((y, bosluk, egim) in V2_YAZARLARI) {
        val (b, _) = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 500L, Sahte.Bozulma.HAFIF, harfBoslugu = bosluk, satirEgimi = egim), OrnekMetin.METIN)
        val dogal = Sahte.sayfa(y, OrnekMetin.DOGAL, 501L, Sahte.Bozulma.HAFIF, harfBoslugu = bosluk, satirEgimi = egim)
        b.ekle(Ayristirici.ayristir(dogal.width, dogal.height, Sahte.argb(dogal), OrnekMetin.DOGAL))
        val bagimsiz = Sahte.sayfa(y, OrnekMetin.DENEME_METNI + "\n" + OrnekMetin.DOGAL, 502L, Sahte.Bozulma.HAFIF, harfBoslugu = bosluk, satirEgimi = egim)
        val gercek = Stil.birlestir(listOf(Ayristirici.ayristir(bagimsiz.width, bagimsiz.height, Sahte.argb(bagimsiz), OrnekMetin.DENEME_METNI + "\n" + OrnekMetin.DOGAL).stilOlcumu))!!
        val v1 = StilKarsilastirma.uretilenStiller(b, OrnekMetin.DENEME_METNI, false)
        val v2 = StilKarsilastirma.uretilenStiller(b, OrnekMetin.DENEME_METNI, true)
        rapor.appendLine("### $y (harf boşluğu ${"%.2f".format(bosluk)} em, satır eğimi ±${"%.1f".format(egim)}°)\n")
        rapor.appendLine(StilKarsilastirma.tablo(gercek, v1, v2))
        println("v2 $y fark v1=${StilKarsilastirma.ortalamaFark(StilKarsilastirma.ortalama(gercek, v1))} v2=${StilKarsilastirma.ortalamaFark(StilKarsilastirma.ortalama(gercek, v2))}")
        if (y == V2_YAZARLARI[0].first) {
            ImageIO.write(Sahte.bufferedImage(Yazici.yaz(b, OrnekMetin.DENEME_METNI, YaziAyari(sayfaEni = 1800, xYukseklik = 34f, tohum = 3L, damga = false, stilKullan = false)).goruntu), "png", File(dizin, "v1-$y.png"))
            ImageIO.write(Sahte.bufferedImage(Yazici.yaz(b, OrnekMetin.DENEME_METNI, YaziAyari(sayfaEni = 1800, xYukseklik = 34f, tohum = 3L, damga = false)).goruntu), "png", File(dizin, "v2-$y.png"))
            ImageIO.write(bagimsiz, "png", File(dizin, "gercek-$y.png"))
        }
    }

    File(dizin, "SONUC.md").writeText(rapor.toString())
    println(rapor)
}

/** V2 ölçümündeki yazarlar: yazı tipi, harf boşluğu (yazı tipi boyunun oranı), satır eğimi (±derece). */
val V2_YAZARLARI = listOf(
    Triple("Caveat", 0.12f, 1.2f),
    Triple("Kalam", 0.50f, 0.4f),
    Triple("PatrickHand", 0.28f, 2.0f),
)

/** Kesilen harflerin kaçı, yazı tipinin temiz çiziminde kendi karakterine en çok benziyor. */
fun dogruAtanan(yazar: String, glifler: List<Glif>): Int {
    val karakterler = OrnekMetin.TUM_KARAKTERLER.toSet().filter { !it.isWhitespace() }
    val temiz = karakterler.associateWith { Benzerlik.vektor(Sahte.temizGlif(yazar, it)) }
    var dogru = 0
    for (g in glifler) {
        val v = Benzerlik.vektor(g)
        // Biçimce özdeş çiftler (o/O, s/S, c/C, ...) ve nokta/virgül gibi işaretler ayırt edilemez; aynı aileden sayılır.
        val enIyi = temiz.maxBy { Benzerlik.ncc(v, it.value) }.key
        if (enIyi == g.karakter || ayniAile(enIyi, g.karakter)) dogru++
    }
    return dogru
}

private val AILELER = listOf("oO0", "cC", "sS", "uU", "vV", "wW", "xX", "zZ", "çÇ", "şŞ", "öÖ", "üÜ", "pP", "kK", "lI1|ı", ".,'", "jJ", "(", ")")
private fun ayniAile(a: Char, b: Char) = AILELER.any { a in it && b in it }

private fun kucult(img: BufferedImage, o: Double): BufferedImage {
    val w = (img.width * o).toInt()
    val h = (img.height * o).toInt()
    val c = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
    val g = c.createGraphics()
    g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
    g.drawImage(img, 0, 0, w, h, null)
    g.dispose()
    return c
}


private fun griResim(g: GriGoruntu): BufferedImage {
    val img = BufferedImage(g.en, g.boy, BufferedImage.TYPE_INT_RGB)
    for (i in g.v.indices) {
        val d = (g.v[i] * 255).toInt().coerceIn(0, 255)
        img.setRGB(i % g.en, i / g.en, (d shl 16) or (d shl 8) or d)
    }
    return img
}
