package kalem.cekirdek

import java.io.DataInputStream
import java.io.DataOutputStream
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Kişinin yazma davranışı (V2): harflerin kendisi değil, nasıl dizildikleri.
 *
 * Uzunluklar x yüksekliği cinsinden, açılar derecedir. Sayılar örnek sayfalardan ölçülür
 * ([Stil.Olcer]); yazıcı ([Yazici]) bunları varsayılan sabitlerin yerine kullanır.
 *
 * - Harf aralığı ve harfe özgü sol/sağ boşluk yalnızca birden çok harfli kelimelerden öğrenilir
 *   (örnek sayfada harfler tek tek yazıldığı için oradan öğrenilemez; doğal yazı sayfası gerekir).
 * - Kelime aralığı, taban oynaması, satır eğimi, satırlar arası boyut değişimi ve satır aralığı
 *   her sayfadan ölçülür.
 */
class Stil(
    val harfAraligi: Float,
    val harfAraligiSapma: Float,
    val harfBoslukSayisi: Int,
    val kelimeAraligi: Float,
    val kelimeAraligiSapma: Float,
    val kelimeBoslukSayisi: Int,
    val tabanSapma: Float,
    val satirEgimiSapma: Float,
    val olcekSapma: Float,
    val satirAraligi: Float,
    val solKenarSapma: Float,
    val satirSayisi: Int,
    /** Harfin sağında, ortalamadan fazla (+) ya da az (−) bıraktığı boşluk. */
    val sag: Map<Char, Float>,
    /** Harfin solunda, ortalamadan fazla (+) ya da az (−) bırakılan boşluk. */
    val sol: Map<Char, Float>,
) {
    /** Doğal yazıdan (kelimelerden) harf aralığı öğrenildi mi? */
    val harfAraligiVar get() = harfBoslukSayisi >= MIN_HARF_BOSLUGU

    fun yaz(o: DataOutputStream) {
        o.writeFloat(harfAraligi); o.writeFloat(harfAraligiSapma); o.writeInt(harfBoslukSayisi)
        o.writeFloat(kelimeAraligi); o.writeFloat(kelimeAraligiSapma); o.writeInt(kelimeBoslukSayisi)
        o.writeFloat(tabanSapma); o.writeFloat(satirEgimiSapma); o.writeFloat(olcekSapma)
        o.writeFloat(satirAraligi); o.writeFloat(solKenarSapma); o.writeInt(satirSayisi)
        for (m in listOf(sag, sol)) {
            o.writeInt(m.size)
            for ((c, v) in m.toSortedMap()) { o.writeChar(c.code); o.writeFloat(v) }
        }
    }

    override fun toString(): String =
        "Stil(harf=%.3f±%.3f n=%d, kelime=%.3f±%.3f n=%d, taban±%.3f, eğim±%.2f°, ölçek±%.3f, satır=%.2f, sol±%.3f, satır n=%d, harfe özgü %d/%d)".format(
            harfAraligi, harfAraligiSapma, harfBoslukSayisi, kelimeAraligi, kelimeAraligiSapma, kelimeBoslukSayisi,
            tabanSapma, satirEgimiSapma, olcekSapma, satirAraligi, solKenarSapma, satirSayisi, sag.size, sol.size,
        )

    companion object {
        const val MIN_HARF_BOSLUGU = 12

        fun oku(i: DataInputStream): Stil {
            val harfAraligi = i.readFloat(); val harfSapma = i.readFloat(); val harfSayi = i.readInt()
            val kelimeAraligi = i.readFloat(); val kelimeSapma = i.readFloat(); val kelimeSayi = i.readInt()
            val taban = i.readFloat(); val egim = i.readFloat(); val olcek = i.readFloat()
            val satirAraligi = i.readFloat(); val solKenar = i.readFloat(); val satirSayi = i.readInt()
            val haritalar = (0 until 2).map {
                val m = LinkedHashMap<Char, Float>()
                repeat(i.readInt()) { m[i.readChar()] = i.readFloat() }
                m
            }
            return Stil(
                harfAraligi, harfSapma, harfSayi, kelimeAraligi, kelimeSapma, kelimeSayi,
                taban, egim, olcek, satirAraligi, solKenar, satirSayi, haritalar[0], haritalar[1],
            )
        }

        /**
         * Kayıtlı bir profilin stiline yeni sayfanın stilini katar (uygulamada "Sayfa ekle"). Ham ölçümler profilde
         * saklanmadığı için alanlar örnek sayılarıyla ağırlıklı ortalanır; harfe özgü boşluklar daha çok harf
         * boşluğu ölçülmüş taraftan alınır.
         */
        fun karistir(eski: Stil?, yeni: Stil?): Stil? {
            if (eski == null) return yeni
            if (yeni == null) return eski
            fun ort(a: Float, na: Int, b: Float, nb: Int): Float = if (na + nb <= 0) (a + b) / 2f else (a * na + b * nb) / (na + nb)
            val hEski = eski.harfBoslukSayisi; val hYeni = yeni.harfBoslukSayisi
            val kEski = eski.kelimeBoslukSayisi; val kYeni = yeni.kelimeBoslukSayisi
            val sEski = eski.satirSayisi; val sYeni = yeni.satirSayisi
            val harfKaynak = if (hYeni > hEski) yeni else eski
            return Stil(
                harfAraligi = ort(eski.harfAraligi, hEski, yeni.harfAraligi, hYeni),
                harfAraligiSapma = ort(eski.harfAraligiSapma, hEski, yeni.harfAraligiSapma, hYeni),
                harfBoslukSayisi = hEski + hYeni,
                kelimeAraligi = ort(eski.kelimeAraligi, kEski, yeni.kelimeAraligi, kYeni),
                kelimeAraligiSapma = ort(eski.kelimeAraligiSapma, kEski, yeni.kelimeAraligiSapma, kYeni),
                kelimeBoslukSayisi = kEski + kYeni,
                tabanSapma = ort(eski.tabanSapma, sEski, yeni.tabanSapma, sYeni),
                satirEgimiSapma = ort(eski.satirEgimiSapma, sEski, yeni.satirEgimiSapma, sYeni),
                olcekSapma = ort(eski.olcekSapma, sEski, yeni.olcekSapma, sYeni),
                satirAraligi = ort(eski.satirAraligi, sEski, yeni.satirAraligi, sYeni),
                solKenarSapma = ort(eski.solKenarSapma, sEski, yeni.solKenarSapma, sYeni),
                satirSayisi = sEski + sYeni,
                sag = harfKaynak.sag, sol = harfKaynak.sol,
            )
        }

        /** Birden çok sayfanın ölçümlerini birleştirir. */
        fun birlestir(olcumler: List<Olcum>): Stil? {
            val satirlar = olcumler.flatMap { it.satirlar }
            if (satirlar.isEmpty()) return null
            val harf = satirlar.flatMap { it.harfBosluklari }
            // Doğal yazıdan yeterli kelime boşluğu yoksa örnek sayfadaki ayrık harf boşlukları kullanılır.
            val gercekKelime = satirlar.flatMap { it.kelimeBosluklari }
            val kelime = if (gercekKelime.size >= 8) gercekKelime else gercekKelime + satirlar.flatMap { it.ayrikBosluklar }
            val taban = satirlar.flatMap { it.tabanArtiklari }
            val egimler = satirlar.mapNotNull { it.egimDerece }
            val xyler = satirlar.filter { it.xyGuvenilir }.map { it.xy }
            val xyOrt = ortanca(xyler)
            val olcekler = if (xyOrt != null && xyOrt > 0f) xyler.map { it / xyOrt } else emptyList()
            val araliklar = olcumler.flatMap { it.satirAraliklari }
            // Satır başı oynaması her sayfanın kendi ortancasına göre ölçülür: iki sayfanın kenar boşluğu
            // farklıysa bu, satır başının oynaması değildir.
            // Örnek sayfanın satırları farklı karakterlerle başlar (a, Ö, 0, "."): ilk harfin mürekkep başlangıcı
            // karakterden karaktere değişir, bu satır başının oynaması değildir. Kelimeli (doğal yazı) en az üç
            // satır varsa satır başı yalnızca onlardan ölçülür (K-36).
            val kelimeli = { r: SatirOlcumu -> r.kelimeBosluklari.isNotEmpty() }
            val yalnizKelimeli = olcumler.sumOf { o -> o.satirlar.count(kelimeli) } >= 3
            val solKenarlar = olcumler.flatMap { o ->
                val l = if (yalnizKelimeli) o.satirlar.filter(kelimeli) else o.satirlar
                val m = ortanca(l.map { it.solX }) ?: 0f
                l.map { it.solX - m }
            }

            val ha = ortanca(harf.map { it.bosluk }) ?: 0.16f
            val (sag, sol) = harfeOzgu(harf, ha)
            return Stil(
                harfAraligi = ha,
                harfAraligiSapma = sapma(harf.map { it.bosluk }) ?: 0.045f,
                harfBoslukSayisi = harf.size,
                kelimeAraligi = ortanca(kelime) ?: 0.8f,
                kelimeAraligiSapma = sapma(kelime) ?: 0.12f,
                kelimeBoslukSayisi = kelime.size,
                tabanSapma = (sapma(taban) ?: 0.05f).coerceIn(0.01f, 0.2f),
                satirEgimiSapma = (sapma(egimler) ?: 0.5f).coerceIn(0.05f, 3f),
                olcekSapma = (sapma(olcekler) ?: 0.035f).coerceIn(0f, 0.2f),
                satirAraligi = (ortanca(araliklar) ?: 3.4f).coerceIn(2.2f, 6f),
                solKenarSapma = (sapma(solKenarlar) ?: 0.15f).coerceIn(0f, 1.5f),
                satirSayisi = satirlar.size,
                sag = sag, sol = sol,
            )
        }

        /**
         * Kelime içi boşluk ≈ ortalama + sağ[önceki] + sol[sonraki]. Harf başına küçük örneklemle aşırı
         * uydurmamak için büzme (k = 3 sanal gözlem) ve ±0,3 sınırı uygulanır.
         */
        private fun harfeOzgu(bosluklar: List<HarfBoslugu>, ort: Float): Pair<Map<Char, Float>, Map<Char, Float>> {
            if (bosluklar.size < MIN_HARF_BOSLUGU) return emptyMap<Char, Float>() to emptyMap()
            val sag = HashMap<Char, Float>()
            val sol = HashMap<Char, Float>()
            repeat(6) {
                for ((hedef, anahtar, diger) in listOf(
                    Triple(sag, { b: HarfBoslugu -> b.onceki }, { b: HarfBoslugu -> sol[b.sonraki] ?: 0f }),
                    Triple(sol, { b: HarfBoslugu -> b.sonraki }, { b: HarfBoslugu -> sag[b.onceki] ?: 0f }),
                )) {
                    val toplam = HashMap<Char, Float>()
                    val sayi = HashMap<Char, Int>()
                    for (b in bosluklar) {
                        val k = anahtar(b)
                        toplam[k] = (toplam[k] ?: 0f) + (b.bosluk - ort - diger(b))
                        sayi[k] = (sayi[k] ?: 0) + 1
                    }
                    hedef.clear()
                    for ((k, t) in toplam) if (sayi[k]!! >= 2) hedef[k] = (t / (sayi[k]!! + 3)).coerceIn(-0.3f, 0.3f)
                }
            }
            fun temiz(m: Map<Char, Float>) = m.filterValues { abs(it) >= 0.01f }.toSortedMap()
            return temiz(sag) to temiz(sol)
        }

        internal fun ortanca(l: List<Float>): Float? {
            if (l.isEmpty()) return null
            val s = l.sorted()
            return if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2f
        }

        /** Aykırı değerlere dayanıklı standart sapma: 1,4826 × ortanca mutlak sapma. */
        internal fun sapma(l: List<Float>): Float? {
            if (l.size < 3) return null
            val m = ortanca(l)!!
            return 1.4826f * ortanca(l.map { abs(it - m) })!!
        }

        /** Düz standart sapma (ölçüm tablosu için). */
        internal fun std(l: List<Float>): Float {
            if (l.size < 2) return 0f
            val m = l.average()
            return sqrt(l.sumOf { (it - m) * (it - m) } / (l.size - 1)).toFloat()
        }
    }

    class HarfBoslugu(val onceki: Char, val sonraki: Char, val bosluk: Float)

    /** Bir satırdan ölçülenler (x yüksekliği cinsinden). */
    class SatirOlcumu(
        val xy: Float,
        val xyGuvenilir: Boolean,
        val tabanY: Float,
        val solX: Float,
        val egimDerece: Float?,
        val harfBosluklari: List<HarfBoslugu>,
        /** Gerçek kelimeler (en az iki harf) arasındaki boşluklar. */
        val kelimeBosluklari: List<Float>,
        /** Tek harflik kelimelerin (örnek sayfadaki ayrı harfler) yanındaki boşluklar. */
        val ayrikBosluklar: List<Float>,
        val tabanArtiklari: List<Float>,
    )

    /** Bir sayfadan ölçülenler. */
    class Olcum(val satirlar: List<SatirOlcumu>, val satirAraliklari: List<Float>)
}
