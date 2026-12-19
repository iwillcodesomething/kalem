"""V2.1 harf kalitesi testleri (Kotlin: CekirdekTest.kaliteBozukYazilisiAyirirTemizSayfadaNeredeyseHicAyirmaz),
elle çıkarma (HarfBankasi.cikar) ve komut satırındaki harfler / cikar komutları. Yalnızca sentetik sayfalar.
"""
from __future__ import annotations

import io
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "betikler"))

import numpy as np  # noqa: E402
import pytest  # noqa: E402
from PIL import Image  # noqa: E402

import kalem_cli  # noqa: E402
import sahte  # noqa: E402
from kalem import ayristirici, banka, benzerlik, kalite, yazici  # noqa: E402
from kalem import ornek_metin as om  # noqa: E402
from kalem.goruntu import GriGoruntu  # noqa: E402
from kalem.kalite import Sorun  # noqa: E402
from kalem.yazici import YaziAyari  # noqa: E402
from test_cekirdek import kalam  # noqa: E402


def _bozuk(g, alfa=None, taban_y=None, xy=None):
    return banka.Glif(g.karakter, g.en, g.boy, g.alfa if alfa is None else alfa,
                      g.taban_y if taban_y is None else taban_y, g.x_yukseklik if xy is None else xy, g.sayfa)


def _bozuk_banka():
    """Kalam profilinin kopyası; noktası kesilmiş i, yarı boyda a, satırdan yukarı kaymış e ile."""
    b, _ = kalam()
    i0 = b.glifler["i"][0]
    x0, y0, x1, y1 = kalite.murekkep_kutusu(i0)
    noktasiz = i0.alfa.copy()
    # En üstteki parçayı (nokta) sil: gövdenin üstüne kadar olan satırlar.
    govde_ustu = next(y for y in range(y0, y1) if not (i0.alfa[y] > 25).any())
    noktasiz[: govde_ustu + 1] = 0
    a0 = b.glifler["a"][0]
    kucuk_a = _bozuk(a0, xy=a0.x_yukseklik * 2)
    e0 = b.glifler["e"][0]
    kaymis_e = _bozuk(e0, taban_y=e0.taban_y - 0.8 * e0.x_yukseklik)
    t = banka.HarfBankasi("t", b.onay)
    for liste in b.glifler.values():
        for g in liste:
            t.ekle(g)
    t.stil = b.stil
    t.glifler["i"][0] = _bozuk(i0, alfa=noktasiz)
    t.glifler["a"][0] = kucuk_a
    t.glifler["e"][0] = kaymis_e
    return t, kucuk_a, kaymis_e


def test_kalite_temiz_sayfalarda_neredeyse_hic_ayirmaz():
    # Temiz sayfa: altı yazarda ayrılan yazılış oranı küçük olmalı (doğal fark bozukluk sayılmamalı).
    ayrilan = toplam = 0
    for i, y in enumerate(sahte.YAZARLAR):
        s = ayristirici.ayristir(GriGoruntu.pilden(sahte.sayfa(y, om.METIN, 40 + i, sahte.HAFIF)), om.METIN)
        b = banka.HarfBankasi(y, banka.Onay("ORNEK_YAZI_TIPI", y, 0))
        b.ekle(s)
        for d in kalite.degerlendir_banka(b).values():
            toplam += len(d)
            ayrilan += sum(1 for x in d if not x.kullan)
    assert ayrilan * 100 <= toplam * 3, f"temiz sayfalarda ayrılan {ayrilan} / {toplam}"


def test_kalite_bozuk_yazilisi_ayirir():
    b, _ = kalam()
    t, kucuk_a, kaymis_e = _bozuk_banka()
    d = kalite.degerlendir_banka(t)
    assert d["i"][0].sorunlar == (Sorun.PARCA,)
    assert d["a"][0].sorunlar == (Sorun.BOY,)
    assert d["e"][0].sorunlar == (Sorun.TABAN,)
    k = kalite.kullanilacaklar(t)
    assert all(g is not kucuk_a for g in k["a"]) and all(g is not kaymis_e for g in k["e"])
    assert len(k["a"]) == len(b.glifler["a"]) - 1
    assert Sorun.PARCA.aciklama == "parçası eksik ya da fazla"


def test_kalite_en_az_bir_yazilis_kalir_ve_az_yazilista_karar_vermez():
    b, _ = kalam()
    a = b.glifler["a"]
    # Hepsi bozuk: en az sorunlu (eşitlikte en benzer) olan kalır.
    hepsi = [_bozuk(g, xy=g.x_yukseklik * (1 + 2 * i)) for i, g in enumerate(a)]
    d = kalite.degerlendir(hepsi)
    assert sum(x.kullan for x in d) >= 1
    # İkiden az yazılışta herkes kullanılır.
    assert all(x.kullan and x.benzerlik == 1.0 for x in kalite.degerlendir(a[:2]))


def test_benzerlik_ayni_glif_bir_farkli_harf_daha_dusuk():
    b, _ = kalam()
    a, o = b.glifler["a"][0], b.glifler["o"][0]
    va = benzerlik.vektor(a)
    assert va.dtype == np.float32 and va.shape == (32 * 32,)
    assert abs(benzerlik.ncc(va, va) - 1) < 1e-6
    assert benzerlik.ncc(va, benzerlik.vektor(b.glifler["a"][1])) > benzerlik.ncc(va, benzerlik.vektor(o)) - 0.3
    # Test yardımcısındaki (sahte.vektor) bağımsız yazımla aynı vektör (toplama sırası dışında).
    assert np.abs(va - sahte.vektor(a)).max() < 1e-5
    assert benzerlik.ncc(np.zeros(1024, np.float32), va) == 0.0


def test_cikar_son_yazilisi_cikarmaz():
    b, _ = kalam()
    t, _, _ = _bozuk_banka()
    n = len(b.glifler["a"])
    assert t.cikar("a", 0)
    assert len(t.glifler["a"]) == n - 1
    assert not t.cikar("a", 5) and not t.cikar("a", -1) and not t.cikar("Q", 0)
    while len(t.glifler["a"]) > 1:
        assert t.cikar("a", 0)
    assert not t.cikar("a", 0)
    assert len(t.glifler["a"]) == 1


def test_yazici_en_iyi_yazilislar():
    b, _ = kalam()
    # Hiçbir yazılış ayrılmıyorsa açık ya da kapalı aynı sonucu verir (rastgele sayı sırası değişmez).
    assert all(x.kullan for d in kalite.degerlendir_banka(b).values() for x in d)
    a1 = np.asarray(yazici.yaz(b, "aaa eee iii", YaziAyari(tohum=6, damga=False)).goruntu)
    a2 = np.asarray(yazici.yaz(b, "aaa eee iii", YaziAyari(tohum=6, damga=False, en_iyi_yazilislar=False)).goruntu)
    assert np.array_equal(a1, a2)
    # Bozuk yazılış varken açık ve kapalı farklıdır; açıkken bozuk yazılışlarsız banka ile aynıdır.
    t, kucuk_a, kaymis_e = _bozuk_banka()
    temiz = banka.HarfBankasi("temiz", t.onay)
    temiz.stil = t.stil
    k = kalite.kullanilacaklar(t)
    for liste in k.values():
        for g in liste:
            temiz.ekle(g)
    metin = "aaaa eeee iiii aei"
    acik = np.asarray(yazici.yaz(t, metin, YaziAyari(tohum=6, damga=False)).goruntu)
    kapali = np.asarray(yazici.yaz(t, metin, YaziAyari(tohum=6, damga=False, en_iyi_yazilislar=False)).goruntu)
    elle = np.asarray(yazici.yaz(temiz, metin, YaziAyari(tohum=6, damga=False, en_iyi_yazilislar=False)).goruntu)
    assert not np.array_equal(acik, kapali)
    assert np.array_equal(acik, elle)


# --- Komut satırı ------------------------------------------------------------------

@pytest.fixture
def bozuk_profil(tmp_path):
    t, _, _ = _bozuk_banka()
    yol = tmp_path / "p.klm"
    t.yaz(str(yol))
    return yol, t


def test_cli_harfler_gorsel_ve_liste(bozuk_profil, tmp_path, capsys):
    yol, t = bozuk_profil
    png = tmp_path / "harfler.png"
    kalem_cli.main(["harfler", str(yol), "--cikti", str(png)])
    cikti = capsys.readouterr().out
    img = Image.open(png)
    assert img.width >= 600 and img.height >= 500 and img.getextrema()[0][0] < 100
    assert "i1: parçası eksik ya da fazla" in cikti
    assert "a1: boyu diğerlerinden çok farklı" in cikti
    assert "e1: satır çizgisinden kaymış" in cikti
    assert f"Otomatik ayrılan: 3 / {t.glif_sayisi} yazılış" in cikti


def test_cli_cikar_yazilislari_cikarir_stili_korur(bozuk_profil, tmp_path, capsys):
    yol, t = bozuk_profil
    yeni = tmp_path / "yeni.klm"
    n_a, n_e = len(t.glifler["a"]), len(t.glifler["e"])
    a2 = t.glifler["a"][1]
    kalem_cli.main(["cikar", str(yol), "a:1", "a:3", "e:1", "--cikti", str(yeni)])
    assert "kalan" in capsys.readouterr().out
    g = banka.oku(str(yeni))
    assert len(g.glifler["a"]) == n_a - 2 and len(g.glifler["e"]) == n_e - 1
    # Numaralar görseldeki gibi: a1 ve a3 gitti, a2 kaldı.
    assert np.array_equal(g.glifler["a"][0].alfa, a2.alfa)
    assert g.stil is not None and g.stil.baytlar() == t.stil.baytlar()
    assert int.from_bytes(yeni.read_bytes()[4:8], "big") == 2
    assert banka.oku(str(yol)).glif_sayisi == t.glif_sayisi  # --cikti verilince girdi değişmez
    # --cikti yoksa girdinin üzerine yazılır.
    kalem_cli.main(["cikar", str(yol), "i1"])  # görseldeki yazım (i1 = i:1) da olur
    assert len(banka.oku(str(yol)).glifler["i"]) == len(t.glifler["i"]) - 1


def test_cli_cikar_son_yazilisi_ve_hatali_istegi_reddeder(bozuk_profil, capsys):
    yol, t = bozuk_profil
    once = yol.read_bytes()
    hepsi = [f"a:{k + 1}" for k in range(len(t.glifler["a"]))]
    for istek in (hepsi, ["a:99"], ["a0"], ["a:0"], ["ab:1"], ["a"], ["Q:1"]):
        with pytest.raises(SystemExit) as h:
            kalem_cli.main(["cikar", str(yol), *istek])
        assert h.value.code == 2
    hata = capsys.readouterr().err
    assert "son yazılışı çıkarılamaz" in hata
    assert yol.read_bytes() == once  # hata olunca profile dokunulmaz


def test_cli_tum_yazilislar_secenegi(bozuk_profil, tmp_path, capsys):
    yol, _ = bozuk_profil
    a, b = tmp_path / "a.png", tmp_path / "b.png"
    kalem_cli.main(["yaz", "--profil", str(yol), "--metin", "aaaa eeee", "--tohum", "3", "--damgasiz", "--cikis", str(a)])
    kalem_cli.main(["yaz", "--profil", str(yol), "--metin", "aaaa eeee", "--tohum", "3", "--damgasiz",
                    "--tum-yazilislar", "--cikis", str(b)])
    assert "Otomatik yazılış seçimi: KAPALI" in capsys.readouterr().out
    assert not np.array_equal(np.asarray(Image.open(a)), np.asarray(Image.open(b)))
