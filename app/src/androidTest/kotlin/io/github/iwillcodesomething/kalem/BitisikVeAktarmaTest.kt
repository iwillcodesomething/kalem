package io.github.iwillcodesomething.kalem

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.iwillcodesomething.kalem.arayuz.dosyaAdi
import io.github.iwillcodesomething.kalem.veri.Goruntuler
import io.github.iwillcodesomething.kalem.veri.ProfilDeposu
import kalem.cekirdek.Ayristirici
import kalem.cekirdek.Fotograf
import kalem.cekirdek.HarfBankasi
import kalem.cekirdek.Onay
import kalem.cekirdek.OnayTuru
import kalem.cekirdek.OrnekMetin
import kalem.cekirdek.YaziAyari
import kalem.cekirdek.Yazici
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Emülatörde, 1.0 öncesi kararlılık: bitişik yazılmış sayfadan profil (V3), profili dışa/içe aktarma, var olan
 * profile sayfa ekleme, çok büyük fotoğraf ve bozuk profil dosyası.
 */
@RunWith(AndroidJUnit4::class)
class BitisikVeAktarmaTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val testCtx get() = InstrumentationRegistry.getInstrumentation().context

    /** Açık lisanslı bitişik yazı tipiyle (Dancing Script, OFL) kelime kelime çizilmiş sayfa. */
    private fun bitisikSayfa(metin: String): Bitmap {
        val yt = Typeface.createFromAsset(testCtx.assets, "yazitipi/DancingScript.ttf")
        val boyut = 64f
        val satirlar = metin.lines()
        val satirYuk = (boyut * 2f).toInt()
        val bmp = Bitmap.createBitmap(1900, satirYuk * (satirlar.size + 1) + 120, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(248, 247, 242))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = yt; textSize = boyut; color = Color.rgb(28, 40, 110) }
        for ((si, s) in satirlar.withIndex()) c.drawText(s, 110f, 90f + satirYuk * (si + 1) - satirYuk * 0.3f, p)
        return bmp
    }

    @Test
    fun bitisikSayfadanBagliYazi() {
        val b = bitisikSayfa(OrnekMetin.DOGAL)
        val h = Fotograf.hazirla(b.width, b.height, Goruntuler.argb(b))
        val s = Ayristirici.ayristir(h.goruntu, OrnekMetin.DOGAL)
        assertTrue("eşlenen satır ${s.basariliSatir}/${s.satirlar.size}", s.basariliSatir >= s.satirlar.size - 1)
        val banka = HarfBankasi("bitişik", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Dancing Script", 0L))
        banka.ekle(s)
        val bagli = banka.glifler.values.flatten().count { it.giris != null || it.cikis != null }
        assertTrue("bağ noktalı yazılış $bagli", bagli >= banka.glifSayisi / 2)

        val depo = ProfilDeposu(ctx)
        val id = depo.kaydet(banka)
        val geri = depo.yukle(id)
        assertEquals(bagli, geri.glifler.values.flatten().count { it.giris != null || it.cikis != null })
        val yazi = Yazici.yaz(geri, "annem bahçede kitap okudu", YaziAyari(tohum = 3))
        assertTrue(yazi.goruntu.en > 0 && yazi.goruntu.boy > 0)
        depo.sil(id)
    }

    @Test
    fun profilDisaVeIceAktarilir() {
        val depo = ProfilDeposu(ctx)
        val b = bitisikSayfa(OrnekMetin.DOGAL)
        val banka = HarfBankasi("aktarma", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Dancing Script", 0L))
        banka.ekle(Ayristirici.ayristir(b.width, b.height, Goruntuler.argb(b), OrnekMetin.DOGAL))
        val id = depo.kaydet(banka)
        val o = ByteArrayOutputStream()
        depo.disaAktar(id, o)
        val yeni = depo.iceAktar(o.toByteArray().inputStream())
        val a = depo.yukle(yeni)
        assertEquals(banka.glifSayisi, a.glifSayisi)
        assertEquals(banka.onay, a.onay)
        assertEquals("aktarma.klm", dosyaAdi("aktarma"))
        assertEquals("El-yazım.klm", dosyaAdi("El yazım/?"))
        // Bozuk ya da başka bir dosya içe aktarılmaz, mevcut profiller bozulmaz.
        val once = depo.liste().size
        try {
            depo.iceAktar("bu bir profil değil".toByteArray().inputStream())
            fail("bozuk dosya kabul edildi")
        } catch (_: Exception) {
        }
        assertEquals(once, depo.liste().size)
        depo.sil(id); depo.sil(yeni)
    }

    @Test
    fun varOlanProfileSayfaEklenir() {
        val depo = ProfilDeposu(ctx)
        val b = bitisikSayfa(OrnekMetin.DOGAL)
        val banka = HarfBankasi("ekleme", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Dancing Script", 0L))
        banka.ekle(Ayristirici.ayristir(b.width, b.height, Goruntuler.argb(b), OrnekMetin.DOGAL))
        val id = depo.kaydet(banka)
        val yuklenen = depo.yukle(id)
        val oncekiStil = yuklenen.stil
        assertNotNull(oncekiStil)
        val b2 = bitisikSayfa(OrnekMetin.DENEME_METNI)
        yuklenen.ekle(Ayristirici.ayristir(b2.width, b2.height, Goruntuler.argb(b2), OrnekMetin.DENEME_METNI))
        depo.kaydet(yuklenen, id)
        val son = depo.yukle(id)
        assertEquals(2, son.sayfaSayisi)
        assertTrue(son.glifSayisi > banka.glifSayisi)
        // Eski sayfanın stil ölçümü kaybolmaz: satır sayısı iki sayfanın toplamıdır.
        assertTrue(son.stil!!.satirSayisi > oncekiStil!!.satirSayisi)
        depo.sil(id)
    }

    @Test
    fun cokBuyukFotografKucultulerekOkunur() {
        // 24 MP kamera fotoğrafı büyüklüğünde bir JPEG: bellek taşmadan küçültülerek okunmalı.
        val buyuk = Bitmap.createBitmap(6000, 4000, Bitmap.Config.RGB_565)
        Canvas(buyuk).drawColor(Color.WHITE)
        val f = File(ctx.cacheDir, "buyuk.jpg")
        f.outputStream().use { buyuk.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        buyuk.recycle()
        val okunan = Goruntuler.oku(ctx, Uri.fromFile(f))
        assertTrue("${okunan.width}x${okunan.height}", maxOf(okunan.width, okunan.height) <= 3000)
        val h = Fotograf.hazirla(okunan.width, okunan.height, Goruntuler.argb(okunan))
        assertNotNull("boş sayfa için açıklama beklenir", h.rapor.hata)
        f.delete()
    }
}
