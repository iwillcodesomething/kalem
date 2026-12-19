package kalem.cekirdek

import kotlin.math.max
import kotlin.math.min

/** Birbirine değen mürekkep piksellerinden oluşan parça (8 komşuluk). */
class Bilesen(val etiket: Int, var x0: Int, var y0: Int, var x1: Int, var y1: Int, var alan: Int) {
    val en get() = x1 - x0 + 1
    val boy get() = y1 - y0 + 1
    val mx get() = (x0 + x1) / 2f
    val my get() = (y0 + y1) / 2f
}

class EtiketHaritasi(val en: Int, val boy: Int, val etiket: IntArray, val bilesenler: List<Bilesen>)

object Bilesenler {

    fun bul(m: BooleanArray, en: Int, boy: Int): EtiketHaritasi {
        val etiket = IntArray(en * boy)
        val liste = ArrayList<Bilesen>()
        var yigin = IntArray(1024)
        var sonraki = 1
        for (bas in m.indices) {
            if (!m[bas] || etiket[bas] != 0) continue
            val e = sonraki++
            val b = Bilesen(e, bas % en, bas / en, bas % en, bas / en, 0)
            var ust = 0
            yigin[ust++] = bas
            etiket[bas] = e
            while (ust > 0) {
                val p = yigin[--ust]
                val x = p % en
                val y = p / en
                b.alan++
                if (x < b.x0) b.x0 = x
                if (x > b.x1) b.x1 = x
                if (y < b.y0) b.y0 = y
                if (y > b.y1) b.y1 = y
                for (dy in -1..1) {
                    val yy = y + dy
                    if (yy < 0 || yy >= boy) continue
                    for (dx in -1..1) {
                        val xx = x + dx
                        if (xx < 0 || xx >= en) continue
                        val q = yy * en + xx
                        if (m[q] && etiket[q] == 0) {
                            etiket[q] = e
                            if (ust == yigin.size) yigin = yigin.copyOf(yigin.size * 2)
                            yigin[ust++] = q
                        }
                    }
                }
            }
            liste.add(b)
        }
        return EtiketHaritasi(en, boy, etiket, liste)
    }
}

/** Basit birleşim-bulma (union-find). */
class BirlesimBul(n: Int) {
    private val ata = IntArray(n) { it }
    fun bul(a: Int): Int {
        var x = a
        while (ata[x] != x) {
            ata[x] = ata[ata[x]]
            x = ata[x]
        }
        return x
    }

    fun birlestir(a: Int, b: Int) {
        val ra = bul(a)
        val rb = bul(b)
        if (ra != rb) ata[max(ra, rb)] = min(ra, rb)
    }
}
