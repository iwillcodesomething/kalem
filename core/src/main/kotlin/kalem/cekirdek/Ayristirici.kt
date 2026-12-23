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
    /** Yazma davranışı ölçümü (V2): aralıklar, taban oynaması, satır eğimi. */
    val stilOlcumu: Stil.Olcum = Stil.Olcum(emptyList(), emptyList()),
    /** Yalnızca ölçüm için (V3): her harfin işlenmiş görüntüde hangi mürekkep piksellerinden kesildiği. */
    val tani: KesimTanisi? = null,
) {
    val basariliSatir get() = satirlar.count { it.basarili }
}

/** Ölçüm tanısı: işlenmiş görüntünün boyutu, küçültme oranı, düzeltilen eğim ve mürekkep maskesi. */
class KesimTanisi(val en: Int, val boy: Int, val olcek: Float, val egim: Float, val murekkep: BooleanArray, val harfler: List<HarfKesimi>)

/** Bir harfin kesildiği pikseller (işlenmiş görüntüde y·en + x). [satir] ve [sira] metindeki yeridir (boşluklar sayılmaz). */
class HarfKesimi(val satir: Int, val sira: Int, val karakter: Char, val pikseller: IntArray)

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
 * Harfler birbirine bağlıysa (bitişik yazı) satır [Bitisik] ile bölünür (V3).
 */
object Ayristirici {
    const val ISLEME_UZUN_KENAR = 2000
    /** Bitişik satırlarda harf genişliklerini sayfadan öğrenme turu sayısı. */
    /** Bağ yönü harfin kendi mürekkebinden (K-30); kapatılırsa kesimdeki iki yanlı yön (1.3). Yalnızca ölçüm için. */
    internal var TEK_YANLI_YON = System.getProperty("kalem.ikiYanli") == null
    internal var BITISIK_OGRENME_TURU = (System.getProperty("kalem.tur") ?: "1").toInt()

    private val TABAN_HARFLERI: Set<Char> =
        ("abcdefhiklmnorstuvwxzıöü" + "ABCDEFGHIJKLMNOPRSTUVYZQWXÖÜĞİ" + "0123456789" + ".:!?").toSet()
    private val X_HARFLERI: Set<Char> = "acemnorsuvwxz".toSet()
    private val YUKSEK: Set<Char> = (OrnekMetin.BUYUK + OrnekMetin.RAKAM + "QWX").toSet()

    private class Grup(val parcalar: MutableList<Bilesen>, var kesX0: Int = Int.MIN_VALUE, var kesX1: Int = Int.MAX_VALUE) {
        var x0 = 0; var y0 = 0; var x1 = 0; var y1 = 0; var alan = 0
        var buyuk = false
        /** Bitişik yazıda eğik kesim (V3): u = x − egik·(yRef − y) değeri [u0, u1] aralığında olan pikseller. */
        var egik = 0f; var yRef = 0f
        var u0 = Float.NEGATIVE_INFINITY; var u1 = Float.POSITIVE_INFINITY
        val en get() = x1 - x0 + 1
        val boy get() = y1 - y0 + 1
        val mx get() = (x0 + x1) / 2f
        val my get() = (y0 + y1) / 2f
        val egikKesimli get() = u0 > Float.NEGATIVE_INFINITY || u1 < Float.POSITIVE_INFINITY
        /** Bağlantıya göre dağıtılmış pikseller (V3); varsa eğik kesim yerine bu kullanılır. */
        var ozel: Set<Int>? = null
        /** Bitişik yazıda komşu harfle bağ noktaları (işlenen görüntü koordinatı). */
        var giris: BagNoktasi? = null
        var cikis: BagNoktasi? = null

        fun icerir(x: Int, y: Int, harita: EtiketHaritasi, etiketler: Set<Int>): Boolean {
            if (x < kesX0 || x > kesX1 || x < 0 || y < 0 || x >= harita.en || y >= harita.boy) return false
            if (harita.etiket[y * harita.en + x] !in etiketler) return false
            ozel?.let { return (y * harita.en + x) in it }
            if (egikKesimli) {
                val u = x - egik * (yRef - y)
                if (u < u0 || u >= u1) return false
            }
            return true
        }

        fun guncelle(harita: EtiketHaritasi? = null) {
            x0 = Int.MAX_VALUE; y0 = Int.MAX_VALUE; x1 = Int.MIN_VALUE; y1 = Int.MIN_VALUE; alan = 0
            for (p in parcalar) {
                x0 = min(x0, max(p.x0, kesX0)); x1 = max(x1, min(p.x1, kesX1))
                y0 = min(y0, p.y0); y1 = max(y1, p.y1); alan += p.alan
            }
            if ((egikKesimli || ozel != null) && harita != null) {
                // Eğik dilimin gerçek sınırları: yalnızca dilimdeki pikseller.
                val etiketler = parcalar.map { it.etiket }.toSet()
                var a0 = Int.MAX_VALUE; var b0 = Int.MAX_VALUE; var a1 = Int.MIN_VALUE; var b1 = Int.MIN_VALUE; var n = 0
                for (y in y0..y1) for (x in x0..x1) if (icerir(x, y, harita, etiketler)) {
                    a0 = min(a0, x); a1 = max(a1, x); b0 = min(b0, y); b1 = max(b1, y); n++
                }
                if (n > 0) { x0 = a0; x1 = a1; y0 = b0; y1 = b1; alan = n }
            }
        }
    }

    fun ayristir(en: Int, boy: Int, argb: IntArray, metin: String): AyristirmaSonucu =
        ayristir(GriGoruntu.argbden(en, boy, argb), metin)

    fun ayristir(giris: GriGoruntu, metin: String, taniTopla: Boolean = false): AyristirmaSonucu {
        val uyarilar = ArrayList<String>()
        val hamSatirlar = metin.lines().filter { s -> s.any { !it.isWhitespace() } }
        val beklenenler = hamSatirlar.map { s -> s.filterNot { it.isWhitespace() } }
        // Her satırda, boşluk sonrası gelen (yeni kelimeyi başlatan) harflerin sırası.
        val kelimeBaslari = hamSatirlar.map { s ->
            val l = ArrayList<Boolean>()
            var bosluk = false
            for (c in s) {
                if (c.isWhitespace()) bosluk = true else { l.add(bosluk && l.isNotEmpty()); bosluk = false }
            }
            l
        }
        if (beklenenler.isEmpty()) return AyristirmaSonucu(emptyList(), emptyList(), 0f, listOf("Fotoğrafta ne yazdığını yazmalısın."))

        val (kucuk, olcek) = Islem.kucult(giris, ISLEME_UZUN_KENAR)
        var n = Islem.arkaPlaniDuzelt(kucuk)
        val r = max(12, max(n.en, n.boy) / 80)
        var m = Islem.murekkep(n, r)
        // Eğim yalnızca yazı bloğundan ölçülür; kâğıt dışı nesneler (kablo, masa, spiral delikleri) karıştırmasın.
        val ilkHarita = Bilesenler.bul(m, n.en, n.boy)
        val ilkYazi = metinParcalari(ilkHarita, m, n.en, n.boy, Islem.kalemKalinligi(m, n.en, n.boy))
        val egim = Islem.egimBul(yalnizca(ilkHarita, ilkYazi), n.en, n.boy)
        if (abs(egim) >= 0.25f) {
            n = Islem.dondur(n, egim, 1f)
            m = Islem.murekkep(n, r)
        }
        val kalinlik = Islem.kalemKalinligi(m, n.en, n.boy)
        val harita = Bilesenler.bul(m, n.en, n.boy)
        val parcalar = metinParcalari(harita, m, n.en, n.boy, kalinlik)
        val enAzAlan = max(6f, 0.6f * kalinlik * kalinlik)
        if (parcalar.size < 3) {
            return AyristirmaSonucu(emptyList(), emptyList(), egim, listOf("Fotoğrafta yazı bulunamadı. Işığı ve odağı kontrol et."))
        }
        val alanlar = parcalar.map { it.alan }.sorted()
        val ortAlan = alanlar[alanlar.size / 2].toFloat()
        val buyukMu = BooleanArray(parcalar.size) { parcalar[it].alan >= 0.3f * ortAlan }
        val boylar = parcalar.indices.filter { buyukMu[it] }.map { parcalar[it].boy }.sorted()
        val h = max(boylar[boylar.size / 2].toFloat(), yaziBoyu(parcalar))

        // --- 1) Parçaları harf gruplarına topla ---
        val uf = BirlesimBul(parcalar.size)
        for (i in parcalar.indices) for (j in i + 1 until parcalar.size) {
            if (!buyukMu[i] || !buyukMu[j]) continue
            val a = parcalar[i]; val b = parcalar[j]
            val ortusme = min(a.x1, b.x1) - max(a.x0, b.x0) + 1
            val dikeyBosluk = max(0, max(a.y0, b.y0) - min(a.y1, b.y1))
            val birlesikBoy = max(a.y1, b.y1) - min(a.y0, b.y0) + 1
            // Üst üste duran iki parça (":", ";", "!", "?", "i" gibi) tek harftir; iki ayrı satırın harfleri değil.
            if (ortusme >= 0.6f * min(a.en, b.en) && (dikeyBosluk <= 0.25f * h || (dikeyBosluk <= 0.5f * h && birlesikBoy <= 1.7f * h))) {
                uf.birlestir(i, j)
            }
        }
        // Ön satır bantları (büyük parçalardan): bir satırın taban bandında duran nokta/virgül, alt satırdaki
        // harfin şapkası sayılmasın.
        val onBantlar = run {
            val b = parcalar.indices.filter { buyukMu[it] }.map { parcalar[it] }.sortedBy { it.my }
            val kumeler = ArrayList<MutableList<Bilesen>>()
            var onceki = Float.NEGATIVE_INFINITY
            for (p in b) {
                if (kumeler.isEmpty() || p.my - onceki > 0.6f * h) kumeler.add(mutableListOf())
                kumeler.last().add(p); onceki = p.my
            }
            kumeler.filter { it.size >= 3 }.map { k ->
                k.map { it.y0 }.sorted()[k.size / 2].toFloat() to k.map { it.y1 }.sorted()[k.size / 2].toFloat()
            }
        }
        fun bant(y: Float): Int = onBantlar.indexOfFirst { (u, a) -> y >= u && y <= a + 0.15f * h }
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
                val sb = bant(s.my)
                if (sb >= 0 && dikeyBosluk > 0 && sb != bant(p.my)) continue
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
        // Yalnızca minik parçalardan oluşan gruplar kirdir; ancak bir satır bandının içinde duran tek nokta
        // (satır başındaki "." gibi) noktalamadır.
        gruplarHarita.values.forEach { it.guncelle() }
        val gruplar = gruplarHarita.values.filter { g ->
            g.parcalar.any { it.alan >= enAzAlan } ||
                (bant(g.my) >= 0 && g.parcalar.sumOf { it.alan } >= 0.5f * enAzAlan)
        }

        // --- 2) Satırlara ayır ---
        val buyukler = gruplar.filter { it.buyuk }.sortedBy { it.my }
        val satirlar = ArrayList<MutableList<Grup>>()
        var oncekiMy = Float.NEGATIVE_INFINITY
        for (g in buyukler) {
            if (satirlar.isEmpty() || g.my - oncekiMy > 0.6f * h) satirlar.add(mutableListOf())
            satirlar.last().add(g)
            oncekiMy = g.my
        }
        // Bitişik yazıda aynı satırın kelimelerinin ortası inen/çıkan harflere göre oynar; dikeyde büyük ölçüde
        // örtüşen ardışık iki küme aynı satırdır (V3).
        run {
            var i = 0
            while (i < satirlar.size - 1) {
                val a = satirlar[i]; val b = satirlar[i + 1]
                val au = a.minOf { it.y0 }; val aa = a.maxOf { it.y1 }
                val bu = b.minOf { it.y0 }; val ba = b.maxOf { it.y1 }
                val ortusme = min(aa, ba) - max(au, bu)
                if (ortusme >= 0.5f * min(aa - au, ba - bu)) { a.addAll(b); satirlar.removeAt(i + 1) } else i++
            }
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
        if (System.getProperty("kalem.tani") != null) {
            println("bulunan satırlar: " + satirlar.joinToString { s -> "${s.size}@${s.map { it.my }.average().toInt()}" } + " h=$h")
        }

        // --- 3) Satırları metinle eşle (dinamik programlama) ---
        // Bitişik yazıda satırın parça sayısı harf sayısına değil kelime sayısına yakındır (V3).
        val kelimeSayilari = kelimeBaslari.map { l -> 1 + l.count { it } }
        val eslesme = satirEsle(satirlar.map { it.size }, beklenenler.map { it.length }, kelimeSayilari)

        // Mürekkep koyuluğu: yalnızca yazı parçalarının piksellerinden (kablo, gölge gibi koyu nesneler
        // ölçüyü bozup harfleri soluk göstermesin) 15. yüzdelik.
        val yaziMaskesi = yalnizca(harita, parcalar)
        val murekkepDegerleri = ArrayList<Float>()
        for (i in m.indices step 2) if (yaziMaskesi[i]) murekkepDegerleri.add(n.v[i])
        murekkepDegerleri.sort()
        val murekkep = if (murekkepDegerleri.isEmpty()) 0.2f else murekkepDegerleri[(murekkepDegerleri.size * 0.15f).toInt()]
        val koyuluk = max(0.15f, 1f - murekkep)

        // Bitişik satırlar için ilk geçiş: yazarın harf genişliklerini sayfadan öğren (V3).
        var ogrenilen: Map<Char, Float> = emptyMap()
        repeat(BITISIK_OGRENME_TURU) {
            val ilk = ArrayList<Pair<String, Bitisik.Sonuc>>()
            for ((ji, beklenen) in beklenenler.withIndex()) {
                val si = eslesme[ji]
                if (si < 0 || satirlar[si].size >= beklenen.length) continue
                val r = Bitisik.bol(satirlar[si].map { leke(it) }, harita, beklenen, kelimeBaslari[ji], kalinlik, ogrenilen) ?: continue
                ilk.add(beklenen to r)
            }
            if (ilk.isEmpty()) return@repeat
            ogrenilen = Bitisik.genislikleriOgren(ilk)
        }

        val glifler = ArrayList<Glif>()
        val raporlar = ArrayList<SatirRaporu>()
        val olcumler = ArrayList<Pair<Int, Stil.SatirOlcumu>>()
        val kesimler = ArrayList<HarfKesimi>()
        for ((ji, beklenen) in beklenenler.withIndex()) {
            val si = eslesme[ji]
            if (si < 0) {
                raporlar.add(SatirRaporu(ji + 1, beklenen, 0, false, "Bu satır fotoğrafta bulunamadı."))
                continue
            }
            val satir = satirlar[si].toMutableList()
            val ilkSayi = satir.size
            if (System.getProperty("kalem.tani") != null) {
                println("satır ${ji + 1} '$beklenen': " + satir.joinToString { "[${it.x0}-${it.x1},${it.y0}-${it.y1} a=${it.alan}${if (it.buyuk) "" else " k"}]" })
            }
            if (satir.size < beklenen.length) {
                // Parça harften az: harfler birbirine bağlı (bitişik yazı). Önce bitişik bölme, olmazsa eski onarım.
                val b = bitisikBol(satir, beklenen, kelimeBaslari[ji], harita, kalinlik, ogrenilen)
                if (b != null) { satir.clear(); satir.addAll(b) } else onar(satir, beklenen.length, harita, h)
            } else {
                onar(satir, beklenen.length, harita, h)
            }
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
            // Taban çizgisi satır boyunca hafif eğik olabilir (elle yazılan satır kayar): tabana oturan harflerin
            // alt uçlarına doğru uydurulur, aykırılar atılıp yeniden uydurulur.
            val tabanNoktalari = satir.indices.filter { beklenen[it] in TABAN_HARFLERI }.map { satir[it].mx to satir[it].y1.toFloat() }
            val tabanDogrusu = tabanDogrusu(tabanNoktalari, h)
            val yedekTaban = ortanca(tabanNoktalari.map { it.second }) ?: ortanca(satir.map { it.y1.toFloat() })!!
            fun taban(x: Float): Float = tabanDogrusu?.let { (a, b) -> a + b * x } ?: yedekTaban
            val xler = satir.indices.filter { beklenen[it] in X_HARFLERI }.map { satir[it].boy.toFloat() }
            val yuksekler = satir.indices.filter { beklenen[it] in YUKSEK }.map { satir[it].boy.toFloat() }
            val xy = ortanca(xler) ?: ortanca(yuksekler)?.times(0.62f) ?: (h * 0.6f)
            var kesilen = 0
            for ((k, g) in satir.withIndex()) {
                // Tabana oturan harf kendi alt ucunu taban sayar: elle yazılan satırın iniş çıkışı harfe yapışıp
                // her kullanımda tekrarlanmasın (doğal oynamayı yazıcı ayrıca ekler). Diğerleri satır çizgisini kullanır.
                val tb = if (beklenen[k] in TABAN_HARFLERI) g.y1.toFloat() else taban(g.mx)
                val glif = kes(g, beklenen[k], n, harita, tb, xy, koyuluk)
                if (glif != null) {
                    glifler.add(glif); kesilen++
                }
                if (taniTopla) kesimler.add(HarfKesimi(ji, k, beklenen[k], pikseller(g, harita)))
            }
            raporlar.add(SatirRaporu(ji + 1, beklenen, ilkSayi, true, if (ilkSayi != beklenen.length) "Düzeltilerek eşlendi." else ""))
            olcumler.add(ji to satirOlc(satir, beklenen, kelimeBaslari[ji], xy, xler.size >= 3, tabanDogrusu, ::taban, n.en))
        }
        if (raporlar.none { it.basarili }) {
            uyarilar.add("Hiçbir satır eşlenemedi. Harfler arasında boşluk bırakıp satırları ayrı yazdığından emin ol.")
        }
        if (kalinlik >= 12f) uyarilar.add("Kalem çok kalın görünüyor; tükenmez ya da ince uçlu kalem daha iyi sonuç verir.")
        val tani = if (taniTopla) KesimTanisi(n.en, n.boy, olcek, egim, m, kesimler) else null
        return AyristirmaSonucu(glifler, raporlar, egim, uyarilar, Stil.Olcum(olcumler.map { it.second }, satirAraliklari(olcumler)), tani)
    }

    private fun pikseller(g: Grup, harita: EtiketHaritasi): IntArray {
        val etiketler = g.parcalar.map { it.etiket }.toSet()
        val l = ArrayList<Int>()
        for (y in g.y0..g.y1) for (x in max(g.x0, g.kesX0)..min(g.x1, g.kesX1)) {
            if (g.icerir(x, y, harita, etiketler)) l.add(y * harita.en + x)
        }
        return l.toIntArray()
    }

    /** Bitişik satırı [Bitisik] ile harflere böler; her harf için eğik kesimli bir grup döner. */
    private fun leke(g: Grup) = Bitisik.Leke(g.parcalar.map { it.etiket }.toSet(), g.x0, g.y0, g.x1, g.y1)

    private fun bitisikBol(
        satir: List<Grup>, beklenen: String, kelimeBasi: List<Boolean>, harita: EtiketHaritasi, kalinlik: Float,
        genislikler: Map<Char, Float>,
    ): List<Grup>? {
        val sonuc = Bitisik.bol(satir.map { leke(it) }, harita, beklenen, kelimeBasi, kalinlik, genislikler) ?: return null
        if (System.getProperty("kalem.tani") != null) {
            println("bitişik '$beklenen': eğik=${sonuc.egik} xh=${sonuc.xh} maliyet=${sonuc.maliyet}")
        }
        return sonuc.dilimler.map { d ->
            val parcalar = (d.ilk..d.son).flatMap { satir[it].parcalar }.distinct().toMutableList()
            val g = Grup(parcalar)
            g.egik = sonuc.egik; g.yRef = sonuc.yRef; g.u0 = d.u0; g.u1 = d.u1
            d.pikseller?.let { g.ozel = it.toHashSet() }
            g.giris = d.giris; g.cikis = d.cikis
            g.buyuk = true
            g.guncelle(harita)
            g
        }
    }

    private fun satirOlc(
        satir: List<Grup>, beklenen: String, kelimeBasi: List<Boolean>, xy: Float, xyGuvenilir: Boolean,
        dogru: Pair<Float, Float>?, taban: (Float) -> Float, sayfaEni: Int,
    ): Stil.SatirOlcumu {
        val harf = ArrayList<Stil.HarfBoslugu>()
        val kelime = ArrayList<Float>()
        val ayrik = ArrayList<Float>()
        // Kelime numarası ve uzunluğu: örnek sayfadaki tek harflik "kelimeler" arasındaki boşluk gerçek kelime
        // aralığı değildir (harfler kasten ayrı yazılır), ayrı tutulur.
        val kelimeNo = IntArray(satir.size)
        for (k in 1 until satir.size) kelimeNo[k] = kelimeNo[k - 1] + if (kelimeBasi.getOrElse(k) { false }) 1 else 0
        val uzunluk = kelimeNo.toList().groupingBy { it }.eachCount()
        for (k in 1 until satir.size) {
            val b = (satir[k].x0 - satir[k - 1].x1 - 1) / xy
            if (kelimeNo[k] == kelimeNo[k - 1]) harf.add(Stil.HarfBoslugu(beklenen[k - 1], beklenen[k], b))
            else if (uzunluk[kelimeNo[k]]!! >= 2 && uzunluk[kelimeNo[k - 1]]!! >= 2) kelime.add(b)
            else ayrik.add(b)
        }
        val artiklar = if (dogru == null) emptyList() else
            satir.indices.filter { beklenen[it] in TABAN_HARFLERI && beklenen[it] !in ".:!?" }.map { (satir[it].y1 - taban(satir[it].mx)) / xy }
        val egimDerece = dogru?.let { Math.toDegrees(kotlin.math.atan(it.second.toDouble())).toFloat() }
        return Stil.SatirOlcumu(
            xy = xy, xyGuvenilir = xyGuvenilir, tabanY = taban(sayfaEni / 2f), solX = satir.first().x0 / xy,
            egimDerece = egimDerece, harfBosluklari = harf, kelimeBosluklari = kelime, ayrikBosluklar = ayrik, tabanArtiklari = artiklar,
        )
    }

    /** Ardışık iki satırın taban çizgileri arasındaki uzaklık, x yüksekliği cinsinden. */
    private fun satirAraliklari(olcumler: List<Pair<Int, Stil.SatirOlcumu>>): List<Float> {
        val l = ArrayList<Float>()
        for (i in 1 until olcumler.size) {
            val (ja, a) = olcumler[i - 1]; val (jb, b) = olcumler[i]
            if (jb != ja + 1) continue
            val d = (b.tabanY - a.tabanY) / ((a.xy + b.xy) / 2f)
            if (d > 1f) l.add(d)
        }
        return l
    }

    /**
     * Mürekkep parçalarından yazıya ait olanları seçer:
     * 1. Çok küçük kırıntıları ve dev parçaları atar.
     * 2. Kalem izinden çok daha kalın dolu lekeleri (spiral delikleri, kablo, gölge) atar.
     * 3. Birbirine yakın parçaları kümeler ve en kalabalık kümeyi (yazı bloğunu) bırakır.
     */
    internal fun metinParcalari(harita: EtiketHaritasi, m: BooleanArray, en: Int, boy: Int, kalinlik: Float): List<Bilesen> {
        val enAzAlan = max(6f, 0.6f * kalinlik * kalinlik)
        val adaylar = harita.bilesenler.filter {
            it.alan >= enAzAlan && it.en < en * 0.5f && it.boy < boy * 0.3f
        }
        // Hafif basılmış nokta ve şapkalar (ö, ü, i noktası) enAzAlan'dan küçük olabilir; yazı bloğu bulunduktan
        // sonra bloğun içindeki minik parçalar ayrıca eklenir, harfe bağlanamayanları ayrıştırıcı atar.
        val minikler = harita.bilesenler.filter { it.alan >= 3 && it.alan < enAzAlan }
        if (adaylar.size < 3) return adaylar
        // Kalınlık denetimi: (2r+1)² kutusu tamamen mürekkep olan pikseller "dolu" sayılır.
        val rr = max(2, (kalinlik * 1.3f).roundToInt())
        val tablo = IntArray((en + 1) * (boy + 1))
        for (y in 0 until boy) {
            var satir = 0
            for (x in 0 until en) {
                if (m[y * en + x]) satir++
                tablo[(y + 1) * (en + 1) + x + 1] = tablo[y * (en + 1) + x + 1] + satir
            }
        }
        fun kutu(x0: Int, y0: Int, x1: Int, y1: Int) =
            tablo[(y1 + 1) * (en + 1) + x1 + 1] - tablo[y0 * (en + 1) + x1 + 1] - tablo[(y1 + 1) * (en + 1) + x0] + tablo[y0 * (en + 1) + x0]
        val tam = (2 * rr + 1) * (2 * rr + 1)
        val ince = adaylar.filter { b ->
            // Nokta, virgül, kalın bastırılmış kısa çizgi gibi küçük dolu işaretler yazıya aittir; yalnızca büyük lekeler elenir.
            if (min(b.en, b.boy) <= 4f * kalinlik) return@filter true
            var dolu = 0
            var y = max(rr, b.y0)
            while (y <= min(boy - 1 - rr, b.y1)) {
                var x = max(rr, b.x0)
                while (x <= min(en - 1 - rr, b.x1)) {
                    if (harita.etiket[y * en + x] == b.etiket && kutu(x - rr, y - rr, x + rr, y + rr) == tam) dolu++
                    x++
                }
                y++
            }
            dolu <= 0.12f * b.alan
        }
        if (ince.size < 3) return ince
        val boylar = ince.map { it.boy }.sorted()
        val h = yaziBoyu(ince)
        // Yakınlık kümeleri: yatayda 3h, dikeyde 2.5h'den yakın parçalar aynı kümede.
        val sirali = ince.sortedBy { it.x0 }
        val uf = BirlesimBul(sirali.size)
        for (i in sirali.indices) {
            val a = sirali[i]
            for (j in i + 1 until sirali.size) {
                val b = sirali[j]
                if (b.x0 - a.x1 > 3f * h) break
                val dy = max(0, max(a.y0, b.y0) - min(a.y1, b.y1))
                if (dy <= 2.5f * h) uf.birlestir(i, j)
            }
        }
        val kumeler = sirali.indices.groupBy { uf.bul(it) }
        // Yazı bloğu: makul boyda (h'nin 0.4–2.5 katı) en çok parçayı taşıyan küme.
        fun makul(k: List<Int>) = k.count { sirali[it].boy in (0.4f * h).toInt()..(2.5f * h).toInt() }
        val enIyi = kumeler.values.maxByOrNull { makul(it) } ?: return ince
        // Satır aralığı geniş yazılmış sayfada her satır ayrı küme olabilir: bloğun üstünde/altında, onunla yatayda
        // örtüşen ve satıra benzeyen (en az 3 makul parça, eni boyundan belirgin büyük) kümeler de bloğa katılır.
        // Spiral delikleri gibi dikey diziler ya da tek başına duran nesneler katılmaz.
        val blokIndisleri = enIyi.toMutableList()
        val kalan = kumeler.values.filter { it !== enIyi }.toMutableList()
        var degisti = true
        while (degisti) {
            degisti = false
            val b = blokIndisleri.map { sirali[it] }
            val x0 = b.minOf { it.x0 }; val x1 = b.maxOf { it.x1 }; val y0 = b.minOf { it.y0 }; val y1 = b.maxOf { it.y1 }
            val it2 = kalan.iterator()
            while (it2.hasNext()) {
                val k = it2.next()
                if (makul(k) < 3) continue
                val p = k.map { sirali[it] }
                val kx0 = p.minOf { it.x0 }; val kx1 = p.maxOf { it.x1 }; val ky0 = p.minOf { it.y0 }; val ky1 = p.maxOf { it.y1 }
                val kEn = kx1 - kx0 + 1; val kBoy = ky1 - ky0 + 1
                if (kEn < 1.5f * kBoy) continue
                val ortusme = min(x1, kx1) - max(x0, kx0) + 1
                if (ortusme < 0.3f * min(kEn, x1 - x0 + 1)) continue
                val bosluk = max(0, max(y0, ky0) - min(y1, ky1))
                if (bosluk > 6f * h) continue
                blokIndisleri.addAll(k); it2.remove(); degisti = true
            }
        }
        val secili = blokIndisleri.map { sirali[it] }
        // Bloğun dışında kalan ama ona çok yakın tek tük parçalar (uzak nokta, kesme işareti) da eklenir.
        val bx0 = secili.minOf { it.x0 } - h; val bx1 = secili.maxOf { it.x1 } + h
        val by0 = secili.minOf { it.y0 } - h; val by1 = secili.maxOf { it.y1 } + h
        val kume = blokIndisleri.toSet()
        val ekler = sirali.indices.filter { it !in kume }.map { sirali[it] }.filter {
            it.x0 >= bx0 && it.x1 <= bx1 && it.y0 >= by0 && it.y1 <= by1 && it.boy <= 2.5f * h && it.en <= 3f * h
        }
        val minikEk = minikler.filter { it.x0 >= bx0 && it.x1 <= bx1 && it.y0 >= by0 && it.y1 <= by1 }
        return secili + ekler + minikEk
    }

    /**
     * Yazı boyu: parça boylarının ortancası, ama nokta ve şapka gibi küçük işaretler sayılmadan (alanı, parçaların
     * dörtte üçünden büyük olanın onda birinden az olanlar). Bitişik yazıda parçaların çoğu noktadır, kelimeler
     * ise az ama büyüktür (V3); ayrık harfli sayfada bu ölçü harf boyunu verir.
     */
    private fun yaziBoyu(p: List<Bilesen>): Float {
        if (p.isEmpty()) return 4f
        val alanlar = p.map { it.alan }.sorted()
        val esik = 0.1f * alanlar[(alanlar.size * 3) / 4]
        val boylar = p.filter { it.alan >= esik }.map { it.boy }.sorted()
        if (boylar.isEmpty()) return 4f
        return boylar[boylar.size / 2].toFloat().coerceAtLeast(4f)
    }

    private fun yalnizca(harita: EtiketHaritasi, parcalar: List<Bilesen>): BooleanArray {
        val etiketler = HashSet<Int>(parcalar.map { it.etiket })
        return BooleanArray(harita.etiket.size) { harita.etiket[it] in etiketler }
    }

    /** y = a + b·x doğrusu; en az 3 nokta, eğim sınırlı. Aykırı noktalar (0.25h'den uzak) bir kez atılır. */
    internal fun tabanDogrusu(noktalar: List<Pair<Float, Float>>, h: Float): Pair<Float, Float>? {
        fun uydur(p: List<Pair<Float, Float>>): Pair<Float, Float>? {
            if (p.size < 3) return null
            val mx = p.map { it.first }.average().toFloat(); val my = p.map { it.second }.average().toFloat()
            var sxx = 0f; var sxy = 0f
            for ((x, y) in p) { sxx += (x - mx) * (x - mx); sxy += (x - mx) * (y - my) }
            if (sxx < 1f) return null
            val b = (sxy / sxx).coerceIn(-0.08f, 0.08f)
            return (my - b * mx) to b
        }
        val ilk = uydur(noktalar) ?: return null
        val temiz = noktalar.filter { (x, y) -> abs(y - (ilk.first + ilk.second * x)) <= 0.25f * h }
        return uydur(temiz) ?: ilk
    }

    private fun ortanca(l: List<Float>): Float? = if (l.isEmpty()) null else l.sorted()[l.size / 2]

    /** Bulunan satır sayılarını beklenen satır uzunluklarına sıralı olarak eşler. Sonuç: beklenen -> bulunan (ya da -1). */
    internal fun satirEsle(bulunan: List<Int>, beklenen: List<Int>, kelimeler: List<Int>? = null): IntArray {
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
                var fark = abs(bulunan[i - 1] - e) / max(1.0, e)
                if (kelimeler != null) {
                    // Bitişik: her kelime (ve ayrı noktalama) bir parça; birkaç kopukluk olabilir.
                    val k = kelimeler[j - 1].toDouble()
                    if (bulunan[i - 1] >= k && bulunan[i - 1] < e) fark = min(fark, 0.5 * (bulunan[i - 1] - k) / max(1.0, e))
                }
                val c = d[i - 1][j - 1] + min(2.5, fark * 3.0)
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
        fun icinde(x: Int, y: Int): Boolean = g.icerir(x, y, harita, etiketler)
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
        // Bağ koşusu bazen komşu harfin çizgisinden seçilir ve nokta bu harfin kutusunun dışına düşer: o zaman
        // bağ noktası yok sayılır (bağ çizgisi harften uzak bir yere çekilmesin).
        // Bağ yönü bu harfin kendi mürekkebinden (tek yandan, vuruş maskesiyle) yeniden ölçülür (K-30): bağ eğrisi iki
        // ucunda da kendi harfinin çizgisini sürdürsün. Ölçülemezse kesimdeki iki yanlı yön kalır.
        val sutunlar by lazy {
            val m = Vuruslar.maske(Glif(c, gen, gboy, alfa, taban - gy0, xy, 0))
            val l = HashMap<Int, MutableList<Int>>()
            for (y in 0 until gboy) for (x in 0 until gen) if (m[y * gen + x]) l.getOrPut(x) { ArrayList() }.add(y)
            l as Map<Int, List<Int>>
        }
        fun yerel(b: BagNoktasi?) = b?.let {
            val lx = it.x - gx0; val ly = it.y - gy0
            val tek = if (TEK_YANLI_YON) Bitisik.bagYonu(sutunlar, lx, ly, xy, Bitisik.TEK_YAN_PENCERE) else Float.NaN
            BagNoktasi(lx, ly, it.kalinlik, if (tek.isNaN()) it.yon else tek)
        }?.takeIf { it.x >= 0f && it.y >= 0f && it.x < gen && it.y < gboy }
        return Glif(c, gen, gboy, alfa, taban - gy0, xy, 0, yerel(g.giris), yerel(g.cikis))
    }
}
