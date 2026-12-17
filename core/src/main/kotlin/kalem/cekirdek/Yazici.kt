package kalem.cekirdek

import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class Kagit { DUZ, CIZGILI }

class YaziAyari(
    val sayfaEni: Int = 1600,
    /** Küçük harf yüksekliği, piksel. */
    val xYukseklik: Float = 30f,
    val murekkep: Int = MAVI,
    val kagit: Kagit = Kagit.DUZ,
    /** 0 = makine gibi düzgün, 1 = doğal, 2 = dağınık. */
    val dogallik: Float = 1f,
    /** Harfler arası boşluk, x yüksekliği cinsinden. */
    val harfAraligi: Float = 0.16f,
    val kelimeAraligi: Float = 0.8f,
    val satirAraligi: Float = 3.4f,
    val tohum: Long = 1L,
    /** Görünmez damga. Varsayılan açık; kullanıcı ayardan kapatabilir (docs/KARARLAR.md K-14). */
    val damga: Boolean = true,
    /**
     * Profilde öğrenilmiş yazma davranışı (V2) varsa aralık, taban oynaması, satır eğimi ve satır aralığı
     * oradan alınır; [harfAraligi], [kelimeAraligi], [satirAraligi] yalnızca öğrenilemeyenler için kullanılır.
     */
    val stilKullan: Boolean = true,
    /**
     * Bir harfin kardeşlerinden açıkça ayrılan (parçası eksik, boyu ya da tabanı çok farklı) yazılışları
     * kullanılmaz (V2.1, docs/KARARLAR.md K-18). Kapalıyken profildeki tüm yazılışlar kullanılır.
     */
    val enIyiYazilislar: Boolean = true,
) {
    companion object {
        const val MAVI = 0xFF1F3A8A.toInt()
        const val SIYAH = 0xFF202124.toInt()
    }
}

class YaziSonucu(
    val goruntu: RenkliGoruntu,
    /** Profilde hiç bulunmayan, boş bırakılan karakterler. */
    val eksikler: Set<Char>,
    /** Profilde olmadığı için benzeriyle değiştirilen karakterler (ör. Ğ yerine G). */
    val yedekler: Set<Char>,
    /** Sayfadaki her satırın metni (satır kaydırmadan sonra). Ölçümde yeniden ayrıştırma için. */
    val satirMetinleri: List<String>,
)

/**
 * Harf bankasıyla yeni metin yazar.
 *
 * Doğallık için: her harfte rastgele bir yazılış seçilir (aynı harf art arda aynı
 * yazılışla gelmez), küçük ölçek, eğim ve taban kaymaları eklenir, satırlar hafifçe
 * eğilir, mürekkep baskısı harften harfe değişir.
 */
object Yazici {
    private const val KAGIT_RENGI = 0xFFF8F6F0.toInt()
    private const val CIZGI_RENGI = 0xFFB9CBE6.toInt()
    private const val KENAR_CIZGI_RENGI = 0xFFE9A3A3.toInt()

    private val YEDEK: Map<Char, Char> = mapOf(
        'ç' to 'c', 'ğ' to 'g', 'ö' to 'o', 'ş' to 's', 'ü' to 'u', 'ı' to 'i',
        'Ç' to 'C', 'Ğ' to 'G', 'Ö' to 'O', 'Ş' to 'S', 'Ü' to 'U', 'İ' to 'I',
        'â' to 'a', 'î' to 'i', 'û' to 'u', 'Â' to 'A', 'Î' to 'İ', 'Û' to 'U',
        '"' to '\'', '’' to '\'', '‘' to '\'', '“' to '\'', '”' to '\'', '–' to '-', '—' to '-',
    )

    private class Yerlesim(val glif: Glif?, val c: Char, val olcek: Float, val aci: Float, val dy: Float, val baski: Float, var ilerleme: Float, val solBosluk: Float, val bosluk: Float = 0f)

    fun yaz(banka: HarfBankasi, metin: String, ayar: YaziAyari = YaziAyari()): YaziSonucu {
        val rnd = Random(ayar.tohum)
        val d = ayar.dogallik.coerceIn(0f, 2f)
        val xh = ayar.xYukseklik
        val kenar = 2.6f * xh
        val st = if (ayar.stilKullan) banka.stil else null
        val harfOgrenildi = st != null && st.harfAraligiVar
        val kelimeOgrenildi = st != null && st.kelimeBoslukSayisi >= 8
        val kelimeAraligi = if (kelimeOgrenildi) st!!.kelimeAraligi.coerceIn(0.4f, 2.5f) else ayar.kelimeAraligi
        val satirYuk = (st?.satirAraligi ?: ayar.satirAraligi) * xh
        val kullanilabilir = ayar.sayfaEni - 2 * kenar
        val eksik = LinkedHashSet<Char>()
        val glifler: Map<Char, List<Glif>> = if (ayar.enIyiYazilislar) Kalite.kullanilacaklar(banka) else banka.glifler
        val yedek = LinkedHashSet<Char>()
        val sonSecim = HashMap<Char, Int>()

        fun gauss(): Float {
            // Box–Muller; uçları kırpılmış.
            val u = rnd.nextDouble(1e-9, 1.0)
            val v = rnd.nextDouble()
            return (sqrt(-2 * kotlin.math.ln(u)) * cos(2 * Math.PI * v)).toFloat().coerceIn(-2.5f, 2.5f)
        }

        fun glifSec(c: Char): Pair<Glif?, Float> {
            var liste = glifler[c]
            var ekOlcek = 1f
            if (liste.isNullOrEmpty()) {
                val y = YEDEK[c]
                if (y != null && !glifler[y].isNullOrEmpty()) {
                    liste = glifler[y]; yedek.add(c)
                } else if (c.isLetter() && c.isUpperCase() && !glifler[c.lowercaseChar()].isNullOrEmpty()) {
                    liste = glifler[c.lowercaseChar()]; ekOlcek = 1.35f; yedek.add(c)
                } else if (c == 'İ' && !glifler['i'].isNullOrEmpty()) {
                    liste = glifler['i']; ekOlcek = 1.35f; yedek.add(c)
                } else if (c.isLetter() && c.isLowerCase() && !glifler[c.uppercaseChar()].isNullOrEmpty()) {
                    liste = glifler[c.uppercaseChar()]; ekOlcek = 0.75f; yedek.add(c)
                } else {
                    eksik.add(c); return null to 1f
                }
            }
            val l = liste!!
            var k = rnd.nextInt(l.size)
            if (l.size > 1 && sonSecim[c] == k) k = (k + 1 + rnd.nextInt(l.size - 1)) % l.size
            sonSecim[c] = k
            return l[k] to ekOlcek
        }

        fun yerlestir(c: Char): Yerlesim {
            val (g, ek) = glifSec(c)
            if (g == null) return Yerlesim(null, c, 1f, 0f, 0f, 1f, 0.55f * xh, 0f)
            // Stil varsa: harfin her yazılışı zaten kendi eğimini ve boyunu taşır, yapay oynama azaltılır;
            // taban oynaması ölçülen değerden gelir.
            val olcek = xh / g.xYukseklik * ek * (1f + (if (st != null) 0.02f else 0.035f) * d * gauss())
            val aci = (if (st != null) 0.5f else 1.3f) * d * gauss()
            val dy = (st?.tabanSapma ?: 0.05f) * d * xh * gauss()
            val baski = (0.93f + 0.05f * d * gauss()).coerceIn(0.75f, 1f)
            val mk = if (st != null) g.koyuAralik else g.murekkepAraligi
            val genislik = (mk.last - mk.first + 1) * olcek
            val bosluk = if (harfOgrenildi) {
                max(0f, st!!.harfAraligi + st.harfAraligiSapma * d * gauss()) * xh
            } else (ayar.harfAraligi + 0.045f * d * gauss()) * xh
            return Yerlesim(g, c, olcek, aci, dy, baski, genislik + bosluk, mk.first * olcek, bosluk)
        }

        // --- Satırlara böl ---
        val satirlar = ArrayList<List<List<Yerlesim>>>() // satır -> kelimeler -> harfler
        for (paragraf in metin.replace("\r", "").split('\n')) {
            val kelimeler = paragraf.split(' ', '\t').filter { it.isNotEmpty() }
            var satir = ArrayList<List<Yerlesim>>()
            var gen = 0f
            for (k in kelimeler) {
                val y = k.map { yerlestir(it) }
                if (harfOgrenildi) for (i in 0 until y.size - 1) {
                    // Harfe özgü boşluk: önceki harfin sağı ve sonrakinin solu.
                    val a = st!!.sag[y[i].c] ?: 0f
                    val b = st.sol[y[i + 1].c] ?: 0f
                    y[i].ilerleme += max(a + b, -0.15f) * xh
                }
                // Öğrenilmiş kelime aralığı mürekkepten mürekkebe ölçülür: kelimenin son harfinden sonra harf
                // aralığı eklenmez.
                if (kelimeOgrenildi && y.isNotEmpty()) y.last().ilerleme -= y.last().bosluk
                val kg = y.sumOf { it.ilerleme.toDouble() }.toFloat()
                val ek = if (satir.isEmpty()) kg else kg + kelimeAraligi * xh
                if (satir.isNotEmpty() && gen + ek > kullanilabilir) {
                    satirlar.add(satir); satir = ArrayList(); gen = 0f
                    satir.add(y); gen = kg
                } else {
                    satir.add(y); gen += ek
                }
            }
            satirlar.add(satir)
        }

        val boy = ceil(3.2f * xh + satirlar.size * satirYuk + 1.5f * xh).toInt().coerceAtLeast((4 * xh).toInt())
        val en = ayar.sayfaEni
        val g = RenkliGoruntu(en, boy)
        kagitCiz(g, ayar, rnd, satirYuk, 3.2f * xh + 0.9f * xh, kenar)

        val mr = (ayar.murekkep shr 16) and 255
        val mg = (ayar.murekkep shr 8) and 255
        val mb = ayar.murekkep and 255
        for ((si, satir) in satirlar.withIndex()) {
            val taban0 = 3.2f * xh + 0.9f * xh + si * satirYuk
            val egim = Math.toRadians(((st?.satirEgimiSapma ?: 0.5f) * d * gauss()).toDouble()).toFloat()
            var x = kenar + if (st != null) (st.solKenarSapma * d * gauss()).coerceIn(-2f, 2f) * xh
            else (0.15f * d * gauss()).coerceIn(-0.3f, 0.3f) * xh
            // Satırdan satıra boyut değişimi (yalnızca stil varsa).
            val satirOlcek = if (st != null) (1f + st.olcekSapma * d * gauss()).coerceIn(0.85f, 1.15f) else 1f
            for ((ki, kelime) in satir.withIndex()) {
                // Kelimeler birbirine yapışmasın: öğrenilen aralığın yarısından biraz fazlası en az boşluktur.
                if (ki > 0) x += if (kelimeOgrenildi) max(0.55f * kelimeAraligi, kelimeAraligi + st!!.kelimeAraligiSapma * d * gauss()) * xh * satirOlcek
                else (ayar.kelimeAraligi + 0.12f * d * gauss()) * xh
                val kelimeDy = (st?.tabanSapma?.times(0.5f) ?: 0.04f) * d * xh * gauss()
                for (y in kelime) {
                    val gl = y.glif
                    if (gl != null) {
                        val taban = taban0 + (x - kenar) * egim + kelimeDy + y.dy
                        glifCiz(g, gl, x - y.solBosluk * satirOlcek, taban, y.olcek * satirOlcek, y.aci, y.baski, mr, mg, mb)
                    }
                    x += y.ilerleme * satirOlcek
                }
            }
        }
        if (ayar.damga) Damga.ekle(g)
        val metinler = satirlar.map { s -> s.joinToString(" ") { k -> k.joinToString("") { it.c.toString() } } }
        return YaziSonucu(g, eksik, yedek, metinler)
    }

    private fun kagitCiz(g: RenkliGoruntu, ayar: YaziAyari, rnd: Random, satirYuk: Float, ilkTaban: Float, kenar: Float) {
        val kr = (KAGIT_RENGI shr 16) and 255
        val kg = (KAGIT_RENGI shr 8) and 255
        val kb = KAGIT_RENGI and 255
        for (i in g.piksel.indices) {
            val gurultu = rnd.nextInt(-2, 3)
            g.piksel[i] = renk(kr + gurultu, kg + gurultu, kb + gurultu)
        }
        if (ayar.kagit == Kagit.CIZGILI) {
            var y = ilkTaban
            while (y < g.boy - 2) {
                val yy = y.roundToInt()
                for (x in 0 until g.en) karistir(g, x, yy, CIZGI_RENGI, 0.8f)
                y += satirYuk
            }
            val kx = (kenar * 0.7f).roundToInt()
            for (yy in 0 until g.boy) karistir(g, kx, yy, KENAR_CIZGI_RENGI, 0.8f)
        }
    }

    private fun karistir(g: RenkliGoruntu, x: Int, y: Int, c: Int, a: Float) {
        if (x < 0 || y < 0 || x >= g.en || y >= g.boy) return
        val p = g.piksel[y * g.en + x]
        val r = ((p shr 16) and 255) * (1 - a) + ((c shr 16) and 255) * a
        val gg = ((p shr 8) and 255) * (1 - a) + ((c shr 8) and 255) * a
        val b = (p and 255) * (1 - a) + (c and 255) * a
        g.piksel[y * g.en + x] = renk(r.roundToInt(), gg.roundToInt(), b.roundToInt())
    }

    internal fun renk(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r.coerceIn(0, 255) shl 16) or (g.coerceIn(0, 255) shl 8) or b.coerceIn(0, 255)

    /** Glifi, sol kenarı [solX] ve taban çizgisi [tabanY] olacak biçimde ölçekleyip döndürerek çizer. */
    private fun glifCiz(g: RenkliGoruntu, gl: Glif, solX: Float, tabanY: Float, olcek: Float, aciDerece: Float, baski: Float, mr: Int, mg: Int, mb: Int) {
        val rad = Math.toRadians(aciDerece.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        // Dönme merkezi: glifin taban çizgisi ortası.
        val pxm = gl.en / 2f
        val pym = gl.tabanY
        val hedefMx = solX + pxm * olcek
        val hedefMy = tabanY
        // Hedef kutusu: glifin dört köşesinin dönmüş konumları.
        var kx0 = Float.MAX_VALUE; var kx1 = -Float.MAX_VALUE; var ky0 = Float.MAX_VALUE; var ky1 = -Float.MAX_VALUE
        for (gx in floatArrayOf(0f, gl.en.toFloat())) for (gy in floatArrayOf(0f, gl.boy.toFloat())) {
            val u = (gx - pxm) * olcek
            val v = (gy - pym) * olcek
            val tx = c * u - s * v + hedefMx
            val ty = s * u + c * v + hedefMy
            kx0 = min(kx0, tx); kx1 = max(kx1, tx); ky0 = min(ky0, ty); ky1 = max(ky1, ty)
        }
        val x0 = max(0, floor(kx0).toInt() - 1)
        val x1 = min(g.en - 1, ceil(kx1).toInt() + 1)
        val y0 = max(0, floor(ky0).toInt() - 1)
        val y1 = min(g.boy - 1, ceil(ky1).toInt() + 1)
        // Küçültmede kenar tırtığını önlemek için 2x2 alt örnekleme.
        val alt = if (olcek < 0.8f) 2 else 1
        for (y in y0..y1) for (x in x0..x1) {
            var a = 0f
            for (sy in 0 until alt) for (sx in 0 until alt) {
                val dx = (x + (sx + 0.5f) / alt - 0.5f) - hedefMx
                val dy = (y + (sy + 0.5f) / alt - 0.5f) - hedefMy
                // Ters dönüşüm: hedef -> glif
                val gx = (c * dx + s * dy) / olcek + pxm
                val gy = (-s * dx + c * dy) / olcek + pym
                a += alfaOrnekle(gl, gx, gy)
            }
            a /= (alt * alt)
            if (a <= 0.003f) continue
            a = (a * baski).coerceIn(0f, 1f)
            val i = y * g.en + x
            val p = g.piksel[i]
            val r = ((p shr 16) and 255) * (1 - a) + mr * a
            val gg = ((p shr 8) and 255) * (1 - a) + mg * a
            val b = (p and 255) * (1 - a) + mb * a
            g.piksel[i] = renk(r.roundToInt(), gg.roundToInt(), b.roundToInt())
        }
    }

    private fun alfaOrnekle(gl: Glif, x: Float, y: Float): Float {
        if (x < -1 || y < -1 || x > gl.en || y > gl.boy) return 0f
        val x0 = floor(x - 0.5f).toInt()
        val y0 = floor(y - 0.5f).toInt()
        val fx = x - 0.5f - x0
        val fy = y - 0.5f - y0
        fun p(xx: Int, yy: Int) = if (xx < 0 || yy < 0 || xx >= gl.en || yy >= gl.boy) 0f else gl.alfaAl(xx, yy)
        val a = p(x0, y0) * (1 - fx) + p(x0 + 1, y0) * fx
        val b = p(x0, y0 + 1) * (1 - fx) + p(x0 + 1, y0 + 1) * fx
        return a * (1 - fy) + b * fy
    }
}
