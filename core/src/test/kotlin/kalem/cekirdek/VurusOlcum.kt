package kalem.cekirdek

import java.awt.image.BufferedImage
import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * V5 ölçümü. Çalıştırma: ./gradlew :core:vurus
 *
 * 1. Vuruş sırası: her harf, sırası bilinen vuruşlarla "elle" çizilir (şablon noktaları rastgele eğim, ölçek,
 *    titreme ve kalınlıkla, yumuşak eğri olarak). Görüntüden vuruşlar çıkarılır ve sıraları gerçeğiyle
 *    karşılaştırılır. Her gerçek vuruşun noktaları çıkarılan çizimde en yakın noktaya eşlenir; çizim zamanı
 *    gerçek vuruş boyunca artıyorsa yön, vuruşların ortanca zamanları gerçek sırayla artıyorsa sıra doğrudur.
 * 2. Vektör ile piksel farkı: yazı tiplerinden kesilen harfler vuruşlardan yeniden çizilir ve özgün harfle
 *    karşılaştırılır.
 */
fun main(args: Array<String>) {
    val dizin = File(args.firstOrNull() ?: "build/vurus"); dizin.mkdirs()
    val rapor = StringBuilder()
    val harfler = Vuruslar.SABLONLAR.keys.sorted()
    val tekrar = (System.getProperty("kalem.tekrar") ?: "5").toInt()
    val ayrinti = System.getProperty("kalem.ayrinti") != null
    var dogru = 0; var toplam = 0; var dogruKural = 0
    val hatalar = LinkedHashMap<Char, Int>()
    val ornekler = ArrayList<Pair<Glif, List<Vurus>>>()
    for ((hi, c) in harfler.withIndex()) {
        for (t in 0 until tekrar) {
            val rnd = Random(1000L * hi + t)
            val (g, gercek) = SentetikHarf.ciz(c, rnd)
            val cik = Vuruslar.cikar(g)
            val ok = SentetikHarf.siraDogru(gercek, cik)
            // Şablonsuz kural (harf bilinmiyormuş gibi): alt sınır.
            val kural = Vuruslar.cikar(Glif('#', g.en, g.boy, g.alfa, g.tabanY, g.xYukseklik, 0))
            if (SentetikHarf.siraDogru(gercek, kural)) dogruKural++
            toplam++
            if (ok) dogru++ else hatalar.merge(c, 1, Int::plus)
            if (t == 0 && (!ayrinti || !ok)) ornekler.add(g to cik)
            if (ayrinti && !ok && t == 0) println("$c: gerçek ${gercek.size} vuruş, çıkan ${cik.size}: ${SentetikHarf.neden(gercek, cik)}")
        }
    }
    rapor.appendLine("## Vuruş sırası (sentetik, ${harfler.size} karakter × $tekrar)\n")
    rapor.appendLine("| Yöntem | Doğru |")
    rapor.appendLine("|---|---|")
    rapor.appendLine("| Harf şablonuyla | $dogru/$toplam (%.1f%%) |".format(100.0 * dogru / toplam))
    rapor.appendLine("| Şablonsuz kural (alt sınır) | $dogruKural/$toplam (%.1f%%) |".format(100.0 * dogruKural / toplam))
    rapor.appendLine("\nHatalı harfler: " + hatalar.entries.joinToString { "${it.key}×${it.value}" })
    println("sira: sablon $dogru/$toplam kural $dogruKural/$toplam hatalar $hatalar")
    resim(ornekler, File(dizin, "vurus-ornek.png"))

    // --- Vektör ile piksel farkı: yazı tiplerinin örnek sayfasından kesilen harfler ---
    rapor.appendLine("\n## Vektör çizim ile özgün harf farkı\n")
    rapor.appendLine("Fark: iki görüntü 1 piksel bulanıklaştırılıp mürekkep yoğunluğu farkının toplamı / özgün mürekkep toplamı.\n")
    rapor.appendLine("| Yazar | Harf | Ortalama fark | Bulanıklaştırmadan |")
    rapor.appendLine("|---|---|---|---|")
    var tf = 0.0; var tf0 = 0.0; var tn = 0
    for ((wi, y) in Sahte.YAZARLAR.withIndex()) {
        val b = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 100L + wi, Sahte.Bozulma.HAFIF), OrnekMetin.METIN).first
        var f = 0.0; var f0 = 0.0; var n = 0
        for (l in b.glifler.values) for (g in l) {
            val v = Vuruslar.cikar(g)
            val r = VektorCizim.rasterle(v, g.en, g.boy)
            val a = FloatArray(g.en * g.boy) { (g.alfa[it].toInt() and 255) / 255f }
            f += VektorCizim.fark(a, r, g.en, g.boy, true); f0 += VektorCizim.fark(a, r, g.en, g.boy, false); n++
        }
        rapor.appendLine("| $y | $n | %.1f%% | %.1f%% |".format(100 * f / n, 100 * f0 / n))
        println("$y fark %.3f / %.3f".format(f / n, f0 / n))
        tf += f; tf0 += f0; tn += n
    }
    rapor.appendLine("| **Toplam** | $tn | %.1f%% | %.1f%% |".format(100 * tf / tn, 100 * tf0 / tn))

    // --- Sayfa düzeyi: aynı metnin piksel çıktısı ile dışa aktarılan vektör çiziminin farkı ---
    rapor.appendLine("\n## Sayfa: piksel çıktı ile vektör çıktı farkı\n")
    rapor.appendLine("| Yazar | Vuruş | SVG boyutu | Fark (bulanık) | Fark (ham) |")
    rapor.appendLine("|---|---|---|---|---|")
    var sf = 0.0; var sf0 = 0.0
    for ((wi, y) in Sahte.YAZARLAR.withIndex()) {
        val b = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 100L + wi, Sahte.Bozulma.HAFIF), OrnekMetin.METIN).first
        val r = Yazici.yaz(b, OrnekMetin.DENEME_METNI, YaziAyari(damga = false, tohum = 5, vektor = true))
        val en = r.goruntu.en; val boy = r.goruntu.boy
        val mr = (YaziAyari.MAVI shr 16) and 255
        // Kâğıdın ±2 tonluk dokusu mürekkep sayılmasın: kâğıt rengi 248, eşik 246.
        val pik = FloatArray(en * boy) { ((246 - ((r.goruntu.piksel[it] shr 16) and 255)).toFloat() / (246 - mr)).coerceIn(0f, 1f) }
        val vek = VektorCizim.rasterleSayfa(r)
        val f = VektorCizim.fark(pik, vek, en, boy, true); val f0 = VektorCizim.fark(pik, vek, en, boy, false)
        sf += f; sf0 += f0
        val svg = VektorCizim.svg(r, true)
        if (wi == 0) {
            File(dizin, "$y.svg").writeText(svg); File(dizin, "$y.pdf").writeBytes(VektorCizim.pdf(r, true))
            ImageIO.write(Sahte.bufferedImage(r.goruntu), "png", File(dizin, "$y-piksel.png"))
            val img = BufferedImage(en, boy, BufferedImage.TYPE_INT_RGB)
            for (i in 0 until en * boy) { val c = 255 - (vek[i] * 255).toInt(); img.setRGB(i % en, i / en, (c shl 16) or (c shl 8) or c) }
            ImageIO.write(img, "png", File(dizin, "$y-vektor.png"))
            for (i in 0 until en * boy) { val c = 255 - (pik[i] * 255).toInt(); img.setRGB(i % en, i / en, (c shl 16) or (c shl 8) or c) }
            ImageIO.write(img, "png", File(dizin, "$y-pikmurekkep.png"))
        }
        rapor.appendLine("| $y | ${r.vuruslar.size} | ${svg.length / 1024} KB | %.1f%% | %.1f%% |".format(100 * f, 100 * f0))
        println("$y sayfa fark %.3f / %.3f, %d vuruş".format(f, f0, r.vuruslar.size))
    }
    rapor.appendLine("| **Ortalama** | | | %.1f%% | %.1f%% |".format(100 * sf / Sahte.YAZARLAR.size, 100 * sf0 / Sahte.YAZARLAR.size))
    File(dizin, "vurus.md").writeText(rapor.toString())
    println(rapor)
}

/** Özgün harf ile vuruşlardan yeniden çizimin yan yana resmi; vuruşlar sırayla renklendirilir. */
private fun resim(l: List<Pair<Glif, List<Vurus>>>, dosya: File) {
    val hucre = 110
    val sutun = 12
    val satir = (l.size + sutun - 1) / sutun
    val img = BufferedImage(sutun * hucre, satir * hucre, BufferedImage.TYPE_INT_RGB)
    for (i in 0 until img.width * img.height) img.setRGB(i % img.width, i / img.width, 0xFFFFFF)
    val renk = intArrayOf(0xD62728, 0x1F77B4, 0x2CA02C, 0xFF7F0E, 0x9467BD, 0x8C564B, 0xE377C2)
    for ((k, p) in l.withIndex()) {
        val (g, v) = p
        val ox = (k % sutun) * hucre; val oy = (k / sutun) * hucre
        for (y in 0 until min(g.boy, hucre)) for (x in 0 until min(g.en, hucre)) {
            val a = g.alfa[y * g.en + x].toInt() and 255
            if (a > 0) { val c = 255 - a / 3; img.setRGB(ox + x, oy + y, (c shl 16) or (c shl 8) or c) }
        }
        for ((vi, vr) in v.withIndex()) for ((ni, n) in vr.noktalar.withIndex()) {
            val x = ox + n.x.toInt(); val y = oy + n.y.toInt()
            if (x in ox until ox + hucre && y in oy until oy + hucre) {
                // Vuruşun başı koyu, sonu açık: yön görünsün.
                val c = renk[vi % renk.size]
                val t = ni.toFloat() / max(1, vr.noktalar.size - 1)
                fun k(s: Int) = (((c shr s) and 255) * (1 - 0.6f * t) + 255 * 0.6f * t).toInt()
                img.setRGB(x, y, (k(16) shl 16) or (k(8) shl 8) or k(0))
            }
        }
    }
    ImageIO.write(img, "png", dosya)
}

/** Sırası bilinen vuruşlarla sentetik harf. */
object SentetikHarf {
    const val XH = 30.0

    fun ciz(c: Char, rnd: Random): Pair<Glif, List<List<DoubleArray>>> {
        val sab = Vuruslar.sablon(c)!!
        val maxX = 1.0
        val genislik = when (c) { 'i', 'ı', 'l', 'I', 'İ', '1', 'j', 'J', 't', 'f' -> 0.35; 'm', 'w', 'M', 'W' -> 1.2; else -> 0.75 } * XH
        val olcekX = 0.85 + 0.3 * rnd.nextDouble()
        val olcekY = 0.9 + 0.2 * rnd.nextDouble()
        val egim = (rnd.nextDouble() - 0.5) * 0.3
        val kalinlik = 2.2 + 2.5 * rnd.nextDouble()
        val pay = 14.0
        val en = (genislik * olcekX * maxX + 2 * pay + 0.4 * XH).toInt()
        val boy = (3.2 * XH).toInt()
        val taban = 2.2 * XH
        val gercek = sab.map { v ->
            val nok = v.map { p ->
                val jx = rnd.nextGaussian() * 0.025 * XH; val jy = rnd.nextGaussian() * 0.025 * XH
                val yy = p[1] * XH * olcekY
                doubleArrayOf(pay + p[0] * genislik * olcekX + egim * yy + jx, taban - yy + jy)
            }
            catmull(nok)
        }
        val a = FloatArray(en * boy)
        for (v in gercek) {
            if (v.size == 1) { kapsul(a, en, boy, v[0], v[0], kalinlik * 0.9); continue }
            for (k in 1 until v.size) kapsul(a, en, boy, v[k - 1], v[k], kalinlik)
        }
        val alfa = ByteArray(en * boy) { (a[it] * 230f).toInt().coerceIn(0, 255).toByte() }
        return Glif(c, en, boy, alfa, taban.toFloat(), XH.toFloat(), 0) to gercek
    }

    private fun catmull(p: List<DoubleArray>): List<DoubleArray> {
        if (p.size < 2) return p
        // Aynı noktadan iki noktalık "nokta" vuruşu.
        if (p.size == 2 && hypot(p[0][0] - p[1][0], p[0][1] - p[1][1]) < 3.0) return listOf(doubleArrayOf((p[0][0] + p[1][0]) / 2, (p[0][1] + p[1][1]) / 2))
        val out = ArrayList<DoubleArray>()
        for (i in 0 until p.size - 1) {
            val p0 = p[max(0, i - 1)]; val p1 = p[i]; val p2 = p[i + 1]; val p3 = p[min(p.size - 1, i + 2)]
            val adim = max(2, (hypot(p2[0] - p1[0], p2[1] - p1[1]) / 1.5).toInt())
            for (s in 0 until adim) {
                val t = s.toDouble() / adim
                val t2 = t * t; val t3 = t2 * t
                fun f(k: Int) = 0.5 * (2 * p1[k] + (-p0[k] + p2[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t2 + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t3)
                out.add(doubleArrayOf(f(0), f(1)))
            }
        }
        out.add(p.last())
        return out
    }

    private fun kapsul(a: FloatArray, en: Int, boy: Int, p: DoubleArray, q: DoubleArray, w: Double) {
        val r = w / 2
        val x0 = max(0, floor(min(p[0], q[0]) - r - 1).toInt()); val x1 = min(en - 1, (max(p[0], q[0]) + r + 1).toInt())
        val y0 = max(0, floor(min(p[1], q[1]) - r - 1).toInt()); val y1 = min(boy - 1, (max(p[1], q[1]) + r + 1).toInt())
        val vx = q[0] - p[0]; val vy = q[1] - p[1]; val l2 = vx * vx + vy * vy
        for (y in y0..y1) for (x in x0..x1) {
            val cx = x + 0.5; val cy = y + 0.5
            val t = if (l2 <= 0) 0.0 else (((cx - p[0]) * vx + (cy - p[1]) * vy) / l2).coerceIn(0.0, 1.0)
            val d = hypot(cx - (p[0] + t * vx), cy - (p[1] + t * vy))
            val k = (r + 0.5 - d).coerceIn(0.0, 1.0).toFloat()
            val i = y * en + x
            if (k > a[i]) a[i] = k
        }
    }

    /** Çıkarılan vuruşların sırası ve yönü gerçeğiyle uyuşuyor mu? */
    fun siraDogru(gercek: List<List<DoubleArray>>, cik: List<Vurus>): Boolean = neden(gercek, cik) == null

    fun neden(gercek: List<List<DoubleArray>>, cik: List<Vurus>): String? {
        // Çizim zamanı: tüm çıkarılan noktalar sırayla. Her gerçek vuruş, onu en çok örten çıkarılan vuruşla
        // karşılaştırılır (iki vuruşun üst üste bindiği yerde yanlış vuruşa eşlenmesin).
        if (cik.isEmpty()) return "boş"
        val bas = IntArray(cik.size)
        var n = 0
        for ((j, v) in cik.withIndex()) { bas[j] = n; n += v.noktalar.size }
        var oncekiOrtanca = -1.0
        var eslenmeyen = 0; var hepsi = 0
        for ((si, v) in gercek.withIndex()) {
            val kapali = v.size > 8 && hypot(v.first()[0] - v.last()[0], v.first()[1] - v.last()[1]) < 6.0
            // Her çıkarılan vuruş için: gerçek noktaların ona en yakın noktası ve uzaklığı.
            val esle = Array(cik.size) { j ->
                val q = cik[j].noktalar
                IntArray(v.size) { k ->
                    var en = Double.MAX_VALUE; var ei = -1
                    for ((i, nk) in q.withIndex()) { val d = hypot(nk.x + 0.5 - v[k][0], nk.y + 0.5 - v[k][1]); if (d < en) { en = d; ei = i } }
                    if (en <= 4.0) ei else -1
                }
            }
            for (k in v.indices) { hepsi++; if (esle.all { it[k] < 0 }) eslenmeyen++ }
            val j = esle.indices.maxBy { jj -> esle[jj].count { it >= 0 } }
            val zaman = ArrayList<Double>(); val yer = ArrayList<Double>()
            for (k in v.indices) {
                if (esle[j][k] < 0) continue
                if (kapali && (k < v.size * 0.06 || k > v.size * 0.85)) continue
                zaman.add((bas[j] + esle[j][k]).toDouble() / n); yer.add(k.toDouble())
            }
            if (zaman.isEmpty()) return "vuruş $si eşlenmedi"
            val ortanca = zaman.sorted()[zaman.size / 2]
            if (ortanca < oncekiOrtanca) return "vuruş $si sıra (${"%.2f".format(ortanca)} < ${"%.2f".format(oncekiOrtanca)})"
            oncekiOrtanca = ortanca
            if (zaman.size >= 4 && spearman(yer, zaman) < 0.5) return "vuruş $si yön (${"%.2f".format(spearman(yer, zaman))})"
        }
        if (eslenmeyen > 0.15 * hepsi) return "kapsama ${hepsi - eslenmeyen}/$hepsi"
        return null
    }

    private fun spearman(a: List<Double>, b: List<Double>): Double {
        fun sira(x: List<Double>): DoubleArray {
            val idx = x.indices.sortedBy { x[it] }
            val r = DoubleArray(x.size)
            for ((k, i) in idx.withIndex()) r[i] = k.toDouble()
            return r
        }
        val ra = sira(a); val rb = sira(b)
        val ma = ra.average(); val mb = rb.average()
        var s = 0.0; var sa = 0.0; var sb = 0.0
        for (i in ra.indices) { s += (ra[i] - ma) * (rb[i] - mb); sa += (ra[i] - ma) * (ra[i] - ma); sb += (rb[i] - mb) * (rb[i] - mb) }
        return if (sa <= 0 || sb <= 0) 1.0 else s / sqrt(sa * sb)
    }
}
