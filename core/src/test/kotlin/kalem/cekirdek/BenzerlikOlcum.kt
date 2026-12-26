package kalem.cekirdek

import java.io.File
import javax.imageio.ImageIO

/**
 * 2.2.0 ölçümü: üretilen yazı, kişinin gerçek sayfasına ne kadar benziyor (docs/YOL-HARITASI.md, 2.2.0).
 * Çalıştırma: ./gradlew :core:benzerlik -Pfoto=gercek-ornekler/ekrem-1.jpg (fotoğraf depoda değil).
 *
 * 1. Yazma davranışı: örnek sayfa metni profille 20 tohumla yazılır, yeniden ayrıştırılır; aralık, taban, eğim,
 *    satır aralığı ve satır başı oynaması gerçek sayfanınkiyle karşılaştırılır (göreli fark, K-17).
 * 2. Harf çeşitlemesi: sayfa kendi içinde yarıya bölünür; "Yeni yazılışlar"ın ürettiği harflerin yeniliği ve
 *    okunurluğu, hiç görülmemiş gerçek yazılışlarınkiyle karşılaştırılır (K-35).
 */
fun main(args: Array<String>) {
    val yol = args.getOrNull(0)?.takeIf { File(it).exists() } ?: run {
        println("Fotoğraf yok: -Pfoto=... ver (gerçek sayfa depoya konmaz)."); return
    }
    val img = ImageIO.read(File(yol))
    val h = Fotograf.hazirla(img.width, img.height, Sahte.argb(img))
    val s = Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
    val b = HarfBankasi("gercek", Onay(OnayTuru.KENDI_YAZIM, "gercek", 0L)); b.ekle(s)
    val gercek = b.stil ?: run { println("Stil ölçülemedi"); return }
    val tohum = (System.getProperty("kalem.tohum") ?: "20").toLong()
    val uretilen = StilKarsilastirma.uretilenStiller(b, OrnekMetin.METIN, true, 1L..tohum)
    val ort = StilKarsilastirma.ortalama(gercek, uretilen)
    // Gerçek değer tek bir sayfanın ölçümü (10 satır): kendisi de oynak. Bu yüzden asıl ölçüt, gerçek değerin
    // üretilen sayfaların dağılımında nerede durduğu: z = (gerçek − üretilen ortalaması) / üretilen sayfalar arası sapma.
    val tek = uretilen.map { StilKarsilastirma.ozellikler(gercek, it) }
    val sb = StringBuilder("Gerçek sayfa: ${s.glifler.size} harf, ${s.basariliSatir} satır; $tohum tohum.\n\n")
    sb.append("| Özellik (x yüksekliği cinsinden) | Gerçek | Üretilen (ortalama ± sapma) | Göreli fark | z |\n|---|---|---|---|---|\n")
    val zler = ArrayList<Double>()
    for ((i, o) in ort.withIndex()) {
        val v = tek.map { it[i].uretilen.toDouble() }
        val sd = Stil.std(v.map { it.toFloat() }).toDouble().coerceAtLeast(1e-6)
        val z = (o.gercek - v.average()) / sd
        zler.add(kotlin.math.abs(z))
        sb.append("| ${o.ad} | %.3f | %.3f ± %.3f | %.0f%% | %+.1f |\n".format(o.gercek, o.uretilen, sd, 100 * o.fark, z))
    }
    sb.append("| **Ortalama** | | | **%.1f%%** | **%.2f** |\n".format(100 * StilKarsilastirma.ortalamaFark(ort), zler.average()))
    sb.append(gercekSayfaDogrulama(Kalite.kullanilacaklar(b), katlar = listOf(Yazici.YENI_YAZILIS_KATI)))
    println(sb)
}
