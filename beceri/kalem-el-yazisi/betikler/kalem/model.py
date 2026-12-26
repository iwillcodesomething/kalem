"""V4: yalnızca kişinin kendi harflerinden öğrenilen küçük yazılış modeli (Kotlin: YazilisModeli.kt, K-24).

Aynı harfin iki yazılışı 5×5 düğümlü esnek ızgarayla birbirine bükülerek hizalanır; her çiftin bükülmesi bir
vektördür, tüm vektörlerden ana bileşenler çıkarılır. Yazarken bir yazılış, bu bileşenlerden örneklenen bir
bükülmeyle değiştirilerek örnekte olmayan yeni bir yazılış üretilir. Hizalama tamsayı aritmetiğiyle yapılır;
Kotlin ile aynı model bit bit çıkar. Hazır model, başkasının yazısı ya da internet kullanılmaz.
"""
from __future__ import annotations

import math

import numpy as np

from .banka import BagNoktasi, Glif

F32 = np.float32

K = 40
XH = F32(14)
TABAN = F32(28)
G = 5
ARALIK = 10
PARAM = 2 * G * G
EN_AZ_CIFT = 8
HARF_BASINA_CIFT = 6
EN_COK_CIFT = 360
ESIK = 0.7
TON_ESLE = True  # K-38
KATLANMA_SINIRI = 0.3  # komşu düğümlerin kayma farkı en çok düğüm aralığının bu oranı (K-35, K-38)
EN_COK_BILESEN = 10
Q = 1600
LAMBDA = 1_000_000
ADIMLAR = (12, 8, 4, 2, 1)


class YazilisModeli:
    __slots__ = ("bilesenler", "varyanslar", "cift_sayisi")

    def __init__(self, bilesenler, varyanslar, cift_sayisi):
        self.bilesenler = bilesenler  # her biri PARAM uzunlukta float64 dizi (birim vektör)
        self.varyanslar = varyanslar  # float listesi, büyükten küçüğe
        self.cift_sayisi = cift_sayisi

    def bukulme(self, z, kat) -> np.ndarray:
        """Standart normal z'lerden düğüm kaymaları (kanonik piksel, float32)."""
        d = [0.0] * PARAM
        for k, e in enumerate(self.bilesenler):
            a = float(F32(z[k])) * math.sqrt(self.varyanslar[k] * float(F32(kat)))
            for i in range(PARAM):
                d[i] += a * float(e[i])
        en_cok = 0.0
        for j in range(G):
            for i in range(G):
                for k in range(2):
                    p = 2 * (j * G + i) + k
                    if i + 1 < G:
                        en_cok = max(en_cok, abs(d[p + 2] - d[p]))
                    if j + 1 < G:
                        en_cok = max(en_cok, abs(d[p + 2 * G] - d[p]))
        sinir = KATLANMA_SINIRI * ARALIK * 4
        oran = sinir / en_cok if en_cok > sinir else 1.0
        return np.array([d[i] * oran / 4.0 for i in range(PARAM)], F32)

    def uret(self, g: Glif, d) -> Glif:
        """Glifi verilen bükülmeyle yeni bir yazılışa çevirir (Kotlin Float hesabı)."""
        d = np.asarray(d, F32)
        s = XH / F32(g.x_yukseklik)
        a0, a1 = g.murekkep_araligi
        cx = F32(a0 + a1 + 1) / F32(2)
        taban = F32(g.taban_y)
        en_buyuk = F32(0)
        for v in d:
            en_buyuk = max(en_buyuk, abs(v))
        pay = math.ceil(float(en_buyuk / s)) + 1
        en, boy = g.en + 2 * pay, g.boy + 2 * pay

        def kayma(gx, gy):
            u = np.clip((gx - cx) * s + F32(K / 2), F32(0), F32(K))
            v = np.clip((gy - taban) * s + TABAN, F32(0), F32(K))
            fu = u / F32(ARALIK)
            fv = v / F32(ARALIK)
            cu = np.minimum(np.floor(fu).astype(np.int64), G - 2)
            cv = np.minimum(np.floor(fv).astype(np.int64), G - 2)
            tu = fu - cu.astype(F32)
            tv = fv - cv.astype(F32)
            n00 = cv * G + cu
            n01, n10 = n00 + 1, n00 + G
            n11 = n10 + 1
            w00 = (F32(1) - tu) * (F32(1) - tv)
            w01 = tu * (F32(1) - tv)
            w10 = (F32(1) - tu) * tv
            w11 = tu * tv
            dx = w00 * d[2 * n00] + w01 * d[2 * n01] + w10 * d[2 * n10] + w11 * d[2 * n11]
            dy = w00 * d[2 * n00 + 1] + w01 * d[2 * n01 + 1] + w10 * d[2 * n10 + 1] + w11 * d[2 * n11 + 1]
            return dx / s, dy / s

        yy, xx = np.mgrid[0:boy, 0:en]
        gx = (xx - pay).astype(F32) + F32(0.5)
        gy = (yy - pay).astype(F32) + F32(0.5)
        kx, ky = kayma(gx, gy)
        sx = gx + kx - F32(0.5)
        sy = gy + ky - F32(0.5)
        x0 = np.floor(sx).astype(np.int64)
        y0 = np.floor(sy).astype(np.int64)
        fx = sx - x0.astype(F32)
        fy = sy - y0.astype(F32)
        kaynak = np.zeros((g.boy + 2, g.en + 2), F32)
        kaynak[1:-1, 1:-1] = g.alfa.astype(F32)

        def p(x, y):
            ic = (x >= 0) & (x < g.en) & (y >= 0) & (y < g.boy)
            return np.where(ic, kaynak[np.clip(y, -1, g.boy) + 1, np.clip(x, -1, g.en) + 1], F32(0))

        t = (p(x0, y0) * (F32(1) - fx) * (F32(1) - fy) + p(x0 + 1, y0) * fx * (F32(1) - fy)
             + p(x0, y0 + 1) * (F32(1) - fx) * fy + p(x0 + 1, y0 + 1) * fx * fy)
        alfa = np.clip(np.floor(t + F32(0.5)).astype(np.int64), 0, 255).astype(np.uint8)
        if TON_ESLE:
            alfa = ton_esle(g.alfa, alfa)

        def tasi(b):
            if b is None:
                return None
            kx_, ky_ = kayma(np.array([b.x], F32), np.array([b.y], F32))
            return BagNoktasi(b.x - kx_[0] + F32(pay), b.y - ky_[0] + F32(pay), b.kalinlik, b.yon)

        return Glif(g.karakter, en, boy, alfa, taban + F32(pay), F32(g.x_yukseklik), g.sayfa, tasi(g.giris), tasi(g.cikis))


def ton_esle(kaynak: np.ndarray, hedef: np.ndarray) -> np.ndarray:
    """Bükülen harfin tonlarını kaynağın ton dağılımına sıra eşlemesiyle geri getirir (K-38; Kotlin ile aynı)."""
    ck = np.bincount(np.asarray(kaynak, np.uint8).reshape(-1), minlength=256)
    ch = np.bincount(np.asarray(hedef, np.uint8).reshape(-1), minlength=256)
    murekkep = int(ck.sum() - ck[0])
    harita = np.zeros(256, np.uint8)
    r = 0
    u, ustu = 255, 0
    for v in range(255, 0, -1):
        if ch[v] == 0:
            continue
        orta = r + int(ch[v]) // 2
        if orta >= murekkep:
            harita[v] = 0
        else:
            while ustu + int(ck[u]) <= orta:
                ustu += int(ck[u])
                u -= 1
            harita[v] = u
        r += int(ch[v])
    return harita[np.asarray(hedef, np.uint8)]


def kanonik(g: Glif) -> np.ndarray:
    """40×40 kanonik görüntü (tamsayı): x yüksekliği 14 piksel, taban 28. satırda, mürekkep ortası 20. sütunda."""
    s = XH / F32(g.x_yukseklik)
    a0, a1 = g.murekkep_araligi
    cx = F32(a0 + a1 + 1) / F32(2)
    alt = (np.arange(3, dtype=F32) + F32(0.5)) / F32(3)
    ix = np.arange(K, dtype=F32)
    u = ix[:, None] + alt[None, :]  # (K, 3)
    gxs = np.floor((u - F32(K / 2)) / s + cx).astype(np.int64)
    gys = np.floor((u - TABAN) / s + F32(g.taban_y)).astype(np.int64)
    alfa = np.zeros((g.boy + 2, g.en + 2), np.int64)
    alfa[1:-1, 1:-1] = g.alfa
    ham = np.zeros((K, K), np.int64)
    for b in range(3):
        y = gys[:, b]
        yic = (y >= 0) & (y < g.boy)
        yi = np.where(yic, y, -1) + 1
        for a in range(3):
            x = gxs[:, a]
            xic = (x >= 0) & (x < g.en)
            xi = np.where(xic, x, -1) + 1
            v = alfa[yi[:, None], xi[None, :]]
            ham += np.where(yic[:, None] & xic[None, :], v, 0)
    p = np.pad(ham, 1)
    c = np.zeros((K, K), np.int64)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            c += p[1 + dy: 1 + dy + K, 1 + dx: 1 + dx + K] * ((2 - abs(dx)) * (2 - abs(dy)))
    return c.reshape(-1)


# Bükme için piksel başına sabit ağırlıklar ve düğümler.
_i = np.arange(K)
_c = np.minimum(_i // ARALIK, G - 2)
_w1 = 2 * (_i - ARALIK * _c) + 1
_w0 = 20 - _w1
_J, _I = np.meshgrid(np.arange(K), np.arange(K), indexing="ij")
_WX0, _WX1 = _w0[_I], _w1[_I]
_WY0, _WY1 = _w0[_J], _w1[_J]
_N00 = (_c[_J] * G + _c[_I])
_N01, _N10 = _N00 + 1, _N00 + G
_N11 = _N10 + 1
_A00, _A01, _A10, _A11 = (_WX0 * _WY0).astype(np.int64), (_WX1 * _WY0).astype(np.int64), \
    (_WX0 * _WY1).astype(np.int64), (_WX1 * _WY1).astype(np.int64)


_A2 = None  # buk dizilerinin K×K biçimi; modül sonunda kurulur


def buk(s: np.ndarray, d: np.ndarray) -> np.ndarray:
    """W(u) = S(u + d(u)); d çeyrek piksel düğüm kaymaları, tamsayı aritmetik."""
    d = np.asarray(d, np.int64)
    dx = _A00 * d[2 * _N00] + _A01 * d[2 * _N01] + _A10 * d[2 * _N10] + _A11 * d[2 * _N11]
    dy = _A00 * d[2 * _N00 + 1] + _A01 * d[2 * _N01 + 1] + _A10 * d[2 * _N10 + 1] + _A11 * d[2 * _N11 + 1]
    tx = _I * Q + dx
    ty = _J * Q + dy
    x0, fx = tx // Q, tx % Q
    y0, fy = ty // Q, ty % Q
    sp = np.zeros((K + 2, K + 2), np.int64)
    sp[1:-1, 1:-1] = s.reshape(K, K)

    def p(x, y):
        ic = (x >= 0) & (x < K) & (y >= 0) & (y < K)
        return np.where(ic, sp[np.clip(y, -1, K) + 1, np.clip(x, -1, K) + 1], 0)

    t = (p(x0, y0) * (Q - fx) * (Q - fy) + p(x0 + 1, y0) * fx * (Q - fy)
         + p(x0, y0 + 1) * (Q - fx) * fy + p(x0 + 1, y0 + 1) * fx * fy)
    return ((t + Q * Q // 2) // (Q * Q)).reshape(-1)


def _enerji(w, t, d) -> int:
    f = (w - t).astype(np.int64)
    dd = np.asarray(d, np.int64)
    return int((f * f).sum()) + LAMBDA * int((dd * dd).sum())


def ncc(a, b) -> float:
    a = np.asarray(a, np.int64)
    b = np.asarray(b, np.int64)
    sa, sb = int(a.sum()), int(b.sum())
    sab, saa, sbb = int((a * b).sum()), int((a * a).sum()), int((b * b).sum())
    n = float(a.size)
    kov = float(sab) - float(sa) * float(sb) / n
    va = float(saa) - float(sa) * float(sa) / n
    vb = float(sbb) - float(sb) * float(sb) / n
    if va <= 0.0 or vb <= 0.0:
        return 0.0
    return kov / math.sqrt(va * vb)


def _buk_bolge(s2, d, j0, j1, i0, i1):
    """buk'un yalnızca [j0:j1, i0:i1] bölgesi (K×K dizilerle); tam bükmeyle aynı değerler."""
    a00, a01, a10, a11 = (a[j0:j1, i0:i1] for a in _A2)
    n00, n01, n10, n11 = (n[j0:j1, i0:i1] for n in _N2)
    dx = a00 * d[2 * n00] + a01 * d[2 * n01] + a10 * d[2 * n10] + a11 * d[2 * n11]
    dy = a00 * d[2 * n00 + 1] + a01 * d[2 * n01 + 1] + a10 * d[2 * n10 + 1] + a11 * d[2 * n11 + 1]
    tx = _I2[j0:j1, i0:i1] * Q + dx
    ty = _J2[j0:j1, i0:i1] * Q + dy
    x0, fx = tx // Q, tx % Q
    y0, fy = ty // Q, ty % Q

    def p(x, y):
        ic = (x >= 0) & (x < K) & (y >= 0) & (y < K)
        return np.where(ic, s2[np.clip(y, -1, K) + 1, np.clip(x, -1, K) + 1], 0)

    t = (p(x0, y0) * (Q - fx) * (Q - fy) + p(x0 + 1, y0) * fx * (Q - fy)
         + p(x0, y0 + 1) * (Q - fx) * fy + p(x0 + 1, y0 + 1) * fx * fy)
    return (t + Q * Q // 2) // (Q * Q)


def hizala(kaynak, hedef):
    """Kaynağı hedefe büken düğüm kaymaları; enerji farkı yalnızca oynayan düğümün bölgesinde hesaplanır
    (Kotlin ile aynı; tam bükme + tam enerjiyle bit bit aynı sonuç)."""
    d = np.zeros(PARAM, np.int64)
    w = buk(kaynak, d).reshape(K, K).astype(np.int64)
    h = np.asarray(hedef, np.int64).reshape(K, K)
    s2 = np.zeros((K + 2, K + 2), np.int64)
    s2[1:-1, 1:-1] = np.asarray(kaynak, np.int64).reshape(K, K)
    for adim in ADIMLAR:
        for _ in range(3):
            iyilesti = False
            for p in range(PARAM):
                n = p // 2
                nx, ny = n % G, n // G
                i0, i1 = max(nx - 1, 0) * ARALIK, min(nx, G - 2) * ARALIK + ARALIK
                j0, j1 = max(ny - 1, 0) * ARALIK, min(ny, G - 2) * ARALIK + ARALIK
                hb = h[j0:j1, i0:i1]
                eski_e = int(((w[j0:j1, i0:i1] - hb) ** 2).sum())
                for yon in (1, -1):
                    eski = int(d[p])
                    d[p] += yon * adim
                    yeni = _buk_bolge(s2, d, j0, j1, i0, i1)
                    yeni_e = int(((yeni - hb) ** 2).sum())
                    fark = LAMBDA * (int(d[p]) * int(d[p]) - eski * eski) + yeni_e - eski_e
                    if fark < 0:
                        w[j0:j1, i0:i1] = yeni
                        eski_e = yeni_e
                        iyilesti = True
                    else:
                        d[p] = eski
            if not iyilesti:
                break
    return d if ncc(w.reshape(-1), hedef) >= ESIK else None


def jacobi(m):
    """Simetrik matrisin özdeğerleri ve özvektörleri (sütunlar); Kotlin ile aynı sırada, aynı double hesap."""
    n = len(m)
    a = np.array(m, np.float64)
    v = np.eye(n)
    olcek = 0.0
    for i in range(n):
        for j in range(n):
            olcek += float(a[i, j]) * float(a[i, j])
    for _ in range(60):
        dis = 0.0
        for i in range(n):
            for j in range(i + 1, n):
                dis += float(a[i, j]) * float(a[i, j])
        if dis <= 1e-22 * olcek:
            break
        for p in range(n):
            for q in range(p + 1, n):
                apq = float(a[p, q])
                if apq == 0.0:
                    continue
                theta = (float(a[q, q]) - float(a[p, p])) / (2.0 * apq)
                t = (1.0 if theta >= 0.0 else -1.0) / (abs(theta) + math.sqrt(theta * theta + 1.0))
                c = 1.0 / math.sqrt(t * t + 1.0)
                s = t * c
                akp, akq = a[:, p].copy(), a[:, q].copy()
                a[:, p] = c * akp - s * akq
                a[:, q] = s * akp + c * akq
                apk, aqk = a[p, :].copy(), a[q, :].copy()
                a[p, :] = c * apk - s * aqk
                a[q, :] = s * apk + c * aqk
                vkp, vkq = v[:, p].copy(), v[:, q].copy()
                v[:, p] = c * vkp - s * vkq
                v[:, q] = s * vkp + c * vkq
    return [float(a[i, i]) for i in range(n)], v


def egit(glifler: dict) -> YazilisModeli | None:
    """Kişinin profilinden (kalite.kullanilacaklar çıktısı) modeli öğrenir; yeterli çift yoksa None."""
    vektorler = []
    for c in sorted(glifler):
        liste = glifler[c]
        if len(liste) < 2 or not c.isalnum():
            continue
        kan = [kanonik(g) for g in liste]
        n = 0
        dur = False
        for i in range(len(liste)):
            for j in range(i + 1, len(liste)):
                if n >= HARF_BASINA_CIFT or len(vektorler) >= EN_COK_CIFT:
                    dur = True
                    break
                d = hizala(kan[j], kan[i])
                if d is None:
                    continue
                vektorler.append(d)
                n += 1
            if dur:
                break
        if len(vektorler) >= EN_COK_CIFT:
            break
    if len(vektorler) < EN_AZ_CIFT:
        return None
    V = np.array(vektorler, np.int64)
    S = V.T @ V
    kov = S.astype(np.float64) / len(vektorler)
    deger, vektor = jacobi(kov)
    sira = sorted(range(PARAM), key=lambda k: (-deger[k], k))
    toplam = 0.0
    for x in deger:
        if x > 0:
            toplam += x
    bil, var_ = [], []
    birikim = 0.0
    for k in sira:
        if deger[k] <= 0.0 or len(bil) >= EN_COK_BILESEN or birikim >= 0.95 * toplam:
            break
        e = vektor[:, k].copy()
        m = 0
        for i in range(1, PARAM):
            if abs(e[i]) > abs(e[m]):
                m = i
        if e[m] < 0:
            e = -e
        bil.append(e)
        var_.append(deger[k])
        birikim += deger[k]
    return YazilisModeli(bil, var_, len(vektorler))


_A2 = tuple(np.asarray(a).reshape(K, K) for a in (_A00, _A01, _A10, _A11))
_N2 = tuple(np.asarray(n).reshape(K, K) for n in (_N00, _N01, _N10, _N11))
_I2 = np.asarray(_I).reshape(K, K)
_J2 = np.asarray(_J).reshape(K, K)
