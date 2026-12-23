"""Bitişik (el yazısı bağlı) satırı harflere böler (V3, docs/KARARLAR.md K-19; Kotlin: Bitisik.kt).

Girdi: bir satırın mürekkep lekeleri (her leke bir ya da birkaç birbirine değen parça; noktalar ve şapkalar
eklenmiş) ve o satırda yazan metin. Çıktı: metindeki her harf için hangi lekenin hangi diliminin o harf olduğu.

Yöntem (makine öğrenmesi yok):
1. Satırın yazı bandı (taban çizgisi, x yüksekliği) satır yoğunluğundan, yazı eğikliği (sağa yatıklık)
   dikey çizgileri en dik gösteren kaydırmadan bulunur. Kesimler bu eğiklikte yapılır.
2. Her lekede aday kesim yerleri: tek ve ince bir çizginin geçtiği sütunlar (harfleri bağlayan bağ çizgisi).
3. Harf başına beklenen genişlik: harfin göreli genişliği (açık yazı tiplerinin ortancası) × satırın ölçeği.
4. Dinamik programlama: lekeleri metindeki harflere sırayla dağıtır (bir leke birkaç harf, birkaç küçük leke
   tek harf olabilir); çok harfli lekede kesimleri, genişlik uyumu ve kesim inceliği toplamı en iyi olacak
   biçimde seçer. Kelime arası boşluklar metindeki boşluklarla uyuşmalıdır.

Kotlin'in Float hesabı float32 ile, Double hesabı float64 ile yapılır; döngü ve eşitlik bozma sırası aynidır
(ilk en küçük seçilir). Böylece kesim kararları Kotlin'inkiyle birebir aynidır (çapraz denetim). Lekenin
k harfe bölünmesi her k için ayrı hesaplanmaz: k harfin ilk k−1 adımı daha büyük k'lerle ortaktır, sonuç aynidır.
"""
from __future__ import annotations

import math

import numpy as np

from .banka import BagNoktasi
from .bilesen import EtiketHaritasi
from .bilesen import bul as _bilesen_bul

F32 = np.float32
_EKSI_SONSUZ = F32(-np.inf)
_ARTI_SONSUZ = F32(np.inf)

# Harflerin göreli ilerleme genişliği (küçük harf ortalaması = 1). 12 açık yazı tipinin ortancası.
GENISLIK: dict[str, np.float32] = {k: F32(v) for k, v in {
    'a': 1.10, 'b': 1.11, 'c': 0.98, 'ç': 0.98, 'd': 1.12, 'e': 0.96, 'f': 0.83, 'g': 1.06,
    'ğ': 1.05, 'h': 1.18, 'ı': 0.57, 'i': 0.56, 'j': 0.58, 'k': 1.07, 'l': 0.57, 'm': 1.70,
    'n': 1.18, 'o': 1.02, 'ö': 1.02, 'p': 1.10, 'r': 0.93, 's': 0.94, 'ş': 0.94, 't': 0.75,
    'u': 1.11, 'ü': 1.11, 'v': 1.01, 'y': 1.09, 'z': 1.04, 'A': 1.40, 'B': 1.49, 'C': 1.39,
    'Ç': 1.39, 'D': 1.64, 'E': 1.34, 'F': 1.28, 'G': 1.43, 'Ğ': 1.44, 'H': 1.53, 'I': 0.71,
    'İ': 0.71, 'J': 1.08, 'K': 1.41, 'L': 1.22, 'M': 1.98, 'N': 1.55, 'O': 1.44, 'Ö': 1.44,
    'P': 1.34, 'R': 1.48, 'S': 1.43, 'Ş': 1.43, 'T': 1.29, 'U': 1.40, 'Ü': 1.40, 'V': 1.41,
    'Y': 1.35, 'Z': 1.53, '0': 1.28, '1': 0.90, '2': 1.29, '3': 1.27, '4': 1.29, '5': 1.28,
    '6': 1.27, '7': 1.20, '8': 1.29, '9': 1.27, '.': 0.55, ',': 0.52, '!': 0.66, '?': 1.13,
    ':': 0.57, ';': 0.58, '\'': 0.36, '-': 1.05, '(': 0.94, ')': 0.93, 'q': 1.07, 'w': 1.52,
    'x': 1.04, 'Q': 1.55, 'W': 2.12, 'X': 1.48,
}.items()}

SONSUZ = F32(1e9)
ISARET_CEZASI = F32(1)
T_CIZGI_MALIYETI = F32(1)
UST_KESIM = F32(1)
# Üstünde ayrı nokta/şapka olan harfler (ı, l gibi işaretsizlerden ayırmak için).
UST_ISARETLI = "ijöüğİÖÜĞ"
ALT_ISARETLI = "çşÇŞ"
NOKTALAMA = ".,;:"
# Çıkıntılı (bandın üstüne uzanan) ve kuyruklu (altına inen) küçük harfler (K-28).
CIKINTILI = "bdfhklt"
KUYRUKLU = "gğjpqy"
# Bazı yazı tiplerinde f, z ve çengelli harfler de banttan aşağı iner: kuyrukları cezalandırılmaz.
KUYRUK_SERBEST = "fzçş"
UZANTI_CEZASI = F32(2)
UZANTI_PAYI = F32(0.45)
SIGMA = F32(0.45)
# Büyük harflerin süsü (baştaki uzun giriş çizgisi, kuyruk) yazı tipine göre çok değişir: genişliği gevşek tutulur.
SIGMA_BUYUK = F32(1.2)


def genislik(c: str) -> np.float32:
    return GENISLIK.get(c, F32(1))


class Leke:
    """Bir satır lekesi: etiketleri (sıralı, tekrarsız) ve sınır kutusu."""

    def __init__(self, etiketler, x0: int, y0: int, x1: int, y1: int):
        self.etiketler = list(etiketler)
        self.x0, self.y0, self.x1, self.y1 = int(x0), int(y0), int(x1), int(y1)


class Dilim:
    """Bir harfin kaynağı: [ilk]..[son] lekeleri, eğik koordinatta [u0, u1) dilimi (sınırsızsa ±sonsuz).
    genislik: dilimin eğik koordinattaki eni (piksel)."""

    def __init__(self, ilk: int, son: int, u0, u1, genislik_):
        self.ilk, self.son = ilk, son
        self.u0, self.u1 = F32(u0), F32(u1)
        self.genislik = F32(genislik_)
        # Bağlantıya göre yeniden dağıtılmış pikseller (y·en + x); None ise eğik dilim kuralı geçerli.
        self.pikseller: np.ndarray | None = None
        # Komşu harfle bağ çizgisinin kesildiği yer (V3): soldaki harften giriş, sağdakine çıkış.
        self.giris: BagNoktasi | None = None
        self.cikis: BagNoktasi | None = None


class Sonuc:
    """Bölme sonucu: eğik koordinat u = x − egik·(y_ref − y). olcek: bir genişlik biriminin piksel karşılığı."""

    def __init__(self, egik, y_ref, xh, dilimler: list[Dilim], maliyet, olcek):
        self.egik, self.y_ref, self.xh = F32(egik), F32(y_ref), F32(xh)
        self.dilimler = dilimler
        self.maliyet, self.olcek = F32(maliyet), F32(olcek)


class _Profil:
    __slots__ = ("u0", "sayi", "kosu", "ust", "alt", "ince", "cikinti", "kuyruk")

    def __init__(self, u0, sayi, kosu, ust, alt, ince):
        self.u0, self.sayi, self.kosu, self.ust, self.alt, self.ince = u0, sayi, kosu, ust, alt, ince
        # Önek toplamları: sütunlarda yazı bandının çok üstündeki (çıkıntı) ve çok altındaki (kuyruk) mürekkep.
        self.cikinti = np.zeros(len(sayi) + 1, np.int64)
        self.kuyruk = np.zeros(len(sayi) + 1, np.int64)

    @property
    def genislik(self) -> int:
        return len(self.sayi)


def _yuvarla(v: np.ndarray) -> np.ndarray:
    """Kotlin Float.roundToInt (Math.round): floor(x + 0.5), float64'te kesin."""
    return np.floor(v.astype(np.float64) + 0.5).astype(np.int64)


def _ln(v):
    """Kotlin ln(Float): double logaritma, Float'a çevrilir."""
    return np.log(np.asarray(v, np.float64)).astype(F32)


def bol(lekeler: list[Leke], harita: EtiketHaritasi, beklenen: str, kelime_basi: list[bool], kalinlik,
        genislikler: dict | None = None) -> Sonuc | None:
    """genislikler: bu yazarın sayfadan öğrenilmiş harf genişlikleri (birim). Verilmeyen harfler için açık yazı
    tiplerinin ortancası kullanılır."""
    genislikler = genislikler or {}

    def gen(c: str) -> np.float32:
        v = genislikler.get(c)
        return F32(v) if v is not None else genislik(c)

    if not lekeler or not beklenen:
        return None
    en = harita.en
    kalinlik = F32(kalinlik)
    # --- Satırın mürekkep pikselleri (her leke için satır satır, Kotlin'deki sırayla) ---
    xp, yp, sp = [], [], []
    for li, l in enumerate(lekeler):
        bolge = harita.etiket[l.y0: l.y1 + 1, l.x0: l.x1 + 1]
        yy, xx = np.nonzero(np.isin(bolge, np.asarray(l.etiketler, np.int64)))
        xp.append(xx + l.x0)
        yp.append(yy + l.y0)
        sp.append(np.full(yy.size, li, np.int64))
    xs = np.concatenate(xp).astype(np.int64)
    ys = np.concatenate(yp).astype(np.int64)
    sahip = np.concatenate(sp)
    if xs.size < 10:
        return None
    y_min, y_max = int(ys.min()), int(ys.max())
    # --- Yazı bandı: satır yoğunluğunun çekirdeği ---
    satir_say = np.bincount(ys - y_min, minlength=y_max - y_min + 1)
    ns = satir_say.size
    yumusak = np.zeros(ns, F32)
    for i in range(ns):
        t, n = 0, 0
        for d in range(-2, 3):
            j = i + d
            if 0 <= j < ns:
                t += int(satir_say[j])
                n += 1
        yumusak[i] = F32(t) / F32(n)
    tepe = int(np.argmax(yumusak))
    esik = F32(0.4) * yumusak[tepe]
    bas = tepe
    while bas > 0 and yumusak[bas - 1] >= esik:
        bas -= 1
    son = tepe
    while son < ns - 1 and yumusak[son + 1] >= esik:
        son += 1
    y_ust = F32(y_min + bas)
    y_taban = F32(y_min + son)
    xh = max(F32(4), F32(y_taban - y_ust))

    # --- Eğiklik: dikey çizgileri en uzun ve kesintisiz gösteren kaydırma ---
    xs32 = xs.astype(F32)
    ys32 = ys.astype(F32)
    en_iyi_s, en_iyi_puan = F32(0), -1.0
    s = F32(-0.3)
    while s <= F32(0.81):
        puan = _diklik_puani(xs32, ys32, ys, s, y_taban)
        if puan > en_iyi_puan:
            en_iyi_puan, en_iyi_s = puan, s
        s = F32(s + F32(0.05))
    egik = en_iyi_s
    U = _yuvarla(xs32 - egik * (y_taban - ys32))  # her pikselin eğik sütunu

    # --- Leke profilleri (eğik koordinatta sütunlar) ---
    profiller: list[_Profil] = []
    for li in range(len(lekeler)):
        sec = sahip == li
        uu = U[sec]
        yy = ys[sec]
        a = int(uu.min())
        w = int(uu.max()) - a + 1
        c = uu - a
        sira = np.lexsort((yy, c))
        cs, ys_s = c[sira], yy[sira]
        sayi = np.bincount(c, minlength=w).astype(np.int64)
        ust = np.zeros(w, np.int64)
        alt = np.zeros(w, np.int64)
        kosu = np.zeros(w, np.int64)
        dolu = sayi > 0
        ilk = np.searchsorted(cs, np.arange(w), "left")
        son_ = np.searchsorted(cs, np.arange(w), "right") - 1
        ust[dolu] = ys_s[ilk[dolu]]
        alt[dolu] = ys_s[son_[dolu]]
        ayni = np.zeros(cs.size, bool)
        ayni[1:] = cs[1:] == cs[:-1]
        bosluk = np.zeros(cs.size, bool)
        bosluk[1:] = (ys_s[1:] - ys_s[:-1]) > 1
        kosu[dolu] = 1
        np.add.at(kosu, cs[ayni & bosluk], 1)
        # Bandın üst kenarındaki ince yatay koşular (t çizgisi) ayrıca sayılır.
        ince = np.zeros(w, np.int64)
        if cs.size:
            bas = np.nonzero(~ayni | bosluk)[0]
            bitis = np.append(bas[1:], cs.size) - 1
            boy = ys_s[bitis] - ys_s[bas] + 1
            orta = (ys_s[bitis] + ys_s[bas]).astype(F32) / F32(2)
            ince_sinir = F32(1.5) * max(F32(1), kalinlik)
            uygun = (boy.astype(F32) <= ince_sinir) & (orta >= y_ust - F32(0.25) * xh) & (orta <= y_ust + F32(0.35) * xh)
            np.add.at(ince, cs[bas[uygun]], 1)
        profiller.append(_Profil(a, sayi, kosu, ust, alt, ince))

    # --- Çıkıntı ve kuyruk (b, d, h, k, l, t'nin üst uzantısı; g, j, p, y'nin alt kuyruğu) ---
    # Ayrı küçük parçalar (nokta, şapka, ayrı çekilmiş t çizgisi) sayılmaz; yalnızca harfin kendi gövdesi.
    _bl = harita.bilesenler
    alan_d = np.array([0] + [b.alan for b in _bl], np.int64)
    boy_d = np.array([0] + [b.boy for b in _bl], np.int64)
    ust_sinir = y_ust - UZANTI_PAYI * xh
    alt_sinir = y_taban + UZANTI_PAYI * xh
    for li, l in enumerate(lekeler):
        p = profiller[li]
        toplam = sum(_bl[e - 1].alan for e in l.etiketler if 1 <= e <= len(_bl))
        sec = sahip == li
        et = harita.etiket[ys[sec], xs[sec]]
        kucuk = (alan_d[et].astype(F32) <= F32(0.15) * F32(toplam)) & (boy_d[et].astype(F32) <= F32(0.6) * xh)
        cc = U[sec] - p.u0
        yy = ys32[sec]
        ust_m = ~kucuk & (yy < ust_sinir)
        alt_m = ~kucuk & ~(yy < ust_sinir) & (yy > alt_sinir)
        p.cikinti[1:] = np.cumsum(np.bincount(cc[ust_m], minlength=p.genislik))
        p.kuyruk[1:] = np.cumsum(np.bincount(cc[alt_m], minlength=p.genislik))

    # --- İşaretler: i/j noktası, ö/ü noktaları, ğ şapkası (yazı bandının üstünde), ç/ş çengeli (altında) ---
    # Harfin üstündeki/altındaki küçük ayrı parçalar, o harfin yerini gösteren güçlü ipuçlarıdır.
    bilesenler = harita.bilesenler
    isaretler = []
    for li, l in enumerate(lekeler):
        parcalar = [bilesenler[e - 1] for e in l.etiketler if 1 <= e <= len(bilesenler)]
        toplam = sum(b.alan for b in parcalar)
        ust_l, alt_l = [], []
        for b in parcalar:
            if F32(b.alan) > F32(0.15) * F32(toplam) or F32(b.boy) > F32(0.6) * xh:
                continue
            bmx = F32(b.x0 + b.x1) / F32(2)
            bmy = F32(b.y0 + b.y1) / F32(2)
            uu = bmx - egik * (y_taban - bmy) - F32(profiller[li].u0)
            if F32(b.y1) < y_ust + F32(0.2) * xh:
                ust_l.append(uu)
            elif F32(b.y0) > y_taban - F32(0.1) * xh:
                alt_l.append(uu)
        isaretler.append((np.array(ust_l, F32), np.array(alt_l, F32)))

    # --- Ölçek: piksel / göreli genişlik birimi ---
    toplam_en = F32(sum(p.genislik for p in profiller))
    tb = 0.0
    for c in beklenen:  # Kotlin sumOf { toDouble() }: sıralı double toplam (sum() telafili toplar, kullanılmaz)
        tb += float(gen(c))
    P = toplam_en / F32(tb)

    def genislik_maliyeti(w, birim, c):
        """w sayı ya da dizi (float32); c harfin kendisi (büyük harfte genişlik gevşek)."""
        e = max(F32(1), P * birim)
        # Nokta ve virgülün eni kalem kalınlığına bağlıdır, yazı tipine göre çok değişir: o da gevşek tutulur.
        d = _ln(np.maximum(F32(1), w) / e) / (SIGMA_BUYUK if (c.isupper() or c in NOKTALAMA) else SIGMA)
        return d * d

    # Kesim maliyeti: c sütununda kesmek ne kadar kötü (0 = bağ çizgisinin ince tek geçişi).
    def kesim_maliyetleri(p: _Profil) -> np.ndarray:
        w = p.genislik
        m = F32(0.6) * p.sayi.astype(F32) / max(F32(1), kalinlik)
        # t çizgisi (çoğu zaman iki harfin üstünden geçer) kesilebilir: ek koşu sayılırken ucuzdur.
        inc_ek = np.minimum(p.ince, p.kosu - 1)
        ek = F32(2.5) * (p.kosu - 1 - inc_ek).astype(F32) + T_CIZGI_MALIYETI * inc_ek.astype(F32)
        m = np.where(p.kosu > 1, m + ek, m)
        orta = (p.ust + p.alt).astype(F32) / F32(2)
        disari = (orta < y_ust - F32(0.25) * xh) | (orta > y_taban + F32(0.25) * xh)
        m = np.where(disari, m + F32(1.5), m)
        # Bandın üst çeyreğindeki tek ince koşu çoğu zaman bir harfin üst kavisidir (c, e, a'nın tepesi), bağ değil.
        ust_kavis = ~disari & (p.kosu == 1) & (orta < y_ust + F32(0.25) * xh)
        m = np.where(ust_kavis, m + UST_KESIM, m)
        m = np.where(p.sayi == 0, F32(0), m).astype(F32)
        if w > 0:
            m[0] = F32(0)
        return m

    # Aday kesim sütunları: ince tek geçişlerin yerel en küçükleri + düzenli aralıklı yedekler.
    adaylar = []
    pencere = max(2, int(math.floor(float(F32(0.12) * xh) + 0.5)))
    adim = max(2, int(math.floor(float(F32(0.25) * xh) + 0.5)))
    for p in profiller:
        w = p.genislik
        maliyet = kesim_maliyetleri(p)
        kume = set()
        for c in range(1, w):
            esik_c = maliyet[c] - F32(1e-4)
            yerel = True
            for d in range(-pencere, pencere + 1):
                j = c + d
                if 1 <= j < w and j != c and maliyet[j] < esik_c:
                    yerel = False
                    break
            if yerel and maliyet[c] < F32(2.5):
                kume.add(c)
        c = adim
        while c < w:
            kume.add(c)
            c += adim
        adaylar.append((np.array(sorted(kume), np.int64), maliyet))

    # Kelime numarası: harf j hangi kelimede.
    H = len(beklenen)
    kelime = [0] * H
    for j in range(1, H):
        kelime[j] = kelime[j - 1] + (1 if (j < len(kelime_basi) and kelime_basi[j]) else 0)

    # Leke başına ortak tablolar: konumlar, dilim enleri, işaret sayıları.
    class _Tablo:
        pass

    tablolar: dict[int, _Tablo] = {}

    def tablo(li: int) -> _Tablo:
        t = tablolar.get(li)
        if t is not None:
            return t
        p = profiller[li]
        ad, km = adaylar[li]
        kon = np.concatenate([[0], ad, [p.genislik]]).astype(np.int64)
        t = _Tablo()
        t.kon = kon
        t.n = kon.size
        t.w = (kon[None, :] - kon[:, None]).astype(F32)  # [a, b] = kon[b] − kon[a]
        t.km = km[np.minimum(kon, p.genislik - 1)]  # son konum (bitiş) için kullanılmaz
        ust, alt = isaretler[li]
        sa = kon.astype(F32) - F32(0.5)

        def say(liste):
            if liste.size == 0:
                return np.zeros((t.n, t.n), np.int64)
            ge = liste[None, :] >= sa[:, None]  # [a, m]
            lt = liste[None, :] < sa[:, None]  # [b, m]
            return (ge[:, None, :] & lt[None, :, :]).sum(-1)

        t.u = say(ust)
        t.l = say(alt)
        cik = p.cikinti[kon]
        kuy = p.kuyruk[kon]
        t.ci = (cik[None, :] - cik[:, None]).astype(F32) / uzanti_olcek  # [a, b]
        t.ku = (kuy[None, :] - kuy[:, None]).astype(F32) / uzanti_olcek
        tablolar[li] = t
        return t

    def isaret_maliyeti(t: _Tablo, c: str) -> np.ndarray:
        ust_bek = c in UST_ISARETLI
        alt_bek = c in ALT_ISARETLI
        m = np.zeros(t.u.shape, np.int64)
        m += (t.u == 0) if ust_bek else t.u
        # Nokta ve virgül tabanda duran küçük ayrı parçadır: alt işaret gibi görünür, cezalandırılmaz.
        if alt_bek:
            m += t.l == 0
        elif c not in NOKTALAMA:
            m += t.l
        return (m * ISARET_CEZASI).astype(F32)

    # Uzantı uyumu: çıkıntılı harfin diliminde çıkıntı, çıkıntısız harfinkinde çıkıntı olmamalı (kuyruk da öyle).
    uzanti_olcek = max(F32(1), kalinlik) * xh * F32(0.5)

    def uzanti_maliyeti(t: _Tablo, c: str) -> np.ndarray:
        if UZANTI_CEZASI <= F32(0) or not c.islower():
            return np.zeros(t.u.shape, F32)
        if c in CIKINTILI:
            m = np.where(t.ci < F32(0.15), UZANTI_CEZASI, F32(0)).astype(F32)
        else:
            m = (UZANTI_CEZASI * np.minimum(F32(1), t.ci)).astype(F32)
        if c in KUYRUKLU:
            m = m + np.where(t.ku < F32(0.15), UZANTI_CEZASI, F32(0)).astype(F32)
        elif c not in KUYRUK_SERBEST:
            m = m + (UZANTI_CEZASI * np.minimum(F32(1), t.ku)).astype(F32)
        return m.astype(F32)

    def ic_bol_hepsi(li: int, j: int, kmax: int) -> list:
        """Lekenin j..j+k−1 harflerine bölünmesi, k = 1..kmax: her k için (maliyet, kesimler)."""
        p = profiller[li]
        sonuc = [(genislik_maliyeti(F32(p.genislik), gen(beklenen[j]), beklenen[j]), np.zeros(0, np.int64))]
        if kmax < 2:
            return sonuc
        t_ = tablo(li)
        n = t_.n
        F = np.full((kmax + 1, n), SONSUZ, F32)
        G = np.full((kmax + 1, n), -1, np.int64)
        F[0, 0] = F32(0)
        ust_ucgen = np.triu(np.ones((n, n), bool), 1)
        son_degil = np.ones(n, bool)
        son_degil[n - 1] = False
        for k in range(2, kmax + 1):
            # Ortak adım: t = k−2 → k−1 (son olmayan harf), ardından bu k için son harf.
            t = k - 2
            birim = gen(beklenen[j + t])
            e = P * birim
            aktif = F[t] < SONSUZ
            ust_sinir = (F32(4.5) if beklenen[j + t].isupper() else F32(3.2)) * e
            gecerli = ust_ucgen & (t_.w <= ust_sinir) & ~(t_.w < F32(0.25) * e) & aktif[:, None] & son_degil[None, :]
            if gecerli.any():
                c = F[t][:, None] + genislik_maliyeti(t_.w, birim, beklenen[j + t])
                c = c + t_.km[None, :]
                c = c + isaret_maliyeti(t_, beklenen[j + t])
                c = c + uzanti_maliyeti(t_, beklenen[j + t])
                c = np.where(gecerli, c, _ARTI_SONSUZ)
                a_en = np.argmin(c, axis=0)  # ilk en küçük: Kotlin'de a artan sırada, sıkı "<"
                c_en = c[a_en, np.arange(n)]
                yeni = c_en < F[t + 1]
                F[t + 1] = np.where(yeni, c_en, F[t + 1])
                G[t + 1] = np.where(yeni, a_en, G[t + 1])
            # Son harf: t = k−1, yalnızca bitişe (b = n−1).
            t = k - 1
            birim = gen(beklenen[j + t])
            e = P * birim
            w_son = t_.w[:, n - 1]
            ust_sinir = (F32(4.5) if beklenen[j + t].isupper() else F32(3.2)) * e
            gecerli = (np.arange(n) < n - 1) & (F[t] < SONSUZ) & (w_son <= ust_sinir) & ~(w_son < F32(0.25) * e)
            en_iyi, en_a = SONSUZ, -1
            if gecerli.any():
                cs = F[t] + genislik_maliyeti(w_son, birim, beklenen[j + t])
                cs = cs + F32(0)
                cs = cs + isaret_maliyeti(t_, beklenen[j + t])[:, n - 1]
                cs = cs + uzanti_maliyeti(t_, beklenen[j + t])[:, n - 1]
                cs = np.where(gecerli, cs, _ARTI_SONSUZ)
                a = int(np.argmin(cs))
                if cs[a] < SONSUZ:
                    en_iyi, en_a = cs[a], a
            if en_a < 0:
                sonuc.append((SONSUZ, np.zeros(0, np.int64)))
                continue
            kesimler = np.zeros(k - 1, np.int64)
            a = en_a
            kesimler[k - 2] = t_.kon[a]
            b = a
            for tt in range(k - 1, 1, -1):
                a = int(G[tt][b])
                kesimler[tt - 2] = t_.kon[a]
                b = a
            sonuc.append((F32(en_iyi), kesimler))
        return sonuc

    # --- Satır düzeyinde dağıtım ---
    L = len(lekeler)
    D = np.full((L + 1, H + 1), SONSUZ, F32)
    geri: list[list] = [[None] * (H + 1) for _ in range(L + 1)]
    D[0, 0] = F32(0)
    # Beklenen konum: harf j'nin satırdaki göreli yeri ile lekenin yeri yakın olmalı (arama bandı).
    birikim = [F32(0)] * (H + 1)
    for j in range(H):
        birikim[j + 1] = F32(birikim[j] + gen(beklenen[j]))
    leke_birikim = [F32(0)] * (L + 1)
    for i in range(L):
        leke_birikim[i + 1] = F32(leke_birikim[i] + F32(profiller[i].genislik))
    P1 = max(F32(1), P)

    def bantta(i: int, j: int) -> bool:
        beklenen_j = leke_birikim[i] / P1
        return abs(beklenen_j - birikim[j]) <= F32(8) + F32(0.15) * birikim[j]

    def ara_bosluk(q: int) -> np.float32:
        return F32(profiller[q].u0 - (profiller[q - 1].u0 + profiller[q - 1].genislik))

    xh15 = F32(0.15) * xh
    xh9 = F32(0.9) * xh

    def bosluk_maliyeti(i: int, j: int) -> np.float32:
        # i. leke j. harfle başlıyor; önceki lekeyle arasındaki boşluk.
        if i == 0 or j == 0:
            return F32(0)
        b = ara_bosluk(i)
        if kelime[j] != kelime[j - 1]:
            return F32(F32(2) * (xh15 - b) / xh15 + F32(1)) if b < xh15 else F32(0)
        return min(F32(3), F32((b - xh9) / xh9)) if b > xh9 else F32(0)

    for i in range(L):
        for j in range(H + 1):
            d = D[i, j]
            if d >= SONSUZ:
                continue
            # Leke atla (kir): pahalı.
            if d + F32(5) < D[i + 1, j]:
                D[i + 1, j] = d + F32(5)
                geri[i + 1][j] = (i, j, 0, None)
            if j == H or not bantta(i, j):
                continue
            bm = bosluk_maliyeti(i, j)
            # Bir leke → k harf (ayni kelimede).
            kmax = 0
            k = 1
            while j + k <= H and k <= 14:
                if k > 1 and kelime[j + k - 1] != kelime[j]:
                    break
                kmax = k
                k += 1
            for k, (c, kes) in enumerate(ic_bol_hepsi(i, j, kmax), start=1):
                t = d + bm + c
                if t < D[i + 1, j + k]:
                    D[i + 1, j + k] = t
                    geri[i + 1][j + k] = (i, j, 1, kes)
            # m leke → tek harf (kopuk yazılmış harf).
            for m in (2, 3):
                if i + m > L:
                    break
                a, b = profiller[i], profiller[i + m - 1]
                w = F32(b.u0 + b.genislik - a.u0)
                ara = F32(0)
                for q in range(i + 1, i + m):
                    ara = max(ara, ara_bosluk(q))
                if ara > F32(0.6) * xh:
                    break
                t = d + bm + genislik_maliyeti(w, gen(beklenen[j]), beklenen[j]) + F32(1) * F32(m - 1)
                if t < D[i + m, j + 1]:
                    D[i + m, j + 1] = t
                    geri[i + m][j + 1] = (i, j, 2, None)
    if D[L, H] >= SONSUZ:
        return None
    # --- Geri izleme ---
    dilimler: list[Dilim] = []
    i, j = L, H
    while i > 0 or j > 0:
        g = geri[i][j]
        if g is None:
            return None
        gi, gj, tur, kes = g
        if tur == 1:
            p = profiller[gi]
            sinirlar = [_EKSI_SONSUZ] + [F32(p.u0 + int(c)) - F32(0.5) for c in kes] + [_ARTI_SONSUZ]
            parca = []
            for t in range(len(sinirlar) - 1):
                a = max(sinirlar[t], F32(p.u0) - F32(0.5))
                b = min(sinirlar[t + 1], F32(p.u0 + p.genislik) - F32(0.5))
                parca.append(Dilim(gi, gi, sinirlar[t], sinirlar[t + 1], b - a))
            if len(parca) > 1:
                _baglantiyla_dagit(parca, gi, xs, ys, sahip, egik, y_taban, y_ust, xh, en)
            dilimler[0:0] = parca
        elif tur == 2:
            a, b = profiller[gi], profiller[i - 1]
            dilimler.insert(0, Dilim(gi, i - 1, _EKSI_SONSUZ, _ARTI_SONSUZ, F32(b.u0 + b.genislik - a.u0)))
        i, j = gi, gj
    if len(dilimler) != H:
        return None
    return Sonuc(egik, y_taban, xh, dilimler, D[L, H], P)



def _bag_yonu(sutunlar, bx, by, xh):
    """Bağ çizgisinin yönü (1.3), radyan; sağa doğru yükselen artı. Kesim noktasından iki yana sütun sütun,
    her sütunda bir öncekine en yakın koşunun ortasını izler; en küçük kareler eğimi (Kotlin ile aynı hesap)."""
    xh = F32(xh)
    w = max(3, math.floor(float(F32(0.3) * xh) + 0.5))
    x0 = math.floor(float(bx) + 0.5)
    esik = max(F32(2), F32(0.15) * xh)
    nx, ny = [], []
    for yon in (-1, 1):
        onceki = F32(by)
        for d in range(w + 1):
            if yon == 1 and d == 0:
                continue
            x = x0 + yon * d
            l = sutunlar.get(x)
            if l is None:
                break
            en_iyi, en_iyi_uzak = None, None
            bas = 0
            for k in range(1, len(l) + 1):
                if k == len(l) or l[k] - l[k - 1] > 1:
                    orta = F32(l[bas] + l[k - 1]) / F32(2)
                    uzak = abs(orta - onceki)
                    if en_iyi_uzak is None or uzak < en_iyi_uzak:
                        en_iyi_uzak, en_iyi = uzak, orta
                    bas = k
            if en_iyi is None or en_iyi_uzak > esik:
                break
            nx.append(x)
            ny.append(en_iyi)
            onceki = en_iyi
    if len(nx) < 4:
        return F32(np.nan)
    n = float(len(nx))
    sx = sy = sxx = sxy = 0.0
    for x, y in zip(nx, ny):
        x, y = float(x), float(y)
        sx += x; sy += y; sxx += x * x; sxy += x * y
    payda = n * sxx - sx * sx
    if payda <= 0.0:
        return F32(np.nan)
    egim = (n * sxy - sx * sy) / payda
    return F32(math.atan(-egim))

def _baglantiyla_dagit(parca: list[Dilim], li: int, xs, ys, sahip, egik, y_taban, y_ust, xh, en: int):
    """Eğik dikey kesim, bir harfin kuyruğunu ya da süsünü (büyük harfin altından uzanan kavisi, g'nin halkası)
    komşu harfe verebilir. Bunu düzeltmek için her kesim yerindeki bağ çizgisi (o sütunda orta banda en yakın,
    en kısa mürekkep koşusu) silinir, kalan mürekkep bağlı parçalara ayrılır; pikselleri en az %80'i tek bir
    dilimde olan parça tümüyle o dilime verilir. Ötekiler (iki harfe birden bağlı kalanlar) eğik kesimle bölünür."""
    idx = np.flatnonzero(sahip == li)
    if idx.size == 0:
        return
    px, py = xs[idx], ys[idx]
    x0, x1 = int(px.min()), int(px.max())
    y0, y1 = int(py.min()), int(py.max())
    w, h = x1 - x0 + 1, y1 - y0 + 1
    u = px.astype(F32) - egik * (y_taban - py.astype(F32))
    # Dilim numarası: u, [u0, u1) aralığına düşen dilim (dilimler bitişik ve tüm ekseni kaplar).
    ic_sinirlar = np.array([d.u0 for d in parca[1:]], F32)
    dilimi = np.searchsorted(ic_sinirlar, u, "right")
    # Bağ yönü için: x sütunu -> o sütundaki mürekkebin y'leri (sıralı).
    sutunlar: dict[int, list[int]] = {}
    for xx, yy in zip(px.tolist(), py.tolist()):
        sutunlar.setdefault(xx, []).append(yy)
    for l in sutunlar.values():
        l.sort()
    # Kesim yerlerindeki bağ koşularını sil.
    silindi = np.zeros(idx.size, bool)
    bant_ust = y_ust - F32(0.25) * xh
    bant_alt = y_taban + F32(0.25) * xh
    xh1 = max(F32(1), xh)
    xh01 = max(F32(1), F32(0.1) * xh)
    for t in range(1, len(parca)):
        c = parca[t].u0
        # c sütunundaki koşular: u değeri c'ye 1 pikselden yakın pikseller, y'ye göre.
        sutun = np.flatnonzero(np.abs(u - c) <= F32(1))
        if sutun.size == 0:
            continue
        sutun = sutun[np.argsort(py[sutun], kind="stable")]
        sy = py[sutun]
        yeni = np.ones(sutun.size, bool)
        yeni[1:] = (sy[1:] - sy[:-1]) > 1
        baslar = np.flatnonzero(yeni)
        sonlar = np.append(baslar[1:], sutun.size)
        en_iyi, en_iyi_puan = None, None
        for a, b in zip(baslar, sonlar):
            r = sutun[a:b]
            orta = F32(int(py[r].sum())) / F32(r.size)
            disari = bant_ust - orta if orta < bant_ust else (orta - bant_alt if orta > bant_alt else F32(0))
            puan = disari / xh1 * F32(4) + F32(r.size) / xh01
            if en_iyi_puan is None or puan < en_iyi_puan:
                en_iyi_puan, en_iyi = puan, r
        bag = en_iyi
        silindi[bag] = True
        # Bağın ortası iki harfin birleşme noktasıdır: soldakinin çıkışı, sağdakinin girişi.
        bx = F32(int(px[bag].sum())) / F32(bag.size)
        by = F32(int(py[bag].sum())) / F32(bag.size)
        nokta = BagNoktasi(bx, by, min(F32(bag.size), F32(0.25) * xh), _bag_yonu(sutunlar, bx, by, xh))
        parca[t - 1].cikis = nokta
        parca[t].giris = nokta
    # Kalan mürekkebin bağlı parçaları (8-komşuluk, özgün x,y düzleminde). Parça numaraları sonucu etkilemez.
    maske = np.zeros((h, w), bool)
    kalan = ~silindi
    maske[py[kalan] - y0, px[kalan] - x0] = True
    etiket = _bilesen_bul(maske).etiket
    parca_no = np.where(kalan, etiket[py - y0, px - x0].astype(np.int64) - 1, -1)
    T = len(parca)
    sayi = int(parca_no.max()) + 1 if parca_no.size else 0
    dagilim = np.zeros((max(sayi, 1), T), np.int64)
    np.add.at(dagilim, (parca_no[kalan], dilimi[kalan]), 1)
    toplam = dagilim.sum(1)
    en_cok = np.argmax(dagilim, axis=1)  # ilk en büyük
    tek = dagilim[np.arange(dagilim.shape[0]), en_cok].astype(F32) >= F32(0.8) * toplam.astype(F32)
    hedef = dilimi.copy()
    var = parca_no >= 0
    pn = parca_no[var]
    hedef[var] = np.where(tek[pn], en_cok[pn], dilimi[var])
    piksel = py * en + px
    for t, d in enumerate(parca):
        d.pikseller = piksel[hedef == t].astype(np.int64)


def genislikleri_ogren(sonuclar: list[tuple[str, Sonuc]], en_az: int = 2) -> dict[str, np.float32]:
    """İlk geçişte bölünmüş satırlardan yazarın harf genişliklerini öğrenir: her harf için genişlik/ölçek
    ortancası (en az [en_az] örnek). Kişinin "m"si dar, "a"sı geniş olabilir; ikinci geçiş bununla yapılır."""
    l: dict[str, list] = {}
    for metin, s in sonuclar:
        for k, d in enumerate(s.dilimler):
            if d.genislik <= F32(0) or s.olcek <= F32(0):
                continue
            l.setdefault(metin[k], []).append(F32(d.genislik / s.olcek))
    sonuc = {}
    for c, v in l.items():
        if len(v) >= en_az:
            v.sort()
            # Öğrenilen değer varsayılandan çok uzaklaşmasın (yanlış bölmeler kendini beslemesin).
            alt, ust = F32(0.6) * genislik(c), F32(1.6) * genislik(c)
            x = v[len(v) // 2]
            sonuc[c] = alt if x < alt else (ust if x > ust else x)
    return sonuc


def _diklik_puani(xs32, ys32, ys, s, y_ref) -> float:
    """Kaydırma s için dikey sütunların kesintisiz uzunluk karelerinin toplamı (yatıklık tahmini)."""
    us = _yuvarla(xs32 - s * (y_ref - ys32))
    a = int(us.min())
    c = us - a
    w = int(us.max()) - a + 1
    sayi = np.bincount(c, minlength=w)
    ust = np.full(w, np.iinfo(np.int64).max, np.int64)
    alt = np.full(w, np.iinfo(np.int64).min, np.int64)
    np.minimum.at(ust, c, ys)
    np.maximum.at(alt, c, ys)
    tam = (sayi > 0) & (alt - ust + 1 == sayi)
    return float((sayi[tam].astype(np.float64) ** 2).sum())
