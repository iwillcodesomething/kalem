package kalem.cekirdek

import java.util.Optional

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
    /**
     * V4: her harf, kişinin kendi yazılışlarından öğrenilen bükülme modeliyle örnekte olmayan yeni bir yazılışa
     * çevrilir (docs/KARARLAR.md K-24). Model kurulamıyorsa (yeterli yazılış yok) yazılışlar olduğu gibi kullanılır.
     */
    val yeniYazilislar: Boolean = false,
    /**
     * V5: harflerin vuruşları (çizim sırasıyla) sayfa koordinatında da çıkarılır; SVG, vektör PDF ve çizim
     * canlandırması için ([YaziSonucu.vuruslar], docs/KARARLAR.md K-25).
     */
    val vektor: Boolean = false,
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
    /** V5: sayfadaki vuruşlar, yazılış sırasıyla ([YaziAyari.vektor] açıksa; yoksa boş). */
    val vuruslar: List<SayfaVurusu> = emptyList(),
    /** Harflerin dolu biçimleri, vektör dışa aktarım için ([YaziAyari.vektor] açıksa; yoksa boş). */
    val dolgular: List<SayfaDolgu> = emptyList(),
)

/**
 * Sayfada tek bir vuruş: noktalar sayfa pikseli (piksel merkezi tam sayıda), her noktada kalem kalınlığı;
 * [renk] ARGB, [koyuluk] mürekkep yoğunluğu (0..1).
 */
class SayfaVurusu(
    val x: FloatArray, val y: FloatArray, val kalinlik: FloatArray, val renk: Int, val koyuluk: Float,
    /** Harfler arası bağ çizgisi (harfin kendi vuruşu değil). */
    val bag: Boolean = false,
)

/** Sayfada bir harfin dolu biçimi: dış çizgileri (kapalı çokgenler, x y sırayla, sayfa pikseli), çift-tek kuralıyla. */
class SayfaDolgu(
    val konturlar: List<FloatArray>, val renk: Int, val koyuluk: Float,
    /** Aynı harfin katmanları aynı numarayı taşır (açıktan koyuya). */
    val harf: Int = 0,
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

    private class Yerlesim(val glif: Glif?, val c: Char, val olcek: Float, val aci: Float, val dy: Float, val baski: Float, var ilerleme: Float, val solBosluk: Float, val bosluk: Float = 0f) {
        /** Bitişik yazı (V3): bu harften sonrakine bağ çıkış noktası ve önceki harften gelen bağın giriş noktası. */
        var cikisBag: BagNoktasi? = null
        var girisBag: BagNoktasi? = null
    }

    /**
     * K-38: harfin görünen boyu x yüksekliğinden büyüktür: x yüksekliği fotoğrafta bağlı mürekkep parçasının boyundan
     * ölçülür, kesilen harf ise kenar halesini de taşır. Harf x yüksekliğine göre büyütülünce hale de büyür ve harf,
     * aralıklara ve satıra göre olduğundan iri görünür (Ekrem'in sayfasında ≈ %7). Harfler, x harflerinin halesiyle
     * birlikte ölçülen boyunun x yüksekliğine oranının ortancasına bölünür.
     */
    internal var HALE_DUZELT = System.getProperty("kalem.haleDuzeltmesiz") == null
    private const val X_HARFLERI_HALE = "acemnorsuvwxz"
    /** Temiz çizimde ayrıştırıcının mürekkep saydığı en açık ton (≈ %8 koyuluk farkı, mavi mürekkep). */
    internal const val HALE_ESIGI = 27
    /** Keskin bir kenarın kendi yumuşatması (≈ 1 piksel) hale sayılmaz (K-41). */
    internal const val HALE_KENAR = 1f

    internal fun haleOrani(glifler: Map<Char, List<Glif>>): Float {
        val oranlar = ArrayList<Float>()
        for (c in X_HARFLERI_HALE) for (g in glifler[c].orEmpty()) {
            var ust = -1; var alt = -1
            for (y in 0 until g.boy) {
                var dolu = false
                for (x in 0 until g.en) if ((g.alfa[y * g.en + x].toInt() and 255) > HALE_ESIGI) { dolu = true; break }
                if (dolu) { if (ust < 0) ust = y; alt = y }
            }
            if (ust >= 0 && g.xYukseklik > 0f) oranlar.add((alt - ust + 1 - HALE_KENAR) / g.xYukseklik)
        }
        if (oranlar.size < 3) return 1f
        oranlar.sort()
        return oranlar[oranlar.size / 2].coerceIn(1f, 1.15f)
    }

    /** Üretilen yazılışın kaynak yazılıştan uzaklığı: kişinin iki yazılışı arasındaki farkın bu katı (K-24). */
    const val YENI_YAZILIS_KATI = 0.5f

    private val modelOnbellegi = object : LinkedHashMap<Long, Optional<YazilisModeli>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Optional<YazilisModeli>>?) = size > 4
    }

    /**
     * Profilin modeli; aynı yazılışlar için bir kez eğitilir. Anahtar içerikten çıkar (uygulama profili her
     * yazışta dosyadan yeniden yükler).
     */
    fun modelAl(banka: HarfBankasi, glifler: Map<Char, List<Glif>> = Kalite.kullanilacaklar(banka)): YazilisModeli? {
        var imza = 17L
        for ((c, l) in glifler.toSortedMap()) for (g in l) {
            imza = imza * 31 + c.code
            imza = imza * 31 + g.en * 7919 + g.boy
            imza = imza * 31 + g.alfa.contentHashCode()
            imza = imza * 31 + g.tabanY.toRawBits() + 3L * g.xYukseklik.toRawBits()
        }
        synchronized(modelOnbellegi) { modelOnbellegi[imza]?.let { return it.orElse(null) } }
        val m = YazilisModeli.egit(glifler)
        synchronized(modelOnbellegi) { modelOnbellegi[imza] = Optional.ofNullable(m) }
        return m
    }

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
        val model = if (ayar.yeniYazilislar) modelAl(banka, glifler) else null
        val hale = if (HALE_DUZELT) haleOrani(glifler) else 1f
        val sayfaVuruslari: MutableList<SayfaVurusu>? = if (ayar.vektor) ArrayList() else null
        val vurusOnbellegi = java.util.IdentityHashMap<Glif, List<Vurus>>()
        val sayfaDolgulari: MutableList<SayfaDolgu>? = if (ayar.vektor) ArrayList() else null
        var harfSayaci = 0
        val konturOnbellegi = java.util.IdentityHashMap<Glif, List<Triple<Float, Float, List<FloatArray>>>>()

        fun gauss(): Float {
            // Box–Muller; uçları kırpılmış.
            val u = rnd.nextDouble(1e-9, 1.0)
            val v = rnd.nextDouble()
            return (sqrt(-2 * kotlin.math.ln(u)) * cos(2 * Math.PI * v)).toFloat().coerceIn(-2.5f, 2.5f)
        }

        fun glifSec(c: Char, onceki: Glif?): Pair<Glif?, Float> {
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
            // Bitişik yazı (V3): önceki harfin bağı hangi yükseklikte çıkıyorsa, girişi o yüksekliğe en yakın
            // yazılış seçilir (bağ çizgisi harfi bozmasın). Bağ noktası olmayan profillerde seçim değişmez.
            val oc = onceki?.cikis?.takeIf { guvenilir(it) }
            if (oc != null && c.isLetter() && onceki.karakter.isLetter() && l.any { it.giris != null }) {
                val hedef = (oc.y - onceki.tabanY) / onceki.xYukseklik
                fun puan(i: Int): Float {
                    val gi = l[i].giris?.takeIf { guvenilir(it) } ?: return 0.6f
                    val fark = kotlin.math.abs((gi.y - l[i].tabanY) / l[i].xYukseklik - hedef)
                    return fark + (if (l.size > 1 && i == sonSecim[c]) 0.15f else 0f) + (if (i == k) -0.05f else 0f)
                }
                k = l.indices.minBy { puan(it) }
            }
            sonSecim[c] = k
            if (model != null && c.isLetterOrDigit()) {
                val z = FloatArray(model.bilesenler.size) { gauss() }
                return model.uret(l[k], model.bukulme(z, YENI_YAZILIS_KATI)) to ekOlcek
            }
            return l[k] to ekOlcek
        }

        fun yerlestir(c: Char, onceki: Glif? = null): Yerlesim {
            val (g, ek) = glifSec(c, onceki)
            if (g == null) return Yerlesim(null, c, 1f, 0f, 0f, 1f, 0.55f * xh, 0f)
            // Stil varsa: harfin her yazılışı zaten kendi eğimini ve boyunu taşır, yapay oynama azaltılır;
            // taban oynaması ölçülen değerden gelir.
            val olcek = xh / (g.xYukseklik * hale) * ek * (1f + (if (st != null) 0.02f else 0.035f) * d * gauss())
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
        val satirGen = ArrayList<Float>() // her satırın doğal genişliği (px)
        for (paragraf in metin.replace("\r", "").split('\n')) {
            val kelimeler = paragraf.split(' ', '\t').filter { it.isNotEmpty() }
            var satir = ArrayList<List<Yerlesim>>()
            var gen = 0f
            for (k in kelimeler) {
                val y = ArrayList<Yerlesim>(k.length)
                for (c in k) y.add(yerlestir(c, y.lastOrNull()?.glif))
                if (harfOgrenildi) for (i in 0 until y.size - 1) {
                    // Harfe özgü boşluk: önceki harfin sağı ve sonrakinin solu.
                    val a = st!!.sag[y[i].c] ?: 0f
                    val b = st.sol[y[i + 1].c] ?: 0f
                    y[i].ilerleme += max(a + b, -0.15f) * xh
                }
                // Bitişik yazı (V3): bağ noktası olan harfler, öncekinin çıkışı sonrakinin girişine kısa bir bağ
                // çizgisiyle ulaşacak biçimde dizilir. Bağ noktası olmayan (ayrık yazılmış) profillerde hiçbir şey
                // değişmez.
                for (i in 0 until y.size - 1) baglantiKur(y[i], y[i + 1], st != null, xh, glifler)
                // Öğrenilmiş kelime aralığı mürekkepten mürekkebe ölçülür: kelimenin son harfinden sonra harf
                // aralığı eklenmez.
                if (kelimeOgrenildi && y.isNotEmpty()) y.last().ilerleme -= y.last().bosluk
                val kg = y.sumOf { it.ilerleme.toDouble() }.toFloat()
                val ek = if (satir.isEmpty()) kg else kg + kelimeAraligi * xh
                if (satir.isNotEmpty() && gen + ek > kullanilabilir) {
                    satirlar.add(satir); satirGen.add(gen); satir = ArrayList(); gen = 0f
                    satir.add(y); gen = kg
                } else {
                    satir.add(y); gen += ek
                }
            }
            satirlar.add(satir); satirGen.add(gen)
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
            var satirOlcek = if (st != null) (1f + st.olcekSapma * d * gauss()).coerceIn(0.85f, 1.15f) else 1f
            // Büyütülen satır sayfanın (ya da form kutusunun) sağından taşıp son kelimeleri kesmesin.
            val sg = satirGen[si]
            if (satirOlcek > 1f && sg > 0f) satirOlcek = min(satirOlcek, max(1f, (kullanilabilir + 0.6f * kenar) / sg))
            for ((ki, kelime) in satir.withIndex()) {
                // Kelimeler birbirine yapışmasın: öğrenilen aralığın yarısından biraz fazlası en az boşluktur.
                if (ki > 0) x += if (kelimeOgrenildi) max(0.55f * kelimeAraligi, kelimeAraligi + st!!.kelimeAraligiSapma * d * gauss()) * xh * satirOlcek
                else (ayar.kelimeAraligi + 0.12f * d * gauss()) * xh
                val kelimeDy = (st?.tabanSapma?.times(0.5f) ?: 0.04f) * d * xh * gauss()
                var oncekiCikis: FloatArray? = null
                for (y in kelime) {
                    val gl = y.glif
                    if (gl != null) {
                        val taban = taban0 + (x - kenar) * egim + kelimeDy + y.dy
                        val solX = x - y.solBosluk * satirOlcek
                        val olcek = y.olcek * satirOlcek
                        glifCiz(g, gl, solX, taban, olcek, y.aci, y.baski, mr, mg, mb)
                        if (sayfaVuruslari != null) {
                            for (v in vurusOnbellegi.getOrPut(gl) { Vuruslar.cikar(gl) }) {
                                val n = v.noktalar.size
                                val vx = FloatArray(n); val vy = FloatArray(n); val vw = FloatArray(n)
                                for ((k, nk) in v.noktalar.withIndex()) {
                                    val p = ekranNoktasi(gl, solX, taban, olcek, y.aci, nk.x, nk.y)
                                    vx[k] = p[0]; vy[k] = p[1]; vw[k] = nk.kalinlik * olcek
                                }
                                sayfaVuruslari.add(SayfaVurusu(vx, vy, vw, ayar.murekkep, (v.koyuluk * y.baski).coerceIn(0f, 1f)))
                            }
                            harfSayaci++
                            // Katmanlar: açıktan koyuya eş-değer dolgular (yumuşak kenar ve baskı farkı da vektöre geçsin).
                            for ((esik, ton, kl) in konturOnbellegi.getOrPut(gl) { VektorCizim.katmanlar(gl) }) {
                                val sayfaKl = kl.map { c ->
                                    FloatArray(c.size).also { o ->
                                        for (k in 0 until c.size / 2) {
                                            val p = ekranNoktasi(gl, solX, taban, olcek, y.aci, c[2 * k], c[2 * k + 1])
                                            o[2 * k] = p[0]; o[2 * k + 1] = p[1]
                                        }
                                    }
                                }
                                if (ton * y.baski >= 0.02f) sayfaDolgulari!!.add(SayfaDolgu(sayfaKl, ayar.murekkep, (ton * y.baski).coerceIn(0f, 1f), harfSayaci))
                            }
                        }
                        val gb = y.girisBag
                        if (gb != null && oncekiCikis != null) {
                            val p = ekranNoktasi(gl, solX, taban, olcek, y.aci, gb.x, gb.y)
                            val yaricap = 0.5f * (oncekiCikis[2] + kalemKalinligi(gl, gb) * olcek) / 2f
                            val gy = ekranYonu(gb.yon, y.aci)
                            bagCiz(g, oncekiCikis[0], oncekiCikis[1], p[0], p[1], max(0.8f, yaricap), min(oncekiCikis[3], y.baski * koyuluk(gl)), mr, mg, mb,
                                oncekiCikis[4], oncekiCikis[5], gy[0], gy[1])
                            if (sayfaVuruslari != null) {
                                val e = bagEgrisi(oncekiCikis[0], oncekiCikis[1], p[0], p[1], oncekiCikis[4], oncekiCikis[5], gy[0], gy[1])
                                if (e != null) {
                                    val w = 2f * max(0.8f, yaricap)
                                    // Bağ, önceki harfin son vuruşunun devamıdır (kalem kalkmaz) ama ayrı tutulur.
                                    sayfaVuruslari.add(SayfaVurusu(e[0], e[1], FloatArray(e[0].size) { w }, ayar.murekkep,
                                        min(oncekiCikis[3], y.baski * koyuluk(gl)).coerceIn(0f, 1f), bag = true))
                                }
                            }
                        }
                        val cb = y.cikisBag
                        oncekiCikis = if (cb != null) {
                            val p = ekranNoktasi(gl, solX, taban, olcek, y.aci, cb.x, cb.y)
                            val cy = ekranYonu(cb.yon, y.aci)
                            floatArrayOf(p[0], p[1], kalemKalinligi(gl, cb) * olcek, y.baski * koyuluk(gl), cy[0], cy[1])
                        } else null
                    } else oncekiCikis = null
                    x += y.ilerleme * satirOlcek
                }
            }
        }
        if (ayar.damga) Damga.ekle(g)
        val metinler = satirlar.map { s -> s.joinToString(" ") { k -> k.joinToString("") { it.c.toString() } } }
        return YaziSonucu(g, eksik, yedek, metinler, sayfaVuruslari ?: emptyList(), sayfaDolgulari ?: emptyList())
    }

    /**
     * [a] ile [b] arasında bağ kurulacaksa ikisinin bağ noktalarını belirler ve [a]nın ilerlemesini, çıkışı
     * girişe kısa bir köprüyle ulaşacak biçimde ayarlar. Bağ, en az bir tarafta öğrenilmiş bir bağ noktası
     * varsa kurulur; öbür taraf (o harf kelime başında ya da sonunda kesilmişse) mürekkebinden tahmin edilir.
     */
    /** Komşu bağ yüksekliğine göre yön seçiminde bakılan yazılış sayısı (K-32). */
    const val YON_KOMSU = 5

    /**
     * Bağ ucunun yönü, karşı ucun yüksekliğine göre (K-32): bu harfin, o uçtaki bağ noktası karşı uca en yakın
     * yükseklikte olan [YON_KOMSU] yazılışının yön ortancası. Yükseklik taban çizgisinden, x yüksekliği cinsinden.
     * Ör. "o"dan sonra (yüksek çıkış) gelen harfin girişi, "a"dan sonrakinden farklı açıyla başlar.
     */
    internal fun kosulluYon(l: List<Glif>?, giris: Boolean, h: Float): Float? {
        val v = ArrayList<Pair<Float, Float>>()
        for (g in l.orEmpty()) {
            val bn = (if (giris) g.giris else g.cikis) ?: continue
            if (bn.yon.isNaN() || !guvenilir(bn)) continue
            v.add(((g.tabanY - bn.y) / g.xYukseklik) to bn.yon)
        }
        if (v.isEmpty()) return null
        val s = v.sortedBy { kotlin.math.abs(it.first - h) }.take(YON_KOMSU).map { it.second }.sorted()
        return s[s.size / 2]
    }

    private fun baglantiKur(a: Yerlesim, b: Yerlesim, koyu: Boolean, xh: Float, glifler: Map<Char, List<Glif>>) {
        val ga = a.glif ?: return
        val gb = b.glif ?: return
        if (!a.c.isLetter() || !b.c.isLetter()) return
        val ca = ga.cikis?.takeIf { guvenilir(it) }
        val cb = gb.giris?.takeIf { guvenilir(it) }
        if (ca == null && cb == null) return
        val pa = ca ?: tahminiBag(ga, sag = true) ?: return
        val pb = cb ?: tahminiBag(gb, sag = false) ?: return
        val mka = if (koyu) ga.koyuAralik else ga.murekkepAraligi
        val mkb = if (koyu) gb.koyuAralik else gb.murekkepAraligi
        // Yükseklik farkı büyükse köprü biraz uzar (dik bir çizgi yerine yumuşak bir eğri olsun).
        val va = (pa.y - ga.tabanY) * a.olcek
        val vb = (pb.y - gb.tabanY) * b.olcek
        // Çıkış ile giriş arasında yükseklik farkı çok büyükse bağ çizgisi harfleri bozar: bağlanmaz.
        if (kotlin.math.abs(va - vb) > 0.45f * xh) return
        val kopru = 0.06f * xh + 0.5f * kotlin.math.abs(va - vb)
        a.ilerleme = (pa.x - mka.first) * a.olcek + kopru - (pb.x - mkb.first) * b.olcek
        val ha = (ga.tabanY - pa.y) / ga.xYukseklik
        val hb = (gb.tabanY - pb.y) / gb.xYukseklik
        a.cikisBag = kosulluYon(glifler[ga.karakter], false, hb)?.let { BagNoktasi(pa.x, pa.y, pa.kalinlik, it) } ?: pa
        b.girisBag = kosulluYon(glifler[gb.karakter], true, ha)?.let { BagNoktasi(pb.x, pb.y, pb.kalinlik, it) } ?: pb
    }

    /** Tek piksellik koşular çoğunlukla bağ değil harfin ince bir yeridir (ör. kavis tepesi). */
    private fun guvenilir(b: BagNoktasi) = b.kalinlik >= 1.5f

    /**
     * Bağ noktası öğrenilmemiş bir yazılışta, sağ (ya da sol) uçtaki mürekkebin orta banttaki (taban ile x yüksekliği
     * arası) en dış noktası.
     */
    private fun tahminiBag(g: Glif, sag: Boolean): BagNoktasi? {
        var enKoyu = 0
        for (v in g.alfa) enKoyu = max(enKoyu, v.toInt() and 255)
        val esik = max(40, enKoyu / 2)
        val ust = max(0, (g.tabanY - g.xYukseklik).toInt())
        val alt = min(g.boy - 1, (g.tabanY + 0.15f * g.xYukseklik).toInt())
        if (alt < ust) return null
        val sutunlar = if (sag) (g.en - 1 downTo 0) else (0 until g.en)
        for (x in sutunlar) {
            var t = 0f; var n = 0
            for (y in ust..alt) if ((g.alfa[y * g.en + x].toInt() and 255) >= esik) { t += y; n++ }
            if (n > 0) return BagNoktasi(x.toFloat(), t / n, max(1f, min(n.toFloat(), 0.25f * g.xYukseklik)))
        }
        return null
    }

    /**
     * Glifin kalem kalınlığı (piksel): koyu alanın kenar uzunluğunun yarısına oranı. Bağdaki dikey koşu, eğik bir
     * bağda kalınlıktan uzundur; bu yüzden ikisinin küçüğü alınır.
     */
    private fun kalemKalinligi(g: Glif, b: BagNoktasi): Float {
        var enKoyu = 0
        for (v in g.alfa) enKoyu = max(enKoyu, v.toInt() and 255)
        val esik = max(40, enKoyu / 2)
        fun koyu(x: Int, y: Int) = x >= 0 && y >= 0 && x < g.en && y < g.boy && (g.alfa[y * g.en + x].toInt() and 255) >= esik
        var alan = 0; var kenar = 0
        for (y in 0 until g.boy) for (x in 0 until g.en) if (koyu(x, y)) {
            alan++
            if (!koyu(x - 1, y) || !koyu(x + 1, y) || !koyu(x, y - 1) || !koyu(x, y + 1)) kenar++
        }
        if (kenar == 0) return b.kalinlik
        return min(b.kalinlik, max(1f, 2f * alan / kenar))
    }

    /** Glifin koyu mürekkep yoğunluğu (0..1): bağ çizgisi harflerle aynı tonda çizilsin. */
    private fun koyuluk(g: Glif): Float {
        val h = IntArray(256)
        var n = 0
        for (v in g.alfa) { val a = v.toInt() and 255; if (a > 20) { h[a]++; n++ } }
        if (n == 0) return 0.9f
        var k = 0; var a = 255
        while (a > 0) { k += h[a]; if (k >= n / 4) break; a-- }
        return a / 255f
    }

    /** Glif pikselinin ([gx], [gy]) sayfadaki yeri; [glifCiz] ile aynı dönüşüm. */
    private fun ekranNoktasi(gl: Glif, solX: Float, tabanY: Float, olcek: Float, aciDerece: Float, gx: Float, gy: Float): FloatArray {
        val rad = Math.toRadians(aciDerece.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val pxm = gl.en / 2f
        // Glif pikseli (gx, gy) [glifCiz]'de merkezi gx+0.5'te örneklenir; sayfa pikseli x'in merkezi x'tir.
        val u = (gx + 0.5f - pxm) * olcek
        val v = (gy + 0.5f - gl.tabanY) * olcek
        return floatArrayOf(c * u - s * v + solX + pxm * olcek, s * u + c * v + tabanY)
    }

    /**
     * Bağ yönünün sayfadaki birim vektörü (x sağa, y aşağı): glifin kendi dönmesi de katılır. Yön bilinmiyorsa
     * (eski profil, tahmini bağ) yataydır.
     */
    private const val YON_SINIRI = 1.2217305f // 70°

    private fun ekranYonu(yon: Float, aciDerece: Float): FloatArray {
        if (yon.isNaN()) return floatArrayOf(1f, 0f)
        // Dike yakın eksen bir bağ değil, harfin gövdesidir: en çok 70°.
        val y = yon.coerceIn(-YON_SINIRI, YON_SINIRI).toDouble()
        val dx = cos(y).toFloat(); val dy = -sin(y).toFloat()
        val rad = Math.toRadians(aciDerece.toDouble())
        val c = cos(rad).toFloat(); val s = sin(rad).toFloat()
        return floatArrayOf(c * dx - s * dy, s * dx + c * dy)
    }

    /**
     * İki nokta arasına yumuşak bir kalem çizgisi (kübik eğri) çizer. Uçlardaki teğet, yazarın bağ yönüdür
     * (1.3); bilinmiyorsa yataydır.
     */
    /** Bağ çizgisinin kübik eğrisi, örneklenmiş noktalar [x, y]; iki uç çok yakınsa null. */
    private fun bagEgrisi(x0: Float, y0: Float, x3: Float, y3: Float, u0x: Float, u0y: Float, u3x: Float, u3y: Float): Array<FloatArray>? {
        val d = sqrt((x3 - x0) * (x3 - x0) + (y3 - y0) * (y3 - y0))
        if (d < 0.5f) return null
        val k = 0.35f * d
        val x1 = x0 + k * u0x; val y1 = y0 + k * u0y
        val x2 = x3 - k * u3x; val y2 = y3 - k * u3y
        val adim = max(4, ceil(d).toInt())
        val px = FloatArray(adim + 1); val py = FloatArray(adim + 1)
        for (i in 0..adim) {
            val t = i.toFloat() / adim; val m = 1 - t
            px[i] = m * m * m * x0 + 3 * m * m * t * x1 + 3 * m * t * t * x2 + t * t * t * x3
            py[i] = m * m * m * y0 + 3 * m * m * t * y1 + 3 * m * t * t * y2 + t * t * t * y3
        }
        return arrayOf(px, py)
    }

    private fun bagCiz(
        g: RenkliGoruntu, x0: Float, y0: Float, x3: Float, y3: Float, r: Float, koyu: Float, mr: Int, mg: Int, mb: Int,
        u0x: Float = 1f, u0y: Float = 0f, u3x: Float = 1f, u3y: Float = 0f,
    ) {
        val e = bagEgrisi(x0, y0, x3, y3, u0x, u0y, u3x, u3y) ?: return
        val px = e[0]; val py = e[1]
        val adim = px.size - 1
        val bx0 = max(0, floor(min(px.min(), min(x0, x3)) - r - 2).toInt()); val bx1 = min(g.en - 1, ceil(max(px.max(), max(x0, x3)) + r + 2).toInt())
        val by0 = max(0, floor(min(py.min(), min(y0, y3)) - r - 2).toInt()); val by1 = min(g.boy - 1, ceil(max(py.max(), max(y0, y3)) + r + 2).toInt())
        for (y in by0..by1) for (x in bx0..bx1) {
            var enYakin = Float.MAX_VALUE
            for (i in 0 until adim) {
                val ax = px[i]; val ay = py[i]; val vx = px[i + 1] - ax; val vy = py[i + 1] - ay
                val l2 = vx * vx + vy * vy
                val t = if (l2 <= 0f) 0f else (((x - ax) * vx + (y - ay) * vy) / l2).coerceIn(0f, 1f)
                val ex = x - (ax + t * vx); val ey = y - (ay + t * vy)
                enYakin = min(enYakin, ex * ex + ey * ey)
            }
            val kapsama = (r + 0.5f - sqrt(enYakin)).coerceIn(0f, 1f)
            if (kapsama <= 0f) continue
            val a = kapsama * koyu
            val i = y * g.en + x
            val p = g.piksel[i]
            // Glif mürekkebinin üstüne binerken koyulaştırmasın: hedef renge doğru, yalnızca eksik kadar.
            val r0 = (p shr 16) and 255; val g0 = (p shr 8) and 255; val b0 = p and 255
            val mevcut = 1f - ((r0 - mr).toFloat() / max(1, 248 - mr)).coerceIn(0f, 1f)
            if (mevcut >= a) continue
            val ek = (a - mevcut) / (1f - mevcut).coerceAtLeast(1e-3f)
            g.piksel[i] = renk((r0 * (1 - ek) + mr * ek).roundToInt(), (g0 * (1 - ek) + mg * ek).roundToInt(), (b0 * (1 - ek) + mb * ek).roundToInt())
        }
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
