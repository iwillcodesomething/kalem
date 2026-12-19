package kalem.cekirdek

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Harf biçimlerinin benzerliği. Ölçüm ve yazar tanıma testleri için.
 *
 * Her glif, en-boy oranı korunarak 32×32'lik kareye ortalanır, hafifçe bulanıklaştırılır ve
 * normalleştirilmiş çapraz ilinti (NCC) ile karşılaştırılır. 1 = aynı biçim, 0 = ilgisiz.
 */
object Benzerlik {
    const val BOYUT = 32

    fun vektor(g: Glif): FloatArray {
        // Mürekkep sınırları
        var x0 = g.en; var y0 = g.boy; var x1 = -1; var y1 = -1
        for (y in 0 until g.boy) for (x in 0 until g.en) if (g.alfaAl(x, y) > 0.1f) {
            x0 = min(x0, x); x1 = max(x1, x); y0 = min(y0, y); y1 = max(y1, y)
        }
        val v = FloatArray(BOYUT * BOYUT)
        if (x1 < 0) return v
        val w = x1 - x0 + 1
        val h = y1 - y0 + 1
        val olcek = (BOYUT - 4).toFloat() / max(w, h)
        val ox = (BOYUT - w * olcek) / 2f
        val oy = (BOYUT - h * olcek) / 2f
        for (y in 0 until BOYUT) for (x in 0 until BOYUT) {
            // Alan ortalaması: hedef pikselin kaynaktaki kapsamını örnekle.
            var t = 0f
            var n = 0
            val sx0 = x0 + (x - ox) / olcek
            val sy0 = y0 + (y - oy) / olcek
            val adim = max(1, (1f / olcek).toInt())
            for (j in 0 until adim) for (i in 0 until adim) {
                val sx = (sx0 + (i + 0.5f) / olcek / adim).toInt()
                val sy = (sy0 + (j + 0.5f) / olcek / adim).toInt()
                if (sx in x0..x1 && sy in y0..y1) t += g.alfaAl(sx, sy)
                n++
            }
            v[y * BOYUT + x] = t / n
        }
        return bulaniklastir(v)
    }

    private fun bulaniklastir(v: FloatArray): FloatArray {
        val c = FloatArray(v.size)
        for (y in 0 until BOYUT) for (x in 0 until BOYUT) {
            var t = 0f
            var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = x + dx
                val yy = y + dy
                if (xx in 0 until BOYUT && yy in 0 until BOYUT) {
                    val a = if (dx == 0 && dy == 0) 2f else 1f
                    t += v[yy * BOYUT + xx] * a; n += a.toInt()
                }
            }
            c[y * BOYUT + x] = t / n
        }
        return c
    }

    fun ncc(a: FloatArray, b: FloatArray): Float {
        var ma = 0.0; var mb = 0.0
        for (i in a.indices) { ma += a[i]; mb += b[i] }
        ma /= a.size; mb /= b.size
        var ab = 0.0; var aa = 0.0; var bb = 0.0
        for (i in a.indices) {
            val da = a[i] - ma
            val db = b[i] - mb
            ab += da * db; aa += da * da; bb += db * db
        }
        if (aa <= 1e-9 || bb <= 1e-9) return 0f
        return (ab / sqrt(aa * bb)).toFloat()
    }

    /**
     * İki profilin ortak karakterlerdeki ortalama biçim benzerliği.
     * Her karakter için A'daki her yazılışın B'deki en yakın yazılışa benzerliği alınır.
     */
    fun bankaBenzerligi(a: HarfBankasi, b: HarfBankasi, karakterler: Collection<Char>? = null): Float {
        val ortak = (karakterler ?: a.glifler.keys).filter { it in a.glifler && it in b.glifler && it.isLetterOrDigit() }
        if (ortak.isEmpty()) return 0f
        var toplam = 0.0
        var n = 0
        for (c in ortak) {
            val bv = b.glifler[c]!!.map { vektor(it) }
            for (g in a.glifler[c]!!) {
                val v = vektor(g)
                toplam += bv.maxOf { ncc(v, it) }
                n++
            }
        }
        return (toplam / n).toFloat()
    }
}
