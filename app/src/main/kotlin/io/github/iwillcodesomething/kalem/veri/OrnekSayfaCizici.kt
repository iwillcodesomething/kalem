package io.github.iwillcodesomething.kalem.veri

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.random.Random

/**
 * "Örnekle dene" için sahte örnek sayfa: açık lisanslı Kalam yazı tipiyle (OFL), harfleri tek tek
 * rastgele eğim, ölçek ve kaymayla çizer. Kullanıcı kâğıda yazmadan bütün hattı telefonda görür.
 */
object OrnekSayfaCizici {
    fun ciz(ctx: Context, metin: String, tohum: Long = 42L, boyut: Float = 70f): Bitmap {
        val yaziTipi = Typeface.createFromAsset(ctx.assets, "yazitipi/Kalam.ttf")
        val rnd = Random(tohum)
        val satirlar = metin.lines()
        val en = 2400
        val satirYuk = (boyut * 1.9f).toInt()
        val boy = satirYuk * (satirlar.size + 1) + 120
        val bmp = Bitmap.createBitmap(en, boy, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(250, 249, 245))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = yaziTipi
            textSize = boyut
            color = Color.rgb(28, 40, 110)
        }
        for ((si, satir) in satirlar.withIndex()) {
            var x = 110f + rnd.nextFloat() * 20f
            val taban = 90f + satirYuk * (si + 1) - satirYuk * 0.3f
            for (ch in satir) {
                if (ch == ' ') {
                    x += boyut * 0.18f; continue
                }
                val aci = (rnd.nextFloat() - 0.5f) * 6f
                val olcek = 1f + (rnd.nextFloat() - 0.5f) * 0.12f
                val dy = (rnd.nextFloat() - 0.5f) * boyut * 0.05f
                c.save()
                c.translate(x, taban + dy)
                c.rotate(aci)
                c.scale(olcek, olcek)
                c.drawText(ch.toString(), 0f, 0f, p)
                c.restore()
                x += p.measureText(ch.toString()) * olcek + boyut * 0.30f
            }
        }
        return bmp
    }
}
