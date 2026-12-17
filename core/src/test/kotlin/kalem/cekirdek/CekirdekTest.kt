package kalem.cekirdek

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CekirdekTest {

    private val kalam by lazy {
        Sahte.banka("Kalam", Sahte.sayfa("Kalam", OrnekMetin.METIN, 11L, Sahte.Bozulma.HAFIF), OrnekMetin.METIN)
    }

    @Test
    fun ornekSayfadanTumHarflerCikar() {
        val (banka, sonuc) = kalam
        assertTrue(sonuc.basariliSatir >= OrnekMetin.SATIRLAR.size - 1, "eşlenen satır: ${sonuc.basariliSatir}")
        assertTrue(banka.eksikler().isEmpty(), "eksik karakterler: ${banka.eksikler()}")
        // Küçük harflerin her biri üç kez yazıldı.
        assertTrue(banka.glifler['ğ']!!.size >= 2)
    }

    @Test
    fun kesilenHarflerDogruKaraktereAtanir() {
        val (_, sonuc) = kalam
        val dogru = dogruAtanan("Kalam", sonuc.glifler)
        val oran = dogru.toDouble() / sonuc.glifler.size
        assertTrue(oran >= 0.95, "doğru atanma oranı: $oran")
    }

    @Test
    fun egimliVeGolgeliFotografDaAyrisir() {
        val img = Sahte.sayfa("PatrickHand", OrnekMetin.METIN, 12L, Sahte.Bozulma.KABA)
        val (_, s) = Sahte.banka("PatrickHand", img, OrnekMetin.METIN)
        assertTrue(s.basariliSatir >= OrnekMetin.SATIRLAR.size - 2, "eşlenen satır: ${s.basariliSatir}")
        assertTrue(kotlin.math.abs(kotlin.math.abs(s.egimDerece) - 3f) <= 0.6f, "eğim: ${s.egimDerece}")
    }

    @Test
    fun turkceMetinEksiksizYazilir() {
        val (banka, _) = kalam
        val o = Yazici.yaz(banka, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 5))
        assertTrue(o.eksikler.isEmpty(), "eksik: ${o.eksikler}")
        val koyu = o.goruntu.piksel.count { (it and 255) < 160 }
        assertTrue(koyu > 5000, "mürekkep pikseli: $koyu")
    }

    @Test
    fun ayniTohumAyniCikti_farkliTohumFarkliCikti() {
        val (banka, _) = kalam
        val a = Yazici.yaz(banka, "deneme yazısı", YaziAyari(tohum = 1)).goruntu.piksel
        val b = Yazici.yaz(banka, "deneme yazısı", YaziAyari(tohum = 1)).goruntu.piksel
        val c = Yazici.yaz(banka, "deneme yazısı", YaziAyari(tohum = 2)).goruntu.piksel
        assertTrue(a.contentEquals(b))
        assertTrue(!a.contentEquals(c))
    }

    @Test
    fun eksikHarfBenzeriyleDoldurulur() {
        val (banka, _) = kalam
        val kisitli = HarfBankasi("k", banka.onay)
        for ((c, l) in banka.glifler) if (c != 'ğ' && c != 'Ş') l.forEach { kisitli.ekle(it) }
        val o = Yazici.yaz(kisitli, "dağ Şile", YaziAyari())
        assertEquals(setOf('ğ', 'Ş'), o.yedekler)
        assertTrue(o.eksikler.isEmpty())
    }

    @Test
    fun profilDosyasiGidipGelir() {
        val (banka, _) = kalam
        val o = ByteArrayOutputStream()
        banka.yaz(o)
        val geri = HarfBankasi.oku(ByteArrayInputStream(o.toByteArray()))
        assertEquals(banka.glifSayisi, geri.glifSayisi)
        assertEquals(banka.onay, geri.onay)
        val g1 = banka.glifler['a']!![0]
        val g2 = geri.glifler['a']!![0]
        assertTrue(g1.alfa.contentEquals(g2.alfa))
        assertEquals(g1.tabanY, g2.tabanY)
    }

    @Test
    fun damgaBulunurJpegdeKalirDamgasizdaYok() {
        val (banka, _) = kalam
        val img = Sahte.bufferedImage(Yazici.yaz(banka, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 9)).goruntu)
        assertTrue(Damga.denetle(img.width, img.height, Sahte.argb(img)).bulundu)
        val j = Sahte.jpeg(img, 0.8f)
        assertTrue(Damga.denetle(j.width, j.height, Sahte.argb(j)).bulundu)
        val kirp = img.getSubimage(13, 29, img.width - 40, img.height - 50)
        assertTrue(Damga.denetle(kirp.width, kirp.height, Sahte.argb(kirp)).bulundu)
        val damgasiz = Sahte.bufferedImage(Yazici.yaz(banka, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 9, damga = false)).goruntu)
        assertTrue(!Damga.denetle(damgasiz.width, damgasiz.height, Sahte.argb(damgasiz)).bulundu)
        val ornek = Sahte.sayfa("Caveat", OrnekMetin.METIN, 4L, Sahte.Bozulma.HAFIF)
        assertTrue(!Damga.denetle(ornek.width, ornek.height, Sahte.argb(ornek)).bulundu)
    }

    @Test
    fun pngMetinKaydiEklenirVeOkunur() {
        val (banka, _) = kalam
        val png = Sahte.png(Sahte.bufferedImage(Yazici.yaz(banka, "merhaba", YaziAyari()).goruntu))
        assertNull(PngMetin.oku(png))
        val etiketli = PngMetin.ekle(png)
        assertEquals(PngMetin.DEGER, PngMetin.oku(etiketli))
        // Dosya hâlâ geçerli bir PNG.
        assertNotNull(ImageIO.read(ByteArrayInputStream(etiketli)))
    }

    @Test
    fun korumalarImzaVeIsimReddeder() {
        assertNotNull(Korumalar.metinUygunMu("Ahmet Yılmaz"))
        assertNotNull(Korumalar.metinUygunMu("Ayşe Nur Demir"))
        assertNotNull(Korumalar.metinUygunMu("benim imzam bu"))
        assertNotNull(Korumalar.metinUygunMu("   "))
        assertNull(Korumalar.metinUygunMu("Merhaba"))
        assertNull(Korumalar.metinUygunMu("Bugün hava çok güzel."))
        assertNull(Korumalar.metinUygunMu("alışveriş listesi"))
        assertNotNull(Korumalar.onayGecerliMi(Onay(OnayTuru.IZINLI_BASKASI, " ", 0)))
        assertNull(Korumalar.onayGecerliMi(Onay(OnayTuru.KENDI_YAZIM, "", 0)))
    }

    @Test
    fun satirEslemeAtlamalariYonetir() {
        // Fazladan bir gürültü satırı ve bir eksik satır.
        val s = Ayristirici.satirEsle(listOf(18, 2, 14, 18), listOf(18, 14, 18, 10))
        assertEquals(listOf(0, 2, 3, -1), s.toList())
    }
}
