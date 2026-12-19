package kalem.cekirdek

import java.io.File
import javax.imageio.ImageIO

/** Gerçek fotoğrafta hangi yazılışların otomatik ayrıldığını yazar: ./gradlew :core:kalite -Pfoto=... */
fun main(args: Array<String>) {
    val img = ImageIO.read(File(args[0]))
    val h = Fotograf.hazirla(img.width, img.height, Sahte.argb(img))
    val s = Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
    val b = HarfBankasi("t", Onay(OnayTuru.KENDI_YAZIM, "t", 0))
    b.ekle(s)
    var ayrilan = 0
    for ((c, d) in Kalite.degerlendir(b)) for ((i, x) in d.withIndex()) if (!x.kullan) {
        ayrilan++
        println("$c (U+%04X) ${i + 1}/${d.size}: ".format(c.code) + x.sorunlar.joinToString { it.aciklama })
    }
    println("ayrılan $ayrilan / ${b.glifSayisi}")
}
