"""Harf bankasıyla yeni metin yazar (Kotlin: Yazici.kt).

Doğallık için: her harfte rastgele bir yazılış seçilir (aynı harf art arda aynı yazılışla gelmez), küçük ölçek,
eğim ve taban kaymaları eklenir, satırlar hafifçe eğilir, mürekkep baskısı harften harfe değişir.

Profilde öğrenilmiş yazma stili (V2) varsa harf/kelime/satır aralığı, taban oynaması, satır eğimi ve satır başı
oradan alınır (YaziAyari.stil_kullan=False ile kapatılır); stilsiz profilde davranış V1 ile aynıdır.

V2.1: kardeşlerinden açıkça ayrılan (bozuk) yazılışlar kullanılmaz (kalite.kullanilacaklar;
YaziAyari.en_iyi_yazilislar=False ile kapatılır).

V3 (bitişik yazı): profildeki yazılışlarda bağ noktası (giriş/çıkış) varsa kelime içindeki harfler, öncekinin
çıkışı sonrakinin girişine kısa bir bağ çizgisiyle ulaşacak biçimde dizilir ve aradaki bağ çizilir; girişi önceki
harfin çıkış yüksekliğine en yakın yazılış seçilir. Bağ noktası olmayan profillerde çıktı öncekiyle aynıdır.

Rastgelelik Kotlin'in üreteciyle (KotlinRastgele) aynıdır: aynı tohum ve aynı profil, Android'deki ile aynı
yerleşimi verir. Yalnızca kâğıt gürültüsü (±2/255) numpy'den gelir; Kotlin'in bunun için tükettiği sayılar atlanır.
"""
from __future__ import annotations

import math
from dataclasses import dataclass, field

import numpy as np

from . import damga as dm
from . import kalite
from . import vektor as vektor_mod
from . import vurus as vurus_mod
from .banka import BagNoktasi, Glif, HarfBankasi
from .damga import KotlinRastgele

F32 = np.float32

MAVI = 0xFF1F3A8A
SIYAH = 0xFF202124
KAGIT_RENGI = 0xFFF8F6F0
CIZGI_RENGI = 0xFFB9CBE6
KENAR_CIZGI_RENGI = 0xFFE9A3A3

YEDEK = {
    "ç": "c", "ğ": "g", "ö": "o", "ş": "s", "ü": "u", "ı": "i",
    "Ç": "C", "Ğ": "G", "Ö": "O", "Ş": "S", "Ü": "U", "İ": "I",
    "â": "a", "î": "i", "û": "u", "Â": "A", "Î": "İ", "Û": "U",
    '"': "'", "’": "'", "‘": "'", "“": "'", "”": "'", "–": "-", "—": "-",
}


@dataclass
class YaziAyari:
    sayfa_eni: int = 1600
    x_yukseklik: float = 30.0  # küçük harf yüksekliği, piksel
    murekkep: object = MAVI  # ARGB tamsayı ya da (r, g, b)
    kagit: str = "DUZ"  # "DUZ" ya da "CIZGILI"
    dogallik: float = 1.0  # 0 = makine gibi düzgün, 1 = doğal, 2 = dağınık
    harf_araligi: float = 0.16  # x yüksekliği cinsinden
    kelime_araligi: float = 0.8
    satir_araligi: float = 3.4
    tohum: int = 1
    damga: bool = True  # görünmez damga; varsayılan açık (docs/KARARLAR.md K-14)
    # Profilde öğrenilmiş yazma davranışı (V2) varsa aralık, taban oynaması, satır eğimi ve satır aralığı oradan
    # alınır; harf_araligi, kelime_araligi, satir_araligi yalnızca öğrenilemeyenler için kullanılır.
    stil_kullan: bool = True
    # Bir harfin kardeşlerinden açıkça ayrılan (parçası eksik, boyu ya da tabanı çok farklı) yazılışları
    # kullanılmaz (V2.1, docs/KARARLAR.md K-18). Kapalıyken profildeki tüm yazılışlar kullanılır.
    en_iyi_yazilislar: bool = True
    # V4: her harf, kişinin kendi yazılışlarından öğrenilen bükülme modeliyle örnekte olmayan yeni bir yazılışa
    # çevrilir (docs/KARARLAR.md K-24). Model kurulamıyorsa yazılışlar olduğu gibi kullanılır.
    yeni_yazilislar: bool = False
    # V5: harflerin vuruşları (çizim sırasıyla) sayfa koordinatında da çıkarılır; SVG ve vektör PDF için (K-25).
    vektor: bool = False


@dataclass
class YaziSonucu:
    goruntu: object  # PIL RGB, kâğıt üstünde yazı
    murekkep_katmani: object  # PIL RGBA, aynı boyutta, yalnızca mürekkep (saydam zemin, görünmez desen yok)
    eksikler: list = field(default_factory=list)  # profilde hiç bulunmayan, boş bırakılan karakterler
    yedekler: list = field(default_factory=list)  # benzeriyle değiştirilen karakterler (ör. Ğ yerine G)
    satir_metinleri: list = field(default_factory=list)
    vuruslar: list = field(default_factory=list)  # V5: vektor.SayfaVurusu listesi (ayar.vektor açıksa)
    dolgular: list = field(default_factory=list)  # vektor.SayfaDolgu listesi, vektör dışa aktarım için (K-27)


def _rgb(renk) -> tuple[int, int, int]:
    if isinstance(renk, (tuple, list)):
        return int(renk[0]), int(renk[1]), int(renk[2])
    r = int(renk) & 0xFFFFFFFF
    return (r >> 16) & 255, (r >> 8) & 255, r & 255


def _kucuk_harf(c: str) -> str:
    """Java Character.toLowerCase (yerel ayarsız, tek karakter)."""
    if c == "İ":
        return "i"
    k = c.lower()
    return k if len(k) == 1 else c


def _buyuk_harf(c: str) -> str:
    k = c.upper()
    return k if len(k) == 1 else c


class _Yerlesim:
    __slots__ = ("glif", "c", "olcek", "aci", "dy", "baski", "ilerleme", "sol_bosluk", "bosluk", "cikis_bag",
                 "giris_bag")

    def __init__(self, glif, c, olcek, aci, dy, baski, ilerleme, sol_bosluk, bosluk=0.0):
        self.glif, self.c, self.olcek, self.aci, self.dy = glif, c, olcek, aci, dy
        self.baski, self.ilerleme, self.sol_bosluk, self.bosluk = baski, ilerleme, sol_bosluk, bosluk
        # Bitişik yazı (V3): bu harften sonrakine bağ çıkış noktası ve önceki harften gelen bağın giriş noktası.
        self.cikis_bag: BagNoktasi | None = None
        self.giris_bag: BagNoktasi | None = None


YENI_YAZILIS_KATI = F32(0.5)  # üretilen yazılışın kaynaktan uzaklığı: iki yazılış arası farkın bu katı (K-24, K-35, K-38)
_model_onbellegi: dict = {}


HALE_DUZELT = True  # K-38
HALE_ESIGI = 27
HALE_KENAR = F32(1.0)  # keskin kenarın kendi yumuşatması hale sayılmaz (K-41)
_X_HARFLERI_HALE = "acemnorsuvwxz"


def hale_orani(glifler: dict) -> float:
    """Harfin kenar halesiyle görünen boyunun x yüksekliğine oranı (x harfleri, ortanca; K-38, Kotlin ile aynı)."""
    oranlar = []
    for c in _X_HARFLERI_HALE:
        for g in glifler.get(c, []):
            satirlar = np.nonzero((np.asarray(g.alfa) > HALE_ESIGI).any(axis=1))[0]
            if satirlar.size and g.x_yukseklik > 0:
                oranlar.append(float((F32(int(satirlar[-1]) - int(satirlar[0]) + 1) - HALE_KENAR) / F32(g.x_yukseklik)))
    if len(oranlar) < 3:
        return 1.0
    oranlar.sort()
    return min(1.15, max(1.0, oranlar[len(oranlar) // 2]))


def model_al(banka: HarfBankasi, glifler=None):
    """Profilin V4 modeli; profil değişmedikçe bir kez eğitilir."""
    from . import model as mdl

    if glifler is None:
        glifler = kalite.kullanilacaklar(banka)
    imza = tuple((c, tuple(id(g.alfa) for g in glifler[c])) for c in sorted(glifler))
    o = _model_onbellegi.get(id(banka))
    if o is not None and o[0] is banka and o[1] == imza:
        return o[2]
    m = mdl.egit(glifler)
    _model_onbellegi[id(banka)] = (banka, imza, m)
    return m


def yaz(banka: HarfBankasi, metin: str, ayar: YaziAyari | None = None) -> YaziSonucu:
    from PIL import Image

    ayar = ayar or YaziAyari()
    rnd = KotlinRastgele(int(ayar.tohum))
    d = min(2.0, max(0.0, float(ayar.dogallik)))
    xh = float(ayar.x_yukseklik)
    kenar = 2.6 * xh
    st = banka.stil if ayar.stil_kullan else None
    harf_ogrenildi = st is not None and st.harf_araligi_var
    kelime_ogrenildi = st is not None and st.kelime_bosluk_sayisi >= 8
    kelime_araligi = min(2.5, max(0.4, st.kelime_araligi)) if kelime_ogrenildi else ayar.kelime_araligi
    satir_araligi = st.satir_araligi if st is not None else ayar.satir_araligi
    satir_yuk = satir_araligi * xh
    kullanilabilir = ayar.sayfa_eni - 2 * kenar
    eksik: list[str] = []
    glifler = kalite.kullanilacaklar(banka) if ayar.en_iyi_yazilislar else banka.glifler
    yedek: list[str] = []
    son_secim: dict[str, int] = {}
    model = model_al(banka, glifler) if ayar.yeni_yazilislar else None
    hale = hale_orani(glifler) if HALE_DUZELT else 1.0

    def gauss() -> float:
        # Box–Muller; uçları kırpılmış.
        u = rnd.next_double(1e-9, 1.0)
        v = rnd.next_double()
        return min(2.5, max(-2.5, math.sqrt(-2 * math.log(u)) * math.cos(2 * math.pi * v)))

    def ekle_tekil(liste, c):
        if c not in liste:
            liste.append(c)

    def glif_sec(c: str, onceki: Glif | None):
        liste = glifler.get(c)
        ek_olcek = 1.0
        if not liste:
            y = YEDEK.get(c)
            kucuk, buyuk = _kucuk_harf(c), _buyuk_harf(c)
            if y is not None and glifler.get(y):
                liste = glifler[y]
                ekle_tekil(yedek, c)
            elif c.isalpha() and c.isupper() and glifler.get(kucuk):
                liste = glifler[kucuk]
                ek_olcek = 1.35
                ekle_tekil(yedek, c)
            elif c == "İ" and glifler.get("i"):
                liste = glifler["i"]
                ek_olcek = 1.35
                ekle_tekil(yedek, c)
            elif c.isalpha() and c.islower() and glifler.get(buyuk):
                liste = glifler[buyuk]
                ek_olcek = 0.75
                ekle_tekil(yedek, c)
            else:
                ekle_tekil(eksik, c)
                return None, 1.0
        k = rnd.next_int(len(liste))
        if len(liste) > 1 and son_secim.get(c) == k:
            k = (k + 1 + rnd.next_int(len(liste) - 1)) % len(liste)
        # Bitişik yazı (V3): önceki harfin bağı hangi yükseklikte çıkıyorsa, girişi o yüksekliğe en yakın
        # yazılış seçilir (bağ çizgisi harfi bozmasın). Bağ noktası olmayan profillerde seçim değişmez.
        oc = onceki.cikis if onceki is not None and onceki.cikis is not None and _guvenilir(onceki.cikis) else None
        if oc is not None and c.isalpha() and onceki.karakter.isalpha() and any(g.giris is not None for g in liste):
            hedef = (oc.y - F32(onceki.taban_y)) / F32(onceki.x_yukseklik)
            onceki_k = son_secim.get(c)

            def puan(i):
                gi = liste[i].giris
                if gi is None or not _guvenilir(gi):
                    return F32(0.6)
                fark = abs((gi.y - F32(liste[i].taban_y)) / F32(liste[i].x_yukseklik) - hedef)
                return (fark + (F32(0.15) if len(liste) > 1 and i == onceki_k else F32(0))
                        + (F32(-0.05) if i == k else F32(0)))

            puanlar = [puan(i) for i in range(len(liste))]
            k = min(range(len(liste)), key=lambda i: puanlar[i])  # ilk en küçük
        son_secim[c] = k
        if model is not None and c.isalnum():
            z = [F32(gauss()) for _ in range(len(model.bilesenler))]
            return model.uret(liste[k], model.bukulme(z, YENI_YAZILIS_KATI)), ek_olcek
        return liste[k], ek_olcek

    def yerlestir(c: str, onceki: Glif | None = None) -> _Yerlesim:
        g, ek = glif_sec(c, onceki)
        if g is None:
            return _Yerlesim(None, c, 1.0, 0.0, 0.0, 1.0, 0.55 * xh, 0.0)
        # Stil varsa: harfin her yazılışı zaten kendi eğimini ve boyunu taşır, yapay oynama azaltılır;
        # taban oynaması ölçülen değerden gelir.
        olcek = xh / (g.x_yukseklik * hale) * ek * (1 + (0.02 if st is not None else 0.035) * d * gauss())
        aci = (0.5 if st is not None else 1.3) * d * gauss()
        dy = (st.taban_sapma if st is not None else 0.05) * d * xh * gauss()
        baski = min(1.0, max(0.75, 0.93 + 0.05 * d * gauss()))
        a, b = g.koyu_aralik if st is not None else g.murekkep_araligi
        genislik = (b - a + 1) * olcek
        if harf_ogrenildi:
            bosluk = max(0.0, st.harf_araligi + st.harf_araligi_sapma * d * gauss()) * xh
        else:
            bosluk = (ayar.harf_araligi + 0.045 * d * gauss()) * xh
        return _Yerlesim(g, c, olcek, aci, dy, baski, genislik + bosluk, a * olcek, bosluk)

    # --- Satırlara böl ---
    satirlar: list[list[list[_Yerlesim]]] = []
    satir_gen: list[float] = []  # her satırın doğal genişliği (px)
    for paragraf in metin.replace("\r", "").split("\n"):
        kelimeler = [k for k in paragraf.replace("\t", " ").split(" ") if k]
        satir: list[list[_Yerlesim]] = []
        gen = 0.0
        for k in kelimeler:
            y: list[_Yerlesim] = []
            for c in k:
                y.append(yerlestir(c, y[-1].glif if y else None))
            if harf_ogrenildi:
                # Harfe özgü boşluk: önceki harfin sağı ve sonrakinin solu.
                for i in range(len(y) - 1):
                    y[i].ilerleme += max(st.sag.get(y[i].c, 0.0) + st.sol.get(y[i + 1].c, 0.0), -0.15) * xh
            # Bitişik yazı (V3): bağ noktası olan harfler, öncekinin çıkışı sonrakinin girişine kısa bir bağ
            # çizgisiyle ulaşacak biçimde dizilir. Bağ noktası olmayan (ayrık yazılmış) profillerde hiçbir şey
            # değişmez.
            for i in range(len(y) - 1):
                _baglanti_kur(y[i], y[i + 1], st is not None, xh, glifler)
            if kelime_ogrenildi and y:
                # Öğrenilmiş kelime aralığı mürekkepten mürekkebe ölçülür: son harften sonra harf aralığı eklenmez.
                y[-1].ilerleme -= y[-1].bosluk
            kg = sum(x.ilerleme for x in y)
            ek = kg if not satir else kg + kelime_araligi * xh
            if satir and gen + ek > kullanilabilir:
                satirlar.append(satir)
                satir_gen.append(gen)
                satir, gen = [y], kg
            else:
                satir.append(y)
                gen += ek
        satirlar.append(satir)
        satir_gen.append(gen)

    # Kotlin Float hesabıyla (tavan sınırında double farklı sonuç vermesin).
    xh32 = F32(xh)
    boy = max(int(F32(4) * xh32), math.ceil(float(
        F32(3.2) * xh32 + F32(len(satirlar)) * (F32(satir_araligi) * xh32) + F32(1.5) * xh32)))
    en = int(ayar.sayfa_eni)
    rgb = _kagit_ciz(en, boy, ayar, satir_yuk, 3.2 * xh + 0.9 * xh, kenar)
    rnd.atla(en * boy)  # Kotlin kâğıt gürültüsü için piksel başına bir sayı çeker
    alfa_toplam = np.zeros((boy, en), F32)

    mr, mg, mb = _rgb(ayar.murekkep)
    renk_argb = (0xFF << 24) | (mr << 16) | (mg << 8) | mb
    sayfa_vuruslari = [] if ayar.vektor else None
    vurus_onbellegi: dict = {}
    sayfa_dolgulari = [] if ayar.vektor else None
    kontur_onbellegi: dict = {}
    harf_sayaci = 0
    for si, satir in enumerate(satirlar):
        taban0 = 3.2 * xh + 0.9 * xh + si * satir_yuk
        egim = math.radians((st.satir_egimi_sapma if st is not None else 0.5) * d * gauss())
        if st is not None:
            x = kenar + min(2.0, max(-2.0, st.sol_kenar_sapma * d * gauss())) * xh
            # Satırdan satıra boyut değişimi (yalnızca stil varsa).
            satir_olcek = min(1.15, max(0.85, 1 + st.olcek_sapma * d * gauss()))
            # Büyütülen satır sayfanın (ya da form kutusunun) sağından taşıp son kelimeleri kesmesin (Kotlin ile aynı).
            sg = satir_gen[si]
            if satir_olcek > 1 and sg > 0:
                satir_olcek = min(satir_olcek, max(1.0, float(F32(kullanilabilir + F32(0.6) * kenar) / F32(sg))))
        else:
            x = kenar + min(0.3, max(-0.3, 0.15 * d * gauss())) * xh
            satir_olcek = 1.0
        for ki, kelime in enumerate(satir):
            if ki > 0:
                if kelime_ogrenildi:
                    x += max(0.55 * kelime_araligi, kelime_araligi + st.kelime_araligi_sapma * d * gauss()) * xh * satir_olcek
                else:
                    x += (ayar.kelime_araligi + 0.12 * d * gauss()) * xh
            kelime_dy = (st.taban_sapma * 0.5 if st is not None else 0.04) * d * xh * gauss()
            onceki_cikis = None
            for y in kelime:
                gl = y.glif
                if gl is not None:
                    taban = taban0 + (x - kenar) * egim + kelime_dy + y.dy
                    sol_x = x - y.sol_bosluk * satir_olcek
                    olcek = y.olcek * satir_olcek
                    _glif_ciz(rgb, alfa_toplam, gl, sol_x, taban, olcek, y.aci, y.baski, (mr, mg, mb))
                    if sayfa_vuruslari is not None:
                        vl = vurus_onbellegi.get(id(gl))
                        if vl is None or vl[0] is not gl:
                            vl = (gl, vurus_mod.cikar(gl))
                            vurus_onbellegi[id(gl)] = vl
                        for v in vl[1]:
                            n = len(v.noktalar)
                            vx, vy, vw = np.zeros(n, F32), np.zeros(n, F32), np.zeros(n, F32)
                            for k_, nk in enumerate(v.noktalar):
                                vx[k_], vy[k_] = _ekran_noktasi(gl, sol_x, taban, olcek, y.aci, nk.x, nk.y)
                                vw[k_] = nk.kalinlik * F32(olcek)
                            sayfa_vuruslari.append(vektor_mod.SayfaVurusu(
                                vx, vy, vw, renk_argb, min(F32(1), max(F32(0), v.koyuluk * F32(y.baski)))))
                        harf_sayaci += 1
                        kl_ = kontur_onbellegi.get(id(gl))
                        if kl_ is None or kl_[0] is not gl:
                            kl_ = (gl, vektor_mod.katmanlar(gl))
                            kontur_onbellegi[id(gl)] = kl_
                        for esik_, ton_, kl in kl_[1]:
                            sayfa_kl = []
                            for c_ in kl:
                                o_ = np.empty(c_.size, F32)
                                for k_ in range(c_.size // 2):
                                    o_[2 * k_], o_[2 * k_ + 1] = _ekran_noktasi(gl, sol_x, taban, olcek, y.aci, c_[2 * k_], c_[2 * k_ + 1])
                                sayfa_kl.append(o_)
                            tb_ = ton_ * F32(y.baski)
                            if tb_ >= F32(0.02):
                                sayfa_dolgulari.append(vektor_mod.SayfaDolgu(sayfa_kl, renk_argb, min(F32(1), max(F32(0), tb_)),
                                                                             harf_sayaci))
                    gb = y.giris_bag
                    if gb is not None and onceki_cikis is not None:
                        px, py = _ekran_noktasi(gl, sol_x, taban, olcek, y.aci, gb.x, gb.y)
                        yaricap = F32(0.5) * (onceki_cikis[2] + _kalem_kalinligi(gl, gb) * F32(olcek)) / F32(2)
                        gy_ = _ekran_yonu(gb.yon, y.aci)
                        _bag_ciz(rgb, alfa_toplam, onceki_cikis[0], onceki_cikis[1], px, py, max(F32(0.8), yaricap),
                                 min(onceki_cikis[3], F32(y.baski) * _koyuluk(gl)), (mr, mg, mb),
                                 onceki_cikis[4], onceki_cikis[5], gy_[0], gy_[1])
                        if sayfa_vuruslari is not None:
                            e = _bag_egrisi(onceki_cikis[0], onceki_cikis[1], px, py, onceki_cikis[4], onceki_cikis[5], gy_[0], gy_[1])
                            if e is not None:
                                w = F32(2) * max(F32(0.8), yaricap)
                                kk = min(onceki_cikis[3], F32(y.baski) * _koyuluk(gl))
                                sayfa_vuruslari.append(vektor_mod.SayfaVurusu(
                                    e[0], e[1], np.full(e[0].size, w, F32), renk_argb, min(F32(1), max(F32(0), kk)), bag=True))
                    cb = y.cikis_bag
                    if cb is not None:
                        px, py = _ekran_noktasi(gl, sol_x, taban, olcek, y.aci, cb.x, cb.y)
                        cy_ = _ekran_yonu(cb.yon, y.aci)
                        onceki_cikis = (px, py, _kalem_kalinligi(gl, cb) * F32(olcek), F32(y.baski) * _koyuluk(gl),
                                        cy_[0], cy_[1])
                    else:
                        onceki_cikis = None
                else:
                    onceki_cikis = None
                x += y.ilerleme * satir_olcek
    if ayar.damga:
        rgb = dm.ekle(rgb)
    katman = np.zeros((boy, en, 4), np.uint8)
    katman[..., 0], katman[..., 1], katman[..., 2] = mr, mg, mb
    katman[..., 3] = np.floor(alfa_toplam * F32(255) + F32(0.5)).astype(np.uint8)
    metinler = [" ".join("".join(x.c for x in k) for k in s) for s in satirlar]
    return YaziSonucu(Image.fromarray(rgb, "RGB"), Image.fromarray(katman, "RGBA"), eksik, yedek, metinler,
                      sayfa_vuruslari if sayfa_vuruslari is not None else [],
                      sayfa_dolgulari if sayfa_dolgulari is not None else [])


YON_KOMSU = 5  # komşu bağ yüksekliğine göre yön seçiminde bakılan yazılış sayısı (K-32)


def kosullu_yon(liste, giris: bool, h):
    """Bağ ucunun yönü, karşı ucun yüksekliğine göre (K-32): bu harfin, o uçtaki bağ noktası karşı uca en yakın
    yükseklikte olan YON_KOMSU yazılışının yön ortancası (Kotlin: kosulluYon)."""
    v = []
    for g in liste or []:
        bn = g.giris if giris else g.cikis
        if bn is None or np.isnan(bn.yon) or not _guvenilir(bn):
            continue
        v.append(((F32(g.taban_y) - bn.y) / F32(g.x_yukseklik), bn.yon))
    if not v:
        return None
    s = sorted((t[1] for t in sorted(v, key=lambda t: abs(t[0] - F32(h)))[:YON_KOMSU]))
    return s[len(s) // 2]


def _baglanti_kur(a: _Yerlesim, b: _Yerlesim, koyu: bool, xh: float, glifler=None):
    """[a] ile [b] arasında bağ kurulacaksa ikisinin bağ noktalarını belirler ve [a]nın ilerlemesini, çıkışı
    girişe kısa bir köprüyle ulaşacak biçimde ayarlar. Bağ, en az bir tarafta öğrenilmiş bir bağ noktası
    varsa kurulur; öbür taraf (o harf kelime başında ya da sonunda kesilmişse) mürekkebinden tahmin edilir."""
    ga, gb = a.glif, b.glif
    if ga is None or gb is None:
        return
    if not a.c.isalpha() or not b.c.isalpha():
        return
    ca = ga.cikis if ga.cikis is not None and _guvenilir(ga.cikis) else None
    cb = gb.giris if gb.giris is not None and _guvenilir(gb.giris) else None
    if ca is None and cb is None:
        return
    pa = ca if ca is not None else _tahmini_bag(ga, sag=True)
    if pa is None:
        return
    pb = cb if cb is not None else _tahmini_bag(gb, sag=False)
    if pb is None:
        return
    mka = ga.koyu_aralik if koyu else ga.murekkep_araligi
    mkb = gb.koyu_aralik if koyu else gb.murekkep_araligi
    # Yükseklik farkı büyükse köprü biraz uzar (dik bir çizgi yerine yumuşak bir eğri olsun).
    va = float(pa.y - F32(ga.taban_y)) * a.olcek
    vb = float(pb.y - F32(gb.taban_y)) * b.olcek
    # Çıkış ile giriş arasında yükseklik farkı çok büyükse bağ çizgisi harfleri bozar: bağlanmaz.
    if abs(va - vb) > 0.45 * xh:
        return
    kopru = 0.06 * xh + 0.5 * abs(va - vb)
    a.ilerleme = float(pa.x - mka[0]) * a.olcek + kopru - float(pb.x - mkb[0]) * b.olcek
    ha = (F32(ga.taban_y) - pa.y) / F32(ga.x_yukseklik)
    hb = (F32(gb.taban_y) - pb.y) / F32(gb.x_yukseklik)
    glifler = glifler or {}
    ya = kosullu_yon(glifler.get(ga.karakter), False, hb)
    yb = kosullu_yon(glifler.get(gb.karakter), True, ha)
    a.cikis_bag = pa if ya is None else BagNoktasi(pa.x, pa.y, pa.kalinlik, ya)
    b.giris_bag = pb if yb is None else BagNoktasi(pb.x, pb.y, pb.kalinlik, yb)


def _guvenilir(b: BagNoktasi) -> bool:
    """Tek piksellik koşular çoğunlukla bağ değil harfin ince bir yeridir (ör. kavis tepesi)."""
    return b.kalinlik >= F32(1.5)


def _koyu_esigi(g: Glif) -> int:
    en_koyu = int(g.alfa.max()) if g.alfa.size else 0
    return max(40, en_koyu // 2)


def _tahmini_bag(g: Glif, sag: bool) -> BagNoktasi | None:
    """Bağ noktası öğrenilmemiş bir yazılışta, sağ (ya da sol) uçtaki mürekkebin orta banttaki (taban ile
    x yüksekliği arası) en dış noktası."""
    esik = _koyu_esigi(g)
    tb, xy = F32(g.taban_y), F32(g.x_yukseklik)
    ust = max(0, int(tb - xy))
    alt = min(g.boy - 1, int(tb + F32(0.15) * xy))
    if alt < ust:
        return None
    koyu = g.alfa[ust: alt + 1] >= esik
    sutunlar = range(g.en - 1, -1, -1) if sag else range(g.en)
    for x in sutunlar:
        yy = np.flatnonzero(koyu[:, x])
        if yy.size:
            n = int(yy.size)
            t = F32(int((yy + ust).sum()))
            return BagNoktasi(F32(x), t / F32(n), max(F32(1), min(F32(n), F32(0.25) * xy)))
    return None


def _kalem_kalinligi(g: Glif, b: BagNoktasi) -> np.float32:
    """Glifin kalem kalınlığı (piksel): koyu alanın kenar uzunluğunun yarısına oranı. Bağdaki dikey koşu, eğik
    bir bağda kalınlıktan uzundur; bu yüzden ikisinin küçüğü alınır."""
    koyu = g.alfa >= _koyu_esigi(g)
    p = np.pad(koyu, 1)
    ic = p[:-2, 1:-1] & p[2:, 1:-1] & p[1:-1, :-2] & p[1:-1, 2:]
    alan = int(koyu.sum())
    kenar = int((koyu & ~ic).sum())
    if kenar == 0:
        return b.kalinlik
    return min(b.kalinlik, max(F32(1), F32(2) * F32(alan) / F32(kenar)))


def _koyuluk(g: Glif) -> np.float32:
    """Glifin koyu mürekkep yoğunluğu (0..1): bağ çizgisi harflerle aynı tonda çizilsin."""
    a_ = g.alfa.reshape(-1).astype(np.int64)
    h = np.bincount(a_[a_ > 20], minlength=256)
    n = int(h.sum())
    if n == 0:
        return F32(0.9)
    k, a = 0, 255
    while a > 0:
        k += int(h[a])
        if k >= n // 4:
            break
        a -= 1
    return F32(a) / F32(255)


def _ekran_noktasi(gl: Glif, sol_x, taban_y, olcek, aci_derece, gx, gy):
    """Glif pikselinin (gx, gy) sayfadaki yeri; _glif_ciz ile aynı dönüşüm (Kotlin Float hesabı)."""
    rad = math.radians(aci_derece)
    c = F32(math.cos(rad))
    s = F32(math.sin(rad))
    olcek = F32(olcek)
    pxm = F32(gl.en / 2)
    # Glif pikseli (gx, gy) _glif_ciz'de merkezi gx+0.5'te örneklenir; sayfa pikseli x'in merkezi x'tir.
    u = (F32(gx) + F32(0.5) - pxm) * olcek
    v = (F32(gy) + F32(0.5) - F32(gl.taban_y)) * olcek
    return c * u - s * v + F32(sol_x) + pxm * olcek, s * u + c * v + F32(taban_y)


_YON_SINIRI = F32(1.2217305)  # 70°


def _ekran_yonu(yon, aci_derece):
    """Bağ yönünün sayfadaki birim vektörü (x sağa, y aşağı); glifin kendi dönmesi de katılır. Yön bilinmiyorsa
    (eski profil, tahmini bağ) yataydır. Dike yakın eksen bir bağ değil harfin gövdesidir: en çok 70°."""
    yon = F32(yon)
    if np.isnan(yon):
        return F32(1), F32(0)
    y = float(min(max(yon, -_YON_SINIRI), _YON_SINIRI))
    dx = F32(math.cos(y))
    dy = -F32(math.sin(y))
    rad = math.radians(float(aci_derece))
    c = F32(math.cos(rad))
    s = F32(math.sin(rad))
    return c * dx - s * dy, s * dx + c * dy


def _bag_egrisi(x0, y0, x3, y3, u0x, u0y, u3x, u3y):
    """Bağ çizgisinin kübik eğrisi, örneklenmiş noktalar (x, y); iki uç çok yakınsa None (Kotlin Float hesabı)."""
    x0, y0, x3, y3, u0x, u0y, u3x, u3y = (F32(v) for v in (x0, y0, x3, y3, u0x, u0y, u3x, u3y))
    d = F32(math.sqrt(float((x3 - x0) * (x3 - x0) + (y3 - y0) * (y3 - y0))))
    if d < F32(0.5):
        return None
    k = F32(0.35) * d
    x1, y1 = x0 + k * u0x, y0 + k * u0y
    x2, y2 = x3 - k * u3x, y3 - k * u3y
    adim = max(4, math.ceil(float(d)))
    t = np.arange(adim + 1, dtype=F32) / F32(adim)
    m = F32(1) - t
    px = m * m * m * x0 + F32(3) * m * m * t * x1 + F32(3) * m * t * t * x2 + t * t * t * x3
    py = m * m * m * y0 + F32(3) * m * m * t * y1 + F32(3) * m * t * t * y2 + t * t * t * y3
    return px, py


def _bag_ciz(rgb, alfa_toplam, x0, y0, x3, y3, r, koyu, renk, u0x=1, u0y=0, u3x=1, u3y=0):
    """İki nokta arasına yumuşak bir kalem çizgisi (kübik eğri) çizer; uçlardaki teğet yazarın bağ yönüdür
    (1.3), bilinmiyorsa yataydır (Kotlin Float hesabı)."""
    x0, y0, x3, y3, r, koyu = (F32(v) for v in (x0, y0, x3, y3, r, koyu))
    u0x, u0y, u3x, u3y = (F32(v) for v in (u0x, u0y, u3x, u3y))
    boy, en = rgb.shape[:2]
    d = F32(math.sqrt(float((x3 - x0) * (x3 - x0) + (y3 - y0) * (y3 - y0))))
    if d < F32(0.5):
        return
    k = F32(0.35) * d
    x1, y1 = x0 + k * u0x, y0 + k * u0y
    x2, y2 = x3 - k * u3x, y3 - k * u3y
    adim = max(4, math.ceil(float(d)))
    t = np.arange(adim + 1, dtype=F32) / F32(adim)
    m = F32(1) - t
    px = m * m * m * x0 + F32(3) * m * m * t * x1 + F32(3) * m * t * t * x2 + t * t * t * x3
    py = m * m * m * y0 + F32(3) * m * m * t * y1 + F32(3) * m * t * t * y2 + t * t * t * y3
    bx0 = max(0, math.floor(float(min(px.min(), min(x0, x3)) - r - F32(2))))
    bx1 = min(en - 1, math.ceil(float(max(px.max(), max(x0, x3)) + r + F32(2))))
    by0 = max(0, math.floor(float(min(py.min(), min(y0, y3)) - r - F32(2))))
    by1 = min(boy - 1, math.ceil(float(max(py.max(), max(y0, y3)) + r + F32(2))))
    if bx1 < bx0 or by1 < by0:
        return
    X = np.arange(bx0, bx1 + 1, dtype=F32)[None, :, None]
    Y = np.arange(by0, by1 + 1, dtype=F32)[:, None, None]
    ax, ay = px[:-1], py[:-1]
    vx, vy = px[1:] - ax, py[1:] - ay
    l2 = vx * vx + vy * vy
    with np.errstate(invalid="ignore", divide="ignore"):
        tt = np.where(l2 <= F32(0), F32(0), np.clip(((X - ax) * vx + (Y - ay) * vy) / l2, F32(0), F32(1)))
    ex = X - (ax + tt * vx)
    ey = Y - (ay + tt * vy)
    en_yakin = (ex * ex + ey * ey).min(-1)
    kapsama = np.clip(r + F32(0.5) - np.sqrt(en_yakin), F32(0), F32(1))
    a = kapsama * koyu
    mr, mg, mb = renk
    bolge = rgb[by0: by1 + 1, bx0: bx1 + 1]
    r0 = bolge[..., 0].astype(np.int64)
    # Glif mürekkebinin üstüne binerken koyulaştırmasın: hedef renge doğru, yalnızca eksik kadar.
    mevcut = F32(1) - np.clip((r0 - mr).astype(F32) / F32(max(1, 248 - mr)), F32(0), F32(1))
    ciz = (kapsama > F32(0)) & (mevcut < a)
    if not ciz.any():
        return
    ek = (a - mevcut) / np.maximum(F32(1) - mevcut, F32(1e-3))
    yeni = bolge.copy()
    for kanal, hedef in enumerate((mr, mg, mb)):
        v = bolge[..., kanal].astype(F32) * (F32(1) - ek) + F32(hedef) * ek
        yeni[..., kanal] = np.clip(np.floor(v.astype(np.float64) + 0.5), 0, 255).astype(np.uint8)
    bolge[...] = np.where(ciz[..., None], yeni, bolge)
    t_ = alfa_toplam[by0: by1 + 1, bx0: bx1 + 1]
    t_[...] = np.where(ciz, np.maximum(t_, a), t_)


def _kagit_ciz(en, boy, ayar: YaziAyari, satir_yuk, ilk_taban, kenar) -> np.ndarray:
    kr, kg, kb = _rgb(KAGIT_RENGI)
    gurultu = np.random.default_rng(int(ayar.tohum) & 0xFFFFFFFFFFFFFFFF).integers(-2, 3, size=(boy, en))
    rgb = np.stack([np.clip(c + gurultu, 0, 255) for c in (kr, kg, kb)], axis=-1).astype(np.uint8)
    if ayar.kagit == "CIZGILI":
        a = F32(0.8)
        cizgi = np.array(_rgb(CIZGI_RENGI), F32)
        kenar_cizgi = np.array(_rgb(KENAR_CIZGI_RENGI), F32)

        def karistir(sec, renk):
            p = rgb[sec].astype(F32)
            rgb[sec] = np.clip(np.floor(p * (F32(1) - a) + renk * a + F32(0.5)), 0, 255).astype(np.uint8)

        y = ilk_taban
        while y < boy - 2:
            yy = int(math.floor(y + 0.5))
            if 0 <= yy < boy:
                karistir((yy, slice(None)), cizgi)
            y += satir_yuk
        kx = int(math.floor(kenar * 0.7 + 0.5))
        if 0 <= kx < en:
            karistir((slice(None), kx), kenar_cizgi)
    return rgb


def _alfa_ornekle(alfa: np.ndarray, x: np.ndarray, y: np.ndarray) -> np.ndarray:
    gboy, gen = alfa.shape
    a = alfa.astype(F32) / F32(255)
    p = np.pad(a, 2)
    xx = x - F32(0.5)
    yy = y - F32(0.5)
    x0 = np.floor(xx)
    y0 = np.floor(yy)
    fx = xx - x0
    fy = yy - y0
    xi = np.clip(x0, -2, gen).astype(np.int64) + 2
    yi = np.clip(y0, -2, gboy).astype(np.int64) + 2
    ust = p[yi, xi] * (1 - fx) + p[yi, xi + 1] * fx
    alt = p[yi + 1, xi] * (1 - fx) + p[yi + 1, xi + 1] * fx
    v = ust * (1 - fy) + alt * fy
    disari = (x < -1) | (y < -1) | (x > gen) | (y > gboy)
    return np.where(disari, F32(0), v).astype(F32)


def _glif_ciz(rgb, alfa_toplam, gl: Glif, sol_x, taban_y, olcek, aci_derece, baski, renk):
    """Glifi, sol kenarı [sol_x] ve taban çizgisi [taban_y] olacak biçimde ölçekleyip döndürerek çizer."""
    boy, en = rgb.shape[:2]
    rad = math.radians(aci_derece)
    c = F32(math.cos(rad))
    s = F32(math.sin(rad))
    olcek = F32(olcek)
    # Dönme merkezi: glifin taban çizgisi ortası.
    pxm = F32(gl.en / 2)
    pym = F32(gl.taban_y)
    hedef_mx = F32(sol_x) + pxm * olcek
    hedef_my = F32(taban_y)
    kose = []
    for gx in (0.0, float(gl.en)):
        for gy in (0.0, float(gl.boy)):
            u = (gx - pxm) * olcek
            v = (gy - pym) * olcek
            kose.append((c * u - s * v + hedef_mx, s * u + c * v + hedef_my))
    x0 = max(0, math.floor(min(k[0] for k in kose)) - 1)
    x1 = min(en - 1, math.ceil(max(k[0] for k in kose)) + 1)
    y0 = max(0, math.floor(min(k[1] for k in kose)) - 1)
    y1 = min(boy - 1, math.ceil(max(k[1] for k in kose)) + 1)
    if x1 < x0 or y1 < y0:
        return
    # Küçültmede kenar tırtığını önlemek için 2x2 alt örnekleme.
    alt = 2 if olcek < 0.8 else 1
    xs = np.arange(x0, x1 + 1, dtype=F32)[None, :]
    ys = np.arange(y0, y1 + 1, dtype=F32)[:, None]
    a = np.zeros((y1 - y0 + 1, x1 - x0 + 1), F32)
    for sy in range(alt):
        for sx in range(alt):
            dx = (xs + F32((sx + 0.5) / alt - 0.5)) - hedef_mx
            dy = (ys + F32((sy + 0.5) / alt - 0.5)) - hedef_my
            gx = (c * dx + s * dy) / olcek + pxm
            gy = (-s * dx + c * dy) / olcek + pym
            a += _alfa_ornekle(gl.alfa, gx, gy)
    a /= F32(alt * alt)
    ciz = a > F32(0.003)
    a = np.clip(a * F32(baski), 0, 1)
    a = np.where(ciz, a, F32(0))
    bolge = rgb[y0: y1 + 1, x0: x1 + 1].astype(F32)
    ink = np.array(renk, F32)
    yeni = np.floor(bolge * (F32(1) - a[..., None]) + ink * a[..., None] + F32(0.5))
    rgb[y0: y1 + 1, x0: x1 + 1] = np.where(ciz[..., None], np.clip(yeni, 0, 255), bolge).astype(np.uint8)
    t = alfa_toplam[y0: y1 + 1, x0: x1 + 1]
    t += a * (F32(1) - t)
