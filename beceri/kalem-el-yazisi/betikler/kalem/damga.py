"""Görünmez damga ve PNG metin kaydı (Kotlin: Damga.kt).

Her Kalem çıktısına gözle görülmeyen (±4/255) bir desen eklenir. Desen 64×64 piksellik, 2×2 piksellik
hücrelerden oluşan ±1 dizisidir ve sayfa boyunca döşenir. Desen Kotlin'in kotlin.random.Random (XorWow)
üreteciyle aynı tohumdan üretilir; böylece Android'in ürettiği damgayı Python, Python'unkini Android bulur.
Denetlerken görüntünün ince ayrıntısı 64'lük ızgaraya katlanır ve desenle tüm kaydırmalarda karşılaştırılır.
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


def denetle(img) -> tuple[float, bool]:
    """PIL görüntüsünde (ya da (boy, en, 3) dizide) damgayı arar: (güç, bulundu)."""
    from .goruntu import GriGoruntu, kutu_bulanik

    a = np.asarray(img.convert("RGB")) if hasattr(img, "convert") else np.asarray(img)
    boy, en = a.shape[:2]
    if en < DONEM or boy < DONEM:
        return 0.0, False
    f = np.float32
    l = f(0.299) * a[..., 0].astype(f) + f(0.587) * a[..., 1].astype(f) + f(0.114) * a[..., 2].astype(f)
    ort = kutu_bulanik(GriGoruntu(en, boy, l), 2).v
    # Koyu mürekkep kenarları desenden çok daha güçlü; kırpılarak bastırılır.
    r = np.clip(l - ort, -12, 12).astype(np.float64)
    py = (-boy) % DONEM
    px = (-en) % DONEM
    r = np.pad(r, ((0, py), (0, px)))
    kat = r.reshape(r.shape[0] // DONEM, DONEM, r.shape[1] // DONEM, DONEM).sum(axis=(0, 2))
    # Tüm döngüsel kaydırmalarda ilinti: c[sy, sx] = Σ kat[(v+sy)%64, (u+sx)%64] · desen[v, u]
    dizi = np.real(np.fft.ifft2(np.fft.fft2(kat) * np.conj(np.fft.fft2(DESEN.astype(np.float64)))))
    ortalama = dizi.mean()
    sapma = math.sqrt(max(1e-12, float((dizi * dizi).mean() - ortalama * ortalama)))
    z = float((dizi.max() - ortalama) / sapma)
    return z, z >= ESIK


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
