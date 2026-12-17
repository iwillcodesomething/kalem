package io.github.iwillcodesomething.kalem.veri

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kalem.cekirdek.Glif
import kalem.cekirdek.GriGoruntu
import kalem.cekirdek.PngMetin
import kalem.cekirdek.RenkliGoruntu
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt

/** Görüntü okuma, yazma, paylaşma. Hepsi cihazda; ağ yok. */
object Goruntuler {

    /**
     * Fotoğrafı okur, EXIF yönünü düzeltir, uzun kenarı [enUzun]'u aşarsa küçültür, sRGB ARGB_8888'e çevirir.
     *
     * Önce ImageDecoder denenir. Sonuç neredeyse siyahsa ya da çözülemezse (ör. HDR/10 bit fotoğraf,
     * yarım yazılmış kamera dosyası) BitmapFactory + EXIF ile yeniden okunur ve hangisi daha aydınlıksa o seçilir.
     */
    fun oku(ctx: Context, uri: Uri, enUzun: Int = 3000): Bitmap {
        dosyaHazirOlsun(ctx, uri)
        val a = runCatching { imageDecoderIle(ctx, uri, enUzun) }
        val ilk = a.getOrNull()
        if (ilk != null && parlaklik(ilk) >= 0.16f) return ilk
        val b = runCatching { bitmapFactoryIle(ctx, uri, enUzun) }
        val ikinci = b.getOrNull()
        return when {
            ilk == null && ikinci == null -> throw IOException(
                "Fotoğraf açılamadı (${a.exceptionOrNull()?.message ?: b.exceptionOrNull()?.message}). Galeriden seçmeyi dene."
            )
            ilk == null -> ikinci!!
            ikinci == null -> ilk
            parlaklik(ikinci) > parlaklik(ilk) -> ikinci
            else -> ilk
        }
    }

    /** Kamera uygulaması dosyayı bitirmeden dönerse bekler: boyut 0'dan büyük ve sabit olana dek (en çok 4 sn). */
    private fun dosyaHazirOlsun(ctx: Context, uri: Uri) {
        fun boyut(): Long = runCatching {
            ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        }.getOrDefault(-1L)
        var onceki = boyut()
        if (onceki < 0) return // boyutu bilinmeyen kaynak (ör. fotoğraf seçici)
        val bitis = System.currentTimeMillis() + 4000
        while (System.currentTimeMillis() < bitis) {
            Thread.sleep(250)
            val simdi = boyut()
            if (simdi > 0 && simdi == onceki) return
            onceki = simdi
        }
        if (onceki <= 0L) throw IOException("Kamera fotoğrafı kaydetmedi (dosya boş). Yeniden çek ya da galeriden seç.")
    }

    private fun imageDecoderIle(ctx: Context, uri: Uri, enUzun: Int): Bitmap {
        val kaynak = ImageDecoder.createSource(ctx.contentResolver, uri)
        val b = ImageDecoder.decodeBitmap(kaynak) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            val w = info.size.width
            val h = info.size.height
            val o = enUzun.toFloat() / max(w, h)
            if (o < 1f) decoder.setTargetSize(max(1, (w * o).roundToInt()), max(1, (h * o).roundToInt()))
        }
        return argb8888(b)
    }

    private fun bitmapFactoryIle(ctx: Context, uri: Uri, enUzun: Int): Bitmap {
        val r = ctx.contentResolver
        val sinir = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, sinir) }
        var ornek = 1
        while (max(sinir.outWidth, sinir.outHeight) / (ornek * 2) >= enUzun) ornek *= 2
        val sec = BitmapFactory.Options().apply {
            inSampleSize = ornek
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB)
        }
        val ham = r.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, sec) }
            ?: throw IOException("BitmapFactory çözemedi")
        val yon = runCatching {
            r.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL
        val m = Matrix()
        when (yon) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
        }
        val donmus = if (m.isIdentity) ham else Bitmap.createBitmap(ham, 0, 0, ham.width, ham.height, m, true)
        val o = enUzun.toFloat() / max(donmus.width, donmus.height)
        val son = if (o < 1f) Bitmap.createScaledBitmap(donmus, max(1, (donmus.width * o).roundToInt()), max(1, (donmus.height * o).roundToInt()), true) else donmus
        return argb8888(son)
    }

    private fun argb8888(b: Bitmap): Bitmap =
        if (b.config == Bitmap.Config.ARGB_8888) b else b.copy(Bitmap.Config.ARGB_8888, false)

    /** Seyrek örnekle en açık %2'lik dilimin parlaklığı (0–1). Siyah gelen fotoğrafı yakalamak için. */
    fun parlaklik(b: Bitmap): Float {
        val adim = max(1, max(b.width, b.height) / 200)
        val l = ArrayList<Float>()
        var y = 0
        while (y < b.height) {
            var x = 0
            while (x < b.width) {
                val p = b.getPixel(x, y)
                l.add((0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)) / 255f)
                x += adim
            }
            y += adim
        }
        if (l.isEmpty()) return 0f
        l.sort()
        return l[(l.size * 0.98f).toInt().coerceAtMost(l.size - 1)]
    }

    /** Ayrıştırmaya giren gri (düzeltilmiş) görüntüyü önizleme için Bitmap'e çevirir. */
    fun griBitmap(g: GriGoruntu): Bitmap {
        val p = IntArray(g.en * g.boy) {
            val d = (g.v[it] * 255).toInt().coerceIn(0, 255)
            (0xFF shl 24) or (d shl 16) or (d shl 8) or d
        }
        return Bitmap.createBitmap(p, g.en, g.boy, Bitmap.Config.ARGB_8888)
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
    /** PNG'ye çevirir; [kayit] açıksa "yapay üretim" metin kaydını da ekler. */
    fun etiketliPng(b: Bitmap, kayit: Boolean = true): ByteArray {
        val o = ByteArrayOutputStream()
        b.compress(Bitmap.CompressFormat.PNG, 100, o)
        return if (kayit) PngMetin.ekle(o.toByteArray()) else o.toByteArray()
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
