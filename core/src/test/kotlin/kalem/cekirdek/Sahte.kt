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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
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
    fun sayfa(yazar: String, metin: String, tohum: Long, bozulma: Bozulma = Bozulma.YOK, boyut: Float = 70f, harfBoslugu: Float = 0.30f, satirEgimi: Float = 0f): BufferedImage {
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
            val taban0 = 90f + satirYuk * (si + 1) - satirYuk * 0.3f
            // Satır eğimi (derece): yalnızca V2 ölçümünde kullanılır; 0 iken eski sayfalar aynen çıkar.
            val egim = if (satirEgimi > 0f) Math.toRadians(((rnd.nextFloat() - 0.5f) * 2f * satirEgimi).toDouble()).toFloat() else 0f
            val x0 = x
            for (c in satir) {
                if (c == ' ') {
                    x += boyut * 0.18f; continue
                }
                val aci = (rnd.nextFloat() - 0.5f) * 6f
                val olcek = 1f + (rnd.nextFloat() - 0.5f) * 0.12f
                val dy = (rnd.nextFloat() - 0.5f) * boyut * 0.05f
                val eski = g.transform
                val t = AffineTransform()
                t.translate(x.toDouble(), (taban0 + (x - x0) * egim + dy).toDouble())
                t.rotate(Math.toRadians(aci.toDouble()))
                t.scale(olcek.toDouble(), olcek.toDouble())
                g.transform(t)
                g.drawString(c.toString(), 0f, 0f)
                g.transform = eski
                x += fm.charWidth(c) * olcek + boyut * harfBoslugu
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

    /**
     * Sayfayı masa üstünde, telefonla eğik açıdan çekilmiş gibi gösterir: koyu arka plan, perspektif,
     * lamba ışığı (bir köşe daha karanlık), sıcak renk, gürültü. [karanlik] 0..1 arası, ışığı kısar.
     */
    fun telefonFotografi(sayfa: BufferedImage, tohum: Long, karanlik: Float = 0f): BufferedImage {
        val rnd = Random(tohum)
        val en = 2600
        val boy = 2200
        val sw = sayfa.width.toFloat()
        val sh = sayfa.height.toFloat()
        val kaynak = argb(sayfa)
        // Kâğıdın fotoğraftaki köşeleri: hafif yamuk (kamera eğik tutulmuş).
        fun j() = (rnd.nextFloat() - 0.5f) * 120f
        val kose = listOf(
            330f + j() to 360f + j(),
            2270f + j() to 300f + j(),
            2380f + j() to 1880f + j(),
            220f + j() to 1820f + j(),
        )
        val h = Fotograf.homografi(kose, listOf(0f to 0f, 1f to 0f, 1f to 1f, 0f to 1f))
        val img = BufferedImage(en, boy, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until boy) for (x in 0 until en) {
            val w = h[6] * x + h[7] * y + 1f
            val u = (h[0] * x + h[1] * y + h[2]) / w
            val v = (h[3] * x + h[4] * y + h[5]) / w
            var r: Float; var g: Float; var b: Float
            if (u in 0f..1f && v in 0f..1f) {
                val p = kaynak[(v * (sh - 1)).toInt() * sayfa.width + (u * (sw - 1)).toInt()]
                r = ((p shr 16) and 255).toFloat(); g = ((p shr 8) and 255).toFloat(); b = (p and 255).toFloat()
            } else {
                // Koyu ahşap masa.
                val dalga = 12f * sin(y / 23f + sin(x / 300f) * 3f)
                r = 95f + dalga; g = 68f + dalga * 0.8f; b = 48f + dalga * 0.6f
            }
            val isik = (1f - karanlik) * (1f - 0.35f * (x.toFloat() / en) * (y.toFloat() / boy))
            val n = gauss(rnd) * 5f
            val rr = (r * isik * 1.02f + n).toInt().coerceIn(0, 255)
            val gg = (g * isik * 0.97f + n).toInt().coerceIn(0, 255)
            val bb = (b * isik * 0.88f + n).toInt().coerceIn(0, 255)
            img.setRGB(x, y, (rr shl 16) or (gg shl 8) or bb)
        }
        return jpeg(img, 0.85f)
    }

    /**
     * Kareli defter sayfasının ekranı dolduran fotoğrafı: açık kare çizgileri, solda spiral delikleri,
     * sağ boşlukta siyah bir kablo, bazı harflerde soluk kalem izi, köşeden gölge. Kâğıt kadrajın
     * kenarlarına değer (perspektif düzeltmesi yapılmamalı).
     */
    fun kareliDefterFotografi(sayfa: BufferedImage, tohum: Long): BufferedImage {
        val rnd = Random(tohum)
        val pay = (sayfa.width * 0.10f).toInt()
        val en = sayfa.width + pay
        val boy = sayfa.height
        val kaynak = argb(sayfa)
        val kare = max(12, sayfa.width / 40)
        val img = BufferedImage(en, boy, BufferedImage.TYPE_INT_RGB)
        // Soluk yazılmış bölgeler: rastgele birkaç yatay şerit.
        val solukSeritler = List(4) { rnd.nextInt(boy) to rnd.nextInt(boy / 30, boy / 12) }
        for (y in 0 until boy) for (x in 0 until en) {
            var v = 235f
            if ((x - pay) % kare == 0 || y % kare == 0) v = 214f
            val sx = x - pay
            if (sx in 0 until sayfa.width) {
                val p = kaynak[y * sayfa.width + sx]
                val murekkep = 1f - (p and 255) / 255f
                val soluk = solukSeritler.any { (u, k) -> y in u until u + k && sx % 7 < 4 }
                val koyuluk = if (soluk) 0.38f else 0.85f
                v = min(v, 235f * (1f - koyuluk * murekkep))
            }
            // Spiral delikleri.
            val dx = (x - pay * 0.35f) / (pay * 0.18f)
            val dy = ((y % (kare * 2)) - kare) / (kare * 0.45f)
            if (dx * dx + dy * dy < 1f) v = 25f
            // Kablo: sağ boşlukta kıvrılan kalın siyah çizgi.
            val kx = en * 0.82f + 60f * sin(y / 140f)
            if (abs(x - kx) < 9f) v = 18f + 10f * abs(x - kx) / 9f
            val isik = 1f - 0.4f * (x.toFloat() / en) * (y.toFloat() / boy)
            val n = gauss(rnd) * 4f
            val g = (v * isik + n).toInt().coerceIn(0, 255)
            img.setRGB(x, y, (g shl 16) or (g shl 8) or g)
        }
        return jpeg(img, 0.85f)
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
        b.ekle(s)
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

    /** Görüntüyü o oranında yeniden boyutlandırır (çift doğrusal). */
    fun olcekle(img: BufferedImage, o: Double): BufferedImage {
        val w = (img.width * o).toInt(); val h = (img.height * o).toInt()
        val c = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        val g = c.createGraphics()
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR)
        g.drawImage(img, 0, 0, w, h, null)
        g.dispose()
        return c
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
