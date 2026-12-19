package kalem.cekirdek

import kotlin.math.abs

/**
 * V2 ölçümü: bir profille yazılmış sayfa, gerçek sayfayla aynı yazma davranışını gösteriyor mu?
 *
 * Yöntem: aynı metin profille yazdırılır, çıktı gerçek fotoğraf gibi ayrıştırıcıdan geçirilir ve ondan
 * ölçülen [Stil] gerçek sayfanınkiyle özellik özellik karşılaştırılır (göreli fark).
 */
object StilKarsilastirma {
    class Ozellik(val ad: String, val gercek: Float, val uretilen: Float) {
        val fark: Float get() = abs(uretilen - gercek) / maxOf(abs(gercek), 0.1f)
    }

    fun ozellikler(gercek: Stil, uretilen: Stil): List<Ozellik> {
        val l = mutableListOf(
            Ozellik("Kelime/harf boşluğu", gercek.kelimeAraligi, uretilen.kelimeAraligi),
            Ozellik("Boşluk oynaması", gercek.kelimeAraligiSapma, uretilen.kelimeAraligiSapma),
            Ozellik("Taban oynaması", gercek.tabanSapma, uretilen.tabanSapma),
            Ozellik("Satır eğimi oynaması (°)", gercek.satirEgimiSapma, uretilen.satirEgimiSapma),
            Ozellik("Satır aralığı", gercek.satirAraligi, uretilen.satirAraligi),
            Ozellik("Satır başı oynaması", gercek.solKenarSapma, uretilen.solKenarSapma),
        )
        if (gercek.harfAraligiVar && uretilen.harfAraligiVar) {
            l.add(Ozellik("Kelime içi harf aralığı", gercek.harfAraligi, uretilen.harfAraligi))
            l.add(Ozellik("Harf aralığı oynaması", gercek.harfAraligiSapma, uretilen.harfAraligiSapma))
        }
        return l
    }

    /** Profille [metin]i yazar, çıktıyı yeniden ayrıştırır, ölçülen stili döndürür. */
    fun uretilenStil(banka: HarfBankasi, metin: String, stilKullan: Boolean, tohum: Long = 11L): Stil? {
        val y = Yazici.yaz(banka, metin, YaziAyari(sayfaEni = 2200, xYukseklik = 34f, tohum = tohum, damga = false, stilKullan = stilKullan))
        val satirlar = y.satirMetinleri.joinToString("\n")
        val g = GriGoruntu.argbden(y.goruntu.en, y.goruntu.boy, y.goruntu.piksel)
        val s = Ayristirici.ayristir(g, satirlar)
        return Stil.birlestir(listOf(s.stilOlcumu))
    }

    /** Birkaç tohumla yazdırıp ölçer; tek sayfanın rastlantısı sonucu belirlemesin. */
    fun uretilenStiller(banka: HarfBankasi, metin: String, stilKullan: Boolean, tohumlar: LongRange = 1L..5L): List<Stil> =
        tohumlar.mapNotNull { uretilenStil(banka, metin, stilKullan, it) }

    /** Her özelliğin tohumlar üzerinden ortalaması. */
    fun ortalama(gercek: Stil, uretilenler: List<Stil>): List<Ozellik> {
        val hepsi = uretilenler.map { ozellikler(gercek, it) }
        val n = hepsi.minOfOrNull { it.size } ?: return emptyList()
        return (0 until n).map { i -> Ozellik(hepsi[0][i].ad, hepsi[0][i].gercek, hepsi.map { it[i].uretilen }.average().toFloat()) }
    }

    fun ortalamaFark(l: List<Ozellik>): Float = l.map { it.fark }.average().toFloat()

    fun tablo(gercek: Stil, v1: List<Stil>, v2: List<Stil>): String {
        val a = ortalama(gercek, v1)
        val b = ortalama(gercek, v2)
        val sb = StringBuilder("| Özellik (x yüksekliği cinsinden) | Gerçek | V1 | V2 |\n|---|---|---|---|\n")
        for (o in b.ifEmpty { a }) {
            val va = a.firstOrNull { it.ad == o.ad }
            sb.append("| ${o.ad} | %.3f | %s | %.3f |\n".format(o.gercek, va?.let { "%.3f".format(it.uretilen) } ?: "-", o.uretilen))
        }
        val ortak = a.filter { x -> b.any { it.ad == x.ad } }
        sb.append("| **Ortalama göreli fark** | | %%%.0f | %%%.0f |\n".format(100 * ortalamaFark(ortak), 100 * ortalamaFark(b)))
        return sb.toString()
    }
}
