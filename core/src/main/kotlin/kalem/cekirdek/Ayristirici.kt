package kalem.cekirdek

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class SatirRaporu(
    val sira: Int,
    val beklenen: String,
    val bulunan: Int,
    val basarili: Boolean,
    val not: String,
)

class AyristirmaSonucu(
    val glifler: List<Glif>,
    val satirlar: List<SatirRaporu>,
    val egimDerece: Float,
    val uyarilar: List<String>,
) {
    val basariliSatir get() = satirlar.count { it.basarili }
}

/**
 * Bir el yazısı fotoğrafını ve o fotoğrafta yazanın düz metnini alır; her harfi keser.
 *
 * Yöntem (makine öğrenmesi yok, tamamen cihazda):
 * 1. Kâğıt aydınlığı düzeltilir, Sauvola ile mürekkep ayrılır, satır eğimi düzeltilir.
 * 2. Birbirine değen pikseller parça olur; i, ö, ğ, ş gibi harflerin nokta ve işaretleri
 *    yakındaki ana gövdeye eklenir.
 * 3. Parçalar satırlara ayrılır, satırlar soldan sağa sıralanır.
 * 4. Bulunan satırlar metnin satırlarıyla eşlenir; sayılar tutmazsa en yakın parçalar
 *    birleştirilir ya da en geniş parça ince yerinden bölünür.
 * 5. Her harf, mürekkep yoğunluğuyla (kenar yumuşaklığı korunarak) kesilir.
 *
 * Sınır: harflerin birbirine değmemesi gerekir. Bitişik (el yazısı bağlı) yazı V0'da desteklenmez.
 */
object Ayristirici {
    const val ISLEME_UZUN_KENAR = 2000

    private val TABAN_HARFLERI: Set<Char> =
        ("abcdefhiklmnorstuvwxzıöü" + "ABCDEFGHIJKLMNOPRSTUVYZQWXÖÜĞİ" + "0123456789").toSet()
    private val X_HARFLERI: Set<Char> = "acemnorsuvwxz".toSet()
    private val YUKSEK: Set<Char> = (OrnekMetin.BUYUK + OrnekMetin.RAKAM + "QWX").toSet()

    private class Grup(val parcalar: MutableList<Bilesen>, var kesX0: Int = Int.MIN_VALUE, var kesX1: Int = Int.MAX_VALUE) {
        var x0 = 0; var y0 = 0; var x1 = 0; var y1 = 0; var alan = 0
        var buyuk = false
        val en get() = x1 - x0 + 1
        val boy get() = y1 - y0 + 1
        val mx get() = (x0 + x1) / 2f
        val my get() = (y0 + y1) / 2f

        fun guncelle() {
            x0 = Int.MAX_VALUE; y0 = Int.MAX_VALUE; x1 = Int.MIN_VALUE; y1 = Int.MIN_VALUE; alan = 0
            for (p in parcalar) {
                x0 = min(x0, max(p.x0, kesX0)); x1 = max(x1, min(p.x1, kesX1))
                y0 = min(y0, p.y0); y1 = max(y1, p.y1); alan += p.alan
            }
        }
    }

    fun ayristir(en: Int, boy: Int, argb: IntArray, metin: String): AyristirmaSonucu =
        ayristir(GriGoruntu.argbden(en, boy, argb), metin)

    fun ayristir(giris: GriGoruntu, metin: String): AyristirmaSonucu {
        val uyarilar = ArrayList<String>()
        val beklenenler = metin.lines().map { s -> s.filterNot { it.isWhitespace() } }.filter { it.isNotEmpty() }
        if (beklenenler.isEmpty()) return AyristirmaSonucu(emptyList(), emptyList(), 0f, listOf("Fotoğrafta ne yazdığını yazmalısın."))

        val (kucuk, _) = Islem.kucult(giris, ISLEME_UZUN_KENAR)
        var n = Islem.arkaPlaniDuzelt(kucuk)
        val r = max(12, max(n.en, n.boy) / 80)
        var m = Islem.sauvola(n, r)
        val egim = Islem.egimBul(m, n.en, n.boy)
        if (abs(egim) >= 0.25f) {
            n = Islem.dondur(n, egim, 1f)
            m = Islem.sauvola(n, r)
        }
        val kalinlik = Islem.kalemKalinligi(m, n.en, n.boy)
        val harita = Bilesenler.bul(m, n.en, n.boy)
        val enAzAlan = max(6f, 0.6f * kalinlik * kalinlik)
        val parcalar = harita.bilesenler.filter {
            it.alan >= enAzAlan && it.en < n.en * 0.5f && it.boy < n.boy * 0.3f
        }
        if (parcalar.size < 3) {
            return AyristirmaSonucu(emptyList(), emptyList(), egim, listOf("Fotoğrafta yazı bulunamadı. Işığı ve odağı kontrol et."))
        }
        val alanlar = parcalar.map { it.alan }.sorted()
        val ortAlan = alanlar[alanlar.size / 2].toFloat()
        val buyukMu = BooleanArray(parcalar.size) { parcalar[it].alan >= 0.3f * ortAlan }
        val boylar = parcalar.indices.filter { buyukMu[it] }.map { parcalar[it].boy }.sorted()
        val h = boylar[boylar.size / 2].toFloat().coerceAtLeast(4f)

        // --- 1) Parçaları harf gruplarına topla ---
        val uf = BirlesimBul(parcalar.size)
        for (i in parcalar.indices) for (j in i + 1 until parcalar.size) {
            if (!buyukMu[i] || !buyukMu[j]) continue
            val a = parcalar[i]; val b = parcalar[j]
            val ortusme = min(a.x1, b.x1) - max(a.x0, b.x0) + 1
            val dikeyBosluk = max(0, max(a.y0, b.y0) - min(a.y1, b.y1))
            if (ortusme >= 0.6f * min(a.en, b.en) && dikeyBosluk <= 0.25f * h) uf.birlestir(i, j)
        }
        val kucukSira = parcalar.indices.filter { !buyukMu[it] }.sortedBy { parcalar[it].alan }
        for (i in kucukSira) {
            val s = parcalar[i]
            var enIyi = -1
            var enIyiPuan = Float.MAX_VALUE
            for (j in parcalar.indices) {
                if (j == i) continue
                val p = parcalar[j]
                val ortusme = min(s.x1, p.x1) - max(s.x0, p.x0) + 1
                val yatayUygun = ortusme >= 0.3f * min(s.en, p.en) || abs(s.mx - p.mx) <= 0.3f * h
                if (!yatayUygun) continue
                val dikeyBosluk = max(0, max(s.y0, p.y0) - min(s.y1, p.y1)).toFloat()
                if (dikeyBosluk > 0.7f * h) continue
                val puan = dikeyBosluk + abs(s.mx - p.mx) * 0.5f - (if (buyukMu[j]) 0.5f * h else 0f)
                if (puan < enIyiPuan) {
                    enIyiPuan = puan; enIyi = j
                }
            }
            if (enIyi >= 0) uf.birlestir(i, enIyi)
        }
        val gruplarHarita = LinkedHashMap<Int, Grup>()
        for (i in parcalar.indices) {
            val g = gruplarHarita.getOrPut(uf.bul(i)) { Grup(mutableListOf()) }
            g.parcalar.add(parcalar[i])
            if (buyukMu[i]) g.buyuk = true
        }
        val gruplar = gruplarHarita.values.toList()
        gruplar.forEach { it.guncelle() }

        // --- 2) Satırlara ayır ---
        val buyukler = gruplar.filter { it.buyuk }.sortedBy { it.my }
        val satirlar = ArrayList<MutableList<Grup>>()
        var oncekiMy = Float.NEGATIVE_INFINITY
        for (g in buyukler) {
            if (satirlar.isEmpty() || g.my - oncekiMy > 0.6f * h) satirlar.add(mutableListOf())
            satirlar.last().add(g)
            oncekiMy = g.my
        }
        class Bant(val ust: Float, val alt: Float)
        val bantlar = satirlar.map { s ->
            Bant(s.map { it.y0 }.sorted()[s.size / 2].toFloat(), s.map { it.y1 }.sorted()[s.size / 2].toFloat())
        }
        for (g in gruplar.filter { !it.buyuk }) {
            var enIyi = -1
            var enIyiUzaklik = Float.MAX_VALUE
            for ((k, b) in bantlar.withIndex()) {
                val ust = b.ust - 0.3f * h
                val alt = b.alt + 0.45f * h
                val d = when {
                    g.my < ust -> ust - g.my
                    g.my > alt -> g.my - alt
                    else -> 0f
                }
                if (d < enIyiUzaklik) {
                    enIyiUzaklik = d; enIyi = k
                }
            }
            if (enIyi >= 0 && enIyiUzaklik <= 0.8f * h) satirlar[enIyi].add(g)
        }
        satirlar.forEach { s -> s.sortBy { it.mx } }

        // --- 3) Satırları metinle eşle (dinamik programlama) ---
        val eslesme = satirEsle(satirlar.map { it.size }, beklenenler.map { it.length })

        // Mürekkep koyuluğu: tüm mürekkep piksellerinin 15. yüzdeliği.
        val murekkepDegerleri = ArrayList<Float>()
        for (i in m.indices step 3) if (m[i]) murekkepDegerleri.add(n.v[i])
        murekkepDegerleri.sort()
        val murekkep = if (murekkepDegerleri.isEmpty()) 0.2f else murekkepDegerleri[(murekkepDegerleri.size * 0.15f).toInt()]
        val koyuluk = max(0.15f, 1f - murekkep)

        val glifler = ArrayList<Glif>()
        val raporlar = ArrayList<SatirRaporu>()
        for ((ji, beklenen) in beklenenler.withIndex()) {
            val si = eslesme[ji]
            if (si < 0) {
                raporlar.add(SatirRaporu(ji + 1, beklenen, 0, false, "Bu satır fotoğrafta bulunamadı."))
                continue
            }
            val satir = satirlar[si].toMutableList()
            val ilkSayi = satir.size
            onar(satir, beklenen.length, harita, h)
            if (satir.size != beklenen.length) {
                raporlar.add(
                    SatirRaporu(
                        ji + 1, beklenen, ilkSayi, false,
                        "${beklenen.length} harf bekleniyordu, $ilkSayi parça bulundu. Harfler birbirine değiyor olabilir."
                    )
                )
                continue
            }
            // Satır taban çizgisi ve x yüksekliği.
            val tabanlar = satir.indices.filter { beklenen[it] in TABAN_HARFLERI }.map { satir[it].y1.toFloat() }
            val taban = ortanca(tabanlar) ?: ortanca(satir.map { it.y1.toFloat() })!!
            val xler = satir.indices.filter { beklenen[it] in X_HARFLERI }.map { satir[it].boy.toFloat() }
            val yuksekler = satir.indices.filter { beklenen[it] in YUKSEK }.map { satir[it].boy.toFloat() }
            val xy = ortanca(xler) ?: ortanca(yuksekler)?.times(0.62f) ?: (h * 0.6f)
            var kesilen = 0
            for ((k, g) in satir.withIndex()) {
                val glif = kes(g, beklenen[k], n, harita, taban, xy, koyuluk)
                if (glif != null) {
                    glifler.add(glif); kesilen++
                }
            }
            raporlar.add(SatirRaporu(ji + 1, beklenen, ilkSayi, true, if (ilkSayi != beklenen.length) "Düzeltilerek eşlendi." else ""))
        }
        if (raporlar.none { it.basarili }) {
            uyarilar.add("Hiçbir satır eşlenemedi. Harfler arasında boşluk bırakıp satırları ayrı yazdığından emin ol.")
        }
        if (kalinlik >= 12f) uyarilar.add("Kalem çok kalın görünüyor; tükenmez ya da ince uçlu kalem daha iyi sonuç verir.")
        return AyristirmaSonucu(glifler, raporlar, egim, uyarilar)
    }

    private fun ortanca(l: List<Float>): Float? = if (l.isEmpty()) null else l.sorted()[l.size / 2]

    /** Bulunan satır sayılarını beklenen satır uzunluklarına sıralı olarak eşler. Sonuç: beklenen -> bulunan (ya da -1). */
    internal fun satirEsle(bulunan: List<Int>, beklenen: List<Int>): IntArray {
        val a = bulunan.size
        val b = beklenen.size
        val sonsuz = Double.MAX_VALUE / 4
        val d = Array(a + 1) { DoubleArray(b + 1) { sonsuz } }
        val geri = Array(a + 1) { IntArray(b + 1) }
        d[0][0] = 0.0
        val atlaBulunan = 1.2
        val atlaBeklenen = 1.2
        for (i in 0..a) for (j in 0..b) {
            if (i == 0 && j == 0) continue
            var en = sonsuz
            var yol = 0
            if (i > 0 && j > 0) {
                val e = beklenen[j - 1].toDouble()
                val c = d[i - 1][j - 1] + min(2.5, abs(bulunan[i - 1] - e) / max(1.0, e) * 3.0)
                if (c < en) { en = c; yol = 1 }
            }
            if (i > 0 && d[i - 1][j] + atlaBulunan < en) { en = d[i - 1][j] + atlaBulunan; yol = 2 }
            if (j > 0 && d[i][j - 1] + atlaBeklenen < en) { en = d[i][j - 1] + atlaBeklenen; yol = 3 }
            d[i][j] = en
            geri[i][j] = yol
        }
        val sonuc = IntArray(b) { -1 }
        var i = a
        var j = b
        while (i > 0 || j > 0) {
            when (geri[i][j]) {
                1 -> { sonuc[j - 1] = i - 1; i--; j-- }
                2 -> i--
                else -> j--
            }
        }
        return sonuc
    }

    /** Parça sayısını beklenen harf sayısına yaklaştırır. */
    private fun onar(satir: MutableList<Grup>, hedef: Int, harita: EtiketHaritasi, h: Float) {
        var adim = 0
        while (satir.size != hedef && adim < 2 * abs(satir.size - hedef) + 4) {
            adim++
            if (satir.size > hedef) {
                // En dar boşluklu komşuları birleştir.
                var enIyi = -1
                var enDar = Float.MAX_VALUE
                for (i in 0 until satir.size - 1) {
                    val bosluk = (satir[i + 1].x0 - satir[i].x1).toFloat()
                    if (bosluk < enDar) { enDar = bosluk; enIyi = i }
                }
                if (enIyi < 0) return
                val a = satir[enIyi]
                val b = satir.removeAt(enIyi + 1)
                if (a.kesX0 != Int.MIN_VALUE || a.kesX1 != Int.MAX_VALUE || b.kesX0 != Int.MIN_VALUE || b.kesX1 != Int.MAX_VALUE) {
                    a.kesX0 = min(a.x0, b.x0); a.kesX1 = max(a.x1, b.x1)
                }
                for (p in b.parcalar) if (p !in a.parcalar) a.parcalar.add(p)
                a.buyuk = a.buyuk || b.buyuk
                a.guncelle()
            } else {
                // En geniş parçayı en ince yerinden böl.
                val genislikler = satir.filter { it.buyuk }.map { it.en }.sorted()
                if (genislikler.isEmpty()) return
                val ort = genislikler[genislikler.size / 2]
                val g = satir.maxByOrNull { it.en } ?: return
                if (g.en < 1.25f * ort || g.en < 0.5f * h) return
                val etiketler = g.parcalar.map { it.etiket }.toSet()
                val izd = IntArray(g.en)
                for (y in g.y0..g.y1) for (x in g.x0..g.x1) {
                    if (harita.etiket[y * harita.en + x] in etiketler) izd[x - g.x0]++
                }
                var kes = -1
                var enAz = Int.MAX_VALUE
                for (x in (g.en * 0.3f).toInt()..(g.en * 0.7f).toInt()) {
                    if (izd[x] < enAz) { enAz = izd[x]; kes = x }
                }
                if (kes <= 0) return
                val k = g.x0 + kes
                val sol = Grup(g.parcalar.toMutableList(), max(g.kesX0, g.x0), k)
                val sag = Grup(g.parcalar.toMutableList(), k + 1, min(g.kesX1, g.x1))
                sol.buyuk = true; sag.buyuk = true
                sol.guncelle(); sag.guncelle()
                val yer = satir.indexOf(g)
                satir[yer] = sol
                satir.add(yer + 1, sag)
            }
        }
    }

    private fun kes(g: Grup, c: Char, n: GriGoruntu, harita: EtiketHaritasi, taban: Float, xy: Float, koyuluk: Float): Glif? {
        val etiketler = g.parcalar.map { it.etiket }.toSet()
        val en = n.en
        val bx0 = max(0, max(g.x0, g.kesX0) - 1)
        val bx1 = min(en - 1, min(g.x1, g.kesX1) + 1)
        val by0 = max(0, g.y0 - 1)
        val by1 = min(n.boy - 1, g.y1 + 1)
        fun icinde(x: Int, y: Int): Boolean {
            if (x < g.kesX0 || x > g.kesX1 || x < 0 || y < 0 || x >= en || y >= n.boy) return false
            return harita.etiket[y * en + x] in etiketler
        }
        // Gerçek mürekkep sınırları
        var mx0 = Int.MAX_VALUE; var my0 = Int.MAX_VALUE; var mx1 = -1; var my1 = -1
        for (y in by0..by1) for (x in bx0..bx1) if (icinde(x, y)) {
            mx0 = min(mx0, x); mx1 = max(mx1, x); my0 = min(my0, y); my1 = max(my1, y)
        }
        if (mx1 < 0) return null
        val pay = 2
        val gx0 = mx0 - pay
        val gy0 = my0 - pay
        val gen = mx1 - mx0 + 1 + 2 * pay
        val gboy = my1 - my0 + 1 + 2 * pay
        val alfa = ByteArray(gen * gboy)
        for (yy in 0 until gboy) for (xx in 0 until gen) {
            val x = gx0 + xx
            val y = gy0 + yy
            if (x < 0 || y < 0 || x >= en || y >= n.boy) continue
            // Kenar yumuşaklığı için bir piksel genişletilmiş maske.
            var yakin = false
            loop@ for (dy in -1..1) for (dx in -1..1) if (icinde(x + dx, y + dy)) { yakin = true; break@loop }
            if (!yakin) continue
            val a = ((1f - n[x, y]) / koyuluk).coerceIn(0f, 1f)
            alfa[yy * gen + xx] = (a * 255f).roundToInt().toByte()
        }
        return Glif(c, gen, gboy, alfa, taban - gy0, xy, 0)
    }
}
