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
from kalem.yazici import YaziAyari  # noqa: E402

TOPLAM = sum(1 for c in om.METIN if not c.isspace())


def _ayristir(img):
    g, rapor = fotograf.hazirla(img)
    return ayristirici.ayristir(g, om.METIN), rapor


@functools.lru_cache(maxsize=None)
def kalam():
    s, _ = _ayristir(sahte.sayfa("Kalam", om.METIN, 11, sahte.HAFIF))
    b = banka.HarfBankasi("Kalam", banka.Onay("ORNEK_YAZI_TIPI", "Kalam", 0))
    b.ekle(s.glifler)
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
    assert not damga.denetle(yazici.yaz(b, om.DENEME_METNI, YaziAyari(tohum=9, damga=False)).goruntu)[1]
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


def test_satir_esleme_atlamalari_yonetir():
    # Fazladan bir gürültü satırı ve bir eksik satır.
    assert ayristirici.satir_esle([18, 2, 14, 18], [18, 14, 18, 10]) == [0, 2, 3, -1]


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
