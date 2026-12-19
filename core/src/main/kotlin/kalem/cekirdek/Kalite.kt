package kalem.cekirdek

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max

/**
 * Harf yazılışlarının kalitesi (V2.1, docs/KARARLAR.md K-18).
 *
 * Aynı harfin en az üç yazılışı varsa her biri kardeşleriyle karşılaştırılır. Kardeşlerinden açıkça
 * ayrılan yazılış (parçası eksik ya da fazla, boyu çok farklı, satırdan kaymış; beş ve daha çok
 * yazılışta biçimi de çok farklı) çıktıda kullanılmaz. Harfin en az bir yazılışı her zaman kalır.
 *
 * Bu yalnızca bariz bozuklukları yakalar. "Bunu kötü yazmışım" gibi bir yargıyı ancak yazan
 * verebilir; onun için kullanıcı bir yazılışı profilden çıkarabilir ([HarfBankasi.cikar]).
 */
object Kalite {

    enum class Sorun(val aciklama: String) {
        PARCA("parçası eksik ya da fazla"),
        BOY("boyu diğerlerinden çok farklı"),
        TABAN("satır çizgisinden kaymış"),
        BICIM("biçimi diğerlerinden çok farklı"),
    }

    /** [benzerlik]: kardeşlerine ortalama biçim benzerliği (tek yazılışta 1). */
    class Degerlendirme(val benzerlik: Float, val sorunlar: List<Sorun>, val kullan: Boolean)

    /** Bu eşikler docs/KARARLAR.md K-18'de gerekçeleriyle yazılı; Python becerisinde de aynıdır. */
    const val BOY_ESIGI = 0.405f        // ln(1.5)
    const val TABAN_ESIGI = 0.35f       // x yüksekliği cinsinden
    const val BICIM_FARKI = 0.15f
    const val BICIM_TABANI = 0.60f

    /** En az iki parçalı olması gereken karakterler (gövde ve nokta/işaret). */
    const val NOKTALI = "ijöüİÖÜ!?:;"

    /** Mürekkebin kutusu (eşik 25/255): x0, y0, x1, y1. */
    fun murekkepKutusu(g: Glif): IntArray {
        var x0 = g.en; var y0 = g.boy; var x1 = -1; var y1 = -1
        for (y in 0 until g.boy) for (x in 0 until g.en) if ((g.alfa[y * g.en + x].toInt() and 255) > 25) {
            if (x < x0) x0 = x
            if (x > x1) x1 = x
            if (y < y0) y0 = y
            if (y > y1) y1 = y
        }
        return if (x1 < 0) intArrayOf(0, 0, g.en - 1, g.boy - 1) else intArrayOf(x0, y0, x1, y1)
    }

    /** Koyu mürekkepteki parça sayısı; en büyük parçanın 1/25'inden küçük kırıntılar sayılmaz. */
    fun parcaSayisi(g: Glif): Int {
        var enKoyu = 0
        for (v in g.alfa) enKoyu = max(enKoyu, v.toInt() and 255)
        val esik = max(25, enKoyu * 2 / 5)
        val m = BooleanArray(g.alfa.size) { (g.alfa[it].toInt() and 255) >= esik }
        val h = Bilesenler.bul(m, g.en, g.boy)
        val enBuyuk = h.bilesenler.maxOfOrNull { it.alan } ?: return 0
        return h.bilesenler.count { it.alan >= max(4, enBuyuk / 25) }
    }

    fun degerlendir(liste: List<Glif>): List<Degerlendirme> {
        val n = liste.size
        if (n < 3) return List(n) { Degerlendirme(1f, emptyList(), true) }
        val vek = liste.map { Benzerlik.vektor(it) }
        val kutular = liste.map { murekkepKutusu(it) }
        val boylar = liste.indices.map { (kutular[it][3] - kutular[it][1] + 1) / liste[it].xYukseklik }
        val tabanlar = liste.indices.map { (kutular[it][3] + 1 - liste[it].tabanY) / liste[it].xYukseklik }
        val tepeler = liste.indices.map { (kutular[it][1] - liste[it].tabanY) / liste[it].xYukseklik }
        val parcalar = liste.map { parcaSayisi(it) }
        val benz = FloatArray(n)
        for (i in 0 until n) {
            var t = 0.0
            for (j in 0 until n) if (j != i) t += Benzerlik.ncc(vek[i], vek[j])
            benz[i] = (t / (n - 1)).toFloat()
        }
        val benzOrtanca = ortanca(benz.toList())
        val sorunlar = (0 until n).map { i ->
            val digerleri = (0 until n).filter { it != i }
            val s = ArrayList<Sorun>()
            // Parça eksik: noktalı harfte noktanın kesilmemesi (ör. noktasız kalmış i). Parça fazla: noktasız
            // harfte kardeşlerinin çoğundan çok parça (kırık çizgi, leke). Noktalı harflerde nokta sayısı
            // kişiden kişiye değiştiği için (iki nokta yerine çizgi) fazlası sorun sayılmaz.
            if (liste[i].karakter in NOKTALI) {
                if (parcalar[i] < 2) s.add(Sorun.PARCA)
            } else {
                val p = digerleri.groupingBy { parcalar[it] }.eachCount().maxWith(compareBy<Map.Entry<Int, Int>> { it.value }.thenBy { -it.key })
                if (p.value >= 2 && p.value * 2 > digerleri.size && parcalar[i] > p.key) s.add(Sorun.PARCA)
            }
            // Boy ve taban: bu yazılış kardeşlerinden uzak, kardeşleri de kendi aralarında yakın olmalı;
            // yoksa hangisinin ayrıksı olduğu belli değildir.
            val lnBoy = digerleri.map { ln(boylar[it]) }
            if (abs(ln(boylar[i]) - ortanca(lnBoy)) > BOY_ESIGI && yayilim(lnBoy) <= BOY_ESIGI) s.add(Sorun.BOY)
            // Taban: harfin hem altı hem üstü aynı yöne kaymışsa harf satırdan kaymıştır. Yalnızca alt
            // kenarın oynaması (ör. y'nin kuyruğunun uzunluğu) doğal farktır.
            val tb = digerleri.map { tabanlar[it] }
            val tp = digerleri.map { tepeler[it] }
            val dAlt = tabanlar[i] - ortanca(tb)
            val dUst = tepeler[i] - ortanca(tp)
            if (abs(dAlt) > TABAN_ESIGI && abs(dUst) > TABAN_ESIGI && dAlt * dUst > 0 &&
                yayilim(tb) <= TABAN_ESIGI && yayilim(tp) <= TABAN_ESIGI
            ) s.add(Sorun.TABAN)
            if (n >= 5 && benz[i] < benzOrtanca - BICIM_FARKI && benz[i] < BICIM_TABANI) s.add(Sorun.BICIM)
            s
        }
        val kullan = BooleanArray(n) { sorunlar[it].isEmpty() }
        if (kullan.none { it }) {
            // Hepsi sorunluysa en az sorunu olan, eşitlikte kardeşlerine en çok benzeyen kalır.
            val en = (0 until n).minWith(compareBy<Int> { sorunlar[it].size }.thenByDescending { benz[it] })
            kullan[en] = true
        }
        return (0 until n).map { Degerlendirme(benz[it], sorunlar[it], kullan[it]) }
    }

    fun degerlendir(banka: HarfBankasi): Map<Char, List<Degerlendirme>> =
        banka.glifler.mapValues { (_, l) -> degerlendir(l) }

    /** Çıktıda kullanılacak yazılışlar: her karakter için sorunsuz olanlar. */
    fun kullanilacaklar(banka: HarfBankasi): Map<Char, List<Glif>> =
        banka.glifler.mapValues { (_, l) ->
            val d = degerlendir(l)
            l.filterIndexed { i, _ -> d[i].kullan }
        }

    /** Kardeşlerin kendi aralarındaki yayılım: ortancaya en uzak olanın uzaklığı. */
    private fun yayilim(l: List<Float>): Float {
        val o = ortanca(l)
        return l.maxOf { abs(it - o) }
    }

    private fun ortanca(l: List<Float>): Float {
        val s = l.sorted()
        return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2f
    }
}
