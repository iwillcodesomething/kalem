package kalem.cekirdek

import java.io.File
import javax.imageio.ImageIO

/** Hız ölçümü: ./gradlew :core:hiz  (isteğe bağlı -Pfoto=gercek-ornekler/ekrem-1.jpg; fotoğraf depoda değil). */
fun main(args: Array<String>) {
    fun sure(ad: String, tekrar: Int = 3, f: () -> Unit) {
        f() // ısınma
        val t = System.nanoTime()
        repeat(tekrar) { f() }
        println("%-46s %7.0f ms".format(ad, (System.nanoTime() - t) / 1e6 / tekrar))
    }
    val metin = (OrnekMetin.DENEME_METNI + "\n").repeat(4).trim()
    val foto = args.getOrNull(0)?.let { File(it) }?.takeIf { it.exists() }
    if (foto != null) {
        val img = ImageIO.read(foto)
        sure("Ayrıştırma: gerçek fotoğraf (${img.width}×${img.height})", 2) {
            Ayristirici.ayristir(img.width, img.height, Sahte.argb(img), OrnekMetin.METIN)
        }
    }
    val sayfa = Sahte.sayfa("Caveat", OrnekMetin.METIN, 5L, Sahte.Bozulma.HAFIF)
    sure("Ayrıştırma: örnek sayfa (${sayfa.width}×${sayfa.height})") {
        Ayristirici.ayristir(sayfa.width, sayfa.height, Sahte.argb(sayfa), OrnekMetin.METIN)
    }
    val bit = SahteBitisik.sayfa("DancingScript", OrnekMetin.DOGAL, 100L).goruntu
    sure("Ayrıştırma: bitişik sayfa (${bit.width}×${bit.height})") {
        Ayristirici.ayristir(GriGoruntu.argbden(bit.width, bit.height, Sahte.argb(bit)), OrnekMetin.DOGAL)
    }
    val b = Sahte.banka("Caveat", sayfa, OrnekMetin.METIN).first
    val bb = HarfBankasi("DancingScript", Onay(OnayTuru.ORNEK_YAZI_TIPI, "DancingScript", 0)).also {
        it.ekle(Ayristirici.ayristir(GriGoruntu.argbden(bit.width, bit.height, Sahte.argb(bit)), OrnekMetin.DOGAL))
    }
    println("metin: ${metin.length} karakter")
    sure("Yazma: ayrık profil") { Yazici.yaz(b, metin, YaziAyari(tohum = 3)) }
    sure("Yazma: bitişik profil") { Yazici.yaz(bb, metin, YaziAyari(tohum = 3)) }
    sure("Yazma: vektörlü (SVG/PDF için)") { Yazici.yaz(b, metin, YaziAyari(tohum = 3, vektor = true)) }
    sure("Yazma: yeni yazılışlar (model önbellekte)") { Yazici.yaz(b, metin, YaziAyari(tohum = 3, yeniYazilislar = true)) }
    sure("Model eğitimi", 1) { YazilisModeli.egit(Kalite.kullanilacaklar(b)) }
    val r = Yazici.yaz(b, metin, YaziAyari(tohum = 3))
    sure("Damga denetimi (${r.goruntu.en}×${r.goruntu.boy})") { Damga.denetle(r.goruntu.en, r.goruntu.boy, r.goruntu.piksel) }
}
