package kalem.cekirdek

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Fotoğrafın ayrıştırmaya uygun olup olmadığını ve kâğıdın bulunup bulunmadığını anlatır. */
class FotografRaporu(
    val en: Int,
    val boy: Int,
    /** Ortalama parlaklık, 0–255. */
    val parlaklik: Int,
    /** En açık %2 ile en koyu %2 arasındaki fark, 0–255. */
    val karsitlik: Int,
    /** Kâğıt kenarları bulunup perspektif düzeltildiyse true. */
    val kagitKesildi: Boolean,
    /** Doluysa fotoğraf kullanılamaz; kullanıcıya gösterilecek açıklama. */
    val hata: String?,
) {
    val ozet: String
        get() = "Fotoğraf ${en}×$boy, parlaklık $parlaklik/255, karşıtlık $karsitlik/255" +
            if (kagitKesildi) ", kâğıt bulundu ve düzeltildi." else "."
}

class HazirFotograf(val goruntu: GriGoruntu, val rapor: FotografRaporu)

/**
 * Telefon fotoğrafını ayrıştırmadan önce hazırlar:
 * 1. Karanlık, boş ya da düz renk fotoğrafı reddeder (siyah görüntüyle devam edilmez).
 * 2. Kâğıt arka plandan ayrışıyorsa dört köşesini bulur, perspektifi düzeltip yalnızca kâğıdı bırakır.
 */
object Fotograf {

    private const val OLCUM_UZUN_KENAR = 480

    fun hazirla(en: Int, boy: Int, argb: IntArray, uzunKenar: Int = 2400): HazirFotograf =
        hazirla(GriGoruntu.argbden(en, boy, argb), uzunKenar)

    fun hazirla(giris: GriGoruntu, uzunKenar: Int = 2400): HazirFotograf {
        val (kucuk, olcek) = Islem.kucult(giris, OLCUM_UZUN_KENAR)
        val sirali = kucuk.v.copyOf().also { it.sort() }
        val ort = kucuk.v.average().toFloat()
        val acik = sirali[(sirali.size * 0.98f).toInt().coerceAtMost(sirali.size - 1)]
        val koyu = sirali[(sirali.size * 0.02f).toInt()]
        val parlaklik = (ort * 255).roundToInt()
        val karsitlik = ((acik - koyu) * 255).roundToInt()

        val hata = when {
            acik < 0.16f ->
                "Fotoğraf neredeyse tamamen siyah geldi (parlaklık $parlaklik/255). Kamera görüntüyü kaydetmemiş ya da " +
                    "ortam çok karanlık olabilir. Kâğıdı lamba altında yeniden çek ya da galeriden seç."
            karsitlik < 20 ->
                "Fotoğrafta ayrıntı yok, tek renk görünüyor (karşıtlık $karsitlik/255). Kâğıdı yakından ve net çek."
            else -> null
        }
        if (hata != null) {
            return HazirFotograf(giris, FotografRaporu(giris.en, giris.boy, parlaklik, karsitlik, false, hata))
        }

        val kose = kagitKoseleri(kucuk)
        val sonuc = if (kose != null) {
            val tam = kose.map { (x, y) -> (x + 0.5f) / olcek - 0.5f to (y + 0.5f) / olcek - 0.5f }
            duzelt(giris, tam, uzunKenar)
        } else {
            Islem.kucult(giris, uzunKenar).first
        }
        return HazirFotograf(sonuc, FotografRaporu(giris.en, giris.boy, parlaklik, karsitlik, kose != null, null))
    }

    /**
     * Arka plandan açık renkli, büyük ve dörtgene yakın bir bölge (kâğıt) arar.
     * Sıra: sol üst, sağ üst, sağ alt, sol alt. Kâğıt bulunamazsa ya da zaten kareyi dolduruyorsa null.
     */
    internal fun kagitKoseleri(g: GriGoruntu): List<Pair<Float, Float>>? {
        val en = g.en
        val boy = g.boy
        val yumusak = Islem.kutuBulanik(g, max(2, max(en, boy) / 120))
        val esik = otsu(yumusak.v)
        val acik = BooleanArray(en * boy) { yumusak.v[it] > esik }
        val harita = Bilesenler.bul(acik, en, boy)
        val enBuyuk = harita.bilesenler.maxByOrNull { it.alan } ?: return null
        val oran = enBuyuk.alan.toFloat() / (en * boy)
        if (oran < 0.12f) return null
        // Yalnızca kâğıdın dört köşesi de karede görünüyorsa perspektif düzeltilir. Kâğıt karenin bir kenarına
        // değiyorsa (kesik çekilmiş, üstünde kablo ya da el var, ekranı dolduruyor) köşeler güvenilmezdir:
        // yanlış köşeyle düzeltmek satırları eğip bükeceği için hiç dokunulmaz.
        val pay = max(2, max(en, boy) / 100)
        val kenaraDegen = listOf(enBuyuk.x0 <= pay, enBuyuk.y0 <= pay, enBuyuk.x1 >= en - 1 - pay, enBuyuk.y1 >= boy - 1 - pay).count { it }
        if (kenaraDegen > 0) return null
        // Karşıtlık: kâğıt çevresinden belirgin açık değilse kesme.
        var icTop = 0.0; var icSay = 0; var disTop = 0.0; var disSay = 0
        for (i in 0 until en * boy) {
            if (harita.etiket[i] == enBuyuk.etiket) { icTop += yumusak.v[i]; icSay++ } else { disTop += yumusak.v[i]; disSay++ }
        }
        if (disSay == 0 || icTop / icSay - disTop / disSay < 0.12) return null

        var sx = 0 to 0; var sxV = Int.MAX_VALUE  // x+y en küçük: sol üst
        var su = 0 to 0; var suV = Int.MIN_VALUE  // x-y en büyük: sağ üst
        var sa = 0 to 0; var saV = Int.MIN_VALUE  // x+y en büyük: sağ alt
        var sl = 0 to 0; var slV = Int.MAX_VALUE  // x-y en küçük: sol alt
        for (y in 0 until boy) for (x in 0 until en) {
            if (harita.etiket[y * en + x] != enBuyuk.etiket) continue
            val t = x + y
            val f = x - y
            if (t < sxV) { sxV = t; sx = x to y }
            if (t > saV) { saV = t; sa = x to y }
            if (f > suV) { suV = f; su = x to y }
            if (f < slV) { slV = f; sl = x to y }
        }
        val k = listOf(sx, su, sa, sl).map { (x, y) -> x.toFloat() to y.toFloat() }
        val dortgenAlan = alan(k)
        // Bölge dörtgene benzemiyorsa (ör. kâğıdın bir kısmı gölgede) kesme.
        if (dortgenAlan < enBuyuk.alan * 0.9f || dortgenAlan > enBuyuk.alan * 1.15f) return null
        val ust = mesafe(k[0], k[1]); val alt = mesafe(k[3], k[2])
        val sol = mesafe(k[0], k[3]); val sag = mesafe(k[1], k[2])
        if (min(ust, alt) < en * 0.2f || min(sol, sag) < boy * 0.2f) return null
        return k
    }

    /** Dörtgeni dikdörtgene açar. Kenarlardan %1.5 içeri girer, kâğıt kenarının gölgesi kalmasın. */
    internal fun duzelt(g: GriGoruntu, k: List<Pair<Float, Float>>, uzunKenar: Int): GriGoruntu {
        val genislik = (mesafe(k[0], k[1]) + mesafe(k[3], k[2])) / 2f
        val yukseklik = (mesafe(k[0], k[3]) + mesafe(k[1], k[2])) / 2f
        val o = min(1f, uzunKenar / max(genislik, yukseklik))
        val yen = max(16, (genislik * o).roundToInt())
        val yboy = max(16, (yukseklik * o).roundToInt())
        val pay = 0.015f
        val h = homografi(
            listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f),
            k,
        )
        // Küçültürken örtüşme olmasın diye kaynak önce yaklaşık hedef çözünürlüğe indirilir.
        val oran = min(1f, max(yen, yboy) / max(genislik, yukseklik))
        val (kaynak, ks) = if (oran < 0.7f) Islem.kucult(g, max(16, (max(g.en, g.boy) * oran * 1.4f).roundToInt())) else g to 1f
        val c = GriGoruntu(yen, yboy)
        for (y in 0 until yboy) {
            val v = pay + (1 - 2 * pay) * (y + 0.5f) / yboy
            for (x in 0 until yen) {
                val u = pay + (1 - 2 * pay) * (x + 0.5f) / yen
                val w = h[6] * u + h[7] * v + 1f
                val px = (h[0] * u + h[1] * v + h[2]) / w
                val py = (h[3] * u + h[4] * v + h[5]) / w
                c.v[y * yen + x] = kaynak.ornekle((px + 0.5f) * ks - 0.5f, (py + 0.5f) * ks - 0.5f, 1f)
            }
        }
        return c
    }

    /** Birim kareden dörtgene 3×3 dönüşüm (h8 = 1). */
    internal fun homografi(kaynak: List<Pair<Float, Float>>, hedef: List<Pair<Float, Float>>): FloatArray {
        val a = Array(8) { DoubleArray(9) }
        for (i in 0 until 4) {
            val (x, y) = kaynak[i]
            val (u, v) = hedef[i]
            a[2 * i] = doubleArrayOf(x.toDouble(), y.toDouble(), 1.0, 0.0, 0.0, 0.0, (-u * x).toDouble(), (-u * y).toDouble(), u.toDouble())
            a[2 * i + 1] = doubleArrayOf(0.0, 0.0, 0.0, x.toDouble(), y.toDouble(), 1.0, (-v * x).toDouble(), (-v * y).toDouble(), v.toDouble())
        }
        for (c in 0 until 8) {
            var p = c
            for (r in c + 1 until 8) if (abs(a[r][c]) > abs(a[p][c])) p = r
            val t = a[c]; a[c] = a[p]; a[p] = t
            val d = a[c][c]
            require(abs(d) > 1e-12) { "Dörtgen bozuk" }
            for (j in c until 9) a[c][j] /= d
            for (r in 0 until 8) if (r != c) {
                val f = a[r][c]
                if (f != 0.0) for (j in c until 9) a[r][j] -= f * a[c][j]
            }
        }
        return FloatArray(8) { a[it][8].toFloat() }
    }

    internal fun otsu(v: FloatArray): Float {
        val hist = IntArray(256)
        for (d in v) hist[(d * 255).roundToInt().coerceIn(0, 255)]++
        val n = v.size.toDouble()
        var toplam = 0.0
        for (i in 0..255) toplam += i * hist[i].toDouble()
        var arka = 0.0; var arkaToplam = 0.0
        var enIyi = 0.0; var esik = 128
        for (i in 0..255) {
            arka += hist[i]
            if (arka == 0.0) continue
            val on = n - arka
            if (on == 0.0) break
            arkaToplam += i * hist[i].toDouble()
            val m0 = arkaToplam / arka
            val m1 = (toplam - arkaToplam) / on
            val ara = arka * on * (m0 - m1) * (m0 - m1)
            if (ara > enIyi) { enIyi = ara; esik = i }
        }
        return (esik + 0.5f) / 255f
    }

    private fun mesafe(a: Pair<Float, Float>, b: Pair<Float, Float>) = hypot(a.first - b.first, a.second - b.second)

    private fun alan(k: List<Pair<Float, Float>>): Float {
        var s = 0f
        for (i in k.indices) {
            val (x1, y1) = k[i]
            val (x2, y2) = k[(i + 1) % k.size]
            s += x1 * y2 - x2 * y1
        }
        return abs(s) / 2f
    }
}
