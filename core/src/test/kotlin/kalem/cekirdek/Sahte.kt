package kalem.cekirdek

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.geom.AffineTransform
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Ölçüm için sahte "yazarlar": açık lisanslı (OFL) el yazısı yazı tipleri.
 *
 * Gerçek kişilerin el yazısı repoya girmez. Bunun yerine her yazı tipi bir yazar sayılır; harfler
 * tek tek, rastgele eğim/ölçek/taban kaymasıyla çizilir ve fotoğraf bozulmaları (döndürme, gölge,
 * gürültü, bulanıklık) eklenir. Yazı tipleri gerçek el yazısından daha tutarlı olduğu için ölçüm
 * iyimserdir (docs/DEGERLENDIRME.md).
 */
object Sahte {
    val YAZARLAR = listOf("Caveat", "Kalam", "PatrickHand", "IndieFlower", "ArchitectsDaughter", "ShadowsIntoLight")

    class Bozulma(val aci: Float = 0f, val golge: Float = 0f, val gurultu: Float = 0f, val bulanik: Int = 0) {
        companion object {
            val YOK = Bozulma()
            val HAFIF = Bozulma(aci = 1.2f, golge = 0.25f, gurultu = 4f, bulanik = 0)
            val KABA = Bozulma(aci = 3f, golge = 0.45f, gurultu = 9f, bulanik = 1)
        }
    }

    private val onbellek = HashMap<String, Font>()

    fun yaziTipi(ad: String, boyut: Float): Font {
        val f = onbellek.getOrPut(ad) {
            Sahte::class.java.getResourceAsStream("/yazitipleri/$ad.ttf")!!.use { Font.createFont(Font.TRUETYPE_FONT, it) }
        }
        return f.deriveFont(boyut)
    }

    /** Yazarın, verilen metni harfleri ayrı ayrı yazarak doldurduğu sayfa. */
    fun sayfa(yazar: String, metin: String, tohum: Long, bozulma: Bozulma = Bozulma.YOK, boyut: Float = 70f): BufferedImage {
        val rnd = Random(tohum)
        val font = yaziTipi(yazar, boyut)
        val satirlar = metin.lines()
        val en = 2400
        val satirYuk = (boyut * 1.9f).toInt()
        val boy = satirYuk * (satirlar.size + 1) + 120
        val img = BufferedImage(en, boy, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color(250, 249, 245)
        g.fillRect(0, 0, en, boy)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color(28, 40, 110)
        g.font = font
        val fm = g.fontMetrics
        for ((si, satir) in satirlar.withIndex()) {
            var x = 110f + rnd.nextFloat() * 20f
            val taban = 90f + satirYuk * (si + 1) - satirYuk * 0.3f
            for (c in satir) {
                if (c == ' ') {
                    x += boyut * 0.18f; continue
                }
                val aci = (rnd.nextFloat() - 0.5f) * 6f
                val olcek = 1f + (rnd.nextFloat() - 0.5f) * 0.12f
                val dy = (rnd.nextFloat() - 0.5f) * boyut * 0.05f
                val eski = g.transform
                val t = AffineTransform()
                t.translate(x.toDouble(), (taban + dy).toDouble())
                t.rotate(Math.toRadians(aci.toDouble()))
                t.scale(olcek.toDouble(), olcek.toDouble())
                g.transform(t)
                g.drawString(c.toString(), 0f, 0f)
                g.transform = eski
                x += fm.charWidth(c) * olcek + boyut * 0.30f
            }
        }
        g.dispose()
        return boz(img, bozulma, rnd)
    }

    fun boz(img: BufferedImage, b: Bozulma, rnd: Random): BufferedImage {
        if (b === Bozulma.YOK) return img
        val en = img.width
        val boy = img.height
        val renk = IntArray(en * boy)
        img.getRGB(0, 0, en, boy, renk, 0, en)
        // Renk kanallarını ayrı ayrı dönüştür.
        val kanallar = (0 until 3).map { k -> GriGoruntu(en, boy, FloatArray(en * boy) { i -> ((renk[i] shr (16 - 8 * k)) and 255) / 255f }) }
        val donmus = kanallar.map { Islem.dondur(it, -b.aci, 0.98f) }
        val bulanik = if (b.bulanik > 0) donmus.map { Islem.kutuBulanik(it, b.bulanik) } else donmus
        val cikis = BufferedImage(en, boy, BufferedImage.TYPE_INT_RGB)
        val ga = rnd.nextFloat() * 6.28f
        for (y in 0 until boy) for (x in 0 until en) {
            // Gölge: sayfa boyunca doğrusal ışık farkı.
            val u = (x.toFloat() / en - 0.5f) * cos(ga) + (y.toFloat() / boy - 0.5f) * sin(ga)
            val isik = 1f - b.golge * (u + 0.5f)
            val n = gauss(rnd) * b.gurultu
            val i = y * en + x
            val r = (bulanik[0].v[i] * 255f * isik + n).toInt().coerceIn(0, 255)
            val gg = (bulanik[1].v[i] * 255f * isik + n).toInt().coerceIn(0, 255)
            val bb = (bulanik[2].v[i] * 255f * isik + n).toInt().coerceIn(0, 255)
            cikis.setRGB(x, y, (r shl 16) or (gg shl 8) or bb)
        }
        return cikis
    }

    private fun gauss(r: Random): Float {
        val u = r.nextDouble(1e-9, 1.0)
        val v = r.nextDouble()
        return (sqrt(-2 * kotlin.math.ln(u)) * cos(2 * Math.PI * v)).toFloat()
    }

    fun argb(img: BufferedImage): IntArray {
        val p = IntArray(img.width * img.height)
        img.getRGB(0, 0, img.width, img.height, p, 0, img.width)
        return p
    }

    fun bufferedImage(g: RenkliGoruntu): BufferedImage {
        val img = BufferedImage(g.en, g.boy, BufferedImage.TYPE_INT_RGB)
        img.setRGB(0, 0, g.en, g.boy, g.piksel, 0, g.en)
        return img
    }

    fun banka(yazar: String, img: BufferedImage, metin: String): Pair<HarfBankasi, AyristirmaSonucu> {
        val s = Ayristirici.ayristir(img.width, img.height, argb(img), metin)
        val b = HarfBankasi(yazar, Onay(OnayTuru.ORNEK_YAZI_TIPI, yazar, 0L))
        b.ekle(s.glifler)
        return b to s
    }

    /** Yazı tipinin bozulmasız, tek karakterlik glifi: kesilen harfin doğru karaktere atanıp atanmadığını sınamak için. */
    fun temizGlif(yazar: String, c: Char): Glif {
        val font = yaziTipi(yazar, 70f)
        val img = BufferedImage(200, 200, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.color = Color.WHITE
        g.fillRect(0, 0, 200, 200)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.color = Color.BLACK
        g.font = font
        g.drawString(c.toString(), 60, 130)
        g.dispose()
        val alfa = ByteArray(200 * 200) { i -> (255 - (img.getRGB(i % 200, i / 200) and 255)).toByte() }
        return Glif(c, 200, 200, alfa, 130f, 30f, 0)
    }

    fun jpeg(img: BufferedImage, kalite: Float): BufferedImage {
        val w = ImageIO.getImageWritersByFormatName("jpg").next()
        val p = w.defaultWriteParam
        p.compressionMode = ImageWriteParam.MODE_EXPLICIT
        p.compressionQuality = kalite
        val o = ByteArrayOutputStream()
        ImageIO.createImageOutputStream(o).use { ios ->
            w.output = ios
            w.write(null, IIOImage(img, null, null), p)
        }
        w.dispose()
        return ImageIO.read(ByteArrayInputStream(o.toByteArray()))
    }

    fun png(img: BufferedImage): ByteArray {
        val o = ByteArrayOutputStream()
        ImageIO.write(img, "png", o)
        return o.toByteArray()
    }
}
