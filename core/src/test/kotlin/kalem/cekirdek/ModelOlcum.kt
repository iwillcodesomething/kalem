package kalem.cekirdek

import java.io.File
import java.util.Random
import javax.imageio.ImageIO
import kotlin.math.sqrt

/**
 * V4 ölçümü. Çalıştırma: ./gradlew :core:yazilisModeli
 *
 * Her yazar (el yazısı yazı tipi) için iki bağımsız örnek sayfa: B1 (eğitim) ve B2 (hiç görülmemiş gerçek
 * yazılışlar). Model yalnızca B1'den öğrenir; B2'deki her yazılış için bir tane yeni yazılış üretilir.
 *  - Yenilik: bir yazılışın B1'deki en benzer yazılışa benzerliği. Gerçek (B2) yazılışlar bir yerde durur; kopya 1'dir.
 *  - Ayırt edilememe: gerçek ve üretilmiş yazılışlar karıştırılır; her birinin en yakın komşusunun türüne bakılarak
 *    "gerçek mi, üretilmiş mi" tahmin edilir. %50 = ayırt edilemez.
 *  - Yazar tanıma: üretilmiş yazılışlar 6 yazarın B2'sinden hangisine en çok benziyor.
 */
fun main(args: Array<String>) {
    val dizin = File(args.firstOrNull() ?: "build/model"); dizin.mkdirs()
    val katlar = (System.getProperty("kalem.kat") ?: "0.5,1.0").split(",").map { it.trim().toFloat() }
    val yazarlar = Sahte.YAZARLAR
    val b1 = HashMap<String, HarfBankasi>(); val b2 = HashMap<String, HarfBankasi>()
    val modeller = HashMap<String, YazilisModeli?>()
    val rapor = StringBuilder()
    rapor.appendLine("| Yazar | Çift | Bileşen | Eğitim | Gerçek yenilik | Kopya | Üretilmiş yenilik | Ayırt etme (kopya) | Ayırt etme (üretilmiş) | Ayırt etme (rastgele bükme) | Tanınan yazar |")
    rapor.appendLine("|---|---|---|---|---|---|---|---|---|---|---|")
    for ((wi, y) in yazarlar.withIndex()) {
        b1[y] = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 100L + wi, Sahte.Bozulma.HAFIF), OrnekMetin.METIN).first
        b2[y] = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 300L + wi, Sahte.Bozulma.HAFIF), OrnekMetin.METIN).first
    }
    for (kat in katlar) {
        var tYen = 0.0; var tKop = 0.0; var tUre = 0.0; var nYen = 0
        var aK = 0; var aU = 0; var aR = 0; var nA = 0; var tanindi = 0
        rapor.appendLine("| **kat $kat** | | | | | | | | | | |")
        for ((wi, y) in yazarlar.withIndex()) {
            val egitim = Kalite.kullanilacaklar(b1[y]!!)
            val bas = System.nanoTime()
            val model = YazilisModeli.egit(egitim)
            val egitimMs = (System.nanoTime() - bas) / 1e6
            modeller[y] = model
            if (model == null) { rapor.appendLine("| $y | - | - | - | model kurulamadı | | | | | | |"); continue }
            val rnd = Random(500L + wi)
            val gercek = Kalite.kullanilacaklar(b2[y]!!)
            val uretilen = HashMap<Char, MutableList<Glif>>()
            val kopya = HashMap<Char, MutableList<Glif>>()
            val rastgele = HashMap<Char, MutableList<Glif>>()
            val iz = model.varyanslar.sum()
            var uretMs = 0.0; var uretSay = 0
            for ((c, l) in gercek) {
                val kaynak = egitim[c] ?: continue
                if (kaynak.isEmpty() || !c.isLetterOrDigit()) continue
                for (m in l.indices) {
                    val tabanG = kaynak[(m + rnd.nextInt(kaynak.size)) % kaynak.size]
                    val z = FloatArray(model.bilesenler.size) { rnd.nextGaussian().toFloat().coerceIn(-2.5f, 2.5f) }
                    val t0 = System.nanoTime()
                    val yeni = model.uret(tabanG, model.bukulme(z, kat))
                    uretMs += (System.nanoTime() - t0) / 1e6; uretSay++
                    uretilen.getOrPut(c) { ArrayList() }.add(yeni)
                    kopya.getOrPut(c) { ArrayList() }.add(tabanG)
                    // Aynı toplam büyüklükte ama yapısız (her düğüm bağımsız) bükme: öğrenilen yapının katkısı.
                    val sd = sqrt(iz * kat / YazilisModeli.PARAM).toFloat() / 4f
                    rastgele.getOrPut(c) { ArrayList() }.add(model.uret(tabanG, FloatArray(YazilisModeli.PARAM) { rnd.nextGaussian().toFloat().coerceIn(-2.5f, 2.5f) * sd }))
                }
            }
            fun yenilik(k: Map<Char, List<Glif>>): Double {
                var t = 0.0; var n = 0
                for ((c, l) in k) {
                    val ref = egitim[c]?.map { Benzerlik.vektor(it) } ?: continue
                    for (g in l) { val v = Benzerlik.vektor(g); t += ref.maxOf { Benzerlik.ncc(v, it) }; n++ }
                }
                return t / n
            }
            // 1-NN: gerçek ve aday karışık; her yazılışın türü en yakın komşusununkiyle tahmin edilir.
            fun ayirt(aday: Map<Char, List<Glif>>): Pair<Int, Int> {
                var dogru = 0; var n = 0
                for ((c, la) in aday) {
                    val lg = gercek[c] ?: continue
                    val hepsi = lg.map { Benzerlik.vektor(it) to 0 } + la.map { Benzerlik.vektor(it) to 1 }
                    if (hepsi.size < 3) continue
                    for (i in hepsi.indices) {
                        var en = -2f; var tur = 0
                        for (j in hepsi.indices) if (j != i) {
                            val s = Benzerlik.ncc(hepsi[i].first, hepsi[j].first)
                            if (s > en) { en = s; tur = hepsi[j].second }
                        }
                        if (tur == hepsi[i].second) dogru++
                        n++
                    }
                }
                return dogru to n
            }
            val yG = yenilik(gercek.filterKeys { it in uretilen }); val yK = yenilik(kopya); val yU = yenilik(uretilen)
            val (dk, nk) = ayirt(kopya); val (du, nu) = ayirt(uretilen); val (dr, nr) = ayirt(rastgele)
            val ub = HarfBankasi(y, b1[y]!!.onay)
            for (l in uretilen.values) for (g in l) ub.ekle(g)
            val tanınan = yazarlar.maxBy { Benzerlik.bankaBenzerligi(ub, b2[it]!!) }
            if (tanınan == y) tanindi++
            tYen += yG * nYenSay(gercek, uretilen); tKop += yK * nYenSay(gercek, uretilen); tUre += yU * nYenSay(gercek, uretilen); nYen += nYenSay(gercek, uretilen)
            aK += dk; aU += du; aR += dr; nA += nu
            rapor.appendLine("| $y | ${model.ciftSayisi} | ${model.bilesenler.size} | %.0f ms | %.3f | %.3f | %.3f | %.0f%% | %.0f%% | %.0f%% | %s |".format(
                egitimMs, yG, yK, yU, 100.0 * dk / nk, 100.0 * du / nu, 100.0 * dr / nr, tanınan))
            println("$y kat=$kat cift=${model.ciftSayisi} bilesen=${model.bilesenler.size} egitim=${"%.0f".format(egitimMs)}ms uret=${"%.2f".format(uretMs / uretSay)}ms/harf yenilik g=%.3f k=%.3f u=%.3f ayirt k=%d/%d u=%d/%d r=%d/%d tanınan=$tanınan".format(yG, yK, yU, dk, nk, du, nu, dr, nr))
            if (kat == katlar.first()) {
                // Örnek görsel: aynı harfin eğitim yazılışları, üretilmiş yazılışları ve gerçek B2 yazılışları.
                val r = Yazici.yaz(b1[y]!!, "kalem defter", YaziAyari(damga = false, tohum = 3, yeniYazilislar = true))
                ImageIO.write(Sahte.bufferedImage(r.goruntu), "png", File(dizin, "$y-yeni.png"))
                val r0 = Yazici.yaz(b1[y]!!, "kalem defter", YaziAyari(damga = false, tohum = 3))
                ImageIO.write(Sahte.bufferedImage(r0.goruntu), "png", File(dizin, "$y-kopya.png"))
            }
        }
        rapor.appendLine("| **Toplam** | | | | %.3f | %.3f | %.3f | %.0f%% | %.0f%% | %.0f%% | %d/%d |".format(
            tYen / nYen, tKop / nYen, tUre / nYen, 100.0 * aK / nA, 100.0 * aU / nA, 100.0 * aR / nA, tanindi, yazarlar.size))
    }
    // Satır süresi: modelli yazım, bir satır.
    val y0 = yazarlar.first()
    val metin = "Yarın saat dokuzda kütüphanede buluşalım."
    Yazici.yaz(b1[y0]!!, metin, YaziAyari(damga = false, yeniYazilislar = true))
    val t0 = System.nanoTime()
    val tekrar = 5
    for (i in 0 until tekrar) Yazici.yaz(b1[y0]!!, metin, YaziAyari(damga = false, tohum = i.toLong(), yeniYazilislar = true))
    val satirMs = (System.nanoTime() - t0) / 1e6 / tekrar
    val t1 = System.nanoTime()
    for (i in 0 until tekrar) Yazici.yaz(b1[y0]!!, metin, YaziAyari(damga = false, tohum = i.toLong()))
    val satirMs0 = (System.nanoTime() - t1) / 1e6 / tekrar
    rapor.appendLine("\nBir satır (${metin.length} karakter, $y0): modelle %.0f ms, modelsiz %.0f ms (model önbellekte).".format(satirMs, satirMs0))
    println("satir: modelle ${"%.0f".format(satirMs)} ms, modelsiz ${"%.0f".format(satirMs0)} ms")
    // Gerçek fotoğraf (depoya konmaz): model kuruluyor mu, ne kadar sürüyor. Görsel yalnızca build/ altına yazılır.
    System.getProperty("kalem.foto")?.let { yol ->
        val img = ImageIO.read(File(yol))
        val h = Fotograf.hazirla(img.width, img.height, Sahte.argb(img))
        val s = Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
        val b = HarfBankasi("gercek", Onay(OnayTuru.KENDI_YAZIM, "gercek", 0L)); b.ekle(s)
        val t = System.nanoTime()
        val m = YazilisModeli.egit(Kalite.kullanilacaklar(b))
        val ms = (System.nanoTime() - t) / 1e6
        println("gercek: kesilen ${s.glifler.size}, cift ${m?.ciftSayisi}, bilesen ${m?.bilesenler?.size}, egitim ${"%.0f".format(ms)} ms")
        rapor.appendLine("\nGerçek örnek sayfa (depoda değil): ${s.glifler.size} harf, ${m?.ciftSayisi} çift, ${m?.bilesenler?.size} bileşen, eğitim %.0f ms.".format(ms))
        for (yeni in listOf(false, true)) {
            val r = Yazici.yaz(b, "Yarın saat dokuzda kütüphanede buluşalım.\nYarın saat dokuzda kütüphanede buluşalım.", YaziAyari(damga = false, tohum = 4, yeniYazilislar = yeni))
            ImageIO.write(Sahte.bufferedImage(r.goruntu), "png", File(dizin, "gercek-${if (yeni) "yeni" else "kopya"}.png"))
        }
    }
    File(dizin, "model.md").writeText(rapor.toString())
    println(rapor)
}

private fun nYenSay(gercek: Map<Char, List<Glif>>, uretilen: Map<Char, List<Glif>>): Int =
    gercek.filterKeys { it in uretilen }.values.sumOf { it.size }
