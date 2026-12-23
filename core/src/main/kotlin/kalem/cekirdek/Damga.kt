package kalem.cekirdek

import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import kotlin.math.sqrt
import kotlin.random.Random

/** [olcek]: damganın bulunduğu ölçek (1 = özgün boyut, 0,5 = yarı boyuta küçültülmüş). */
class DamgaSonucu(val guc: Double, val bulundu: Boolean, val olcek: Double = 1.0)

/**
 * Görünmez damga: her Kalem çıktısına gözle görülmeyen (±4/255) bir desen eklenir.
 *
 * Desen 64×64 piksellik, 2×2 piksellik hücrelerden oluşan ±1 dizisidir ve sayfa boyunca
 * döşenir. Denetlerken görüntünün ince ayrıntısı 64'lük ızgaraya katlanır ve desenle
 * tüm kaydırmalarda karşılaştırılır; tepe değer diğerlerinden belirgin yüksekse damga vardır.
 * Kırpmaya ve orta kaliteli JPEG sıkıştırmasına dayanır. Küçültülmüş görüntüde (K-29) desenin dönemi
 * ince ayrıntının öz-ilintisinden kestirilir, görüntü bu ölçekte özgün ızgaraya katlanır. Çok düşük kaliteli
 * sıkıştırma ve çok küçültme damgayı silebilir (docs/ETIK.md).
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

    /** Görüntünün ince ayrıntısı: parlaklık − 5×5 ortalaması, ±12'de kırpılmış (koyu mürekkep kenarları bastırılır). */
    private fun artik(en: Int, boy: Int, argb: IntArray): DoubleArray {
        val l = FloatArray(en * boy)
        for (i in argb.indices) {
            val p = argb[i]
            l[i] = 0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)
        }
        val ort = Islem.kutuBulanik(GriGoruntu(en, boy, l), 2)
        return DoubleArray(en * boy) { (l[it] - ort.v[it]).coerceIn(-12f, 12f).toDouble() }
    }

    /**
     * Ayrıntı, [s] ölçeğinde özgün 64'lük ızgaraya katlanır (piksel merkezi özgün koordinatta (x+0,5)/s) ve desenle
     * tüm kaydırmalarda ilişkilendirilir. Dönüş: en yüksek ilintinin ortalamadan kaç sapma uzak olduğu.
     */
    private fun guc(r: DoubleArray, en: Int, boy: Int, s: Double): Double {
        val ox = IntArray(en) { Math.floorMod(Math.floor((it + 0.5) / s).toLong(), DONEM.toLong()).toInt() }
        val oy = IntArray(boy) { Math.floorMod(Math.floor((it + 0.5) / s).toLong(), DONEM.toLong()).toInt() * DONEM }
        val kat = DoubleArray(DONEM * DONEM)
        for (y in 0 until boy) {
            val sy = oy[y]; val i0 = y * en
            for (x in 0 until en) kat[sy + ox[x]] += r[i0 + x]
        }
        val dizi = Fft64.ilinti(kat, desenFft)
        var toplam = 0.0; var kare = 0.0; var enBuyuk = Double.NEGATIVE_INFINITY
        for (c in dizi) { toplam += c; kare += c * c; if (c > enBuyuk) enBuyuk = c }
        val n = dizi.size
        val ortalama = toplam / n
        val sapma = sqrt(kotlin.math.max(1e-12, kare / n - ortalama * ortalama))
        return (enBuyuk - ortalama) / sapma
    }

    private val desenFft by lazy { Fft64.donustur(DoubleArray(DONEM * DONEM) { desen[it].toDouble() }) }

    /**
     * Desenin görüntüdeki dönemi (piksel): ortadaki en çok 1024×1024'lük bölgenin ayrıntısının yatay ve dikey
     * öz-ilintisinin 12–199 piksel arasındaki tepesi, parabolle ondalığa inceltilir. Tepe dönemin bir katı olabilir.
     */
    private fun donemKestir(r: DoubleArray, en: Int, boy: Int): Double? {
        val w = kotlin.math.min(en, ARAMA_BOLGESI); val h = kotlin.math.min(boy, ARAMA_BOLGESI)
        val x0 = (en - w) / 2; val y0 = (boy - h) / 2
        val b = DoubleArray(w * h)
        var ort = 0.0
        for (y in 0 until h) for (x in 0 until w) { val v = r[(y0 + y) * en + x0 + x]; b[y * w + x] = v; ort += v }
        ort /= b.size
        for (i in b.indices) b[i] -= ort
        val enCok = kotlin.math.min(DONEM_UST, kotlin.math.min(w, h) - 2)
        if (enCok <= DONEM_ALT + 1) return null
        val v = DoubleArray(enCok + 1)
        for (k in DONEM_ALT - 1..enCok) {
            var t = 0.0
            for (y in 0 until h) { val i0 = y * w; for (x in 0 until w - k) t += b[i0 + x] * b[i0 + x + k] }
            for (y in 0 until h - k) { val i0 = y * w; val i1 = (y + k) * w; for (x in 0 until w) t += b[i0 + x] * b[i1 + x] }
            v[k] = t
        }
        var k = DONEM_ALT
        for (j in DONEM_ALT..enCok - 1) if (v[j] > v[k]) k = j
        val a = v[k - 1]; val c = v[k + 1]; val pay = a - 2 * v[k] + c
        val ofset = if (pay < 0) 0.5 * (a - c) / pay else 0.0
        return k + ofset
    }

    fun denetle(en: Int, boy: Int, argb: IntArray): DamgaSonucu {
        if (en < DONEM || boy < DONEM) return DamgaSonucu(0.0, false)
        val r = artik(en, boy, argb)
        var enIyi = guc(r, en, boy, 1.0)
        var enIyiS = 1.0
        if (enIyi < ESIK) {
            // Küçültülmüş (ya da büyütülmüş) olabilir: kestirilen dönemin 1..8'de birlerini ve çevresini dene.
            val d = donemKestir(r, en, boy)
            if (d != null) for (m in 1..8) {
                val s0 = d / DONEM / m
                if (s0 < OLCEK_ALT || s0 > OLCEK_UST) continue
                for (i in -3..3) {
                    val s = s0 + i * 0.001
                    val z = guc(r, en, boy, s)
                    if (z > enIyi) { enIyi = z; enIyiS = s }
                }
            }
        }
        return DamgaSonucu(enIyi, enIyi >= ESIK, enIyiS)
    }

    private const val ARAMA_BOLGESI = 1024
    private const val DONEM_ALT = 12
    private const val DONEM_UST = 199
    private const val OLCEK_ALT = 0.25
    private const val OLCEK_UST = 2.0
}

/** 64×64 karmaşık hızlı Fourier dönüşümü (yalnızca damga ilintisi için). */
internal object Fft64 {
    private const val N = 64
    private val cosT = DoubleArray(N / 2) { kotlin.math.cos(-2 * Math.PI * it / N) }
    private val sinT = DoubleArray(N / 2) { kotlin.math.sin(-2 * Math.PI * it / N) }
    private val ters = IntArray(N) { Integer.reverse(it) ushr (32 - 6) }

    private fun fft1(re: DoubleArray, im: DoubleArray, o: Int, adim: Int, geri: Boolean) {
        for (i in 0 until N) { val j = ters[i]; if (j > i) {
            val a = o + i * adim; val b = o + j * adim
            var t = re[a]; re[a] = re[b]; re[b] = t; t = im[a]; im[a] = im[b]; im[b] = t
        } }
        var boyut = 2
        while (boyut <= N) {
            val yari = boyut / 2; val kat = N / boyut
            var bas = 0
            while (bas < N) {
                for (k in 0 until yari) {
                    val c = cosT[k * kat]; val s = if (geri) -sinT[k * kat] else sinT[k * kat]
                    val a = o + (bas + k) * adim; val b = o + (bas + k + yari) * adim
                    val tr = re[b] * c - im[b] * s; val ti = re[b] * s + im[b] * c
                    re[b] = re[a] - tr; im[b] = im[a] - ti; re[a] += tr; im[a] += ti
                }
                bas += boyut
            }
            boyut *= 2
        }
    }

    private fun fft2(re: DoubleArray, im: DoubleArray, geri: Boolean) {
        for (y in 0 until N) fft1(re, im, y * N, 1, geri)
        for (x in 0 until N) fft1(re, im, x, N, geri)
    }

    /** Gerçek 64×64 dizinin dönüşümü: [gerçek kısımlar, sanal kısımlar]. */
    fun donustur(a: DoubleArray): Array<DoubleArray> {
        val re = a.copyOf(); val im = DoubleArray(N * N)
        fft2(re, im, false)
        return arrayOf(re, im)
    }

    /** Döngüsel ilinti: c[sy, sx] = Σ a[(v+sy)%64, (u+sx)%64] · b[v, u]; [bF] b'nin dönüşümü. */
    fun ilinti(a: DoubleArray, bF: Array<DoubleArray>): DoubleArray {
        val (ar, ai) = donustur(a)
        val re = DoubleArray(N * N); val im = DoubleArray(N * N)
        for (i in 0 until N * N) {
            // A · eşlenik(B)
            re[i] = ar[i] * bF[0][i] + ai[i] * bF[1][i]
            im[i] = ai[i] * bF[0][i] - ar[i] * bF[1][i]
        }
        fft2(re, im, true)
        for (i in 0 until N * N) re[i] /= (N * N).toDouble()
        return re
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
