package kalem.cekirdek

import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.font.FontRenderContext
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * V3 ölçümü için bitişik (el yazısı bağlı) sahte sayfalar.
 *
 * Açık lisanslı (OFL) bitişik yazı tipleri yazar sayılır. Kelimeler yazı tipinin kendi glif konumlarıyla
 * çizilir, böylece harfler birbirine bağlanır. Her glifin çizgisi ayrıca çizilip "hangi mürekkep pikseli hangi
 * harfin" haritası çıkarılır: kesilen harfin doğru mürekkebi alıp almadığı bu haritayla ölçülür.
 *
 * Sayfa döndürülmez ve küçültülmez (en 1900 piksel): ayrıştırıcının koordinatları sayfanınkiyle aynı kalır.
 */
object SahteBitisik {
    /**
     * Ayarlarda hiç kullanılmayan denetim metni: yöntem DOGAL ve DENEME metinleri üzerinde geliştirildi; bu metin
     * yalnızca sonucun o metinlere özgü olmadığını göstermek için ölçülür.
     */
    const val DENETIM =
        "Annem bahçede çiçek dikerken ben kitap okudum.\n" +
            "Kış gelince dağ evine gidip şöminenin başında oturacağız.\n" +
            "Çocuklar parkta top oynuyor, kuşlar ağaçlarda ötüyor.\n" +
            "Doktor, ilacını düzenli içersen yakında iyileşirsin dedi.\n" +
            "Mektubu postaneye götürüp hemen yolladım."

    /** Üçüncü ayar metni (1.1): g/ğ halkası, ç çengeli ve büyük harf süsleri için. Denetim metni ayarda kullanılmaz. */
    const val AYAR3 =
        "Gece geç saatte Ayşe ağabeyine güzel bir öğüt verdi.\n" +
            "Çağla ile Güneş, Ege kıyısında çakıl taşı topladı.\n" +
            "Yağmur dinince Gökçe bağdaki üzümleri toplamaya gitti.\n" +
            "Erzurum, Giresun ve Çorum gezisi çok eğlenceliydi."

    val YAZARLAR = listOf("DancingScript", "GreatVibes", "Allura", "Sacramento", "KaushanScript", "Courgette")

    /** [sahip]: her piksel için (satır·1000 + harf sırası) ya da -1. Harf sırası boşluklar sayılmadan verilir. */
    class Sayfa(val goruntu: BufferedImage, val sahip: IntArray, val metin: String, val xYukseklik: Float)

    fun sayfa(yazar: String, metin: String, tohum: Long, boyut: Float = 64f, gurultu: Float = 3f): Sayfa {
        val rnd = Random(tohum)
        val font = Sahte.yaziTipi(yazar, boyut)
        val satirlar = metin.lines()
        val en = 1900
        val satirYuk = (boyut * 2.1f).toInt()
        val boy = satirYuk * (satirlar.size + 1) + 100
        val img = BufferedImage(en, boy, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color(250, 249, 245)
        g.fillRect(0, 0, en, boy)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color(28, 40, 110)
        val frc = FontRenderContext(null, true, true)
        val xYuk = font.createGlyphVector(frc, "x").visualBounds.height.toFloat()
        val sahip = IntArray(en * boy) { -1 }
        val kapsam = FloatArray(en * boy)
        for ((si, satir) in satirlar.withIndex()) {
            var x = 90f + rnd.nextFloat() * 25f
            val taban = 70f + satirYuk * (si + 1) - satirYuk * 0.3f
            var harf = 0
            for (kelime in satir.split(' ')) {
                if (kelime.isEmpty()) { x += boyut * 0.3f; continue }
                val gv = font.createGlyphVector(frc, kelime)
                val olcek = 1f + (rnd.nextFloat() - 0.5f) * 0.08f
                val t = AffineTransform()
                t.translate(x.toDouble(), (taban + (rnd.nextFloat() - 0.5f) * boyut * 0.06f).toDouble())
                t.rotate(Math.toRadians(((rnd.nextFloat() - 0.5f) * 3f).toDouble()))
                t.scale(olcek.toDouble(), olcek.toDouble())
                g.fill(t.createTransformedShape(gv.outline))
                for (i in 0 until gv.numGlyphs) {
                    val sekil = t.createTransformedShape(gv.getGlyphOutline(i))
                    val r = sekil.bounds
                    if (r.width <= 0 || r.height <= 0) { harf++; continue }
                    val pay = 3
                    val kx = r.x - pay; val ky = r.y - pay
                    val kw = r.width + 2 * pay; val kh = r.height + 2 * pay
                    val k = BufferedImage(kw, kh, BufferedImage.TYPE_BYTE_GRAY)
                    val kg = k.createGraphics()
                    kg.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                    kg.color = Color.WHITE
                    kg.translate(-kx, -ky)
                    kg.fill(sekil)
                    // Kenar pikselleri de bir harfe ait sayılsın diye ince bir dış çizgi.
                    kg.color = Color(110, 110, 110)
                    kg.stroke = BasicStroke(3f)
                    kg.draw(sekil)
                    kg.color = Color.WHITE
                    kg.fill(sekil)
                    kg.dispose()
                    val ras = k.raster
                    for (yy in 0 until kh) for (xx in 0 until kw) {
                        val px = kx + xx; val py = ky + yy
                        if (px < 0 || py < 0 || px >= en || py >= boy) continue
                        val v = ras.getSample(xx, yy, 0) / 255f
                        val j = py * en + px
                        if (v > 0.02f && v > kapsam[j]) {
                            kapsam[j] = v; sahip[j] = si * 1000 + harf
                        }
                    }
                    harf++
                }
                x += gv.logicalBounds.width.toFloat() * olcek + boyut * (0.28f + rnd.nextFloat() * 0.12f)
            }
        }
        g.dispose()
        // Hafif kâğıt gölgesi ve gürültü (geometri değişmez).
        val ga = rnd.nextFloat() * 6.28f
        for (y in 0 until boy) for (x in 0 until en) {
            val p = img.getRGB(x, y)
            val u = (x.toFloat() / en - 0.5f) * cos(ga) + (y.toFloat() / boy - 0.5f) * sin(ga)
            val isik = 1f - 0.18f * (u + 0.5f)
            val n = gauss(rnd) * gurultu
            fun k(v: Int) = (v * isik + n).toInt().coerceIn(0, 255)
            img.setRGB(x, y, (k((p shr 16) and 255) shl 16) or (k((p shr 8) and 255) shl 8) or k(p and 255))
        }
        return Sayfa(img, sahip, metin, xYuk)
    }

    class Sonuc(
        val toplam: Int, val dogru: Int, val eslenenSatir: Int, val satir: Int, val harfIoU: Map<Pair<Int, Int>, Float>,
        val tani: KesimTanisi? = null,
    ) {
        val oran get() = if (toplam == 0) 0f else dogru.toFloat() / toplam
    }

    /**
     * Bir sayfayı ayrıştırır ve her harfin doğru mürekkebi alıp almadığını ölçer. Harf, kesilen mürekkep pikselleriyle
     * gerçek mürekkep pikselleri arasındaki örtüşme (kesişim/birleşim) [esik] ve üstündeyse doğru sayılır.
     */
    /**
     * [pay] > 0 ise iki harfin birleştiği yerin çevresi (x yüksekliğinin [pay] katı yarıçapında, başka harfe ait
     * mürekkebin bulunduğu pikseller) sayılmaz. Bağ çizgisinin hangi harfe ait olduğu yazı tipinin tasarım tercihidir;
     * bağın ortasından kesmek de doğrudur.
     */
    fun olc(s: Sayfa, esik: Float = 0.7f, pay: Float = 0.25f): Sonuc {
        val img = s.goruntu
        val a = Ayristirici.ayristir(GriGoruntu.argbden(img.width, img.height, Sahte.argb(img)), s.metin, taniTopla = true)
        if (System.getenv("KALEM_AYRINTI") != null) {
            println("  eğim=${a.tani?.egim}")
            for (r in a.satirlar) println("  satır ${r.sira} ${if (r.basarili) "ok" else "YOK"} bulunan=${r.bulunan} ${r.not}")
        }
        val t = a.tani!!
        check(t.olcek == 1f && t.en == img.width && t.boy == img.height) { "Ölçüm sayfası küçültülmemeli" }
        val satirlar = s.metin.lines().filter { l -> l.any { !it.isWhitespace() } }
        val toplam = satirlar.sumOf { l -> l.count { !it.isWhitespace() } }
        // Ayrıştırıcı sayfayı döndürdüyse gerçek harf haritası da aynı biçimde döndürülür (Islem.dondur ile aynı formül).
        val sahip = if (kotlin.math.abs(t.egim) < 0.25f) s.sahip else {
            val rad = Math.toRadians(t.egim.toDouble())
            val sn = sin(rad).toFloat(); val cs = cos(rad).toFloat()
            val cx = t.en / 2f; val cy = t.boy / 2f
            IntArray(t.en * t.boy) { i ->
                val dx = i % t.en - cx; val dy = i / t.en - cy
                val kx = (cs * dx - sn * dy + cx).roundToInt(); val ky = (sn * dx + cs * dy + cy).roundToInt()
                if (kx in 0 until t.en && ky in 0 until t.boy) s.sahip[ky * t.en + kx] else -1
            }
        }
        val r = (pay * s.xYukseklik).roundToInt()
        val onemsiz = BooleanArray(t.en * t.boy)
        // Yalnızca aynı mürekkep parçasında (birbirine bağlı) iki harfin buluştuğu yer sayılmaz; ayrı duran nokta,
        // virgül ya da şapka yakındaki harfe çok yakın olsa da ölçülür.
        val parca = if (r > 0) Bilesenler.bul(t.murekkep, t.en, t.boy).etiket else IntArray(0)
        if (r > 0) for (i in sahip.indices) {
            val gs = sahip[i]
            if (gs < 0 || !t.murekkep[i]) continue
            val x = i % t.en; val y = i / t.en
            loop@ for (dy in -r..r) for (dx in -r..r) {
                val xx = x + dx; val yy = y + dy
                if (xx < 0 || yy < 0 || xx >= t.en || yy >= t.boy) continue
                val j = yy * t.en + xx
                if (t.murekkep[j] && sahip[j] >= 0 && sahip[j] != gs && parca[j] == parca[i]) { onemsiz[i] = true; break@loop }
            }
        }
        val tahmin = IntArray(t.en * t.boy) { -1 }
        for (h in t.harfler) for (p in h.pikseller) tahmin[p] = h.satir * 1000 + h.sira
        val gercekSay = HashMap<Int, Int>()
        val tahminSay = HashMap<Int, Int>()
        val ortak = HashMap<Int, Int>()
        for (i in tahmin.indices) {
            if (!t.murekkep[i] || onemsiz[i]) continue
            val gs = sahip[i]
            if (gs < 0) continue
            gercekSay.merge(gs, 1, Int::plus)
            val ts = tahmin[i]
            if (ts >= 0) {
                tahminSay.merge(ts, 1, Int::plus)
                if (ts == gs) ortak.merge(gs, 1, Int::plus)
            }
        }
        val iou = HashMap<Pair<Int, Int>, Float>()
        var dogru = 0
        for ((si, l) in satirlar.withIndex()) {
            val n = l.count { !it.isWhitespace() }
            for (k in 0 until n) {
                val id = si * 1000 + k
                val o = ortak[id] ?: 0
                val birlesim = (gercekSay[id] ?: 0) + (tahminSay[id] ?: 0) - o
                val v = if (birlesim == 0) 0f else o.toFloat() / birlesim
                iou[si to k] = v
                if (System.getenv("KALEM_SAYILAR") != null && v < 0.7f) {
                    // Gerçek pikseller hangi tahmine gitti (tanı).
                    val nereye = HashMap<Int, Int>()
                    for (i in tahmin.indices) if (t.murekkep[i] && !onemsiz[i] && sahip[i] == id) nereye.merge(tahmin[i], 1, Int::plus)
                    val harf = l.filterNot { it.isWhitespace() }
                    val dagilim = nereye.entries.sortedByDescending { it.value }.take(3).joinToString { (ts, n) ->
                        if (ts < 0) "kesilmedi:$n" else "${harf.getOrNull(ts % 1000)}${ts % 1000}:$n" }
                    println("   $si:$k '${harf[k]}' ortak=$o gercek=${gercekSay[id]} tahmin=${tahminSay[id]} -> $dagilim")
                }
                if (v >= esik) dogru++
            }
        }
        return Sonuc(toplam, dogru, a.basariliSatir, satirlar.size, iou, t)
    }

    /** Tanı görüntüsü: her harf sırayla renklendirilir; yanlış bölünen harfler kırmızı. */
    fun taniGorseli(s: Sayfa, r: Sonuc): BufferedImage {
        val t = r.tani!!
        val img = BufferedImage(t.en, t.boy, BufferedImage.TYPE_INT_RGB)
        val renkler = intArrayOf(0x1F5FBF, 0x1A9E3A)
        val yanlis = intArrayOf(0xFF0000, 0xFF00C8)
        for (i in 0 until t.en * t.boy) img.setRGB(i % t.en, i / t.en, if (t.murekkep[i]) 0xBBBBBB else 0xFFFFFF)
        val g = img.createGraphics()
        g.font = java.awt.Font(java.awt.Font.SANS_SERIF, java.awt.Font.PLAIN, 14)
        for (h in t.harfler) {
            val dogru = (r.harfIoU[h.satir to h.sira] ?: 0f) >= 0.7f
            val renk = if (dogru) renkler[h.sira % 2] else yanlis[h.sira % 2]
            var mx = 0L; var my = 0
            for (p in h.pikseller) { img.setRGB(p % t.en, p / t.en, renk); mx += p % t.en; my = max(my, p / t.en) }
            if (h.pikseller.isNotEmpty()) {
                g.color = Color(renk)
                g.drawString(h.karakter.toString(), (mx / h.pikseller.size).toInt() - 4, my + 16)
            }
        }
        g.dispose()
        return img
    }

    private fun gauss(r: Random): Float {
        val u = r.nextDouble(1e-9, 1.0)
        val v = r.nextDouble()
        return (sqrt(-2 * kotlin.math.ln(u)) * cos(2 * Math.PI * v)).toFloat()
    }

    @Suppress("unused")
    private fun sinirla(v: Int, a: Int, b: Int) = max(a, min(b, v))
}

/** Bitişik yazı ölçümü: ./gradlew :core:bitisik  (sonuç: core/build/bitisik/) */
fun main(args: Array<String>) {
    val dizin = java.io.File(args.getOrElse(0) { "build/bitisik" }).apply { mkdirs() }
    if (System.getenv("KALEM_YAZ") != null) { yazmaDenemesi(dizin); return }
    if (System.getenv("KALEM_BAG") != null) { bagOlcumu(dizin); return }
    val metinler = listOf(OrnekMetin.DOGAL, OrnekMetin.DENEME_METNI, SahteBitisik.AYAR3)
    val satirlar = StringBuilder("| Yazı tipi | Doğru bölünen harf | Bağ payı olmadan | Eşlenen satır |\n|---|---|---|---|\n")
    var top = 0; var dog = 0; var katiTop = 0
    val secili = System.getenv("KALEM_YAZAR")
    // Harf sınıflarına göre (1.1): g/ğ halkası, ç çengeli, büyük harf süsleri.
    val siniflar = linkedMapOf<String, (Char) -> Boolean>(
        "g, ğ" to { c -> c == 'g' || c == 'ğ' }, "ç, Ç" to { c -> c == 'ç' || c == 'Ç' }, "Büyük harf" to { c -> c.isUpperCase() },
    )
    val sinifSay = HashMap<String, IntArray>()
    fun sinifla(metin: String, r: SahteBitisik.Sonuc, onek: String) {
        val sat = metin.lines()
        for ((key, v) in r.harfIoU) {
            val c = sat.getOrNull(key.first)?.filterNot { it.isWhitespace() }?.getOrNull(key.second) ?: continue
            for ((ad, f) in siniflar) if (f(c)) {
                val a = sinifSay.getOrPut(onek + ad) { IntArray(2) }
                a[0]++; if (v >= 0.7f) a[1]++
            }
        }
    }
    for (y in SahteBitisik.YAZARLAR.filter { secili == null || it == secili }) {
        var t = 0; var d = 0; var es = 0; var sa = 0; var kt = 0
        for ((mi, m) in metinler.withIndex()) {
            val s = SahteBitisik.sayfa(y, m, 100L + mi)
            if (mi == 0) javax.imageio.ImageIO.write(s.goruntu, "png", java.io.File(dizin, "$y.png"))
            val r = SahteBitisik.olc(s)
            val kati = SahteBitisik.olc(s, pay = 0f)
            if (System.getenv("KALEM_HATALAR") != null) {
                val sat = m.lines()
                for ((key, v) in r.harfIoU.toSortedMap(compareBy({ it.first }, { it.second }))) if (v < 0.7f) {
                    val l = sat[key.first].filterNot { it.isWhitespace() }
                    print(" ${key.first}:${l.getOrNull(key.second)}(%.2f)".format(v))
                }
                println()
            }
            kt += kati.dogru
            sinifla(m, r, "ayar ")
            javax.imageio.ImageIO.write(SahteBitisik.taniGorseli(s, r), "png", java.io.File(dizin, if (mi == 0) "$y-tani.png" else "$y-tani$mi.png"))
            t += r.toplam; d += r.dogru; es += r.eslenenSatir; sa += r.satir
        }
        top += t; dog += d; katiTop += kt
        satirlar.append(String.format("| %s | %d/%d (%.0f%%) | %.0f%% | %d/%d |\n", y, d, t, 100f * d / t, 100f * kt / t, es, sa))
        println("$y: $d/$t (%.1f%%), katı %.1f%%, satır $es/$sa".format(100f * d / t, 100f * kt / t))
    }
    satirlar.append("| **Toplam** | $dog/$top (%.1f%%) | %.1f%% | |\n".format(100f * dog / top, 100f * katiTop / top))
    println("TOPLAM: $dog/$top (%.1f%%), katı %.1f%%".format(100f * dog / top, 100f * katiTop / top))
    // Denetim metni (ayarlarda kullanılmadı), başka tohumlarla.
    var dt = 0; var dd = 0
    satirlar.append("\nDenetim metni (yöntem ayarlanırken hiç kullanılmadı):\n\n| Yazı tipi | Doğru bölünen harf |\n|---|---|\n")
    for (y in SahteBitisik.YAZARLAR.filter { secili == null || it == secili }) {
        val r = SahteBitisik.olc(SahteBitisik.sayfa(y, SahteBitisik.DENETIM, 900L))
        sinifla(SahteBitisik.DENETIM, r, "denetim ")
        dt += r.toplam; dd += r.dogru
        satirlar.append(String.format("| %s | %d/%d (%.0f%%) |\n", y, r.dogru, r.toplam, 100f * r.dogru / r.toplam))
        println("denetim $y: ${r.dogru}/${r.toplam} (%.1f%%)".format(100f * r.dogru / r.toplam))
    }
    satirlar.append("| **Toplam** | $dd/$dt (%.1f%%) |\n".format(100f * dd / dt))
    println("DENETİM: $dd/$dt (%.1f%%)".format(100f * dd / dt))
    satirlar.append("\nHarf sınıflarına göre doğru bölünen (tüm yazı tipleri):\n\n| Sınıf | Ayar metinleri | Denetim metni |\n|---|---|---|\n")
    for (ad in siniflar.keys) {
        fun h(k: String) = sinifSay[k]?.let { "${it[1]}/${it[0]} (%.0f%%)".format(100f * it[1] / it[0]) } ?: "-"
        satirlar.append("| $ad | ${h("ayar $ad")} | ${h("denetim $ad")} |\n")
        println("sınıf $ad: ayar ${h("ayar $ad")}, denetim ${h("denetim $ad")}")
    }
    java.io.File(dizin, "bitisik.md").writeText(satirlar.toString())
}

/**
 * Bitişik yazma denemesi (V3): ayar metinlerinin sayfalarından profil çıkarır, denetim metnini o profille yazar.
 * Çıktı: <yazı tipi>-yazi.png (bağlı) ve <yazı tipi>-yazi-bagsiz.png (bağ noktaları silinmiş, karşılaştırma için).
 */
fun yazmaDenemesi(dizin: java.io.File) {
    val secili = System.getenv("KALEM_YAZAR")
    for (y in SahteBitisik.YAZARLAR.filter { secili == null || it == secili }) {
        val b = HarfBankasi(y, Onay(OnayTuru.ORNEK_YAZI_TIPI, y, 0))
        for ((mi, m) in listOf(OrnekMetin.DOGAL, OrnekMetin.DENEME_METNI).withIndex()) {
            val img = SahteBitisik.sayfa(y, m, 100L + mi).goruntu
            b.ekle(Ayristirici.ayristir(GriGoruntu.argbden(img.width, img.height, Sahte.argb(img)), m))
        }
        val hepsi = b.glifler.values.flatten()
        val bagli = hepsi.count { it.giris != null || it.cikis != null }
        val bagsiz = HarfBankasi(y, b.onay).also { k ->
            for (g in hepsi) k.ekle(Glif(g.karakter, g.en, g.boy, g.alfa, g.tabanY, g.xYukseklik, g.sayfa)); k.stil = b.stil
        }
        val metin = SahteBitisik.DENETIM.lines().take(3).joinToString("\n")
        fun yonsuz(n: BagNoktasi?) = n?.let { BagNoktasi(it.x, it.y, it.kalinlik) }
        val yonsuzBanka = HarfBankasi(y, b.onay).also { k ->
            for (g in hepsi) k.ekle(Glif(g.karakter, g.en, g.boy, g.alfa, g.tabanY, g.xYukseklik, g.sayfa, yonsuz(g.giris), yonsuz(g.cikis)))
            k.stil = b.stil
        }
        for ((ad, banka) in listOf("yazi" to b, "yazi-bagsiz" to bagsiz, "yazi-yonsuz" to yonsuzBanka)) {
            val r = Yazici.yaz(banka, metin, YaziAyari(sayfaEni = 1500, xYukseklik = 28f, damga = false, tohum = 3L))
            val im = java.awt.image.BufferedImage(r.goruntu.en, r.goruntu.boy, java.awt.image.BufferedImage.TYPE_INT_RGB)
            im.setRGB(0, 0, r.goruntu.en, r.goruntu.boy, r.goruntu.piksel, 0, r.goruntu.en)
            javax.imageio.ImageIO.write(im, "png", java.io.File(dizin, "$y-$ad.png"))
        }
        println("$y: ${hepsi.size} yazılış, bağ noktalı $bagli")
        if (System.getenv("KALEM_AYRINTI") != null) for (c in "nem") for (g in b.glifler[c].orEmpty().take(3)) {
            println("  $c en=${g.en} boy=${g.boy} mk=${g.murekkepAraligi} koyu=${g.koyuAralik} giris=${g.giris?.let { "%.1f,%.1f k%.1f".format(it.x, it.y, it.kalinlik) }} cikis=${g.cikis?.let { "%.1f,%.1f k%.1f".format(it.x, it.y, it.kalinlik) }} taban=${g.tabanY} xy=${g.xYukseklik}")
        }
    }
}

/**
 * 1.3 ölçümü: yazarın bağ yönü öğrenilince, ayarda hiç görülmemiş denetim metnindeki bağların açısına ne kadar
 * yaklaşılıyor? Profil üç ayar metninden çıkarılır. Denetim sayfasında her bitişik harf çiftinin gerçek bağ yönü,
 * aynı yöntemle o sayfadan ölçülür. Tahmin: profildeki o harfin çıkış (ya da sonraki harfin giriş) yönlerinin
 * ortancası. Karşılaştırma: eski çizim (yatay teğet, açı 0). Çıktı: bag.md.
 */
/** Gerçek dönüşün ölçüldüğü pencere (sabit: yöntemler aynı gerçekle karşılaştırılsın). */
const val DONUS_PENCERE = 0.3f

fun bagOlcumu(dizin: java.io.File) {
    val secili = System.getenv("KALEM_YAZAR")
    val satirlar = StringBuilder("| Yazı tipi | Bağ sayısı | Yatay çizimde ortalama açı farkı | Öğrenilmiş yönle | İyileşme |\n|---|---|---|---|---|\n")
    var topN = 0; var topEski = 0.0; var topYeni = 0.0
    var topDn = 0; var topDs = 0.0; var topDy = 0.0; var topDk = 0.0; var topDt = 0.0
    val donusSatirlari = StringBuilder("| Yazı tipi | Bağ | Düz çizimde dönüş farkı | Harf ortancası yönüyle | Karşı uca göre yönle (K-32) | İyileşme |\n|---|---|---|---|---|---|\n")
    // Glifleri satırlara ve beklenen harflere eşler (kesilemeyen harf null; sıra kaymasın diye karakterle denetlenir).
    fun gliflerSatirSatir(a: AyristirmaSonucu): List<List<Glif?>?> {
        val out = ArrayList<List<Glif?>?>()
        var k = 0
        for (r in a.satirlar) {
            if (!r.basarili) { out.add(null); continue }
            val l = ArrayList<Glif?>()
            for (c in r.beklenen) {
                if (k < a.glifler.size && a.glifler[k].karakter == c) { l.add(a.glifler[k]); k++ } else l.add(null)
            }
            out.add(l)
        }
        return out
    }
    for (y in SahteBitisik.YAZARLAR.filter { secili == null || it == secili }) {
        val b = HarfBankasi(y, Onay(OnayTuru.ORNEK_YAZI_TIPI, y, 0))
        for ((mi, m) in listOf(OrnekMetin.DOGAL, OrnekMetin.DENEME_METNI, SahteBitisik.AYAR3).withIndex()) {
            val img = SahteBitisik.sayfa(y, m, 100L + mi).goruntu
            b.ekle(Ayristirici.ayristir(GriGoruntu.argbden(img.width, img.height, Sahte.argb(img)), m))
        }
        fun ortanca(l: List<Float>): Float? = l.filter { !it.isNaN() }.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
        val kullanilan = Kalite.kullanilacaklar(b)
        val cikis = b.glifler.mapValues { (_, l) -> ortanca(l.mapNotNull { it.cikis?.yon }) }
        val giris = b.glifler.mapValues { (_, l) -> ortanca(l.mapNotNull { it.giris?.yon }) }
        val img = SahteBitisik.sayfa(y, SahteBitisik.DENETIM, 900L).goruntu
        val a = Ayristirici.ayristir(GriGoruntu.argbden(img.width, img.height, Sahte.argb(img)), SahteBitisik.DENETIM)
        val satirSatir = gliflerSatirSatir(a)
        if (System.getenv("KALEM_AYRINTI") != null) println("  $y: denetim satırları ${satirSatir.map { l -> l?.count { it != null } ?: -1 }}, glif ${a.glifler.size}")
        var n = 0; var eski = 0.0; var yeni = 0.0
        // Dönüş (eğrilik, K-30): bağın sağ ucundaki yön − sol ucundaki yön. Düz çizimde 0, öğrenilmişte
        // sağ harfin giriş yönü ortancası − sol harfin çıkış yönü ortancası.
        var dn = 0; var dSifir = 0.0; var dYeni = 0.0; var dYuk = 0.0; var dTaban = 0.0
        // Taban (gürültü tabanı): aynı denetim sayfasının kendi yazılışlarından, bağın kendi harfleri dışarıda.
        val sayfaGlif = a.glifler.groupBy { it.karakter }
        val ciftler = HashMap<String, MutableList<Triple<Float, Float, Float>>>()
        // Gerçek dönüş her iki modda da harfin kendi mürekkebinden (vuruş maskesi) tek yanlı ölçülür.
        fun tekYan(g: Glif, bn: BagNoktasi?): Float {
            if (bn == null) return Float.NaN
            val m = Vuruslar.maske(g)
            val sut = HashMap<Int, MutableList<Int>>()
            for (yy in 0 until g.boy) for (x in 0 until g.en) if (m[yy * g.en + x]) sut.getOrPut(x) { ArrayList() }.add(yy)
            return Bitisik.bagYonu(sut, bn.x, bn.y, g.xYukseklik, DONUS_PENCERE)
        }
        for ((si, l) in satirSatir.withIndex()) {
            if (l == null) continue
            for (k in 0 until l.size - 1) {
                val g0 = l[k] ?: continue; val g1 = l[k + 1] ?: continue
                val gs = g0.cikis?.yon ?: continue; val gg = g1.giris?.yon ?: continue
                if (gs.isNaN() || gg.isNaN()) continue
                val te = cikis[g0.karakter]; val tg = giris[g1.karakter]
                if (te == null && tg == null) continue
                // Bağın iki ucu: soldaki harfin çıkışı, sağdakinin girişi (öğrenilmemişse yatay, eski çizimdeki gibi).
                for ((gercek, tahmin) in listOf(gs to (te ?: 0f), gg to (tg ?: 0f))) {
                    n++
                    eski += Math.toDegrees(kotlin.math.abs(gercek).toDouble())
                    yeni += Math.toDegrees(kotlin.math.abs(gercek - tahmin).toDouble())
                }
                val ds = tekYan(g0, g0.cikis); val dg = tekYan(g1, g1.giris)
                if (ds.isNaN() || dg.isNaN()) continue
                val donus = dg - ds
                dn++
                dSifir += Math.toDegrees(kotlin.math.abs(donus).toDouble())
                dYeni += Math.toDegrees(kotlin.math.abs(donus - ((tg ?: 0f) - (te ?: 0f))).toDouble())
                // K-32: yazarken olduğu gibi, karşı ucun yüksekliğine en yakın yazılışların yönü.
                val h0 = (g0.tabanY - g0.cikis!!.y) / g0.xYukseklik; val h1 = (g1.tabanY - g1.giris!!.y) / g1.xYukseklik
                val tg2 = Yazici.kosulluYon(kullanilan[g1.karakter], true, h0) ?: tg ?: 0f
                val te2 = Yazici.kosulluYon(kullanilan[g0.karakter], false, h1) ?: te ?: 0f
                dYuk += Math.toDegrees(kotlin.math.abs(donus - (tg2 - te2)).toDouble())
                val tg3 = Yazici.kosulluYon(sayfaGlif[g1.karakter]?.filter { it !== g1 && it !== g0 }, true, h0) ?: tg2
                val te3 = Yazici.kosulluYon(sayfaGlif[g0.karakter]?.filter { it !== g1 && it !== g0 }, false, h1) ?: te2
                dTaban += Math.toDegrees(kotlin.math.abs(donus - (tg3 - te3)).toDouble())
                ciftler.getOrPut("${g0.karakter}${g1.karakter}") { ArrayList() }.add(Triple(donus, tg2 - te2, tg3 - te3))
            }
        }
        if (n == 0) continue
        topN += n; topEski += eski; topYeni += yeni
        satirlar.append(String.format("| %s | %d | %.1f° | %.1f° | %%%.0f |\n", y, n / 2, eski / n, yeni / n, 100 * (1 - yeni / eski)))
        println("$y: bağ ${n / 2}, yatay %.1f°, öğrenilmiş %.1f°".format(eski / n, yeni / n))
        topDn += dn; topDs += dSifir; topDy += dYeni; topDk += dYuk
        donusSatirlari.append(String.format("| %s | %d | %.1f° | %.1f° | %.1f° | %%%.0f |\n", y, dn, dSifir / dn, dYeni / dn, dYuk / dn, 100 * (1 - dYuk / dSifir)))
        println("  taban (aynı sayfadan): %.1f°".format(dTaban / dn)); topDt += dTaban
        run {
            var cn = 0; var cHata = 0.0; var cBiz = 0.0
            for ((_, l) in ciftler) if (l.size >= 2) for (i in l.indices) {
                val digerleri = l.filterIndexed { j, _ -> j != i }.map { it.first }.sorted()
                cn++; cHata += Math.toDegrees(kotlin.math.abs(l[i].first - digerleri[digerleri.size / 2]).toDouble())
                cBiz += Math.toDegrees(kotlin.math.abs(l[i].first - l[i].second).toDouble())
            }
            println("  aynı çift (sayfada ≥2 kez, $cn bağ): çift ortancası %.1f°, bizim %.1f°".format(cHata / cn, cBiz / cn))
        }
        println("  dönüş ($dn bağ): düz %.1f°, harf ortancası %.1f°, karşı uca göre %.1f°".format(dSifir / dn, dYeni / dn, dYuk / dn))
    }
    satirlar.append(String.format("| **Toplam** | %d | %.1f° | %.1f° | %%%.0f |\n", topN / 2, topEski / topN, topYeni / topN, 100 * (1 - topYeni / topEski)))
    println("TOPLAM: yatay %.1f°, öğrenilmiş %.1f°, iyileşme %%%.0f".format(topEski / topN, topYeni / topN, 100 * (1 - topYeni / topEski)))
    donusSatirlari.append(String.format("| **Toplam** | %d | %.1f° | %.1f° | %.1f° | %%%.0f |\n", topDn, topDs / topDn, topDy / topDn, topDk / topDn, 100 * (1 - topDk / topDs)))
    println("TABAN (aynı sayfadan): %.1f°".format(topDt / topDn))
    println("DÖNÜŞ: düz %.1f°, harf ortancası %.1f°, karşı uca göre %.1f°, iyileşme %%%.0f".format(topDs / topDn, topDy / topDn, topDk / topDn, 100 * (1 - topDk / topDs)))
    java.io.File(dizin, "bag.md").writeText(satirlar.toString() + "\nDönüş (eğrilik):\n\n" + donusSatirlari)
}
