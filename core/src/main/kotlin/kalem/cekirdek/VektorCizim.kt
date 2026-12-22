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
        b.append("<g fill=\"none\" stroke-linecap=\"round\" stroke-linejoin=\"round\">\n")
        for (v in s.vuruslar) for (p in parcalar(v)) {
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
        for (v in s.vuruslar) for (p in parcalar(v)) {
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
        for (v in s.vuruslar) for (p in parcalar(v)) {
            val noktalar = List(p.x.size) { VurusNoktasi(p.x[it], p.y[it], p.kalinlik) }
            for ((i, k) in rasterleBolge(noktalar, en, boy)) if (k * p.koyuluk > a[i]) a[i] = k * p.koyuluk
        }
        return a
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
}
