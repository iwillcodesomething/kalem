"""V5: harf görüntüsünden vuruşlar ve çizim sırası (Kotlin: Vurus.kt, docs/KARARLAR.md K-25).

Mürekkep tek piksellik iskelete inceltilir, iskelet uç ve kavşaklardan kenarlara bölünür; her kenar harfin okulda
öğretilen yazılış şablonundaki en yakın vuruşa atanır ve o vuruşun yönünde dizilir. Şablonu olmayan işaretlerde
soldan sağa, yukarıdan aşağı, en az dönüşle ilerleyen bir kural kullanılır. Kalınlık uzaklık dönüşümünden.
"""
from __future__ import annotations

import math

import numpy as np

from .banka import Glif

F32 = np.float32


class VurusNoktasi:
    __slots__ = ("x", "y", "kalinlik")

    def __init__(self, x, y, kalinlik):
        self.x = F32(x)
        self.y = F32(y)
        self.kalinlik = F32(kalinlik)


class Vurus:
    __slots__ = ("noktalar", "koyuluk")

    def __init__(self, noktalar, koyuluk=1.0):
        self.noktalar = list(noktalar)
        self.koyuluk = F32(koyuluk)


_KASE = "1,0.8 0.6,1 0.15,0.85 0,0.5 0.15,0.1 0.6,0 1,0.25"
_O_BUYUK = "0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.5,0 0.85,0.25 1,0.8 0.85,1.35 0.6,1.6"
_KUCUK_NOKTALAR = "0.3,1.35 0.3,1.4 | 0.7,1.35 0.7,1.4"
_BUYUK_NOKTALAR = "0.3,1.95 0.3,2 | 0.7,1.95 0.7,2"
_CENGEL = "0.5,-0.05 0.5,-0.3"
SABLONLAR = {
    "a": f"{_KASE} | 1,1 1,0",
    "b": "0,1.6 0,0 | 0,0.6 0.4,1 0.85,0.9 1,0.5 0.85,0.1 0.4,0 0,0.3",
    "c": "1,0.85 0.6,1 0.15,0.85 0,0.5 0.15,0.12 0.6,0 1,0.15",
    "ç": f"1,0.85 0.6,1 0.15,0.85 0,0.5 0.15,0.12 0.6,0 1,0.15 | {_CENGEL}",
    "d": f"{_KASE} | 1,1.6 1,0",
    "e": "0,0.5 1,0.55 0.85,0.9 0.5,1 0.15,0.85 0,0.5 0.15,0.1 0.55,0 0.95,0.15",
    "f": "0.9,1.5 0.6,1.6 0.35,1.45 0.3,1 0.3,0 | 0,1 0.8,1",
    "g": f"{_KASE} | 1,1 1,-0.4 0.8,-0.6 0.3,-0.65 0.05,-0.45",
    "ğ": f"{_KASE} | 1,1 1,-0.4 0.8,-0.6 0.3,-0.65 0.05,-0.45 | 0.25,1.45 0.5,1.25 0.75,1.45",
    "h": "0,1.6 0,0 | 0,0.6 0.3,0.95 0.7,1 0.95,0.8 1,0.5 1,0",
    "ı": "0.5,1 0.5,0",
    "i": "0.5,1 0.5,0 | 0.5,1.4 0.5,1.45",
    "j": "0.7,1 0.7,-0.4 0.5,-0.6 0.1,-0.55 | 0.7,1.4 0.7,1.45",
    "k": "0,1.6 0,0 | 0.9,1 0.05,0.45 1,0",
    "l": "0.5,1.6 0.5,0",
    "m": "0,1 0,0 | 0,0.6 0.15,0.95 0.35,1 0.5,0.8 0.5,0 | 0.5,0.8 0.65,1 0.85,0.95 1,0.6 1,0",
    "n": "0,1 0,0 | 0,0.6 0.25,0.95 0.6,1 0.9,0.85 1,0.5 1,0",
    "o": "0.6,1 0.15,0.85 0,0.5 0.15,0.12 0.5,0 0.85,0.12 1,0.5 0.85,0.88 0.6,1",
    "ö": f"0.6,1 0.15,0.85 0,0.5 0.15,0.12 0.5,0 0.85,0.12 1,0.5 0.85,0.88 0.6,1 | {_KUCUK_NOKTALAR}",
    "p": "0,1 0,-0.6 | 0,0.7 0.4,1 0.85,0.9 1,0.5 0.85,0.1 0.4,0 0,0.25",
    "q": f"{_KASE} | 1,1 1,-0.6",
    "r": "0,1 0,0 | 0,0.6 0.3,0.95 0.65,1 1,0.85",
    "s": "0.95,0.85 0.6,1 0.15,0.9 0.05,0.7 0.3,0.55 0.75,0.45 0.95,0.25 0.85,0.05 0.4,0 0,0.15",
    "ş": f"0.95,0.85 0.6,1 0.15,0.9 0.05,0.7 0.3,0.55 0.75,0.45 0.95,0.25 0.85,0.05 0.4,0 0,0.15 | {_CENGEL}",
    "t": "0.4,1.45 0.4,0.15 0.55,0 0.9,0.05 | 0,1 0.9,1",
    "u": "0,1 0,0.35 0.15,0.05 0.45,0 0.8,0.15 1,0.5 | 1,1 1,0",
    "ü": f"0,1 0,0.35 0.15,0.05 0.45,0 0.8,0.15 1,0.5 | 1,1 1,0 | {_KUCUK_NOKTALAR}",
    "v": "0,1 0.5,0 1,1",
    "w": "0,1 0.25,0 0.5,0.8 0.75,0 1,1",
    "x": "0,1 1,0 | 1,1 0,0",
    "y": "0,1 0.5,0 | 1,1 0.5,0 0.2,-0.6",
    "z": "0,1 1,1 0,0 1,0",
    "A": "0,0 0.5,1.6 1,0 | 0.2,0.6 0.8,0.6",
    "B": "0,1.6 0,0 | 0,1.6 0.6,1.6 0.9,1.4 0.85,0.95 0.5,0.85 0.95,0.65 1,0.25 0.7,0 0,0",
    "C": "1,1.4 0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.6,0 1,0.2",
    "Ç": f"1,1.4 0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.6,0 1,0.2 | {_CENGEL}",
    "D": "0,1.6 0,0 | 0,1.6 0.5,1.6 0.9,1.3 1,0.8 0.9,0.3 0.5,0 0,0",
    "E": "0,1.6 0,0 | 0,1.6 1,1.6 | 0,0.8 0.8,0.8 | 0,0 1,0",
    "F": "0,1.6 0,0 | 0,1.6 1,1.6 | 0,0.8 0.8,0.8",
    "G": "1,1.4 0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.6,0 1,0.25 1,0.7 0.6,0.7",
    "Ğ": "1,1.4 0.6,1.6 0.15,1.35 0,0.8 0.15,0.25 0.6,0 1,0.25 1,0.7 0.6,0.7 | 0.3,2 0.5,1.85 0.7,2",
    "H": "0,1.6 0,0 | 1,1.6 1,0 | 0,0.8 1,0.8",
    "I": "0.5,1.6 0.5,0",
    "İ": "0.5,1.6 0.5,0 | 0.5,1.95 0.5,2",
    "J": "0.8,1.6 0.8,0.3 0.6,0 0.2,0.05 0,0.3",
    "K": "0,1.6 0,0 | 1,1.6 0.05,0.7 1,0",
    "L": "0,1.6 0,0 1,0",
    "M": "0,1.6 0,0 | 0,1.6 0.5,0.6 1,1.6 1,0",
    "N": "0,1.6 0,0 | 0,1.6 1,0 1,1.6",
    "O": _O_BUYUK,
    "Ö": f"{_O_BUYUK} | {_BUYUK_NOKTALAR}",
    "P": "0,1.6 0,0 | 0,1.6 0.6,1.6 0.95,1.4 0.95,0.95 0.6,0.75 0,0.75",
    "Q": f"{_O_BUYUK} | 0.6,0.3 1,-0.1",
    "R": "0,1.6 0,0 | 0,1.6 0.6,1.6 0.95,1.4 0.95,0.95 0.6,0.75 0.1,0.75 1,0",
    "S": "0.95,1.4 0.6,1.6 0.15,1.45 0.05,1.1 0.3,0.9 0.75,0.75 0.95,0.4 0.85,0.1 0.4,0 0,0.2",
    "Ş": f"0.95,1.4 0.6,1.6 0.15,1.45 0.05,1.1 0.3,0.9 0.75,0.75 0.95,0.4 0.85,0.1 0.4,0 0,0.2 | {_CENGEL}",
    "T": "0,1.6 1,1.6 | 0.5,1.6 0.5,0",
    "U": "0,1.6 0,0.4 0.2,0.05 0.5,0 0.8,0.05 1,0.4 1,1.6",
    "Ü": f"0,1.6 0,0.4 0.2,0.05 0.5,0 0.8,0.05 1,0.4 1,1.6 | {_BUYUK_NOKTALAR}",
    "V": "0,1.6 0.5,0 1,1.6",
    "W": "0,1.6 0.25,0 0.5,1.1 0.75,0 1,1.6",
    "X": "0,1.6 1,0 | 1,1.6 0,0",
    "Y": "0,1.6 0.5,0.8 | 1,1.6 0.5,0.8 0.5,0",
    "Z": "0,1.6 1,1.6 0,0 1,0",
    "0": _O_BUYUK,
    "1": "0.1,1.2 0.6,1.6 0.6,0",
    "2": "0.05,1.25 0.3,1.55 0.7,1.6 0.95,1.35 0.9,1 0,0 1,0",
    "3": "0.05,1.45 0.4,1.6 0.85,1.5 0.9,1.1 0.5,0.85 0.95,0.6 0.95,0.2 0.55,0 0,0.15",
    "4": "0.6,1.6 0,0.5 1,0.5 | 0.8,1.1 0.8,0",
    "5": "0.15,1.6 0.1,0.95 0.55,1 0.9,0.75 0.95,0.3 0.6,0 0.05,0.1 | 0.15,1.6 0.95,1.6",
    "6": "0.85,1.55 0.45,1.6 0.1,1.2 0,0.6 0.15,0.1 0.5,0 0.9,0.2 0.95,0.6 0.6,0.85 0.2,0.7 0.02,0.5",
    "7": "0,1.6 1,1.6 0.35,0",
    "8": "0.9,1.4 0.5,1.6 0.1,1.4 0.15,1 0.5,0.85 0.9,0.6 0.95,0.2 0.5,0 0.05,0.2 0.1,0.6 0.5,0.85 0.85,1.05 0.9,1.4",
    "9": "0.95,1.3 0.6,1.6 0.1,1.45 0,1.15 0.25,0.85 0.7,0.9 0.95,1.2 | 0.95,1.6 0.95,0",
}


def sablon(c: str):
    s = SABLONLAR.get(c)
    if s is None:
        return None
    return [[[float(a) for a in p.split(",")] for p in v.strip().split(" ") if p.strip()] for v in s.split("|")]


def _uz(dx: float, dy: float) -> float:
    return math.sqrt(dx * dx + dy * dy)


# --- İskelet ---

def maske(g: Glif) -> np.ndarray:
    a = g.alfa.reshape(-1).astype(np.int64)
    en_koyu = int(a.max()) if a.size else 0
    esik = max(40, en_koyu * 2 // 5)
    return a >= esik


def uzaklik(m: np.ndarray, en: int, boy: int) -> list:
    buyuk = 1 << 20
    d = [buyuk if v else 0 for v in m.tolist()]

    def al(x, y):
        if x < 0 or y < 0 or x >= en or y >= boy:
            return 0
        return d[y * en + x]

    for y in range(boy):
        for x in range(en):
            i = y * en + x
            if d[i] == 0:
                continue
            d[i] = min(d[i], al(x - 1, y) + 3, al(x, y - 1) + 3, min(al(x - 1, y - 1) + 4, al(x + 1, y - 1) + 4))
    for y in range(boy - 1, -1, -1):
        for x in range(en - 1, -1, -1):
            i = y * en + x
            if d[i] == 0:
                continue
            d[i] = min(d[i], al(x + 1, y) + 3, al(x, y + 1) + 3, min(al(x + 1, y + 1) + 4, al(x - 1, y + 1) + 4))
    return d


def incelt(m: np.ndarray, en: int, boy: int) -> np.ndarray:
    """Zhang–Suen inceltmesi (Kotlin ile aynı: her alt adımda önce silinecekler toplanır, sonra silinir)."""
    s = m.reshape(boy, en).copy()
    degisti = True
    while degisti:
        degisti = False
        for adim in (0, 1):
            p = np.pad(s, 1)
            n = [p[0:-2, 1:-1], p[0:-2, 2:], p[1:-1, 2:], p[2:, 2:], p[2:, 1:-1], p[2:, 0:-2], p[1:-1, 0:-2], p[0:-2, 0:-2]]
            b = sum(x.astype(np.int64) for x in n)
            a = sum(((~n[k]) & n[(k + 1) % 8]).astype(np.int64) for k in range(8))
            kosul = s & (b >= 2) & (b <= 6) & (a == 1)
            if adim == 0:
                kosul &= ~(n[0] & n[2] & n[4]) & ~(n[2] & n[4] & n[6])
            else:
                kosul &= ~(n[0] & n[2] & n[6]) & ~(n[0] & n[4] & n[6])
            if kosul.any():
                degisti = True
                s[kosul] = False
    return s.reshape(-1)


_YAN = ((0, -1), (1, 0), (0, 1), (-1, 0))
_KOSEGEN = ((1, -1), (1, 1), (-1, 1), (-1, -1))


def _komsular(s, en, boy, i):
    x, y = i % en, i // en

    def p(xx, yy):
        return 0 <= xx < en and 0 <= yy < boy and s[yy * en + xx]

    l = [(y + dy) * en + x + dx for dx, dy in _YAN if p(x + dx, y + dy)]
    l += [(y + dy) * en + x + dx for dx, dy in _KOSEGEN if p(x + dx, y + dy) and not p(x + dx, y) and not p(x, y + dy)]
    return l


class Kenar:
    __slots__ = ("pikseller", "dongu")

    def __init__(self, pikseller, dongu):
        self.pikseller = pikseller
        self.dongu = dongu


def kenarlar(s, en, boy):
    n = en * boy
    iskelet = [i for i in range(n) if s[i]]
    derece = {i: len(_komsular(s, en, boy, i)) for i in iskelet}

    def dugum(i):
        return s[i] and derece[i] != 2

    ziyaret = set()
    ciftler = set()
    sonuc = []
    for i in iskelet:
        if not dugum(i):
            continue
        kn = _komsular(s, en, boy, i)
        if not kn:
            sonuc.append(Kenar([i], False))
            continue
        for b in kn:
            if dugum(b):
                a = min(i, b) * n + max(i, b)
                if derece[i] >= 3 and derece[b] >= 3:
                    continue
                if a in ciftler:
                    continue
                ciftler.add(a)
                sonuc.append(Kenar([i, b], False))
                continue
            if b in ziyaret:
                continue
            yol = [i, b]
            onceki, su = i, b
            while not dugum(su):
                ziyaret.add(su)
                sonraki = next((k for k in _komsular(s, en, boy, su) if k != onceki and (k not in ziyaret or dugum(k))), None)
                if sonraki is None:
                    break
                yol.append(sonraki)
                onceki, su = su, sonraki
            sonuc.append(Kenar(yol, yol[0] == yol[-1]))
    for i in iskelet:
        if i in ziyaret or dugum(i):
            continue
        yol = [i]
        ziyaret.add(i)
        onceki, su = -1, i
        while True:
            sonraki = next((k for k in _komsular(s, en, boy, su) if k != onceki and k not in ziyaret), None)
            if sonraki is None:
                break
            ziyaret.add(sonraki)
            yol.append(sonraki)
            onceki, su = su, sonraki
        sonuc.append(Kenar(yol, True))
    return sonuc


def _buda_gerekirse(s, en, boy, d) -> bool:
    derece = {i: len(_komsular(s, en, boy, i)) for i in range(en * boy) if s[i]}
    sildi = False
    for k in kenarlar(s, en, boy):
        p = k.pikseller
        if len(p) < 2 or k.dongu:
            continue
        a, b = p[0], p[-1]
        if derece[a] == 1 and derece[b] >= 3:
            uc = a
        elif derece[b] == 1 and derece[a] >= 3:
            uc = b
        else:
            continue
        kavsak = b if uc == a else a
        sinir = max(3.0, 1.5 * d[kavsak] / 3.0)
        if len(p) - 1 < sinir:
            for i in p:
                if i != kavsak:
                    s[i] = False
            sildi = True
    return sildi


# --- Sıra ---

def cikar(g: Glif) -> list:
    """Harfin vuruşları, çizim sırasıyla."""
    en, boy = g.en, g.boy
    m = maske(g)
    d = uzaklik(m, en, boy)
    s = incelt(m, en, boy).tolist()
    for _ in range(2):
        if not _buda_gerekirse(s, en, boy, d):
            break
    kl = kenarlar(s, en, boy)
    if not kl:
        return []
    sab = sablon(g.karakter)
    sirali = _sablonla(g, kl, sab) if sab is not None else _kuralla(kl, en)
    vuruslar = []
    for yol in sirali:
        son = vuruslar[-1] if vuruslar else None
        if son is not None and _bitisik(son[-1], yol[0], en, d):
            son.extend(yol[1 if son[-1] == yol[0] else 0:])
        else:
            vuruslar.append(list(yol))
    ham = _fazlalari_at([_uzat(_yumusat(v, en, d), m, en, boy) for v in vuruslar])
    return _ayarla(ham, g, m)


def _uzat(v: Vurus, m, en, boy) -> Vurus:
    n = v.noktalar
    if len(n) < 2:
        return v

    def ic(x, y):
        xi = int(math.floor(float(x + F32(0.5))))
        yi = int(math.floor(float(y + F32(0.5))))
        return 0 <= xi < en and 0 <= yi < boy and bool(m[yi * en + xi])

    def uc(son, ic2):
        dx = son.x - ic2.x
        dy = son.y - ic2.y
        l = F32(math.sqrt(float(dx * dx + dy * dy)))
        if l < F32(0.5):
            return None
        ux, uy = dx / l, dy / l
        t = F32(0)
        while t < F32(3) * son.kalinlik + F32(2) and ic(son.x + ux * (t + F32(0.5)), son.y + uy * (t + F32(0.5))):
            t += F32(0.5)
        uzama = t - son.kalinlik / F32(2)
        return None if uzama <= F32(0.5) else VurusNoktasi(son.x + ux * uzama, son.y + uy * uzama, son.kalinlik)

    k = min(4, len(n) - 1)
    bas = uc(n[0], n[k])
    son = uc(n[-1], n[len(n) - 1 - k])
    l = ([bas] if bas is not None else []) + list(n) + ([son] if son is not None else [])
    return Vurus(l, v.koyuluk)


def _ayarla(v: list, g: Glif, m) -> list:
    if not v:
        return v
    a = g.alfa.reshape(-1).astype(np.int64)
    toplam = int(a.sum()) / 255.0
    degerler = np.sort(a[np.asarray(m)])
    koyu = F32(1) if degerler.size == 0 else F32(min(1.0, max(0.2, float(F32(int(degerler[(degerler.size * 9) // 10])) / F32(255)))))

    def ciz(delta):
        return [Vurus([VurusNoktasi(p.x, p.y, max(F32(0.8), p.kalinlik + F32(delta))) for p in vr.noktalar], koyu) for vr in v]

    from . import vektor

    def murekkep(delta):
        r = vektor.rasterle(ciz(delta), g.en, g.boy)
        return int(np.floor(r * F32(1024) + F32(0.5)).astype(np.int64).sum()) / 1024.0

    lo, hi = F32(-1.5), F32(4)
    if murekkep(lo) >= toplam:
        return ciz(lo)
    if murekkep(hi) <= toplam:
        return ciz(hi)
    for _ in range(12):
        o = (lo + hi) / F32(2)
        if murekkep(o) < toplam:
            lo = o
        else:
            hi = o
    return ciz((lo + hi) / F32(2))


def _bitisik(a, b, en, d) -> bool:
    dx = a % en - b % en
    dy = a // en - b // en
    sinir = max(2.0, 0.6 * max(d[a], d[b]) / 3.0)
    return _uz(float(dx), float(dy)) <= sinir


def _parca_uzakligi(px, py, a, b):
    vx = b[0] - a[0]
    vy = b[1] - a[1]
    l2 = vx * vx + vy * vy
    t = 0.0 if l2 <= 0.0 else min(1.0, max(0.0, ((px - a[0]) * vx + (py - a[1]) * vy) / l2))
    return _uz(px - (a[0] + t * vx), py - (a[1] + t * vy))


def _fazlalari_at(v: list) -> list:
    kalan = list(v)
    i = 0
    while i < len(kalan):
        a = kalan[i]
        ws = sorted(p.kalinlik for p in a.noktalar)
        w = ws[len(ws) // 2]
        if len(kalan) > 1 and len(a.noktalar) <= F32(4) * w + F32(4):
            ortulen = 0
            for p in a.noktalar:
                ortuldu = False
                for j, b in enumerate(kalan):
                    if j == i:
                        continue
                    for q in b.noktalar:
                        if _uz(float(p.x - q.x), float(p.y - q.y)) <= 0.6 * float(q.kalinlik) + 1.0:
                            ortuldu = True
                            break
                    if ortuldu:
                        break
                if ortuldu:
                    ortulen += 1
            if ortulen >= 0.9 * len(a.noktalar):
                del kalan[i]
                continue
        i += 1
    return kalan


def _yumusat(yol, en, d) -> Vurus:
    n = len(yol)
    x = [float(i % en) for i in yol]
    y = [float(i // en) for i in yol]
    w = [kalinlik(d[i]) for i in yol]

    def ort(a, i):
        if i == 0 or i == n - 1:
            return a[i]
        r = min(1, min(i, n - 1 - i))
        t = 0.0
        for k in range(i - r, i + r + 1):
            t += a[k]
        return t / (2 * r + 1)

    return Vurus([VurusNoktasi(ort(x, i), ort(y, i), ort(w, i)) for i in range(n)])


def kalinlik(d3: int) -> float:
    return max(1.0, 2.0 * d3 / 3.0 - 1.0)


def _sablonla(g: Glif, kl, sab):
    en = g.en
    a0, a1 = g.murekkep_araligi
    x0 = float(a0)
    gen = float(max(1, a1 - a0))
    xh = float(g.x_yukseklik)
    taban = float(g.taban_y)

    def yerlestir(e):
        a, b = 1.7976931348623157e308, -1.7976931348623157e308
        for v in sab:
            for q in v:
                xx = q[0] * gen + e * q[1] * xh
                a = min(a, xx)
                b = max(b, xx)
        o = gen / (b - a) if b - a > 1e-9 else 1.0
        return [[[x0 + (p[0] * gen + e * p[1] * xh - a) * o, taban - p[1] * xh] for p in v] for v in sab]

    def maliyet(vs):
        t = 0.0
        for k in kl:
            for j, i in enumerate(k.pikseller):
                if j % 2 == 1:
                    continue
                px, py = float(i % en), float(i // en)
                en_iyi = 1.7976931348623157e308
                for v in vs:
                    if len(v) == 1:
                        en_iyi = min(en_iyi, _uz(px - v[0][0], py - v[0][1]))
                        continue
                    for q in range(1, len(v)):
                        en_iyi = min(en_iyi, _parca_uzakligi(px, py, v[q - 1], v[q]))
                t += en_iyi
        return t

    vuruslar = yerlestir(0.0)
    en_iyi_m = maliyet(vuruslar)
    for k in range(1, 9):
        for isaret in (1, -1):
            aday = yerlestir(isaret * 0.05 * k)
            mm = maliyet(aday)
            if mm < en_iyi_m:
                en_iyi_m, vuruslar = mm, aday
    boylar = []
    for v in vuruslar:
        t = 0.0
        for k in range(1, len(v)):
            t += _uz(v[k][0] - v[k - 1][0], v[k][1] - v[k - 1][1])
        boylar.append(t)

    def izdus(vi, px, py):
        p = vuruslar[vi]
        if len(p) == 1 or boylar[vi] <= 0.0:
            return _uz(px - p[0][0], py - p[0][1]), 0.0
        en_iyi, yer, gecen = 1.7976931348623157e308, 0.0, 0.0
        for k in range(1, len(p)):
            ax, ay = p[k - 1]
            bx, by = p[k]
            vx, vy = bx - ax, by - ay
            l2 = vx * vx + vy * vy
            t = 0.0 if l2 <= 0.0 else min(1.0, max(0.0, ((px - ax) * vx + (py - ay) * vy) / l2))
            dd = _uz(px - (ax + t * vx), py - (ay + t * vy))
            l = math.sqrt(l2)
            if dd < en_iyi:
                en_iyi = dd
                yer = (gecen + t * l) / boylar[vi]
            gecen += l
        return en_iyi, yer

    sv = len(vuruslar)
    liste = []
    for k in kl:
        p = list(k.pikseller)

        def etiketle(q):
            iz = [[c for vi in range(sv) for c in izdus(vi, float(q[i] % en), float(q[i] // en))] for i in range(len(q))]
            et = []
            for i in range(len(q)):
                en_iyi, en_iyi_t = 0, 1.7976931348623157e308
                for vi in range(sv):
                    t = 0.0
                    for j in range(max(0, i - 3), min(len(q) - 1, i + 3) + 1):
                        t += iz[j][2 * vi]
                    if t < en_iyi_t:
                        en_iyi_t, en_iyi = t, vi
                et.append(en_iyi)
            return et, iz

        if k.dongu and len(p) > 3 and p[0] != p[-1]:
            et, iz = etiketle(p)
            bas = 0
            for i in range(len(p)):
                if et[i] < et[bas] or (et[i] == et[bas] and iz[i][2 * et[i] + 1] < iz[bas][2 * et[bas] + 1]):
                    bas = i
            p = p[bas:] + p[:bas]
        et, iz = etiketle(p)
        parcalar = []
        b = 0
        for i in range(1, len(p) + 1):
            if i == len(p) or et[i] != et[b]:
                parcalar.append([b, i - 1, et[b]])
                b = i
        kisa = 4
        degisti = True
        while degisti and len(parcalar) > 1:
            degisti = False
            for j in range(len(parcalar)):
                r = parcalar[j]
                if r[1] - r[0] + 1 >= kisa:
                    continue
                if j == 0:
                    komsu = 1
                elif j == len(parcalar) - 1:
                    komsu = j - 1
                elif parcalar[j - 1][1] - parcalar[j - 1][0] >= parcalar[j + 1][1] - parcalar[j + 1][0]:
                    komsu = j - 1
                else:
                    komsu = j + 1
                kr = parcalar[komsu]
                parcalar[komsu] = [min(kr[0], r[0]), max(kr[1], r[1]), kr[2]]
                del parcalar[j]
                degisti = True
                break
            j = 1
            while j < len(parcalar):
                if parcalar[j][2] == parcalar[j - 1][2]:
                    parcalar[j - 1] = [parcalar[j - 1][0], parcalar[j][1], parcalar[j][2]]
                    del parcalar[j]
                else:
                    j += 1
        for r in parcalar:
            vi = r[2]
            a0_, a1_ = max(0, r[0] - 1), r[1]
            yol = p[a0_: a1_ + 1]
            yy = [iz[i][2 * vi + 1] for i in range(a0_, a1_ + 1)]
            if len(yol) >= 2:
                u = max(1, len(yol) // 3)
                if sum(yy[:u]) / u > sum(yy[-u:]) / u:
                    yol = yol[::-1]
                    yy = yy[::-1]
            liste.append((vi, yy[0], yol))
    liste.sort(key=lambda e: (e[0], e[1]))  # kararlı, Kotlin sortWith gibi
    return [e[2] for e in liste]


def _kuralla(kl, en):
    kullanildi = [False] * len(kl)
    sonuc = []

    def x(i):
        return float(i % en)

    def y(i):
        return float(i // en)

    def puan(i):
        return y(i) + 0.5 * x(i)

    def yon(yol, sondan):
        k = min(len(yol) - 1, 4)
        if sondan:
            return math.atan2(y(yol[-1]) - y(yol[len(yol) - 1 - k]), x(yol[-1]) - x(yol[len(yol) - 1 - k]))
        return math.atan2(y(yol[k]) - y(yol[0]), x(yol[k]) - x(yol[0]))

    while True:
        sec_k, sec_ters, sec_p = -1, False, 1.7976931348623157e308
        for k, e in enumerate(kl):
            if kullanildi[k]:
                continue
            p = e.pikseller
            min_x = min(x(i) for i in p)
            for ters in (False, True):
                bas = p[-1] if ters else p[0]
                v = min_x * 4 + puan(bas)
                if v < sec_p:
                    sec_p, sec_k, sec_ters = v, k, ters
        if sec_k < 0:
            break
        yol = list(reversed(kl[sec_k].pikseller)) if sec_ters else list(kl[sec_k].pikseller)
        kullanildi[sec_k] = True
        vurus = list(yol)
        while True:
            uc = vurus[-1]
            gelen = yon(vurus, True)
            en_iyi, en_iyi_ters, en_iyi_aci = -1, False, 1.7976931348623157e308
            for k, e in enumerate(kl):
                if kullanildi[k]:
                    continue
                p = e.pikseller
                for ters in (False, True):
                    bas = p[-1] if ters else p[0]
                    if abs(x(bas) - x(uc)) > 1.5 or abs(y(bas) - y(uc)) > 1.5:
                        continue
                    q = list(reversed(p)) if ters else list(p)
                    if len(q) < 2:
                        continue
                    fark = abs(yon(q, False) - gelen)
                    if fark > math.pi:
                        fark = 2 * math.pi - fark
                    if fark < en_iyi_aci:
                        en_iyi_aci, en_iyi, en_iyi_ters = fark, k, ters
            if en_iyi < 0 or en_iyi_aci > math.radians(100.0):
                break
            kullanildi[en_iyi] = True
            yol = list(reversed(kl[en_iyi].pikseller)) if en_iyi_ters else list(kl[en_iyi].pikseller)
            vurus.extend(yol[1:])
        sonuc.append(vurus)
    return sonuc
