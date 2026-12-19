package kalem.cekirdek

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

/**
 * Gerçek bir örnek sayfa fotoğrafını tanılar (depoya konmaz; gercek-ornekler/ git dışıdır).
 * ./gradlew :core:tani -Pfoto=gercek-ornekler/x.jpg  -> core/build/tani/
 * Çıktılar: duzeltilmis.png (kâğıt), murekkep.png (Sauvola), harfler.png (satır satır kesilen harf ve atanan karakter).
 */
fun main(args: Array<String>) {
    val foto = File(args[0])
    val dizin = File(args[1]).apply { mkdirs() }
    val img = when {
        args[0].endsWith("sahte-los") -> Sahte.telefonFotografi(Sahte.sayfa("Caveat", OrnekMetin.METIN, 3), 9, karanlik = 0.55f)
        args[0].endsWith("sahte-kareli") -> Sahte.kareliDefterFotografi(Sahte.sayfa("Kalam", OrnekMetin.METIN, 4), 3)
        else -> ImageIO.read(foto)
    }
    val h = Fotograf.hazirla(img.width, img.height, Sahte.argb(img))
    println(h.rapor.ozet + (h.rapor.hata ?: ""))
    yaz(h.goruntu, File(dizin, "duzeltilmis.png"))
    val (kk, _) = Islem.kucult(h.goruntu, 2000)
    val nn = Islem.arkaPlaniDuzelt(kk)
    val mm = Islem.murekkep(nn, maxOf(12, maxOf(nn.en, nn.boy) / 80))
    yaz(GriGoruntu(nn.en, nn.boy, FloatArray(mm.size) { if (mm[it]) 0f else 1f }), File(dizin, "murekkep.png"))
    run {
        val kal = Islem.kalemKalinligi(mm, nn.en, nn.boy)
        val har = Bilesenler.bul(mm, nn.en, nn.boy)
        val yazi = Ayristirici.metinParcalari(har, mm, nn.en, nn.boy, kal)
        val boylar = yazi.map { it.boy }.sorted()
        println("kalinlik=$kal enAzAlan=${maxOf(6f, 0.6f * kal * kal)} parca=${yazi.size} medyanBoy=${boylar[boylar.size / 2]}")
        val bx0 = yazi.minOf { it.x0 }; val bx1 = yazi.maxOf { it.x1 }; val by0 = yazi.minOf { it.y0 }; val by1 = yazi.maxOf { it.y1 }
        println("blok x $bx0..$bx1 y $by0..$by1")
        val secili = yazi.map { it.etiket }.toSet()
        val atilan = har.bilesenler.filter { it.etiket !in secili && it.x0 >= bx0 - 20 && it.x1 <= bx1 + 20 && it.y0 >= by0 - 20 && it.y1 <= by1 + 20 }
        println("blok içinde atılan: " + atilan.joinToString { "(${it.x0},${it.y0} ${it.en}x${it.boy} a=${it.alan})" })
        val kucukler = yazi.filter { it.alan < 60 }.sortedBy { it.y0 }
        println("küçükler: " + kucukler.joinToString { "(${it.x0},${it.y0} ${it.en}x${it.boy} a=${it.alan})" })
    }
    val s = Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
    for (r in s.satirlar) println("satır ${r.sira}: beklenen ${r.beklenen.length}, bulunan ${r.bulunan}, ${if (r.basarili) "eşlendi" else "YOK"} ${r.not}")
    println("uyarılar: ${s.uyarilar}")
    println("kesilen: ${s.glifler.size}")
    // İletişim sayfası
    val hucre = 64
    val satirlar = OrnekMetin.SATIRLAR.size
    val sheet = BufferedImage(hucre * 19, (hucre + 18) * satirlar, BufferedImage.TYPE_INT_RGB)
    val g = sheet.createGraphics()
    g.color = Color.WHITE; g.fillRect(0, 0, sheet.width, sheet.height)
    g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
    g.font = Font(Font.SANS_SERIF, Font.BOLD, 14)
    var i = 0
    for ((si, satir) in OrnekMetin.SATIRLAR.withIndex()) {
        val beklenen = satir.filterNot { it.isWhitespace() }
        val rapor = s.satirlar.firstOrNull { it.sira == si + 1 }
        if (rapor == null || !rapor.basarili) continue
        for (k in beklenen.indices) {
            if (i >= s.glifler.size) break
            val gl = s.glifler[i++]
            val o = minOf((hucre - 4f) / gl.en, (hucre - 4f) / gl.boy, 1.5f)
            val bi = BufferedImage(gl.en, gl.boy, BufferedImage.TYPE_INT_RGB)
            for (y in 0 until gl.boy) for (x in 0 until gl.en) {
                val a = 255 - (gl.alfaAl(x, y) * 255).toInt()
                bi.setRGB(x, y, (a shl 16) or (a shl 8) or a)
            }
            val x0 = k * hucre
            val y0 = si * (hucre + 18)
            g.drawImage(bi, x0 + 2, y0 + 2, (gl.en * o).toInt(), (gl.boy * o).toInt(), null)
            g.color = Color(200, 30, 30)
            g.drawString(gl.karakter.toString(), x0 + 4, y0 + hucre + 14)
            g.color = Color(220, 220, 220)
            g.drawRect(x0, y0, hucre, hucre)
        }
    }
    g.dispose()
    ImageIO.write(sheet, "png", File(dizin, "harfler.png"))
    // Aynı cümlenin bu profille yazılmış hali (önce/sonra karşılaştırması için).
    run {
        val banka = HarfBankasi("tani", Onay(OnayTuru.KENDI_YAZIM, "", 0L))
        banka.ekle(s)
        println("stil: ${banka.stil}")
        val cumle = "Merhaba! Bu satırları Kalem, örnek sayfadaki harflerimden yeniden yazdı.\nTürkçe harfler de var: ğ, ü, ş, ı, ö, ç."
        for ((ad, stilli) in listOf("cikti-v1.png" to false, "cikti.png" to true)) {
            val y = Yazici.yaz(banka, cumle, YaziAyari(sayfaEni = 1600, xYukseklik = 32f, tohum = 7L, damga = false, stilKullan = stilli))
            val bi = BufferedImage(y.goruntu.en, y.goruntu.boy, BufferedImage.TYPE_INT_RGB)
            bi.setRGB(0, 0, y.goruntu.en, y.goruntu.boy, y.goruntu.piksel, 0, y.goruntu.en)
            ImageIO.write(bi, "png", File(dizin, ad))
        }
        // Elle çıkarma (V2.1): -Pcikar=l:2,a:1 ile verilen yazılışlar çıkarılmadan ve çıkarılınca.
        System.getProperty("kalem.cikar")?.takeIf { it.isNotBlank() }?.let { liste ->
            val metin = cumle + "\nKalem ile yollar, lale, bilgi, kalemlik ve ilk el yazısı."
            fun ciz(b: HarfBankasi, ad: String, enIyi: Boolean) {
                val y = Yazici.yaz(b, metin, YaziAyari(sayfaEni = 1600, xYukseklik = 32f, tohum = 7L, damga = false, enIyiYazilislar = enIyi))
                val bi = BufferedImage(y.goruntu.en, y.goruntu.boy, BufferedImage.TYPE_INT_RGB)
                bi.setRGB(0, 0, y.goruntu.en, y.goruntu.boy, y.goruntu.piksel, 0, y.goruntu.en)
                ImageIO.write(bi, "png", File(dizin, ad))
            }
            ciz(banka, "cikarma-once.png", false)
            val ikinci = HarfBankasi("tani", banka.onay).also { it.stil = banka.stil }
            for ((_, l) in banka.glifler) for (g in l) ikinci.ekle(g)
            for (p in liste.split(',').map { it.trim().split(':') }.sortedByDescending { it[1].toInt() }) {
                println("çıkar ${p[0]}${p[1]}: " + ikinci.cikar(p[0][0], p[1].toInt() - 1))
            }
            ciz(ikinci, "cikarma-sonra.png", true)
        }
        val gercek = banka.stil
        if (gercek != null) {
            val tablo = StilKarsilastirma.tablo(gercek,
                // 20 tohum: 5 tohumluk ölçüm ±%3 oynuyor (aynı profilde %6 ile %13 arası görüldü).
                StilKarsilastirma.uretilenStiller(banka, OrnekMetin.METIN, false, 1L..20L),
                StilKarsilastirma.uretilenStiller(banka, OrnekMetin.METIN, true, 1L..20L))
            println(tablo)
            File(dizin, "stil.md").writeText(tablo)
        }
    }
}

private fun yaz(gr: GriGoruntu, f: File) {
    val img = BufferedImage(gr.en, gr.boy, BufferedImage.TYPE_INT_RGB)
    for (i in gr.v.indices) {
        val d = (gr.v[i] * 255).toInt().coerceIn(0, 255)
        img.setRGB(i % gr.en, i / gr.en, (d shl 16) or (d shl 8) or d)
    }
    ImageIO.write(img, "png", f)
}
