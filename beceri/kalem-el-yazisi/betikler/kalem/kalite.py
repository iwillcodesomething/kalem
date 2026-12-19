"""Harf yazılışlarının kalitesi (V2.1, docs/KARARLAR.md K-18; Kotlin: Kalite.kt).

Aynı harfin en az üç yazılışı varsa her biri kardeşleriyle karşılaştırılır. Kardeşlerinden açıkça ayrılan
yazılış (parçası eksik ya da fazla, boyu çok farklı, satırdan kaymış; beş ve daha çok yazılışta biçimi de çok
farklı) çıktıda kullanılmaz. Harfin en az bir yazılışı her zaman kalır.

Bu yalnızca bariz bozuklukları yakalar. "Bunu kötü yazmışım" gibi bir yargıyı ancak yazan verebilir; onun için
kullanıcı bir yazılışı profilden çıkarabilir (HarfBankasi.cikar, komut satırında `cikar`).

Hesaplar Kotlin'deki gibi float32 yapılır; kararlar Kotlin'inkiyle aynıdır (çapraz denetim).
"""
from __future__ import annotations

import enum
import math
from dataclasses import dataclass

import numpy as np

from . import benzerlik as bz
from . import bilesen
from .banka import Glif, HarfBankasi

F32 = np.float32


class Sorun(enum.Enum):
    PARCA = "parçası eksik ya da fazla"
    BOY = "boyu diğerlerinden çok farklı"
    TABAN = "satır çizgisinden kaymış"
    BICIM = "biçimi diğerlerinden çok farklı"

    @property
    def aciklama(self) -> str:
        return self.value


@dataclass(frozen=True)
class Degerlendirme:
    """benzerlik: kardeşlerine ortalama biçim benzerliği (tek yazılışta 1)."""
    benzerlik: float
    sorunlar: tuple
    kullan: bool


# Bu eşikler docs/KARARLAR.md K-18'de gerekçeleriyle yazılı; Kotlin çekirdeğinde de aynıdır.
BOY_ESIGI = F32(0.405)  # ln(1.5)
TABAN_ESIGI = F32(0.35)  # x yüksekliği cinsinden
BICIM_FARKI = F32(0.15)
BICIM_TABANI = F32(0.60)

# En az iki parçalı olması gereken karakterler (gövde ve nokta/işaret).
NOKTALI = "ijöüİÖÜ!?:;"


def murekkep_kutusu(g: Glif) -> tuple[int, int, int, int]:
    """Mürekkebin kutusu (eşik 25/255): x0, y0, x1, y1."""
    yy, xx = np.nonzero(g.alfa > 25)
    if yy.size == 0:
        return 0, 0, g.en - 1, g.boy - 1
    return int(xx.min()), int(yy.min()), int(xx.max()), int(yy.max())


def parca_sayisi(g: Glif) -> int:
    """Koyu mürekkepteki parça sayısı; en büyük parçanın 1/25'inden küçük kırıntılar sayılmaz."""
    en_koyu = int(g.alfa.max()) if g.alfa.size else 0
    esik = max(25, en_koyu * 2 // 5)
    if g.alfa.size == 0:
        return 0
    h = bilesen.bul(g.alfa >= esik)
    alanlar = [int(a) for a in h.alanlar]
    if not alanlar:
        return 0
    en_buyuk = max(alanlar)
    return sum(1 for a in alanlar if a >= max(4, en_buyuk // 25))


def _ortanca(l) -> F32:
    s = sorted(F32(x) for x in l)
    n = len(s)
    return s[n // 2] if n % 2 == 1 else F32((s[n // 2 - 1] + s[n // 2]) / F32(2))


def _yayilim(l) -> F32:
    """Kardeşlerin kendi aralarındaki yayılım: ortancaya en uzak olanın uzaklığı."""
    o = _ortanca(l)
    return max(F32(abs(F32(x) - o)) for x in l)


def _ln(x: F32) -> F32:
    # Kotlin kotlin.math.ln(Float): Math.log(x.toDouble()).toFloat()
    return F32(math.log(float(x))) if x > 0 else (F32(-math.inf) if x == 0 else F32(math.nan))


def degerlendir(liste: list[Glif]) -> list[Degerlendirme]:
    """Bir karakterin yazılışlarını kardeşleriyle karşılaştırır; sıra listedekiyle aynıdır."""
    n = len(liste)
    if n < 3:
        return [Degerlendirme(1.0, (), True) for _ in range(n)]
    vek = [bz.vektor(g) for g in liste]
    kutular = [murekkep_kutusu(g) for g in liste]
    boylar = [F32(kutular[i][3] - kutular[i][1] + 1) / F32(liste[i].x_yukseklik) for i in range(n)]
    tabanlar = [(F32(kutular[i][3] + 1) - F32(liste[i].taban_y)) / F32(liste[i].x_yukseklik) for i in range(n)]
    tepeler = [(F32(kutular[i][1]) - F32(liste[i].taban_y)) / F32(liste[i].x_yukseklik) for i in range(n)]
    parcalar = [parca_sayisi(g) for g in liste]
    benz = []
    for i in range(n):
        t = 0.0
        for j in range(n):
            if j != i:
                t += bz.ncc(vek[i], vek[j])
        benz.append(F32(t / (n - 1)))
    benz_ortanca = _ortanca(benz)
    sorunlar = []
    for i in range(n):
        digerleri = [j for j in range(n) if j != i]
        s = []
        # Parça eksik: noktalı harfte noktanın kesilmemesi (ör. noktasız kalmış i). Parça fazla: noktasız harfte
        # kardeşlerinin çoğundan çok parça (kırık çizgi, leke). Noktalı harflerde nokta sayısı kişiden kişiye
        # değiştiği için (iki nokta yerine çizgi) fazlası sorun sayılmaz.
        if liste[i].karakter in NOKTALI:
            if parcalar[i] < 2:
                s.append(Sorun.PARCA)
        else:
            sayim: dict[int, int] = {}
            for j in digerleri:
                sayim[parcalar[j]] = sayim.get(parcalar[j], 0) + 1
            # En sık parça sayısı; eşitlikte küçük olan (Kotlin: maxWith(value, sonra -key)).
            anahtar, deger = max(sayim.items(), key=lambda kv: (kv[1], -kv[0]))
            if deger >= 2 and deger * 2 > len(digerleri) and parcalar[i] > anahtar:
                s.append(Sorun.PARCA)
        # Boy ve taban: bu yazılış kardeşlerinden uzak, kardeşleri de kendi aralarında yakın olmalı; yoksa
        # hangisinin ayrıksı olduğu belli değildir.
        ln_boy = [_ln(boylar[j]) for j in digerleri]
        if F32(abs(_ln(boylar[i]) - _ortanca(ln_boy))) > BOY_ESIGI and _yayilim(ln_boy) <= BOY_ESIGI:
            s.append(Sorun.BOY)
        # Taban: harfin hem altı hem üstü aynı yöne kaymışsa harf satırdan kaymıştır. Yalnızca alt kenarın
        # oynaması (ör. y'nin kuyruğunun uzunluğu) doğal farktır.
        tb = [tabanlar[j] for j in digerleri]
        tp = [tepeler[j] for j in digerleri]
        d_alt = F32(tabanlar[i] - _ortanca(tb))
        d_ust = F32(tepeler[i] - _ortanca(tp))
        if (abs(d_alt) > TABAN_ESIGI and abs(d_ust) > TABAN_ESIGI and F32(d_alt * d_ust) > 0
                and _yayilim(tb) <= TABAN_ESIGI and _yayilim(tp) <= TABAN_ESIGI):
            s.append(Sorun.TABAN)
        if n >= 5 and benz[i] < F32(benz_ortanca - BICIM_FARKI) and benz[i] < BICIM_TABANI:
            s.append(Sorun.BICIM)
        sorunlar.append(s)
    kullan = [not s for s in sorunlar]
    if not any(kullan):
        # Hepsi sorunluysa en az sorunu olan, eşitlikte kardeşlerine en çok benzeyen kalır (ilk bulunan).
        en = min(range(n), key=lambda i: (len(sorunlar[i]), -float(benz[i])))
        kullan[en] = True
    return [Degerlendirme(float(benz[i]), tuple(sorunlar[i]), kullan[i]) for i in range(n)]


def degerlendir_banka(banka: HarfBankasi) -> dict[str, list[Degerlendirme]]:
    return {c: degerlendir(l) for c, l in banka.glifler.items()}


def kullanilacaklar(banka: HarfBankasi) -> dict[str, list[Glif]]:
    """Çıktıda kullanılacak yazılışlar: her karakter için sorunsuz olanlar."""
    sonuc = {}
    for c, l in banka.glifler.items():
        d = degerlendir(l)
        sonuc[c] = [g for g, x in zip(l, d) if x.kullan]
    return sonuc
