package kalem.cekirdek

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** V5: vuruşlardan vektör çizim (SVG, PDF) ve denetim için yeniden pikselleştirme (docs/KARARLAR.md K-25). */
object VektorCizim {
    /** Vuruşları kalınlıklarıyla (yuvarlak uçlu) [en]×[boy] alfa görüntüsüne çizer (0..1). */
    fun rasterle(vuruslar: List<Vurus>, en: Int, boy: Int): FloatArray {
        val a = FloatArray(en * boy)
        for (v in vuruslar) {
            val n = v.noktalar
            val tek = FloatArray(en * boy)
            if (n.size == 1) kapsul(tek, en, boy, n[0], n[0])
            for (k in 1 until n.size) kapsul(tek, en, boy, n[k - 1], n[k])
            for (i in a.indices) if (tek[i] > 0f) a[i] = max(a[i], tek[i] * v.koyuluk)
        }
        return a
    }

    private fun kapsul(a: FloatArray, en: Int, boy: Int, p: VurusNoktasi, q: VurusNoktasi) {
        val r = max(p.kalinlik, q.kalinlik) / 2f
        // Nokta koordinatı piksel indeksidir: merkez +0,5.
        val px = p.x + 0.5f; val py = p.y + 0.5f; val qx = q.x + 0.5f; val qy = q.y + 0.5f
        val x0 = max(0, floor(min(px, qx) - r - 1).toInt()); val x1 = min(en - 1, ceil(max(px, qx) + r + 1).toInt())
        val y0 = max(0, floor(min(py, qy) - r - 1).toInt()); val y1 = min(boy - 1, ceil(max(py, qy) + r + 1).toInt())
        val vx = qx - px; val vy = qy - py; val l2 = vx * vx + vy * vy
        for (y in y0..y1) for (x in x0..x1) {
            val cx = x + 0.5f; val cy = y + 0.5f
            val t = if (l2 <= 0f) 0f else (((cx - px) * vx + (cy - py) * vy) / l2).coerceIn(0f, 1f)
            val rr = (p.kalinlik + (q.kalinlik - p.kalinlik) * t) / 2f
            val dx = cx - (px + t * vx); val dy = cy - (py + t * vy)
            val k = (rr + 0.5f - sqrt(dx * dx + dy * dy)).coerceIn(0f, 1f)
            val i = y * en + x
            if (k > a[i]) a[i] = k
        }
    }

    /**
     * İki alfa görüntüsünün farkı: |a - b| toplamı / a toplamı. [bulanik] ise ikisi de önce 3×3 bulanıklaştırılır
     * (göze görünen fark; bir pikselin altındaki kenar kaymaları sayılmaz).
     */
    fun fark(a: FloatArray, b: FloatArray, en: Int, boy: Int, bulanik: Boolean): Double {
        val x = if (bulanik) bulaniklastir(a, en, boy) else a
        val y = if (bulanik) bulaniklastir(b, en, boy) else b
        var f = 0.0; var t = 0.0
        for (i in x.indices) { f += kotlin.math.abs(x[i] - y[i]); t += x[i] }
        return if (t <= 0.0) 0.0 else f / t
    }

    private fun bulaniklastir(a: FloatArray, en: Int, boy: Int): FloatArray {
        val c = FloatArray(a.size)
        for (y in 0 until boy) for (x in 0 until en) {
            var t = 0f; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx; val yy = y + dy
                if (xx in 0 until en && yy in 0 until boy) { val w = (2 - kotlin.math.abs(dx)) * (2 - kotlin.math.abs(dy)); t += a[yy * en + xx] * w; n += w }
            }
            c[y * en + x] = t / n
        }
        return c
    }

    /** Dolgu katmanı sayısı (eş-değer düzeyleri; K-27). */
    var KATMAN = (System.getProperty("kalem.katman") ?: "4").toInt()
    /** Kontur sadeleştirme payı (piksel). */
    var SADE = (System.getProperty("kalem.sade") ?: "0.1").toFloat()

    /**
     * Harfin katmanları, açıktan koyuya: (eşik, ton, konturlar). Tonlar mürekkep değerlerinin [KATMAN] düzeyli en iyi
     * nicemlemesidir; eşikler komşu tonların ortası (ilki en açık tonun yarısı). Her katman bir öncekinin üstüne boyanır.
     */
    fun katmanlar(g: Glif): List<Triple<Float, Float, List<FloatArray>>> {
        // Tonlar: harfin mürekkep değerlerinin (alfa > 8) en iyi n düzeyli nicemlemesi (Lloyd-Max, 256'lık histogram).
        val h = LongArray(256)
        for (v in g.alfa) { val a = v.toInt() and 255; if (a > 8) h[a]++ }
        val n = KATMAN
        var top = 0L; for (x in h) top += x
        if (top == 0L) return emptyList()
        val ton = DoubleArray(n)
        run { // başlangıç: eşit nicelikler
            var b = 0L; var j = 0
            for (v in 0 until 256) { b += h[v]; while (j < n && b * (2 * n) >= top * (2 * j + 1)) { ton[j] = v.toDouble(); j++ } }
        }
        val esik = DoubleArray(n)
        repeat(30) {
            esik[0] = ton[0] / 2.0
            for (j in 1 until n) esik[j] = (ton[j - 1] + ton[j]) / 2.0
            for (j in 0 until n) {
                val alt = esik[j]; val ust = if (j + 1 < n) (ton[j] + ton[j + 1]) / 2.0 else 256.0
                var t = 0L; var sy = 0L
                for (v in 0 until 256) if (v >= alt && v < ust) { t += h[v]; sy += h[v] * v }
                if (t > 0) ton[j] = sy.toDouble() / t
            }
        }
        esik[0] = ton[0] / 2.0
        for (j in 1 until n) esik[j] = (ton[j - 1] + ton[j]) / 2.0
        return (0 until n).map { j ->
            val e = (esik[j] / 255.0).toFloat()
            Triple(e, (ton[j] / 255.0).toFloat(), konturlar(g, e))
        }
    }

    /** Dışa aktarılan tek parça: sabit kalınlıkta, yuvarlak uçlu kırık çizgi (sayfa pikseli, merkez tam sayıda). */
    class Parca(val x: FloatArray, val y: FloatArray, val kalinlik: Float, val renk: Int, val koyuluk: Float)

    /**
     * Vuruşu dışa aktarılacak parçalara böler: nokta sayısı Douglas–Peucker ile (0,35 piksel) azaltılır, kalınlık
     * %15'ten çok değişince yeni parça başlar. Parçalar uç uca bağlıdır (yuvarlak uçlar birleşimi örter).
     */
    fun parcalar(v: SayfaVurusu): List<Parca> {
        val n = v.x.size
        if (n == 0) return emptyList()
        if (n == 1) return listOf(Parca(floatArrayOf(v.x[0]), floatArrayOf(v.y[0]), v.kalinlik[0], v.renk, v.koyuluk))
        val sonuc = ArrayList<Parca>()
        var bas = 0
        while (bas < n - 1) {
            var son = bas + 1
            var top = v.kalinlik[bas] + v.kalinlik[son]; var say = 2
            while (son + 1 < n) {
                val ort = top / say
                if (kotlin.math.abs(v.kalinlik[son + 1] - ort) > 0.15f * ort) break
                son++; top += v.kalinlik[son]; say++
            }
            val secili = sadelestir(v.x, v.y, bas, son, 0.35f)
            sonuc.add(Parca(FloatArray(secili.size) { v.x[secili[it]] }, FloatArray(secili.size) { v.y[secili[it]] }, top / say, v.renk, v.koyuluk))
            bas = son
        }
        return sonuc
    }

    private fun sadelestir(x: FloatArray, y: FloatArray, a: Int, b: Int, tol: Float): IntArray {
        val tut = BooleanArray(b - a + 1); tut[0] = true; tut[b - a] = true
        val yigin = ArrayDeque<IntArray>(); yigin.add(intArrayOf(a, b))
        while (yigin.isNotEmpty()) {
            val (i, j) = yigin.removeLast().let { it[0] to it[1] }
            if (j - i < 2) continue
            val vx = x[j] - x[i]; val vy = y[j] - y[i]; val l = sqrt(vx * vx + vy * vy)
            var enUzak = -1f; var ek = -1
            for (k in i + 1 until j) {
                val d = if (l < 1e-6f) sqrt((x[k] - x[i]) * (x[k] - x[i]) + (y[k] - y[i]) * (y[k] - y[i]))
                else kotlin.math.abs((x[k] - x[i]) * vy - (y[k] - y[i]) * vx) / l
                if (d > enUzak) { enUzak = d; ek = k }
            }
            if (enUzak > tol) { tut[ek - a] = true; yigin.add(intArrayOf(i, ek)); yigin.add(intArrayOf(ek, j)) }
        }
        return (a..b).filter { tut[it - a] }.toIntArray()
    }

    /** Mürekkep rengi kâğıt beyazıyla koyuluk oranında karıştırılır (saydamlık gerekmesin). */
    private fun renk(p: Parca): IntArray {
        val r = (p.renk shr 16) and 255; val g = (p.renk shr 8) and 255; val b = p.renk and 255
        fun k(c: Int) = (255 + (c - 255) * p.koyuluk).toInt().coerceIn(0, 255)
        return intArrayOf(k(r), k(g), k(b))
    }

    /** Dolgu noktaları için 0,1 piksel duyarlık (dosya küçük kalsın). */
    private fun sayi1(v: Float): String {
        val r = Math.round(v * 10.0)
        return if (r % 10 == 0L) (r / 10).toString() else (r / 10.0).toString()
    }

    private fun sayi(v: Float): String {
        val r = Math.round(v * 100.0) / 100.0
        return if (r == Math.floor(r)) r.toLong().toString() else r.toString()
    }

    /** SVG: her parça yuvarlak uçlu bir yol. Damga açıksa belgeye "yapay üretim" kaydı yazılır. */
    fun svg(s: YaziSonucu, damga: Boolean): String {
        val en = s.goruntu.en; val boy = s.goruntu.boy
        val b = StringBuilder()
        b.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        b.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"$en\" height=\"$boy\" viewBox=\"0 0 $en $boy\">\n")
        if (damga) b.append("<metadata>Kalem ile yapay olarak üretilmiş el yazısı taklidi; gerçek bir el yazısı değildir.</metadata>\n")
        b.append("<rect width=\"$en\" height=\"$boy\" fill=\"#ffffff\"/>\n")
        // Harfler dolu biçimleriyle (piksel çıktıyla aynı görünüm), bağ çizgileri vuruş olarak.
        for (dl in s.dolgular) {
            if (dl.konturlar.isEmpty()) continue
            val c = renk(Parca(FloatArray(0), FloatArray(0), 0f, dl.renk, dl.koyuluk))
            b.append("<path fill=\"#%02x%02x%02x\" fill-rule=\"evenodd\" d=\"".format(c[0], c[1], c[2]))
            for ((ki, k) in dl.konturlar.withIndex()) {
                if (ki > 0) b.append(' ')
                for (j in 0 until k.size / 2) {
                    b.append(if (j == 0) "M" else "L").append(sayi1(k[2 * j] + 0.5f)).append(' ').append(sayi1(k[2 * j + 1] + 0.5f))
                }
                b.append('Z')
            }
            b.append("\"/>\n")
        }
        b.append("<g fill=\"none\" stroke-linecap=\"round\" stroke-linejoin=\"round\">\n")
        for (v in s.vuruslar.filter { s.dolgular.isEmpty() || it.bag }) for (p in parcalar(v)) {
            val c = renk(p)
            b.append("<path stroke=\"#%02x%02x%02x\" stroke-width=\"%s\" d=\"".format(c[0], c[1], c[2], sayi(p.kalinlik)))
            for (k in p.x.indices) {
                b.append(if (k == 0) "M" else "L").append(sayi(p.x[k] + 0.5f)).append(' ').append(sayi(p.y[k] + 0.5f))
                if (k + 1 < p.x.size) b.append(' ')
            }
            // Tek noktalık parça (i noktası) sıfır uzunlukta çizgi olarak çizilir; yuvarlak uç onu daire yapar.
            if (p.x.size == 1) b.append(" l0 0")
            b.append("\"/>\n")
        }
        b.append("</g>\n</svg>\n")
        return b.toString()
    }

    /** Tek sayfalık vektör PDF (A4 genişliğinde, yükseklik içeriğe göre). */
    fun pdf(s: YaziSonucu, damga: Boolean): ByteArray {
        val en = s.goruntu.en; val boy = s.goruntu.boy
        val olcek = 595.28f / en
        val sh = boy * olcek
        val c = StringBuilder()
        c.append("1 1 1 rg 0 0 ${sayi(595.28f)} ${sayi(sh)} re f\n1 J 1 j\n")
        for (dl in s.dolgular) {
            if (dl.konturlar.isEmpty()) continue
            val r = renk(Parca(FloatArray(0), FloatArray(0), 0f, dl.renk, dl.koyuluk))
            c.append("%.3f %.3f %.3f rg\n".format(java.util.Locale.ROOT, r[0] / 255f, r[1] / 255f, r[2] / 255f))
            for (k in dl.konturlar) {
                for (j in 0 until k.size / 2) {
                    c.append(sayi((k[2 * j] + 0.5f) * olcek)).append(' ').append(sayi(sh - (k[2 * j + 1] + 0.5f) * olcek)).append(if (j == 0) " m " else " l ")
                }
                c.append("h ")
            }
            c.append("f*\n")
        }
        for (v in s.vuruslar.filter { s.dolgular.isEmpty() || it.bag }) for (p in parcalar(v)) {
            val r = renk(p)
            c.append("%.3f %.3f %.3f RG %s w\n".format(java.util.Locale.ROOT, r[0] / 255f, r[1] / 255f, r[2] / 255f, sayi(p.kalinlik * olcek)))
            for (k in p.x.indices) {
                c.append(sayi((p.x[k] + 0.5f) * olcek)).append(' ').append(sayi(sh - (p.y[k] + 0.5f) * olcek)).append(if (k == 0) " m " else " l ")
            }
            if (p.x.size == 1) c.append(sayi((p.x[0] + 0.5f) * olcek)).append(' ').append(sayi(sh - (p.y[0] + 0.5f) * olcek)).append(" l ")
            c.append("S\n")
        }
        val icerik = c.toString().toByteArray(Charsets.US_ASCII)
        val bilgi = if (damga) "(Kalem - yapay uretim, el yazisi taklidi)" else "(Kalem)"
        val nesneler = listOf(
            "<< /Type /Catalog /Pages 2 0 R >>",
            "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
            "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 ${sayi(595.28f)} ${sayi(sh)}] /Contents 4 0 R /Resources << >> >>",
            null,
            "<< /Producer $bilgi /Creator (Kalem) >>",
        )
        val o = java.io.ByteArrayOutputStream()
        fun yaz(t: String) = o.write(t.toByteArray(Charsets.US_ASCII))
        yaz("%PDF-1.4\n")
        val yerler = IntArray(nesneler.size)
        for ((i, n) in nesneler.withIndex()) {
            yerler[i] = o.size()
            yaz("${i + 1} 0 obj\n")
            if (n != null) yaz(n) else { yaz("<< /Length ${icerik.size} >>\nstream\n"); o.write(icerik); yaz("\nendstream") }
            yaz("\nendobj\n")
        }
        val xref = o.size()
        yaz("xref\n0 ${nesneler.size + 1}\n0000000000 65535 f \n")
        for (y in yerler) yaz("%010d 00000 n \n".format(y))
        yaz("trailer\n<< /Size ${nesneler.size + 1} /Root 1 0 R /Info 5 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return o.toByteArray()
    }

    /** Dışa aktarılan parçaları denetim için pikselleştirir: mürekkep yoğunluğu (0..1). */
    fun rasterleSayfa(s: YaziSonucu): FloatArray {
        val en = s.goruntu.en; val boy = s.goruntu.boy
        val a = FloatArray(en * boy)
        // Bir harfin katmanları üst üste boyanır (SVG/PDF'te olduğu gibi), harfler arası en koyu kalır.
        var i0 = 0
        while (i0 < s.dolgular.size) {
            var i1 = i0 + 1
            while (i1 < s.dolgular.size && s.dolgular[i1].harf == s.dolgular[i0].harf) i1++
            val h = HashMap<Int, Float>()
            for (j in i0 until i1) {
                val dl = s.dolgular[j]
                for ((i, k) in dolguKapsami(dl.konturlar, en, boy)) { val o = h[i] ?: 0f; h[i] = o * (1f - k) + dl.koyuluk * k }
            }
            for ((i, v) in h) if (v > a[i]) a[i] = v
            i0 = i1
        }
        for (v in s.vuruslar.filter { s.dolgular.isEmpty() || it.bag }) for (p in parcalar(v)) {
            val noktalar = List(p.x.size) { VurusNoktasi(p.x[it], p.y[it], p.kalinlik) }
            for ((i, k) in rasterleBolge(noktalar, en, boy)) if (k * p.koyuluk > a[i]) a[i] = k * p.koyuluk
        }
        return a
    }

    /** Çokgenlerin (çift-tek) piksel kapsamı: her pikselde 4 alt satır, satırda yatay kapsam tam hesaplanır. */
    private fun dolguKapsami(kl: List<FloatArray>, en: Int, boy: Int): Map<Int, Float> {
        val m = HashMap<Int, Float>()
        if (kl.isEmpty()) return m
        var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (k in kl) for (j in 0 until k.size / 2) { y0 = min(y0, k[2 * j + 1] + 0.5f); y1 = max(y1, k[2 * j + 1] + 0.5f) }
        val alt = 4
        val ya = max(0, floor(y0).toInt()); val yb = min(boy - 1, ceil(y1).toInt())
        val kesisim = ArrayList<Float>()
        for (py in ya..yb) for (s in 0 until alt) {
            val sy = py + (s + 0.5f) / alt
            kesisim.clear()
            for (k in kl) {
                val n = k.size / 2
                for (j in 0 until n) {
                    val ax = k[2 * j] + 0.5f; val ay = k[2 * j + 1] + 0.5f
                    val bx = k[2 * ((j + 1) % n)] + 0.5f; val by = k[2 * ((j + 1) % n) + 1] + 0.5f
                    if ((ay <= sy) != (by <= sy)) kesisim.add(ax + (sy - ay) / (by - ay) * (bx - ax))
                }
            }
            kesisim.sort()
            var i = 0
            while (i + 1 < kesisim.size) {
                val xa = kesisim[i].coerceIn(0f, en.toFloat()); val xb = kesisim[i + 1].coerceIn(0f, en.toFloat())
                var x = floor(xa).toInt()
                while (x < en && x < xb) {
                    val ort = min(xb, x + 1f) - max(xa, x.toFloat())
                    if (ort > 0f) { val idx = py * en + x; m[idx] = (m[idx] ?: 0f) + ort / alt }
                    x++
                }
                i += 2
            }
        }
        for (e in m.entries) if (e.value > 1f) e.setValue(1f)
        return m
    }

    private fun rasterleBolge(n: List<VurusNoktasi>, en: Int, boy: Int): Map<Int, Float> {
        val m = HashMap<Int, Float>()
        fun ekle(p: VurusNoktasi, q: VurusNoktasi) {
            val r = max(p.kalinlik, q.kalinlik) / 2f
            val px = p.x + 0.5f; val py = p.y + 0.5f; val qx = q.x + 0.5f; val qy = q.y + 0.5f
            val x0 = max(0, floor(min(px, qx) - r - 1).toInt()); val x1 = min(en - 1, ceil(max(px, qx) + r + 1).toInt())
            val y0 = max(0, floor(min(py, qy) - r - 1).toInt()); val y1 = min(boy - 1, ceil(max(py, qy) + r + 1).toInt())
            val vx = qx - px; val vy = qy - py; val l2 = vx * vx + vy * vy
            for (y in y0..y1) for (x in x0..x1) {
                val cx = x + 0.5f; val cy = y + 0.5f
                val t = if (l2 <= 0f) 0f else (((cx - px) * vx + (cy - py) * vy) / l2).coerceIn(0f, 1f)
                val dx = cx - (px + t * vx); val dy = cy - (py + t * vy)
                val k = (r + 0.5f - sqrt(dx * dx + dy * dy)).coerceIn(0f, 1f)
                if (k > 0f) { val i = y * en + x; if (k > (m[i] ?: 0f)) m[i] = k }
            }
        }
        if (n.size == 1) ekle(n[0], n[0])
        for (k in 1 until n.size) ekle(n[k - 1], n[k])
        return m
    }

    /**
     * Harfin dış çizgileri (kontur): mürekkep yoğunluğunun [esik] düzeyindeki eş-değer eğrileri, yürüyen kareler
     * yöntemiyle (piksel merkezleri arasında doğrusal ara değer). Her kontur kapalı bir çokgendir, noktaları glif
     * pikseli (x, y sırayla); delikler (o'nun içi) ayrı kontur olarak gelir, çift-tek kuralıyla doldurulur.
     */
    fun konturlar(g: Glif, esik: Float): List<FloatArray> {
        val en = g.en; val boy = g.boy
        // Kenarlarda boşluk: konturlar kapansın.
        fun a(x: Int, y: Int): Float = if (x < 0 || y < 0 || x >= en || y >= boy) 0f else g.alfaAl(x, y)
        // Kesişme noktaları kenar numarasıyla: yatay kenar (x,y)-(x+1,y): 2*(y*W+x); dikey (x,y)-(x,y+1): 2*(y*W+x)+1.
        val w = en + 2
        fun kenarNo(x: Int, y: Int, dikey: Boolean) = 2L * ((y + 1).toLong() * w + (x + 1)) + (if (dikey) 1 else 0)
        val nokta = HashMap<Long, FloatArray>()
        val komsu = HashMap<Long, LongArray>()
        fun bagla(p: Long, q: Long) {
            for ((u, v) in listOf(p to q, q to p)) {
                val l = komsu[u]
                if (l == null) komsu[u] = longArrayOf(v, -1L) else if (l[1] == -1L) l[1] = v
            }
        }
        fun kesisim(x0: Int, y0: Int, x1: Int, y1: Int, dikey: Boolean): Long {
            val k = kenarNo(x0, y0, dikey)
            if (k !in nokta) {
                val v0 = a(x0, y0); val v1 = a(x1, y1)
                val t = if (v1 == v0) 0.5f else ((esik - v0) / (v1 - v0)).coerceIn(0f, 1f)
                nokta[k] = floatArrayOf(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t)
            }
            return k
        }
        for (y in -1 until boy) for (x in -1 until en) {
            val v00 = a(x, y); val v10 = a(x + 1, y); val v11 = a(x + 1, y + 1); val v01 = a(x, y + 1)
            var kod = 0
            if (v00 >= esik) kod = kod or 1
            if (v10 >= esik) kod = kod or 2
            if (v11 >= esik) kod = kod or 4
            if (v01 >= esik) kod = kod or 8
            if (kod == 0 || kod == 15) continue
            val ust by lazy { kesisim(x, y, x + 1, y, false) }
            val alt by lazy { kesisim(x, y + 1, x + 1, y + 1, false) }
            val sol by lazy { kesisim(x, y, x, y + 1, true) }
            val sag by lazy { kesisim(x + 1, y, x + 1, y + 1, true) }
            when (kod) {
                1, 14 -> bagla(sol, ust)
                2, 13 -> bagla(ust, sag)
                3, 12 -> bagla(sol, sag)
                4, 11 -> bagla(sag, alt)
                6, 9 -> bagla(ust, alt)
                7, 8 -> bagla(sol, alt)
                5, 10 -> {
                    // Eyer: ortadaki ortalamaya göre.
                    val orta = (v00 + v10 + v11 + v01) / 4f >= esik
                    if ((kod == 5) == orta) { bagla(sol, alt); bagla(ust, sag) } else { bagla(sol, ust); bagla(sag, alt) }
                }
            }
        }
        // Kenar numarası sırasıyla gez: iki tarafta aynı sonuç.
        val gezildi = HashSet<Long>()
        val sonuc = ArrayList<FloatArray>()
        for (bas in komsu.keys.sorted()) {
            if (bas in gezildi) continue
            val yol = ArrayList<Long>()
            var onceki = -1L; var su = bas
            while (su !in gezildi) {
                gezildi.add(su); yol.add(su)
                val l = komsu[su]!!
                val sonraki = if (l[0] != onceki) l[0] else l[1]
                if (sonraki == -1L) break
                onceki = su; su = sonraki
            }
            if (yol.size < 3) continue
            val xs = FloatArray(yol.size) { nokta[yol[it]]!![0] }; val ys = FloatArray(yol.size) { nokta[yol[it]]!![1] }
            val secili = sadelestirKapali(xs, ys, SADE)
            if (secili.size < 3) continue
            sonuc.add(FloatArray(secili.size * 2) { if (it % 2 == 0) xs[secili[it / 2]] else ys[secili[it / 2]] })
        }
        return sonuc
    }

    private fun sadelestirKapali(x: FloatArray, y: FloatArray, tol: Float): IntArray {
        val n = x.size
        if (n < 8) return IntArray(n) { it }
        // Kapalı çokgen: en uzak iki noktadan ikiye bölünüp her yarı ayrı sadeleştirilir.
        var uzak = 0; var d = -1f
        for (k in 1 until n) { val dd = (x[k] - x[0]) * (x[k] - x[0]) + (y[k] - y[0]) * (y[k] - y[0]); if (dd > d) { d = dd; uzak = k } }
        val xx = FloatArray(n + 1) { x[it % n] }; val yy = FloatArray(n + 1) { y[it % n] }
        val a = sadelestir(xx, yy, 0, uzak, tol)
        val b = sadelestir(xx, yy, uzak, n, tol)
        return (a.toList() + b.drop(1).dropLast(1)).toIntArray()
    }
}
