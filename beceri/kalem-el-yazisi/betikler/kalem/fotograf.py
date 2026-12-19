"""Telefon fotoğrafını ayrıştırmadan önce hazırlar (Kotlin: Fotograf.kt).

1. Karanlık, boş ya da düz renk fotoğrafı reddeder (siyah görüntüyle devam edilmez).
2. Kâğıt arka plandan ayrışıyorsa dört köşesini bulur, perspektifi düzeltip yalnızca kâğıdı bırakır.
"""
from __future__ import annotations

import math

import numpy as np

from . import bilesen
from .goruntu import F32, GriGoruntu, kucult, kutu_bulanik, ornekle, yuvarla

OLCUM_UZUN_KENAR = 480


class FotografRaporu:
    def __init__(self, en, boy, parlaklik, karsitlik, kagit_kesildi, hata):
        self.en = en
        self.boy = boy
        self.parlaklik = parlaklik  # ortalama parlaklık, 0–255
        self.karsitlik = karsitlik  # en açık %2 ile en koyu %2 arasındaki fark, 0–255
        self.kagit_kesildi = kagit_kesildi
        self.hata = hata  # doluysa fotoğraf kullanılamaz; kullanıcıya gösterilecek açıklama

    @property
    def ozet(self) -> str:
        return (f"Fotoğraf {self.en}×{self.boy}, parlaklık {self.parlaklik}/255, karşıtlık {self.karsitlik}/255"
                + (", kâğıt bulundu ve düzeltildi." if self.kagit_kesildi else "."))


def _giris(img) -> GriGoruntu:
    if isinstance(img, GriGoruntu):
        return img
    from PIL import ImageOps

    # Telefon fotoğraflarında yön EXIF'te olabilir; Android tarafı da EXIF'e göre döndürür.
    img = ImageOps.exif_transpose(img)
    return GriGoruntu.pilden(img)


def hazirla(img, uzun_kenar: int = 2400) -> tuple[GriGoruntu, FotografRaporu]:
    """PIL görüntüsünü (ya da GriGoruntu'yu) hazırlar: (gri görüntü, rapor)."""
    giris = _giris(img)
    kucuk, olcek = kucult(giris, OLCUM_UZUN_KENAR)
    sirali = np.sort(kucuk.v.reshape(-1))
    ort = float(F32(kucuk.v.astype(np.float64).mean()))
    n = sirali.size
    acik = float(sirali[min(int(F32(n) * F32(0.98)), n - 1)])
    koyu = float(sirali[int(F32(n) * F32(0.02))])
    parlaklik = yuvarla(ort * 255)
    karsitlik = yuvarla(float(F32(acik - koyu) * F32(255)))
    hata = None
    if acik < 0.16:
        hata = (f"Fotoğraf neredeyse tamamen siyah geldi (parlaklık {parlaklik}/255). Kamera görüntüyü kaydetmemiş ya da "
                "ortam çok karanlık olabilir. Kâğıdı lamba altında yeniden çek ya da galeriden seç.")
    elif karsitlik < 20:
        hata = f"Fotoğrafta ayrıntı yok, tek renk görünüyor (karşıtlık {karsitlik}/255). Kâğıdı yakından ve net çek."
    if hata is not None:
        return giris, FotografRaporu(giris.en, giris.boy, parlaklik, karsitlik, False, hata)

    kose = kagit_koseleri(kucuk)
    if kose is not None:
        tam = [((x + 0.5) / olcek - 0.5, (y + 0.5) / olcek - 0.5) for x, y in kose]
        sonuc = duzelt(giris, tam, uzun_kenar)
    else:
        sonuc = kucult(giris, uzun_kenar)[0]
    return sonuc, FotografRaporu(giris.en, giris.boy, parlaklik, karsitlik, kose is not None, None)


def kagit_koseleri(g: GriGoruntu):
    """Arka plandan açık renkli, büyük ve dörtgene yakın bir bölge (kâğıt) arar.
    Sıra: sol üst, sağ üst, sağ alt, sol alt. Kâğıt bulunamazsa ya da zaten kareyi dolduruyorsa None."""
    en, boy = g.en, g.boy
    yumusak = kutu_bulanik(g, max(2, max(en, boy) // 120))
    esik = otsu(yumusak.v)
    acik = yumusak.v > F32(esik)
    harita = bilesen.bul(acik)
    if harita.alanlar.size == 0:
        return None
    i = int(np.argmax(harita.alanlar))
    etiket = i + 1
    alan = int(harita.alanlar[i])
    x0, y0, x1, y1 = (int(harita.x0s[i]), int(harita.y0s[i]), int(harita.x1s[i]), int(harita.y1s[i]))
    if alan / (en * boy) < 0.12:
        return None
    # Yalnızca kâğıdın dört köşesi de karede görünüyorsa perspektif düzeltilir. Kâğıt karenin bir kenarına
    # değiyorsa (kesik çekilmiş, üstünde kablo ya da el var, ekranı dolduruyor) köşeler güvenilmezdir.
    pay = max(2, max(en, boy) // 100)
    if x0 <= pay or y0 <= pay or x1 >= en - 1 - pay or y1 >= boy - 1 - pay:
        return None
    # Karşıtlık: kâğıt çevresinden belirgin açık değilse kesme.
    ic = harita.etiket == etiket
    dis_say = int((~ic).sum())
    if dis_say == 0:
        return None
    v = yumusak.v.astype(np.float64)
    if v[ic].mean() - v[~ic].mean() < 0.12:
        return None
    idx = np.flatnonzero(ic)
    xs = idx % en
    ys = idx // en
    t = xs + ys
    f = xs - ys
    secim = [int(np.argmin(t)), int(np.argmax(f)), int(np.argmax(t)), int(np.argmin(f))]
    k = [(float(xs[j]), float(ys[j])) for j in secim]
    dortgen = _alan(k)
    # Bölge dörtgene benzemiyorsa (ör. kâğıdın bir kısmı gölgede) kesme.
    if dortgen < alan * 0.9 or dortgen > alan * 1.15:
        return None
    ust, alt_ = _mesafe(k[0], k[1]), _mesafe(k[3], k[2])
    sol, sag = _mesafe(k[0], k[3]), _mesafe(k[1], k[2])
    if min(ust, alt_) < en * 0.2 or min(sol, sag) < boy * 0.2:
        return None
    return k


def duzelt(g: GriGoruntu, k, uzun_kenar: int) -> GriGoruntu:
    """Dörtgeni dikdörtgene açar. Kenarlardan %1.5 içeri girer, kâğıt kenarının gölgesi kalmasın."""
    genislik = (_mesafe(k[0], k[1]) + _mesafe(k[3], k[2])) / 2
    yukseklik = (_mesafe(k[0], k[3]) + _mesafe(k[1], k[2])) / 2
    o = min(1.0, uzun_kenar / max(genislik, yukseklik))
    yen = max(16, yuvarla(genislik * o))
    yboy = max(16, yuvarla(yukseklik * o))
    pay = 0.015
    h = homografi([(0, 0), (1, 0), (1, 1), (0, 1)], k)
    # Küçültürken örtüşme olmasın diye kaynak önce yaklaşık hedef çözünürlüğe indirilir.
    oran = min(1.0, max(yen, yboy) / max(genislik, yukseklik))
    if oran < 0.7:
        kaynak, ks = kucult(g, max(16, yuvarla(max(g.en, g.boy) * oran * 1.4)))
    else:
        kaynak, ks = g, 1.0
    h = h.astype(F32)
    v = (F32(pay) + F32(1 - 2 * pay) * (np.arange(yboy, dtype=F32) + F32(0.5)) / F32(yboy))[:, None]
    u = (F32(pay) + F32(1 - 2 * pay) * (np.arange(yen, dtype=F32) + F32(0.5)) / F32(yen))[None, :]
    w = h[6] * u + h[7] * v + F32(1)
    px = (h[0] * u + h[1] * v + h[2]) / w
    py = (h[3] * u + h[4] * v + h[5]) / w
    ks = F32(ks)
    return GriGoruntu(yen, yboy, ornekle(kaynak.v, (px + F32(0.5)) * ks - F32(0.5), (py + F32(0.5)) * ks - F32(0.5), 1.0))


def homografi(kaynak, hedef) -> np.ndarray:
    """Kaynak dörtgenden hedef dörtgene 3×3 dönüşüm (h8 = 1); 8 katsayı döner."""
    a = np.zeros((8, 9), np.float64)
    for i in range(4):
        x, y = float(kaynak[i][0]), float(kaynak[i][1])
        u, v = float(hedef[i][0]), float(hedef[i][1])
        a[2 * i] = [x, y, 1, 0, 0, 0, -u * x, -u * y, u]
        a[2 * i + 1] = [0, 0, 0, x, y, 1, -v * x, -v * y, v]
    for c in range(8):
        p = c + int(np.argmax(np.abs(a[c:, c])))
        a[[c, p]] = a[[p, c]]
        d = a[c, c]
        if abs(d) <= 1e-12:
            raise ValueError("Dörtgen bozuk")
        a[c, c:] /= d
        for r in range(8):
            if r != c and a[r, c] != 0:
                a[r, c:] -= a[r, c] * a[c, c:]
    return a[:, 8].copy()


def otsu(v: np.ndarray) -> float:
    hist = np.bincount(np.clip(np.floor(v.reshape(-1).astype(F32) * F32(255) + F32(0.5)), 0, 255).astype(np.int64),
                       minlength=256).astype(np.float64)
    n = float(v.size)
    toplam = float((np.arange(256) * hist).sum())
    arka = 0.0
    arka_toplam = 0.0
    en_iyi = 0.0
    esik = 128
    for i in range(256):
        arka += hist[i]
        if arka == 0:
            continue
        on = n - arka
        if on == 0:
            break
        arka_toplam += i * hist[i]
        m0 = arka_toplam / arka
        m1 = (toplam - arka_toplam) / on
        ara = arka * on * (m0 - m1) * (m0 - m1)
        if ara > en_iyi:
            en_iyi = ara
            esik = i
    return (esik + 0.5) / 255


def _mesafe(a, b) -> float:
    return math.hypot(a[0] - b[0], a[1] - b[1])


def _alan(k) -> float:
    s = 0.0
    for i in range(len(k)):
        x1, y1 = k[i]
        x2, y2 = k[(i + 1) % len(k)]
        s += x1 * y2 - x2 * y1
    return abs(s) / 2
