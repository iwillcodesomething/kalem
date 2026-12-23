package kalem.cekirdek

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertFalse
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
        // K-29: küçültülmüş (ve sonra sıkıştırılmış) görselde de bulunur, ölçeği kestirilir.
        for (o in listOf(0.5, 0.7)) {
            val k = Sahte.jpeg(Sahte.olcekle(img, o), 0.8f)
            val d = Damga.denetle(k.width, k.height, Sahte.argb(k))
            assertTrue(d.bulundu && kotlin.math.abs(d.olcek - o) < 0.01, "ölçek $o: güç ${d.guc} ölçek ${d.olcek}")
        }
        val damgasiz = Sahte.bufferedImage(Yazici.yaz(banka, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 9, damga = false)).goruntu)
        assertTrue(!Damga.denetle(damgasiz.width, damgasiz.height, Sahte.argb(damgasiz)).bulundu)
        val dk = Sahte.olcekle(damgasiz, 0.5)
        assertTrue(!Damga.denetle(dk.width, dk.height, Sahte.argb(dk)).bulundu)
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
        assertNotNull(Korumalar.metinUygunMu("IMZA"))
        assertNotNull(Korumalar.metinUygunMu("Bir SIGNATURE örneği"))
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

    @Test
    fun masaUstundeEgikCekilenFotograftaKagitBulunurVeHarflerCikar() {
        val sayfa = Sahte.sayfa("Kalam", OrnekMetin.METIN, 31)
        val foto = Sahte.telefonFotografi(sayfa, 7)
        val h = Fotograf.hazirla(foto.width, foto.height, Sahte.argb(foto))
        assertNull(h.rapor.hata)
        assertTrue(h.rapor.kagitKesildi, h.rapor.ozet)
        val s = Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
        val oran = dogruAtanan("Kalam", s.glifler).toDouble() / s.glifler.size
        assertTrue(oran >= 0.9, "doğru atanma: $oran")
        val toplam = OrnekMetin.METIN.count { !it.isWhitespace() }
        assertTrue(s.glifler.size >= toplam * 0.9, "kesilen ${s.glifler.size}/$toplam")
        assertTrue(s.basariliSatir >= 9, "eşlenen satır ${s.basariliSatir}")
    }

    @Test
    fun kareliDefterKabloVeSpiralDeliklerineRagmenAyrisir() {
        // Ekrem'in S25+ denemesindeki durum: kareli kâğıt, kenarda spiral delikleri, sayfada kablo, soluk kalem.
        val foto = Sahte.kareliDefterFotografi(Sahte.sayfa("Kalam", OrnekMetin.METIN, 4), 3)
        val h = Fotograf.hazirla(foto.width, foto.height, Sahte.argb(foto))
        assertNull(h.rapor.hata, h.rapor.ozet)
        assertFalse(h.rapor.kagitKesildi, "kadrajı dolduran kâğıtta perspektif düzeltilmemeli")
        val s = Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
        assertTrue(s.basariliSatir >= 9, "eşlenen satır ${s.basariliSatir}")
        val oran = dogruAtanan("Kalam", s.glifler).toDouble() / s.glifler.size
        assertTrue(oran >= 0.9, "doğru atanma: $oran")
    }

    @Test
    fun siyahVeBosFotografReddedilir() {
        val siyah = IntArray(300 * 400) { 0xFF050505.toInt() }
        val r1 = Fotograf.hazirla(300, 400, siyah).rapor
        assertNotNull(r1.hata)
        val gri = IntArray(300 * 400) { 0xFF8A8A8A.toInt() }
        assertNotNull(Fotograf.hazirla(300, 400, gri).rapor.hata)
        // Karanlık ama okunabilir oda ışığı reddedilmez.
        val sayfa = Sahte.sayfa("Caveat", OrnekMetin.METIN, 3)
        val los = Sahte.telefonFotografi(sayfa, 9, karanlik = 0.55f)
        val h = Fotograf.hazirla(los.width, los.height, Sahte.argb(los))
        assertNull(h.rapor.hata, h.rapor.ozet)
        assertTrue(Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN).basariliSatir >= 8)
    }

    @Test
    fun ekraniDolduranSayfaKesilmez() {
        val sayfa = Sahte.sayfa("Kalam", OrnekMetin.METIN, 5, Sahte.Bozulma.HAFIF)
        val h = Fotograf.hazirla(sayfa.width, sayfa.height, Sahte.argb(sayfa))
        assertNull(h.rapor.hata)
        assertTrue(!h.rapor.kagitKesildi, h.rapor.ozet)
    }

    @Test
    fun stilProfilDosyasindaSaklanirVeStilsizProfilEskiSurumdeKalir() {
        val (banka, _) = kalam
        val st = assertNotNull(banka.stil)
        val o = ByteArrayOutputStream()
        banka.yaz(o)
        val bayt = o.toByteArray()
        assertEquals(2, java.nio.ByteBuffer.wrap(bayt, 4, 4).int)
        val geri = HarfBankasi.oku(ByteArrayInputStream(bayt))
        val g = assertNotNull(geri.stil)
        assertEquals(st.toString(), g.toString())
        assertEquals(st.sag, g.sag)

        val eski = HarfBankasi(banka.ad, banka.onay)
        for (l in banka.glifler.values) l.forEach { eski.ekle(it) }
        val o2 = ByteArrayOutputStream()
        eski.yaz(o2)
        assertEquals(1, java.nio.ByteBuffer.wrap(o2.toByteArray(), 4, 4).int)
        assertNull(HarfBankasi.oku(ByteArrayInputStream(o2.toByteArray())).stil)
    }

    @Test
    fun v2HarfAraliginiDogalSayfadanOgrenir() {
        val y = "Kalam"
        val (b, _) = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 21L, Sahte.Bozulma.HAFIF, harfBoslugu = 0.5f), OrnekMetin.METIN)
        assertFalse(b.stil!!.harfAraligiVar, "örnek sayfada kelime içi harf aralığı yok")
        val dogal = Sahte.sayfa(y, OrnekMetin.DOGAL, 22L, Sahte.Bozulma.HAFIF, harfBoslugu = 0.5f)
        b.ekle(Ayristirici.ayristir(dogal.width, dogal.height, Sahte.argb(dogal), OrnekMetin.DOGAL))
        val st = b.stil!!
        assertTrue(st.harfAraligiVar, st.toString())

        // "Gerçek": aynı yazarın aynı ayarla, başka tohumla yazdığı bağımsız doğal sayfa.
        // Altı satırlık tek sayfa oynamaları güvenilir ölçemez (satır başı oynaması bir tohumda 0.05, ötekinde 0.3
        // çıkabilir); bu yüzden "gerçek" üç bağımsız sayfanın birleşimidir.
        val gercek = Stil.birlestir((23L..25L).map { t ->
            val bagimsiz = Sahte.sayfa(y, OrnekMetin.DOGAL, t, Sahte.Bozulma.HAFIF, harfBoslugu = 0.5f)
            Ayristirici.ayristir(bagimsiz.width, bagimsiz.height, Sahte.argb(bagimsiz), OrnekMetin.DOGAL).stilOlcumu
        })!!
        val metin = OrnekMetin.DENEME_METNI
        val s1 = StilKarsilastirma.uretilenStiller(b, metin, false, 1L..3L)
        val s2 = StilKarsilastirma.uretilenStiller(b, metin, true, 1L..3L)
        val v1 = StilKarsilastirma.ortalama(gercek, s1)
        val v2 = StilKarsilastirma.ortalama(gercek, s2)
        val harfV2 = v2.first { it.ad == "Kelime içi harf aralığı" }
        assertTrue(harfV2.fark < 0.25f, "V2 harf aralığı ${harfV2.uretilen} / gerçek ${harfV2.gercek}")
        assertTrue(StilKarsilastirma.ortalamaFark(v2) < StilKarsilastirma.ortalamaFark(v1),
            "V2 ${StilKarsilastirma.ortalamaFark(v2)} V1 ${StilKarsilastirma.ortalamaFark(v1)}\n" + StilKarsilastirma.tablo(gercek, s1, s2))
    }

    @Test
    fun kaliteBozukYazilisiAyirirTemizSayfadaNeredeyseHicAyirmaz() {
        // Temiz sayfa: altı yazarda ayrılan yazılış oranı küçük olmalı (doğal fark bozukluk sayılmamalı).
        var ayrilan = 0
        var toplam = 0
        for ((i, y) in Sahte.YAZARLAR.withIndex()) {
            val (b, _) = Sahte.banka(y, Sahte.sayfa(y, OrnekMetin.METIN, 40L + i, Sahte.Bozulma.HAFIF), OrnekMetin.METIN)
            for (d in Kalite.degerlendir(b).values) { toplam += d.size; ayrilan += d.count { !it.kullan } }
        }
        assertTrue(ayrilan * 100 <= toplam * 3, "temiz sayfalarda ayrılan $ayrilan / $toplam")

        // Bozuk yazılışlar: noktası kesilmiş i, yarı boyda a, satırdan yukarı kaymış e.
        val (b, _) = kalam
        fun bozuk(g: Glif, alfa: ByteArray = g.alfa, tabanY: Float = g.tabanY, xy: Float = g.xYukseklik) =
            Glif(g.karakter, g.en, g.boy, alfa, tabanY, xy, g.sayfa)
        val i0 = b.glifler['i']!![0]
        val k = Kalite.murekkepKutusu(i0)
        val noktasiz = i0.alfa.copyOf()
        // En üstteki parçayı (nokta) sil: gövdenin üstüne kadar olan satırlar.
        val govdeUstu = (k[1] until k[3]).first { y -> (0 until i0.en).count { x -> (i0.alfa[y * i0.en + x].toInt() and 255) > 25 } == 0 }
        for (y in 0..govdeUstu) for (x in 0 until i0.en) noktasiz[y * i0.en + x] = 0
        val kucukA = b.glifler['a']!![0].let { bozuk(it, xy = it.xYukseklik * 2f) }
        val kaymisE = b.glifler['e']!![0].let { bozuk(it, tabanY = it.tabanY - 0.8f * it.xYukseklik) }
        val test = HarfBankasi("t", b.onay)
        for ((c, l) in b.glifler) for (g in l) test.ekle(g)
        test.glifler['i']!![0] = bozuk(i0, alfa = noktasiz)
        test.glifler['a']!![0] = kucukA
        test.glifler['e']!![0] = kaymisE
        val d = Kalite.degerlendir(test)
        assertEquals(listOf(Kalite.Sorun.PARCA), d['i']!![0].sorunlar)
        assertEquals(listOf(Kalite.Sorun.BOY), d['a']!![0].sorunlar)
        assertEquals(listOf(Kalite.Sorun.TABAN), d['e']!![0].sorunlar)
        val k2 = Kalite.kullanilacaklar(test)
        assertTrue(kucukA !in k2['a']!! && kaymisE !in k2['e']!! && k2['a']!!.size == b.glifler['a']!!.size - 1)

        // Elle çıkarma: son yazılış çıkarılamaz.
        assertTrue(test.cikar('a', 0))
        assertEquals(b.glifler['a']!!.size - 1, test.glifler['a']!!.size)
        while (test.glifler['a']!!.size > 1) assertTrue(test.cikar('a', 0))
        assertFalse(test.cikar('a', 0))
    }

    @Test
    fun bitisikYaziBolunurVeBaglarlaYazilir() {
        // V3: bitişik yazı tipiyle "elle yazılmış" sayfa; harfler bölünür, bağ noktaları öğrenilir ve geri yazılır.
        val s = SahteBitisik.sayfa("DancingScript", OrnekMetin.DOGAL, 100L)
        val olcum = SahteBitisik.olc(s)
        assertTrue(olcum.dogru >= 0.85f * olcum.toplam, "doğru bölünen ${olcum.dogru}/${olcum.toplam}")
        val a = Ayristirici.ayristir(GriGoruntu.argbden(s.goruntu.width, s.goruntu.height, Sahte.argb(s.goruntu)), s.metin)
        val b = HarfBankasi("d", Onay(OnayTuru.ORNEK_YAZI_TIPI, "DancingScript", 0))
        b.ekle(a)
        val hepsi = b.glifler.values.flatten()
        val bagli = hepsi.count { it.giris != null || it.cikis != null }
        assertTrue(bagli >= hepsi.size * 3 / 4, "bağ noktalı $bagli/${hepsi.size}")
        // Sürüm 4 profil (1.3): bağ noktaları, yönleri ve stil korunur.
        val o = ByteArrayOutputStream(); b.yaz(o)
        assertEquals(4, java.nio.ByteBuffer.wrap(o.toByteArray(), 4, 4).int)
        val yonler = hepsi.flatMap { listOfNotNull(it.giris, it.cikis) }.map { it.yon }
        assertTrue(yonler.count { !it.isNaN() } >= yonler.size * 7 / 10, "yönlü bağ ${yonler.count { !it.isNaN() }}/${yonler.size}")
        val g = HarfBankasi.oku(ByteArrayInputStream(o.toByteArray()))
        val o2 = ByteArrayOutputStream(); g.yaz(o2)
        assertTrue(o.toByteArray().contentEquals(o2.toByteArray()))
        assertNotNull(g.stil)
        assertEquals(bagli, g.glifler.values.flatten().count { it.giris != null || it.cikis != null })
        // 1.3 öncesi (sürüm 3, yönsüz) profil hâlâ açılır ve yazar.
        val eski = HarfBankasi("d", b.onay).also { k ->
            for (x in hepsi) k.ekle(Glif(x.karakter, x.en, x.boy, x.alfa, x.tabanY, x.xYukseklik, x.sayfa,
                x.giris?.let { BagNoktasi(it.x, it.y, it.kalinlik) }, x.cikis?.let { BagNoktasi(it.x, it.y, it.kalinlik) }))
        }
        val o3 = ByteArrayOutputStream(); eski.yaz(o3)
        assertEquals(3, java.nio.ByteBuffer.wrap(o3.toByteArray(), 4, 4).int)
        val eskiGeri = HarfBankasi.oku(ByteArrayInputStream(o3.toByteArray()))
        assertTrue(Yazici.yaz(eskiGeri, "bugün parkta", YaziAyari(damga = false)).eksikler.isEmpty())
        // Kayıtlı profile sayfa eklenince eski stil ölçümü korunur (uygulamada "Sayfa ekle").
        val s2 = SahteBitisik.sayfa("DancingScript", OrnekMetin.DENEME_METNI, 101L)
        val eskiSatir = g.stil!!.satirSayisi
        g.ekle(Ayristirici.ayristir(GriGoruntu.argbden(s2.goruntu.width, s2.goruntu.height, Sahte.argb(s2.goruntu)), s2.metin))
        assertTrue(g.stil!!.satirSayisi > eskiSatir && g.sayfaSayisi == 2, "satır ${g.stil!!.satirSayisi}, sayfa ${g.sayfaSayisi}")
        // Bağlı yazım, bağsız yazımdan daha az ayrık parça üretir (harfler birbirine bağlanır).
        fun parca(k: HarfBankasi): Int {
            val r = Yazici.yaz(k, "annem bahçede kitap okudu", YaziAyari(damga = false, stilKullan = false))
            val gri = GriGoruntu.argbden(r.goruntu.en, r.goruntu.boy, r.goruntu.piksel)
            val m = BooleanArray(gri.en * gri.boy) { gri.v[it] < 0.6f }
            return Bilesenler.bul(m, gri.en, gri.boy).bilesenler.count { it.alan >= 20 }
        }
        val bagsiz = HarfBankasi("d", b.onay).also { k -> for (x in hepsi) k.ekle(Glif(x.karakter, x.en, x.boy, x.alfa, x.tabanY, x.xYukseklik, x.sayfa)) }
        val pb = parca(b); val ps = parca(bagsiz)
        assertTrue(pb < ps, "bağlı $pb parça, bağsız $ps parça")
    }

    @Test
    fun yazilisModeliYeniYazilislarUretir() {
        // V4: model yalnızca profilin kendi yazılışlarından kurulur; üretilen yazılış kaynağından farklı ama ona benzer.
        val b = kalam.first
        val glifler = Kalite.kullanilacaklar(b)
        val m = YazilisModeli.egit(glifler)
        assertNotNull(m)
        assertTrue(m.ciftSayisi >= YazilisModeli.EN_AZ_CIFT && m.bilesenler.isNotEmpty(), "çift ${m.ciftSayisi}")
        assertTrue(m.varyanslar.toList().zipWithNext().all { (a, c) -> a >= c })
        val g = glifler['a']!!.first()
        val yeni = m.uret(g, m.bukulme(FloatArray(m.bilesenler.size) { if (it == 0) 1.5f else 0.5f }, 0.5f))
        val s = Benzerlik.ncc(Benzerlik.vektor(g), Benzerlik.vektor(yeni))
        assertTrue(s in 0.8f..0.999f, "benzerlik $s")
        // Sıfır bükülme: aynı yazılış (yalnızca kenar payı eklenir).
        val ayni = m.uret(g, FloatArray(YazilisModeli.PARAM))
        assertTrue(Benzerlik.ncc(Benzerlik.vektor(g), Benzerlik.vektor(ayni)) > 0.999f)
        // Yazımda: eksiksiz, aynı tohumla aynı sonuç, modelsiz yazımdan farklı.
        val metin = "Yarın saat dokuzda buluşalım"
        val r1 = Yazici.yaz(b, metin, YaziAyari(damga = false, tohum = 9, yeniYazilislar = true))
        val r2 = Yazici.yaz(b, metin, YaziAyari(damga = false, tohum = 9, yeniYazilislar = true))
        val r0 = Yazici.yaz(b, metin, YaziAyari(damga = false, tohum = 9))
        assertTrue(r1.eksikler.isEmpty())
        assertTrue(r1.goruntu.piksel.contentEquals(r2.goruntu.piksel))
        assertFalse(r1.goruntu.piksel.contentEquals(r0.goruntu.piksel))
        // Tek yazılışlı harfler yetmez: çift yoksa model kurulmaz.
        assertNull(YazilisModeli.egit(glifler.mapValues { it.value.take(1) }))
    }

    @Test
    fun vuruslarCizimSirasiylaCikarVeVektorYazilir() {
        // V5: sırası bilinen vuruşlarla çizilmiş harflerde sıra ve yön geri çıkarılır.
        var dogru = 0; var toplam = 0
        for ((hi, c) in "abdefhkmnrstxzAEHKNRT47".withIndex()) {
            val (g, gercek) = SentetikHarf.ciz(c, java.util.Random(77L + hi))
            if (SentetikHarf.siraDogru(gercek, Vuruslar.cikar(g))) dogru++
            toplam++
        }
        assertTrue(dogru >= toplam * 85 / 100, "sıra doğru $dogru/$toplam")
        // Yazıda vuruşlar sayfa koordinatında; SVG ve PDF geçerli.
        val b = kalam.first
        val r = Yazici.yaz(b, "Kalem 2", YaziAyari(damga = false, tohum = 3, vektor = true))
        assertTrue(r.vuruslar.size >= 6, "vuruş ${r.vuruslar.size}")
        assertTrue(r.vuruslar.all { v -> v.x.all { it in -5f..r.goruntu.en + 5f } && v.y.all { it in -5f..r.goruntu.boy + 5f } })
        val svg = VektorCizim.svg(r, true)
        assertTrue(svg.startsWith("<?xml") && svg.contains("<path") && svg.contains("yapay"))
        val pdf = VektorCizim.pdf(r, false)
        val metin = String(pdf, Charsets.US_ASCII)
        assertTrue(metin.startsWith("%PDF-1.4") && metin.trimEnd().endsWith("%%EOF") && "f*\n" in metin)
        // K-27: harfler dolu katmanlarla; vektör çizim piksel çıktıyla en çok %6 (bulanık) farklı.
        assertTrue(r.dolgular.isNotEmpty() && "fill-rule=\"evenodd\"" in svg)
        val mr = (YaziAyari.MAVI shr 16) and 255
        val pik = FloatArray(r.goruntu.en * r.goruntu.boy) { ((246 - ((r.goruntu.piksel[it] shr 16) and 255)).toFloat() / (246 - mr)).coerceIn(0f, 1f) }
        val f = VektorCizim.fark(pik, VektorCizim.rasterleSayfa(r), r.goruntu.en, r.goruntu.boy, true)
        assertTrue(f < 0.06, "vektör farkı $f")
        // Vektör kapalıyken vuruş yok ve çizim aynı.
        val r0 = Yazici.yaz(b, "Kalem 2", YaziAyari(damga = false, tohum = 3))
        assertTrue(r0.vuruslar.isEmpty() && r0.dolgular.isEmpty())
        assertTrue(r0.goruntu.piksel.contentEquals(r.goruntu.piksel))
    }
}
