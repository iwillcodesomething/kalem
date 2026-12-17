"""Harf biçimlerinin benzerliği (Kotlin: Benzerlik.kt).

Her glif, en-boy oranı korunarak 32×32'lik kareye ortalanır, hafifçe bulanıklaştırılır ve normalleştirilmiş
çapraz ilinti (NCC) ile karşılaştırılır. 1 = aynı biçim, 0 = ilgisiz.

Kotlin'in Float (float32) hesapları burada da float32, Double birikimleri de float64 ve aynı sırayla yapılır;
sonuçlar Kotlin'inkiyle (neredeyse) bit bit aynıdır.
"""
from __future__ import annotations

import math

import numpy as np

from .banka import Glif

F32 = np.float32
BOYUT = 32


def vektor(g: Glif) -> np.ndarray:
    """Glifin 32×32 (düzleştirilmiş, 1024 öğe) float32 biçim vektörü."""
    a = g.alfa.astype(F32) / F32(255)  # Kotlin alfaAl: (alfa and 255) / 255f
    yy, xx = np.nonzero(a > F32(0.1))
    v = np.zeros((BOYUT, BOYUT), F32)
    if yy.size == 0:
        return v.reshape(-1)
    x0, x1, y0, y1 = int(xx.min()), int(xx.max()), int(yy.min()), int(yy.max())
    w = x1 - x0 + 1
    h = y1 - y0 + 1
    olcek = F32(BOYUT - 4) / F32(max(w, h))
    ox = (F32(BOYUT) - F32(w) * olcek) / F32(2)
    oy = (F32(BOYUT) - F32(h) * olcek) / F32(2)
    adim = max(1, int(F32(1) / olcek))
    X = np.arange(BOYUT, dtype=F32)[None, :]
    Y = np.arange(BOYUT, dtype=F32)[:, None]
    sx0 = F32(x0) + (X - ox) / olcek  # (1, BOYUT)
    sy0 = F32(y0) + (Y - oy) / olcek  # (BOYUT, 1)
    t = np.zeros((BOYUT, BOYUT), F32)
    for j in range(adim):
        for i in range(adim):
            # Kotlin: (sx0 + (i + 0.5f) / olcek / adim).toInt(); toInt sıfıra doğru keser.
            sx = np.trunc(sx0 + (F32(i) + F32(0.5)) / olcek / F32(adim)).astype(np.int64)
            sy = np.trunc(sy0 + (F32(j) + F32(0.5)) / olcek / F32(adim)).astype(np.int64)
            sx = np.broadcast_to(sx, (BOYUT, BOYUT))
            sy = np.broadcast_to(sy, (BOYUT, BOYUT))
            ic = (sx >= x0) & (sx <= x1) & (sy >= y0) & (sy <= y1)
            deger = a[np.clip(sy, 0, g.boy - 1), np.clip(sx, 0, g.en - 1)]
            t = np.where(ic, t + deger, t).astype(F32)
    v = t / F32(adim * adim)
    return _bulaniklastir(v).reshape(-1)


def _bulaniklastir(v: np.ndarray) -> np.ndarray:
    """3×3 ortalama, merkez ağırlığı 2; toplama sırası Kotlin'deki gibi (dy, dx = -1..1)."""
    p = np.pad(v, 1)
    gecerli = np.pad(np.ones_like(v, dtype=bool), 1)
    t = np.zeros_like(v, F32)
    n = np.zeros(v.shape, np.int64)
    for dy in range(3):
        for dx in range(3):
            a = 2 if (dy == 1 and dx == 1) else 1
            g = gecerli[dy: dy + BOYUT, dx: dx + BOYUT]
            t = np.where(g, t + p[dy: dy + BOYUT, dx: dx + BOYUT] * F32(a), t).astype(F32)
            n = n + np.where(g, a, 0)
    return (t / n.astype(F32)).astype(F32)


def _sirali_toplam(x: np.ndarray) -> float:
    """Kotlin'deki for döngüsü gibi baştan sona sırayla toplar (numpy sum ikili toplar)."""
    return float(np.cumsum(x, dtype=np.float64)[-1]) if x.size else 0.0


def ncc(a: np.ndarray, b: np.ndarray) -> float:
    """Normalleştirilmiş çapraz ilinti; birikim float64, sonuç float32'ye yuvarlanır (Kotlin: Float)."""
    a64 = np.asarray(a, F32).astype(np.float64)
    b64 = np.asarray(b, F32).astype(np.float64)
    ma = _sirali_toplam(a64) / a64.size
    mb = _sirali_toplam(b64) / b64.size
    da = a64 - ma
    db = b64 - mb
    ab = _sirali_toplam(da * db)
    aa = _sirali_toplam(da * da)
    bb = _sirali_toplam(db * db)
    if aa <= 1e-9 or bb <= 1e-9:
        return 0.0
    return float(F32(ab / math.sqrt(aa * bb)))
