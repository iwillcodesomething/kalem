"""Kotlin–Python eşlik denetimi (B3).

Kullanım:
    ./gradlew :core:capraz -Pdizin=build/capraz
    python3 araclar/capraz.py build/capraz beceri/kalem-el-yazisi [ozet.md]

Kotlin'in sahte sayfalardan çıkardığı profilleri ve çizimleri, Python becerisinin aynı girdilerle ürettikleriyle
karşılaştırır. Sonunda bir eşlik tablosu yazar (verilirse ozet.md'ye de) ve bir ölçüt tutmazsa 1 ile çıkar.
Gerçek kişi fotoğrafı kullanılmaz; girdilerin hepsi açık lisanslı yazı tiplerinden üretilir.
"""
import io
import struct
import sys
from pathlib import Path

import numpy as np
from PIL import Image

dizin = Path(sys.argv[1])
sys.path.insert(0, str(Path(sys.argv[2]) / "betikler"))

from kalem import ayristirici, banka, damga, yazici  # noqa: E402
from kalem import ornek_metin as om  # noqa: E402
from kalem.goruntu import GriGoruntu  # noqa: E402
from kalem.yazici import YaziAyari  # noqa: E402


SONUC: list[tuple[str, bool, str]] = []


def kontrol(ad: str, gecti: bool, ayrinti: str = "") -> None:
    SONUC.append((ad, bool(gecti), ayrinti))


def glif_farki(a, b):
    """İki profilin yazılışları: (sayı aynı mı, en büyük alfa farkı, farklı piksel sayısı)."""
    if sorted(a.glifler) != sorted(b.glifler):
        return False, 255, -1
    en, n = 0, 0
    for c in a.glifler:
        if len(a.glifler[c]) != len(b.glifler[c]):
            return False, 255, -1
        for x, y in zip(a.glifler[c], b.glifler[c]):
            if (x.en, x.boy) != (y.en, y.boy):
                return False, 255, -1
            d = np.abs(np.frombuffer(bytes(x.alfa), np.uint8).astype(int) - np.frombuffer(bytes(y.alfa), np.uint8).astype(int))
            en = max(en, int(d.max()) if d.size else 0)
            n += int((d > 0).sum())
    return True, en, n


def argb(img):
    a = np.asarray(img.convert("RGB")).astype(np.int64)
    return (0xFF << 24) | (a[..., 0] << 16) | (a[..., 1] << 8) | a[..., 2]


def bitler(s):
    alan = [s.harf_araligi, s.harf_araligi_sapma, s.kelime_araligi, s.kelime_araligi_sapma, s.taban_sapma,
            s.satir_egimi_sapma, s.olcek_sapma, s.satir_araligi, s.sol_kenar_sapma]
    h = " ".join(format(struct.unpack(">I", struct.pack(">f", v))[0], "x") for v in alan)
    return f"  bitler: {h} n={s.harf_bosluk_sayisi}/{s.kelime_bosluk_sayisi}/{s.satir_sayisi} sag={len(s.sag)} sol={len(s.sol)}"


# --- 1) Aynı PNG'lerden profil ---
b = banka.HarfBankasi("Caveat", banka.Onay("ORNEK_YAZI_TIPI", "Caveat", 0))
for ad, metin in (("ornek.png", om.METIN), ("dogal.png", om.DOGAL)):
    img = Image.open(dizin / ad)
    s = ayristirici.ayristir(GriGoruntu.argbden(img.width, img.height, argb(img)), metin)
    print(f"{ad}: satır {s.basarili_satir}/{len(s.satirlar)}, harf {len(s.glifler)}")
    b.ekle(s)
o = io.BytesIO()
b.yaz(o)
py = o.getvalue()
(dizin / "python.klm").write_bytes(py)
k = (dizin / "kotlin.klm").read_bytes()
print("python stil:", b.stil)
print(bitler(b.stil))
print(f"python.klm == kotlin.klm: {py == k} ({len(py)} / {len(k)} bayt)")
_ayni, _en, _n = glif_farki(b, banka.oku(k))
kontrol("Örnek + doğal sayfa profili (Caveat)", _ayni and _en <= 1 and b.stil.baytlar() == banka.oku(k).stil.baytlar(),
        f"bayt bayt {'aynı' if py == k else 'farklı'}; yazılış alfa farkı en çok {_en} ({_n} piksel); stil aynı")
if py != k:
    ilk = next(i for i in range(min(len(py), len(k))) if py[i] != k[i]) if any(
        py[i] != k[i] for i in range(min(len(py), len(k)))) else min(len(py), len(k))
    print("  ilk fark baytı:", ilk)

kb = banka.oku(k)
o2 = io.BytesIO()
kb.yaz(o2)
print(f"kotlin.klm Python'da okunup geri yazılınca aynı: {o2.getvalue() == k}; stil: {kb.stil}")
kontrol("Kotlin profili Python'da okunup yazılınca", o2.getvalue() == k, "bayt bayt aynı" if o2.getvalue() == k else "farklı")
print(bitler(kb.stil))


# --- 2) Yazıcı: Kotlin'in kâğıt gürültüsü birebir üretilir (normalde numpy'den gelir) ---
_son_kagit = {}
_asil_kagit = yazici._kagit_ciz


def kagit(en, boy, ayar, *a):
    rgb = _asil_kagit(en, boy, ayar, *a)
    _son_kagit["rgb"] = rgb
    _son_kagit["ayar"] = ayar
    _son_kagit["arg"] = a
    return rgb


class KotlinGurultulu(damga.KotlinRastgele):
    def atla(self, n):
        rgb = _son_kagit["rgb"]
        ayar = _son_kagit["ayar"]
        boy, en = rgb.shape[:2]
        assert n == en * boy
        g = np.fromiter((self.next_int(-2, 3) for _ in range(n)), np.int64, n).reshape(boy, en)
        kr, kg_, kb_ = yazici._rgb(yazici.KAGIT_RENGI)
        rgb[...] = np.stack([np.clip(c + g, 0, 255) for c in (kr, kg_, kb_)], -1).astype(np.uint8)
        if ayar.kagit == "CIZGILI":  # yazici._kagit_ciz'deki çizgiler, Kotlin gürültüsünün üstüne yeniden
            satir_yuk, ilk_taban, kenar = _son_kagit["arg"]
            F32 = np.float32
            a = F32(0.8)

            def karistir(sec, renk):
                p = rgb[sec].astype(F32)
                rgb[sec] = np.clip(np.floor(p * (F32(1) - a) + np.array(yazici._rgb(renk), F32) * a + F32(0.5)), 0, 255).astype(np.uint8)
            y = ilk_taban
            while y < boy - 2:
                karistir((int(np.floor(y + 0.5)), slice(None)), yazici.CIZGI_RENGI)
                y += satir_yuk
            karistir((slice(None), int(np.floor(kenar * 0.7 + 0.5))), yazici.KENAR_CIZGI_RENGI)


yazici._kagit_ciz = kagit
yazici.KotlinRastgele = KotlinGurultulu


def karsilastir(banka_, png, stilli, **ek):
    ayar = dict(tohum=7, damga=False, stil_kullan=stilli)
    ayar.update(ek)
    y = yazici.yaz(banka_, om.DENEME_METNI, YaziAyari(**ayar))
    p = np.asarray(y.goruntu).astype(int)
    kt = np.asarray(Image.open(dizin / png).convert("RGB")).astype(int)
    if p.shape != kt.shape:
        print(f"{png}: BOYUT FARKLI python {p.shape} kotlin {kt.shape}; satırlar {y.satir_metinleri}")
        kontrol(f"Çizim {png}", False, f"boyut farklı: python {p.shape}, kotlin {kt.shape}")
        return
    f = np.abs(p - kt)
    print(f"{png}: boyut {p.shape[1]}x{p.shape[0]}, en büyük fark {f.max()}, farklı piksel {(f.max(-1) > 0).sum()}"
          f" / {f.shape[0] * f.shape[1]}, >1 olan {(f.max(-1) > 1).sum()}")
    kontrol(f"Çizim {png}", f.max() <= 1, f"en büyük ton farkı {f.max()}, farklı piksel {(f.max(-1) > 0).sum()}")
    if f.max() > 1:
        Image.fromarray((np.clip(f.max(-1) * 40, 0, 255)).astype(np.uint8)).save(dizin / f"fark-{png}")


karsilastir(kb, "kotlin-stil.png", True)
karsilastir(kb, "kotlin-stilsiz.png", False)

# --- V4: yazılış modeli (aynı profilden, bileşenler bit bit) ve modelle yazım ---
if (dizin / "kotlin-model.txt").exists():
    from kalem import kalite, model as mdl

    pm = mdl.egit(kalite.kullanilacaklar(kb))
    satirlar = (dizin / "kotlin-model.txt").read_text().split("\n")
    k_cift = int(satirlar[0].split()[1])
    k_bil = [s_.split() for s_ in satirlar[1:] if s_.strip()]

    def bit(x):
        return format(struct.unpack(">q", struct.pack(">d", float(x)))[0] & 0xFFFFFFFFFFFFFFFF, "x")

    p_bil = [[bit(pm.varyanslar[k])] + [bit(v) for v in pm.bilesenler[k]] for k in range(len(pm.bilesenler))]
    ayni_model = pm.cift_sayisi == k_cift and p_bil == k_bil
    print(f"model: python {pm.cift_sayisi} çift {len(p_bil)} bileşen, kotlin {k_cift} çift {len(k_bil)} bileşen, bit bit aynı {ayni_model}")
    kontrol("Yazılış modeli (V4)", ayni_model, f"{k_cift} çift, {len(k_bil)} bileşen, bit bit aynı" if ayni_model else "farklı")
    karsilastir(kb, "kotlin-yeni.png", True, yeni_yazilislar=True)

# --- V5: vuruşlar (sıra, noktalar, kalınlık) SVG üzerinden ---
if (dizin / "kotlin-damga.txt").exists():
    kg, kb_, ko = (dizin / "kotlin-damga.txt").read_text().split()
    pg, pb, po = damga.denetle_olcekli(Image.open(dizin / "damga-yarim.png"))
    print(f"damga yarı boyut: kotlin güç {kg} ölçek {ko}; python güç {pg:.4f} ölçek {po:.5f}")
    kontrol("Damga, yarı boyuta küçültülmüş (K-29)", (kb_ == "true") == pb and pb and abs(float(kg) - pg) < 0.05 and abs(float(ko) - po) < 1e-3,
            f"güç {pg:.2f} / {float(kg):.2f}, ölçek {po:.3f}")
if (dizin / "kotlin-vurus.svg").exists():
    import re

    from kalem import vektor

    yv = yazici.yaz(kb, om.DENEME_METNI, YaziAyari(tohum=7, damga=False, vektor=True))
    p_svg = vektor.svg(yv.vuruslar, yv.goruntu.width, yv.goruntu.height, True, yv.dolgular)
    k_svg = (dizin / "kotlin-vurus.svg").read_text(encoding="utf-8")

    kv = [[[float(c) for c in nk.split(",")] for nk in sat.split(" ")[1:]] for sat in
          (dizin / "kotlin-vurus.txt").read_text().split("\n") if sat.strip()]
    ayni_yapi = len(kv) == len(yv.vuruslar)
    en_buyuk = 0.0
    if ayni_yapi:
        for v, k in zip(yv.vuruslar, kv):
            if v.x.size != len(k):
                ayni_yapi = False
                break
            for i, (x, y_, w) in enumerate(k):
                en_buyuk = max(en_buyuk, abs(float(v.x[i]) - x), abs(float(v.y[i]) - y_), abs(float(v.kalinlik[i]) - w))
    print(f"vuruşlar: python {len(yv.vuruslar)}, kotlin {len(kv)}, aynı yapı {ayni_yapi}, en büyük fark {en_buyuk:.3f} px;"
          f" SVG metni aynı {p_svg == k_svg}")
    if (dizin / "kotlin-dolgu.txt").exists():
        kd = [s_ for s_ in (dizin / "kotlin-dolgu.txt").read_text().split("\n") if s_.strip()]
        d_ayni = len(kd) == len(yv.dolgular)
        d_en = 0.0
        if d_ayni:
            for dl, sat in zip(yv.dolgular, kd):
                bas, govde = sat.split("|", 1)
                harf, koy = bas.split(" ")
                kk = [[[float(c) for c in nk.split(",")] for nk in k.split(" ")] for k in govde.split(";")] if govde else []
                if int(harf) != dl.harf or len(kk) != len(dl.konturlar) or abs(float(koy) - float(dl.koyuluk)) > 1e-3:
                    d_ayni = False
                    break
                for k, pk in zip(kk, dl.konturlar):
                    if len(k) * 2 != pk.size:
                        d_ayni = False
                        break
                    for i, (x, y_) in enumerate(k):
                        d_en = max(d_en, abs(float(pk[2 * i]) - x), abs(float(pk[2 * i + 1]) - y_))
                if not d_ayni:
                    break
        print(f"dolgular: python {len(yv.dolgular)}, kotlin {len(kd)}, aynı yapı {d_ayni}, en büyük fark {d_en:.3f} px")
        kontrol("Harf dolguları (vektör, K-27)", d_ayni and d_en <= 0.05,
                f"{len(kd)} katman, köşe köşe aynı, en büyük fark {d_en:.3f} px" if d_ayni else "farklı")
    kontrol("Vuruşlar ve çizim sırası (V5)", ayni_yapi and en_buyuk <= 0.05,
            f"{len(kv)} vuruş, nokta nokta aynı sıra, en büyük fark {en_buyuk:.3f} px" if ayni_yapi else "farklı")
if (dizin / "python-profil-kotlin.png").exists():
    karsilastir(b, "python-profil-kotlin.png", True)

# --- 3) Yalnızca örnek sayfa (stil var, kelime içi harf aralığı öğrenilmemiş), çizgili kâğıt, doğallık 1.5 ---
img = Image.open(dizin / "ornek.png")
t = banka.HarfBankasi("Caveat", banka.Onay("ORNEK_YAZI_TIPI", "Caveat", 0))
t.ekle(ayristirici.ayristir(GriGoruntu.argbden(img.width, img.height, argb(img)), om.METIN))
o = io.BytesIO()
t.yaz(o)
ko = (dizin / "kotlin-ornek.klm").read_bytes()
kt = banka.oku(ko)
print("örnek-yalnız stil python:", t.stil, "harf öğrenildi:", t.stil.harf_araligi_var)
print(bitler(t.stil))
print(bitler(kt.stil))
print(f"örnek-yalnız: python.klm == kotlin.klm: {o.getvalue() == ko}; stil baytları aynı: {t.stil.baytlar() == kt.stil.baytlar()}")
_ayni, _en, _n = glif_farki(t, kt)
kontrol("Yalnız örnek sayfa profili", _ayni and _en <= 1 and t.stil.baytlar() == kt.stil.baytlar(),
        f"yazılış alfa farkı en çok {_en} ({_n} piksel); stil aynı")
karsilastir(kt, "kotlin-ornek-stil.png", True, tohum=3, kagit="CIZGILI", dogallik=1.5)

# --- 4) V2.1 harf kalitesi: Kotlin'in kararları (kotlin-kalite.txt) ile Python'unkiler ---
from kalem import kalite  # noqa: E402

kayitlar = {}
for satir in (dizin / "kotlin-kalite.txt").read_text(encoding="utf-8").splitlines():
    ad, kod, i, kullan, sorunlar, bit, _ = satir.split(" ")
    kayitlar.setdefault(ad, []).append((chr(int(kod, 16)), int(i), kullan == "1", sorunlar, int(bit, 16)))
genel_ayni = True
genel_en_buyuk = 0.0
for ad, liste in kayitlar.items():
    pb = banka.oku(dizin / ad)
    d = kalite.degerlendir_banka(pb)
    py_say = sum(len(v) for v in d.values())
    farkli_karar, en_buyuk, ayni_bit = 0, 0.0, 0
    for c, i, kullan, sorunlar, bit in liste:
        x = d[c][i]
        ps = ",".join(s.name for s in x.sorunlar) or "-"
        kb_ = struct.unpack(">f", struct.pack(">I", bit))[0]
        pbit = struct.unpack(">I", struct.pack(">f", x.benzerlik))[0]
        ayni_bit += pbit == bit
        en_buyuk = max(en_buyuk, abs(x.benzerlik - kb_))
        if x.kullan != kullan or ps != sorunlar:
            farkli_karar += 1
            print(f"  FARKLI KARAR {ad} {c!r} {i}: kotlin {kullan} {sorunlar} / python {x.kullan} {ps}")
    ayni = farkli_karar == 0 and py_say == len(liste)
    genel_ayni &= ayni and en_buyuk <= 1e-4
    genel_en_buyuk = max(genel_en_buyuk, en_buyuk)
    ayrilan = sum(1 for v in d.values() for x in v if not x.kullan)
    print(f"kalite {ad}: {len(liste)} yazılış (python {py_say}), farklı karar {farkli_karar}, python ayrılan {ayrilan}, "
          f"benzerlik en büyük fark {en_buyuk:.2e}, bit bit aynı {ayni_bit}/{len(liste)}")
print(f"kalite kararları aynı ve benzerlik farkı <= 1e-4: {genel_ayni} (en büyük fark {genel_en_buyuk:.2e})")
kontrol("Harf kalitesi kararları (V2.1)", genel_ayni, f"benzerlik en büyük farkı {genel_en_buyuk:.1e}")

# Otomatik seçim açık/kapalı yazım (bozuk profil).
bz_ = banka.oku(dizin / "kotlin-bozuk.klm")
karsilastir(bz_, "kotlin-bozuk-secimli.png", True)
karsilastir(bz_, "kotlin-bozuk-tum.png", True, en_iyi_yazilislar=False)

# --- 5) V3 bitişik yazı: DancingScript sahte sayfası, sürüm 4 profil (bağ noktaları ve yönleri) ve bağlı yazım ---
if (dizin / "bitisik.png").exists():
    def _bit(v):
        return format(struct.unpack(">I", struct.pack(">f", v))[0], "08x")

    def _bag(p):
        return "-" if p is None else ",".join(_bit(v) for v in (p.x, p.y, p.kalinlik))

    img = Image.open(dizin / "bitisik.png")
    sb = ayristirici.ayristir(GriGoruntu.argbden(img.width, img.height, argb(img)), om.DOGAL)
    bb = banka.HarfBankasi("DancingScript", banka.Onay("ORNEK_YAZI_TIPI", "DancingScript", 0))
    bb.ekle(sb)
    o = io.BytesIO()
    bb.yaz(o)
    pyb = o.getvalue()
    (dizin / "python-bitisik.klm").write_bytes(pyb)
    kbb = (dizin / "kotlin-bitisik.klm").read_bytes()
    bagli = sum(1 for g in sb.glifler if g.giris is not None or g.cikis is not None)
    print(f"bitisik.png: satır {sb.basarili_satir}/{len(sb.satirlar)}, harf {len(sb.glifler)}, bağ noktalı {bagli}")
    satirlar_k = [l.split() for l in (dizin / "kotlin-bitisik.txt").read_text().splitlines() if l.startswith("satir")]
    satirlar_p = [["satir", str(r.sira), str(r.bulunan), "true" if r.basarili else "false"] for r in sb.satirlar]
    print(f"bitişik satır raporları aynı: {satirlar_k == satirlar_p}")
    kontrol("Bitişik sayfa satır eşleme (Dancing Script)", satirlar_k == satirlar_p)
    glif_k = [l.split() for l in (dizin / "kotlin-bitisik.txt").read_text().splitlines() if l.startswith("glif")]
    glif_p = [["glif", format(ord(g.karakter), "04X"), str(g.en), str(g.boy), _bit(g.taban_y), _bag(g.giris),
               _bag(g.cikis)] for g in sb.glifler]
    farkli = sum(1 for a_, b_ in zip(glif_k, glif_p) if a_ != b_) + abs(len(glif_k) - len(glif_p))
    print(f"bitişik kesimler (karakter, boyut, taban, bağ noktaları bit bit): kotlin {len(glif_k)} python {len(glif_p)}, "
          f"farklı {farkli}")
    kontrol("Bitişik kesimler ve bağ noktaları (Dancing Script)", farkli == 0, f"{len(glif_k)} kesim, farklı {farkli}")
    print(f"python-bitisik.klm == kotlin-bitisik.klm: {pyb == kbb} ({len(pyb)} / {len(kbb)} bayt, sürüm "
          f"{struct.unpack('>i', pyb[4:8])[0]} / {struct.unpack('>i', kbb[4:8])[0]})")
    kb3 = banka.oku(kbb)
    o3 = io.BytesIO()
    kb3.yaz(o3)
    print(f"kotlin-bitisik.klm Python'da okunup geri yazılınca aynı: {o3.getvalue() == kbb}")
    kontrol("Bitişik profil, sürüm 4 bağ yönlü (Dancing Script)", pyb == kbb and o3.getvalue() == kbb, f"{len(kbb)} bayt, bayt bayt aynı" if pyb == kbb else "farklı")
    karsilastir(kb3, "kotlin-bitisik-stil.png", True)
    karsilastir(kb3, "kotlin-bitisik-stilsiz.png", False)

# --- 6) 1.1: ikinci bitişik sayfa (Sacramento, büyük harf ve ç/ğ ağırlıklı metin) ---
if (dizin / "bitisik2.png").exists():
    img = Image.open(dizin / "bitisik2.png")
    metin2 = (dizin / "bitisik2-metin.txt").read_text()
    s2 = ayristirici.ayristir(GriGoruntu.argbden(img.width, img.height, argb(img)), metin2)
    b2 = banka.HarfBankasi("Sacramento", banka.Onay("ORNEK_YAZI_TIPI", "Sacramento", 0))
    b2.ekle(s2)
    o = io.BytesIO()
    b2.yaz(o)
    k2 = (dizin / "kotlin-bitisik2.klm").read_bytes()
    print(f"bitisik2.png: satır {s2.basarili_satir}/{len(s2.satirlar)}, harf {len(s2.glifler)}")
    print(f"python-bitisik2.klm == kotlin-bitisik2.klm: {o.getvalue() == k2} ({len(o.getvalue())} / {len(k2)} bayt)")
    kontrol("Bitişik profil (Sacramento, büyük harf ve ç/ğ)", o.getvalue() == k2, f"{len(s2.glifler)} kesim, {len(k2)} bayt")

# --- Eşlik tablosu ---
tablo = ["| Denetim | Sonuç | Ayrıntı |", "|---|---|---|"]
for ad, gecti, ayrinti in SONUC:
    tablo.append(f"| {ad} | {'aynı' if gecti else '**FARKLI**'} | {ayrinti} |")
gecen = sum(1 for _, g, _ in SONUC if g)
tablo.append(f"\n{gecen}/{len(SONUC)} denetim geçti. Ölçüt: profiller yazılış yazılış aynı (alfa farkı en çok 1), "
             "çizimler en çok 1 ton farklı, kararlar aynı.")
metin = "\n".join(tablo)
print("\n" + metin)
if len(sys.argv) > 3:
    Path(sys.argv[3]).write_text("## Kotlin–Python eşliği\n\n" + metin + "\n", encoding="utf-8")
sys.exit(0 if gecen == len(SONUC) else 1)
