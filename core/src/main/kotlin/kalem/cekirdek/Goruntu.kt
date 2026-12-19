package kalem.cekirdek

import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Gri görüntü. Değerler 0 (siyah) ile 1 (beyaz) arasında. */
class GriGoruntu(val en: Int, val boy: Int, val v: FloatArray = FloatArray(en * boy)) {
    init {
        require(en > 0 && boy > 0 && v.size == en * boy) { "Geçersiz görüntü boyutu" }
    }

    operator fun get(x: Int, y: Int): Float = v[y * en + x]
    operator fun set(x: Int, y: Int, d: Float) {
        v[y * en + x] = d
    }

    fun kopya() = GriGoruntu(en, boy, v.copyOf())

    /** Sınır dışını [dolgu] sayan çift doğrusal örnekleme. */
    fun ornekle(x: Float, y: Float, dolgu: Float): Float {
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        fun p(xx: Int, yy: Int) = if (xx < 0 || yy < 0 || xx >= en || yy >= boy) dolgu else v[yy * en + xx]
        val a = p(x0, y0) * (1 - fx) + p(x0 + 1, y0) * fx
        val b = p(x0, y0 + 1) * (1 - fx) + p(x0 + 1, y0 + 1) * fx
        return a * (1 - fy) + b * fy
    }

    companion object {
        /** Android Bitmap.getPixels ya da BufferedImage.getRGB biçimindeki ARGB dizisinden. */
        fun argbden(en: Int, boy: Int, piksel: IntArray): GriGoruntu {
            val g = GriGoruntu(en, boy)
            for (i in piksel.indices) {
                val p = piksel[i]
                val r = (p shr 16) and 255
                val gg = (p shr 8) and 255
                val b = p and 255
                g.v[i] = (0.299f * r + 0.587f * gg + 0.114f * b) / 255f
            }
            return g
        }
    }
}

/** ARGB renkli görüntü (Android Bitmap ile aynı piksel düzeni). */
class RenkliGoruntu(val en: Int, val boy: Int, val piksel: IntArray = IntArray(en * boy))

object Islem {

    /** Alan ortalamasıyla küçültme. Uzun kenar [enUzun]'u aşmıyorsa kopya döner. Ölçek de döner. */
    fun kucult(g: GriGoruntu, enUzun: Int): Pair<GriGoruntu, Float> {
        val uzun = max(g.en, g.boy)
        if (uzun <= enUzun) return g.kopya() to 1f
        val olcek = enUzun.toFloat() / uzun
        val yen = max(1, (g.en * olcek).roundToInt())
        val yboy = max(1, (g.boy * olcek).roundToInt())
        return yenidenOrnekle(g, yen, yboy) to olcek
    }

    /** Alan ortalamalı yeniden örnekleme (küçültmede bulanıklık yerine doğru ortalama verir). */
    fun yenidenOrnekle(g: GriGoruntu, yen: Int, yboy: Int): GriGoruntu {
        val c = GriGoruntu(yen, yboy)
        val sx = g.en.toFloat() / yen
        val sy = g.boy.toFloat() / yboy
        if (sx <= 1f && sy <= 1f) {
            for (y in 0 until yboy) for (x in 0 until yen) {
                c[x, y] = g.ornekle((x + 0.5f) * sx - 0.5f, (y + 0.5f) * sy - 0.5f, 1f)
            }
            return c
        }
        for (y in 0 until yboy) {
            val ya = y * sy
            val yb = min(g.boy.toFloat(), (y + 1) * sy)
            for (x in 0 until yen) {
                val xa = x * sx
                val xb = min(g.en.toFloat(), (x + 1) * sx)
                var top = 0f
                var agirlik = 0f
                var yy = floor(ya).toInt()
                while (yy < yb && yy < g.boy) {
                    val wy = min(yy + 1f, yb) - max(yy.toFloat(), ya)
                    var xx = floor(xa).toInt()
                    while (xx < xb && xx < g.en) {
                        val wx = min(xx + 1f, xb) - max(xx.toFloat(), xa)
                        val w = wx * wy
                        top += g[xx, yy] * w
                        agirlik += w
                        xx++
                    }
                    yy++
                }
                c[x, y] = if (agirlik > 0f) top / agirlik else 1f
            }
        }
        return c
    }

    /** Toplam tablosu (integral image): boyutu (en+1)*(boy+1). */
    fun toplamTablosu(v: FloatArray, en: Int, boy: Int, kare: Boolean = false): DoubleArray {
        val t = DoubleArray((en + 1) * (boy + 1))
        for (y in 0 until boy) {
            var satir = 0.0
            for (x in 0 until en) {
                val d = v[y * en + x].toDouble()
                satir += if (kare) d * d else d
                t[(y + 1) * (en + 1) + x + 1] = t[y * (en + 1) + x + 1] + satir
            }
        }
        return t
    }

    private fun kutuToplam(t: DoubleArray, en: Int, x0: Int, y0: Int, x1: Int, y1: Int): Double {
        val w = en + 1
        return t[(y1 + 1) * w + x1 + 1] - t[y0 * w + x1 + 1] - t[(y1 + 1) * w + x0] + t[y0 * w + x0]
    }

    fun kutuBulanik(g: GriGoruntu, r: Int): GriGoruntu {
        val t = toplamTablosu(g.v, g.en, g.boy)
        val c = GriGoruntu(g.en, g.boy)
        for (y in 0 until g.boy) {
            val y0 = max(0, y - r)
            val y1 = min(g.boy - 1, y + r)
            for (x in 0 until g.en) {
                val x0 = max(0, x - r)
                val x1 = min(g.en - 1, x + r)
                val n = (x1 - x0 + 1) * (y1 - y0 + 1)
                c[x, y] = (kutuToplam(t, g.en, x0, y0, x1, y1) / n).toFloat()
            }
        }
        return c
    }

    /**
     * Kâğıt aydınlığını düzeltir: gölge ve ışık farkını siler, kâğıt 1'e, mürekkep koyuya gider.
     * Arka plan, küçültülmüş görüntüde en büyük (en açık) değer süzgeciyle bulunur.
     */
    fun arkaPlaniDuzelt(g: GriGoruntu): GriGoruntu {
        val adim = max(4, max(g.en, g.boy) / 160)
        val ken = max(1, (g.en + adim - 1) / adim)
        val kboy = max(1, (g.boy + adim - 1) / adim)
        val k = GriGoruntu(ken, kboy)
        for (y in 0 until kboy) for (x in 0 until ken) {
            // Hücrenin açık tarafı: hücredeki değerlerin 80. yüzdeliğine yakın bir değer.
            var enAcik = 0f
            var ikinci = 0f
            val ya = y * adim
            val xa = x * adim
            for (yy in ya until min(g.boy, ya + adim)) for (xx in xa until min(g.en, xa + adim)) {
                val d = g[xx, yy]
                if (d > enAcik) {
                    ikinci = enAcik; enAcik = d
                } else if (d > ikinci) ikinci = d
            }
            k[x, y] = if (ikinci > 0f) ikinci else enAcik
        }
        // Mürekkep izlerini silmek için en büyük değer süzgeci, sonra yumuşatma.
        val r = 2
        val m = GriGoruntu(ken, kboy)
        for (y in 0 until kboy) for (x in 0 until ken) {
            var e = 0f
            for (yy in max(0, y - r)..min(kboy - 1, y + r)) for (xx in max(0, x - r)..min(ken - 1, x + r)) e = max(e, k[xx, yy])
            m[x, y] = e
        }
        val yumusak = kutuBulanik(m, 2)
        val c = GriGoruntu(g.en, g.boy)
        for (y in 0 until g.boy) for (x in 0 until g.en) {
            val bg = max(0.08f, yumusak.ornekle((x + 0.5f) / adim - 0.5f, (y + 0.5f) / adim - 0.5f, 1f))
            c[x, y] = min(1f, g[x, y] / bg)
        }
        return c
    }

    /** Sauvola eşiklemesi. true = mürekkep. */
    fun sauvola(g: GriGoruntu, r: Int, k: Float = 0.2f, rAralik: Float = 0.5f): BooleanArray {
        val t = toplamTablosu(g.v, g.en, g.boy)
        val t2 = toplamTablosu(g.v, g.en, g.boy, kare = true)
        val m = BooleanArray(g.en * g.boy)
        for (y in 0 until g.boy) {
            val y0 = max(0, y - r)
            val y1 = min(g.boy - 1, y + r)
            for (x in 0 until g.en) {
                val x0 = max(0, x - r)
                val x1 = min(g.en - 1, x + r)
                val n = ((x1 - x0 + 1) * (y1 - y0 + 1)).toDouble()
                val ort = kutuToplam(t, g.en, x0, y0, x1, y1) / n
                val var2 = max(0.0, kutuToplam(t2, g.en, x0, y0, x1, y1) / n - ort * ort)
                val s = kotlin.math.sqrt(var2)
                val esik = ort * (1 + k * (s / rAralik - 1))
                val d = g[x, y]
                // Çok açık pikseller kâğıttır; Sauvola'nın düz kâğıtta gürültü yakalamasını önler.
                m[y * g.en + x] = d < esik && d < 0.82f
            }
        }
        return m
    }

    /**
     * Sauvola + histerezis: soluk kalem çizgileri (koyu bir çizgiye bağlı, kâğıttan belirgin biçimde koyu
     * pikseller) de mürekkep sayılır. Kareli kâğıdın açık çizgileri bu eşiğin altında kalır.
     */
    fun murekkep(g: GriGoruntu, r: Int, zayifFark: Float = 0.08f): BooleanArray {
        val guclu = sauvola(g, r)
        val t = toplamTablosu(g.v, g.en, g.boy)
        val gevsek = BooleanArray(g.en * g.boy)
        for (y in 0 until g.boy) {
            val y0 = max(0, y - r); val y1 = min(g.boy - 1, y + r)
            for (x in 0 until g.en) {
                val i = y * g.en + x
                if (guclu[i]) { gevsek[i] = true; continue }
                val x0 = max(0, x - r); val x1 = min(g.en - 1, x + r)
                val ort = kutuToplam(t, g.en, x0, y0, x1, y1) / ((x1 - x0 + 1) * (y1 - y0 + 1)).toDouble()
                val d = g[x, y]
                gevsek[i] = d < ort * (1 - zayifFark) && d < 0.86f
            }
        }
        // Gevşek eşiğin her bileşeni ayrı değerlendirilir: yalnızca kalem çizgisine benzeyen (küçük, ince,
        // güçlü mürekkebe bağlı ve onun birkaç katından büyük olmayan) bileşenler tümüyle alınır. Gölge,
        // kablo ya da spiral deliği gibi geniş koyu alanlarda yalnızca güçlü pikseller kalır.
        val m = guclu.copyOf()
        val gorulen = BooleanArray(gevsek.size)
        val kuyruk = IntArray(gevsek.size)
        for (bas0 in gevsek.indices) {
            if (!gevsek[bas0] || gorulen[bas0]) continue
            var bas = 0; var son = 0
            kuyruk[son++] = bas0; gorulen[bas0] = true
            var gucluSay = 0
            var bx0 = Int.MAX_VALUE; var by0 = Int.MAX_VALUE; var bx1 = -1; var by1 = -1
            while (bas < son) {
                val i = kuyruk[bas++]
                if (guclu[i]) gucluSay++
                val x = i % g.en; val y = i / g.en
                bx0 = min(bx0, x); bx1 = max(bx1, x); by0 = min(by0, y); by1 = max(by1, y)
                for (dy in -1..1) for (dx in -1..1) {
                    val nx = x + dx; val ny = y + dy
                    if (nx < 0 || ny < 0 || nx >= g.en || ny >= g.boy) continue
                    val j = ny * g.en + nx
                    if (gevsek[j] && !gorulen[j]) { gorulen[j] = true; kuyruk[son++] = j }
                }
            }
            val w = bx1 - bx0 + 1; val h = by1 - by0 + 1
            val kabul = gucluSay > 0 && son <= 4 * gucluSay && w <= 4 * r && h <= 4 * r && son <= 0.4f * w * h
            if (kabul) for (k in 0 until son) m[kuyruk[k]] = true
        }
        return m
    }

    /**
     * Satırların eğimini derece olarak bulur: mürekkep noktalarını farklı açılarla
     * yataya izdüşürür, en keskin satır profilini veren açıyı seçer.
     */
    fun egimBul(m: BooleanArray, en: Int, boy: Int, enFazlaDerece: Float = 7f): Float {
        val xs = ArrayList<Int>()
        val ys = ArrayList<Int>()
        var toplam = 0
        for (i in m.indices) if (m[i]) toplam++
        if (toplam < 50) return 0f
        val atla = max(1, toplam / 30000)
        var say = 0
        for (i in m.indices) if (m[i]) {
            if (say++ % atla == 0) {
                xs.add(i % en); ys.add(i / en)
            }
        }
        val kutuSayisi = boy + en + 2
        var enIyi = 0f
        var enIyiPuan = -1.0
        var a = -enFazlaDerece
        while (a <= enFazlaDerece + 1e-4f) {
            val rad = Math.toRadians(a.toDouble())
            val s = sin(rad)
            val c = cos(rad)
            val h = IntArray(kutuSayisi)
            for (i in xs.indices) {
                val yy = (-xs[i] * s + ys[i] * c + en).roundToInt()
                if (yy in 0 until kutuSayisi) h[yy]++
            }
            var puan = 0.0
            for (d in h) puan += d.toDouble() * d
            if (puan > enIyiPuan) {
                enIyiPuan = puan; enIyi = a
            }
            a += 0.25f
        }
        return enIyi
    }

    /** Görüntüyü merkez etrafında döndürür (pozitif açı: satırları düzeltecek yönde). */
    fun dondur(g: GriGoruntu, derece: Float, dolgu: Float = 1f): GriGoruntu {
        if (kotlin.math.abs(derece) < 0.01f) return g.kopya()
        val rad = Math.toRadians(derece.toDouble())
        val s = sin(rad).toFloat()
        val c = cos(rad).toFloat()
        val cx = g.en / 2f
        val cy = g.boy / 2f
        val r = GriGoruntu(g.en, g.boy)
        for (y in 0 until g.boy) for (x in 0 until g.en) {
            val dx = x - cx
            val dy = y - cy
            // Hedef (x,y) kaynağa: kaynak koordinatı, eğimi sıfırlayan dönüşümün tersi.
            val kx = c * dx - s * dy + cx
            val ky = s * dx + c * dy + cy
            r[x, y] = g.ornekle(kx, ky, dolgu)
        }
        return r
    }

    /** Yatay mürekkep koşularının ortanca uzunluğu: kalem kalınlığı tahmini. */
    fun kalemKalinligi(m: BooleanArray, en: Int, boy: Int): Float {
        val kosular = IntArray(64)
        var n = 0
        for (y in 0 until boy) {
            var x = 0
            while (x < en) {
                if (m[y * en + x]) {
                    var b = x
                    while (b < en && m[y * en + b]) b++
                    val u = b - x
                    kosular[min(63, u)]++
                    n++
                    x = b
                } else x++
            }
        }
        if (n == 0) return 2f
        var t = 0
        for (i in kosular.indices) {
            t += kosular[i]
            if (t * 2 >= n) return max(1, i).toFloat()
        }
        return 2f
    }
}
