package kalem.cekirdek

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/**
 * Kotlin–Python çapraz denetimi (beceri/kalem-el-yazisi): yalnızca sentetik (OFL yazı tipi) sayfalar.
 *
 * ./gradlew :core:capraz -Pdizin=/tmp/kalem-capraz
 *
 * Dizine yazar: ornek.png, dogal.png (sahte sayfalar), kotlin.klm (iki sayfadan, stilli sürüm 2 profil),
 * kotlin-stil.png / kotlin-stilsiz.png (damgasız, tohum 7). Dizinde python.klm varsa okur, aynı baytlarla
 * geri yazılıp yazılmadığını ve stilini yazdırır, onunla da python-profil-kotlin.png üretir.
 *
 * V2.1 (harf kalitesi): kotlin-kalite.txt (kotlin.klm, kotlin-ornek.klm ve bozuk yazılışlı kotlin-bozuk.klm için
 * her yazılışın Kalite kararı: kullan, sorunlar, benzerlik bitleri) ve kotlin-bozuk-secimli.png /
 * kotlin-bozuk-tum.png (bozuk profilden, otomatik seçim açık / kapalı; damgasız, tohum 7).
 *
 * V3 (bitişik): bitisik.png (DancingScript, SahteBitisik), ondan kotlin-bitisik.klm (bağ noktalı, sürüm 3),
 * kotlin-bitisik.txt (satır raporları, her yazılışın boyutu, tabanı ve bağ noktaları bit bit) ve
 * kotlin-bitisik-stil.png / kotlin-bitisik-stilsiz.png (bağlı yazım; damgasız, tohum 7).
 */
fun main(args: Array<String>) {
    val dizin = File(args[0]).apply { mkdirs() }
    val ornek = Sahte.sayfa("Caveat", OrnekMetin.METIN, 41L, Sahte.Bozulma.HAFIF)
    val dogal = Sahte.sayfa("Caveat", OrnekMetin.DOGAL, 42L, Sahte.Bozulma.HAFIF, satirEgimi = 1f)
    ImageIO.write(ornek, "png", File(dizin, "ornek.png"))
    ImageIO.write(dogal, "png", File(dizin, "dogal.png"))
    // PNG'den geri okunur: Python da aynı pikselleri ayrıştırır.
    val b = HarfBankasi("Caveat", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Caveat", 0L))
    for ((ad, metin) in listOf("ornek.png" to OrnekMetin.METIN, "dogal.png" to OrnekMetin.DOGAL)) {
        val img = ImageIO.read(File(dizin, ad))
        val s = Ayristirici.ayristir(img.width, img.height, Sahte.argb(img), metin)
        println("$ad: satır ${s.basariliSatir}/${s.satirlar.size}, harf ${s.glifler.size}")
        b.ekle(s)
    }
    File(dizin, "kotlin.klm").outputStream().use { b.yaz(it) }
    // Ara adım: ayrıştırıcının gördüğü (küçültülmüş, aydınlığı düzeltilmiş) gri görüntü, float32 büyük uçlu.
    run {
        val img = ImageIO.read(File(dizin, "dogal.png"))
        val n = Islem.arkaPlaniDuzelt(Islem.kucult(GriGoruntu.argbden(img.width, img.height, Sahte.argb(img)), Ayristirici.ISLEME_UZUN_KENAR).first)
        val bb = java.nio.ByteBuffer.allocate(8 + 4 * n.v.size)
        bb.putInt(n.en); bb.putInt(n.boy); for (v in n.v) bb.putFloat(v)
        File(dizin, "n-dogal.f32").writeBytes(bb.array())
    }
    // Yalnızca örnek sayfadan (harf aralığı öğrenilmemiş, stil var) profil.
    run {
        val img = ImageIO.read(File(dizin, "ornek.png"))
        val t = HarfBankasi("Caveat", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Caveat", 0L))
        t.ekle(Ayristirici.ayristir(img.width, img.height, Sahte.argb(img), OrnekMetin.METIN))
        File(dizin, "kotlin-ornek.klm").outputStream().use { t.yaz(it) }
        println("kotlin örnek-yalnız stil: ${t.stil}")
        val y = Yazici.yaz(t, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 3L, damga = false, kagit = Kagit.CIZGILI, dogallik = 1.5f))
        ImageIO.write(Sahte.bufferedImage(y.goruntu), "png", File(dizin, "kotlin-ornek-stil.png"))
    }
    println("kotlin stil: ${b.stil}")
    yazdir(b.stil!!)

    // V2.1: kalite kararları. Bozuk profil: noktası kesilmiş i, yarı boyda a, satırdan yukarı kaymış e (ilk yazılışlar).
    val bozuk = HarfBankasi("Caveat", b.onay)
    for ((_, l) in b.glifler) for (g in l) bozuk.ekle(g)
    bozuk.sayfaSayisi = b.sayfaSayisi
    bozuk.stil = b.stil
    run {
        fun kopya(g: Glif, alfa: ByteArray = g.alfa, tabanY: Float = g.tabanY, xy: Float = g.xYukseklik) =
            Glif(g.karakter, g.en, g.boy, alfa, tabanY, xy, g.sayfa)
        val i0 = bozuk.glifler['i']!![0]
        val k = Kalite.murekkepKutusu(i0)
        val noktasiz = i0.alfa.copyOf()
        val govdeUstu = (k[1] until k[3]).first { y -> (0 until i0.en).count { x -> (i0.alfa[y * i0.en + x].toInt() and 255) > 25 } == 0 }
        for (y in 0..govdeUstu) for (x in 0 until i0.en) noktasiz[y * i0.en + x] = 0
        bozuk.glifler['i']!![0] = kopya(i0, alfa = noktasiz)
        bozuk.glifler['a']!![0] = bozuk.glifler['a']!![0].let { kopya(it, xy = it.xYukseklik * 2f) }
        bozuk.glifler['e']!![0] = bozuk.glifler['e']!![0].let { kopya(it, tabanY = it.tabanY - 0.8f * it.xYukseklik) }
    }
    File(dizin, "kotlin-bozuk.klm").outputStream().use { bozuk.yaz(it) }
    val ornekProfil = HarfBankasi.oku(ByteArrayInputStream(File(dizin, "kotlin-ornek.klm").readBytes()))
    File(dizin, "kotlin-kalite.txt").printWriter().use { w ->
        for ((ad, banka) in listOf("kotlin.klm" to b, "kotlin-ornek.klm" to ornekProfil, "kotlin-bozuk.klm" to bozuk)) {
            var ayrilan = 0
            for ((c, d) in Kalite.degerlendir(banka)) for ((i, x) in d.withIndex()) {
                if (!x.kullan) ayrilan++
                val sorunlar = x.sorunlar.joinToString(",") { it.name }.ifEmpty { "-" }
                w.println(String.format(java.util.Locale.ROOT, "%s %04X %d %d %s %08x %.7f", ad, c.code, i,
                    if (x.kullan) 1 else 0, sorunlar, java.lang.Float.floatToRawIntBits(x.benzerlik), x.benzerlik))
            }
            println("kalite $ad: ayrılan $ayrilan / ${banka.glifSayisi}")
        }
    }
    for ((ad, secim) in listOf("kotlin-bozuk-secimli.png" to true, "kotlin-bozuk-tum.png" to false)) {
        val y = Yazici.yaz(bozuk, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 7L, damga = false, enIyiYazilislar = secim))
        ImageIO.write(Sahte.bufferedImage(y.goruntu), "png", File(dizin, ad))
        println("$ad: ${y.goruntu.en}x${y.goruntu.boy}")
    }
    fun ciz(banka: HarfBankasi, ad: String, stilli: Boolean) {
        val y = Yazici.yaz(banka, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 7L, damga = false, stilKullan = stilli))
        ImageIO.write(Sahte.bufferedImage(y.goruntu), "png", File(dizin, ad))
        println("$ad: ${y.goruntu.en}x${y.goruntu.boy} satırlar=${y.satirMetinleri}")
    }
    ciz(b, "kotlin-stil.png", true)
    ciz(b, "kotlin-stilsiz.png", false)

    // V4: aynı profilden yazılış modeli (bileşenler bit bit) ve modelle yazım.
    run {
        val m = YazilisModeli.egit(Kalite.kullanilacaklar(b))!!
        val sb = StringBuilder("cift ${m.ciftSayisi}\n")
        for (k in m.bilesenler.indices) {
            sb.append(java.lang.Long.toHexString(m.varyanslar[k].toRawBits()))
            for (v in m.bilesenler[k]) sb.append(' ').append(java.lang.Long.toHexString(v.toRawBits()))
            sb.append('\n')
        }
        File(dizin, "kotlin-model.txt").writeText(sb.toString())
        val y = Yazici.yaz(b, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 7L, damga = false, yeniYazilislar = true))
        ImageIO.write(Sahte.bufferedImage(y.goruntu), "png", File(dizin, "kotlin-yeni.png"))
        println("kotlin-model.txt: ${m.ciftSayisi} çift, ${m.bilesenler.size} bileşen; kotlin-yeni.png: ${y.goruntu.en}x${y.goruntu.boy}")
    }
    // K-29: damgalı yazı yarı boyuta küçültülmüş; iki taraf aynı görselde aynı gücü ve ölçeği bulmalı.
    run {
        val y = Yazici.yaz(b, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 7L))
        val k = Sahte.olcekle(Sahte.bufferedImage(y.goruntu), 0.5)
        ImageIO.write(k, "png", File(dizin, "damga-yarim.png"))
        val d = Damga.denetle(k.width, k.height, Sahte.argb(k))
        File(dizin, "kotlin-damga.txt").writeText("%.4f %s %.5f".format(java.util.Locale.ROOT, d.guc, d.bulundu, d.olcek))
        println("damga-yarim.png: güç ${d.guc}, ölçek ${d.olcek}")
    }
    // V5: aynı profille yazının vuruşları SVG olarak (çizim sırası ve kalınlıklar).
    run {
        val y = Yazici.yaz(b, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 7L, damga = false, vektor = true))
        File(dizin, "kotlin-vurus.svg").writeText(VektorCizim.svg(y, true))
        File(dizin, "kotlin-vurus.txt").writeText(y.vuruslar.joinToString("\n") { v ->
            "%.4f ".format(java.util.Locale.ROOT, v.koyuluk) + v.x.indices.joinToString(" ") { "%.3f,%.3f,%.3f".format(java.util.Locale.ROOT, v.x[it], v.y[it], v.kalinlik[it]) }
        })
        File(dizin, "kotlin-dolgu.txt").writeText(y.dolgular.joinToString("\n") { d ->
            "${d.harf} %.4f|".format(java.util.Locale.ROOT, d.koyuluk) + d.konturlar.joinToString(";") { k ->
                (0 until k.size / 2).joinToString(" ") { "%.3f,%.3f".format(java.util.Locale.ROOT, k[2 * it], k[2 * it + 1]) }
            }
        })
        println("kotlin-vurus.svg: ${y.vuruslar.size} vuruş, ${y.dolgular.size} dolgu katmanı")
    }

    // V3 (bitişik): DancingScript sahte sayfası, ondan Kotlin profili (bağ noktalı, sürüm 3) ve bağlı yazım.
    // kotlin-bitisik.txt: her satırın raporu ve her yazılışın karakteri, boyutu, tabanı, bağ noktaları.
    run {
        val sb = SahteBitisik.sayfa("DancingScript", OrnekMetin.DOGAL, 100L)
        ImageIO.write(sb.goruntu, "png", File(dizin, "bitisik.png"))
        val img = ImageIO.read(File(dizin, "bitisik.png"))
        val s = Ayristirici.ayristir(img.width, img.height, Sahte.argb(img), OrnekMetin.DOGAL)
        val t = HarfBankasi("DancingScript", Onay(OnayTuru.ORNEK_YAZI_TIPI, "DancingScript", 0L))
        t.ekle(s)
        File(dizin, "kotlin-bitisik.klm").outputStream().use { t.yaz(it) }
        println("bitisik.png: satır ${s.basariliSatir}/${s.satirlar.size}, harf ${s.glifler.size}, " +
            "bağ noktalı ${s.glifler.count { it.giris != null || it.cikis != null }}")
        File(dizin, "kotlin-bitisik.txt").printWriter().use { w ->
            for (r in s.satirlar) w.println("satir ${r.sira} ${r.bulunan} ${r.basarili}")
            fun bag(p: BagNoktasi?) = if (p == null) "-" else String.format(java.util.Locale.ROOT, "%08x,%08x,%08x",
                java.lang.Float.floatToRawIntBits(p.x), java.lang.Float.floatToRawIntBits(p.y), java.lang.Float.floatToRawIntBits(p.kalinlik))
            for (g in s.glifler) w.println(String.format(java.util.Locale.ROOT, "glif %04X %d %d %08x %s %s", g.karakter.code,
                g.en, g.boy, java.lang.Float.floatToRawIntBits(g.tabanY), bag(g.giris), bag(g.cikis)))
        }
        for ((ad, stilli) in listOf("kotlin-bitisik-stil.png" to true, "kotlin-bitisik-stilsiz.png" to false)) {
            val y = Yazici.yaz(t, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 7L, damga = false, stilKullan = stilli))
            ImageIO.write(Sahte.bufferedImage(y.goruntu), "png", File(dizin, ad))
            println("$ad: ${y.goruntu.en}x${y.goruntu.boy}")
        }
    }

    // 1.1: ikinci bitişik sayfa (ince yazı tipi Sacramento, büyük harf ve ç/ğ ağırlıklı ayar metni); yalnızca profil.
    run {
        val sb = SahteBitisik.sayfa("Sacramento", SahteBitisik.AYAR3, 102L)
        ImageIO.write(sb.goruntu, "png", File(dizin, "bitisik2.png"))
        File(dizin, "bitisik2-metin.txt").writeText(SahteBitisik.AYAR3)
        val img = ImageIO.read(File(dizin, "bitisik2.png"))
        val s = Ayristirici.ayristir(img.width, img.height, Sahte.argb(img), SahteBitisik.AYAR3)
        val t = HarfBankasi("Sacramento", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Sacramento", 0L))
        t.ekle(s)
        File(dizin, "kotlin-bitisik2.klm").outputStream().use { t.yaz(it) }
        println("bitisik2.png: satır ${s.basariliSatir}/${s.satirlar.size}, harf ${s.glifler.size}")
    }

    val py = File(dizin, "python.klm")
    if (py.exists()) {
        val bayt = py.readBytes()
        val p = HarfBankasi.oku(ByteArrayInputStream(bayt))
        val o = ByteArrayOutputStream()
        p.yaz(o)
        println("python.klm: sürüm ${java.nio.ByteBuffer.wrap(bayt, 4, 4).int}, glif ${p.glifSayisi}, " +
            "Kotlin'in geri yazdığı baytlar aynı: ${o.toByteArray().contentEquals(bayt)}")
        println("python stil: ${p.stil}")
        p.stil?.let { yazdir(it) }
        val k = File(dizin, "kotlin.klm").readBytes()
        println("python.klm == kotlin.klm: ${bayt.contentEquals(k)}")
        ciz(p, "python-profil-kotlin.png", true)
    }
}

private fun yazdir(s: Stil) {
    val alanlar = listOf(
        s.harfAraligi, s.harfAraligiSapma, s.kelimeAraligi, s.kelimeAraligiSapma, s.tabanSapma,
        s.satirEgimiSapma, s.olcekSapma, s.satirAraligi, s.solKenarSapma,
    )
    println("  bitler: " + alanlar.joinToString(" ") { Integer.toHexString(java.lang.Float.floatToRawIntBits(it)) } +
        " n=${s.harfBoslukSayisi}/${s.kelimeBoslukSayisi}/${s.satirSayisi} sag=${s.sag.size} sol=${s.sol.size}")
}
