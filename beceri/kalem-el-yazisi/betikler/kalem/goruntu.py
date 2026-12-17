"""Gri görüntü ve temel görüntü işlemleri (Kotlin: Goruntu.kt, GriGoruntu + Islem).

Değerler 0 (siyah) ile 1 (beyaz) arasında, float32. Dizi biçimi (boy, en): v[y, x].
Algoritmalar ve sabitler Kotlin sürümüyle aynıdır; döngüler numpy ile vektörleştirilmiştir.
"""
from __future__ import annotations

import math

import numpy as np

F32 = np.float32


class GriGoruntu:
    def __init__(self, en: int, boy: int, v: np.ndarray | None = None):
        if en <= 0 or boy <= 0:
            raise ValueError("Geçersiz görüntü boyutu")
        if v is None:
            v = np.zeros((boy, en), F32)
        v = np.asarray(v, F32).reshape(boy, en)
        self.en = int(en)
        self.boy = int(boy)
        self.v = v

    def kopya(self) -> "GriGoruntu":
        return GriGoruntu(self.en, self.boy, self.v.copy())

    def ornekle(self, x, y, dolgu: float):
        """Sınır dışını [dolgu] sayan çift doğrusal örnekleme (sayı ya da dizi alır)."""
        return ornekle(self.v, x, y, dolgu)

    @staticmethod
    def argbden(en: int, boy: int, piksel) -> "GriGoruntu":
        """ARGB tamsayı dizisinden (Android Bitmap.getPixels düzeni)."""
        p = np.asarray(piksel, np.int64).reshape(boy, en)
        r = ((p >> 16) & 255).astype(F32)
        g = ((p >> 8) & 255).astype(F32)
        b = (p & 255).astype(F32)
        return GriGoruntu(en, boy, (F32(0.299) * r + F32(0.587) * g + F32(0.114) * b) / F32(255))

    @staticmethod
    def rgbden(rgb: np.ndarray) -> "GriGoruntu":
        """(boy, en, 3) uint8 RGB dizisinden."""
        a = np.asarray(rgb)
        r = a[..., 0].astype(F32)
        g = a[..., 1].astype(F32)
        b = a[..., 2].astype(F32)
        return GriGoruntu(a.shape[1], a.shape[0], (F32(0.299) * r + F32(0.587) * g + F32(0.114) * b) / F32(255))

    @staticmethod
    def pilden(img) -> "GriGoruntu":
        return GriGoruntu.rgbden(np.asarray(img.convert("RGB")))

    def pil(self):
        from PIL import Image

        return Image.fromarray(np.clip(self.v * 255, 0, 255).astype(np.uint8), "L")


def ornekle(v: np.ndarray, x, y, dolgu: float):
    """Kotlin GriGoruntu.ornekle'nin dizi hâli: dışarıdaki pikseller [dolgu]."""
    boy, en = v.shape
    x = np.asarray(x, F32)
    y = np.asarray(y, F32)
    p = np.pad(v, 2, constant_values=F32(dolgu))
    x0 = np.floor(x)
    y0 = np.floor(y)
    fx = x - x0
    fy = y - y0
    xi = np.clip(x0, -2, en).astype(np.int64) + 2
    yi = np.clip(y0, -2, boy).astype(np.int64) + 2
    a = p[yi, xi] * (1 - fx) + p[yi, xi + 1] * fx
    b = p[yi + 1, xi] * (1 - fx) + p[yi + 1, xi + 1] * fx
    return (a * (1 - fy) + b * fy).astype(F32)


def _ayrik_ornekle(v: np.ndarray, xs: np.ndarray, ys: np.ndarray, dolgu: float) -> np.ndarray:
    """Izgara koordinatlarında (xs sütunlar, ys satırlar) çift doğrusal örnekleme; ornekle ile aynı sonuç."""
    boy, en = v.shape
    p = np.pad(v, 2, constant_values=F32(dolgu))
    xs = np.asarray(xs, F32)
    ys = np.asarray(ys, F32)
    x0 = np.floor(xs)
    y0 = np.floor(ys)
    fx = (xs - x0)[None, :]
    fy = (ys - y0)[:, None]
    xi = np.clip(x0, -2, en).astype(np.int64) + 2
    yi = np.clip(y0, -2, boy).astype(np.int64) + 2
    a = p[yi][:, xi] * (1 - fx) + p[yi][:, xi + 1] * fx
    b = p[yi + 1][:, xi] * (1 - fx) + p[yi + 1][:, xi + 1] * fx
    return (a * (1 - fy) + b * fy).astype(F32)


def yuvarla(x):
    """Kotlin roundToInt: yarımı yukarı yuvarlar (floor(x + 0.5))."""
    if isinstance(x, np.ndarray):
        return np.floor(x + 0.5).astype(np.int64)
    return int(math.floor(x + 0.5))


# --- Küçültme ---------------------------------------------------------------

def kucult(g: GriGoruntu, en_uzun: int) -> tuple[GriGoruntu, float]:
    """Alan ortalamasıyla küçültme. Uzun kenar [en_uzun]'u aşmıyorsa kopya döner. Ölçek de döner."""
    uzun = max(g.en, g.boy)
    if uzun <= en_uzun:
        return g.kopya(), 1.0
    olcek = F32(en_uzun) / F32(uzun)
    yen = max(1, yuvarla(float(F32(g.en) * olcek)))
    yboy = max(1, yuvarla(float(F32(g.boy) * olcek)))
    return yeniden_ornekle(g, yen, yboy), float(olcek)


def _alan_ortalama(a: np.ndarray, n_cikis: int, s: float, eksen: int) -> np.ndarray:
    """Bir eksen boyunca alan ortalaması: parça parça sabit işlevin integrali."""
    a = np.moveaxis(a.astype(np.float64), eksen, 0)
    n = a.shape[0]
    p = np.concatenate([np.zeros((1,) + a.shape[1:]), np.cumsum(a, axis=0)], axis=0)
    ad = np.concatenate([a, np.zeros((1,) + a.shape[1:])], axis=0)
    k = np.arange(n_cikis, dtype=np.float64)
    ta = np.minimum(np.asarray(k * s, F32).astype(np.float64), n)
    tb = np.minimum(np.asarray((k + 1) * s, F32).astype(np.float64), n)

    def F(t):
        f = np.floor(t).astype(np.int64)
        kesir = (t - f).reshape((-1,) + (1,) * (a.ndim - 1))
        return p[f] + kesir * ad[f]

    w = (tb - ta).reshape((-1,) + (1,) * (a.ndim - 1))
    with np.errstate(invalid="ignore", divide="ignore"):
        c = np.where(w > 0, (F(tb) - F(ta)) / np.where(w > 0, w, 1), 1.0)
    return np.moveaxis(c, 0, eksen)


def yeniden_ornekle(g: GriGoruntu, yen: int, yboy: int) -> GriGoruntu:
    """Alan ortalamalı yeniden örnekleme (küçültmede bulanıklık yerine doğru ortalama verir)."""
    sx = F32(g.en) / F32(yen)
    sy = F32(g.boy) / F32(yboy)
    if sx <= 1 and sy <= 1:
        xs = (np.arange(yen, dtype=F32) + F32(0.5)) * sx - F32(0.5)
        ys = (np.arange(yboy, dtype=F32) + F32(0.5)) * sy - F32(0.5)
        return GriGoruntu(yen, yboy, _ayrik_ornekle(g.v, xs, ys, 1.0))
    c = _alan_ortalama(g.v, yen, float(sx), 1)
    c = _alan_ortalama(c, yboy, float(sy), 0)
    return GriGoruntu(yen, yboy, c.astype(F32))


# --- Toplam tablosu ve kutu işlemleri --------------------------------------

def toplam_tablosu(v: np.ndarray, kare: bool = False) -> np.ndarray:
    """Toplam tablosu (integral image): boyutu (boy+1, en+1), float64."""
    d = v.astype(np.float64)
    if kare:
        d = d * d
    t = np.zeros((d.shape[0] + 1, d.shape[1] + 1), np.float64)
    t[1:, 1:] = d.cumsum(0).cumsum(1)
    return t


def _pencereler(n: int, r: int):
    i = np.arange(n)
    return np.maximum(0, i - r), np.minimum(n - 1, i + r)


def _kutu_toplamlari(t: np.ndarray, boy: int, en: int, r: int):
    """Her piksel için kenarda kırpılmış (2r+1)² kutusunun toplamı ve piksel sayısı."""
    y0, y1 = _pencereler(boy, r)
    x0, x1 = _pencereler(en, r)
    s = t[y1 + 1][:, x1 + 1] - t[y0][:, x1 + 1] - t[y1 + 1][:, x0] + t[y0][:, x0]
    n = (y1 - y0 + 1)[:, None].astype(np.float64) * (x1 - x0 + 1)[None, :]
    return s, n


def kutu_bulanik(g: GriGoruntu, r: int) -> GriGoruntu:
    t = toplam_tablosu(g.v)
    s, n = _kutu_toplamlari(t, g.boy, g.en, r)
    return GriGoruntu(g.en, g.boy, (s / n).astype(F32))


def arka_plani_duzelt(g: GriGoruntu) -> GriGoruntu:
    """Kâğıt aydınlığını düzeltir: gölge ve ışık farkını siler, kâğıt 1'e, mürekkep koyuya gider.
    Arka plan, küçültülmüş görüntüde en büyük (en açık) değer süzgeciyle bulunur."""
    adim = max(4, max(g.en, g.boy) // 160)
    ken = max(1, (g.en + adim - 1) // adim)
    kboy = max(1, (g.boy + adim - 1) // adim)
    # Hücrenin açık tarafı: hücredeki ikinci en açık değer.
    p = np.zeros((kboy * adim, ken * adim), F32)
    p[: g.boy, : g.en] = g.v
    hucre = p.reshape(kboy, adim, ken, adim).transpose(0, 2, 1, 3).reshape(kboy, ken, adim * adim)
    iki = np.partition(hucre, adim * adim - 2, axis=2)[..., -2:]
    en_acik = iki[..., 1]
    ikinci = iki[..., 0]
    k = np.where(ikinci > 0, ikinci, en_acik).astype(F32)
    # Mürekkep izlerini silmek için en büyük değer süzgeci, sonra yumuşatma.
    r = 2
    kp = np.pad(k, r, constant_values=F32(0))
    m = np.zeros_like(k)
    for dy in range(2 * r + 1):
        for dx in range(2 * r + 1):
            m = np.maximum(m, kp[dy: dy + kboy, dx: dx + ken])
    yumusak = kutu_bulanik(GriGoruntu(ken, kboy, m), 2)
    xs = (np.arange(g.en, dtype=F32) + F32(0.5)) / F32(adim) - F32(0.5)
    ys = (np.arange(g.boy, dtype=F32) + F32(0.5)) / F32(adim) - F32(0.5)
    bg = np.maximum(F32(0.08), _ayrik_ornekle(yumusak.v, xs, ys, 1.0))
    return GriGoruntu(g.en, g.boy, np.minimum(F32(1), g.v / bg).astype(F32))


def sauvola(g: GriGoruntu, r: int, k: float = 0.2, r_aralik: float = 0.5) -> np.ndarray:
    """Sauvola eşiklemesi. True = mürekkep. (boy, en) bool dizi."""
    t = toplam_tablosu(g.v)
    t2 = toplam_tablosu(g.v, kare=True)
    s1, n = _kutu_toplamlari(t, g.boy, g.en, r)
    s2, _ = _kutu_toplamlari(t2, g.boy, g.en, r)
    ort = s1 / n
    var2 = np.maximum(0.0, s2 / n - ort * ort)
    s = np.sqrt(var2)
    esik = ort * (1 + float(F32(k)) * (s / float(F32(r_aralik)) - 1))
    d = g.v
    # Çok açık pikseller kâğıttır; Sauvola'nın düz kâğıtta gürültü yakalamasını önler.
    return (d.astype(np.float64) < esik) & (d < F32(0.82))


def murekkep(g: GriGoruntu, r: int, zayif_fark: float = 0.08) -> np.ndarray:
    """Sauvola + histerezis: soluk kalem çizgileri (koyu bir çizgiye bağlı, kâğıttan belirgin biçimde koyu
    pikseller) de mürekkep sayılır. Kareli kâğıdın açık çizgileri bu eşiğin altında kalır."""
    from . import bilesen

    guclu = sauvola(g, r)
    t = toplam_tablosu(g.v)
    s, n = _kutu_toplamlari(t, g.boy, g.en, r)
    ort = s / n
    d = g.v
    gevsek = guclu | ((d.astype(np.float64) < ort * float(F32(1) - F32(zayif_fark))) & (d < F32(0.86)))
    # Gevşek eşiğin her bileşeni ayrı değerlendirilir: yalnızca kalem çizgisine benzeyen (küçük, ince,
    # güçlü mürekkebe bağlı ve onun birkaç katından büyük olmayan) bileşenler tümüyle alınır. Gölge,
    # kablo ya da spiral deliği gibi geniş koyu alanlarda yalnızca güçlü pikseller kalır.
    h = bilesen.bul(gevsek)
    if not h.bilesenler:
        return guclu.copy()
    say = len(h.bilesenler) + 1
    guclu_say = np.bincount(h.etiket[guclu], minlength=say)
    son = h.alanlar
    w = h.x1s - h.x0s + 1
    hh = h.y1s - h.y0s + 1
    gs = guclu_say[1:]
    kabul = (gs > 0) & (son <= 4 * gs) & (w <= 4 * r) & (hh <= 4 * r) & (son <= F32(0.4) * w.astype(F32) * hh)
    kabul_tum = np.concatenate([[False], kabul])
    return guclu | kabul_tum[h.etiket]


def egim_bul(m: np.ndarray, en_fazla_derece: float = 7.0) -> float:
    """Satırların eğimini derece olarak bulur: mürekkep noktalarını farklı açılarla yataya izdüşürür,
    en keskin satır profilini veren açıyı seçer."""
    boy, en = m.shape
    idx = np.flatnonzero(m)
    toplam = idx.size
    if toplam < 50:
        return 0.0
    atla = max(1, toplam // 30000)
    idx = idx[::atla]
    xs = (idx % en).astype(np.float64)
    ys = (idx // en).astype(np.float64)
    kutu = boy + en + 2
    en_iyi = 0.0
    en_iyi_puan = -1.0
    a = F32(-en_fazla_derece)
    while a <= F32(en_fazla_derece) + F32(1e-4):
        rad = math.radians(float(a))
        s, c = math.sin(rad), math.cos(rad)
        yy = np.floor(-xs * s + ys * c + en + 0.5).astype(np.int64)
        yy = yy[(yy >= 0) & (yy < kutu)]
        hist = np.bincount(yy, minlength=kutu).astype(np.float64)
        puan = float((hist * hist).sum())
        if puan > en_iyi_puan:
            en_iyi_puan = puan
            en_iyi = float(a)
        a = F32(a + F32(0.25))
    return en_iyi


def dondur(g: GriGoruntu, derece: float, dolgu: float = 1.0) -> GriGoruntu:
    """Görüntüyü merkez etrafında döndürür (pozitif açı: satırları düzeltecek yönde)."""
    if abs(derece) < 0.01:
        return g.kopya()
    rad = math.radians(derece)
    s = F32(math.sin(rad))
    c = F32(math.cos(rad))
    cx = F32(g.en / 2)
    cy = F32(g.boy / 2)
    dx = (np.arange(g.en, dtype=F32) - cx)[None, :]
    dy = (np.arange(g.boy, dtype=F32) - cy)[:, None]
    kx = c * dx - s * dy + cx
    ky = s * dx + c * dy + cy
    return GriGoruntu(g.en, g.boy, ornekle(g.v, kx, ky, dolgu))


def kosular(m: np.ndarray):
    """Satır satır yatay mürekkep koşuları: (satır, başlangıç, bitiş[hariç]) dizileri, tarama sırasıyla."""
    boy, en = m.shape
    p = np.zeros((boy, en + 2), np.int8)
    p[:, 1:-1] = m
    d = np.diff(p, axis=1)
    ys, xs = np.nonzero(d == 1)
    _, xe = np.nonzero(d == -1)
    return ys, xs, xe


def kalem_kalinligi(m: np.ndarray) -> float:
    """Yatay mürekkep koşularının ortanca uzunluğu: kalem kalınlığı tahmini."""
    _, xs, xe = kosular(m)
    n = xs.size
    if n == 0:
        return 2.0
    h = np.bincount(np.minimum(63, xe - xs), minlength=64)
    t = np.cumsum(h)
    i = int(np.argmax(t * 2 >= n))
    return float(max(1, i))
