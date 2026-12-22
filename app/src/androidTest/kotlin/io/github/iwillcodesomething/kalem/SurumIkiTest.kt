package io.github.iwillcodesomething.kalem

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.iwillcodesomething.kalem.veri.Goruntuler
import io.github.iwillcodesomething.kalem.veri.ProfilDeposu
import kalem.cekirdek.Ayristirici
import kalem.cekirdek.HarfBankasi
import kalem.cekirdek.Kalite
import kalem.cekirdek.Onay
import kalem.cekirdek.OnayTuru
import kalem.cekirdek.OrnekMetin
import kalem.cekirdek.VektorCizim
import kalem.cekirdek.YaziAyari
import kalem.cekirdek.Yazici
import kalem.cekirdek.YazilisModeli
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Emülatörde 2.0.0 özellikleri: kişinin yazılışlarından model (V4, süre ölçülür), vuruşlar, SVG ve vektör PDF (V5),
 * bağ yönlü (sürüm 4) profilin kaydedilip açılması (1.3).
 */
@RunWith(AndroidJUnit4::class)
class SurumIkiTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val testCtx get() = InstrumentationRegistry.getInstrumentation().context

    private fun sayfa(yaziTipi: String, metin: String): Bitmap {
        val yt = Typeface.createFromAsset(testCtx.assets, "yazitipi/$yaziTipi.ttf")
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
    fun yeniYazilisModeliVeVektorCikti() {
        val b = sayfa("DancingScript", OrnekMetin.DOGAL)
        val banka = HarfBankasi("iki", Onay(OnayTuru.ORNEK_YAZI_TIPI, "Dancing Script", 0L))
        banka.ekle(Ayristirici.ayristir(b.width, b.height, Goruntuler.argb(b), OrnekMetin.DOGAL))
        // 1.3: bağ yönlü profil kaydedilip açılır.
        val depo = ProfilDeposu(ctx)
        val id = depo.kaydet(banka)
        val geri = depo.yukle(id)
        assertTrue(geri.glifler.values.flatten().any { g -> g.cikis?.yon?.isNaN() == false })

        // V4: model telefonda eğitilir; süre kaydedilir (S25+ hedefi < 2 dk).
        val bas = System.nanoTime()
        val m = YazilisModeli.egit(Kalite.kullanilacaklar(geri))
        val sn = (System.nanoTime() - bas) / 1e9
        Log.i("Kalem", "model eğitimi %.1f sn, ${m?.ciftSayisi} çift".format(sn))
        assertTrue("model eğitimi $sn sn", sn < 300)

        // V4 + V5: yeni yazılışlarla vektörlü yazım; satır süresi.
        val t0 = System.nanoTime()
        val r = Yazici.yaz(geri, "annem bahçede kitap okudu", YaziAyari(tohum = 3, yeniYazilislar = true, vektor = true))
        val satirSn = (System.nanoTime() - t0) / 1e9
        Log.i("Kalem", "bir satır (model önbellekte, vuruşlarla) %.2f sn".format(satirSn))
        assertTrue(r.eksikler.isEmpty())
        assertTrue("vuruş ${r.vuruslar.size}", r.vuruslar.size >= 10)
        val svg = VektorCizim.svg(r, true)
        assertTrue(svg.contains("<path") && svg.contains("yapay"))
        val pdf = VektorCizim.pdf(r, true)
        assertTrue(String(pdf, Charsets.US_ASCII).startsWith("%PDF-1.4"))
        assertNotNull(r.goruntu)
        depo.sil(id)
    }
}
