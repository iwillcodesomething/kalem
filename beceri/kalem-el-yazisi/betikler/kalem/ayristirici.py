"""Bir el yazısı fotoğrafını ve o fotoğrafta yazanın düz metnini alır; her harfi keser (Kotlin: Ayristirici.kt).

Yöntem (makine öğrenmesi yok, tamamen yerel):
1. Kâğıt aydınlığı düzeltilir, Sauvola ile mürekkep ayrılır, satır eğimi düzeltilir.
2. Birbirine değen pikseller parça olur; i, ö, ğ, ş gibi harflerin nokta ve işaretleri yakındaki ana gövdeye eklenir.
3. Parçalar satırlara ayrılır, satırlar soldan sağa sıralanır.
4. Bulunan satırlar metnin satırlarıyla eşlenir; sayılar tutmazsa en yakın parçalar birleştirilir ya da
   en geniş parça ince yerinden bölünür.
5. Her harf, mürekkep yoğunluğuyla (kenar yumuşaklığı korunarak) kesilir.

Harfler birbirine bağlıysa (bitişik yazı) satır bitisik.bol ile bölünür (V3).
"""
from __future__ import annotations

import math
import os
import re

import numpy as np

from . import bilesen as bl
from . import bitisik as bt
from . import stil as stl
from .banka import BagNoktasi, Glif
from .bilesen import BirlesimBul, Bilesen, EtiketHaritasi
from .goruntu import (F32, GriGoruntu, arka_plani_duzelt, dondur, egim_bul, kalem_kalinligi, kucult, murekkep,
                      toplam_tablosu, yuvarla)
from .korumalar import _kt_bosluk_mu
from .ornek_metin import BUYUK, RAKAM

ISLEME_UZUN_KENAR = 2000
# Bitişik satırlarda harf genişliklerini sayfadan öğrenme turu sayısı (Kotlin: kalem.tur, varsayılan 1).
BITISIK_OGRENME_TURU = int(os.environ.get("KALEM_TUR", "1"))
_EN_KUCUK = -(2 ** 31)
_EN_BUYUK = 2 ** 31 - 1

TABAN_HARFLERI = set("abcdefhiklmnorstuvwxzıöü" + "ABCDEFGHIJKLMNOPRSTUVYZQWXÖÜĞİ" + "0123456789" + ".:!?")
X_HARFLERI = set("acemnorsuvwxz")
YUKSEK = set(BUYUK + RAKAM + "QWX")


class SatirRaporu:
    def __init__(self, sira: int, beklenen: str, bulunan: int, basarili: bool, not_: str):
        self.sira = sira
        self.beklenen = beklenen
        self.bulunan = bulunan
        self.basarili = basarili
        self.not_ = not_

    def __repr__(self):
        return f"SatirRaporu({self.sira}, {self.beklenen!r}, bulunan={self.bulunan}, basarili={self.basarili}, {self.not_!r})"


class AyristirmaSonucu:
    def __init__(self, glifler: list[Glif], satirlar: list[SatirRaporu], egim_derece: float, uyarilar: list[str],
                 stil_olcumu: stl.Olcum | None = None):
        self.glifler = glifler
        self.satirlar = satirlar
        self.egim_derece = egim_derece
        self.uyarilar = uyarilar
        # Yazma davranışı ölçümü (V2): aralıklar, taban oynaması, satır eğimi.
        self.stil_olcumu = stil_olcumu if stil_olcumu is not None else stl.Olcum([], [])
        # Sayfada bulunan yazı satırı sayısı (metinle eşlenmeden önce); yalnızca Python, kör test kullanır.
        self.bulunan_satir_sayisi: int | None = None

    @property
    def basarili_satir(self) -> int:
        return sum(1 for s in self.satirlar if s.basarili)


class _Grup:
    def __init__(self, parcalar: list[Bilesen], kes_x0: int = _EN_KUCUK, kes_x1: int = _EN_BUYUK):
        self.parcalar = parcalar
        self.kes_x0 = kes_x0
        self.kes_x1 = kes_x1
        self.x0 = self.y0 = self.x1 = self.y1 = self.alan = 0
        self.buyuk = False
        # Bitişik yazıda eğik kesim (V3): u = x − egik·(y_ref − y) değeri [u0, u1) aralığında olan pikseller.
        self.egik = F32(0)
        self.y_ref = F32(0)
        self.u0 = F32(-np.inf)
        self.u1 = F32(np.inf)
        # Bağlantıya göre dağıtılmış pikseller (y·en + x, sıralı dizi); varsa eğik kesim yerine bu kullanılır.
        self.ozel: np.ndarray | None = None
        # Bitişik yazıda komşu harfle bağ noktaları (işlenen görüntü koordinatı).
        self.giris: BagNoktasi | None = None
        self.cikis: BagNoktasi | None = None

    en = property(lambda s: s.x1 - s.x0 + 1)
    boy = property(lambda s: s.y1 - s.y0 + 1)
    mx = property(lambda s: (s.x0 + s.x1) / 2)
    my = property(lambda s: (s.y0 + s.y1) / 2)
    egik_kesimli = property(lambda s: s.u0 > -np.inf or s.u1 < np.inf)

    def icerir(self, harita: EtiketHaritasi, wx0: int, wy0: int, wx1: int, wy1: int) -> np.ndarray:
        """[wx0, wx1] × [wy0, wy1] penceresinde grubun içerdiği pikseller (Kotlin: Grup.icerir), (boy, en) bool."""
        sonuc = np.zeros((wy1 - wy0 + 1, wx1 - wx0 + 1), bool)
        ax0, ax1 = max(wx0, 0, self.kes_x0), min(wx1, harita.en - 1, self.kes_x1)
        ay0, ay1 = max(wy0, 0), min(wy1, harita.boy - 1)
        if ax1 < ax0 or ay1 < ay0:
            return sonuc
        secim = np.zeros(len(harita.alanlar) + 1, bool)
        secim[[p.etiket for p in self.parcalar]] = True
        secim[0] = False
        m = secim[harita.etiket[ay0: ay1 + 1, ax0: ax1 + 1]]
        if self.ozel is not None:
            idx = np.arange(ay0, ay1 + 1)[:, None] * harita.en + np.arange(ax0, ax1 + 1)[None, :]
            m &= np.isin(idx, self.ozel)
        elif self.egik_kesimli:
            xs = np.arange(ax0, ax1 + 1, dtype=F32)[None, :]
            ys = np.arange(ay0, ay1 + 1, dtype=F32)[:, None]
            u = xs - self.egik * (self.y_ref - ys)  # Kotlin Float
            m &= (u >= self.u0) & (u < self.u1)
        sonuc[ay0 - wy0: ay1 - wy0 + 1, ax0 - wx0: ax1 - wx0 + 1] = m
        return sonuc

    def guncelle(self, harita: EtiketHaritasi | None = None):
        self.x0 = min(max(p.x0, self.kes_x0) for p in self.parcalar)
        self.x1 = max(min(p.x1, self.kes_x1) for p in self.parcalar)
        self.y0 = min(p.y0 for p in self.parcalar)
        self.y1 = max(p.y1 for p in self.parcalar)
        self.alan = sum(p.alan for p in self.parcalar)
        if (self.egik_kesimli or self.ozel is not None) and harita is not None:
            # Eğik dilimin gerçek sınırları: yalnızca dilimdeki pikseller.
            m = self.icerir(harita, self.x0, self.y0, self.x1, self.y1)
            yy, xx = np.nonzero(m)
            if yy.size:
                x0, y0 = self.x0, self.y0
                self.x0, self.x1 = int(xx.min()) + x0, int(xx.max()) + x0
                self.y0, self.y1 = int(yy.min()) + y0, int(yy.max()) + y0
                self.alan = int(yy.size)


def _satirlar(metin: str) -> list[str]:
    """Kotlin String.lines(): \\r\\n, \\n ve \\r ile böler."""
    return re.split(r"\r\n|\n|\r", metin)


def _ortanca(liste):
    return None if not liste else sorted(liste)[len(liste) // 2]


def ayristir(giris: GriGoruntu, metin: str) -> AyristirmaSonucu:
    uyarilar: list[str] = []
    ham_satirlar = [s for s in _satirlar(metin) if any(not _kt_bosluk_mu(c) for c in s)]
    beklenenler = ["".join(c for c in s if not _kt_bosluk_mu(c)) for s in ham_satirlar]
    # Her satırda, boşluk sonrası gelen (yeni kelimeyi başlatan) harflerin sırası.
    kelime_baslari = []
    for s in ham_satirlar:
        l: list[bool] = []
        bosluk = False
        for c in s:
            if _kt_bosluk_mu(c):
                bosluk = True
            else:
                l.append(bosluk and bool(l))
                bosluk = False
        kelime_baslari.append(l)
    if not beklenenler:
        return AyristirmaSonucu([], [], 0.0, ["Fotoğrafta ne yazdığını yazmalısın."])

    kucuk, _ = kucult(giris, ISLEME_UZUN_KENAR)
    n = arka_plani_duzelt(kucuk)
    r = max(12, max(n.en, n.boy) // 80)
    m = murekkep(n, r)
    # Eğim yalnızca yazı bloğundan ölçülür; kâğıt dışı nesneler (kablo, masa, spiral delikleri) karıştırmasın.
    ilk_harita = bl.bul(m)
    ilk_yazi = metin_parcalari(ilk_harita, m, kalem_kalinligi(m))
    egim = egim_bul(_yalnizca(ilk_harita, ilk_yazi))
    if abs(egim) >= 0.25:
        n = dondur(n, egim, 1.0)
        m = murekkep(n, r)
    kalinlik = kalem_kalinligi(m)
    harita = bl.bul(m)
    parcalar = metin_parcalari(harita, m, kalinlik)
    en_az_alan = max(6.0, 0.6 * kalinlik * kalinlik)
    if len(parcalar) < 3:
        return AyristirmaSonucu([], [], egim, ["Fotoğrafta yazı bulunamadı. Işığı ve odağı kontrol et."])
    alanlar = sorted(p.alan for p in parcalar)
    ort_alan = float(alanlar[len(alanlar) // 2])
    buyuk_mu = [p.alan >= 0.3 * ort_alan for p in parcalar]
    boylar = sorted(p.boy for p, b in zip(parcalar, buyuk_mu) if b)
    h = max(float(boylar[len(boylar) // 2]), _yazi_boyu(parcalar))

    N = len(parcalar)
    X0 = np.array([p.x0 for p in parcalar])
    X1 = np.array([p.x1 for p in parcalar])
    Y0 = np.array([p.y0 for p in parcalar])
    Y1 = np.array([p.y1 for p in parcalar])
    EN = X1 - X0 + 1
    MX = (X0 + X1) / 2
    MY = (Y0 + Y1) / 2
    BUY = np.array(buyuk_mu)

    # --- 1) Parçaları harf gruplarına topla ---
    uf = BirlesimBul(N)
    ortusme = np.minimum(X1[:, None], X1[None, :]) - np.maximum(X0[:, None], X0[None, :]) + 1
    dikey = np.maximum(0, np.maximum(Y0[:, None], Y0[None, :]) - np.minimum(Y1[:, None], Y1[None, :]))
    birlesik = np.maximum(Y1[:, None], Y1[None, :]) - np.minimum(Y0[:, None], Y0[None, :]) + 1
    kosul = (BUY[:, None] & BUY[None, :]) & (ortusme >= 0.6 * np.minimum(EN[:, None], EN[None, :])) & (
        (dikey <= 0.25 * h) | ((dikey <= 0.5 * h) & (birlesik <= 1.7 * h)))
    # Üst üste duran iki parça (":", ";", "!", "?", "i" gibi) tek harftir; iki ayrı satırın harfleri değil.
    for i, j in zip(*np.nonzero(np.triu(kosul, 1))):
        uf.birlestir(int(i), int(j))
    # Ön satır bantları (büyük parçalardan): bir satırın taban bandında duran nokta/virgül, alt satırdaki
    # harfin şapkası sayılmasın.
    on_bantlar = []
    kumeler: list[list[Bilesen]] = []
    onceki = float("-inf")
    for p in sorted((p for p, b in zip(parcalar, buyuk_mu) if b), key=lambda p: p.my):
        if not kumeler or p.my - onceki > 0.6 * h:
            kumeler.append([])
        kumeler[-1].append(p)
        onceki = p.my
    for k in kumeler:
        if len(k) >= 3:
            on_bantlar.append((float(sorted(x.y0 for x in k)[len(k) // 2]), float(sorted(x.y1 for x in k)[len(k) // 2])))

    def bant(y: float) -> int:
        for i, (u, a) in enumerate(on_bantlar):
            if u <= y <= a + 0.15 * h:
                return i
        return -1

    BANT = np.array([bant(float(y)) for y in MY])
    for i in sorted((i for i in range(N) if not buyuk_mu[i]), key=lambda i: parcalar[i].alan):
        s = parcalar[i]
        ort = np.minimum(s.x1, X1) - np.maximum(s.x0, X0) + 1
        yatay = (ort >= 0.3 * np.minimum(s.en, EN)) | (np.abs(s.mx - MX) <= 0.3 * h)
        dikey_b = np.maximum(0, np.maximum(s.y0, Y0) - np.minimum(s.y1, Y1)).astype(np.float64)
        uygun = yatay & (dikey_b <= 0.7 * h)
        uygun[i] = False
        sb = BANT[i]
        if sb >= 0:
            uygun &= ~((dikey_b > 0) & (BANT != sb))
        if not uygun.any():
            continue
        puan = dikey_b + np.abs(s.mx - MX) * 0.5 - np.where(BUY, 0.5 * h, 0.0)
        puan = np.where(uygun, puan, np.inf)
        uf.birlestir(i, int(np.argmin(puan)))
    gruplar_harita: dict[int, _Grup] = {}
    for i, p in enumerate(parcalar):
        g = gruplar_harita.setdefault(uf.bul(i), _Grup([]))
        g.parcalar.append(p)
        if buyuk_mu[i]:
            g.buyuk = True
    # Yalnızca minik parçalardan oluşan gruplar kirdir; ancak bir satır bandının içinde duran tek nokta
    # (satır başındaki "." gibi) noktalamadır.
    for g in gruplar_harita.values():
        g.guncelle()
    gruplar = [g for g in gruplar_harita.values()
               if any(p.alan >= en_az_alan for p in g.parcalar)
               or (bant(g.my) >= 0 and sum(p.alan for p in g.parcalar) >= 0.5 * en_az_alan)]

    # --- 2) Satırlara ayır ---
    satirlar: list[list[_Grup]] = []
    onceki_my = float("-inf")
    for g in sorted((g for g in gruplar if g.buyuk), key=lambda g: g.my):
        if not satirlar or g.my - onceki_my > 0.6 * h:
            satirlar.append([])
        satirlar[-1].append(g)
        onceki_my = g.my
    # Bitişik yazıda aynı satırın kelimelerinin ortası inen/çıkan harflere göre oynar; dikeyde büyük ölçüde
    # örtüşen ardışık iki küme aynı satırdır (V3).
    i = 0
    while i < len(satirlar) - 1:
        a, b = satirlar[i], satirlar[i + 1]
        au, aa = min(g.y0 for g in a), max(g.y1 for g in a)
        bu, ba = min(g.y0 for g in b), max(g.y1 for g in b)
        if min(aa, ba) - max(au, bu) >= F32(0.5) * F32(min(aa - au, ba - bu)):
            a.extend(b)
            del satirlar[i + 1]
        else:
            i += 1
    bantlar = [(float(sorted(g.y0 for g in s)[len(s) // 2]), float(sorted(g.y1 for g in s)[len(s) // 2])) for s in satirlar]
    for g in gruplar:
        if g.buyuk:
            continue
        en_iyi, en_iyi_uzaklik = -1, float("inf")
        for k, (bu, ba) in enumerate(bantlar):
            ust = bu - 0.3 * h
            alt = ba + 0.45 * h
            d = ust - g.my if g.my < ust else (g.my - alt if g.my > alt else 0.0)
            if d < en_iyi_uzaklik:
                en_iyi_uzaklik, en_iyi = d, k
        if en_iyi >= 0 and en_iyi_uzaklik <= 0.8 * h:
            satirlar[en_iyi].append(g)
    for s in satirlar:
        s.sort(key=lambda g: g.mx)
    if os.environ.get("KALEM_TANI"):
        print("bulunan satırlar: " + ", ".join(f"{len(s)}@{int(sum(g.my for g in s) / len(s))}" for s in satirlar)
              + f" h={h}")

    # --- 3) Satırları metinle eşle (dinamik programlama) ---
    # Bitişik yazıda satırın parça sayısı harf sayısına değil kelime sayısına yakındır (V3).
    kelime_sayilari = [1 + sum(l) for l in kelime_baslari]
    bulunan_satir_sayisi = len(satirlar)
    eslesme = satir_esle([len(s) for s in satirlar], [len(b) for b in beklenenler], kelime_sayilari)

    # Mürekkep koyuluğu: yalnızca yazı parçalarının piksellerinden 15. yüzdelik (kablo, gölge ölçüyü bozmasın).
    yazi_maskesi = _yalnizca(harita, parcalar).reshape(-1)[::2]
    degerler = np.sort(n.v.reshape(-1)[::2][yazi_maskesi])
    mur = 0.2 if degerler.size == 0 else float(degerler[int(F32(degerler.size) * F32(0.15))])
    koyuluk = max(0.15, 1.0 - mur)

    # Bitişik satırlar için ilk geçiş: yazarın harf genişliklerini sayfadan öğren (V3).
    ogrenilen: dict = {}
    for _ in range(BITISIK_OGRENME_TURU):
        ilk = []
        for ji, beklenen in enumerate(beklenenler):
            si = eslesme[ji]
            if si < 0 or len(satirlar[si]) >= len(beklenen):
                continue
            r_ = bt.bol([_leke(g) for g in satirlar[si]], harita, beklenen, kelime_baslari[ji], kalinlik, ogrenilen)
            if r_ is not None:
                ilk.append((beklenen, r_))
        if ilk:
            ogrenilen = bt.genislikleri_ogren(ilk)

    tani = os.environ.get("KALEM_TANI")
    glifler: list[Glif] = []
    raporlar: list[SatirRaporu] = []
    olcumler: list[tuple[int, stl.SatirOlcumu]] = []
    for ji, beklenen in enumerate(beklenenler):
        si = eslesme[ji]
        if si < 0:
            raporlar.append(SatirRaporu(ji + 1, beklenen, 0, False, "Bu satır fotoğrafta bulunamadı."))
            continue
        satir = list(satirlar[si])
        ilk_sayi = len(satir)
        if tani:
            print(f"satır {ji + 1} '{beklenen}': " + ", ".join(
                f"[{g.x0}-{g.x1},{g.y0}-{g.y1} a={g.alan}{'' if g.buyuk else ' k'}]" for g in satir))
        if len(satir) < len(beklenen):
            # Parça harften az: harfler birbirine bağlı (bitişik yazı). Önce bitişik bölme, olmazsa eski onarım.
            b_ = _bitisik_bol(satir, beklenen, kelime_baslari[ji], harita, kalinlik, ogrenilen, tani)
            if b_ is not None:
                satir[:] = b_
            else:
                _onar(satir, len(beklenen), harita, h)
        else:
            _onar(satir, len(beklenen), harita, h)
        if len(satir) != len(beklenen):
            raporlar.append(SatirRaporu(ji + 1, beklenen, ilk_sayi, False,
                                        f"{len(beklenen)} harf bekleniyordu, {ilk_sayi} parça bulundu. "
                                        "Harfler birbirine değiyor olabilir."))
            continue
        # Taban çizgisi satır boyunca hafif eğik olabilir: tabana oturan harflerin alt uçlarına doğru uydurulur.
        taban_noktalari = [(satir[k].mx, float(satir[k].y1)) for k in range(len(satir)) if beklenen[k] in TABAN_HARFLERI]
        dogru = taban_dogrusu(taban_noktalari, h)
        yedek_taban = _ortanca([p[1] for p in taban_noktalari])
        if yedek_taban is None:
            yedek_taban = _ortanca([float(g.y1) for g in satir])

        def taban(x: float, dogru=dogru, yedek_taban=yedek_taban) -> float:
            # Kotlin Float: a + b·x
            return float(F32(dogru[0]) + F32(dogru[1]) * F32(x)) if dogru is not None else yedek_taban

        xler = [float(satir[k].boy) for k in range(len(satir)) if beklenen[k] in X_HARFLERI]
        yuksekler = [float(satir[k].boy) for k in range(len(satir)) if beklenen[k] in YUKSEK]
        xy = _ortanca(xler)
        if xy is None:
            yk = _ortanca(yuksekler)
            xy = float(F32(yk) * F32(0.62)) if yk is not None else float(F32(h) * F32(0.6))
        for k, g in enumerate(satir):
            # Tabana oturan harf kendi alt ucunu taban sayar (satırın iniş çıkışı harfe yapışmasın).
            tb = float(g.y1) if beklenen[k] in TABAN_HARFLERI else taban(g.mx)
            glif = _kes(g, beklenen[k], n, harita, tb, xy, koyuluk)
            if glif is not None:
                glif.konum = (ji, glif.konum[0], glif.konum[1])
                glifler.append(glif)
        raporlar.append(SatirRaporu(ji + 1, beklenen, ilk_sayi, True,
                                    "Düzeltilerek eşlendi." if ilk_sayi != len(beklenen) else ""))
        olcumler.append((ji, _satir_olc(satir, beklenen, kelime_baslari[ji], xy, len(xler) >= 3, dogru, taban, n.en)))
    if not any(r.basarili for r in raporlar):
        uyarilar.append("Hiçbir satır eşlenemedi. Harfler arasında boşluk bırakıp satırları ayrı yazdığından emin ol.")
    if kalinlik >= 12:
        uyarilar.append("Kalem çok kalın görünüyor; tükenmez ya da ince uçlu kalem daha iyi sonuç verir.")
    sonuc = AyristirmaSonucu(glifler, raporlar, egim, uyarilar,
                            stl.Olcum([o for _, o in olcumler], _satir_araliklari(olcumler)))
    sonuc.bulunan_satir_sayisi = bulunan_satir_sayisi  # yalnızca Python (kör test)
    return sonuc


def _leke(g: _Grup) -> bt.Leke:
    etiketler = list(dict.fromkeys(p.etiket for p in g.parcalar))
    return bt.Leke(etiketler, g.x0, g.y0, g.x1, g.y1)


def _bitisik_bol(satir: list[_Grup], beklenen: str, kelime_basi: list[bool], harita: EtiketHaritasi, kalinlik,
                 genislikler: dict, tani=None) -> list[_Grup] | None:
    """Bitişik satırı bitisik.bol ile harflere böler; her harf için eğik kesimli bir grup döner."""
    sonuc = bt.bol([_leke(g) for g in satir], harita, beklenen, kelime_basi, kalinlik, genislikler)
    if sonuc is None:
        return None
    if tani:
        print(f"bitişik '{beklenen}': eğik={sonuc.egik} xh={sonuc.xh} maliyet={sonuc.maliyet}")
    gruplar = []
    for d in sonuc.dilimler:
        parcalar: list[Bilesen] = []
        for k in range(d.ilk, d.son + 1):
            for p in satir[k].parcalar:
                if not any(p is q for q in parcalar):
                    parcalar.append(p)
        g = _Grup(parcalar)
        g.egik, g.y_ref, g.u0, g.u1 = sonuc.egik, sonuc.y_ref, d.u0, d.u1
        if d.pikseller is not None:
            g.ozel = np.unique(d.pikseller)
        g.giris, g.cikis = d.giris, d.cikis
        g.buyuk = True
        g.guncelle(harita)
        gruplar.append(g)
    return gruplar


def _satir_olc(satir: list[_Grup], beklenen: str, kelime_basi: list[bool], xy: float, xy_guvenilir: bool,
               dogru, taban, sayfa_eni: int) -> stl.SatirOlcumu:
    """Bir satırın yazma davranışı ölçümü (x yüksekliği cinsinden, Kotlin Float hesabıyla)."""
    xyf = F32(xy)
    harf: list[stl.HarfBoslugu] = []
    kelime: list[float] = []
    ayrik: list[float] = []
    # Kelime numarası ve uzunluğu: örnek sayfadaki tek harflik "kelimeler" arasındaki boşluk gerçek kelime
    # aralığı değildir (harfler kasten ayrı yazılır), ayrı tutulur.
    kelime_no = [0] * len(satir)
    for k in range(1, len(satir)):
        kelime_no[k] = kelime_no[k - 1] + (1 if (k < len(kelime_basi) and kelime_basi[k]) else 0)
    uzunluk: dict[int, int] = {}
    for x in kelime_no:
        uzunluk[x] = uzunluk.get(x, 0) + 1
    for k in range(1, len(satir)):
        b = float(F32(satir[k].x0 - satir[k - 1].x1 - 1) / xyf)
        if kelime_no[k] == kelime_no[k - 1]:
            harf.append(stl.HarfBoslugu(beklenen[k - 1], beklenen[k], b))
        elif uzunluk[kelime_no[k]] >= 2 and uzunluk[kelime_no[k - 1]] >= 2:
            kelime.append(b)
        else:
            ayrik.append(b)
    artiklar = [] if dogru is None else [
        float((F32(satir[k].y1) - F32(taban(satir[k].mx))) / xyf)
        for k in range(len(satir)) if beklenen[k] in TABAN_HARFLERI and beklenen[k] not in ".:!?"]
    egim_derece = None if dogru is None else float(F32(math.degrees(math.atan(float(dogru[1])))))
    return stl.SatirOlcumu(
        xy=float(xyf), xy_guvenilir=xy_guvenilir, taban_y=taban(float(F32(sayfa_eni) / F32(2))),
        sol_x=float(F32(satir[0].x0) / xyf), egim_derece=egim_derece, harf_bosluklari=harf,
        kelime_bosluklari=kelime, ayrik_bosluklar=ayrik, taban_artiklari=artiklar)


def _satir_araliklari(olcumler) -> list[float]:
    """Ardışık iki satırın taban çizgileri arasındaki uzaklık, x yüksekliği cinsinden."""
    l = []
    for i in range(1, len(olcumler)):
        ja, a = olcumler[i - 1]
        jb, b = olcumler[i]
        if jb != ja + 1:
            continue
        d = (F32(b.taban_y) - F32(a.taban_y)) / ((F32(a.xy) + F32(b.xy)) / F32(2))
        if d > F32(1):
            l.append(float(d))
    return l


def metin_parcalari(harita: EtiketHaritasi, m: np.ndarray, kalinlik: float) -> list[Bilesen]:
    """Mürekkep parçalarından yazıya ait olanları seçer:
    1. Çok küçük kırıntıları ve dev parçaları atar.
    2. Kalem izinden çok daha kalın dolu lekeleri (spiral delikleri, kablo, gölge) atar.
    3. Birbirine yakın parçaları kümeler ve en kalabalık kümeyi (yazı bloğunu) bırakır."""
    en, boy = harita.en, harita.boy
    en_az_alan = max(6.0, 0.6 * kalinlik * kalinlik)
    hepsi = harita.bilesenler
    adaylar = [b for b in hepsi if b.alan >= en_az_alan and b.en < en * 0.5 and b.boy < boy * 0.3]
    # Hafif basılmış nokta ve şapkalar enAzAlan'dan küçük olabilir; yazı bloğu bulunduktan sonra eklenir.
    minikler = [b for b in hepsi if 3 <= b.alan < en_az_alan]
    if len(adaylar) < 3:
        return adaylar
    # Kalınlık denetimi: (2r+1)² kutusu tamamen mürekkep olan pikseller "dolu" sayılır.
    rr = max(2, yuvarla(float(F32(kalinlik) * F32(1.3))))
    t = toplam_tablosu(m.astype(np.float64))
    tam = (2 * rr + 1) ** 2
    dolu_harita = np.zeros((boy, en), bool)
    if boy > 2 * rr and en > 2 * rr:
        ys = np.arange(rr, boy - rr)
        xs = np.arange(rr, en - rr)
        kutu = (t[ys + rr + 1][:, xs + rr + 1] - t[ys - rr][:, xs + rr + 1]
                - t[ys + rr + 1][:, xs - rr] + t[ys - rr][:, xs - rr])
        dolu_harita[rr: boy - rr, rr: en - rr] = kutu == tam
    dolu = np.bincount(harita.etiket[dolu_harita], minlength=len(hepsi) + 1)
    # Nokta, virgül, kısa kalın çizgi gibi küçük dolu işaretler yazıya aittir; yalnızca büyük lekeler elenir.
    ince = [b for b in adaylar if min(b.en, b.boy) <= 4 * kalinlik or dolu[b.etiket] <= 0.12 * b.alan]
    if len(ince) < 3:
        return ince
    h = _yazi_boyu(ince)
    # Yakınlık kümeleri: yatayda 3h, dikeyde 2.5h'den yakın parçalar aynı kümede.
    sirali = sorted(ince, key=lambda b: b.x0)
    uf = BirlesimBul(len(sirali))
    for i, a in enumerate(sirali):
        for j in range(i + 1, len(sirali)):
            b = sirali[j]
            if b.x0 - a.x1 > 3 * h:
                break
            if max(0, max(a.y0, b.y0) - min(a.y1, b.y1)) <= 2.5 * h:
                uf.birlestir(i, j)
    kumeler: dict[int, list[int]] = {}
    for i in range(len(sirali)):
        kumeler.setdefault(uf.bul(i), []).append(i)
    alt_s, ust_s = int(F32(0.4) * F32(h)), int(F32(2.5) * F32(h))

    def makul(k):  # yazı bloğu: makul boyda (h'nin 0.4–2.5 katı) en çok parçayı taşıyan küme
        return sum(1 for i in k if alt_s <= sirali[i].boy <= ust_s)

    kume_listesi = list(kumeler.values())
    en_iyi = max(kume_listesi, key=makul)
    # Satır aralığı geniş yazılmış sayfada her satır ayrı küme olabilir: bloğun üstünde/altında, onunla yatayda
    # örtüşen ve satıra benzeyen kümeler de bloğa katılır. Spiral delikleri gibi dikey diziler katılmaz.
    blok = list(en_iyi)
    kalan = [k for k in kume_listesi if k is not en_iyi]
    degisti = True
    while degisti:
        degisti = False
        b = [sirali[i] for i in blok]
        x0, x1 = min(p.x0 for p in b), max(p.x1 for p in b)
        y0, y1 = min(p.y0 for p in b), max(p.y1 for p in b)
        yeni_kalan = []
        for k in kalan:
            p = [sirali[i] for i in k]
            kx0, kx1 = min(q.x0 for q in p), max(q.x1 for q in p)
            ky0, ky1 = min(q.y0 for q in p), max(q.y1 for q in p)
            k_en, k_boy = kx1 - kx0 + 1, ky1 - ky0 + 1
            uygun = (makul(k) >= 3 and k_en >= 1.5 * k_boy
                     and min(x1, kx1) - max(x0, kx0) + 1 >= 0.3 * min(k_en, x1 - x0 + 1)
                     and max(0, max(y0, ky0) - min(y1, ky1)) <= 6 * h)
            if uygun:
                blok.extend(k)
                degisti = True
            else:
                yeni_kalan.append(k)
        kalan = yeni_kalan
    secili = [sirali[i] for i in blok]
    # Bloğun dışında kalan ama ona çok yakın tek tük parçalar (uzak nokta, kesme işareti) da eklenir.
    bx0 = min(p.x0 for p in secili) - h
    bx1 = max(p.x1 for p in secili) + h
    by0 = min(p.y0 for p in secili) - h
    by1 = max(p.y1 for p in secili) + h
    kume = set(blok)
    ekler = [sirali[i] for i in range(len(sirali)) if i not in kume]
    ekler = [p for p in ekler if p.x0 >= bx0 and p.x1 <= bx1 and p.y0 >= by0 and p.y1 <= by1
             and p.boy <= 2.5 * h and p.en <= 3 * h]
    minik_ek = [p for p in minikler if p.x0 >= bx0 and p.x1 <= bx1 and p.y0 >= by0 and p.y1 <= by1]
    return secili + ekler + minik_ek


def _yalnizca(harita: EtiketHaritasi, parcalar: list[Bilesen]) -> np.ndarray:
    secim = np.zeros(len(harita.alanlar) + 1, bool)
    secim[[p.etiket for p in parcalar]] = True
    secim[0] = False
    return secim[harita.etiket]


def taban_dogrusu(noktalar, h: float):
    """y = a + b·x doğrusu; en az 3 nokta, eğim sınırlı. Aykırı noktalar (0.25h'den uzak) bir kez atılır.
    Kotlin'deki gibi float32 hesaplanır (ortalama double toplamla), sonuç (a, b) float32 değerleridir."""
    def ortalama(d):
        t = 0.0
        for v in d:  # Kotlin average(): sıralı double toplam (Python sum() telafili toplar, kullanılmaz)
            t += float(v)
        return F32(t / len(d))

    def uydur(p):
        if len(p) < 3:
            return None
        mx = ortalama([x for x, _ in p])
        my = ortalama([y for _, y in p])
        sxx = F32(0)
        sxy = F32(0)
        for x, y in p:
            dx = F32(x) - mx
            sxx = sxx + dx * dx
            sxy = sxy + dx * (F32(y) - my)
        if sxx < F32(1):
            return None
        b = min(F32(0.08), max(F32(-0.08), sxy / sxx))
        return float(my - b * mx), float(b)

    ilk = uydur(noktalar)
    if ilk is None:
        return None
    a, b = F32(ilk[0]), F32(ilk[1])
    esik = F32(0.25) * F32(h)
    temiz = [(x, y) for x, y in noktalar if abs(F32(y) - (a + b * F32(x))) <= esik]
    return uydur(temiz) or ilk


def _yazi_boyu(p: list[Bilesen]) -> float:
    """Yazı boyu: parça boylarının ortancası, ama nokta ve şapka gibi küçük işaretler sayılmadan (alanı, parçaların
    dörtte üçünden büyük olanın onda birinden az olanlar). Bitişik yazıda parçaların çoğu noktadır (V3)."""
    if not p:
        return 4.0
    alanlar = sorted(b.alan for b in p)
    esik = F32(0.1) * F32(alanlar[(len(alanlar) * 3) // 4])
    boylar = sorted(b.boy for b in p if F32(b.alan) >= esik)
    if not boylar:
        return 4.0
    return max(4.0, float(boylar[len(boylar) // 2]))


def satir_esle(bulunan: list[int], beklenen: list[int], kelimeler: list[int] | None = None) -> list[int]:
    """Bulunan satır sayılarını beklenen satır uzunluklarına sıralı olarak eşler. Sonuç: beklenen -> bulunan (ya da -1)."""
    a, b = len(bulunan), len(beklenen)
    sonsuz = 1e300
    d = [[sonsuz] * (b + 1) for _ in range(a + 1)]
    geri = [[0] * (b + 1) for _ in range(a + 1)]
    d[0][0] = 0.0
    atla_bulunan = atla_beklenen = 1.2
    for i in range(a + 1):
        for j in range(b + 1):
            if i == 0 and j == 0:
                continue
            en, yol = sonsuz, 0
            if i > 0 and j > 0:
                e = float(beklenen[j - 1])
                fark = abs(bulunan[i - 1] - e) / max(1.0, e)
                if kelimeler is not None:
                    # Bitişik: her kelime (ve ayrı noktalama) bir parça; birkaç kopukluk olabilir.
                    k = float(kelimeler[j - 1])
                    if k <= bulunan[i - 1] < e:
                        fark = min(fark, 0.5 * (bulunan[i - 1] - k) / max(1.0, e))
                c = d[i - 1][j - 1] + min(2.5, fark * 3.0)
                if c < en:
                    en, yol = c, 1
            if i > 0 and d[i - 1][j] + atla_bulunan < en:
                en, yol = d[i - 1][j] + atla_bulunan, 2
            if j > 0 and d[i][j - 1] + atla_beklenen < en:
                en, yol = d[i][j - 1] + atla_beklenen, 3
            d[i][j] = en
            geri[i][j] = yol
    sonuc = [-1] * b
    i, j = a, b
    while i > 0 or j > 0:
        y = geri[i][j]
        if y == 1:
            sonuc[j - 1] = i - 1
            i -= 1
            j -= 1
        elif y == 2:
            i -= 1
        else:
            j -= 1
    return sonuc


def _onar(satir: list[_Grup], hedef: int, harita: EtiketHaritasi, h: float):
    """Parça sayısını beklenen harf sayısına yaklaştırır."""
    adim = 0
    while len(satir) != hedef and adim < 2 * abs(len(satir) - hedef) + 4:
        adim += 1
        if len(satir) > hedef:
            # En dar boşluklu komşuları birleştir.
            en_iyi, en_dar = -1, float("inf")
            for i in range(len(satir) - 1):
                bosluk = float(satir[i + 1].x0 - satir[i].x1)
                if bosluk < en_dar:
                    en_dar, en_iyi = bosluk, i
            if en_iyi < 0:
                return
            a = satir[en_iyi]
            b = satir.pop(en_iyi + 1)
            if a.kes_x0 != _EN_KUCUK or a.kes_x1 != _EN_BUYUK or b.kes_x0 != _EN_KUCUK or b.kes_x1 != _EN_BUYUK:
                a.kes_x0 = min(a.x0, b.x0)
                a.kes_x1 = max(a.x1, b.x1)
            for p in b.parcalar:
                if not any(p is q for q in a.parcalar):
                    a.parcalar.append(p)
            a.buyuk = a.buyuk or b.buyuk
            a.guncelle()
        else:
            # En geniş parçayı en ince yerinden böl.
            genislikler = sorted(g.en for g in satir if g.buyuk)
            if not genislikler:
                return
            ort = genislikler[len(genislikler) // 2]
            g = max(satir, key=lambda g: g.en)
            if g.en < 1.25 * ort or g.en < 0.5 * h:
                return
            secim = np.zeros(len(harita.alanlar) + 1, bool)
            secim[[p.etiket for p in g.parcalar]] = True
            secim[0] = False
            izd = secim[harita.etiket[g.y0: g.y1 + 1, g.x0: g.x1 + 1]].sum(axis=0)
            bas, son = int(F32(g.en) * F32(0.3)), int(F32(g.en) * F32(0.7))
            if son < bas:
                return
            kes = bas + int(np.argmin(izd[bas: son + 1]))
            if kes <= 0:
                return
            k = g.x0 + kes
            sol = _Grup(list(g.parcalar), max(g.kes_x0, g.x0), k)
            sag = _Grup(list(g.parcalar), k + 1, min(g.kes_x1, g.x1))
            sol.buyuk = sag.buyuk = True
            sol.guncelle()
            sag.guncelle()
            yer = next(i for i, x in enumerate(satir) if x is g)
            satir[yer] = sol
            satir.insert(yer + 1, sag)


def _kes(g: _Grup, c: str, n: GriGoruntu, harita: EtiketHaritasi, taban: float, xy: float, koyuluk: float):
    en, boy = n.en, n.boy
    # İçerideki mürekkep: grubun parçaları, kesme sınırları (ve bitişik yazıda eğik dilimi) içinde.
    # Bir piksel pay ile bakılır.
    wx0, wx1 = max(0, g.x0 - 4), min(en - 1, g.x1 + 4)
    wy0, wy1 = max(0, g.y0 - 4), min(boy - 1, g.y1 + 4)
    icinde = g.icerir(harita, wx0, wy0, wx1, wy1)
    xs = np.arange(wx0, wx1 + 1)
    # Gerçek mürekkep sınırları (Kotlin: [x0-1, x1+1] kutusunda).
    kutu = icinde.copy()
    kutu[:, xs < max(g.x0, g.kes_x0) - 1] = False
    kutu[:, xs > min(g.x1, g.kes_x1) + 1] = False
    ys_ = np.arange(wy0, wy1 + 1)
    kutu[(ys_ < g.y0 - 1) | (ys_ > g.y1 + 1), :] = False
    yy, xx = np.nonzero(kutu)
    if yy.size == 0:
        return None
    mx0, mx1 = int(xx.min()) + wx0, int(xx.max()) + wx0
    my0, my1 = int(yy.min()) + wy0, int(yy.max()) + wy0
    pay = 2
    gx0, gy0 = mx0 - pay, my0 - pay
    gen = mx1 - mx0 + 1 + 2 * pay
    gboy = my1 - my0 + 1 + 2 * pay
    # Kenar yumuşaklığı için bir piksel genişletilmiş maske.
    ic = np.zeros((gboy + 2, gen + 2), bool)  # glif kutusu + 1 piksel çerçeve
    for yy_ in range(gboy + 2):
        y = gy0 - 1 + yy_
        if y < wy0 or y > wy1:
            continue
        x_a, x_b = gx0 - 1, gx0 + gen  # dahil
        s_a, s_b = max(x_a, wx0), min(x_b, wx1)
        if s_a <= s_b:
            ic[yy_, s_a - x_a: s_b - x_a + 1] = icinde[y - wy0, s_a - wx0: s_b - wx0 + 1]
    yakin = np.zeros((gboy, gen), bool)
    for dy in range(3):
        for dx in range(3):
            yakin |= ic[dy: dy + gboy, dx: dx + gen]
    # Görüntü dışındaki pikseller boş kalır.
    gx = np.arange(gx0, gx0 + gen)
    gy = np.arange(gy0, gy0 + gboy)
    yakin &= ((gy >= 0) & (gy < boy))[:, None] & ((gx >= 0) & (gx < en))[None, :]
    deger = np.ones((gboy, gen), F32)
    ya, yb = max(0, gy0), min(boy, gy0 + gboy)
    xa, xb = max(0, gx0), min(en, gx0 + gen)
    deger[ya - gy0: yb - gy0, xa - gx0: xb - gx0] = n.v[ya:yb, xa:xb]
    a = np.clip((F32(1) - deger) / F32(koyuluk), 0, 1)
    alfa = np.where(yakin, np.floor(a * F32(255) + F32(0.5)), 0).astype(np.uint8)

    # Bağ yönü bu harfin kendi mürekkebinden (tek yandan, vuruş maskesiyle) yeniden ölçülür (K-30): bağ eğrisi iki
    # ucunda da kendi harfinin çizgisini sürdürsün. Ölçülemezse kesimdeki iki yanlı yön kalır.
    sutunlar = None

    def tek_yan(lx, ly):
        nonlocal sutunlar
        if sutunlar is None:
            from . import vurus as vr

            m = vr.maske(Glif(c, gen, gboy, alfa, taban - gy0, xy, 0)).reshape(gboy, gen)
            sutunlar = {}
            for x in range(gen):
                ys_ = np.nonzero(m[:, x])[0]
                if ys_.size:
                    sutunlar[x] = [int(v) for v in ys_]
        return bt._bag_yonu(sutunlar, lx, ly, xy)

    # Bağ koşusu bazen komşu harfin çizgisinden seçilir ve nokta bu harfin kutusunun dışına düşer: yok sayılır.
    def yerel(b):
        if b is None:
            return None
        lx, ly = b.x - F32(gx0), b.y - F32(gy0)
        tek = tek_yan(lx, ly)
        p = BagNoktasi(lx, ly, b.kalinlik, b.yon if np.isnan(tek) else tek)
        return p if 0 <= p.x < gen and 0 <= p.y < gboy else None

    gl = Glif(c, gen, gboy, alfa, taban - gy0, xy, 0, yerel(g.giris), yerel(g.cikis))
    gl.konum = (gx0, gy0)
    return gl
