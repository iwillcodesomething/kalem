package kalem.cekirdek

/**
 * Geliştirme tanısı: bir yazı tipinin bir sayfasında yanlış bölünen (ya da KALEM_HARF ile seçilen) harflerin gerçek ve
 * kesilen kutuları. KALEM_SAYFA: 0–2 ayar metinleri, 3 denetim metni. Görseller core/build/bitisik-tani/.
 */
fun main() {
    val y = System.getenv("KALEM_YAZAR") ?: "Sacramento"
    val mi = (System.getenv("KALEM_SAYFA") ?: "0").toInt()
    val metin = listOf(OrnekMetin.DOGAL, OrnekMetin.DENEME_METNI, SahteBitisik.AYAR3, SahteBitisik.DENETIM)[mi]
    val s = SahteBitisik.sayfa(y, metin, if (mi == 3) 900L else 100L + mi)
    val r = SahteBitisik.olc(s)
    val t = r.tani!!
    val dizin = java.io.File("build/bitisik-tani").apply { mkdirs() }
    javax.imageio.ImageIO.write(SahteBitisik.taniGorseli(s, r), "png", java.io.File(dizin, "tani-$y-$mi.png"))
    javax.imageio.ImageIO.write(s.goruntu, "png", java.io.File(dizin, "sayfa-$y-$mi.png"))
    // Ortam değişkeninde ASCII dışı harf bozulabilir: \u00e7 biçimi de kabul edilir.
    val hedef = System.getenv("KALEM_HARF")?.replace(Regex("\\\\u([0-9a-fA-F]{4})")) { it.groupValues[1].toInt(16).toChar().toString() }?.toSet()
    val sat = metin.lines().filter { l -> l.any { !it.isWhitespace() } }
    fun kutu(px: List<Int>) = if (px.isEmpty()) "-" else "x${px.minOf { it % t.en }}..${px.maxOf { it % t.en }} y${px.minOf { it / t.en }}..${px.maxOf { it / t.en }} n${px.size}"
    for ((si, l) in sat.withIndex()) {
        val h = l.filterNot { it.isWhitespace() }
        for ((k, c) in h.withIndex()) if (if (hedef == null) (r.harfIoU[si to k] ?: 0f) < 0.7f else c in hedef) {
            val id = si * 1000 + k
            val gercek = (0 until t.en * t.boy).filter { s.sahip[it] == id && t.murekkep[it] }
            val kes = t.harfler.firstOrNull { it.satir == si && it.sira == k }?.pikseller?.toList() ?: emptyList()
            println("$si:$k '$c' ${h.substring(maxOf(0, k - 3), minOf(h.length, k + 4))} iou=%.2f gerçek ${kutu(gercek)} kesilen ${kutu(kes)}".format(r.harfIoU[si to k]))
        }
    }
}
