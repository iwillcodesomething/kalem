"""Harf bankasıyla yeni metin yazar (Kotlin: Yazici.kt).

Doğallık için: her harfte rastgele bir yazılış seçilir (aynı harf art arda aynı yazılışla gelmez), küçük ölçek,
eğim ve taban kaymaları eklenir, satırlar hafifçe eğilir, mürekkep baskısı harften harfe değişir.

Rastgelelik Kotlin'in üreteciyle (KotlinRastgele) aynıdır: aynı tohum ve aynı profil, Android'deki ile aynı
yerleşimi verir. Yalnızca kâğıt gürültüsü (±2/255) numpy'den gelir; Kotlin'in bunun için tükettiği sayılar atlanır.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field

import numpy as np

from . import damga as dm
from .banka import Glif, HarfBankasi
from .damga import KotlinRastgele

F32 = np.float32

MAVI = 0xFF1F3A8A
SIYAH = 0xFF202124
KAGIT_RENGI = 0xFFF8F6F0
CIZGI_RENGI = 0xFFB9CBE6
KENAR_CIZGI_RENGI = 0xFFE9A3A3

YEDEK = {
    "ç": "c", "ğ": "g", "ö": "o", "ş": "s", "ü": "u", "ı": "i",
    "Ç": "C", "Ğ": "G", "Ö": "O", "Ş": "S", "Ü": "U", "İ": "I",
    "â": "a", "î": "i", "û": "u", "Â": "A", "Î": "İ", "Û": "U",
    '"': "'", "’": "'", "‘": "'", "“": "'", "”": "'", "–": "-", "—": "-",
}


@dataclass
class YaziAyari:
    sayfa_eni: int = 1600
    x_yukseklik: float = 30.0  # küçük harf yüksekliği, piksel
    murekkep: object = MAVI  # ARGB tamsayı ya da (r, g, b)
    kagit: str = "DUZ"  # "DUZ" ya da "CIZGILI"
    dogallik: float = 1.0  # 0 = makine gibi düzgün, 1 = doğal, 2 = dağınık
    harf_araligi: float = 0.16  # x yüksekliği cinsinden
    kelime_araligi: float = 0.8
    satir_araligi: float = 3.4
    tohum: int = 1
    damga: bool = True  # görünmez damga; varsayılan açık (docs/KARARLAR.md K-14)


@dataclass
class YaziSonucu:
    goruntu: object  # PIL RGB, kâğıt üstünde yazı
    murekkep_katmani: object  # PIL RGBA, aynı boyutta, yalnızca mürekkep (saydam zemin, görünmez desen yok)
    eksikler: list = field(default_factory=list)  # profilde hiç bulunmayan, boş bırakılan karakterler
    yedekler: list = field(default_factory=list)  # benzeriyle değiştirilen karakterler (ör. Ğ yerine G)
    satir_metinleri: list = field(default_factory=list)


def _rgb(renk) -> tuple[int, int, int]:
    if isinstance(renk, (tuple, list)):
        return int(renk[0]), int(renk[1]), int(renk[2])
    r = int(renk) & 0xFFFFFFFF
    return (r >> 16) & 255, (r >> 8) & 255, r & 255


def _kucuk_harf(c: str) -> str:
    """Java Character.toLowerCase (yerel ayarsız, tek karakter)."""
    if c == "İ":
        return "i"
    k = c.lower()
    return k if len(k) == 1 else c


def _buyuk_harf(c: str) -> str:
    k = c.upper()
    return k if len(k) == 1 else c


class _Yerlesim:
    __slots__ = ("glif", "c", "olcek", "aci", "dy", "baski", "ilerleme", "sol_bosluk")

    def __init__(self, glif, c, olcek, aci, dy, baski, ilerleme, sol_bosluk):
        self.glif, self.c, self.olcek, self.aci, self.dy = glif, c, olcek, aci, dy
        self.baski, self.ilerleme, self.sol_bosluk = baski, ilerleme, sol_bosluk


def yaz(banka: HarfBankasi, metin: str, ayar: YaziAyari | None = None) -> YaziSonucu:
    from PIL import Image

    ayar = ayar or YaziAyari()
    rnd = KotlinRastgele(int(ayar.tohum))
    d = min(2.0, max(0.0, float(ayar.dogallik)))
    xh = float(ayar.x_yukseklik)
    kenar = 2.6 * xh
    satir_yuk = ayar.satir_araligi * xh
    kullanilabilir = ayar.sayfa_eni - 2 * kenar
    eksik: list[str] = []
    yedek: list[str] = []
    son_secim: dict[str, int] = {}

    def gauss() -> float:
        # Box–Muller; uçları kırpılmış.
        u = rnd.next_double(1e-9, 1.0)
        v = rnd.next_double()
        return min(2.5, max(-2.5, math.sqrt(-2 * math.log(u)) * math.cos(2 * math.pi * v)))

    def ekle_tekil(liste, c):
        if c not in liste:
            liste.append(c)

    def glif_sec(c: str):
        liste = banka.glifler.get(c)
        ek_olcek = 1.0
        if not liste:
            y = YEDEK.get(c)
            kucuk, buyuk = _kucuk_harf(c), _buyuk_harf(c)
            if y is not None and banka.glifler.get(y):
                liste = banka.glifler[y]
                ekle_tekil(yedek, c)
            elif c.isalpha() and c.isupper() and banka.glifler.get(kucuk):
                liste = banka.glifler[kucuk]
                ek_olcek = 1.35
                ekle_tekil(yedek, c)
            elif c == "İ" and banka.glifler.get("i"):
                liste = banka.glifler["i"]
                ek_olcek = 1.35
                ekle_tekil(yedek, c)
            elif c.isalpha() and c.islower() and banka.glifler.get(buyuk):
                liste = banka.glifler[buyuk]
                ek_olcek = 0.75
                ekle_tekil(yedek, c)
            else:
                ekle_tekil(eksik, c)
                return None, 1.0
        k = rnd.next_int(len(liste))
        if len(liste) > 1 and son_secim.get(c) == k:
            k = (k + 1 + rnd.next_int(len(liste) - 1)) % len(liste)
        son_secim[c] = k
        return liste[k], ek_olcek

    def yerlestir(c: str) -> _Yerlesim:
        g, ek = glif_sec(c)
        if g is None:
            return _Yerlesim(None, c, 1.0, 0.0, 0.0, 1.0, 0.55 * xh, 0.0)
        olcek = xh / g.x_yukseklik * ek * (1 + 0.035 * d * gauss())
        aci = 1.3 * d * gauss()
        dy = 0.05 * d * xh * gauss()
        baski = min(1.0, max(0.75, 0.93 + 0.05 * d * gauss()))
        a, b = g.murekkep_araligi
        genislik = (b - a + 1) * olcek
        bosluk = (ayar.harf_araligi + 0.045 * d * gauss()) * xh
        return _Yerlesim(g, c, olcek, aci, dy, baski, genislik + bosluk, a * olcek)

    # --- Satırlara böl ---
    satirlar: list[list[list[_Yerlesim]]] = []
    for paragraf in metin.replace("\r", "").split("\n"):
        kelimeler = [k for k in paragraf.replace("\t", " ").split(" ") if k]
        satir: list[list[_Yerlesim]] = []
        gen = 0.0
        for k in kelimeler:
            y = [yerlestir(c) for c in k]
            kg = sum(x.ilerleme for x in y)
            ek = kg if not satir else kg + ayar.kelime_araligi * xh
            if satir and gen + ek > kullanilabilir:
                satirlar.append(satir)
                satir, gen = [y], kg
            else:
                satir.append(y)
                gen += ek
        satirlar.append(satir)

    boy = max(int(4 * xh), math.ceil(3.2 * xh + len(satirlar) * satir_yuk + 1.5 * xh))
    en = int(ayar.sayfa_eni)
    rgb = _kagit_ciz(en, boy, ayar, satir_yuk, 3.2 * xh + 0.9 * xh, kenar)
    rnd.atla(en * boy)  # Kotlin kâğıt gürültüsü için piksel başına bir sayı çeker
    alfa_toplam = np.zeros((boy, en), F32)

    mr, mg, mb = _rgb(ayar.murekkep)
    for si, satir in enumerate(satirlar):
        taban0 = 3.2 * xh + 0.9 * xh + si * satir_yuk
        egim = math.radians(0.5 * d * gauss())
        x = kenar + min(0.3, max(-0.3, 0.15 * d * gauss())) * xh
        for ki, kelime in enumerate(satir):
            if ki > 0:
                x += (ayar.kelime_araligi + 0.12 * d * gauss()) * xh
            kelime_dy = 0.04 * d * xh * gauss()
            for y in kelime:
                if y.glif is not None:
                    taban = taban0 + (x - kenar) * egim + kelime_dy + y.dy
                    _glif_ciz(rgb, alfa_toplam, y.glif, x - y.sol_bosluk, taban, y.olcek, y.aci, y.baski, (mr, mg, mb))
                x += y.ilerleme
    if ayar.damga:
        rgb = dm.ekle(rgb)
    katman = np.zeros((boy, en, 4), np.uint8)
    katman[..., 0], katman[..., 1], katman[..., 2] = mr, mg, mb
    katman[..., 3] = np.floor(alfa_toplam * F32(255) + F32(0.5)).astype(np.uint8)
    metinler = [" ".join("".join(x.c for x in k) for k in s) for s in satirlar]
    return YaziSonucu(Image.fromarray(rgb, "RGB"), Image.fromarray(katman, "RGBA"), eksik, yedek, metinler)


def _kagit_ciz(en, boy, ayar: YaziAyari, satir_yuk, ilk_taban, kenar) -> np.ndarray:
    kr, kg, kb = _rgb(KAGIT_RENGI)
    gurultu = np.random.default_rng(int(ayar.tohum) & 0xFFFFFFFFFFFFFFFF).integers(-2, 3, size=(boy, en))
    rgb = np.stack([np.clip(c + gurultu, 0, 255) for c in (kr, kg, kb)], axis=-1).astype(np.uint8)
    if ayar.kagit == "CIZGILI":
        a = F32(0.8)
        cizgi = np.array(_rgb(CIZGI_RENGI), F32)
        kenar_cizgi = np.array(_rgb(KENAR_CIZGI_RENGI), F32)

        def karistir(sec, renk):
            p = rgb[sec].astype(F32)
            rgb[sec] = np.clip(np.floor(p * (F32(1) - a) + renk * a + F32(0.5)), 0, 255).astype(np.uint8)

        y = ilk_taban
        while y < boy - 2:
            yy = int(math.floor(y + 0.5))
            if 0 <= yy < boy:
                karistir((yy, slice(None)), cizgi)
            y += satir_yuk
        kx = int(math.floor(kenar * 0.7 + 0.5))
        if 0 <= kx < en:
            karistir((slice(None), kx), kenar_cizgi)
    return rgb


def _alfa_ornekle(alfa: np.ndarray, x: np.ndarray, y: np.ndarray) -> np.ndarray:
    gboy, gen = alfa.shape
    a = alfa.astype(F32) / F32(255)
    p = np.pad(a, 2)
    xx = x - F32(0.5)
    yy = y - F32(0.5)
    x0 = np.floor(xx)
    y0 = np.floor(yy)
    fx = xx - x0
    fy = yy - y0
    xi = np.clip(x0, -2, gen).astype(np.int64) + 2
    yi = np.clip(y0, -2, gboy).astype(np.int64) + 2
    ust = p[yi, xi] * (1 - fx) + p[yi, xi + 1] * fx
    alt = p[yi + 1, xi] * (1 - fx) + p[yi + 1, xi + 1] * fx
    v = ust * (1 - fy) + alt * fy
    disari = (x < -1) | (y < -1) | (x > gen) | (y > gboy)
    return np.where(disari, F32(0), v).astype(F32)


def _glif_ciz(rgb, alfa_toplam, gl: Glif, sol_x, taban_y, olcek, aci_derece, baski, renk):
    """Glifi, sol kenarı [sol_x] ve taban çizgisi [taban_y] olacak biçimde ölçekleyip döndürerek çizer."""
    boy, en = rgb.shape[:2]
    rad = math.radians(aci_derece)
    c = F32(math.cos(rad))
    s = F32(math.sin(rad))
    olcek = F32(olcek)
    # Dönme merkezi: glifin taban çizgisi ortası.
    pxm = F32(gl.en / 2)
    pym = F32(gl.taban_y)
    hedef_mx = F32(sol_x) + pxm * olcek
    hedef_my = F32(taban_y)
    kose = []
    for gx in (0.0, float(gl.en)):
        for gy in (0.0, float(gl.boy)):
            u = (gx - pxm) * olcek
            v = (gy - pym) * olcek
            kose.append((c * u - s * v + hedef_mx, s * u + c * v + hedef_my))
    x0 = max(0, math.floor(min(k[0] for k in kose)) - 1)
    x1 = min(en - 1, math.ceil(max(k[0] for k in kose)) + 1)
    y0 = max(0, math.floor(min(k[1] for k in kose)) - 1)
    y1 = min(boy - 1, math.ceil(max(k[1] for k in kose)) + 1)
    if x1 < x0 or y1 < y0:
        return
    # Küçültmede kenar tırtığını önlemek için 2x2 alt örnekleme.
    alt = 2 if olcek < 0.8 else 1
    xs = np.arange(x0, x1 + 1, dtype=F32)[None, :]
    ys = np.arange(y0, y1 + 1, dtype=F32)[:, None]
    a = np.zeros((y1 - y0 + 1, x1 - x0 + 1), F32)
    for sy in range(alt):
        for sx in range(alt):
            dx = (xs + F32((sx + 0.5) / alt - 0.5)) - hedef_mx
            dy = (ys + F32((sy + 0.5) / alt - 0.5)) - hedef_my
            gx = (c * dx + s * dy) / olcek + pxm
            gy = (-s * dx + c * dy) / olcek + pym
            a += _alfa_ornekle(gl.alfa, gx, gy)
    a /= F32(alt * alt)
    ciz = a > F32(0.003)
    a = np.clip(a * F32(baski), 0, 1)
    a = np.where(ciz, a, F32(0))
    bolge = rgb[y0: y1 + 1, x0: x1 + 1].astype(F32)
    ink = np.array(renk, F32)
    yeni = np.floor(bolge * (F32(1) - a[..., None]) + ink * a[..., None] + F32(0.5))
    rgb[y0: y1 + 1, x0: x1 + 1] = np.where(ciz[..., None], np.clip(yeni, 0, 255), bolge).astype(np.uint8)
    t = alfa_toplam[y0: y1 + 1, x0: x1 + 1]
    t += a * (F32(1) - t)
