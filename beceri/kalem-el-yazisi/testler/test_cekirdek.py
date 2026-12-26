"""Kalem Python çekirdeğinin testleri (Kotlin: CekirdekTest.kt). Yalnızca sentetik sayfalar kullanılır.

Çalıştırma: python3 -m pytest testler   ya da   python3 testler/test_cekirdek.py
"""
from __future__ import annotations

import functools
import io
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))

import numpy as np  # noqa: E402
from PIL import Image  # noqa: E402

import sahte  # noqa: E402
from kalem import ayristirici, banka, damga, fotograf, korumalar, yazici  # noqa: E402
from kalem import ornek_metin as om  # noqa: E402
from kalem import stil as stl  # noqa: E402
from kalem.goruntu import GriGoruntu  # noqa: E402
from kalem.yazici import YaziAyari  # noqa: E402

TOPLAM = sum(1 for c in om.METIN if not c.isspace())


def _ayristir(img):
    g, rapor = fotograf.hazirla(img)
    return ayristirici.ayristir(g, om.METIN), rapor


@functools.lru_cache(maxsize=None)
def kalam():
    s, _ = _ayristir(sahte.sayfa("Kalam", om.METIN, 11, sahte.HAFIF))
    b = banka.HarfBankasi("Kalam", banka.Onay("ORNEK_YAZI_TIPI", "Kalam", 0))
    b.ekle(s)
    return b, s


def test_ornek_sayfadan_tum_harfler_cikar():
    b, s = kalam()
    assert s.basarili_satir >= len(om.SATIRLAR) - 1, s.satirlar
    assert b.eksikler() == [], b.eksikler()
    assert len(b.glifler["ğ"]) >= 2


def test_kesilen_harfler_dogru_karaktere_atanir():
    _, s = kalam()
    oran = sahte.dogru_atanan("Kalam", s.glifler) / len(s.glifler)
    assert oran >= 0.95, oran
    assert len(s.glifler) >= 0.95 * TOPLAM


def test_uc_yazi_tipinde_temiz_sayfa():
    for yazar in ("Kalam", "Caveat", "PatrickHand"):
        s, _ = _ayristir(sahte.sayfa(yazar, om.METIN, 21, sahte.YOK))
        oran = sahte.dogru_atanan(yazar, s.glifler) / max(1, len(s.glifler))
        assert s.basarili_satir >= 9, (yazar, s.basarili_satir)
        assert oran >= 0.95, (yazar, oran)


def test_egimli_ve_golgeli_fotografta_da_ayrisir():
    s, _ = _ayristir(sahte.sayfa("PatrickHand", om.METIN, 12, sahte.KABA))
    assert s.basarili_satir >= len(om.SATIRLAR) - 2, s.basarili_satir
    assert abs(abs(s.egim_derece) - 3) <= 0.6, s.egim_derece


def test_masa_ustunde_egik_cekilen_fotografta_kagit_bulunur():
    foto = sahte.telefon_fotografi(sahte.sayfa("Kalam", om.METIN, 31), 7)
    s, rapor = _ayristir(foto)
    assert rapor.hata is None and rapor.kagit_kesildi, rapor.ozet
    assert s.basarili_satir >= 9, s.basarili_satir
    assert len(s.glifler) >= 0.9 * TOPLAM
    assert sahte.dogru_atanan("Kalam", s.glifler) / len(s.glifler) >= 0.9


def test_kareli_defter_kablo_ve_spiral_deliklerine_ragmen_ayrisir():
    foto = sahte.kareli_defter_fotografi(sahte.sayfa("Kalam", om.METIN, 4), 3)
    s, rapor = _ayristir(foto)
    assert rapor.hata is None, rapor.ozet
    assert not rapor.kagit_kesildi, "kadrajı dolduran kâğıtta perspektif düzeltilmemeli"
    assert s.basarili_satir >= 9, s.basarili_satir
    assert sahte.dogru_atanan("Kalam", s.glifler) / len(s.glifler) >= 0.9


def test_siyah_ve_bos_fotograf_reddedilir_los_oda_reddedilmez():
    assert fotograf.hazirla(Image.new("RGB", (300, 400), (5, 5, 5)))[1].hata is not None
    assert fotograf.hazirla(Image.new("RGB", (300, 400), (0x8A,) * 3))[1].hata is not None
    los = sahte.telefon_fotografi(sahte.sayfa("Caveat", om.METIN, 3), 9, karanlik=0.55)
    s, rapor = _ayristir(los)
    assert rapor.hata is None, rapor.ozet
    assert s.basarili_satir >= 8


def test_ekrani_dolduran_sayfa_kesilmez():
    _, rapor = fotograf.hazirla(sahte.sayfa("Kalam", om.METIN, 5, sahte.HAFIF))
    assert rapor.hata is None and not rapor.kagit_kesildi, rapor.ozet


def test_turkce_metin_eksiksiz_yazilir():
    b, _ = kalam()
    o = yazici.yaz(b, om.DENEME_METNI, YaziAyari(tohum=5))
    assert o.eksikler == [], o.eksikler
    koyu = int((np.asarray(o.goruntu)[..., 2] < 160).sum())
    assert koyu > 5000, koyu


def test_murekkep_katmani_ayni_boyutta_ve_saydam():
    b, _ = kalam()
    o = yazici.yaz(b, "merhaba dünya", YaziAyari(tohum=3, murekkep=(10, 20, 30)))
    assert o.murekkep_katmani.mode == "RGBA" and o.murekkep_katmani.size == o.goruntu.size
    k = np.asarray(o.murekkep_katmani)
    assert (k[..., :3] == (10, 20, 30)).all()
    assert k[..., 3].max() > 200 and (k[..., 3] == 0).mean() > 0.8
    g = np.asarray(o.goruntu).astype(int)
    assert (g[k[..., 3] > 240] < 60).all()  # tam mürekkep pikselleri koyu


def test_ayni_tohum_ayni_cikti_farkli_tohum_farkli_cikti():
    b, _ = kalam()
    a = np.asarray(yazici.yaz(b, "deneme yazısı", YaziAyari(tohum=1)).goruntu)
    b1 = np.asarray(yazici.yaz(b, "deneme yazısı", YaziAyari(tohum=1)).goruntu)
    c = np.asarray(yazici.yaz(b, "deneme yazısı", YaziAyari(tohum=2)).goruntu)
    assert np.array_equal(a, b1)
    assert not np.array_equal(a, c)


def test_eksik_harf_benzeriyle_doldurulur():
    b, _ = kalam()
    kisitli = banka.HarfBankasi("k", b.onay)
    for c, liste in b.glifler.items():
        if c not in ("ğ", "Ş"):
            for g in liste:
                kisitli.ekle(g)
    o = yazici.yaz(kisitli, "dağ Şile", YaziAyari())
    assert set(o.yedekler) == {"ğ", "Ş"}
    assert o.eksikler == []


def test_profil_dosyasi_gidip_gelir():
    b, _ = kalam()
    o = io.BytesIO()
    b.yaz(o)
    geri = banka.oku(o.getvalue())
    assert geri.glif_sayisi == b.glif_sayisi
    assert geri.onay == b.onay and geri.sayfa_sayisi == b.sayfa_sayisi
    g1, g2 = b.glifler["a"][0], geri.glifler["a"][0]
    assert np.array_equal(g1.alfa, g2.alfa) and g1.taban_y == g2.taban_y


def test_klm_bicimi_java_data_output_stream_ile_ayni():
    b = banka.HarfBankasi("Aİ", banka.Onay("KENDI_YAZIM", "Ş\u0000", 5))
    b.ekle([banka.Glif("ğ", 2, 1, [0, 255], 1.5, 2.0)])
    o = io.BytesIO()
    b.yaz(o)
    beklenen = bytes.fromhex(
        "4B4C4D31 00000001"  # sihir, sürüm
        "0003 41C4B0"  # writeUTF("Aİ")
        "000B 4B454E44495F59415A494D"  # writeUTF("KENDI_YAZIM")
        "0004 C59EC080"  # writeUTF("Ş\0"): değiştirilmiş UTF-8
        "0000000000000005 00000001 00000001"  # zaman, sayfa sayısı, glif sayısı
        "011F 0002 0001 3FC00000 40000000 0000 00FF"  # char, en, boy, tabanY, xY, sayfa, alfa
    )
    assert o.getvalue() == beklenen
    geri = banka.oku(beklenen)
    assert geri.ad == "Aİ" and geri.onay.kisi == "Ş\u0000" and geri.glifler["ğ"][0].alfa.tolist() == [[0, 255]]


def test_kotlin_rastgele_ile_ayni_dizi():
    # Değerler Kotlin'de kotlin.random.Random(1) ve Random(7) ile alındı.
    r = damga.KotlinRastgele(1)
    assert [r.next_int() for _ in range(3)] == [600123930, -1531902544, -527218591]
    r = damga.KotlinRastgele(7)
    assert r.next_int(5) == 1 and r.next_int(-2, 3) == 2
    assert r.next_double(1e-9, 1.0) == 0.5479703307583056 and r.next_double() == 0.363420303228124
    assert r.next_boolean() is True and abs(r.next_float() - 0.8213693) < 1e-6 and r.next_int(1000) == 822
    a, b = damga.KotlinRastgele(99), damga.KotlinRastgele(99)
    for _ in range(5000):
        a.next_int()
    b.atla(5000)
    assert a.next_int() == b.next_int()


def test_damga_bulunur_jpegde_kalir_damgasizda_yok():
    b, _ = kalam()
    img = yazici.yaz(b, om.DENEME_METNI, YaziAyari(tohum=9)).goruntu
    guc, bulundu = damga.denetle(img)
    assert bulundu and guc >= 7, guc
    assert damga.denetle(sahte.jpeg(img, 80))[1]
    assert damga.denetle(img.crop((13, 29, img.width - 27, img.height - 21)))[1]
    # K-29: küçültülmüş (ve sonra sıkıştırılmış) görselde de bulunur, ölçeği kestirilir.
    for o in (0.5, 0.7):
        k = img.resize((int(img.width * o), int(img.height * o)), Image.BILINEAR)
        guc_k, bulundu_k, olcek = damga.denetle_olcekli(sahte.jpeg(k, 80))
        assert bulundu_k and abs(olcek - o) < 0.01, (o, guc_k, olcek)
    damgasiz = yazici.yaz(b, om.DENEME_METNI, YaziAyari(tohum=9, damga=False)).goruntu
    assert not damga.denetle(damgasiz)[1]
    assert not damga.denetle(damgasiz.resize((damgasiz.width // 2, damgasiz.height // 2), Image.BILINEAR))[1]
    assert not damga.denetle(sahte.sayfa("Caveat", om.METIN, 4, sahte.HAFIF))[1]


def test_png_metin_kaydi_eklenir_ve_okunur():
    b, _ = kalam()
    o = io.BytesIO()
    yazici.yaz(b, "merhaba", YaziAyari()).goruntu.save(o, "PNG")
    png = o.getvalue()
    assert damga.png_kaydi_oku(png) is None
    etiketli = damga.png_kaydi_ekle(png)
    assert damga.png_kaydi_oku(etiketli) == damga.PNG_DEGER
    Image.open(io.BytesIO(etiketli)).load()  # hâlâ geçerli PNG


def test_korumalar_imza_ve_isim_reddeder():
    for m in ("Ahmet Yılmaz", "Ayşe Nur Demir", "benim imzam bu", "   ", "İMZA", "IMZA", "Bir SIGNATURE örneği", "paraf at"):
        assert korumalar.metin_uygun_mu(m) is not None, m
    for m in ("Merhaba", "Bugün hava çok güzel.", "alışveriş listesi", "Ali"):
        assert korumalar.metin_uygun_mu(m) is None, m
    assert korumalar.metin_uygun_mu("a" * 3001) is not None
    assert korumalar.onay_gecerli_mi(banka.Onay("IZINLI_BASKASI", " ", 0)) is not None
    assert korumalar.onay_gecerli_mi(banka.Onay("KENDI_YAZIM", "", 0)) is None


def test_stil_profil_dosyasinda_saklanir_ve_stilsiz_profil_eski_surumde_kalir():
    b, _ = kalam()
    st = b.stil
    assert st is not None
    o = io.BytesIO()
    b.yaz(o)
    bayt = o.getvalue()
    assert int.from_bytes(bayt[4:8], "big") == 2
    geri = banka.oku(bayt)
    assert geri.stil is not None
    assert str(geri.stil) == str(st) and geri.stil == st and geri.stil.sag == st.sag
    o2 = io.BytesIO()
    geri.yaz(o2)
    assert o2.getvalue() == bayt

    eski = banka.HarfBankasi(b.ad, b.onay)
    for liste in b.glifler.values():
        for g in liste:
            eski.ekle(g)
    o3 = io.BytesIO()
    eski.yaz(o3)
    assert int.from_bytes(o3.getvalue()[4:8], "big") == 1
    assert banka.oku(o3.getvalue()).stil is None


def test_stil_birlestir_saglam_istatistik():
    assert stl.ortanca([3.0, 1.0, 2.0]) == 2.0 and stl.ortanca([4.0, 1.0, 2.0, 3.0]) == 2.5
    assert stl.sapma([1.0, 2.0]) is None
    assert abs(stl.sapma([1.0, 2.0, 3.0, 100.0]) - 1.4826) < 1e-6  # aykırı değer sapmayı şişirmez


# --- V2 ölçümü (Kotlin: StilKarsilastirma) ---------------------------------------

def _uretilen_stil(b, metin, stil_kullan, tohum):
    """Profille metni yazar, çıktıyı yeniden ayrıştırır, ölçülen stili döndürür."""
    y = yazici.yaz(b, metin, YaziAyari(sayfa_eni=2200, x_yukseklik=34.0, tohum=tohum, damga=False, stil_kullan=stil_kullan))
    s = ayristirici.ayristir(GriGoruntu.pilden(y.goruntu), "\n".join(y.satir_metinleri))
    return stl.birlestir([s.stil_olcumu])


def _ozellikler(gercek, uretilen):
    l = [
        ("Kelime/harf boşluğu", gercek.kelime_araligi, uretilen.kelime_araligi),
        ("Boşluk oynaması", gercek.kelime_araligi_sapma, uretilen.kelime_araligi_sapma),
        ("Taban oynaması", gercek.taban_sapma, uretilen.taban_sapma),
        ("Satır eğimi oynaması", gercek.satir_egimi_sapma, uretilen.satir_egimi_sapma),
        ("Satır aralığı", gercek.satir_araligi, uretilen.satir_araligi),
        ("Satır başı oynaması", gercek.sol_kenar_sapma, uretilen.sol_kenar_sapma),
    ]
    if gercek.harf_araligi_var and uretilen.harf_araligi_var:
        l.append(("Kelime içi harf aralığı", gercek.harf_araligi, uretilen.harf_araligi))
        l.append(("Harf aralığı oynaması", gercek.harf_araligi_sapma, uretilen.harf_araligi_sapma))
    return l


def _ortalama(gercek, uretilenler):
    hepsi = [_ozellikler(gercek, u) for u in uretilenler if u is not None]
    n = min(len(h) for h in hepsi)
    return [(hepsi[0][i][0], hepsi[0][i][1], sum(h[i][2] for h in hepsi) / len(hepsi)) for i in range(n)]


def _fark(o):
    return abs(o[2] - o[1]) / max(abs(o[1]), 0.1)


def test_v2_harf_araligini_dogal_sayfadan_ogrenir():
    y = "Kalam"
    s, _ = _ayristir(sahte.sayfa(y, om.METIN, 21, sahte.HAFIF, harf_boslugu=0.5))
    b = banka.HarfBankasi(y, banka.Onay("ORNEK_YAZI_TIPI", y, 0))
    b.ekle(s)
    assert not b.stil.harf_araligi_var, "örnek sayfada kelime içi harf aralığı yok"
    g, _ = fotograf.hazirla(sahte.sayfa(y, om.DOGAL, 22, sahte.HAFIF, harf_boslugu=0.5))
    b.ekle(ayristirici.ayristir(g, om.DOGAL))
    assert b.stil.harf_araligi_var, str(b.stil)

    # "Gerçek": aynı yazarın aynı ayarla, başka tohumla yazdığı bağımsız doğal sayfa.
    g, _ = fotograf.hazirla(sahte.sayfa(y, om.DOGAL, 23, sahte.HAFIF, harf_boslugu=0.5))
    gercek = stl.birlestir([ayristirici.ayristir(g, om.DOGAL).stil_olcumu])
    v1 = _ortalama(gercek, [_uretilen_stil(b, om.DENEME_METNI, False, t) for t in (1, 2, 3)])
    v2 = _ortalama(gercek, [_uretilen_stil(b, om.DENEME_METNI, True, t) for t in (1, 2, 3)])
    harf_v2 = next(o for o in v2 if o[0] == "Kelime içi harf aralığı")
    assert _fark(harf_v2) < 0.25, f"V2 harf aralığı {harf_v2[2]} / gerçek {harf_v2[1]}"
    f1 = sum(_fark(o) for o in v1) / len(v1)
    f2 = sum(_fark(o) for o in v2) / len(v2)
    assert f2 < f1, (f2, f1)


def test_stilsiz_ayar_stili_yok_sayar():
    b, _ = kalam()
    stilsiz = banka.HarfBankasi(b.ad, b.onay)
    for liste in b.glifler.values():
        for g in liste:
            stilsiz.ekle(g)
    a = np.asarray(yazici.yaz(b, "deneme yazısı", YaziAyari(tohum=4, damga=False, stil_kullan=False)).goruntu)
    c = np.asarray(yazici.yaz(stilsiz, "deneme yazısı", YaziAyari(tohum=4, damga=False)).goruntu)
    assert np.array_equal(a, c)


def test_satir_esleme_atlamalari_yonetir():
    # Fazladan bir gürültü satırı ve bir eksik satır.
    assert ayristirici.satir_esle([18, 2, 14, 18], [18, 14, 18, 10]) == [0, 2, 3, -1]


# --- V3: bitişik yazı ------------------------------------------------------------------------------------------

def _bitisik_sayfa(metin: str, boyut: float = 64.0) -> Image.Image:
    """Bitişik (OFL DancingScript) sahte sayfa: kelimeler yazı tipinin kendi bağlarıyla, satır satır."""
    from PIL import ImageDraw

    font = sahte.yazi_tipi("DancingScript", boyut)
    satirlar = metin.split("\n")
    sy = int(boyut * 2.1)
    img = Image.new("RGB", (1900, sy * (len(satirlar) + 1) + 100), (250, 249, 245))
    d = ImageDraw.Draw(img)
    for i, s in enumerate(satirlar):
        d.text((100, 70 + sy * (i + 1) - sy * 0.3), s, font=font, fill=(28, 40, 110), anchor="ls")
    return img


@functools.lru_cache(maxsize=None)
def bitisik():
    s = ayristirici.ayristir(GriGoruntu.pilden(_bitisik_sayfa(om.DOGAL)), om.DOGAL)
    b = banka.HarfBankasi("DancingScript", banka.Onay("ORNEK_YAZI_TIPI", "DancingScript", 0))
    b.ekle(s)
    return b, s


def test_bitisik_sayfa_harflere_bolunur_ve_bag_noktalari_kaydedilir():
    b, s = bitisik()
    toplam = sum(1 for c in om.DOGAL if not c.isspace())
    assert s.basarili_satir == len(om.DOGAL_SATIRLAR)
    assert len(s.glifler) == toplam
    bagli = [g for g in s.glifler if g.giris is not None or g.cikis is not None]
    assert len(bagli) >= 0.8 * toplam
    # Bağ noktaları glif pikseli cinsinden ve hepsi glifin kutusunda (dışına düşenler yok sayılır).
    noktalar = [(g, p) for g in bagli for p in (g.giris, g.cikis) if p is not None]
    assert all(0 <= p.x < g.en and 0 <= p.y < g.boy and p.kalinlik > 0 for g, p in noktalar)


def test_v4_profil_gidip_gelir_bag_noktalari_ve_yonleri_korunur():
    b, _ = bitisik()
    o = io.BytesIO()
    b.yaz(o)
    bayt = o.getvalue()
    assert int.from_bytes(bayt[4:8], "big") == 4
    # 1.3: bağ yönleri öğrenilmiş (çoğu bağda) ve 70°'den dik değil.
    yonler = [float(p.yon) for v in b.glifler.values() for g in v for p in (g.giris, g.cikis) if p is not None]
    bilinen = [y for y in yonler if not np.isnan(y)]
    assert len(bilinen) >= 0.7 * len(yonler)
    assert all(abs(y) < 1.5 for y in bilinen)
    geri = banka.oku(bayt)
    assert geri.stil == b.stil and geri.glif_sayisi == b.glif_sayisi
    for c, liste in b.glifler.items():
        for g, h in zip(liste, geri.glifler[c]):
            assert g.giris == h.giris and g.cikis == h.cikis
            assert np.array_equal(g.alfa, h.alfa)
    o2 = io.BytesIO()
    geri.yaz(o2)
    assert o2.getvalue() == bayt

    # Stilsiz ama bağ noktalı profil de sürüm 4 (stil yok bayrağıyla).
    stilsiz = banka.oku(bayt)
    stilsiz.stil = None
    o3 = io.BytesIO()
    stilsiz.yaz(o3)
    assert int.from_bytes(o3.getvalue()[4:8], "big") == 4
    g3 = banka.oku(o3.getvalue())
    assert g3.stil is None and sum(1 for v in g3.glifler.values() for g in v if g.cikis is not None) > 0


def test_yonsuz_bag_noktalari_surum_3_yazilir_ve_eski_profil_acilir():
    # 1.3 öncesi (sürüm 3) profiller açılmaya devam eder; yönsüz bağlar yatay çizilir.
    b, _ = bitisik()
    eski = banka.oku(_baytlar(b))
    for liste in eski.glifler.values():
        for g in liste:
            for ad in ("giris", "cikis"):
                p = getattr(g, ad)
                if p is not None:
                    setattr(g, ad, banka.BagNoktasi(p.x, p.y, p.kalinlik))
    bayt = _baytlar(eski)
    assert int.from_bytes(bayt[4:8], "big") == 3
    geri = banka.oku(bayt)
    assert all(np.isnan(p.yon) for v in geri.glifler.values() for g in v for p in (g.giris, g.cikis) if p is not None)
    assert _baytlar(geri) == bayt
    r = yazici.yaz(geri, "bugün parkta", YaziAyari(tohum=5, damga=False))
    assert not r.eksikler


def test_bag_noktasi_yoksa_eski_surumler_yazilir():
    b, _ = bitisik()
    duz = banka.oku(_baytlar(b))
    for liste in duz.glifler.values():
        for g in liste:
            g.giris = g.cikis = None
    assert int.from_bytes(_baytlar(duz)[4:8], "big") == 2
    duz.stil = None
    bayt = _baytlar(duz)
    assert int.from_bytes(bayt[4:8], "big") == 1
    assert _baytlar(banka.oku(bayt)) == bayt


def _baytlar(b) -> bytes:
    o = io.BytesIO()
    b.yaz(o)
    return o.getvalue()


def test_bitisik_profille_harfler_bag_cizgisiyle_yazilir():
    b, _ = bitisik()
    metin = "bugün parkta yürüdük"
    ayar = YaziAyari(tohum=5, damga=False)
    bagli = yazici.yaz(b, metin, ayar)
    # Aynı profilin bağ noktaları silinince çıktı farklı (bağlar ve harf dizilişi), yine de eksiksiz.
    duz = banka.oku(_baytlar(b))
    for liste in duz.glifler.values():
        for g in liste:
            g.giris = g.cikis = None
    ayrik = yazici.yaz(duz, metin, ayar)
    assert not bagli.eksikler and not ayrik.eksikler
    assert bagli.satir_metinleri == ayrik.satir_metinleri == [metin]
    a = np.asarray(bagli.goruntu)
    c = np.asarray(ayrik.goruntu)
    assert a.shape == c.shape and not np.array_equal(a, c)
    # Bağlı yazıda kelimeler daha sıkı: mürekkebin yatay kapladığı alan ayrık yazıdakinden küçük.
    def murekkep_eni(r):
        sutun = (np.asarray(r.murekkep_katmani)[..., 3] > 60).any(axis=0)
        i = np.flatnonzero(sutun)
        return i[-1] - i[0]
    assert murekkep_eni(bagli) < murekkep_eni(ayrik)


if __name__ == "__main__":
    hatali = 0
    for ad, f in list(globals().items()):
        if ad.startswith("test_") and callable(f):
            t = time.time()
            try:
                f()
                print(f"GEÇTİ  {ad} ({time.time() - t:.1f} sn)")
            except Exception as e:  # noqa: BLE001
                hatali += 1
                print(f"KALDI  {ad}: {type(e).__name__}: {e}")
    sys.exit(1 if hatali else 0)


# --- 1.1: kör test aracı ---------------------------------------------------------------------------------------

def test_kor_test_pdf_ve_anahtar(tmp_path):
    import json

    from pypdf import PdfReader

    from kalem import kor_test

    b, _ = bitisik()
    metin = "Annem bahçede çiçek dikerken\nben kitap okudum.\nÇocuklar parkta top oynuyor."
    foto = _bitisik_sayfa(metin)
    liste = kor_test.hazirla(b, foto, metin, tohum=4)
    assert len(liste) == 6 and sum(s.gercek for s in liste) == 3
    assert all(s.goruntu.height == kor_test.SATIR_YUKSEKLIGI_PX for s in liste)
    # Gerçek ve üretilmiş satır aynı biçimde: tek kanal, beyaz zemin, aynı mürekkep tonu.
    for s in liste:
        a = np.asarray(s.goruntu)
        assert a.max() == 255 and a.min() >= kor_test.MUREKKEP - 1
    pdf, anahtar = tmp_path / "kor.pdf", tmp_path / "anahtar.json"
    kor_test.pdf_yaz(liste, pdf, anahtar)
    assert len(PdfReader(str(pdf)).pages) >= 1
    a = json.loads(anahtar.read_text(encoding="utf-8"))
    uretilmis = {s["no"] for s in a["satirlar"] if not s["gercek"]}
    # Hepsini bilen kişi: karışma 0; hiçbirini "üretilmiş" demeyen: karışma %100.
    assert kor_test.puanla(a, uretilmis)["dogruluk"] == 1.0 and kor_test.puanla(a, uretilmis)["karisma"] == 0.0
    assert kor_test.puanla(a, set())["karisma"] == 1.0
    try:
        kor_test.puanla(a, {99})
        raise AssertionError("olmayan numara kabul edildi")
    except kor_test.KorTestHatasi:
        pass


def test_kor_test_satir_sayisi_tutmazsa_hata():
    from kalem import kor_test

    b, _ = bitisik()
    foto = _bitisik_sayfa("Annem bahçede çiçek dikerken\nben kitap okudum.")
    try:
        kor_test.hazirla(b, foto, "tek satır")
        raise AssertionError("satır sayısı tutmadığı halde kabul edildi")
    except kor_test.KorTestHatasi as e:
        assert "2 satır" in str(e)


def test_v4_yazilis_modeli_yeni_yazilis_uretir():
    from kalem import benzerlik, kalite
    from kalem import model as mdl

    b, _ = kalam()
    glifler = kalite.kullanilacaklar(b)
    m = mdl.egit(glifler)
    assert m is not None and m.cift_sayisi >= mdl.EN_AZ_CIFT and m.bilesenler
    assert all(a >= c for a, c in zip(m.varyanslar, m.varyanslar[1:]))
    g = glifler["a"][0]
    z = [1.5] + [0.5] * (len(m.bilesenler) - 1)
    yeni = m.uret(g, m.bukulme(z, 0.5))
    s = benzerlik.ncc(benzerlik.vektor(g), benzerlik.vektor(yeni))
    assert 0.8 <= s <= 0.999
    metin = "Yarın saat dokuzda buluşalım"
    r1 = yazici.yaz(b, metin, YaziAyari(damga=False, tohum=9, yeni_yazilislar=True))
    r2 = yazici.yaz(b, metin, YaziAyari(damga=False, tohum=9, yeni_yazilislar=True))
    r0 = yazici.yaz(b, metin, YaziAyari(damga=False, tohum=9))
    assert not r1.eksikler
    assert np.array_equal(np.asarray(r1.goruntu), np.asarray(r2.goruntu))
    assert not np.array_equal(np.asarray(r1.goruntu), np.asarray(r0.goruntu))
    assert mdl.egit({c: l[:1] for c, l in glifler.items()}) is None


def test_v5_vuruslar_svg_ve_vektor_pdf():
    from kalem import vektor, vurus

    b, _ = kalam()
    g = b.glifler["k"][0]
    v = vurus.cikar(g)
    assert v and all(len(x.noktalar) >= 1 for x in v)
    # İlk vuruş "k"nin gövdesi: yukarıdan aşağı.
    assert v[0].noktalar[0].y < v[0].noktalar[-1].y
    r = yazici.yaz(b, "Kalem 2", YaziAyari(damga=False, tohum=3, vektor=True))
    assert len(r.vuruslar) >= 6
    svg = vektor.svg(r.vuruslar, r.goruntu.width, r.goruntu.height, True, r.dolgular)
    assert svg.startswith("<?xml") and "<path" in svg and "yapay" in svg
    # K-27: harfler dolu katmanlarla (açıktan koyuya, aynı harf aynı numara).
    assert r.dolgular and 'fill-rule="evenodd"' in svg
    assert all(d.konturlar and all(k.size >= 6 for k in d.konturlar) for d in r.dolgular)
    pdf = vektor.pdf(r.vuruslar, r.goruntu.width, r.goruntu.height, False, r.dolgular)
    assert b"f*\n" in pdf
    assert pdf.startswith(b"%PDF-1.4") and pdf.rstrip().endswith(b"%%EOF")
    import pypdf
    sayfa = pypdf.PdfReader(io.BytesIO(pdf)).pages[0]
    assert abs(float(sayfa.mediabox.width) - 595.28) < 0.01
    r0 = yazici.yaz(b, "Kalem 2", YaziAyari(damga=False, tohum=3))
    assert not r0.vuruslar and not r0.dolgular and np.array_equal(np.asarray(r0.goruntu), np.asarray(r.goruntu))


def test_kor_test_kareli_defterde_ve_ayni_sayfadan():
    """Kareli kâğıtta kâğıt çizgileri satır sayılmaz; profil aynı fotoğraftan, satır dışarıda bırakılarak kurulur."""
    from kalem import kor_test

    foto = sahte.kareli_defter_fotografi(sahte.sayfa("Caveat", om.METIN, 5), 9)
    secim = [0, 6, 8]
    liste = kor_test.hazirla(None, foto, om.METIN, tohum=3, secim=secim)
    assert len(liste) == 6 and sum(s.gercek for s in liste) == 3
    assert sorted(s.metin for s in liste if s.gercek) == sorted(om.SATIRLAR[i] for i in secim)
    try:
        kor_test.hazirla(None, foto, om.METIN, secim=[1])  # q w x sayfada yalnızca 2. satırda
        raise AssertionError("tek geçen harfli satır kabul edildi")
    except kor_test.KorTestHatasi:
        pass
