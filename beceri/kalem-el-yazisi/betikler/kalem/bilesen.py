"""Birbirine değen mürekkep piksellerinden oluşan parçalar, 8 komşuluk (Kotlin: Bilesen.kt).

Etiketleme koşu (run) tabanlıdır: her satırın mürekkep koşuları bulunur, alt satırdaki değen koşular
birleştirilir. Etiketler Kotlin'deki gibi bileşenin tarama sırasındaki ilk pikseline göre 1'den başlar.
"""
from __future__ import annotations

import numpy as np

from .goruntu import kosular


class Bilesen:
    __slots__ = ("etiket", "x0", "y0", "x1", "y1", "alan")

    def __init__(self, etiket: int, x0: int, y0: int, x1: int, y1: int, alan: int):
        self.etiket = etiket
        self.x0 = x0
        self.y0 = y0
        self.x1 = x1
        self.y1 = y1
        self.alan = alan

    @property
    def en(self) -> int:
        return self.x1 - self.x0 + 1

    @property
    def boy(self) -> int:
        return self.y1 - self.y0 + 1

    @property
    def mx(self) -> float:
        return (self.x0 + self.x1) / 2

    @property
    def my(self) -> float:
        return (self.y0 + self.y1) / 2

    def __repr__(self):
        return f"Bilesen({self.etiket}: {self.x0}-{self.x1},{self.y0}-{self.y1} a={self.alan})"


class EtiketHaritasi:
    """etiket: (boy, en) int32, 0 = boş. Bileşen sınırları ayrıca dizi olarak da tutulur (x0s, ..., alanlar)."""

    def __init__(self, en, boy, etiket, x0s, y0s, x1s, y1s, alanlar):
        self.en = en
        self.boy = boy
        self.etiket = etiket
        self.x0s, self.y0s, self.x1s, self.y1s, self.alanlar = x0s, y0s, x1s, y1s, alanlar
        self._bilesenler = None

    @property
    def bilesenler(self) -> list[Bilesen]:
        if self._bilesenler is None:
            self._bilesenler = [
                Bilesen(i + 1, int(a), int(b), int(c), int(d), int(e))
                for i, (a, b, c, d, e) in enumerate(zip(self.x0s, self.y0s, self.x1s, self.y1s, self.alanlar))
            ]
        return self._bilesenler


def _birlestir(n: int, a: np.ndarray, b: np.ndarray) -> np.ndarray:
    """Kenar listesiyle bağlı bileşenler: her düğümün kökü (bileşenin en küçük indisi)."""
    L = np.arange(n)
    if a.size == 0:
        return L
    while True:
        la = L[a]
        lb = L[b]
        fark = la != lb
        if not fark.any():
            return L
        la, lb = la[fark], lb[fark]
        mn = np.minimum(la, lb)
        np.minimum.at(L, la, mn)
        np.minimum.at(L, lb, mn)
        while True:
            L2 = L[L]
            if np.array_equal(L2, L):
                break
            L = L2


def bul(m: np.ndarray) -> EtiketHaritasi:
    m = np.asarray(m, bool)
    boy, en = m.shape
    ys, xs, xe = kosular(m)
    n = ys.size
    etiket = np.zeros((boy, en), np.int32)
    if n == 0:
        bos = np.zeros(0, np.int64)
        return EtiketHaritasi(en, boy, etiket, bos, bos, bos, bos, bos)
    # Alt satırdaki değen koşular (8 komşuluk: [s-1, e] aralığı).
    big = en + 2
    ks = ys.astype(np.int64) * big + xs
    ke = ys.astype(np.int64) * big + xe
    alt = (ys.astype(np.int64) + 1) * big
    lo = np.searchsorted(ke, alt + xs, "left")
    hi = np.searchsorted(ks, alt + xe, "right")
    say = np.maximum(hi - lo, 0)
    toplam = int(say.sum())
    if toplam:
        a = np.repeat(np.arange(n), say)
        ofs = np.arange(toplam) - np.repeat(np.cumsum(say) - say, say)
        b = np.repeat(lo, say) + ofs
    else:
        a = b = np.zeros(0, np.int64)
    kok = _birlestir(n, a, b)
    kokler = np.unique(kok)
    lab = np.searchsorted(kokler, kok)  # 0 tabanlı, tarama sırasında
    k = kokler.size
    uz = xe - xs
    alanlar = np.bincount(lab, weights=uz, minlength=k).astype(np.int64)
    sira = np.argsort(lab, kind="stable")
    bas = np.searchsorted(lab[sira], np.arange(k))
    x0s = np.minimum.reduceat(xs[sira], bas).astype(np.int64)
    x1s = np.maximum.reduceat(xe[sira] - 1, bas).astype(np.int64)
    y0s = np.minimum.reduceat(ys[sira], bas).astype(np.int64)
    y1s = np.maximum.reduceat(ys[sira], bas).astype(np.int64)
    idx = np.flatnonzero(m)
    etiket.reshape(-1)[idx] = np.repeat(lab + 1, uz).astype(np.int32)
    return EtiketHaritasi(en, boy, etiket, x0s, y0s, x1s, y1s, alanlar)


class BirlesimBul:
    """Basit birleşim-bulma (union-find); kök her zaman küçük indis."""

    def __init__(self, n: int):
        self.ata = list(range(n))

    def bul(self, a: int) -> int:
        ata = self.ata
        x = a
        while ata[x] != x:
            ata[x] = ata[ata[x]]
            x = ata[x]
        return x

    def birlestir(self, a: int, b: int):
        ra, rb = self.bul(a), self.bul(b)
        if ra != rb:
            self.ata[max(ra, rb)] = min(ra, rb)
