"""Kişinin yazma davranışı (V2): harflerin kendisi değil, nasıl dizildikleri (Kotlin: Stil.kt).

Uzunluklar x yüksekliği cinsinden, açılar derecedir. Sayılar örnek sayfalardan ölçülür (ayristirici);
yazıcı bunları varsayılan sabitlerin yerine kullanır.

- Harf aralığı ve harfe özgü sol/sağ boşluk yalnızca birden çok harfli kelimelerden öğrenilir (örnek sayfada
  harfler tek tek yazıldığı için oradan öğrenilemez; doğal yazı sayfası gerekir).
- Kelime aralığı, taban oynaması, satır eğimi, satırlar arası boyut değişimi ve satır aralığı her sayfadan ölçülür.

Hesaplar Kotlin'deki gibi float32 yapılır; böylece aynı ölçümden aynı .klm baytları çıkar.
"""
from __future__ import annotations

import math
import struct
from dataclasses import dataclass, field

import numpy as np

F32 = np.float32

MIN_HARF_BOSLUGU = 12


def f32(x) -> float:
    """Python sayısını float32'ye yuvarlar (Kotlin Float)."""
    return float(F32(x))


def _anahtar(v: float):
    # Kotlin Float sıralaması: -0.0 < 0.0, NaN en sonda.
    return (math.isnan(v), v, math.copysign(1.0, v))


def kisitla(v, a, b):
    """Kotlin coerceIn."""
    return a if v < a else (b if v > b else v)


@dataclass
class HarfBoslugu:
    onceki: str
    sonraki: str
    bosluk: float


@dataclass
class SatirOlcumu:
    """Bir satırdan ölçülenler (x yüksekliği cinsinden)."""
    xy: float
    xy_guvenilir: bool
    taban_y: float
    sol_x: float
    egim_derece: float | None
    harf_bosluklari: list = field(default_factory=list)
    kelime_bosluklari: list = field(default_factory=list)  # gerçek kelimeler (en az iki harf) arasındaki boşluklar
    ayrik_bosluklar: list = field(default_factory=list)  # tek harflik kelimelerin yanındaki boşluklar
    taban_artiklari: list = field(default_factory=list)


@dataclass
class Olcum:
    """Bir sayfadan ölçülenler."""
    satirlar: list = field(default_factory=list)
    satir_araliklari: list = field(default_factory=list)


@dataclass
class Stil:
    harf_araligi: float
    harf_araligi_sapma: float
    harf_bosluk_sayisi: int
    kelime_araligi: float
    kelime_araligi_sapma: float
    kelime_bosluk_sayisi: int
    taban_sapma: float
    satir_egimi_sapma: float
    olcek_sapma: float
    satir_araligi: float
    sol_kenar_sapma: float
    satir_sayisi: int
    sag: dict = field(default_factory=dict)  # harfin sağında, ortalamadan fazla (+) ya da az (−) bıraktığı boşluk
    sol: dict = field(default_factory=dict)  # harfin solunda, ortalamadan fazla (+) ya da az (−) bırakılan boşluk

    @property
    def harf_araligi_var(self) -> bool:
        """Doğal yazıdan (kelimelerden) harf aralığı öğrenildi mi?"""
        return self.harf_bosluk_sayisi >= MIN_HARF_BOSLUGU

    def baytlar(self) -> bytes:
        """Java DataOutputStream düzeninde (Kotlin Stil.yaz)."""
        o = bytearray()
        o += struct.pack(">ffi", self.harf_araligi, self.harf_araligi_sapma, self.harf_bosluk_sayisi)
        o += struct.pack(">ffi", self.kelime_araligi, self.kelime_araligi_sapma, self.kelime_bosluk_sayisi)
        o += struct.pack(">fff", self.taban_sapma, self.satir_egimi_sapma, self.olcek_sapma)
        o += struct.pack(">ffi", self.satir_araligi, self.sol_kenar_sapma, self.satir_sayisi)
        for m in (self.sag, self.sol):
            o += struct.pack(">i", len(m))
            for c in sorted(m):
                kod = ord(c)
                if kod > 0xFFFF:
                    raise ValueError(f"Desteklenmeyen karakter: {c!r}")
                o += struct.pack(">Hf", kod, m[c])
        return bytes(o)

    def __str__(self) -> str:
        return ("Stil(harf=%.3f±%.3f n=%d, kelime=%.3f±%.3f n=%d, taban±%.3f, eğim±%.2f°, ölçek±%.3f, satır=%.2f, "
                "sol±%.3f, satır n=%d, harfe özgü %d/%d)") % (
            self.harf_araligi, self.harf_araligi_sapma, self.harf_bosluk_sayisi, self.kelime_araligi,
            self.kelime_araligi_sapma, self.kelime_bosluk_sayisi, self.taban_sapma, self.satir_egimi_sapma,
            self.olcek_sapma, self.satir_araligi, self.sol_kenar_sapma, self.satir_sayisi, len(self.sag), len(self.sol))

    def ozet(self) -> str:
        """Komut satırı için tek satırlık Türkçe özet."""
        if self.harf_araligi_var:
            harf = f"kelime içi harf aralığı öğrenildi ({self.harf_araligi:.2f} x, {self.harf_bosluk_sayisi} boşluk)"
        else:
            harf = "kelime içi harf aralığı öğrenilmedi (doğal yazı sayfası yok; varsayılan kullanılır)"
        kelime = (f"kelime aralığı {self.kelime_araligi:.2f} x" if self.kelime_bosluk_sayisi >= 8
                  else "kelime aralığı varsayılan")
        return (f"Yazma stili: {harf}; {kelime}; satır aralığı {self.satir_araligi:.2f} x; "
                f"taban oynaması ±{self.taban_sapma:.3f} x; satır eğimi ±{self.satir_egimi_sapma:.2f}° "
                f"({self.satir_sayisi} satırdan)")


def oku(i) -> Stil:
    """i: oku(n) -> bytes yöntemi olan okuyucu (banka._Okuyucu)."""
    harf, harf_sapma, harf_sayi = struct.unpack(">ffi", i.oku(12))
    kelime, kelime_sapma, kelime_sayi = struct.unpack(">ffi", i.oku(12))
    taban, egim, olcek = struct.unpack(">fff", i.oku(12))
    satir, sol_kenar, satir_sayi = struct.unpack(">ffi", i.oku(12))
    haritalar = []
    for _ in range(2):
        n = struct.unpack(">i", i.oku(4))[0]
        if n < 0:
            raise ValueError("Bozuk profil dosyası")
        m = {}
        for _ in range(n):
            c, v = struct.unpack(">Hf", i.oku(6))
            m[chr(c)] = v
        haritalar.append(m)
    return Stil(harf, harf_sapma, harf_sayi, kelime, kelime_sapma, kelime_sayi, taban, egim, olcek, satir, sol_kenar,
                satir_sayi, haritalar[0], haritalar[1])


def ortanca(l):
    """Ortanca (çift sayıda öğede iki ortadakinin ortalaması), float32."""
    if not l:
        return None
    s = sorted(l, key=_anahtar)
    n = len(s)
    if n % 2 == 1:
        return f32(s[n // 2])
    return float((F32(s[n // 2 - 1]) + F32(s[n // 2])) / F32(2))


def sapma(l):
    """Aykırı değerlere dayanıklı standart sapma: 1,4826 × ortanca mutlak sapma."""
    if len(l) < 3:
        return None
    m = F32(ortanca(l))
    return float(F32(1.4826) * F32(ortanca([float(abs(F32(x) - m)) for x in l])))


def birlestir(olcumler: list[Olcum]) -> Stil | None:
    """Birden çok sayfanın ölçümlerini birleştirir."""
    satirlar = [s for o in olcumler for s in o.satirlar]
    if not satirlar:
        return None
    harf = [b for s in satirlar for b in s.harf_bosluklari]
    gercek_kelime = [b for s in satirlar for b in s.kelime_bosluklari]
    kelime = gercek_kelime if len(gercek_kelime) >= 8 else gercek_kelime + [b for s in satirlar for b in s.ayrik_bosluklar]
    taban = [b for s in satirlar for b in s.taban_artiklari]
    egimler = [s.egim_derece for s in satirlar if s.egim_derece is not None]
    xyler = [s.xy for s in satirlar if s.xy_guvenilir]
    xy_ort = ortanca(xyler)
    olcekler = [float(F32(x) / F32(xy_ort)) for x in xyler] if xy_ort is not None and xy_ort > 0 else []
    araliklar = [a for o in olcumler for a in o.satir_araliklari]
    # Satır başı oynaması her sayfanın kendi ortancasına göre ölçülür (iki sayfanın kenar boşluğu farklı olabilir).
    # Örnek sayfa satırları farklı karakterlerle başlar; kelimeli en az üç satır varsa satır başı yalnızca
    # onlardan ölçülür (K-36).
    yalniz_kelimeli = sum(1 for o in olcumler for s in o.satirlar if s.kelime_bosluklari) >= 3
    sol_kenarlar = []
    for o in olcumler:
        secilen = [s for s in o.satirlar if s.kelime_bosluklari] if yalniz_kelimeli else o.satirlar
        m = ortanca([s.sol_x for s in secilen])
        if m is None:
            m = 0.0
        sol_kenarlar += [float(F32(s.sol_x) - F32(m)) for s in secilen]

    bosluklar = [b.bosluk for b in harf]
    ha = ortanca(bosluklar)
    if ha is None:
        ha = f32(0.16)
    sag, sol = _harfe_ozgu(harf, ha)

    def ya(v, varsayilan):
        return f32(varsayilan) if v is None else v

    return Stil(
        harf_araligi=ha,
        harf_araligi_sapma=ya(sapma(bosluklar), 0.045),
        harf_bosluk_sayisi=len(harf),
        kelime_araligi=ya(ortanca(kelime), 0.8),
        kelime_araligi_sapma=ya(sapma(kelime), 0.12),
        kelime_bosluk_sayisi=len(kelime),
        taban_sapma=kisitla(ya(sapma(taban), 0.05), f32(0.01), f32(0.2)),
        satir_egimi_sapma=kisitla(ya(sapma(egimler), 0.5), f32(0.05), f32(3)),
        olcek_sapma=kisitla(ya(sapma(olcekler), 0.035), 0.0, f32(0.2)),
        satir_araligi=kisitla(ya(ortanca(araliklar), 3.4), f32(2.2), f32(6)),
        sol_kenar_sapma=kisitla(ya(sapma(sol_kenarlar), 0.15), 0.0, f32(1.5)),
        satir_sayisi=len(satirlar),
        sag=sag,
        sol=sol,
    )


def _harfe_ozgu(bosluklar: list[HarfBoslugu], ort: float):
    """Kelime içi boşluk ≈ ortalama + sağ[önceki] + sol[sonraki]. Harf başına küçük örneklemle aşırı uydurmamak
    için büzme (k = 3 sanal gözlem) ve ±0,3 sınırı uygulanır."""
    if len(bosluklar) < MIN_HARF_BOSLUGU:
        return {}, {}
    sag: dict = {}
    sol: dict = {}
    sifir = F32(0)
    ortf = F32(ort)
    alt, ust = F32(-0.3), F32(0.3)
    for _ in range(6):
        for hedef, anahtar, diger in (
            (sag, lambda b: b.onceki, lambda b: sol.get(b.sonraki, sifir)),
            (sol, lambda b: b.sonraki, lambda b: sag.get(b.onceki, sifir)),
        ):
            toplam: dict = {}
            sayi: dict = {}
            for b in bosluklar:
                k = anahtar(b)
                toplam[k] = toplam.get(k, sifir) + (F32(b.bosluk) - ortf - diger(b))
                sayi[k] = sayi.get(k, 0) + 1
            hedef.clear()
            for k, t in toplam.items():
                if sayi[k] >= 2:
                    hedef[k] = kisitla(t / F32(sayi[k] + 3), alt, ust)
    esik = F32(0.01)

    def temiz(m):
        return {c: float(v) for c, v in sorted(m.items()) if abs(v) >= esik}

    return temiz(sag), temiz(sol)
