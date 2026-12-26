package kalem.cekirdek

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * V4: yalnızca kişinin kendi harflerinden öğrenilen küçük yazılış modeli (docs/KARARLAR.md K-24).
 *
 * Bir kişi aynı harfi her yazışında biraz farklı yazar: kuyruğu biraz uzun, karnı biraz dar, üstü biraz eğik.
 * Model bu farkların kişiye özgü biçimini öğrenir: aynı harfin iki yazılışı birbirine bükülerek hizalanır
 * (5×5 denetim noktalı esnek ızgara), her çiftin bükülmesi bir vektördür; tüm harflerin vektörlerinden ana
 * bileşenler (PCA) çıkarılır. Yazarken bir yazılış, bu bileşenlerden örneklenen bir bükülmeyle değiştirilerek
 * örnekte hiç olmayan ama kişinin kendi oynamasına uyan yeni bir yazılış elde edilir.
 *
 * Hazır model ya da başkasının yazısı kullanılmaz; ağ, dış kütüphane ya da internet yoktur. Hizalama tamsayı
 * aritmetiğiyle yapılır, böylece Python becerisi aynı modeli bit bit üretir.
 */
class YazilisModeli(
    /** Ana bileşenler: her biri [YazilisModeli.PARAM] uzunlukta birim vektör (çeyrek piksel cinsinden düğüm kayması). */
    val bilesenler: List<DoubleArray>,
    /** Her bileşenin varyansı (çeyrek piksel kare), büyükten küçüğe. */
    val varyanslar: DoubleArray,
    /** Hizalanabilen yazılış çifti sayısı. */
    val ciftSayisi: Int,
) {
    companion object {
        /** Kanonik kare (piksel) ve x yüksekliğinin o karedeki boyu. */
        const val K = 40
        const val XH = 14f
        const val TABAN = 28f
        /** Izgara: G×G düğüm, aralık [ARALIK]. */
        const val G = 5
        const val ARALIK = 10
        const val PARAM = 2 * G * G
        /** Modelin kurulması için en az bu kadar hizalanmış çift gerekir. */
        const val EN_AZ_CIFT = 8
        /** Bir harf için en çok bu kadar çift hizalanır (eğitim süresi sınırlı kalsın). */
        const val HARF_BASINA_CIFT = 6
        const val EN_COK_CIFT = 360
        /** Hizalama sonrası benzerlik bundan düşükse iki yazılış farklı biçim sayılır (ör. iki ayrı "a" yazılışı). */
        const val ESIK = 0.7
        /** Komşu düğümlerin kayma farkı en çok düğüm aralığının bu oranı (katlanma olmasın; K-35'te 0,6 yapıldı, K-38'de 0,3'e döndü). */
        /** K-38: bükülen harfin tonları kaynağınkine eşlenir. */
        internal var TON_ESLE = System.getProperty("kalem.tonEslemesiz") == null
        internal var KATLANMA_SINIRI = System.getProperty("kalem.katlanma")?.toDouble() ?: 0.3
        const val EN_COK_BILESEN = 10
        /** Kanonik görüntünün 3×3 bulanıklaştırılmış toplam ölçeği (0..[TAM]). */
        private const val TAM = 255 * 9 * 16
        private const val Q = 1600
        private const val LAMBDA = 1_000_000L
        private val ADIMLAR = intArrayOf(12, 8, 4, 2, 1)

        /** Kişinin profilinden modeli öğrenir; yeterli yazılış çifti yoksa null. */
        fun egit(glifler: Map<Char, List<Glif>>): YazilisModeli? {
            val vektorler = ArrayList<IntArray>()
            for (c in glifler.keys.sorted()) {
                val l = glifler[c]!!
                if (l.size < 2 || !c.isLetterOrDigit()) continue
                val kan = l.map { kanonik(it) }
                var n = 0
                loop@ for (i in l.indices) for (j in i + 1 until l.size) {
                    if (n >= HARF_BASINA_CIFT || vektorler.size >= EN_COK_CIFT) break@loop
                    val d = hizala(kan[j], kan[i]) ?: continue
                    vektorler.add(d); n++
                }
                if (vektorler.size >= EN_COK_CIFT) break
            }
            if (vektorler.size < EN_AZ_CIFT) return null
            // Kovaryans: her çift hem d hem -d olarak sayılır (ortalama sıfır).
            val kov = Array(PARAM) { DoubleArray(PARAM) }
            for (a in 0 until PARAM) for (b in a until PARAM) {
                var t = 0L
                for (v in vektorler) t += v[a].toLong() * v[b]
                kov[a][b] = t.toDouble() / vektorler.size
                kov[b][a] = kov[a][b]
            }
            val (deger, vektor) = jacobi(kov)
            val sira = deger.indices.sortedWith(compareByDescending<Int> { deger[it] }.thenBy { it })
            val toplam = deger.filter { it > 0 }.sum()
            val bil = ArrayList<DoubleArray>(); val var_ = ArrayList<Double>()
            var birikim = 0.0
            for (k in sira) {
                if (deger[k] <= 0.0 || bil.size >= EN_COK_BILESEN || birikim >= 0.95 * toplam) break
                val e = DoubleArray(PARAM) { vektor[it][k] }
                // İşaret: en büyük mutlak bileşen artı (iki tarafta aynı model).
                var m = 0
                for (i in 1 until PARAM) if (abs(e[i]) > abs(e[m])) m = i
                if (e[m] < 0) for (i in e.indices) e[i] = -e[i]
                bil.add(e); var_.add(deger[k]); birikim += deger[k]
            }
            return YazilisModeli(bil, var_.toDoubleArray(), vektorler.size)
        }

        /** Glifin 40×40 kanonik görüntüsü: x yüksekliği 14 piksel, taban 28. satırda, mürekkep ortası 20. sütunda. */
        internal fun kanonik(g: Glif): IntArray {
            val s = XH / g.xYukseklik
            val ar = g.murekkepAraligi
            val cx = (ar.first + ar.last + 1) / 2f
            val ham = IntArray(K * K)
            for (j in 0 until K) for (i in 0 until K) {
                var t = 0
                for (b in 0 until 3) for (a in 0 until 3) {
                    val u = i + (a + 0.5f) / 3f
                    val v = j + (b + 0.5f) / 3f
                    val gx = floor((u - K / 2f) / s + cx).toInt()
                    val gy = floor((v - TABAN) / s + g.tabanY).toInt()
                    if (gx in 0 until g.en && gy in 0 until g.boy) t += g.alfa[gy * g.en + gx].toInt() and 255
                }
                ham[j * K + i] = t
            }
            val c = IntArray(K * K)
            for (j in 0 until K) for (i in 0 until K) {
                var t = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val x = i + dx; val y = j + dy
                    if (x in 0 until K && y in 0 until K) t += ham[y * K + x] * (2 - abs(dx)) * (2 - abs(dy))
                }
                c[j * K + i] = t
            }
            return c
        }

        /** Kaynak kanonik görüntüyü düğüm kaymalarıyla (çeyrek piksel) büker: W(u) = S(u + d(u)). */
        internal fun buk(s: IntArray, d: IntArray): IntArray {
            val w = IntArray(K * K)
            for (j in 0 until K) for (i in 0 until K) w[j * K + i] = bukPiksel(s, d, i, j)
            return w
        }

        private fun bukPiksel(s: IntArray, d: IntArray, i: Int, j: Int): Int {
            val cy = min(j / ARALIK, G - 2); val wy1 = 2 * (j - ARALIK * cy) + 1; val wy0 = 20 - wy1
            val cx = min(i / ARALIK, G - 2); val wx1 = 2 * (i - ARALIK * cx) + 1; val wx0 = 20 - wx1
            val n00 = cy * G + cx; val n01 = n00 + 1; val n10 = n00 + G; val n11 = n10 + 1
            // Kayma, 1/1600 piksel cinsinden (tam sayı).
            val dx = wx0 * wy0 * d[2 * n00] + wx1 * wy0 * d[2 * n01] + wx0 * wy1 * d[2 * n10] + wx1 * wy1 * d[2 * n11]
            val dy = wx0 * wy0 * d[2 * n00 + 1] + wx1 * wy0 * d[2 * n01 + 1] + wx0 * wy1 * d[2 * n10 + 1] + wx1 * wy1 * d[2 * n11 + 1]
            val tx = i * Q + dx; val ty = j * Q + dy
            val x0 = Math.floorDiv(tx, Q); val fx = Math.floorMod(tx, Q)
            val y0 = Math.floorDiv(ty, Q); val fy = Math.floorMod(ty, Q)
            fun p(x: Int, y: Int): Long = if (x in 0 until K && y in 0 until K) s[y * K + x].toLong() else 0L
            val t = p(x0, y0) * (Q - fx) * (Q - fy) + p(x0 + 1, y0) * fx * (Q - fy) +
                p(x0, y0 + 1) * (Q - fx) * fy + p(x0 + 1, y0 + 1) * fx * fy
            return ((t + Q.toLong() * Q / 2) / (Q.toLong() * Q)).toInt()
        }

        private fun enerji(w: IntArray, t: IntArray, d: IntArray): Long {
            var e = 0L
            for (k in w.indices) { val f = (w[k] - t[k]).toLong(); e += f * f }
            var r = 0L
            for (v in d) r += v.toLong() * v
            return e + LAMBDA * r
        }

        internal fun ncc(a: IntArray, b: IntArray): Double {
            var sa = 0L; var sb = 0L; var sab = 0L; var saa = 0L; var sbb = 0L
            for (k in a.indices) {
                val x = a[k].toLong(); val y = b[k].toLong()
                sa += x; sb += y; sab += x * y; saa += x * x; sbb += y * y
            }
            val n = a.size.toDouble()
            val kov = sab.toDouble() - sa.toDouble() * sb.toDouble() / n
            val va = saa.toDouble() - sa.toDouble() * sa.toDouble() / n
            val vb = sbb.toDouble() - sb.toDouble() * sb.toDouble() / n
            if (va <= 0.0 || vb <= 0.0) return 0.0
            return kov / sqrt(va * vb)
        }

        /** Kaynağı hedefe büken düğüm kaymaları (çeyrek piksel); hizalanamıyorsa null. */
        internal fun hizala(kaynak: IntArray, hedef: IntArray): IntArray? {
            val d = IntArray(PARAM)
            val w = buk(kaynak, d)
            var e = enerji(w, hedef, d)
            // Bir düğüm yalnızca çevresindeki en çok 2×2 hücreyi büker: enerji farkı yalnızca o bölgede hesaplanır.
            // Sonuç tam bükme + tam enerjiyle bit bit aynıdır (tamsayı toplamı), yalnızca daha hızlıdır.
            val gecici = IntArray(4 * ARALIK * ARALIK)
            for (adim in ADIMLAR) {
                for (tur in 0 until 3) {
                    var iyilesti = false
                    for (p in 0 until PARAM) for (yon in intArrayOf(1, -1)) {
                        val n = p / 2; val nx = n % G; val ny = n / G
                        val i0 = max(nx - 1, 0) * ARALIK; val i1 = min(nx, G - 2) * ARALIK + ARALIK
                        val j0 = max(ny - 1, 0) * ARALIK; val j1 = min(ny, G - 2) * ARALIK + ARALIK
                        val eski = d[p]
                        d[p] += yon * adim
                        var fark = LAMBDA * (d[p].toLong() * d[p] - eski.toLong() * eski)
                        var k = 0
                        for (j in j0 until j1) for (i in i0 until i1) {
                            val v = bukPiksel(kaynak, d, i, j); gecici[k++] = v
                            val f1 = (v - hedef[j * K + i]).toLong(); val f0 = (w[j * K + i] - hedef[j * K + i]).toLong()
                            fark += f1 * f1 - f0 * f0
                        }
                        if (fark < 0) {
                            e += fark; iyilesti = true
                            k = 0
                            for (j in j0 until j1) for (i in i0 until i1) w[j * K + i] = gecici[k++]
                        } else d[p] = eski
                    }
                    if (!iyilesti) break
                }
            }
            return if (ncc(w, hedef) >= ESIK) d else null
        }

        /** Simetrik matrisin özdeğerleri ve özvektörleri (sütunlar), dönüşümlü Jacobi. */
        internal fun jacobi(m: Array<DoubleArray>): Pair<DoubleArray, Array<DoubleArray>> {
            val n = m.size
            val a = Array(n) { m[it].copyOf() }
            val v = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 else 0.0 } }
            var olcek = 0.0
            for (i in 0 until n) for (j in 0 until n) olcek += a[i][j] * a[i][j]
            for (tur in 0 until 60) {
                var dis = 0.0
                for (i in 0 until n) for (j in i + 1 until n) dis += a[i][j] * a[i][j]
                if (dis <= 1e-22 * olcek) break
                for (p in 0 until n) for (q in p + 1 until n) {
                    val apq = a[p][q]
                    if (apq == 0.0) continue
                    val theta = (a[q][q] - a[p][p]) / (2.0 * apq)
                    val t = (if (theta >= 0.0) 1.0 else -1.0) / (abs(theta) + sqrt(theta * theta + 1.0))
                    val c = 1.0 / sqrt(t * t + 1.0)
                    val s = t * c
                    for (k in 0 until n) {
                        val akp = a[k][p]; val akq = a[k][q]
                        a[k][p] = c * akp - s * akq
                        a[k][q] = s * akp + c * akq
                    }
                    for (k in 0 until n) {
                        val apk = a[p][k]; val aqk = a[q][k]
                        a[p][k] = c * apk - s * aqk
                        a[q][k] = s * apk + c * aqk
                    }
                    for (k in 0 until n) {
                        val vkp = v[k][p]; val vkq = v[k][q]
                        v[k][p] = c * vkp - s * vkq
                        v[k][q] = s * vkp + c * vkq
                    }
                }
            }
            return DoubleArray(n) { a[it][it] } to v
        }
    }

    /**
     * Yeni bir bükülme örnekler: düğüm kaymaları (kanonik piksel). [z] standart normal sayılardır (bileşen
     * sayısı kadar); [kat] varyansın ne kadarının kullanılacağı (1 = kişinin iki yazılışı arasındaki kadar fark).
     */
    fun bukulme(z: FloatArray, kat: Float): FloatArray {
        val d = DoubleArray(PARAM)
        for (k in bilesenler.indices) {
            val a = z[k].toDouble() * sqrt(varyanslar[k] * kat.toDouble())
            val e = bilesenler[k]
            for (i in 0 until PARAM) d[i] += a * e[i]
        }
        // Katlanma olmasın: komşu iki düğümün kayma farkı düğüm aralığının %30'unu geçerse bükülme küçültülür
        // (yoksa çizgi kendi üstüne katlanıp ikizlenir).
        var enCok = 0.0
        for (j in 0 until G) for (i in 0 until G) for (k in 0..1) {
            val p = 2 * (j * G + i) + k
            if (i + 1 < G) enCok = max(enCok, abs(d[p + 2] - d[p]))
            if (j + 1 < G) enCok = max(enCok, abs(d[p + 2 * G] - d[p]))
        }
        val sinir = KATLANMA_SINIRI * ARALIK * 4
        val oran = if (enCok > sinir) sinir / enCok else 1.0
        return FloatArray(PARAM) { (d[it] * oran / 4.0).toFloat() }
    }

    /** Glifi verilen bükülmeyle (kanonik piksel cinsinden düğüm kaymaları) yeni bir yazılışa çevirir. */
    /**
     * Bükülen harf iki kez ara değerlendiği (bükme, sonra çizim) için yumuşar: kenarları bulanıklaşır, çizgisi
     * kalınlaşır ve sayfada "hayalet" gibi durur. Bükülmüş görüntünün tonları, kaynak harfin ton dağılımına sıra
     * eşlemesiyle geri getirilir (K-38): en koyu piksel en koyu tona, ... ; kaynakta mürekkep kaç pikselse çıktıda da o
     * kadar piksel mürekkep kalır. Yalnızca tamsayı sayımlar (Python ile bit bit aynı).
     */
    internal fun tonEsle(kaynak: ByteArray, hedef: ByteArray) {
        val ck = IntArray(256); val ch = IntArray(256)
        for (b in kaynak) ck[b.toInt() and 255]++
        for (b in hedef) ch[b.toInt() and 255]++
        val murekkep = kaynak.size - ck[0]
        val harita = IntArray(256)
        var r = 0 // hedefte bu değerden koyu piksel sayısı
        var u = 255; var ustu = 0 // kaynakta u'dan koyu piksel sayısı
        for (v in 255 downTo 1) {
            if (ch[v] == 0) continue
            val orta = r + ch[v] / 2
            harita[v] = if (orta >= murekkep) 0 else {
                while (ustu + ck[u] <= orta) { ustu += ck[u]; u-- }
                u
            }
            r += ch[v]
        }
        for (i in hedef.indices) hedef[i] = harita[hedef[i].toInt() and 255].toByte()
    }

    fun uret(g: Glif, d: FloatArray): Glif {
        val s = XH / g.xYukseklik
        val ar = g.murekkepAraligi
        val cx = (ar.first + ar.last + 1) / 2f
        var enBuyuk = 0f
        for (v in d) enBuyuk = max(enBuyuk, abs(v))
        val pay = ceil(enBuyuk / s).toInt() + 1
        val en = g.en + 2 * pay; val boy = g.boy + 2 * pay
        fun kayma(gx: Float, gy: Float): FloatArray {
            val u = ((gx - cx) * s + K / 2f).coerceIn(0f, K.toFloat())
            val v = ((gy - g.tabanY) * s + TABAN).coerceIn(0f, K.toFloat())
            val fu = u / ARALIK; val fv = v / ARALIK
            val cu = min(floor(fu).toInt(), G - 2); val cv = min(floor(fv).toInt(), G - 2)
            val tu = fu - cu; val tv = fv - cv
            val n00 = cv * G + cu; val n01 = n00 + 1; val n10 = n00 + G; val n11 = n10 + 1
            val w00 = (1f - tu) * (1f - tv); val w01 = tu * (1f - tv); val w10 = (1f - tu) * tv; val w11 = tu * tv
            val dx = w00 * d[2 * n00] + w01 * d[2 * n01] + w10 * d[2 * n10] + w11 * d[2 * n11]
            val dy = w00 * d[2 * n00 + 1] + w01 * d[2 * n01 + 1] + w10 * d[2 * n10 + 1] + w11 * d[2 * n11 + 1]
            return floatArrayOf(dx / s, dy / s)
        }
        val alfa = ByteArray(en * boy)
        for (y in 0 until boy) for (x in 0 until en) {
            val gx = (x - pay) + 0.5f; val gy = (y - pay) + 0.5f
            val k = kayma(gx, gy)
            val sx = gx + k[0] - 0.5f; val sy = gy + k[1] - 0.5f
            val x0 = floor(sx).toInt(); val y0 = floor(sy).toInt()
            val fx = sx - x0; val fy = sy - y0
            fun p(xx: Int, yy: Int): Float = if (xx in 0 until g.en && yy in 0 until g.boy) (g.alfa[yy * g.en + xx].toInt() and 255).toFloat() else 0f
            val t = p(x0, y0) * (1f - fx) * (1f - fy) + p(x0 + 1, y0) * fx * (1f - fy) +
                p(x0, y0 + 1) * (1f - fx) * fy + p(x0 + 1, y0 + 1) * fx * fy
            alfa[y * en + x] = floor(t + 0.5f).toInt().coerceIn(0, 255).toByte()
        }
        if (TON_ESLE) tonEsle(g.alfa, alfa)
        // Bağ noktası çıktıda, kaynağı o nokta olan yere taşınır: p' ≈ p - d(p).
        fun tasi(b: BagNoktasi?): BagNoktasi? = b?.let {
            val k = kayma(it.x, it.y)
            BagNoktasi(it.x - k[0] + pay, it.y - k[1] + pay, it.kalinlik, it.yon)
        }
        return Glif(g.karakter, en, boy, alfa, g.tabanY + pay, g.xYukseklik, g.sayfa, tasi(g.giris), tasi(g.cikis))
    }
}
