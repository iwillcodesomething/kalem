package kalem.cekirdek

/**
 * Kötüye kullanıma karşı kurallar (docs/ETIK.md).
 *
 * - İmza üretilmez: "imza", "paraf" gibi sözcükler ve "Ad Soyad" biçimindeki kısa metinler reddedilir.
 * - Profil yalnızca kişinin kendi yazısından ya da açık izin vermiş birinin yazısından oluşturulur.
 * - Çıktılarda varsayılan olarak görünmez damga ve PNG içinde "yapay üretim" kaydı vardır (Damga, PngMetin); kullanıcı kapatabilir (K-14).
 */
object Korumalar {
    const val EN_UZUN_METIN = 3000

    private val YASAK_SOZCUKLER = listOf("imza", "paraf", "signature", "signed", "imzalı", "imzali")

    /** Metin üretilebilirse null, üretilemezse Türkçe gerekçe döner. */
    fun metinUygunMu(metin: String): String? {
        val t = metin.trim()
        if (t.isEmpty()) return "Yazılacak metin boş."
        if (t.length > EN_UZUN_METIN) return "Metin çok uzun (en fazla $EN_UZUN_METIN karakter)."
        // Türkçe küçültmede "I" → "ı" olur ("IMZA" → "ımza"); ı ile i aynı sayılır ki büyük yazılan yasak sözcük kaçmasın.
        val kucuk = t.lowercase(java.util.Locale.forLanguageTag("tr")).replace('ı', 'i')
        if (YASAK_SOZCUKLER.any { kucuk.contains(it.replace('ı', 'i')) }) {
            return "Kalem imza ya da paraf üretmez."
        }
        val sozcukler = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
        // "Ad Soyad" biçimi: iki ya da üç sözcük, hepsi büyük harfle başlıyor, noktalama yok.
        val isimGibi = sozcukler.size in 2..3 &&
            sozcukler.all { s ->
                val harfler = s.trim('.', ',')
                harfler.isNotEmpty() && harfler.all { it.isLetter() } && harfler.first().isUpperCase()
            }
        if (isimGibi) {
            return "Yalnızca isimden oluşan kısa metinler üretilmez; imza ve isim taklidi Kalem'in kapsamı dışında."
        }
        return null
    }

    /** Profil kaydı için onay geçerli mi? */
    fun onayGecerliMi(onay: Onay): String? = when (onay.tur) {
        OnayTuru.KENDI_YAZIM -> null
        OnayTuru.ORNEK_YAZI_TIPI -> null
        OnayTuru.IZINLI_BASKASI ->
            if (onay.kisi.isBlank()) "İzin veren kişinin adını yazmalısın." else null
    }
}
