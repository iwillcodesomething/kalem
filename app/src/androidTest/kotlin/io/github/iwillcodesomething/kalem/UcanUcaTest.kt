package io.github.iwillcodesomething.kalem

import android.content.pm.PackageManager
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.iwillcodesomething.kalem.veri.Goruntuler
import io.github.iwillcodesomething.kalem.veri.OrnekSayfaCizici
import io.github.iwillcodesomething.kalem.veri.ProfilDeposu
import kalem.cekirdek.Ayristirici
import kalem.cekirdek.Damga
import kalem.cekirdek.HarfBankasi
import kalem.cekirdek.Onay
import kalem.cekirdek.OnayTuru
import kalem.cekirdek.OrnekMetin
import kalem.cekirdek.PngMetin
import kalem.cekirdek.YaziAyari
import kalem.cekirdek.Yazici
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Emülatörde: uygulama açılır, örnek sayfadan profil çıkar, yazı üretilir, damga bulunur. */
@RunWith(AndroidJUnit4::class)
class UcanUcaTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun uygulamaAcilir() {
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            s.onActivity { assertFalse(it.isFinishing) }
        }
    }

    @Test
    fun ornekSayfadanYaziyaTumHat() {
        val sayfa = OrnekSayfaCizici.ciz(ctx, OrnekMetin.METIN, 7L)
        val sonuc = Ayristirici.ayristir(sayfa.width, sayfa.height, Goruntuler.argb(sayfa), OrnekMetin.METIN)
        assertTrue("eşlenen satır ${sonuc.basariliSatir}", sonuc.basariliSatir >= OrnekMetin.SATIRLAR.size - 1)
        val banka = HarfBankasi("test", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Kalam", 0L))
        banka.ekle(sonuc.glifler)
        assertTrue("eksik: ${banka.eksikler()}", banka.eksikler().size <= 2)

        val depo = ProfilDeposu(ctx)
        val id = depo.kaydet(banka)
        val geri = depo.yukle(id)
        assertEquals(banka.glifSayisi, geri.glifSayisi)

        val yazi = Yazici.yaz(geri, OrnekMetin.DENEME_METNI, YaziAyari(tohum = 1))
        val bmp = Goruntuler.bitmap(yazi.goruntu)
        val png = Goruntuler.etiketliPng(bmp)
        assertNotNull(PngMetin.oku(png))
        assertTrue(Damga.denetle(bmp.width, bmp.height, Goruntuler.argb(bmp)).bulundu)
        depo.sil(id)
    }

    @Test
    fun internetIzniYok() {
        val pm = ctx.packageManager
        val bilgi = pm.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        val izinler = bilgi.requestedPermissions?.toList() ?: emptyList()
        assertFalse(izinler.toString(), "android.permission.INTERNET" in izinler)
    }
}
