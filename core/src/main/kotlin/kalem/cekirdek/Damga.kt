package kalem.cekirdek

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import kotlin.math.sqrt
import kotlin.random.Random

class DamgaSonucu(val guc: Double, val bulundu: Boolean)

/**
 * Görünmez damga: her Kalem çıktısına gözle görülmeyen (±4/255) bir desen eklenir.
 *
 * Desen 64×64 piksellik, 2×2 piksellik hücrelerden oluşan ±1 dizisidir ve sayfa boyunca
 * döşenir. Denetlerken görüntünün ince ayrıntısı 64'lük ızgaraya katlanır ve desenle
 * tüm kaydırmalarda karşılaştırılır; tepe değer diğerlerinden belirgin yüksekse damga vardır.
 * Kırpmaya ve orta kaliteli JPEG sıkıştırmasına dayanır; yeniden boyutlandırma ve çok
 * düşük kaliteli sıkıştırma damgayı silebilir (docs/ETIK.md).
 */
object Damga {
    const val DONEM = 64
    private const val HUCRE = 2
    private const val GUC = 4
    const val ESIK = 7.0
    private const val TOHUM = 0x4B414C454DL // "KALEM"

    private val desen: IntArray by lazy {
        val n = DONEM / HUCRE
        val r = Random(TOHUM)
        val hucreler = IntArray(n * n) { if (r.nextBoolean()) 1 else -1 }
        IntArray(DONEM * DONEM) { i ->
            val x = i % DONEM
            val y = i / DONEM
            hucreler[(y / HUCRE) * n + x / HUCRE]
        }
    }

    fun ekle(g: RenkliGoruntu) {
        for (y in 0 until g.boy) {
            val satir = (y % DONEM) * DONEM
            for (x in 0 until g.en) {
                val i = y * g.en + x
                val p = g.piksel[i]
                val d = GUC * desen[satir + x % DONEM]
                g.piksel[i] = Yazici.renk(((p shr 16) and 255) + d, ((p shr 8) and 255) + d, (p and 255) + d)
            }
        }
    }

    fun denetle(en: Int, boy: Int, argb: IntArray): DamgaSonucu {
        if (en < DONEM || boy < DONEM) return DamgaSonucu(0.0, false)
        val l = FloatArray(en * boy)
        for (i in argb.indices) {
            val p = argb[i]
            l[i] = 0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)
        }
        val ort = Islem.kutuBulanik(GriGoruntu(en, boy, l), 2)
        val kat = DoubleArray(DONEM * DONEM)
        for (y in 0 until boy) {
            val s = (y % DONEM) * DONEM
            for (x in 0 until en) {
                val i = y * en + x
                // Koyu mürekkep kenarları desenden çok daha güçlü; kırpılarak bastırılır.
                val r = (l[i] - ort.v[i]).coerceIn(-12f, 12f)
                kat[s + x % DONEM] += r.toDouble()
            }
        }
        val dizi = DoubleArray(DONEM * DONEM)
        var toplam = 0.0
        var kare = 0.0
        var enBuyuk = Double.NEGATIVE_INFINITY
        for (sy in 0 until DONEM) for (sx in 0 until DONEM) {
            var c = 0.0
            for (v in 0 until DONEM) {
                val ks = ((v + sy) % DONEM) * DONEM
                val ds = v * DONEM
                for (u in 0 until DONEM) c += kat[ks + (u + sx) % DONEM] * desen[ds + u]
            }
            dizi[sy * DONEM + sx] = c
            toplam += c
            kare += c * c
            if (c > enBuyuk) enBuyuk = c
        }
        val n = dizi.size
        val ortalama = toplam / n
        val sapma = sqrt(kotlin.math.max(1e-12, kare / n - ortalama * ortalama))
        val z = (enBuyuk - ortalama) / sapma
        return DamgaSonucu(z, z >= ESIK)
    }
}

/** PNG dosyasına metin (tEXt) kaydı ekler ve okur. Görüntü verisine dokunmaz. */
object PngMetin {
    const val ANAHTAR = "Kalem"
    const val DEGER = "Bu gorsel Kalem uygulamasiyla yapay olarak uretilmistir; gercek el yazisi degildir."

    fun ekle(png: ByteArray, anahtar: String = ANAHTAR, deger: String = DEGER): ByteArray {
        require(png.size > 33 && png[1] == 'P'.code.toByte() && png[2] == 'N'.code.toByte()) { "PNG değil" }
        val veri = (anahtar + "\u0000" + deger).toByteArray(Charsets.ISO_8859_1)
        val parca = ByteArrayOutputStream()
        fun int(v: Int) {
            parca.write((v ushr 24) and 255); parca.write((v ushr 16) and 255); parca.write((v ushr 8) and 255); parca.write(v and 255)
        }
        int(veri.size)
        val tur = "tEXt".toByteArray(Charsets.ISO_8859_1)
        parca.write(tur)
        parca.write(veri)
        val crc = CRC32()
        crc.update(tur)
        crc.update(veri)
        int(crc.value.toInt())
        // İmza (8) + IHDR (4 uzunluk + 4 tür + 13 veri + 4 crc = 25) = 33
        val cikis = ByteArrayOutputStream(png.size + parca.size())
        cikis.write(png, 0, 33)
        cikis.write(parca.toByteArray())
        cikis.write(png, 33, png.size - 33)
        return cikis.toByteArray()
    }

    fun oku(png: ByteArray, anahtar: String = ANAHTAR): String? {
        if (png.size < 33 || png[1] != 'P'.code.toByte()) return null
        var i = 8
        while (i + 8 <= png.size) {
            val uzunluk = ((png[i].toInt() and 255) shl 24) or ((png[i + 1].toInt() and 255) shl 16) or
                ((png[i + 2].toInt() and 255) shl 8) or (png[i + 3].toInt() and 255)
            if (uzunluk < 0 || i + 12 + uzunluk > png.size) return null
            val tur = String(png, i + 4, 4, Charsets.ISO_8859_1)
            if (tur == "tEXt") {
                val metin = String(png, i + 8, uzunluk, Charsets.ISO_8859_1)
                val sifir = metin.indexOf('\u0000')
                if (sifir > 0 && metin.substring(0, sifir) == anahtar) return metin.substring(sifir + 1)
            }
            if (tur == "IEND") return null
            i += 12 + uzunluk
        }
        return null
    }
}
