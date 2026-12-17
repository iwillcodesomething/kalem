package kalem.cekirdek

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.io.OutputStream
import kotlin.math.max

/**
 * Örnek sayfadan kesilmiş tek bir harf görüntüsü.
 *
 * [alfa] 0..255 mürekkep yoğunluğudur (0 = boş kâğıt). [tabanY], harfin oturduğu satır
 * çizgisinin glif içindeki dikey konumudur (piksel). [xYukseklik], harfin alındığı satırdaki
 * küçük harf yüksekliğidir (piksel); çizerken ölçek bununla bulunur.
 */
class Glif(
    val karakter: Char,
    val en: Int,
    val boy: Int,
    val alfa: ByteArray,
    val tabanY: Float,
    val xYukseklik: Float,
    val sayfa: Int,
) {
    init {
        require(alfa.size == en * boy)
    }

    fun alfaAl(x: Int, y: Int): Float = (alfa[y * en + x].toInt() and 255) / 255f

    /** Mürekkebin kapladığı yatay aralık (boş kenarlar hariç). */
    val murekkepAraligi: IntRange by lazy {
        var a = en
        var b = -1
        for (y in 0 until boy) for (x in 0 until en) {
            if ((alfa[y * en + x].toInt() and 255) > 20) {
                if (x < a) a = x
                if (x > b) b = x
            }
        }
        if (b < a) 0 until en else a..b
    }

    /**
     * Koyu mürekkebin yatay aralığı. Fotoğrafta harf aralığı eşiklenmiş (koyu) mürekkepten ölçüldüğü için
     * öğrenilmiş aralıklarla dizerken bu kullanılır; soluk kenar halesi aralığı şişirmesin.
     */
    val koyuAralik: IntRange by lazy {
        var enKoyu = 0
        for (v in alfa) enKoyu = max(enKoyu, v.toInt() and 255)
        val esik = max(21, enKoyu * 2 / 5)
        var a = en
        var b = -1
        for (y in 0 until boy) for (x in 0 until en) {
            if ((alfa[y * en + x].toInt() and 255) >= esik) {
                if (x < a) a = x
                if (x > b) b = x
            }
        }
        if (b < a) murekkepAraligi else a..b
    }
}

enum class OnayTuru { KENDI_YAZIM, IZINLI_BASKASI, ORNEK_YAZI_TIPI }

/** Profili oluşturan kişinin beyanı. Uygulama, onay alınmadan profil kaydetmez. */
data class Onay(val tur: OnayTuru, val kisi: String, val zaman: Long)

/** Bir kişinin el yazısı profili: her karakter için birkaç farklı yazılış. */
class HarfBankasi(val ad: String, val onay: Onay) {
    val glifler: MutableMap<Char, MutableList<Glif>> = sortedMapOf()
    var sayfaSayisi: Int = 0

    /** Yazma davranışı (V2). Eski (sürüm 1) profillerde yoktur; yazıcı o zaman varsayılanları kullanır. */
    var stil: Stil? = null

    private val stilOlcumleri = ArrayList<Stil.Olcum>()

    /** Bir sayfanın ayrıştırma sonucunu ekler: harfler ve yazma davranışı ölçümü. */
    fun ekle(sonuc: AyristirmaSonucu) {
        ekle(sonuc.glifler)
        if (sonuc.stilOlcumu.satirlar.isNotEmpty()) {
            stilOlcumleri.add(sonuc.stilOlcumu)
            stil = Stil.birlestir(stilOlcumleri)
        }
    }

    fun ekle(g: Glif) {
        glifler.getOrPut(g.karakter) { mutableListOf() }.add(g)
    }

    fun ekle(liste: List<Glif>) {
        val sayfa = sayfaSayisi
        for (g in liste) ekle(Glif(g.karakter, g.en, g.boy, g.alfa, g.tabanY, g.xYukseklik, sayfa))
        sayfaSayisi++
    }

    /**
     * Bir yazılışı profilden çıkarır (kullanıcı "bunu kötü yazmışım" dediğinde). [sira] 0'dan başlar.
     * Karakterin son yazılışı çıkarılamaz; o zaman false döner.
     */
    fun cikar(c: Char, sira: Int): Boolean {
        val l = glifler[c] ?: return false
        if (sira !in l.indices || l.size <= 1) return false
        l.removeAt(sira)
        return true
    }

    val karakterSayisi get() = glifler.size
    val glifSayisi get() = glifler.values.sumOf { it.size }

    fun eksikler(beklenen: String = OrnekMetin.TUM_KARAKTERLER): List<Char> =
        beklenen.filter { !it.isWhitespace() && it !in glifler }.toList().distinct()

    fun yaz(cikis: OutputStream) {
        val o = DataOutputStream(cikis)
        val st = stil
        o.writeInt(SIHIR)
        o.writeInt(if (st == null) 1 else SURUM)
        o.writeUTF(ad)
        o.writeUTF(onay.tur.name)
        o.writeUTF(onay.kisi)
        o.writeLong(onay.zaman)
        o.writeInt(sayfaSayisi)
        val hepsi = glifler.values.flatten()
        o.writeInt(hepsi.size)
        for (g in hepsi) {
            o.writeChar(g.karakter.code)
            o.writeShort(g.en)
            o.writeShort(g.boy)
            o.writeFloat(g.tabanY)
            o.writeFloat(g.xYukseklik)
            o.writeShort(g.sayfa)
            o.write(g.alfa)
        }
        if (st != null) st.yaz(o)
        o.flush()
    }

    companion object {
        private const val SIHIR = 0x4B4C4D31 // "KLM1"
        /** 1: yalnızca harfler. 2: harflerin ardından [Stil]. Stilsiz profil hâlâ sürüm 1 yazılır. */
        private const val SURUM = 2

        fun oku(giris: InputStream): HarfBankasi {
            val i = DataInputStream(giris)
            require(i.readInt() == SIHIR) { "Bu bir Kalem profil dosyası değil" }
            val surum = i.readInt()
            require(surum == 1 || surum == 2) { "Desteklenmeyen profil sürümü: $surum" }
            val ad = i.readUTF()
            val onay = Onay(OnayTuru.valueOf(i.readUTF()), i.readUTF(), i.readLong())
            val b = HarfBankasi(ad, onay)
            b.sayfaSayisi = i.readInt()
            val n = i.readInt()
            repeat(n) {
                val c = i.readChar()
                val en = i.readShort().toInt()
                val boy = i.readShort().toInt()
                val taban = i.readFloat()
                val xy = i.readFloat()
                val sayfa = i.readShort().toInt()
                val alfa = ByteArray(en * boy)
                i.readFully(alfa)
                b.ekle(Glif(c, en, boy, alfa, taban, xy, sayfa))
            }
            if (surum >= 2) b.stil = Stil.oku(i)
            return b
        }
    }
}
