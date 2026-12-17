"""Kötüye kullanıma karşı kurallar (Kotlin: Korumalar.kt, docs/ETIK.md).

- İmza üretilmez: "imza", "paraf" gibi sözcükler ve "Ad Soyad" biçimindeki kısa metinler reddedilir.
- Profil yalnızca kişinin kendi yazısından ya da açık izin vermiş birinin yazısından oluşturulur.
Kotlin sürümüyle birebir aynı davranır (Türkçe küçük harf, Java'nın boşluk ve harf tanımları).
"""
from __future__ import annotations

import re
import unicodedata

EN_UZUN_METIN = 3000

_YASAK_SOZCUKLER = ("imza", "paraf", "signature", "signed", "imzalı", "imzali")
# Java Regex "\\s": yalnızca ASCII boşlukları.
_JAVA_BOSLUK = re.compile(r"[ \t\n\x0b\f\r]+")


def _kt_bosluk_mu(c: str) -> bool:
    """Kotlin Char.isWhitespace (JVM): Character.isWhitespace || Character.isSpaceChar."""
    return c in "\t\n\x0b\x0c\r\x1c\x1d\x1e\x1f" or unicodedata.category(c) in ("Zs", "Zl", "Zp")


def _kt_trim(s: str, kosul=_kt_bosluk_mu) -> str:
    i, j = 0, len(s)
    while i < j and kosul(s[i]):
        i += 1
    while j > i and kosul(s[j - 1]):
        j -= 1
    return s[i:j]


def _utf16_uzunluk(s: str) -> int:
    return len(s.encode("utf-16-le")) // 2


def _tr_kucuk(s: str) -> str:
    """Java toLowerCase(Locale "tr"): I -> ı, İ -> i."""
    return s.replace("I\u0307", "i").replace("İ", "i").replace("I", "ı").lower()


def _harf_mi(c: str) -> bool:
    # Java Character.isLetter(char): BMP dışı karakterler vekil çift olduğundan harf sayılmaz.
    return ord(c) <= 0xFFFF and c.isalpha()


def metin_uygun_mu(metin: str) -> str | None:
    """Metin üretilebilirse None, üretilemezse Türkçe gerekçe döner."""
    t = _kt_trim(metin)
    if not t:
        return "Yazılacak metin boş."
    if _utf16_uzunluk(t) > EN_UZUN_METIN:
        return f"Metin çok uzun (en fazla {EN_UZUN_METIN} karakter)."
    # Türkçe küçültmede "I" → "ı" olur ("IMZA" → "ımza"); ı ile i aynı sayılır ki büyük yazılan yasak sözcük kaçmasın.
    kucuk = _tr_kucuk(t).replace("ı", "i")
    if any(s.replace("ı", "i") in kucuk for s in _YASAK_SOZCUKLER):
        return "Kalem imza ya da paraf üretmez."
    sozcukler = [s for s in _JAVA_BOSLUK.split(t) if s]
    # "Ad Soyad" biçimi: iki ya da üç sözcük, hepsi büyük harfle başlıyor, noktalama yok.
    def isim_parcasi(s: str) -> bool:
        harfler = s.strip(".,")
        return bool(harfler) and all(_harf_mi(c) for c in harfler) and harfler[0].isupper()

    if 2 <= len(sozcukler) <= 3 and all(isim_parcasi(s) for s in sozcukler):
        return "Yalnızca isimden oluşan kısa metinler üretilmez; imza ve isim taklidi Kalem'in kapsamı dışında."
    return None


def onay_gecerli_mi(onay) -> str | None:
    """Profil kaydı için onay geçerli mi?"""
    if onay.tur == "IZINLI_BASKASI" and not _kt_trim(onay.kisi):
        return "İzin veren kişinin adını yazmalısın."
    return None
