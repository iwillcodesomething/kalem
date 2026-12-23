"""Görünmez damga ve PNG metin kaydı (Kotlin: Damga.kt).

Her Kalem çıktısına gözle görülmeyen (±4/255) bir desen eklenir. Desen 64×64 piksellik, 2×2 piksellik
hücrelerden oluşan ±1 dizisidir ve sayfa boyunca döşenir. Desen Kotlin'in kotlin.random.Random (XorWow)
üreteciyle aynı tohumdan üretilir; böylece Android'in ürettiği damgayı Python, Python'unkini Android bulur.
Denetlerken görüntünün ince ayrıntısı 64'lük ızgaraya katlanır ve desenle tüm kaydırmalarda karşılaştırılır.
Küçültülmüş görselde (K-29) desenin dönemi ayrıntının öz-ilintisinden kestirilir ve o ölçekte katlanır.
"""
from __future__ import annotations

import math
import struct
import zlib

import numpy as np

DONEM = 64
HUCRE = 2
GUC = 4
ESIK = 7.0
TOHUM = 0x4B414C454D  # "KALEM"

PNG_ANAHTAR = "Kalem"
PNG_DEGER = "Bu gorsel Kalem uygulamasiyla yapay olarak uretilmistir; gercek el yazisi degildir."

_M32 = 0xFFFFFFFF


def _i32(x: int) -> int:
    x &= _M32
    return x - (1 << 32) if x & 0x80000000 else x


class KotlinRastgele:
    """kotlin.random.Random(tohum: Long) ile aynı dizi (XorWowRandom)."""

    def __init__(self, tohum: int):
        s1 = tohum & _M32
        s2 = (tohum >> 32) & _M32
        self.x, self.y, self.z, self.w = s1, s2, 0, 0
        self.v = (~s1) & _M32
        self.ek = ((s1 << 10) ^ (s2 >> 4)) & _M32
        for _ in range(64):
            self.next_int()

    def _sonraki(self) -> int:
        t = self.x
        t ^= t >> 2
        self.x, self.y, self.z = self.y, self.z, self.w
        v0 = self.v
        self.w = v0
        t = (t ^ (t << 1) ^ v0 ^ (v0 << 4)) & _M32
        self.v = t
        self.ek = (self.ek + 362437) & _M32
        return (t + self.ek) & _M32

    def next_int(self, a: int | None = None, b: int | None = None) -> int:
        if a is None:
            return _i32(self._sonraki())
        bas, son = (0, a) if b is None else (a, b)
        if son <= bas:
            raise ValueError("Geçersiz aralık")
        n = _i32(son - bas)
        if n > 0 or n == -(2 ** 31):
            if n > 0 and n & -n == n:
                r = self.next_bits(n.bit_length() - 1)
            else:
                while True:
                    bits = self._sonraki() >> 1
                    r = bits % n
                    if _i32(bits - r + (n - 1)) >= 0:
                        break
            return bas + r
        while True:
            r = self.next_int()
            if bas <= r < son:
                return r

    def atla(self, n: int):
        """Üreteci n adım ileri sarar (n kez next_int çağrılmış gibi). Xorshift kısmı GF(2) üzerinde doğrusal
        olduğundan matris üssüyle hızlıca hesaplanır; Kotlin'in kâğıt gürültüsü için tükettiği sayıları atlamakta kullanılır."""
        if n <= 0:
            return
        durum = np.array([(k >> b) & 1 for k in (self.x, self.y, self.z, self.w, self.v) for b in range(32)], np.int64)
        k = 0
        while n >> k:
            if (n >> k) & 1:
                durum = (_atlama_matrisi(k) @ durum) & 1
            k += 1
        sozcuk = [int(sum(int(durum[32 * i + b]) << b for b in range(32))) for i in range(5)]
        self.x, self.y, self.z, self.w, self.v = sozcuk
        self.ek = (self.ek + 362437 * n) & _M32

    def next_bits(self, n: int) -> int:
        t = self._sonraki()  # Kotlin nextBits(0) de bir sayı tüketir
        return 0 if n == 0 else t >> (32 - n)

    def next_boolean(self) -> bool:
        return self.next_bits(1) != 0

    def next_double(self, a: float | None = None, b: float | None = None) -> float:
        hi = self.next_bits(26)
        lo = self.next_bits(27)
        d = ((hi << 27) + lo) / float(1 << 53)
        if a is None:
            return d
        r = a + d * (b - a)
        return math.nextafter(b, -math.inf) if r >= b else r

    def next_float(self) -> float:
        return self.next_bits(24) / float(1 << 24)


_ATLAMA: list = []


def _atlama_matrisi(k: int) -> np.ndarray:
    """Xorshift durumunun (160 bit) 2^k adımlık geçiş matrisi, GF(2)."""
    if not _ATLAMA:
        m = np.zeros((160, 160), np.int64)
        for i in range(160):
            s = [0] * 5
            s[i // 32] = 1 << (i % 32)
            x, y, z, w, v = s
            t = x ^ (x >> 2)
            t = (t ^ (t << 1) ^ v ^ (v << 4)) & _M32
            for j, sozcuk in enumerate((y, z, w, v, t)):
                for b in range(32):
                    m[32 * j + b, i] = (sozcuk >> b) & 1
        _ATLAMA.append(m)
    while len(_ATLAMA) <= k:
        _ATLAMA.append((_ATLAMA[-1] @ _ATLAMA[-1]) & 1)
    return _ATLAMA[k]


def _desen_uret() -> np.ndarray:
    n = DONEM // HUCRE
    r = KotlinRastgele(TOHUM)
    hucreler = np.array([1 if r.next_boolean() else -1 for _ in range(n * n)], np.int32).reshape(n, n)
    return np.repeat(np.repeat(hucreler, HUCRE, axis=0), HUCRE, axis=1)


DESEN = _desen_uret()  # (64, 64) ±1


def ekle(rgb: np.ndarray) -> np.ndarray:
    """(boy, en, 3) uint8 RGB görüntüye deseni ekler; yeni dizi döner."""
    boy, en = rgb.shape[:2]
    d = np.tile(DESEN, ((boy + DONEM - 1) // DONEM, (en + DONEM - 1) // DONEM))[:boy, :en] * GUC
    return np.clip(rgb.astype(np.int32) + d[..., None], 0, 255).astype(np.uint8)


ARAMA_BOLGESI = 1024
DONEM_ALT, DONEM_UST = 12, 199
OLCEK_ALT, OLCEK_UST = 0.25, 2.0
_DESEN_F = np.fft.fft2(DESEN.astype(np.float64))


def _artik(a: np.ndarray) -> np.ndarray:
    """İnce ayrıntı: parlaklık − 5×5 ortalaması, ±12'de kırpılmış (koyu mürekkep kenarları bastırılır)."""
    from .goruntu import GriGoruntu, kutu_bulanik

    boy, en = a.shape[:2]
    f = np.float32
    l = f(0.299) * a[..., 0].astype(f) + f(0.587) * a[..., 1].astype(f) + f(0.114) * a[..., 2].astype(f)
    ort = kutu_bulanik(GriGoruntu(en, boy, l), 2).v
    return np.clip(l - ort, -12, 12).astype(np.float64)


def _guc(r: np.ndarray, s: float) -> float:
    """Ayrıntı s ölçeğinde özgün 64'lük ızgaraya katlanır ((x+0,5)/s), desenle tüm kaydırmalarda ilişkilendirilir."""
    boy, en = r.shape
    ox = np.floor((np.arange(en) + 0.5) / s).astype(np.int64) % DONEM
    oy = np.floor((np.arange(boy) + 0.5) / s).astype(np.int64) % DONEM
    if s == 1.0:
        py, px = (-boy) % DONEM, (-en) % DONEM
        rr = np.pad(r, ((0, py), (0, px)))
        kat = rr.reshape(rr.shape[0] // DONEM, DONEM, rr.shape[1] // DONEM, DONEM).sum(axis=(0, 2))
    else:
        kat = np.zeros((DONEM, DONEM))
        satir = np.zeros((boy, DONEM))
        for x in range(DONEM):  # önce sütunları, sonra satırları katla
            m = ox == x
            if m.any():
                satir[:, x] = r[:, m].sum(axis=1)
        np.add.at(kat, oy, satir)
    # c[sy, sx] = Σ kat[(v+sy)%64, (u+sx)%64] · desen[v, u]
    dizi = np.real(np.fft.ifft2(np.fft.fft2(kat) * np.conj(_DESEN_F)))
    ortalama = dizi.mean()
    sapma = math.sqrt(max(1e-12, float((dizi * dizi).mean() - ortalama * ortalama)))
    return float((dizi.max() - ortalama) / sapma)


def _donem_kestir(r: np.ndarray) -> float | None:
    """Desenin görüntüdeki dönemi (piksel): ortadaki en çok 1024×1024'lük bölgenin yatay ve dikey öz-ilintisinin
    12–199 arasındaki tepesi, parabolle inceltilmiş (Kotlin: donemKestir). Tepe dönemin bir katı olabilir."""
    boy, en = r.shape
    w, h = min(en, ARAMA_BOLGESI), min(boy, ARAMA_BOLGESI)
    x0, y0 = (en - w) // 2, (boy - h) // 2
    b = r[y0: y0 + h, x0: x0 + w].copy()
    b -= b.mean()
    en_cok = min(DONEM_UST, min(w, h) - 2)
    if en_cok <= DONEM_ALT + 1:
        return None
    v = np.zeros(en_cok + 1)
    for k in range(DONEM_ALT - 1, en_cok + 1):
        v[k] = float((b[:, : w - k] * b[:, k:]).sum()) + float((b[: h - k, :] * b[k:, :]).sum())
    k = DONEM_ALT
    for j in range(DONEM_ALT, en_cok):
        if v[j] > v[k]:
            k = j
    a, c = v[k - 1], v[k + 1]
    pay = a - 2 * v[k] + c
    return k + (0.5 * (a - c) / pay if pay < 0 else 0.0)


def denetle_olcekli(img) -> tuple[float, bool, float]:
    """PIL görüntüsünde (ya da (boy, en, 3) dizide) damgayı arar: (güç, bulundu, ölçek). Ölçek 1 = özgün boyut."""
    a = np.asarray(img.convert("RGB")) if hasattr(img, "convert") else np.asarray(img)
    boy, en = a.shape[:2]
    if en < DONEM or boy < DONEM:
        return 0.0, False, 1.0
    r = _artik(a)
    en_iyi, en_iyi_s = _guc(r, 1.0), 1.0
    if en_iyi < ESIK:
        # Küçültülmüş (ya da büyütülmüş) olabilir: kestirilen dönemin 1..8'de birlerini ve çevresini dene.
        d = _donem_kestir(r)
        if d is not None:
            for m in range(1, 9):
                s0 = d / DONEM / m
                if s0 < OLCEK_ALT or s0 > OLCEK_UST:
                    continue
                for i in range(-3, 4):
                    s = s0 + i * 0.001
                    z = _guc(r, s)
                    if z > en_iyi:
                        en_iyi, en_iyi_s = z, s
    return en_iyi, en_iyi >= ESIK, float(en_iyi_s)


def denetle(img) -> tuple[float, bool]:
    """PIL görüntüsünde (ya da (boy, en, 3) dizide) damgayı arar: (güç, bulundu). Küçültülmüşse de bulur (K-29)."""
    guc, bulundu, _ = denetle_olcekli(img)
    return guc, bulundu


def png_kaydi_ekle(png: bytes, anahtar: str = PNG_ANAHTAR, deger: str = PNG_DEGER) -> bytes:
    """PNG dosyasına IHDR'nin hemen ardından tEXt kaydı ekler. Görüntü verisine dokunmaz."""
    if not (len(png) > 33 and png[1:3] == b"PN"):
        raise ValueError("PNG değil")
    veri = (anahtar + "\x00" + deger).encode("latin-1")
    tur = b"tEXt"
    parca = struct.pack(">I", len(veri)) + tur + veri + struct.pack(">I", zlib.crc32(tur + veri) & _M32)
    # İmza (8) + IHDR (4 uzunluk + 4 tür + 13 veri + 4 crc = 25) = 33
    return bytes(png[:33]) + parca + bytes(png[33:])


def png_kaydi_oku(png: bytes, anahtar: str = PNG_ANAHTAR) -> str | None:
    if len(png) < 33 or png[1:2] != b"P":
        return None
    i = 8
    while i + 8 <= len(png):
        uzunluk = struct.unpack(">i", png[i: i + 4])[0]
        if uzunluk < 0 or i + 12 + uzunluk > len(png):
            return None
        tur = png[i + 4: i + 8]
        if tur == b"tEXt":
            metin = png[i + 8: i + 8 + uzunluk].decode("latin-1")
            sifir = metin.find("\x00")
            if sifir > 0 and metin[:sifir] == anahtar:
                return metin[sifir + 1:]
        if tur == b"IEND":
            return None
        i += 12 + uzunluk
    return None
