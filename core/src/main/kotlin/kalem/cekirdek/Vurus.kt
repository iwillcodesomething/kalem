package kalem.cekirdek

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Bir vuruşun noktası: glif pikseli (merkez x, y) ve o noktadaki kalem kalınlığı (piksel). */
class VurusNoktasi(val x: Float, val y: Float, val kalinlik: Float)

/** Kalemin kâğıttan kalkmadan çizdiği tek bir çizgi; [koyuluk] mürekkebin yoğunluğu (0..1). */
class Vurus(val noktalar: List<VurusNoktasi>, val koyuluk: Float = 1f)

/**
 * V5: bir harf görüntüsünden vuruşları ve çizim sırasını çıkarır (docs/KARARLAR.md K-25).
 *
 * Mürekkep inceltilerek tek piksellik iskelete indirgenir, iskelet uç ve kavşak noktalarından kenarlara bölünür,
 * her noktada kalem kalınlığı uzaklık dönüşümünden okunur. Sıra, harfin bilinen yazılış sırasından gelir: her
 * harf için okulda öğretilen (dik temel harf) vuruşların kabaca bir şablonu vardır; iskeletin her kenarı en yakın
 * şablon vuruşuna atanır ve o vuruşun yönünde dizilir. Şablonu olmayan işaretlerde soldan sağa, yukarıdan aşağı,
 * en az dönüşle ilerleyen bir kural kullanılır. Tamamen yerel; ağ ya da dış model yoktur.
 */
object Vuruslar {
    /** Uzunluk; Math.hypot yerine kök (Python ile aynı sonucu versin diye). */
    private fun uz(dx: Double, dy: Double) = sqrt(dx * dx + dy * dy)

    /**
     * Şablonlar: vuruşlar "|" ile ayrılır, noktalar "x,y". x: mürekkebin solundan sağına 0..1; y: x yüksekliği
     * cinsinden, taban 0, küçük harf üstü 1, büyük harf ve çıkıntılar ≈ 1,6, inişler ≈ -0,6.
     */
    private val KASE = "1,0.8 0.6,1 0.15,0.85 0,0.5 0.15,0.1 0.6,0 1,0.25"
    private val O_BUYUK = "0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.5,0 0.85,0.25 1,0.8 0.85,1.35 0.6,1.6"
    private const val KUCUK_NOKTALAR = "0.3,1.35 0.3,1.4 | 0.7,1.35 0.7,1.4"
    private const val BUYUK_NOKTALAR = "0.3,1.95 0.3,2 | 0.7,1.95 0.7,2"
    private const val CENGEL = "0.5,-0.05 0.5,-0.3"
    internal val SABLONLAR: Map<Char, String> = mapOf(
        'a' to "$KASE | 1,1 1,0",
        'b' to "0,1.6 0,0 | 0,0.6 0.4,1 0.85,0.9 1,0.5 0.85,0.1 0.4,0 0,0.3",
        'c' to "1,0.85 0.6,1 0.15,0.85 0,0.5 0.15,0.12 0.6,0 1,0.15",
        'ç' to "1,0.85 0.6,1 0.15,0.85 0,0.5 0.15,0.12 0.6,0 1,0.15 | $CENGEL",
        'd' to "$KASE | 1,1.6 1,0",
        'e' to "0,0.5 1,0.55 0.85,0.9 0.5,1 0.15,0.85 0,0.5 0.15,0.1 0.55,0 0.95,0.15",
        'f' to "0.9,1.5 0.6,1.6 0.35,1.45 0.3,1 0.3,0 | 0,1 0.8,1",
        'g' to "$KASE | 1,1 1,-0.4 0.8,-0.6 0.3,-0.65 0.05,-0.45",
        'ğ' to "$KASE | 1,1 1,-0.4 0.8,-0.6 0.3,-0.65 0.05,-0.45 | 0.25,1.45 0.5,1.25 0.75,1.45",
        'h' to "0,1.6 0,0 | 0,0.6 0.3,0.95 0.7,1 0.95,0.8 1,0.5 1,0",
        'ı' to "0.5,1 0.5,0",
        'i' to "0.5,1 0.5,0 | 0.5,1.4 0.5,1.45",
        'j' to "0.7,1 0.7,-0.4 0.5,-0.6 0.1,-0.55 | 0.7,1.4 0.7,1.45",
        'k' to "0,1.6 0,0 | 0.9,1 0.05,0.45 1,0",
        'l' to "0.5,1.6 0.5,0",
        'm' to "0,1 0,0 | 0,0.6 0.15,0.95 0.35,1 0.5,0.8 0.5,0 | 0.5,0.8 0.65,1 0.85,0.95 1,0.6 1,0",
        'n' to "0,1 0,0 | 0,0.6 0.25,0.95 0.6,1 0.9,0.85 1,0.5 1,0",
        'o' to "0.6,1 0.15,0.85 0,0.5 0.15,0.12 0.5,0 0.85,0.12 1,0.5 0.85,0.88 0.6,1",
        'ö' to "0.6,1 0.15,0.85 0,0.5 0.15,0.12 0.5,0 0.85,0.12 1,0.5 0.85,0.88 0.6,1 | $KUCUK_NOKTALAR",
        'p' to "0,1 0,-0.6 | 0,0.7 0.4,1 0.85,0.9 1,0.5 0.85,0.1 0.4,0 0,0.25",
        'q' to "$KASE | 1,1 1,-0.6",
        'r' to "0,1 0,0 | 0,0.6 0.3,0.95 0.65,1 1,0.85",
        's' to "0.95,0.85 0.6,1 0.15,0.9 0.05,0.7 0.3,0.55 0.75,0.45 0.95,0.25 0.85,0.05 0.4,0 0,0.15",
        'ş' to "0.95,0.85 0.6,1 0.15,0.9 0.05,0.7 0.3,0.55 0.75,0.45 0.95,0.25 0.85,0.05 0.4,0 0,0.15 | $CENGEL",
        't' to "0.4,1.45 0.4,0.15 0.55,0 0.9,0.05 | 0,1 0.9,1",
        'u' to "0,1 0,0.35 0.15,0.05 0.45,0 0.8,0.15 1,0.5 | 1,1 1,0",
        'ü' to "0,1 0,0.35 0.15,0.05 0.45,0 0.8,0.15 1,0.5 | 1,1 1,0 | $KUCUK_NOKTALAR",
        'v' to "0,1 0.5,0 1,1",
        'w' to "0,1 0.25,0 0.5,0.8 0.75,0 1,1",
        'x' to "0,1 1,0 | 1,1 0,0",
        'y' to "0,1 0.5,0 | 1,1 0.5,0 0.2,-0.6",
        'z' to "0,1 1,1 0,0 1,0",
        'A' to "0,0 0.5,1.6 1,0 | 0.2,0.6 0.8,0.6",
        'B' to "0,1.6 0,0 | 0,1.6 0.6,1.6 0.9,1.4 0.85,0.95 0.5,0.85 0.95,0.65 1,0.25 0.7,0 0,0",
        'C' to "1,1.4 0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.6,0 1,0.2",
        'Ç' to "1,1.4 0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.6,0 1,0.2 | $CENGEL",
        'D' to "0,1.6 0,0 | 0,1.6 0.5,1.6 0.9,1.3 1,0.8 0.9,0.3 0.5,0 0,0",
        'E' to "0,1.6 0,0 | 0,1.6 1,1.6 | 0,0.8 0.8,0.8 | 0,0 1,0",
        'F' to "0,1.6 0,0 | 0,1.6 1,1.6 | 0,0.8 0.8,0.8",
        'G' to "1,1.4 0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.6,0 1,0.25 1,0.7 0.6,0.7",
        'Ğ' to "1,1.4 0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.6,0 1,0.25 1,0.7 0.6,0.7 | 0.3,2 0.5,1.85 0.7,2",
        'H' to "0,1.6 0,0 | 1,1.6 1,0 | 0,0.8 1,0.8",
        'I' to "0.5,1.6 0.5,0",
        'İ' to "0.5,1.6 0.5,0 | 0.5,1.95 0.5,2",
        'J' to "0.8,1.6 0.8,0.3 0.6,0 0.2,0.05 0,0.3",
        'K' to "0,1.6 0,0 | 1,1.6 0.05,0.7 1,0",
        'L' to "0,1.6 0,0 1,0",
        'M' to "0,1.6 0,0 | 0,1.6 0.5,0.6 1,1.6 1,0",
        'N' to "0,1.6 0,0 | 0,1.6 1,0 1,1.6",
        'O' to O_BUYUK,
        'Ö' to "$O_BUYUK | $BUYUK_NOKTALAR",
        'P' to "0,1.6 0,0 | 0,1.6 0.6,1.6 0.95,1.4 0.95,0.95 0.6,0.75 0,0.75",
        'Q' to "$O_BUYUK | 0.6,0.3 1,-0.1",
        'R' to "0,1.6 0,0 | 0,1.6 0.6,1.6 0.95,1.4 0.95,0.95 0.6,0.75 0.1,0.75 1,0",
        'S' to "0.95,1.4 0.6,1.6 0.15,1.45 0.05,1.1 0.3,0.9 0.75,0.75 0.95,0.4 0.85,0.1 0.4,0 0,0.2",
        'Ş' to "0.95,1.4 0.6,1.6 0.15,1.45 0.05,1.1 0.3,0.9 0.75,0.75 0.95,0.4 0.85,0.1 0.4,0 0,0.2 | $CENGEL",
        'T' to "0,1.6 1,1.6 | 0.5,1.6 0.5,0",
        'U' to "0,1.6 0,0.4 0.2,0.05 0.5,0 0.8,0.05 1,0.4 1,1.6",
        'Ü' to "0,1.6 0,0.4 0.2,0.05 0.5,0 0.8,0.05 1,0.4 1,1.6 | $BUYUK_NOKTALAR",
        'V' to "0,1.6 0.5,0 1,1.6",
        'W' to "0,1.6 0.25,0 0.5,1.1 0.75,0 1,1.6",
        'X' to "0,1.6 1,0 | 1,1.6 0,0",
        'Y' to "0,1.6 0.5,0.8 | 1,1.6 0.5,0.8 0.5,0",
        'Z' to "0,1.6 1,1.6 0,0 1,0",
        '0' to O_BUYUK,
        '1' to "0.1,1.2 0.6,1.6 0.6,0",
        '2' to "0.05,1.25 0.3,1.55 0.7,1.6 0.95,1.35 0.9,1 0,0 1,0",
        '3' to "0.05,1.45 0.4,1.6 0.85,1.5 0.9,1.1 0.5,0.85 0.95,0.6 0.95,0.2 0.55,0 0,0.15",
        '4' to "0.6,1.6 0,0.5 1,0.5 | 0.8,1.1 0.8,0",
        '5' to "0.15,1.6 0.1,0.95 0.55,1 0.9,0.75 0.95,0.3 0.6,0 0.05,0.1 | 0.15,1.6 0.95,1.6",
        '6' to "0.85,1.55 0.45,1.6 0.1,1.2 0,0.6 0.15,0.1 0.5,0 0.9,0.2 0.95,0.6 0.6,0.85 0.2,0.7 0.02,0.5",
        '7' to "0,1.6 1,1.6 0.35,0",
        '8' to "0.9,1.4 0.5,1.6 0.1,1.4 0.15,1 0.5,0.85 0.9,0.6 0.95,0.2 0.5,0 0.05,0.2 0.1,0.6 0.5,0.85 0.85,1.05 0.9,1.4",
        '9' to "0.95,1.3 0.6,1.6 0.1,1.45 0,1.15 0.25,0.85 0.7,0.9 0.95,1.2 | 0.95,1.6 0.95,0",
    )

    /** Şablonun vuruşları: her vuruş [x, y] noktaları (x 0..1, y x yüksekliği cinsinden). */
    fun sablon(c: Char): List<List<DoubleArray>>? = SABLONLAR[c]?.split('|')?.map { v ->
        v.trim().split(' ').filter { it.isNotBlank() }.map { p -> p.split(',').let { doubleArrayOf(it[0].toDouble(), it[1].toDouble()) } }
    }

    // --- İskelet ---

    /** Mürekkep maskesi: koyu mürekkebin en koyusunun 2/5'i (en az 40) eşik. */
    internal fun maske(g: Glif): BooleanArray {
        var enKoyu = 0
        for (v in g.alfa) enKoyu = max(enKoyu, v.toInt() and 255)
        val esik = max(40, enKoyu * 2 / 5)
        return BooleanArray(g.en * g.boy) { (g.alfa[it].toInt() and 255) >= esik }
    }

    /** 3-4 pah uzaklık dönüşümü: mürekkep pikselinin en yakın boş piksele uzaklığı ×3. */
    internal fun uzaklik(m: BooleanArray, en: Int, boy: Int): IntArray {
        val buyuk = 1 shl 20
        val d = IntArray(en * boy) { if (m[it]) buyuk else 0 }
        fun al(x: Int, y: Int) = if (x < 0 || y < 0 || x >= en || y >= boy) 0 else d[y * en + x]
        for (y in 0 until boy) for (x in 0 until en) {
            val i = y * en + x
            if (d[i] == 0) continue
            d[i] = minOf(d[i], al(x - 1, y) + 3, al(x, y - 1) + 3, minOf(al(x - 1, y - 1) + 4, al(x + 1, y - 1) + 4))
        }
        for (y in boy - 1 downTo 0) for (x in en - 1 downTo 0) {
            val i = y * en + x
            if (d[i] == 0) continue
            d[i] = minOf(d[i], al(x + 1, y) + 3, al(x, y + 1) + 3, minOf(al(x + 1, y + 1) + 4, al(x - 1, y + 1) + 4))
        }
        return d
    }

    /** Zhang–Suen inceltmesi: tek piksellik iskelet. */
    internal fun incelt(m: BooleanArray, en: Int, boy: Int): BooleanArray {
        val s = m.copyOf()
        fun p(x: Int, y: Int) = x >= 0 && y >= 0 && x < en && y < boy && s[y * en + x]
        val sil = ArrayList<Int>()
        var degisti = true
        while (degisti) {
            degisti = false
            for (adim in 0..1) {
                sil.clear()
                for (y in 0 until boy) for (x in 0 until en) {
                    if (!s[y * en + x]) continue
                    // Komşular saat yönünde, kuzeyden: P2..P9.
                    val n = booleanArrayOf(p(x, y - 1), p(x + 1, y - 1), p(x + 1, y), p(x + 1, y + 1), p(x, y + 1), p(x - 1, y + 1), p(x - 1, y), p(x - 1, y - 1))
                    var b = 0
                    for (v in n) if (v) b++
                    if (b < 2 || b > 6) continue
                    var a = 0
                    for (k in 0 until 8) if (!n[k] && n[(k + 1) % 8]) a++
                    if (a != 1) continue
                    if (adim == 0) {
                        if (n[0] && n[2] && n[4]) continue
                        if (n[2] && n[4] && n[6]) continue
                    } else {
                        if (n[0] && n[2] && n[6]) continue
                        if (n[0] && n[4] && n[6]) continue
                    }
                    sil.add(y * en + x)
                }
                if (sil.isNotEmpty()) { degisti = true; for (i in sil) s[i] = false }
            }
        }
        return s
    }

    /**
     * İskelet komşuları: köşegen komşu, ancak ortak iki yan komşudan hiçbiri iskelette değilse sayılır (merdiven
     * biçimli çizgilerde sahte kavşak oluşmasın).
     */
    private fun komsular(s: BooleanArray, en: Int, boy: Int, i: Int): IntArray {
        val x = i % en; val y = i / en
        fun p(xx: Int, yy: Int) = xx >= 0 && yy >= 0 && xx < en && yy < boy && s[yy * en + xx]
        val l = ArrayList<Int>(8)
        for ((dx, dy) in YAN) if (p(x + dx, y + dy)) l.add((y + dy) * en + x + dx)
        for ((dx, dy) in KOSEGEN) if (p(x + dx, y + dy) && !p(x + dx, y) && !p(x, y + dy)) l.add((y + dy) * en + x + dx)
        return l.toIntArray()
    }

    private val YAN = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
    private val KOSEGEN = listOf(1 to -1, 1 to 1, -1 to 1, -1 to -1)

    /** İskelet kenarı: uçtan uca piksel dizisi; [dongu] ise başı ve sonu aynı yerdir (ör. "o"). */
    internal class Kenar(val pikseller: IntArray, val dongu: Boolean)

    /** İskeleti kenarlara böler; tek başına kalan pikseller (nokta) tek piksellik kenar olur. */
    internal fun kenarlar(s: BooleanArray, en: Int, boy: Int): List<Kenar> {
        val n = en * boy
        val derece = IntArray(n) { if (s[it]) komsular(s, en, boy, it).size else 0 }
        fun dugum(i: Int) = s[i] && derece[i] != 2
        val ziyaret = BooleanArray(n)
        val ciftler = HashSet<Long>()
        val sonuc = ArrayList<Kenar>()
        for (i in 0 until n) {
            if (!dugum(i)) continue
            val kn = komsular(s, en, boy, i)
            if (kn.isEmpty()) { sonuc.add(Kenar(intArrayOf(i), false)); continue }
            for (b in kn) {
                if (dugum(b)) {
                    // İki düğüm yan yana: kavşak kümesinin içi; kenar sayılmaz.
                    val a = min(i, b).toLong() * n + max(i, b)
                    if (derece[i] >= 3 && derece[b] >= 3) continue
                    if (!ciftler.add(a)) continue
                    sonuc.add(Kenar(intArrayOf(i, b), false)); continue
                }
                if (ziyaret[b]) continue
                val yol = arrayListOf(i, b)
                var onceki = i; var su = b
                while (!dugum(su)) {
                    ziyaret[su] = true
                    val sonraki = komsular(s, en, boy, su).firstOrNull { it != onceki && (!ziyaret[it] || dugum(it)) } ?: break
                    yol.add(sonraki); onceki = su; su = sonraki
                }
                sonuc.add(Kenar(yol.toIntArray(), yol.first() == yol.last()))
            }
        }
        // Düğümsüz kapalı halkalar.
        for (i in 0 until n) {
            if (!s[i] || ziyaret[i] || dugum(i)) continue
            val yol = arrayListOf(i)
            ziyaret[i] = true
            var onceki = -1; var su = i
            while (true) {
                val sonraki = komsular(s, en, boy, su).firstOrNull { it != onceki && !ziyaret[it] } ?: break
                ziyaret[sonraki] = true; yol.add(sonraki); onceki = su; su = sonraki
            }
            sonuc.add(Kenar(yol.toIntArray(), true))
        }
        return sonuc
    }

    /** Kavşaktan çıkan kısa çıkıntıları (kalem kenarının tırtığından doğan) iskeletten siler. */
    private fun budaGerekirse(s: BooleanArray, en: Int, boy: Int, d: IntArray): Boolean {
        val derece = IntArray(en * boy) { if (s[it]) komsular(s, en, boy, it).size else 0 }
        var sildi = false
        for (k in kenarlar(s, en, boy)) {
            val p = k.pikseller
            if (p.size < 2 || k.dongu) continue
            val a = p.first(); val b = p.last()
            val uc = if (derece[a] == 1 && derece[b] >= 3) a else if (derece[b] == 1 && derece[a] >= 3) b else continue
            val kavsak = if (uc == a) b else a
            val sinir = max(3.0, 1.5 * d[kavsak] / 3.0)
            if (p.size - 1 < sinir) {
                for (i in p) if (i != kavsak) s[i] = false
                sildi = true
            }
        }
        return sildi
    }

    // --- Sıra ---

    /** Harfin vuruşları, çizim sırasıyla. */
    fun cikar(g: Glif): List<Vurus> {
        val en = g.en; val boy = g.boy
        val m = maske(g)
        val d = uzaklik(m, en, boy)
        val s = incelt(m, en, boy)
        for (tur in 0 until 2) if (!budaGerekirse(s, en, boy, d)) break
        val kl = kenarlar(s, en, boy)
        if (kl.isEmpty()) return emptyList()
        val sab = sablon(g.karakter)
        val sirali = if (sab != null) sablonla(g, kl, sab) else kuralla(g, kl, en)
        // Ardışık kenarlar birbirine değiyorsa tek vuruş olur.
        val vuruslar = ArrayList<MutableList<Int>>()
        for (yol in sirali) {
            val son = vuruslar.lastOrNull()
            if (son != null && bitisik(son.last(), yol.first(), en, d)) {
                for (k in (if (son.last() == yol.first()) 1 else 0) until yol.size) son.add(yol[k])
            } else vuruslar.add(yol.toMutableList())
        }
        val ham = fazlalariAt(vuruslar.map { uzat(yumusat(it, en, d), m, en, boy) })
        return ayarla(ham, g, m)
    }

    /**
     * İncelme vuruş uçlarını kalem yarıçapı kadar kısaltır: uç, mürekkebin bittiği yere kadar uzatılır
     * (yuvarlak uç mürekkep kenarına otursun).
     */
    private fun uzat(v: Vurus, m: BooleanArray, en: Int, boy: Int): Vurus {
        val n = v.noktalar
        if (n.size < 2) return v
        fun ic(x: Float, y: Float): Boolean {
            val xi = kotlin.math.floor(x + 0.5f).toInt(); val yi = kotlin.math.floor(y + 0.5f).toInt()
            return xi in 0 until en && yi in 0 until boy && m[yi * en + xi]
        }
        fun uc(son: VurusNoktasi, ic2: VurusNoktasi): VurusNoktasi? {
            val dx = son.x - ic2.x; val dy = son.y - ic2.y
            val l = sqrt(dx * dx + dy * dy)
            if (l < 0.5f) return null
            val ux = dx / l; val uy = dy / l
            var t = 0f
            while (t < 3f * son.kalinlik + 2f && ic(son.x + ux * (t + 0.5f), son.y + uy * (t + 0.5f))) t += 0.5f
            val uzama = t - son.kalinlik / 2f
            return if (uzama <= 0.5f) null else VurusNoktasi(son.x + ux * uzama, son.y + uy * uzama, son.kalinlik)
        }
        val k = min(4, n.size - 1)
        val bas = uc(n.first(), n[k]); val son = uc(n.last(), n[n.size - 1 - k])
        val l = ArrayList<VurusNoktasi>(n.size + 2)
        if (bas != null) l.add(bas)
        l.addAll(n)
        if (son != null) l.add(son)
        return Vurus(l, v.koyuluk)
    }

    /**
     * Kalınlık ve koyuluk ayarı: vuruşlardan yeniden çizilen harfin mürekkep toplamı özgün harfinkine eşitlenir
     * (iskelet uzaklığı yumuşak kenarları ve kalem baskısını tam yakalamaz).
     */
    private fun ayarla(v: List<Vurus>, g: Glif, m: BooleanArray): List<Vurus> {
        if (v.isEmpty()) return v
        val degerler = ArrayList<Int>()
        var toplam = 0.0
        var toplamTam = 0L
        for (i in m.indices) { val a = g.alfa[i].toInt() and 255; toplamTam += a; if (m[i]) degerler.add(a) }
        toplam = toplamTam / 255.0
        degerler.sort()
        val koyu = if (degerler.isEmpty()) 1f else (degerler[(degerler.size * 9) / 10].toFloat() / 255f).coerceIn(0.2f, 1f)
        fun ciz(delta: Float) = v.map { vr -> Vurus(vr.noktalar.map { VurusNoktasi(it.x, it.y, max(0.8f, it.kalinlik + delta)) }, koyu) }
        // Mürekkep toplamı tam sayı (1/1024) olarak: iki tarafta aynı karar.
        fun murekkep(delta: Float): Double { var t = 0L; for (a in VektorCizim.rasterle(ciz(delta), g.en, g.boy)) t += kotlin.math.floor(a * 1024f + 0.5f).toLong(); return t / 1024.0 }
        var lo = -1.5f; var hi = 4f
        if (murekkep(lo) >= toplam) return ciz(lo)
        if (murekkep(hi) <= toplam) return ciz(hi)
        for (k in 0 until 12) { val o = (lo + hi) / 2f; if (murekkep(o) < toplam) lo = o else hi = o }
        return ciz((lo + hi) / 2f)
    }

    private fun bitisik(a: Int, b: Int, en: Int, d: IntArray): Boolean {
        val dx = a % en - b % en; val dy = a / en - b / en
        val sinir = max(2.0, 0.6 * max(d[a], d[b]) / 3.0)
        return uz(dx.toDouble(), dy.toDouble()) <= sinir
    }

    private fun parcaUzakligi(px: Double, py: Double, a: DoubleArray, b: DoubleArray): Double {
        val vx = b[0] - a[0]; val vy = b[1] - a[1]
        val l2 = vx * vx + vy * vy
        val t = if (l2 <= 0.0) 0.0 else (((px - a[0]) * vx + (py - a[1]) * vy) / l2).coerceIn(0.0, 1.0)
        return uz(px - (a[0] + t * vx), py - (a[1] + t * vy))
    }

    /**
     * Sivri köşelerde inceltme bazen iki çizginin arasında kısa, fazladan bir kol bırakır; mürekkebi zaten başka
     * vuruşların örttüğü kısa vuruşlar atılır (çizimde sonradan beliren gereksiz bir çizgi olmasın).
     */
    private fun fazlalariAt(v: List<Vurus>): List<Vurus> {
        val kalan = v.toMutableList()
        var i = 0
        while (i < kalan.size) {
            val a = kalan[i]
            val w = a.noktalar.map { it.kalinlik }.sorted().let { it[it.size / 2] }
            if (kalan.size > 1 && a.noktalar.size <= 4 * w + 4) {
                var ortulen = 0
                for (p in a.noktalar) {
                    var ortuldu = false
                    for ((j, b) in kalan.withIndex()) {
                        if (j == i) continue
                        for (q in b.noktalar) if (uz((p.x - q.x).toDouble(), (p.y - q.y).toDouble()) <= 0.6 * q.kalinlik + 1.0) { ortuldu = true; break }
                        if (ortuldu) break
                    }
                    if (ortuldu) ortulen++
                }
                if (ortulen >= 0.9 * a.noktalar.size) { kalan.removeAt(i); continue }
            }
            i++
        }
        return kalan
    }

    /** Piksel dizisini yumuşatılmış noktalara çevirir; kalınlık uzaklık dönüşümünden. */
    private fun yumusat(yol: List<Int>, en: Int, d: IntArray): Vurus {
        val n = yol.size
        val x = DoubleArray(n) { (yol[it] % en).toDouble() }
        val y = DoubleArray(n) { (yol[it] / en).toDouble() }
        val w = DoubleArray(n) { kalinlik(d[yol[it]]) }
        fun ort(a: DoubleArray, i: Int): Double {
            if (i == 0 || i == n - 1) return a[i]
            val r = min(1, min(i, n - 1 - i))
            var t = 0.0
            for (k in i - r..i + r) t += a[k]
            return t / (2 * r + 1)
        }
        return Vurus(List(n) { VurusNoktasi(ort(x, it).toFloat(), ort(y, it).toFloat(), ort(w, it).toFloat()) })
    }

    /** İskelet pikselindeki uzaklıktan kalem kalınlığı (piksel). */
    internal fun kalinlik(d3: Int): Double = max(1.0, 2.0 * d3 / 3.0 - 1.0)

    /** Şablonla sıralama: her kenar en yakın şablon vuruşuna atanır, o vuruşun yönünde dizilir. */
    private fun sablonla(g: Glif, kl: List<Kenar>, sab: List<List<DoubleArray>>): List<List<Int>> {
        val en = g.en
        val ar = g.murekkepAraligi
        val x0 = ar.first.toDouble(); val gen = max(1, ar.last - ar.first).toDouble()
        val xh = g.xYukseklik.toDouble(); val taban = g.tabanY.toDouble()
        // Şablon vuruşları glif pikseline. Yazı eğik olabilir: şablon -0,4..0,4 yatıklıkla kaydırılır, iskelet
        // piksellerine uzaklık toplamı en küçük olan seçilir (en sol ve en sağ yine mürekkebin uçlarına oturur).
        fun yerlestir(e: Double): List<List<DoubleArray>> {
            var a = Double.MAX_VALUE; var b = -Double.MAX_VALUE
            for (v in sab) for (q in v) { val xx = q[0] * gen + e * q[1] * xh; a = min(a, xx); b = max(b, xx) }
            val o = if (b - a > 1e-9) gen / (b - a) else 1.0
            return sab.map { v -> v.map { doubleArrayOf(x0 + (it[0] * gen + e * it[1] * xh - a) * o, taban - it[1] * xh) } }
        }
        fun maliyet(vs: List<List<DoubleArray>>): Double {
            var t = 0.0
            for (k in kl) for ((j, i) in k.pikseller.withIndex()) {
                if (j % 2 == 1) continue
                val px = (i % en).toDouble(); val py = (i / en).toDouble()
                var enIyi = Double.MAX_VALUE
                for (v in vs) {
                    if (v.size == 1) { enIyi = min(enIyi, uz(px - v[0][0], py - v[0][1])); continue }
                    for (q in 1 until v.size) enIyi = min(enIyi, parcaUzakligi(px, py, v[q - 1], v[q]))
                }
                t += enIyi
            }
            return t
        }
        var vuruslar = yerlestir(0.0)
        var enIyiM = maliyet(vuruslar)
        for (k in 1..8) for (isaret in intArrayOf(1, -1)) {
            val aday = yerlestir(isaret * 0.05 * k)
            val m = maliyet(aday)
            if (m < enIyiM) { enIyiM = m; vuruslar = aday }
        }
        val boylar = vuruslar.map { v -> var t = 0.0; for (k in 1 until v.size) t += uz(v[k][0] - v[k - 1][0], v[k][1] - v[k - 1][1]); t }
        /** Noktanın vuruşa uzaklığı ve vuruş üstündeki yeri (0..1). */
        fun izdus(v: Int, px: Double, py: Double): DoubleArray {
            val p = vuruslar[v]
            if (p.size == 1 || boylar[v] <= 0.0) return doubleArrayOf(uz(px - p[0][0], py - p[0][1]), 0.0)
            var enIyi = Double.MAX_VALUE; var yer = 0.0; var gecen = 0.0
            for (k in 1 until p.size) {
                val ax = p[k - 1][0]; val ay = p[k - 1][1]; val bx = p[k][0]; val by = p[k][1]
                val vx = bx - ax; val vy = by - ay
                val l2 = vx * vx + vy * vy
                val t = if (l2 <= 0.0) 0.0 else (((px - ax) * vx + (py - ay) * vy) / l2).coerceIn(0.0, 1.0)
                val dd = uz(px - (ax + t * vx), py - (ay + t * vy))
                val l = sqrt(l2)
                if (dd < enIyi) { enIyi = dd; yer = (gecen + t * l) / boylar[v] }
                gecen += l
            }
            return doubleArrayOf(enIyi, yer)
        }
        class Sirali(val vurus: Int, val bas: Double, val yol: List<Int>)
        val liste = ArrayList<Sirali>()
        val sv = vuruslar.size
        for (k in kl) {
            var p = k.pikseller.toList()
            // Her pikselin en yakın şablon vuruşu ve o vuruştaki yeri.
            fun etiketle(q: List<Int>): Pair<IntArray, Array<DoubleArray>> {
                val iz = Array(q.size) { i -> DoubleArray(2 * sv).also { r -> for (v in 0 until sv) { val z = izdus(v, (q[i] % en).toDouble(), (q[i] / en).toDouble()); r[2 * v] = z[0]; r[2 * v + 1] = z[1] } } }
                // Etiket: ±3 piksellik pencerede uzaklık toplamı en küçük vuruş (tırtık kararsızlığı olmasın).
                val et = IntArray(q.size) { i ->
                    var enIyi = 0; var enIyiT = Double.MAX_VALUE
                    for (v in 0 until sv) {
                        var t = 0.0
                        for (j in max(0, i - 3)..min(q.size - 1, i + 3)) t += iz[j][2 * v]
                        if (t < enIyiT) { enIyiT = t; enIyi = v }
                    }
                    enIyi
                }
                return et to iz
            }
            if (k.dongu && p.size > 3 && p.first() != p.last()) {
                // Düğümsüz halka: şablonda en başa gelen pikselden başlat.
                val (et, iz) = etiketle(p)
                var bas = 0
                for (i in p.indices) if (et[i] < et[bas] || (et[i] == et[bas] && iz[i][2 * et[i] + 1] < iz[bas][2 * et[bas] + 1])) bas = i
                p = p.drop(bas) + p.take(bas)
            }
            val (et, iz) = etiketle(p)
            // Aynı etiketli ardışık pikseller bir parça; kısa parçalar komşusuna katılır.
            val parcalar = ArrayList<IntArray>() // [bas, son(dahil), etiket]
            var b = 0
            for (i in 1..p.size) if (i == p.size || et[i] != et[b]) { parcalar.add(intArrayOf(b, i - 1, et[b])); b = i }
            val kisa = 4
            var degisti = true
            while (degisti && parcalar.size > 1) {
                degisti = false
                for (j in parcalar.indices) {
                    val r = parcalar[j]
                    if (r[1] - r[0] + 1 >= kisa) continue
                    val komsu = if (j == 0) 1 else if (j == parcalar.size - 1) j - 1 else if (parcalar[j - 1][1] - parcalar[j - 1][0] >= parcalar[j + 1][1] - parcalar[j + 1][0]) j - 1 else j + 1
                    val kr = parcalar[komsu]
                    parcalar[komsu] = intArrayOf(min(kr[0], r[0]), max(kr[1], r[1]), kr[2])
                    parcalar.removeAt(j); degisti = true; break
                }
                // Aynı etiketli komşuları birleştir.
                var j = 1
                while (j < parcalar.size) {
                    if (parcalar[j][2] == parcalar[j - 1][2]) { parcalar[j - 1] = intArrayOf(parcalar[j - 1][0], parcalar[j][1], parcalar[j][2]); parcalar.removeAt(j) } else j++
                }
            }
            for (r in parcalar) {
                val v = r[2]
                // Parçalar birbirine bir piksel bindirilir: vuruşlar kopmadan bağlansın.
                val a0 = max(0, r[0] - 1); val a1 = r[1]
                var yol = p.subList(a0, a1 + 1).toList()
                var yy = (a0..a1).map { iz[it][2 * v + 1] }
                if (yol.size >= 2) {
                    val u = max(1, yol.size / 3)
                    if (yy.take(u).average() > yy.takeLast(u).average()) { yol = yol.reversed(); yy = yy.reversed() }
                }
                liste.add(Sirali(v, yy.first(), yol))
            }
        }
        liste.sortWith(compareBy<Sirali> { it.vurus }.thenBy { it.bas })
        return liste.map { it.yol }
    }

    /**
     * Şablonsuz sıralama: bağlı parçalar soldan sağa; her parçada en üst-soldaki uçtan başlanır, kavşakta en az
     * dönen kenarla sürülür, dönüş 100°'yi geçerse kalem kaldırılır.
     */
    private fun kuralla(g: Glif, kl: List<Kenar>, en: Int): List<List<Int>> {
        val kullanildi = BooleanArray(kl.size)
        val sonuc = ArrayList<List<Int>>()
        fun x(i: Int) = (i % en).toDouble()
        fun y(i: Int) = (i / en).toDouble()
        fun puan(i: Int) = y(i) + 0.5 * x(i)
        fun yon(yol: List<Int>, sondan: Boolean): Double {
            val k = min(yol.size - 1, 4)
            return if (sondan) atan2(y(yol.last()) - y(yol[yol.size - 1 - k]), x(yol.last()) - x(yol[yol.size - 1 - k]))
            else atan2(y(yol[k]) - y(yol.first()), x(yol[k]) - x(yol.first()))
        }
        while (true) {
            // Başlangıç: kullanılmamış kenarların uçlarından en sol-üstteki (önce en soldaki parça).
            var secK = -1; var secTers = false; var secP = Double.MAX_VALUE
            for ((k, e) in kl.withIndex()) {
                if (kullanildi[k]) continue
                val p = e.pikseller
                val minX = p.minOf { x(it) }
                for (ters in listOf(false, true)) {
                    val bas = if (ters) p.last() else p.first()
                    val v = minX * 4 + puan(bas)
                    if (v < secP) { secP = v; secK = k; secTers = ters }
                }
            }
            if (secK < 0) break
            var yol = kl[secK].pikseller.toList().let { if (secTers) it.reversed() else it }
            kullanildi[secK] = true
            val vurus = ArrayList(yol)
            while (true) {
                val uc = vurus.last()
                val gelen = yon(vurus, true)
                var enIyi = -1; var enIyiTers = false; var enIyiAci = Double.MAX_VALUE
                for ((k, e) in kl.withIndex()) {
                    if (kullanildi[k]) continue
                    val p = e.pikseller
                    for (ters in listOf(false, true)) {
                        val bas = if (ters) p.last() else p.first()
                        if (abs(x(bas) - x(uc)) > 1.5 || abs(y(bas) - y(uc)) > 1.5) continue
                        val q = if (ters) p.reversed() else p.toList()
                        if (q.size < 2) continue
                        var fark = abs(yon(q, false) - gelen)
                        if (fark > Math.PI) fark = 2 * Math.PI - fark
                        if (fark < enIyiAci) { enIyiAci = fark; enIyi = k; enIyiTers = ters }
                    }
                }
                if (enIyi < 0 || enIyiAci > Math.toRadians(100.0)) break
                kullanildi[enIyi] = true
                yol = kl[enIyi].pikseller.toList().let { if (enIyiTers) it.reversed() else it }
                vurus.addAll(yol.drop(1))
            }
            sonuc.add(vurus)
        }
        return sonuc
    }
}
