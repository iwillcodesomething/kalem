package kalem.cekirdek

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Bitişik (el yazısı bağlı) satırı harflere böler (V3, docs/KARARLAR.md K-19).
 *
 * Girdi: bir satırın mürekkep lekeleri (her leke bir ya da birkaç birbirine değen parça; noktalar ve şapkalar
 * eklenmiş) ve o satırda yazan metin. Çıktı: metindeki her harf için hangi lekenin hangi diliminin o harf olduğu.
 *
 * Yöntem (makine öğrenmesi yok):
 * 1. Satırın yazı bandı (taban çizgisi, x yüksekliği) satır yoğunluğundan, yazı eğikliği (sağa yatıklık)
 *    dikey çizgileri en dik gösteren kaydırmadan bulunur. Kesimler bu eğiklikte yapılır.
 * 2. Her lekede aday kesim yerleri: tek ve ince bir çizginin geçtiği sütunlar (harfleri bağlayan bağ çizgisi).
 * 3. Harf başına beklenen genişlik: harfin göreli genişliği (açık yazı tiplerinin ortancası) × satırın ölçeği.
 * 4. Dinamik programlama: lekeleri metindeki harflere sırayla dağıtır (bir leke birkaç harf, birkaç küçük leke
 *    tek harf olabilir); çok harfli lekede kesimleri, genişlik uyumu ve kesim inceliği toplamı en iyi olacak
 *    biçimde seçer. Kelime arası boşluklar metindeki boşluklarla uyuşmalıdır.
 */
object Bitisik {
    /** Harflerin göreli ilerleme genişliği (küçük harf ortalaması = 1). 12 açık yazı tipinin ortancası. */
    private val GENISLIK: Map<Char, Float> = mapOf(
        'a' to 1.10f, 'b' to 1.11f, 'c' to 0.98f, 'ç' to 0.98f, 'd' to 1.12f, 'e' to 0.96f, 'f' to 0.83f, 'g' to 1.06f,
        'ğ' to 1.05f, 'h' to 1.18f, 'ı' to 0.57f, 'i' to 0.56f, 'j' to 0.58f, 'k' to 1.07f, 'l' to 0.57f, 'm' to 1.70f,
        'n' to 1.18f, 'o' to 1.02f, 'ö' to 1.02f, 'p' to 1.10f, 'r' to 0.93f, 's' to 0.94f, 'ş' to 0.94f, 't' to 0.75f,
        'u' to 1.11f, 'ü' to 1.11f, 'v' to 1.01f, 'y' to 1.09f, 'z' to 1.04f, 'A' to 1.40f, 'B' to 1.49f, 'C' to 1.39f,
        'Ç' to 1.39f, 'D' to 1.64f, 'E' to 1.34f, 'F' to 1.28f, 'G' to 1.43f, 'Ğ' to 1.44f, 'H' to 1.53f, 'I' to 0.71f,
        'İ' to 0.71f, 'J' to 1.08f, 'K' to 1.41f, 'L' to 1.22f, 'M' to 1.98f, 'N' to 1.55f, 'O' to 1.44f, 'Ö' to 1.44f,
        'P' to 1.34f, 'R' to 1.48f, 'S' to 1.43f, 'Ş' to 1.43f, 'T' to 1.29f, 'U' to 1.40f, 'Ü' to 1.40f, 'V' to 1.41f,
        'Y' to 1.35f, 'Z' to 1.53f, '0' to 1.28f, '1' to 0.90f, '2' to 1.29f, '3' to 1.27f, '4' to 1.29f, '5' to 1.28f,
        '6' to 1.27f, '7' to 1.20f, '8' to 1.29f, '9' to 1.27f, '.' to 0.55f, ',' to 0.52f, '!' to 0.66f, '?' to 1.13f,
        ':' to 0.57f, ';' to 0.58f, '\'' to 0.36f, '-' to 1.05f, '(' to 0.94f, ')' to 0.93f, 'q' to 1.07f, 'w' to 1.52f,
        'x' to 1.04f, 'Q' to 1.55f, 'W' to 2.12f, 'X' to 1.48f,
    )

    fun genislik(c: Char): Float = GENISLIK[c] ?: 1f

    /** Bir satır lekesi: etiketleri ve sınır kutusu. */
    class Leke(val etiketler: Set<Int>, val x0: Int, val y0: Int, val x1: Int, val y1: Int)

    /**
     * Bir harfin kaynağı: [ilk]..[son] lekeleri, eğik koordinatta [u0, u1] dilimi (sınırsızsa ±sonsuz).
     * [genislik]: dilimin eğik koordinattaki eni (piksel).
     */
    class Dilim(val ilk: Int, val son: Int, val u0: Float, val u1: Float, val genislik: Float) {
        /** Bağlantıya göre yeniden dağıtılmış pikseller (y·en + x); null ise eğik dilim kuralı geçerli. */
        var pikseller: IntArray? = null
        /** Komşu harfle bağ çizgisinin kesildiği yer (V3): soldaki harften giriş, sağdakine çıkış. */
        var giris: BagNoktasi? = null
        var cikis: BagNoktasi? = null
    }

    /** Bölme sonucu: eğik koordinat u = x − [egik]·([yRef] − y). [olcek]: bir genişlik biriminin piksel karşılığı. */
    class Sonuc(val egik: Float, val yRef: Float, val xh: Float, val dilimler: List<Dilim>, val maliyet: Float, val olcek: Float)

    private const val SONSUZ = 1e9f
    private const val T_CIZGI_MALIYETI = 1.0f
    /** Bandın üst çeyreğindeki tek ince koşu çoğu zaman bir harfin üst kavisidir (c, e, a'nın tepesi), bağ değil. */
    private const val UST_KESIM = 1f
    private const val ISARET_CEZASI = 1f
    /** Üstünde ayrı nokta/şapka olan harfler (ı, l gibi işaretsizlerden ayırmak için). */
    private const val UST_ISARETLI = "ijöüğİÖÜĞ"
    private const val ALT_ISARETLI = "çşÇŞ"
    private const val NOKTALAMA = ".,;:"
    private const val CIKINTILI = "bdfhklt"
    private const val KUYRUKLU = "gğjpqy"
    /** Bazı yazı tiplerinde f, z ve çengelli harfler de banttan aşağı iner: kuyrukları cezalandırılmaz. */
    private const val KUYRUK_SERBEST = "fzçş"
    internal var UZANTI_CEZASI = (System.getProperty("kalem.uzanti") ?: "2").toFloat()
    internal var UZANTI_PAYI = (System.getProperty("kalem.uzantiPayi") ?: "0.45").toFloat()

    /** Tek yanlı (harfin kendi mürekkebinden) bağ yönü ölçümünün penceresi, x yüksekliği cinsinden (K-30). */
    internal var TEK_YAN_PENCERE = (System.getProperty("kalem.tekYanPencere") ?: "0.3").toFloat()
    private const val SIGMA = 0.45f
    private const val SIGMA_BUYUK = 1.2f

    private class Profil(val u0: Int, val sayi: IntArray, val kosu: IntArray, val ust: IntArray, val alt: IntArray, val ince: IntArray) {
        val genislik get() = sayi.size
        /** Önek toplamları: sütunlarda yazı bandının çok üstündeki (çıkıntı) ve çok altındaki (kuyruk) mürekkep. */
        var cikinti = IntArray(sayi.size + 1)
        var kuyruk = IntArray(sayi.size + 1)
    }

    /**
     * [genislikler]: bu yazarın sayfadan öğrenilmiş harf genişlikleri (birim). Verilmeyen harfler için açık yazı
     * tiplerinin ortancası kullanılır.
     */
    fun bol(
        lekeler: List<Leke>, harita: EtiketHaritasi, beklenen: String, kelimeBasi: List<Boolean>, kalinlik: Float,
        genislikler: Map<Char, Float> = emptyMap(),
    ): Sonuc? {
        fun genislik(c: Char): Float = genislikler[c] ?: Bitisik.genislik(c)
        if (lekeler.isEmpty() || beklenen.isEmpty()) return null
        val en = harita.en
        // --- Satırın mürekkep pikselleri ---
        val xs = ArrayList<Int>(); val ys = ArrayList<Int>(); val sahip = ArrayList<Int>()
        for ((li, l) in lekeler.withIndex()) {
            for (y in l.y0..l.y1) for (x in l.x0..l.x1) {
                if (harita.etiket[y * en + x] in l.etiketler) { xs.add(x); ys.add(y); sahip.add(li) }
            }
        }
        if (xs.size < 10) return null
        val yMin = ys.min(); val yMax = ys.max()
        // --- Yazı bandı: satır yoğunluğunun çekirdeği ---
        val satirSay = IntArray(yMax - yMin + 1)
        for (y in ys) satirSay[y - yMin]++
        val yumusak = FloatArray(satirSay.size) { i ->
            var t = 0f; var n = 0
            for (d in -2..2) { val j = i + d; if (j in satirSay.indices) { t += satirSay[j]; n++ } }
            t / n
        }
        val tepe = yumusak.indices.maxBy { yumusak[it] }
        val esik = 0.4f * yumusak[tepe]
        var bas = tepe; while (bas > 0 && yumusak[bas - 1] >= esik) bas--
        var son = tepe; while (son < yumusak.size - 1 && yumusak[son + 1] >= esik) son++
        val yUst = (yMin + bas).toFloat()
        val yTaban = (yMin + son).toFloat()
        val xh = max(4f, yTaban - yUst)

        // --- Eğiklik: dikey çizgileri en uzun ve kesintisiz gösteren kaydırma ---
        var enIyiS = 0f; var enIyiPuan = -1.0
        var s = -0.3f
        while (s <= 0.81f) {
            val puan = diklikPuani(xs, ys, s, yTaban)
            if (puan > enIyiPuan) { enIyiPuan = puan; enIyiS = s }
            s += 0.05f
        }
        val egik = enIyiS
        fun u(x: Int, y: Int): Int = (x - egik * (yTaban - y)).roundToInt()

        // --- Leke profilleri (eğik koordinatta sütunlar) ---
        val profiller = lekeler.indices.map { li ->
            var a = Int.MAX_VALUE; var b = Int.MIN_VALUE
            for (k in xs.indices) if (sahip[k] == li) { val uu = u(xs[k], ys[k]); a = min(a, uu); b = max(b, uu) }
            val w = b - a + 1
            val sutunlar = Array(w) { ArrayList<Int>() }
            for (k in xs.indices) if (sahip[k] == li) sutunlar[u(xs[k], ys[k]) - a].add(ys[k])
            val sayi = IntArray(w); val kosu = IntArray(w); val ust = IntArray(w); val alt = IntArray(w)
            val ince = IntArray(w)
            val inceSinir = 1.5f * max(1f, kalinlik)
            for (c in 0 until w) {
                val l = sutunlar[c]
                if (l.isEmpty()) continue
                l.sort()
                sayi[c] = l.size; ust[c] = l.first(); alt[c] = l.last()
                // Koşular; bandın üst kenarındaki ince yatay koşular (t çizgisi) ayrıca sayılır.
                var r = 0
                var bas = 0
                for (i in 1..l.size) {
                    if (i == l.size || l[i] - l[i - 1] > 1) {
                        r++
                        val boy = l[i - 1] - l[bas] + 1
                        val orta = (l[i - 1] + l[bas]) / 2f
                        if (boy <= inceSinir && orta >= yUst - 0.25f * xh && orta <= yUst + 0.35f * xh) ince[c]++
                        bas = i
                    }
                }
                kosu[c] = r
            }
            Profil(a, sayi, kosu, ust, alt, ince)
        }

        // --- Çıkıntı ve kuyruk (b, d, h, k, l, t'nin üst uzantısı; g, j, p, y'nin alt kuyruğu) ---
        // Ayrı küçük parçalar (nokta, şapka, ayrı çekilmiş t çizgisi) sayılmaz; yalnızca harfin kendi gövdesi.
        run {
            val bilesenMap0 = harita.bilesenler.associateBy { it.etiket }
            val ustSinir = yUst - UZANTI_PAYI * xh; val altSinir = yTaban + UZANTI_PAYI * xh
            for ((li, p) in profiller.withIndex()) {
                val toplam = lekeler[li].etiketler.sumOf { bilesenMap0[it]?.alan ?: 0 }
                val ci = IntArray(p.genislik); val ku = IntArray(p.genislik)
                for (k in xs.indices) if (sahip[k] == li) {
                    val b = bilesenMap0[harita.etiket[ys[k] * en + xs[k]]] ?: continue
                    if (b.alan <= 0.15f * toplam && b.boy <= 0.6f * xh) continue
                    val c = u(xs[k], ys[k]) - p.u0
                    if (ys[k] < ustSinir) ci[c]++ else if (ys[k] > altSinir) ku[c]++
                }
                for (c in 0 until p.genislik) { p.cikinti[c + 1] = p.cikinti[c] + ci[c]; p.kuyruk[c + 1] = p.kuyruk[c] + ku[c] }
            }
        }

        // --- İşaretler: i/j noktası, ö/ü noktaları, ğ şapkası (yazı bandının üstünde), ç/ş çengeli (altında) ---
        // Harfin üstündeki/altındaki küçük ayrı parçalar, o harfin yerini gösteren güçlü ipuçlarıdır.
        val bilesenMap = harita.bilesenler.associateBy { it.etiket }
        val isaretler = lekeler.indices.map { li ->
            val l = lekeler[li]
            val parcalar = l.etiketler.mapNotNull { bilesenMap[it] }
            val toplam = parcalar.sumOf { it.alan }
            val ust = ArrayList<Float>(); val alt = ArrayList<Float>()
            for (b in parcalar) {
                if (b.alan > 0.15f * toplam || b.boy > 0.6f * xh) continue
                val uu = b.mx - egik * (yTaban - b.my) - profiller[li].u0
                if (b.y1 < yUst + 0.2f * xh) ust.add(uu)
                else if (b.y0 > yTaban - 0.1f * xh) alt.add(uu)
            }
            ust to alt
        }

        // --- Ölçek: piksel / göreli genişlik birimi ---
        val toplamEn = profiller.sumOf { it.genislik }.toFloat()
        val toplamBirim = beklenen.sumOf { genislik(it).toDouble() }.toFloat()
        val P = toplamEn / toplamBirim

        fun genislikMaliyeti(w: Float, birim: Float, c: Char): Float {
            val e = max(1f, P * birim)
            // Büyük harflerin süsü (baştaki uzun giriş çizgisi, kuyruk) yazı tipine göre çok değişir: genişliği gevşek tutulur.
            // Nokta ve virgülün eni kalem kalınlığına bağlıdır, yazı tipine göre çok değişir: o da gevşek tutulur.
            val d = ln(max(1f, w) / e) / (if (c.isUpperCase() || c in NOKTALAMA) SIGMA_BUYUK else SIGMA)
            return d * d
        }

        // Kesim maliyeti: c sütununda kesmek ne kadar kötü (0 = bağ çizgisinin ince tek geçişi).
        fun kesimMaliyeti(p: Profil, c: Int): Float {
            if (c <= 0 || c >= p.genislik) return 0f
            val n = p.sayi[c]
            if (n == 0) return 0f
            var m = 0.6f * n / max(1f, kalinlik)
            if (p.kosu[c] > 1) {
                // t çizgisi (çoğu zaman iki harfin üstünden geçer) kesilebilir: ek koşu sayılırken ucuzdur.
                val incEk = min(p.ince[c], p.kosu[c] - 1)
                m += 2.5f * (p.kosu[c] - 1 - incEk) + T_CIZGI_MALIYETI * incEk
            }
            val orta = (p.ust[c] + p.alt[c]) / 2f
            if (orta < yUst - 0.25f * xh || orta > yTaban + 0.25f * xh) m += 1.5f
            else if (p.kosu[c] == 1 && orta < yUst + 0.25f * xh) m += UST_KESIM
            return m
        }

        // Aday kesim sütunları: ince tek geçişlerin yerel en küçükleri + düzenli aralıklı yedekler.
        val adaylar = profiller.map { p ->
            val l = sortedSetOf<Int>()
            val pencere = max(2, (0.12f * xh).roundToInt())
            val maliyet = FloatArray(p.genislik) { kesimMaliyeti(p, it) }
            for (c in 1 until p.genislik) {
                var yerelEnKucuk = true
                for (d in -pencere..pencere) {
                    val j = c + d
                    if (j in 1 until p.genislik && j != c && maliyet[j] < maliyet[c] - 1e-4f) { yerelEnKucuk = false; break }
                }
                if (yerelEnKucuk && maliyet[c] < 2.5f) l.add(c)
            }
            val adim = max(2, (0.25f * xh).roundToInt())
            var c = adim
            while (c < p.genislik) { l.add(c); c += adim }
            l.toIntArray() to maliyet
        }

        // Kelime numarası: harf j hangi kelimede.
        val kelime = IntArray(beklenen.length)
        for (j in 1 until beklenen.length) kelime[j] = kelime[j - 1] + if (kelimeBasi.getOrElse(j) { false }) 1 else 0

        // Bir lekenin j..j+k-1 harflerine bölünmesi: en iyi kesimler ve maliyet.
        // İşaret uyumu: [a, b) dilimine c harfi düşerse beklenen işaretler orada mı, beklenmeyen var mı?
        fun isaretMaliyeti(li: Int, a: Int, b: Int, c: Char): Float {
            val (ust, alt) = isaretler[li]
            val u = ust.count { it >= a - 0.5f && it < b - 0.5f }
            val l = alt.count { it >= a - 0.5f && it < b - 0.5f }
            val ustBek = c in UST_ISARETLI
            val altBek = c in ALT_ISARETLI
            var m = 0f
            if (ustBek && u == 0) m += ISARET_CEZASI
            if (!ustBek && u > 0) m += ISARET_CEZASI * u
            // Nokta ve virgül tabanda duran küçük ayrı parçadır: alt işaret gibi görünür, cezalandırılmaz.
            val noktalama = c in NOKTALAMA
            if (altBek && l == 0) m += ISARET_CEZASI
            if (!altBek && !noktalama && l > 0) m += ISARET_CEZASI * l
            return m
        }

        // Uzantı uyumu: çıkıntılı harfin diliminde çıkıntı, çıkıntısız harfinkinde çıkıntı olmamalı (kuyruk da öyle).
        val uzantiOlcek = max(1f, kalinlik) * xh * 0.5f
        fun uzantiMaliyeti(li: Int, a: Int, b: Int, c: Char): Float {
            if (UZANTI_CEZASI <= 0f || !c.isLowerCase()) return 0f
            val p = profiller[li]
            val ci = (p.cikinti[b] - p.cikinti[a]) / uzantiOlcek
            val ku = (p.kuyruk[b] - p.kuyruk[a]) / uzantiOlcek
            var m = 0f
            if (c in CIKINTILI) { if (ci < 0.15f) m += UZANTI_CEZASI } else m += UZANTI_CEZASI * min(1f, ci)
            if (c in KUYRUKLU) { if (ku < 0.15f) m += UZANTI_CEZASI } else if (c !in KUYRUK_SERBEST) m += UZANTI_CEZASI * min(1f, ku)
            return m
        }

        fun icBol(li: Int, j: Int, k: Int): Pair<Float, IntArray> {
            val p = profiller[li]
            if (k == 1) return genislikMaliyeti(p.genislik.toFloat(), genislik(beklenen[j]), beklenen[j]) to IntArray(0)
            val (ad, km) = adaylar[li]
            // Konumlar: 0 (başlangıç), adaylar, genişlik (bitiş).
            val kon = IntArray(ad.size + 2)
            kon[0] = 0; for (i in ad.indices) kon[i + 1] = ad[i]; kon[kon.size - 1] = p.genislik
            val n = kon.size
            val F = Array(k + 1) { FloatArray(n) { SONSUZ } }
            val G = Array(k + 1) { IntArray(n) { -1 } }
            F[0][0] = 0f
            for (t in 0 until k) {
                val birim = genislik(beklenen[j + t])
                val e = P * birim
                for (a in 0 until n) {
                    if (F[t][a] >= SONSUZ) continue
                    for (b in a + 1 until n) {
                        val w = (kon[b] - kon[a]).toFloat()
                        if (w > (if (beklenen[j + t].isUpperCase()) 4.5f else 3.2f) * e) break
                        if (w < 0.25f * e) continue
                        val sonMu = t == k - 1
                        if (sonMu != (b == n - 1)) continue
                        val c = F[t][a] + genislikMaliyeti(w, birim, beklenen[j + t]) + (if (sonMu) 0f else km[kon[b]]) +
                            isaretMaliyeti(li, kon[a], kon[b], beklenen[j + t]) + uzantiMaliyeti(li, kon[a], kon[b], beklenen[j + t])
                        if (c < F[t + 1][b]) { F[t + 1][b] = c; G[t + 1][b] = a }
                    }
                }
            }
            val son2 = F[k][n - 1]
            if (son2 >= SONSUZ) return SONSUZ to IntArray(0)
            val kesimler = IntArray(k - 1)
            var b = n - 1
            for (t in k downTo 2) { val a = G[t][b]; kesimler[t - 2] = kon[a]; b = a }
            return son2 to kesimler
        }

        // --- Satır düzeyinde dağıtım ---
        val L = lekeler.size
        val H = beklenen.length
        val D = Array(L + 1) { FloatArray(H + 1) { SONSUZ } }
        class Geri(val i: Int, val j: Int, val tur: Int, val kesim: IntArray)
        val geri = Array(L + 1) { arrayOfNulls<Geri>(H + 1) }
        D[0][0] = 0f
        // Beklenen konum: harf j'nin satırdaki göreli yeri ile lekenin yeri yakın olmalı (arama bandı).
        val birikim = FloatArray(H + 1)
        for (j in 0 until H) birikim[j + 1] = birikim[j] + genislik(beklenen[j])
        val lekeBirikim = FloatArray(L + 1)
        for (i in 0 until L) lekeBirikim[i + 1] = lekeBirikim[i] + profiller[i].genislik
        fun bantta(i: Int, j: Int): Boolean {
            val beklenenJ = lekeBirikim[i] / max(1f, P)
            return abs(beklenenJ - birikim[j]) <= 8f + 0.15f * birikim[j]
        }
        fun boslukMaliyeti(i: Int, j: Int): Float {
            // i. leke j. harfle başlıyor; önceki lekeyle arasındaki boşluk.
            if (i == 0 || j == 0) return 0f
            val b = (profiller[i].u0 - (profiller[i - 1].u0 + profiller[i - 1].genislik)).toFloat()
            val yeniKelime = kelime[j] != kelime[j - 1]
            return if (yeniKelime) {
                if (b < 0.15f * xh) 2f * (0.15f * xh - b) / (0.15f * xh) + 1f else 0f
            } else {
                if (b > 0.9f * xh) min(3f, (b - 0.9f * xh) / (0.9f * xh)) else 0f
            }
        }
        for (i in 0 until L) for (j in 0..H) {
            val d = D[i][j]
            if (d >= SONSUZ) continue
            // Leke atla (kir): pahalı.
            if (d + 5f < D[i + 1][j]) { D[i + 1][j] = d + 5f; geri[i + 1][j] = Geri(i, j, 0, IntArray(0)) }
            if (j == H || !bantta(i, j)) continue
            val bm = boslukMaliyeti(i, j)
            // Bir leke → k harf (aynı kelimede).
            var k = 1
            while (j + k <= H && k <= 14) {
                if (k > 1 && kelime[j + k - 1] != kelime[j]) break
                val (c, kes) = icBol(i, j, k)
                val t = d + bm + c
                if (t < D[i + 1][j + k]) { D[i + 1][j + k] = t; geri[i + 1][j + k] = Geri(i, j, 1, kes) }
                k++
            }
            // m leke → tek harf (kopuk yazılmış harf).
            for (m in 2..3) {
                if (i + m > L) break
                val a = profiller[i]; val b = profiller[i + m - 1]
                val w = (b.u0 + b.genislik - a.u0).toFloat()
                var araBosluk = 0f
                for (q in i + 1 until i + m) araBosluk = max(araBosluk, (profiller[q].u0 - (profiller[q - 1].u0 + profiller[q - 1].genislik)).toFloat())
                if (araBosluk > 0.6f * xh) break
                val t = d + bm + genislikMaliyeti(w, genislik(beklenen[j]), beklenen[j]) + 1f * (m - 1)
                if (t < D[i + m][j + 1]) { D[i + m][j + 1] = t; geri[i + m][j + 1] = Geri(i, j, 2, IntArray(0)) }
            }
        }
        if (D[L][H] >= SONSUZ) return null
        // --- Geri izleme ---
        val dilimler = ArrayList<Dilim>()
        var i = L; var j = H
        while (i > 0 || j > 0) {
            val g = geri[i][j] ?: return null
            when (g.tur) {
                0 -> {}
                1 -> {
                    val p = profiller[g.i]
                    val sinirlar = ArrayList<Float>()
                    sinirlar.add(Float.NEGATIVE_INFINITY)
                    for (c in g.kesim) sinirlar.add(p.u0 + c - 0.5f)
                    sinirlar.add(Float.POSITIVE_INFINITY)
                    val parca = ArrayList<Dilim>()
                    for (t in 0 until sinirlar.size - 1) {
                        val a = max(sinirlar[t], p.u0 - 0.5f); val b = min(sinirlar[t + 1], p.u0 + p.genislik - 0.5f)
                        parca.add(Dilim(g.i, g.i, sinirlar[t], sinirlar[t + 1], b - a))
                    }
                    if (parca.size > 1) baglantiylaDagit(parca, g.i, xs, ys, sahip, egik, yTaban, yUst, xh, en)
                    dilimler.addAll(0, parca)
                }
                2 -> {
                    val a = profiller[g.i]; val b = profiller[i - 1]
                    dilimler.add(0, Dilim(g.i, i - 1, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY, (b.u0 + b.genislik - a.u0).toFloat()))
                }
            }
            i = g.i; j = g.j
        }
        if (dilimler.size != H) return null
        return Sonuc(egik, yTaban, xh, dilimler, D[L][H], P)
    }

    /**
     * Eğik dikey kesim, bir harfin kuyruğunu ya da süsünü (büyük harfin altından uzanan kavisi, g'nin halkası)
     * komşu harfe verebilir. Bunu düzeltmek için her kesim yerindeki bağ çizgisi (o sütunda orta banda en yakın,
     * en kısa mürekkep koşusu) silinir, kalan mürekkep bağlı parçalara ayrılır; pikselleri en az %80'i tek bir
     * dilimde olan parça tümüyle o dilime verilir. Ötekiler (iki harfe birden bağlı kalanlar) eğik kesimle bölünür.
     */
    private fun baglantiylaDagit(
        parca: List<Dilim>, li: Int, xs: List<Int>, ys: List<Int>, sahip: List<Int>, egik: Float, yTaban: Float,
        yUst: Float, xh: Float, en: Int,
    ) {
        val idx = xs.indices.filter { sahip[it] == li }
        if (idx.isEmpty()) return
        val x0 = idx.minOf { xs[it] }; val x1 = idx.maxOf { xs[it] }
        val y0 = idx.minOf { ys[it] }; val y1 = idx.maxOf { ys[it] }
        val w = x1 - x0 + 1; val h = y1 - y0 + 1
        val yerel = IntArray(w * h) { -1 } // yerel piksel -> idx içindeki sıra
        for ((k, i) in idx.withIndex()) yerel[(ys[i] - y0) * w + (xs[i] - x0)] = k
        fun u(k: Int): Float = xs[idx[k]] - egik * (yTaban - ys[idx[k]])
        fun dilimi(uu: Float): Int {
            for ((t, d) in parca.withIndex()) if (uu >= d.u0 && uu < d.u1) return t
            return if (uu < parca.first().u1) 0 else parca.size - 1
        }
        // Bağ yönü için: x sütunu -> o sütundaki mürekkebin y'leri (sıralı).
        val sutunlar = HashMap<Int, MutableList<Int>>()
        for (i in idx) sutunlar.getOrPut(xs[i]) { ArrayList() }.add(ys[i])
        for (l in sutunlar.values) l.sort()
        // Kesim yerlerindeki bağ koşularını sil.
        val silindi = BooleanArray(idx.size)
        val bantUst = yUst - 0.25f * xh; val bantAlt = yTaban + 0.25f * xh
        for (t in 1 until parca.size) {
            val c = parca[t].u0
            // c sütunundaki koşular: u değeri c'ye 1 pikselden yakın pikseller, y'ye göre.
            val sutun = idx.indices.filter { abs(u(it) - c) <= 1f }.sortedBy { ys[idx[it]] }
            if (sutun.isEmpty()) continue
            val kosular = ArrayList<MutableList<Int>>()
            var onceki = Int.MIN_VALUE
            for (k in sutun) {
                val y = ys[idx[k]]
                if (kosular.isEmpty() || y - onceki > 1) kosular.add(ArrayList())
                kosular.last().add(k); onceki = y
            }
            val bag = kosular.minBy { r ->
                val orta = r.sumOf { ys[idx[it]] }.toFloat() / r.size
                val disari = if (orta < bantUst) bantUst - orta else if (orta > bantAlt) orta - bantAlt else 0f
                disari / max(1f, xh) * 4f + r.size / max(1f, 0.1f * xh)
            }
            for (k in bag) silindi[k] = true
            // Bağın ortası iki harfin birleşme noktasıdır: soldakinin çıkışı, sağdakinin girişi.
            val bx = bag.sumOf { xs[idx[it]] }.toFloat() / bag.size
            val by = bag.sumOf { ys[idx[it]] }.toFloat() / bag.size
            val nokta = BagNoktasi(bx, by, min(bag.size.toFloat(), 0.25f * xh), bagYonu(sutunlar, bx, by, xh))
            parca[t - 1].cikis = nokta
            parca[t].giris = nokta
        }
        // Kalan mürekkebin bağlı parçaları (8-komşuluk, özgün x,y düzleminde).
        val parcaNo = IntArray(idx.size) { -1 }
        var sayi = 0
        val yigin = ArrayDeque<Int>()
        for (k0 in idx.indices) {
            if (silindi[k0] || parcaNo[k0] >= 0) continue
            parcaNo[k0] = sayi; yigin.addLast(k0)
            while (yigin.isNotEmpty()) {
                val k = yigin.removeLast()
                val x = xs[idx[k]] - x0; val y = ys[idx[k]] - y0
                for (dy in -1..1) for (dx in -1..1) {
                    val xx = x + dx; val yy = y + dy
                    if (xx < 0 || yy < 0 || xx >= w || yy >= h) continue
                    val q = yerel[yy * w + xx]
                    if (q >= 0 && !silindi[q] && parcaNo[q] < 0) { parcaNo[q] = sayi; yigin.addLast(q) }
                }
            }
            sayi++
        }
        val dagilim = Array(sayi) { IntArray(parca.size) }
        for (k in idx.indices) if (parcaNo[k] >= 0) dagilim[parcaNo[k]][dilimi(u(k))]++
        val listeler = Array(parca.size) { ArrayList<Int>() }
        for (k in idx.indices) {
            var t = dilimi(u(k))
            val pn = parcaNo[k]
            if (pn >= 0) {
                val d = dagilim[pn]
                val toplam = d.sum()
                val enCok = d.indices.maxBy { d[it] }
                if (d[enCok] >= 0.8f * toplam) t = enCok
            }
            listeler[t].add(ys[idx[k]] * en + xs[idx[k]])
        }
        for ((t, d) in parca.withIndex()) d.pikseller = listeler[t].toIntArray()
    }

    /**
     * Bağ çizgisinin yönü (1.3): kesim noktasının çevresindeki (0,3 x yüksekliği) mürekkebin ana ekseni, radyan;
     * sağa doğru yükselen bağ artı. Yazar bağlarını hangi açıyla çekiyorsa yazarken bağ çizgisi de öyle çizilir.
     */
    internal fun bagYonu(sutunlar: Map<Int, List<Int>>, bx: Float, by: Float, xh: Float, pencere: Float = 0.3f): Float {
        // Bağ çizgisini kesim noktasından iki yana sütun sütun izler: her sütunda bir önceki ortaya en yakın koşu.
        val w = max(3, (pencere * xh).roundToInt())
        val x0 = bx.roundToInt()
        val noktaX = ArrayList<Int>(); val noktaY = ArrayList<Float>()
        for (yon in intArrayOf(-1, 1)) {
            var onceki = by
            for (d in 0..w) {
                if (yon == 1 && d == 0) continue
                val x = x0 + yon * d
                val l = sutunlar[x] ?: break
                // Sütundaki koşular; öncekine en yakın ortalı olan.
                var enIyi = Float.NaN; var enIyiUzak = Float.MAX_VALUE
                var bas = 0
                for (k in 1..l.size) {
                    if (k == l.size || l[k] - l[k - 1] > 1) {
                        val orta = (l[bas] + l[k - 1]) / 2f
                        val uzak = abs(orta - onceki)
                        if (uzak < enIyiUzak) { enIyiUzak = uzak; enIyi = orta }
                        bas = k
                    }
                }
                if (enIyi.isNaN() || enIyiUzak > max(2f, 0.15f * xh)) break
                noktaX.add(x); noktaY.add(enIyi); onceki = enIyi
            }
        }
        if (noktaX.size < 4) return Float.NaN
        // En küçük kareler eğimi (y aşağı); dışarıya y yukarı açı olarak.
        val n = noktaX.size.toDouble()
        var sx = 0.0; var sy = 0.0; var sxx = 0.0; var sxy = 0.0
        for (k in noktaX.indices) {
            val x = noktaX[k].toDouble(); val y = noktaY[k].toDouble()
            sx += x; sy += y; sxx += x * x; sxy += x * y
        }
        val payda = n * sxx - sx * sx
        if (payda <= 0.0) return Float.NaN
        val egim = (n * sxy - sx * sy) / payda
        return kotlin.math.atan(-egim).toFloat()
    }

    /**
     * İlk geçişte bölünmüş satırlardan yazarın harf genişliklerini öğrenir: her harf için genişlik/ölçek
     * ortancası (en az [enAz] örnek). Kişinin "m"si dar, "a"sı geniş olabilir; ikinci geçiş bununla yapılır.
     */
    fun genislikleriOgren(sonuclar: List<Pair<String, Sonuc>>, enAz: Int = 2): Map<Char, Float> {
        val l = HashMap<Char, MutableList<Float>>()
        for ((metin, s) in sonuclar) for ((k, d) in s.dilimler.withIndex()) {
            if (d.genislik <= 0f || s.olcek <= 0f) continue
            l.getOrPut(metin[k]) { ArrayList() }.add(d.genislik / s.olcek)
        }
        val sonuc = HashMap<Char, Float>()
        for ((c, v) in l) if (v.size >= enAz) {
            v.sort()
            // Öğrenilen değer varsayılandan çok uzaklaşmasın (yanlış bölmeler kendini beslemesin).
            sonuc[c] = v[v.size / 2].coerceIn(0.6f * genislik(c), 1.6f * genislik(c))
        }
        return sonuc
    }

    /** Kaydırma s için dikey sütunların kesintisiz uzunluk karelerinin toplamı (yatıklık tahmini). */
    private fun diklikPuani(xs: List<Int>, ys: List<Int>, s: Float, yRef: Float): Double {
        val us = IntArray(xs.size) { (xs[it] - s * (yRef - ys[it])).roundToInt() }
        val a = us.min(); val b = us.max()
        val w = b - a + 1
        val sayi = IntArray(w); val ust = IntArray(w) { Int.MAX_VALUE }; val alt = IntArray(w) { Int.MIN_VALUE }
        for (k in us.indices) {
            val c = us[k] - a
            sayi[c]++; ust[c] = min(ust[c], ys[k]); alt[c] = max(alt[c], ys[k])
        }
        var t = 0.0
        for (c in 0 until w) if (sayi[c] > 0 && alt[c] - ust[c] + 1 == sayi[c]) t += sayi[c].toDouble() * sayi[c]
        return t
    }
}
