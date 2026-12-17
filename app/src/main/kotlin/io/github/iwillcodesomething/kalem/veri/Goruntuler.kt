package io.github.iwillcodesomething.kalem.veri

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kalem.cekirdek.Glif
import kalem.cekirdek.PngMetin
import kalem.cekirdek.RenkliGoruntu
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** Görüntü okuma, yazma, paylaşma. Hepsi cihazda; ağ yok. */
object Goruntuler {

    /** Fotoğrafı okur (EXIF yönünü ImageDecoder düzeltir), uzun kenarı [enUzun]'u aşarsa küçültür. */
    fun oku(ctx: Context, uri: Uri, enUzun: Int = 3000): Bitmap {
        val kaynak = ImageDecoder.createSource(ctx.contentResolver, uri)
        return ImageDecoder.decodeBitmap(kaynak) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val o = enUzun.toFloat() / max(w, h)
            if (o < 1f) decoder.setTargetSize(max(1, (w * o).roundToInt()), max(1, (h * o).roundToInt()))
        }
    }

    fun bayt(ctx: Context, uri: Uri): ByteArray? =
        ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }

    fun argb(b: Bitmap): IntArray {
        val p = IntArray(b.width * b.height)
        b.getPixels(p, 0, b.width, 0, 0, b.width, b.height)
        return p
    }

    fun bitmap(g: RenkliGoruntu): Bitmap = Bitmap.createBitmap(g.piksel, g.en, g.boy, Bitmap.Config.ARGB_8888)

    /** PNG olarak kodlar ve içine "yapay üretim" metin kaydını ekler. */
    fun etiketliPng(b: Bitmap): ByteArray {
        val o = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.PNG, 100, o)
        return PngMetin.ekle(o.toByteArray())
    }

    /** Glifi küçük önizleme görüntüsüne çevirir. */
    fun glifBitmap(g: Glif, murekkep: Int = 0xFF1F3A8A.toInt()): Bitmap {
        val p = IntArray(g.en * g.boy)
        for (i in p.indices) {
            val a = g.alfa[i].toInt() and 255
            p[i] = (a shl 24) or (murekkep and 0x00FFFFFF)
        }
        return Bitmap.createBitmap(p, g.en, g.boy, Bitmap.Config.ARGB_8888)
    }

    /** Galeriye (Resimler/Kalem) kaydeder. Android 10+ için izin gerekmez. */
    fun galeriyeKaydet(ctx: Context, png: ByteArray): Uri? {
        val r = ctx.contentResolver
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "kalem-${System.currentTimeMillis()}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Kalem")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return null
        r.openOutputStream(uri)?.use { it.write(png) }
        v.clear()
        v.put(MediaStore.Images.Media.IS_PENDING, 0)
        r.update(uri, v, null, null)
        return uri
    }

    fun paylas(ctx: Context, png: ByteArray) {
        val dizin = File(ctx.cacheDir, "paylas").apply { mkdirs() }
        val f = File(dizin, "kalem.png")
        f.writeBytes(png)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", f)
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Kamera uygulamasının fotoğrafı yazacağı geçici dosya. */
    fun cekimUri(ctx: Context): Uri {
        val dizin = File(ctx.cacheDir, "cekim").apply { mkdirs() }
        val f = File(dizin, "ornek-${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".dosyalar", f)
    }
}
