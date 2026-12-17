package kalem.cekirdek

/**
 * Kullanıcının kâğıda yazacağı örnek sayfa.
 *
 * Her satır kâğıtta da ayrı bir satır olmalı. Harfler birbirine değmeden, aralarında küçük
 * boşluk bırakılarak yazılır. Küçük harfler üç kez yazılır, böylece her harfin üç farklı
 * yazılışı olur; çıktıda aynı harf hep aynı görünmez.
 */
object OrnekMetin {
    const val KUCUK = "abcçdefgğhıijklmnoöprsştuüvyz"
    const val BUYUK = "ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZ"
    const val RAKAM = "0123456789"
    const val NOKTALAMA = ".,!?:;'-()"
    const val YABANCI = "qwxQWX"

    const val TUM_KARAKTERLER = KUCUK + BUYUK + RAKAM + NOKTALAMA + YABANCI

    val SATIRLAR: List<String> = listOf(
        "a b c ç d e f g ğ h ı i j k l m n o",
        "ö p r s ş t u ü v y z q w x",
        "A B C Ç D E F G Ğ H I İ J K L M N O",
        "Ö P R S Ş T U Ü V Y Z Q W X",
        "0 1 2 3 4 5 6 7 8 9",
        ". , ! ? : ; ' - ( )",
        "a b c ç d e f g ğ h ı i j k l m n o",
        "ö p r s ş t u ü v y z",
        "a b c ç d e f g ğ h ı i j k l m n o",
        "ö p r s ş t u ü v y z",
    )

    val METIN: String = SATIRLAR.joinToString("\n")

    /** Ölçümde kullanılan, örnek sayfada geçmeyen tümceler. */
    const val DENEME_METNI =
        "Güneşli bir sabah, kuşlar çiçeklerin üstünde uçuyordu.\n" +
            "Öğretmenimiz bize ağaçları ve ırmakları anlattı.\n" +
            "Yarın saat 9'da buluşup kütüphaneye gideceğiz!"
}
