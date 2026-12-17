"""Kullanıcının kâğıda yazacağı örnek sayfa (Kotlin: OrnekMetin.kt).

Her satır kâğıtta da ayrı bir satır olmalı. Harfler birbirine değmeden, aralarında küçük boşluk
bırakılarak yazılır. Küçük harfler üç kez yazılır; böylece her harfin üç farklı yazılışı olur.
"""

KUCUK = "abcçdefgğhıijklmnoöprsştuüvyz"
BUYUK = "ABCÇDEFGĞHIİJKLMNOÖPRSŞTUÜVYZ"
RAKAM = "0123456789"
NOKTALAMA = ".,!?:;'-()"
YABANCI = "qwxQWX"

TUM_KARAKTERLER = KUCUK + BUYUK + RAKAM + NOKTALAMA + YABANCI

SATIRLAR = [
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
]

METIN = "\n".join(SATIRLAR)

# İkinci (isteğe bağlı) sayfa: doğal yazı. Kelimeler her zamanki gibi yazılır; harfler yalnızca birbirine
# değmez. Bu sayfadan kişinin kelime içi harf aralığı, harfe özgü boşlukları ve kelime aralığı öğrenilir (V2).
DOGAL_SATIRLAR = [
    "Bugün hava çok güzeldi, parkta yürüdük.",
    "Akşam kitabımı okuyup erkenden yattım.",
    "Yarın sabah işe gitmeden markete uğrarım.",
    "Pazar günü ailemle kahvaltı yapacağız.",
    "Öğle arası bir fincan çay içip dinlendim.",
    "Haftaya ödevlerimi bitirip size yazarım.",
]

DOGAL = "\n".join(DOGAL_SATIRLAR)

# Ölçümde kullanılan, örnek sayfada geçmeyen tümceler.
DENEME_METNI = (
    "Güneşli bir sabah, kuşlar çiçeklerin üstünde uçuyordu.\n"
    "Öğretmenimiz bize ağaçları ve ırmakları anlattı.\n"
    "Yarın saat 9'da buluşup kütüphaneye gideceğiz!"
)
