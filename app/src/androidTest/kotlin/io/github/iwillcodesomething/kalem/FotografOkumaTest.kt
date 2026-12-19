package io.github.iwillcodesomething.kalem

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Gainmap
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.iwillcodesomething.kalem.veri.Goruntuler
import io.github.iwillcodesomething.kalem.veri.OrnekSayfaCizici
import kalem.cekirdek.Ayristirici
import kalem.cekirdek.Fotograf
import kalem.cekirdek.OrnekMetin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Telefon fotoğrafının okunma yolu: kameranın yazdığı dosya FileProvider üzerinden açılır,
 * EXIF yönü, HDR (gain map) fotoğraf, masada eğik çekim ve siyah kare denenir.
 */
@RunWith(AndroidJUnit4::class)
class FotografOkumaTest {
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    /** Kamera uygulamasının yazdığı gibi: cache/cekim altına JPEG, FileProvider URI'si. */
    private fun kameraDosyasi(b: Bitmap, ad: String, exifYon: Int? = null): Uri {
        val dizin = File(ctx.cacheDir, "cekim").apply { mkdirs() }
        val f = File(dizin, ad)
        f.outputStream().use { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        if (exifYon != null) ExifInterface(f.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, exifYon.toString())
            saveAttributes()
        }
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", f)
    }

    /** Örnek sayfayı koyu masaya, yamuk açıyla ve lamba ışığıyla yerleştirir (dikey telefon karesi). */
    private fun masadaCekim(karanlik: Float = 0f): Bitmap {
        val sayfa = OrnekSayfaCizici.ciz(ctx, OrnekMetin.METIN, 13L)
        val en = 3000
        val boy = 4000
        val b = Bitmap.createBitmap(en, boy, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(Color.rgb(92, 66, 47))
        val m = Matrix()
        val w = sayfa.width.toFloat()
        val h = sayfa.height.toFloat()
        // Sayfa dik kare içinde, yamuk (telefon eğik tutulmuş).
        m.setPolyToPoly(
            floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h), 0,
            floatArrayOf(330f, 1150f, 2700f, 1050f, 2780f, 2750f, 250f, 2650f), 0, 4,
        )
        c.drawBitmap(sayfa, m, Paint(Paint.FILTER_BITMAP_FLAG))
        if (karanlik > 0f) c.drawColor(Color.argb((karanlik * 255).toInt(), 0, 0, 0))
        return b
    }

    @Test
    fun exifYonuDuzeltilir() {
        val b = Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val uri = kameraDosyasi(b, "exif.jpg", ExifInterface.ORIENTATION_ROTATE_90)
        val o = Goruntuler.oku(ctx, uri)
        assertEquals(300, o.width)
        assertEquals(400, o.height)
        assertTrue(Goruntuler.parlaklik(o) > 0.9f)
    }

    @Test
    fun hdrFotografSiyahGelmez() {
        assumeTrue(Build.VERSION.SDK_INT >= 34)
        val b = masadaCekim()
        val kazanc = Bitmap.createBitmap(b.width / 4, b.height / 4, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
        b.gainmap = Gainmap(kazanc)
        val uri = kameraDosyasi(b, "hdr.jpg", ExifInterface.ORIENTATION_NORMAL)
        val o = Goruntuler.oku(ctx, uri)
        assertTrue("parlaklık ${Goruntuler.parlaklik(o)}", Goruntuler.parlaklik(o) > 0.6f)
        val h = Fotograf.hazirla(o.width, o.height, Goruntuler.argb(o))
        assertNull(h.rapor.hata)
    }

    @Test
    fun masadaEgikCekimdenHarflerCikar() {
        val uri = kameraDosyasi(masadaCekim(), "masa.jpg")
        val o = Goruntuler.oku(ctx, uri)
        val h = Fotograf.hazirla(o.width, o.height, Goruntuler.argb(o))
        assertNull(h.rapor.hata)
        assertTrue(h.rapor.ozet, h.rapor.kagitKesildi)
        val s = Ayristirici.ayristir(h.goruntu, OrnekMetin.METIN)
        assertTrue("eşlenen satır ${s.basariliSatir}, ${h.rapor.ozet}", s.basariliSatir >= OrnekMetin.SATIRLAR.size - 2)
    }

    @Test
    fun siyahKareAciklamaylaReddedilir() {
        val b = Bitmap.createBitmap(1200, 1600, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(4, 4, 4)) }
        val o = Goruntuler.oku(ctx, kameraDosyasi(b, "siyah.jpg"))
        assertNotNull(Fotograf.hazirla(o.width, o.height, Goruntuler.argb(o)).rapor.hata)
    }
}
