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
    fun ciz(banka: HarfBankasi, ad: String, stilli: Boolean) {
        val y = Yazici.yaz(banka, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 7L, damga = false, stilKullan = stilli))
        ImageIO.write(Sahte.bufferedImage(y.goruntu), "png", File(dizin, ad))
        println("$ad: ${y.goruntu.en}x${y.goruntu.boy} satırlar=${y.satirMetinleri}")
    }
    ciz(b, "kotlin-stil.png", true)
    ciz(b, "kotlin-stilsiz.png", false)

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
